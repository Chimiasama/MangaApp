package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.floatPreferencesKey
import com.example.ui.reader.ReaderOptions
import com.example.ui.reader.ReaderViewport
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository(private val context: Context) {

    internal fun viewportBackupKey(mangaUrl: String) = viewportKey(mangaUrl).name

    suspend fun exportPortablePreferences(mangaUrls: Set<String>? = null): List<com.example.data.backup.PortablePreference> =
        PortablePreferences.export(context.dataStore.data.first(), mangaUrls?.map(::viewportBackupKey)?.toSet())

    suspend fun applyPortablePreferences(values: List<com.example.data.backup.PortablePreference>, clearKeys: Set<String> = emptySet()) {
        PortablePreferences.validate(values)
        context.dataStore.edit { prefs ->
            clearKeys.forEach { PortablePreferences.remove(prefs, it) }
            values.forEach { PortablePreferences.put(prefs, it) }
        }
    }

    internal suspend fun rollbackPortablePreferences(previous: List<com.example.data.backup.PortablePreference>, keys: Set<String>) {
        context.dataStore.edit { prefs ->
            keys.forEach { PortablePreferences.remove(prefs, it) }
            previous.filter { it.key in keys }.forEach { PortablePreferences.put(prefs, it) }
        }
    }

    private val favoriteCheckHours = intPreferencesKey("favorite_update_interval_hours")
    val favoriteUpdateIntervalHours: Flow<Int> = context.dataStore.data.map {
        (it[favoriteCheckHours] ?: 12).takeIf { hours -> hours in setOf(0, 6, 12, 24) } ?: 12
    }.distinctUntilChanged()
    suspend fun setFavoriteUpdateIntervalHours(hours: Int) {
        require(hours in setOf(0, 6, 12, 24))
        context.dataStore.edit { it[favoriteCheckHours] = hours }
    }

    private val steppedZoom = booleanPreferencesKey("reader_stepped_zoom")
    private val controlsTimeout = intPreferencesKey("reader_controls_timeout")
    private val readerBarSize = stringPreferencesKey("reader_bar_size")
    private val readerSliderPosition = stringPreferencesKey("reader_slider_position")
    private val readerExtraInfo = booleanPreferencesKey("reader_extra_info")
    private val preferredScale = floatPreferencesKey("reader_preferred_scale")

    val readerOptions: Flow<ReaderOptions> = context.dataStore.data.map { prefs ->
        ReaderOptions(prefs[steppedZoom] ?: false, (prefs[controlsTimeout] ?: 3).coerceIn(0, 15),
            (prefs[preferredScale] ?: 1f).coerceIn(1f, 4.5f),
            prefs[readerBarSize]?.takeIf { it in setOf("compact", "normal") } ?: "compact",
            prefs[readerSliderPosition]?.takeIf { it in setOf("bottom", "top") } ?: "bottom",
            prefs[readerExtraInfo] ?: false)
    }

    suspend fun setReaderOptions(options: ReaderOptions) {
        context.dataStore.edit {
            it[steppedZoom] = options.steppedDoubleTap
            it[controlsTimeout] = options.controlsTimeoutSeconds.coerceIn(0, 15)
            it[preferredScale] = options.preferredScale.coerceIn(1f, 4.5f)
            it[readerBarSize] = options.barSize
            it[readerSliderPosition] = options.sliderPosition
            it[readerExtraInfo] = options.showExtraInfo
        }
    }

    private fun viewportKey(mangaUrl: String) = stringPreferencesKey("reader_viewport_" +
        java.security.MessageDigest.getInstance("SHA-256").digest(mangaUrl.toByteArray()).joinToString("") { "%02x".format(it) })

    suspend fun getReaderViewport(mangaUrl: String): ReaderViewport? {
        val json = context.dataStore.data.first()[viewportKey(mangaUrl)] ?: return null
        return runCatching {
        val value = JSONObject(json)
        ReaderViewport(value.getString("chapter"), value.getInt("page"),
            value.optDouble("offset", 0.0).toFloat().coerceIn(0f, 1f),
            value.optDouble("scale", 1.0).toFloat().coerceIn(1f, 4.5f),
            value.optDouble("x", 0.0).toFloat().coerceIn(-1f, 1f),
            value.optDouble("y", 0.0).toFloat().coerceIn(-1f, 1f),
            value.optString("mode", "WEBTOON"))
        }.getOrNull()
    }

    suspend fun saveReaderViewport(mangaUrl: String, viewport: ReaderViewport) {
        val json = JSONObject().put("chapter", viewport.chapterId).put("page", viewport.pageIndex)
            .put("offset", viewport.offsetFraction).put("scale", viewport.scale)
            .put("x", viewport.panXFraction).put("y", viewport.panYFraction).put("mode", viewport.mode)
        context.dataStore.edit {
            it[viewportKey(mangaUrl)] = json.toString()
            it[preferredScale] = viewport.scale.coerceIn(1f, 4.5f)
        }
    }

    val homeSections: Flow<List<com.example.home.HomeSection>> = context.dataStore.data.map {
        com.example.home.HomeSections.decode(it[HOME_SECTIONS])
    }.distinctUntilChanged()
    suspend fun setHomeSections(sections: List<com.example.home.HomeSection>) {
        context.dataStore.edit { it[HOME_SECTIONS] = com.example.home.HomeSections.encode(sections) }
    }

    companion object {
        val HOME_SECTIONS = stringPreferencesKey("home_sections_v1")
        val CONNECTION_DIAGNOSTICS = booleanPreferencesKey("connection_diagnostics")
        const val DEFAULT_LANGUAGE = "pt-br"
        val CUSTOM_RULES_JSON = stringPreferencesKey("custom_rules_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READER_MODE = stringPreferencesKey("reader_mode")
        val READER_ORIENTATION = stringPreferencesKey("reader_orientation")
        val DEFAULT_FULLSCREEN_READER = booleanPreferencesKey("default_fullscreen_reader")
        val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
        val ENABLED_LANGUAGES = stringPreferencesKey("enabled_languages_v1")
        val LANGUAGES_CONFIGURED = booleanPreferencesKey("languages_configured_v1")
        val READER_BACKGROUND_COLOR = stringPreferencesKey("reader_background_color")
        val READER_INVERT_COLORS = booleanPreferencesKey("reader_invert_colors")
        val PAGE_PRELOAD_ENABLED = booleanPreferencesKey("page_preload_enabled")
        val BATTERY_SAVER_ENABLED = booleanPreferencesKey("battery_saver_enabled")
        val BATTERY_SAVER_DIM_PERCENT = intPreferencesKey("battery_saver_dim_percent")
        val NSFW_ENABLED = booleanPreferencesKey("nsfw_enabled")
        val AUTO_CLEAN_CACHE_ENABLED = booleanPreferencesKey("auto_clean_cache_enabled")
        val AUTO_CLEAN_CACHE_DAYS = intPreferencesKey("auto_clean_cache_days")
        val AUTO_CLEAN_DOWNLOADS_ENABLED = booleanPreferencesKey("auto_clean_downloads_enabled")
        val KEEP_FAVORITES_DOWNLOADS = booleanPreferencesKey("keep_favorites_downloads")
        val EXPORT_TREE_URI = stringPreferencesKey("export_tree_uri")
        val APP_ICON_MODE = stringPreferencesKey("app_icon_mode")
        val LAST_SPECIAL_GREETING_DATE = stringPreferencesKey("last_special_greeting_date")
        val LAST_SPECIAL_GREETING_COUNT = intPreferencesKey("last_special_greeting_count")
        val DAILY_ICON_INDEX = intPreferencesKey("daily_icon_index")
        val LAST_AUTO_ICON_DATE = stringPreferencesKey("last_auto_icon_date")
    }

    val cachedNsfw: Boolean get() = false

    val nsfwEnabled: Flow<Boolean> = kotlinx.coroutines.flow.flowOf(false)

    suspend fun setNsfwEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[NSFW_ENABLED] = false
        }
    }

    val connectionDiagnosticsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[CONNECTION_DIAGNOSTICS] ?: false
    }

    suspend fun setConnectionDiagnosticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[CONNECTION_DIAGNOSTICS] = enabled }
    }

    val enabledLanguages: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[ENABLED_LANGUAGES]
        if (raw.isNullOrBlank()) com.example.source.ChapterLanguage.ALL_SUPPORTED.toSet()
        else com.example.source.ChapterLanguage.sanitizeEnabled(raw.split(',').toSet())
    }.distinctUntilChanged()

    val languagesConfigured: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[LANGUAGES_CONFIGURED] ?: false
    }.distinctUntilChanged()

    suspend fun setEnabledLanguages(languages: Set<String>) {
        val sanitized = com.example.source.ChapterLanguage.sanitizeEnabled(languages)
        val ordered = com.example.source.ChapterLanguage.ALL_SUPPORTED.filter { it in sanitized }
        context.dataStore.edit { prefs ->
            prefs[ENABLED_LANGUAGES] = ordered.joinToString(",")
            prefs[LANGUAGES_CONFIGURED] = true
            val current = prefs[SELECTED_LANGUAGE]
            if (current.isNullOrBlank() || (current != "all" && current !in sanitized)) {
                prefs[SELECTED_LANGUAGE] = ordered.first()
            }
        }
    }

    val selectedLanguage: Flow<String> = context.dataStore.data.map { prefs ->
        val saved = prefs[SELECTED_LANGUAGE]
        if (saved.isNullOrBlank() || saved == "all") DEFAULT_LANGUAGE else saved
    }

    val customRulesJson: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[CUSTOM_RULES_JSON]
    }

    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[THEME_MODE] ?: "DARK"
    }

    val appIconMode: Flow<String> = context.dataStore.data.map { prefs ->
        val saved = prefs[APP_ICON_MODE]
        if (saved != null && saved in com.example.data.icons.AppIconOption.validModes) saved
        else com.example.data.icons.APP_ICON_MODE_AUTO
    }

    suspend fun setAppIconMode(mode: String) {
        val valid = if (mode in com.example.data.icons.AppIconOption.validModes) mode else com.example.data.icons.APP_ICON_MODE_AUTO
        context.dataStore.edit { it[APP_ICON_MODE] = valid }
    }

    val lastSpecialGreetingDate: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[LAST_SPECIAL_GREETING_DATE]
    }

    val lastSpecialGreetingCount: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[LAST_SPECIAL_GREETING_COUNT] ?: 0
    }

    suspend fun setLastSpecialGreetingDate(dateKey: String) {
        context.dataStore.edit { prefs ->
            prefs[LAST_SPECIAL_GREETING_DATE] = dateKey
            prefs[LAST_SPECIAL_GREETING_COUNT] = 1
        }
    }

    suspend fun recordSpecialGreetingShown(greetingKey: String) {
        context.dataStore.edit { prefs ->
            val currentKey = prefs[LAST_SPECIAL_GREETING_DATE]
            val currentCount = prefs[LAST_SPECIAL_GREETING_COUNT] ?: 0
            prefs[LAST_SPECIAL_GREETING_DATE] = greetingKey
            prefs[LAST_SPECIAL_GREETING_COUNT] =
                com.example.data.icons.AppIconOption.nextGreetingCount(currentKey, currentCount, greetingKey)
        }
    }

    suspend fun resetSpecialGreetingCounter() {
        context.dataStore.edit { prefs ->
            prefs.remove(LAST_SPECIAL_GREETING_DATE)
            prefs.remove(LAST_SPECIAL_GREETING_COUNT)
        }
    }

    val dailyIconIndex: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[DAILY_ICON_INDEX] ?: 0).mod(com.example.data.icons.AppIconOption.dailyRotationOptions.size)
    }

    suspend fun advanceDailyIconIndex(): Int {
        var nextIndex = 0
        context.dataStore.edit { prefs ->
            val current = prefs[DAILY_ICON_INDEX] ?: 0
            nextIndex = com.example.data.icons.AppIconOption.nextDailyRotationIndex(current)
            prefs[DAILY_ICON_INDEX] = nextIndex
        }
        return nextIndex
    }

    val lastAutoIconDate: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[LAST_AUTO_ICON_DATE]
    }

    suspend fun setLastAutoIconDate(dateKey: String) {
        context.dataStore.edit { prefs ->
            prefs[LAST_AUTO_ICON_DATE] = dateKey
        }
    }

    val readerMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[READER_MODE] ?: "WEBTOON"
    }

    val readerOrientation: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[READER_ORIENTATION] ?: "SENSOR"
    }

    val defaultFullscreenReader: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[DEFAULT_FULLSCREEN_READER] ?: true
    }

    val readerBackgroundColor: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[READER_BACKGROUND_COLOR] ?: "OLED"
    }

    val readerInvertColors: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[READER_INVERT_COLORS] ?: false
    }

    val pagePreloadEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PAGE_PRELOAD_ENABLED] ?: true
    }

    val batterySaverEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[BATTERY_SAVER_ENABLED] ?: false
    }

    val batterySaverDimPercent: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[BATTERY_SAVER_DIM_PERCENT] ?: 0
    }

    suspend fun saveCustomRulesJson(json: String) {
        context.dataStore.edit { prefs ->
            prefs[CUSTOM_RULES_JSON] = json
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE] = mode
        }
    }

    suspend fun setReaderMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[READER_MODE] = mode
        }
    }

    suspend fun setReaderOrientation(orientation: String) {
        context.dataStore.edit { prefs ->
            prefs[READER_ORIENTATION] = orientation
        }
    }

    suspend fun setDefaultFullscreenReader(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[DEFAULT_FULLSCREEN_READER] = enabled
        }
    }

    suspend fun setSelectedLanguage(lang: String) {
        context.dataStore.edit { prefs ->
            prefs[SELECTED_LANGUAGE] = lang
        }
    }

    private fun mangaLanguageKey(sourceId: String, mangaUrl: String) = stringPreferencesKey("manga_lang_" +
        java.security.MessageDigest.getInstance("SHA-256").digest("$sourceId|$mangaUrl".toByteArray()).joinToString("") { "%02x".format(it) })

    suspend fun getMangaChapterLanguage(sourceId: String, mangaUrl: String): String? =
        context.dataStore.data.first()[mangaLanguageKey(sourceId, mangaUrl)]?.takeIf { it.isNotBlank() }

    suspend fun setMangaChapterLanguage(sourceId: String, mangaUrl: String, language: String) {
        context.dataStore.edit { prefs ->
            prefs[mangaLanguageKey(sourceId, mangaUrl)] = language
        }
    }

    suspend fun setReaderBackgroundColor(colorKey: String) {
        context.dataStore.edit { prefs ->
            prefs[READER_BACKGROUND_COLOR] = colorKey
        }
    }

    suspend fun setReaderInvertColors(inverted: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[READER_INVERT_COLORS] = inverted
        }
    }

    suspend fun setPagePreloadEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[PAGE_PRELOAD_ENABLED] = enabled
        }
    }

    suspend fun setBatterySaverEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[BATTERY_SAVER_ENABLED] = enabled
        }
    }

    suspend fun setBatterySaverDimPercent(percent: Int) {
        context.dataStore.edit { prefs ->
            prefs[BATTERY_SAVER_DIM_PERCENT] = percent.coerceIn(0, 60)
        }
    }

    val autoCleanCacheEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[AUTO_CLEAN_CACHE_ENABLED] ?: true
    }

    val autoCleanCacheDays: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[AUTO_CLEAN_CACHE_DAYS] ?: 3
    }

    val autoCleanDownloadsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[AUTO_CLEAN_DOWNLOADS_ENABLED] ?: true
    }

    val keepFavoritesDownloads: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEEP_FAVORITES_DOWNLOADS] ?: true
    }

    suspend fun setAutoCleanCacheEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[AUTO_CLEAN_CACHE_ENABLED] = enabled }
    }

    suspend fun setAutoCleanCacheDays(days: Int) {
        context.dataStore.edit { prefs -> prefs[AUTO_CLEAN_CACHE_DAYS] = days.coerceIn(1, 30) }
    }

    suspend fun setAutoCleanDownloadsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[AUTO_CLEAN_DOWNLOADS_ENABLED] = enabled }
    }

    suspend fun setKeepFavoritesDownloads(keep: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEEP_FAVORITES_DOWNLOADS] = keep }
    }

    val exportTreeUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[EXPORT_TREE_URI]?.takeIf { it.isNotBlank() }
    }.distinctUntilChanged()

    suspend fun setExportTreeUri(uriString: String?) {
        context.dataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) {
                prefs.remove(EXPORT_TREE_URI)
            } else {
                prefs[EXPORT_TREE_URI] = uriString
            }
        }
    }
}
