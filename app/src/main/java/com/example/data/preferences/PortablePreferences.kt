package com.example.data.preferences

import androidx.datastore.preferences.core.*
import com.example.data.backup.PortablePreference
import com.example.data.backup.requireBackup
import com.example.home.HomeSection
import com.example.source.SourceRuleConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.json.JSONObject

/** Explicit allowlist: never export URI permissions, debug flags or a source's browser session. */
object PortablePreferences {
    private val strings = setOf("theme_mode", "reader_mode", "reader_orientation", "selected_language", "reader_background_color",
        "home_sections_v1", "custom_rules_json", "reader_bar_size", "reader_slider_position", "app_icon_mode")
    private val booleans = setOf("default_fullscreen_reader", "reader_invert_colors", "page_preload_enabled", "battery_saver_enabled",
        "auto_clean_cache_enabled", "auto_clean_downloads_enabled", "keep_favorites_downloads", "reader_stepped_zoom", "reader_extra_info")
    private val integers = setOf("reader_controls_timeout", "battery_saver_dim_percent", "auto_clean_cache_days", "favorite_update_interval_hours")
    private val floats = setOf("reader_preferred_scale")
    fun isViewport(key: String) = key.matches(Regex("reader_viewport_[a-f0-9]{64}"))
    fun isMangaLanguage(key: String) = key.matches(Regex("manga_lang_[a-f0-9]{64}"))
    fun kind(key: String): String? = when {
        key in strings || isViewport(key) || isMangaLanguage(key) -> "string"
        key in booleans -> "boolean"
        key in integers -> "int"
        key in floats -> "float"
        else -> null
    }
    fun export(prefs: Preferences, viewportKeys: Set<String>?): List<PortablePreference> = prefs.asMap().mapNotNull { (key, value) ->
        val type = kind(key.name) ?: return@mapNotNull null
        if (isViewport(key.name) && viewportKeys != null && key.name !in viewportKeys) return@mapNotNull null
        PortablePreference(key.name, type, value.toString())
    }.sortedBy { it.key }
    fun validate(values: List<PortablePreference>) {
        val moshi by lazy { Moshi.Builder().add(KotlinJsonAdapterFactory()).build() }
        values.forEach { p ->
            // Backups from 1.4/1.5 can contain this retired preference. Accept it, never restore it.
            if (p.key == "github_repo") {
                requireBackup(p.kind == "string" && p.value.length <= 2_000_000, "Configuração antiga inválida.")
                return@forEach
            }
            requireBackup(kind(p.key) == p.kind && p.value.length <= 2_000_000, "Configuração de backup inválida.")
            when (p.kind) {
                "boolean" -> requireBackup(p.value in setOf("true", "false"), "Configuração booleana inválida.")
                "int" -> {
                    val n = p.value.toIntOrNull() ?: throw java.io.IOException("Configuração numérica inválida.")
                    val valid = when (p.key) {
                        "reader_controls_timeout" -> n in 0..15
                        "battery_saver_dim_percent" -> n in 0..60
                        "auto_clean_cache_days" -> n in 1..30
                        "favorite_update_interval_hours" -> n in setOf(0, 6, 12, 24)
                        else -> false
                    }
                    requireBackup(valid, "Configuração numérica fora do intervalo permitido.")
                }
                "float" -> requireBackup(p.value.toFloatOrNull()?.let { it.isFinite() && it in 1f..4.5f } == true, "Zoom inválido.")
                "string" -> when (p.key) {
                    "theme_mode" -> requireBackup(p.value in setOf("DARK", "LIGHT", "SYSTEM"), "Tema inválido.")
                    "app_icon_mode" -> requireBackup(p.value in com.example.data.icons.AppIconOption.validModes, "Modo de ícone inválido.")
                    "reader_mode" -> requireBackup(p.value in setOf("WEBTOON", "PAGED", "PAGED_LTR", "PAGED_RTL"), "Modo de leitura inválido.")
                    "reader_orientation" -> requireBackup(p.value in setOf("PORTRAIT", "LANDSCAPE", "SENSOR"), "Orientação inválida.")
                    "reader_background_color" -> requireBackup(p.value in setOf("OLED", "DARK", "SEPIA", "LIGHT"), "Fundo do leitor inválido.")
                    "reader_bar_size" -> requireBackup(p.value in setOf("compact", "normal"), "Barra do leitor inválida.")
                    "reader_slider_position" -> requireBackup(p.value in setOf("top", "bottom"), "Posição do slider inválida.")
                    "selected_language" -> requireBackup(p.value == "all" || p.value.matches(Regex("[a-zA-Z]{2,3}([-_][a-zA-Z]{2,3})?")), "Idioma inválido.")
                    "home_sections_v1" -> {
                        val adapter = moshi.adapter<List<HomeSection>>(Types.newParameterizedType(List::class.java, HomeSection::class.java))
                        requireBackup((adapter.fromJson(p.value)?.size ?: Int.MAX_VALUE) <= 100, "Seções da tela inicial inválidas.")
                    }
                    "custom_rules_json" -> if (p.value.isNotBlank()) {
                        val adapter = moshi.adapter<List<SourceRuleConfig>>(Types.newParameterizedType(List::class.java, SourceRuleConfig::class.java))
                        requireBackup((adapter.fromJson(p.value)?.size ?: Int.MAX_VALUE) <= 100, "Regras de fontes inválidas.")
                    }
                    else -> when {
                        isViewport(p.key) -> {
                            val json = JSONObject(p.value)
                            requireBackup(json.getString("chapter").isNotBlank() && json.getInt("page") in 0..1_000_000, "Posição de leitura inválida.")
                            requireBackup(json.optDouble("scale", 1.0).let { it.isFinite() && it in 1.0..4.5 } &&
                                json.optDouble("offset", 0.0).let { it.isFinite() && it in 0.0..1.0 } &&
                                listOf("x", "y").all { key -> json.optDouble(key, 0.0).let { it.isFinite() && it in -1.0..1.0 } }, "Posição de leitura inválida.")
                        }
                        isMangaLanguage(p.key) -> requireBackup(
                            p.value == "all" || p.value.matches(Regex("[a-zA-Z]{2,3}([-_][a-zA-Z]{2,3})?")),
                            "Idioma por obra inválido."
                        )
                    }
                }
            }
        }
    }
    fun put(prefs: MutablePreferences, p: PortablePreference) {
        if (p.key == "github_repo") return
        when (p.kind) {
            "string" -> prefs[stringPreferencesKey(p.key)] = p.value
            "boolean" -> prefs[booleanPreferencesKey(p.key)] = p.value.toBooleanStrict()
            "int" -> prefs[intPreferencesKey(p.key)] = p.value.toInt()
            "float" -> prefs[floatPreferencesKey(p.key)] = p.value.toFloat()
        }
    }
    fun remove(prefs: MutablePreferences, name: String) {
        when (kind(name)) {
            "string" -> prefs.remove(stringPreferencesKey(name))
            "boolean" -> prefs.remove(booleanPreferencesKey(name))
            "int" -> prefs.remove(intPreferencesKey(name))
            "float" -> prefs.remove(floatPreferencesKey(name))
        }
    }
}
