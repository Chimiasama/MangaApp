package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.util.ImageCacheConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BackupUiState(
    val operation: String? = null,
    val preview: com.example.data.backup.BackupSummary? = null,
    val message: String? = null,
    val isError: Boolean = false
) { val busy: Boolean get() = operation != null }

data class SettingsUiState(
    val customRulesJson: String = "",
    val rulesUpdateSuccess: Boolean? = null,
    val themeMode: String = "DARK",
    val readerMode: String = "WEBTOON",
    val readerOrientation: String = "SENSOR",
    val defaultFullscreenReader: Boolean = true,
    val readerBackgroundColor: String = "OLED",
    val readerInvertColors: Boolean = false,
    val pagePreloadEnabled: Boolean = true,
    val cacheSizeFormatted: String = "0 B",
    val downloadsSizeFormatted: String = "0 B",
    val totalStorageFormatted: String = "0 B",
    val autoCleanCacheEnabled: Boolean = true,
    val autoCleanCacheDays: Int = 3,
    val autoCleanDownloadsEnabled: Boolean = true,
    val keepFavoritesDownloads: Boolean = true,
    val batterySaverEnabled: Boolean = false,
    val batterySaverDimPercent: Int = 0,
    val connectionDiagnosticsEnabled: Boolean = false,
    val homeSections: List<com.example.home.HomeSection> = com.example.home.HomeSections.defaults,
    val favoriteUpdateIntervalHours: Int = 12,
    val nsfwEnabled: Boolean = false,
    val exportFolderUri: String? = null,
    val exportFolderLabel: String = "Downloads (ou escolher ao exportar)",
    val appIconMode: String = com.example.data.icons.APP_ICON_MODE_AUTO,
    val enabledLanguages: Set<String> = com.example.source.ChapterLanguage.ALL_SUPPORTED.toSet()
)

private data class ReaderPrefs(
    val theme: String,
    val mode: String,
    val orientation: String,
    val fullscreen: Boolean,
    val bgColor: String,
    val invertColors: Boolean,
    val preloadEnabled: Boolean,
    val batterySaverEnabled: Boolean,
    val batterySaverDimPercent: Int
)

private data class SettingsUiFlags(
    val rulesStatus: Boolean?,
    val cacheSize: String,
    val downloadsSize: String,
    val totalStorage: String
)

