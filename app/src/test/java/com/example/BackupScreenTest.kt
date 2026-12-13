package com.example

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.backup.BackupSummary
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.BackupUiState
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
class BackupScreenTest {
    @get:Rule val compose = createComposeRule()
    @Test fun `settings expose save and restore with an explicit preview and cancellation before applying`() {
        var state by mutableStateOf(BackupUiState())
        var saved = 0
        var applied = 0
        val summary = BackupSummary(1000, 2, 3, 10, 1)
        compose.setContent { MangaReaderTheme { Surface { SettingsScreen(
            state = SettingsUiState(), onSaveRulesJson = {}, backupState = state,
            onSaveBackup = { saved++ }, onOpenBackup = { state = state.copy(preview = summary) },
            onCancelBackupRestore = { state = BackupUiState() }, onRestoreBackup = { applied++; state = BackupUiState() }) } } }
        compose.onNodeWithTag("disclosure_Backup e restauração").performScrollTo().performClick()
        compose.onNodeWithTag("save_user_backup").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, saved) }
        compose.onNodeWithTag("open_user_backup").performScrollTo().performClick()
        compose.onNodeWithTag("confirm_restore_backup").assertExists()
        compose.runOnIdle { assertEquals(0, applied) }
        compose.onNodeWithText("Cancelar").performClick()
        compose.runOnIdle { assertEquals(0, applied) }
        compose.onNodeWithTag("open_user_backup").performScrollTo().performClick()
        compose.onNodeWithTag("confirm_restore_backup").performClick()
        compose.runOnIdle { assertEquals(1, applied) }
    }
    @Test fun `library has four tabs and an old statistics request falls back to an existing tab`() {
        compose.setContent { MangaReaderTheme { Surface { LibraryScreen(
            favorites = emptyList(), history = emptyList(), downloads = emptyList(), requestedTab = 4,
            onMangaClick = {}, onContinueReading = {}, onReadDownloadedChapter = { _, _ -> }, onDeleteDownload = {}) } } }
        compose.onNodeWithTag("library_tab_4").assertDoesNotExist()
        compose.onNodeWithText("Estatísticas").assertDoesNotExist()
        compose.onNodeWithText("Nenhum capítulo baixado").assertExists()
    }
}
