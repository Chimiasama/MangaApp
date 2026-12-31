package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.source.ChapterModel
import com.example.ui.screens.ChapterDisplayEntry
import com.example.ui.screens.ChapterGroupHeader
import com.example.ui.screens.ChapterRowItem
import com.example.ui.screens.UnavailableChapterGroupHeader
import com.example.ui.screens.buildChapterDisplayEntries
import com.example.ui.screens.getChunkTitle
import com.example.ui.theme.MangaReaderTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DmcaVisualScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private fun buildSampleChapters(): List<ChapterModel> {
        val available = (389 downTo 386).map { num ->
            ChapterModel(
                id = "avail-$num",
                title = "Capítulo $num",
                chapterUrl = "https://api.mangadex.org/chapter/avail-$num",
                chapterNumber = num.toFloat(),
                dateUpload = "2026-02-22",
                language = "pt-br",
                isUnavailable = false
            )
        }
        val removed = (332 downTo 1).map { num ->
            ChapterModel(
                id = "dmca-$num",
                title = "Capítulo $num",
                chapterUrl = "https://api.mangadex.org/chapter/dmca-$num",
                chapterNumber = num.toFloat(),
                dateUpload = "2020-04-15",
                language = "pt-br",
                isUnavailable = true
            )
        }
        return available + removed
    }

    @Test
    fun dmca_blocks_collapsed_and_expanded_render_correctly() {
        val chapters = buildSampleChapters()
        val entries = buildChapterDisplayEntries(chapters, chunkSize = 50)
        assertEquals(2, entries.size)
        assertTrue(entries[0] is ChapterDisplayEntry.AvailableChunk)
        assertTrue(entries[1] is ChapterDisplayEntry.UnavailableGroup)

        var dmcaExpanded by mutableStateOf(false)

        compose.setContent {
            MangaReaderTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.padding(vertical = 12.dp)) {
                        entries.forEach { entry ->
                            when (entry) {
                                is ChapterDisplayEntry.AvailableChunk -> {
                                    ChapterGroupHeader(
                                        groupTitle = getChunkTitle(entry.chapters, false, entry.chunkIndex, entry.totalChunks),
                                        chapterCount = entry.chapters.size,
                                        isExpanded = true,
                                        hasReadingProgress = false,
                                        allDownloaded = false,
                                        isSelectionMode = false,
                                        allSelectedInGroup = false,
                                        onToggleExpand = {},
                                        onToggleSelectGroup = {}
                                    )
                                    entry.chapters.take(2).forEach { ch ->
                                        ChapterRowItem(
                                            chapter = ch,
                                            isCurrentReading = false,
                                            isRead = false,
                                            onToggleRead = {},
                                            downloadRecord = null,
                                            isSelectionMode = false,
                                            isSelected = false,
                                            onToggleSelect = {},
                                            onChapterClick = {},
                                            onLongPress = {},
                                            onDownloadChapter = {},
                                            onDeleteDownload = {}
                                        )
                                    }
                                }

                                is ChapterDisplayEntry.UnavailableGroup -> {
                                    UnavailableChapterGroupHeader(
                                        chapters = entry.chapters,
                                        isExpanded = dmcaExpanded,
                                        onToggleExpand = { dmcaExpanded = !dmcaExpanded }
                                    )
                                    if (dmcaExpanded) {
                                        entry.chapters.take(3).forEach { ch ->
                                            ChapterRowItem(
                                                chapter = ch,
                                                isCurrentReading = false,
                                                isRead = false,
                                                onToggleRead = {},
                                                downloadRecord = null,
                                                isSelectionMode = false,
                                                isSelected = false,
                                                onToggleSelect = {},
                                                onChapterClick = {},
                                                onLongPress = {},
                                                onDownloadChapter = {},
                                                onDeleteDownload = {}
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val collapsedFile = java.io.File("build/outputs/roborazzi/dmca-collapsed.png")
        collapsedFile.parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(filePath = collapsedFile.path)

        compose.onNodeWithTag("dmca_group_header_Capítulos 332 a 1").performClick()
        compose.waitForIdle()

        val expandedFile = java.io.File("build/outputs/roborazzi/dmca-expanded.png")
        compose.onRoot().captureRoboImage(filePath = expandedFile.path)
    }
}
