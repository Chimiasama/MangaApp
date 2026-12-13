package com.example

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.preferences.core.*
import com.example.data.backup.PortablePreference
import com.example.data.preferences.PortablePreferences
import com.example.data.synopsis.*
import com.example.source.MangaModel
import com.example.ui.components.*
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.SettingsUiState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TranslationSettingsTest {
    @get:Rule val compose = createComposeRule()
    @Test fun `settings keep backup expose translator and contain no remote updater`() {
        var requested = 0
        compose.setContent { MangaReaderTheme { Surface { SettingsScreen(state = SettingsUiState(), onSaveRulesJson = {},
            translationModelState = TranslationModelUiState(TranslationModelStatus.MISSING), onDownloadTranslationModel = { requested++ }) } } }
        compose.onNodeWithTag("github_update_card").assertDoesNotExist()
        compose.onNodeWithTag("check_github_updates_button").assertDoesNotExist()
        compose.onNodeWithTag("disclosure_Atualizações").assertDoesNotExist()
        compose.onNodeWithTag("disclosure_Backup e restauração").performScrollTo().assertExists()
        compose.onNodeWithTag("disclosure_Tradução").performScrollTo().performClick()
        compose.onNodeWithTag("download_translation_model").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, requested) }
    }
    @Test fun `model status transitions remove download button until ready and show retry after failure`() {
        var state by mutableStateOf(TranslationModelUiState(TranslationModelStatus.MISSING))
        compose.setContent { MangaReaderTheme { Surface { TranslationModelControls(state) {} } } }
        compose.onNodeWithText("Baixar tradutor").assertExists()
        compose.runOnIdle { state = TranslationModelUiState(TranslationModelStatus.DOWNLOADING) }
        compose.onNodeWithTag("download_translation_model").assertDoesNotExist()
        compose.onNodeWithText("Baixando tradutor de inglês para português…").assertExists()
        compose.runOnIdle { state = TranslationModelUiState(TranslationModelStatus.READY) }
        compose.onNodeWithText("Tradutor pronto para usar sem internet.").assertExists()
        compose.runOnIdle { state = TranslationModelUiState(TranslationModelStatus.FAILED) }
        compose.onNodeWithText("Tentar baixar novamente").assertExists()
    }
    @Test fun `cover preview offers model download and enables retry only after model is ready`() {
        val manga = MangaModel("/book", "1", "Uma obra", "", sourceId = "fixture")
        var state by mutableStateOf(TranslationModelUiState(TranslationModelStatus.MISSING))
        var requested = 0
        compose.setContent { MangaReaderTheme { SynopsisPreview(SynopsisUiState(manga,
            error = "Baixe o tradutor.", needsTranslationModel = true), {}, {}, state, { requested++ }) } }
        compose.onNodeWithTag("download_translation_model").performClick()
        compose.runOnIdle { assertEquals(1, requested) }
        compose.onNodeWithTag("retry_synopsis").assertDoesNotExist()
        compose.runOnIdle { state = TranslationModelUiState(TranslationModelStatus.READY) }
        compose.onNodeWithTag("retry_synopsis").assertExists()
    }
    @Test fun `old backups with retired GitHub setting remain valid but cannot export or restore updater configuration`() {
        val old = PortablePreference("github_repo", "string", "someone/repository")
        val theme = PortablePreference("theme_mode", "string", "LIGHT")
        PortablePreferences.validate(listOf(old, theme))
        val prefs = mutablePreferencesOf()
        PortablePreferences.put(prefs, old); PortablePreferences.put(prefs, theme)
        assertNull(prefs[stringPreferencesKey("github_repo")])
        assertEquals("LIGHT", prefs[stringPreferencesKey("theme_mode")])
        prefs[stringPreferencesKey("github_repo")] = "old/value"
        assertTrue(PortablePreferences.export(prefs, emptySet()).none { it.key == "github_repo" })
    }
}
