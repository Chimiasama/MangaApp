package com.example

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.local.DownloadEntity
import com.example.ui.screens.LibraryScreen
import com.example.ui.theme.MangaReaderTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadBatchScreenTest {
    @get:Rule val compose = createComposeRule()
    @Test fun `interval and all selection require confirmation before deletion`() {
        val rows = (80..84).map { n -> DownloadEntity("$n", "Capítulo $n", "c:$n", "book", "Livro", "", "mangadash", downloadState = DownloadEntity.STATE_COMPLETED) }
        var deleted = emptyList<String>()
        compose.setContent { MangaReaderTheme { Surface { LibraryScreen(
            favorites = emptyList(), history = emptyList(), downloads = rows, requestedTab = 3,
            onMangaClick = {}, onContinueReading = {}, onReadDownloadedChapter = { _, _ -> }, onDeleteDownload = {},
            onDeleteDownloads = { deleted = it }) } } }
        compose.onNodeWithTag("select_downloads").performClick()
        compose.onNodeWithTag("select_range_${"book".hashCode()}").performScrollTo().performClick()
        compose.onNodeWithTag("select_download_83").performScrollTo().performClick()
        compose.onNodeWithTag("select_download_81").performScrollTo().performClick()
        compose.onNodeWithText("3 selecionados").assertExists()
        compose.onNodeWithTag("delete_selected_downloads").performClick()
        compose.runOnIdle { assertTrue(deleted.isEmpty()) }
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithTag("select_all_downloads").performClick()
        compose.onNodeWithText("5 selecionados").assertExists()
        compose.onNodeWithTag("delete_selected_downloads").performClick()
        compose.onNodeWithTag("confirm_delete_downloads").performClick()
        compose.runOnIdle { assertEquals(rows.map { it.chapterId }.toSet(), deleted.toSet()) }
    }
}