class SettingsViewModel(
    private val repository: MangaRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val translationModels: com.example.data.synopsis.TranslationModelController? = repository.appContext?.let { com.example.data.synopsis.PersistentTranslationModels(it) }
) : ViewModel() {

    val translationModelState = (translationModels?.state ?: kotlinx.coroutines.flow.flowOf(
        com.example.data.synopsis.TranslationModelUiState(com.example.data.synopsis.TranslationModelStatus.MISSING)))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.data.synopsis.TranslationModelUiState())
    fun downloadTranslationModel() { translationModels?.download() }
    fun refreshTranslationModel() { translationModels?.refresh() }


    private val _backupUiState = MutableStateFlow(BackupUiState())
    val backupUiState: StateFlow<BackupUiState> = _backupUiState
    private var pendingBackup: com.example.data.backup.ReadingBackup? = null
    private fun backupManager(context: Context) = com.example.data.backup.ReadingBackupManager(
        com.example.data.local.AppDatabase.getDatabase(context.applicationContext), preferencesRepository)

    fun saveBackup(context: Context, uri: android.net.Uri, beforeSnapshot: suspend () -> Unit = {}) {
        if (_backupUiState.value.busy) return
        _backupUiState.value = BackupUiState(operation = "save")
        viewModelScope.launch {
            try {
                beforeSnapshot()
                val summary = backupManager(context).save(context, uri)
                _backupUiState.value = BackupUiState(message = "Backup salvo: ${summary.favorites} favorito(s), ${summary.markedRead} já lido(s), ${summary.notInterested} sem interesse e ${summary.history} obra(s) no histórico.")
            } catch (cancelled: kotlinx.coroutines.CancellationException) { _backupUiState.value = BackupUiState(); throw cancelled }
            catch (error: Exception) { backupFailure("Não foi possível salvar o backup. Escolha outro local e tente novamente.", error) }
        }
    }

    fun previewBackup(context: Context, uri: android.net.Uri) {
        if (_backupUiState.value.busy) return
        pendingBackup = null
        _backupUiState.value = BackupUiState(operation = "read")
        viewModelScope.launch {
            try {
                val backup = backupManager(context).read(context, uri)
                pendingBackup = backup
                _backupUiState.value = BackupUiState(preview = backup.summary())
            } catch (cancelled: kotlinx.coroutines.CancellationException) { _backupUiState.value = BackupUiState(); throw cancelled }
            catch (error: Exception) { backupFailure("Não foi possível ler este backup. Escolha um arquivo salvo pelo MangaReader.", error) }
        }
    }

    fun cancelBackupRestore() {
        if (_backupUiState.value.busy) return
        pendingBackup = null
        _backupUiState.value = BackupUiState()
    }

    fun restoreBackup(context: Context, beforeRestore: suspend () -> Unit = {}) {
        val backup = pendingBackup ?: return
        if (_backupUiState.value.busy) return
        _backupUiState.value = BackupUiState(operation = "restore")
        viewModelScope.launch {
            try {
                beforeRestore()
                backupManager(context).restore(backup)
                pendingBackup = null
                try {
                    repository.clearSources()
                    com.example.source.defaultMangaSources(context.applicationContext.cacheDir).forEach(repository::registerSource)
                    repository.loadScraperRulesFromJson(preferencesRepository.customRulesJson.first().orEmpty().ifBlank { "[]" })
                    val hours = preferencesRepository.favoriteUpdateIntervalHours.first()
                    com.example.data.updates.FavoriteUpdateWork.schedule(context.applicationContext, hours)
                    if (hours > 0) com.example.data.updates.FavoriteUpdateWork.onOpen(context.applicationContext)
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (error: Exception) { android.util.Log.w("ReadingBackup", "Dados restaurados; a atualização das fontes será repetida ao abrir o app", error) }
                _backupUiState.value = BackupUiState(message = "Backup restaurado. Seus dados foram combinados com os desta instalação.")
            } catch (cancelled: kotlinx.coroutines.CancellationException) { _backupUiState.value = BackupUiState(); throw cancelled }
            catch (error: Exception) { pendingBackup = null; backupFailure("Não foi possível concluir a restauração. Tente novamente.", error) }
        }
    }
    private fun backupFailure(message: String, error: Exception) {
        android.util.Log.w("ReadingBackup", message, error)
        _backupUiState.value = BackupUiState(message = (error as? com.example.data.backup.BackupValidationException)?.message ?: message, isError = true)
    }

    private val _rulesStatus = MutableStateFlow<Boolean?>(null)
    private val _cacheSize = MutableStateFlow("0 B")
    private val _downloadsSize = MutableStateFlow("0 B")
    private val _totalStorage = MutableStateFlow("0 B")

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            preferencesRepository.customRulesJson,
            combine(
                preferencesRepository.themeMode,
                preferencesRepository.readerMode,
                preferencesRepository.readerOrientation,
                preferencesRepository.defaultFullscreenReader,
                preferencesRepository.readerBackgroundColor,
                preferencesRepository.readerInvertColors,
                preferencesRepository.pagePreloadEnabled,
                preferencesRepository.batterySaverEnabled,
                preferencesRepository.batterySaverDimPercent
            ) { args: Array<Any> ->
                ReaderPrefs(
                    theme = args[0] as String,
                    mode = args[1] as String,
                    orientation = args[2] as String,
                    fullscreen = args[3] as Boolean,
                    bgColor = args[4] as String,
                    invertColors = args[5] as Boolean,
                    preloadEnabled = args[6] as Boolean,
                    batterySaverEnabled = args[7] as Boolean,
                    batterySaverDimPercent = args[8] as Int
                )
            }
        ) { customJson, reader ->
            Pair(customJson ?: "", reader)
        },
        combine(
            _rulesStatus,
            _cacheSize,
            _downloadsSize,
            _totalStorage
        ) { args: Array<Any?> ->
            SettingsUiFlags(
                rulesStatus = args[0] as? Boolean,
                cacheSize = args[1] as String,
                downloadsSize = args[2] as String,
                totalStorage = args[3] as String
            )
        }
    ) { (customJson, reader), flags ->
        SettingsUiState(
            customRulesJson = customJson,
            themeMode = reader.theme,
            readerMode = reader.mode,
            readerOrientation = reader.orientation,
            defaultFullscreenReader = reader.fullscreen,
            readerBackgroundColor = reader.bgColor,
            readerInvertColors = reader.invertColors,
            pagePreloadEnabled = reader.preloadEnabled,
            cacheSizeFormatted = flags.cacheSize,
            downloadsSizeFormatted = flags.downloadsSize,
            totalStorageFormatted = flags.totalStorage,
            rulesUpdateSuccess = flags.rulesStatus,
            batterySaverEnabled = reader.batterySaverEnabled,
            batterySaverDimPercent = reader.batterySaverDimPercent
        )
    }.combine(preferencesRepository.favoriteUpdateIntervalHours) { state, hours -> state.copy(favoriteUpdateIntervalHours = hours)
    }.combine(preferencesRepository.connectionDiagnosticsEnabled) { state, enabled ->
        state.copy(connectionDiagnosticsEnabled = enabled)
    }.combine(preferencesRepository.homeSections) { state, sections -> state.copy(homeSections = sections)
    }.combine(preferencesRepository.nsfwEnabled) { state, nsfw -> state.copy(nsfwEnabled = nsfw)
    }.combine(preferencesRepository.autoCleanCacheEnabled) { state, enabled -> state.copy(autoCleanCacheEnabled = enabled)
    }.combine(preferencesRepository.autoCleanCacheDays) { state, days -> state.copy(autoCleanCacheDays = days)
    }.combine(preferencesRepository.autoCleanDownloadsEnabled) { state, enabled -> state.copy(autoCleanDownloadsEnabled = enabled)
    }.combine(preferencesRepository.keepFavoritesDownloads) { state, keep -> state.copy(keepFavoritesDownloads = keep)

    }.combine(preferencesRepository.exportTreeUri) { state, treeUri ->
        val ctx = repository.appContext
        val label = if (ctx != null) {
            com.example.data.download.ChapterZipExporter.formatSafUriLabel(ctx, treeUri)
        } else {
            treeUri?.let { "Pasta selecionada" } ?: "Downloads (ou escolher ao exportar)"
        }
        state.copy(exportFolderUri = treeUri, exportFolderLabel = label)
    }.combine(preferencesRepository.appIconMode) { state, iconMode ->
        state.copy(appIconMode = iconMode)
    }.combine(preferencesRepository.enabledLanguages) { state, enabledLangs ->
        state.copy(enabledLanguages = enabledLangs)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setEnabledLanguages(languages: Set<String>) {
        val sanitized = com.example.source.ChapterLanguage.sanitizeEnabled(languages)
        repository.updateEnabledLanguages(sanitized)
        viewModelScope.launch {
            preferencesRepository.setEnabledLanguages(sanitized)
        }
    }

    fun setFavoriteUpdateIntervalHours(hours: Int) {
        viewModelScope.launch {
            preferencesRepository.setFavoriteUpdateIntervalHours(hours)
            repository.appContext?.let {
                com.example.data.updates.FavoriteUpdateWork.schedule(it, hours)
                if (hours > 0) com.example.data.updates.FavoriteUpdateWork.onOpen(it)
            }
        }
    }

    fun setExportFolderUri(context: Context, uri: android.net.Uri?) {
        if (uri != null) {
            com.example.data.download.ChapterZipExporter.takePersistableFolderPermission(context, uri)
        }
        viewModelScope.launch {
            preferencesRepository.setExportTreeUri(uri?.toString())
        }
    }

    fun setNsfwEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNsfwEnabled(enabled) }
    }

    fun setHomeSections(sections: List<com.example.home.HomeSection>) {
        viewModelScope.launch { preferencesRepository.setHomeSections(sections) }
    }

    fun setConnectionDiagnosticsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setConnectionDiagnosticsEnabled(enabled) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setReaderMode(mode: String) {
        viewModelScope.launch {
            preferencesRepository.setReaderMode(mode)
        }
    }

    fun setReaderOrientation(orientation: String) {
        viewModelScope.launch {
            preferencesRepository.setReaderOrientation(orientation)
        }
    }

    fun setDefaultFullscreenReader(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDefaultFullscreenReader(enabled)
        }
    }

    fun importScraperRulesJson(json: String) {
        viewModelScope.launch {
            val success = repository.loadScraperRulesFromJson(json)
            if (success) {
                preferencesRepository.saveCustomRulesJson(json)
                _rulesStatus.value = true
            } else {
                _rulesStatus.value = false
            }
        }
    }

    fun resetRulesStatus() {
        _rulesStatus.value = null
    }

    fun refreshCacheSize(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val stats = com.example.util.CacheCleanupManager.getStorageStats(context)
            _cacheSize.value = stats.pageCacheFormatted
            _downloadsSize.value = stats.downloadsFormatted
            _totalStorage.value = stats.totalFormatted
        }
    }

    fun clearImageCache(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.util.CacheCleanupManager.clearAllPageCache(context)
            refreshCacheSize(context)
        }
    }

    fun clearOldDownloadsAndCache(context: Context, days: Int = 3) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.util.CacheCleanupManager.purgeOldDiskCache(context, days)
            val protect = preferencesRepository.keepFavoritesDownloads.first()
            com.example.util.CacheCleanupManager.purgeOldDownloads(context, repository, days, protect)
            refreshCacheSize(context)
        }
    }

    fun clearAllDownloads(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.util.CacheCleanupManager.clearAllDownloads(context, repository)
            refreshCacheSize(context)
        }
    }

    fun setAutoCleanCacheEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoCleanCacheEnabled(enabled) }
    }

    fun setAutoCleanCacheDays(days: Int) {
        viewModelScope.launch { preferencesRepository.setAutoCleanCacheDays(days) }
    }

    fun setAutoCleanDownloadsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoCleanDownloadsEnabled(enabled) }
    }

    fun setKeepFavoritesDownloads(keep: Boolean) {
        viewModelScope.launch { preferencesRepository.setKeepFavoritesDownloads(keep) }
    }

    fun setReaderBackgroundColor(colorKey: String) {
        viewModelScope.launch {
            preferencesRepository.setReaderBackgroundColor(colorKey)
        }
    }

    fun setReaderInvertColors(inverted: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReaderInvertColors(inverted)
        }
    }

    fun setPagePreloadEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPagePreloadEnabled(enabled)
        }
    }

    fun setBatterySaverEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBatterySaverEnabled(enabled)
        }
    }

    fun setBatterySaverDimPercent(percent: Int) {
        viewModelScope.launch {
            preferencesRepository.setBatterySaverDimPercent(percent)
        }
    }

    fun setAppIconMode(context: Context, mode: String) {
        viewModelScope.launch {
            preferencesRepository.setAppIconMode(mode)
            preferencesRepository.setLastAutoIconDate(com.example.data.icons.AppIconOption.dateKey())
            preferencesRepository.resetSpecialGreetingCounter()
            val dailyIdx = preferencesRepository.dailyIconIndex.first()
            val resolved = com.example.data.icons.AppIconOption.resolveForMode(mode, dailyRotationIndex = dailyIdx)
            val text = try {
                val changed = com.example.data.icons.AppIconManager.applyIcon(context.applicationContext, resolved)
                when {
                    mode == com.example.data.icons.APP_ICON_MODE_AUTO ->
                        "Modo automático ativado (hoje: ${resolved.label})."
                    changed ->
                        "Ícone '${resolved.label}' ativado! Volte à tela inicial para ver a troca."
                    else ->
                        "Ícone '${resolved.label}' já está ativo."
                }
            } catch (error: Exception) {
                android.util.Log.e("AppIconManager", "Falha ao aplicar ícone ${resolved.id}", error)
                "Não foi possível trocar o ícone agora: ${error.localizedMessage ?: "erro interno"}"
            }
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
