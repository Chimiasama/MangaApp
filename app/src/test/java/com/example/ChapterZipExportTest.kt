package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.ChapterZipExporter
import com.example.data.download.CreateZipDocumentContract
import com.example.data.download.OpenZipFolderTreeContract
import com.example.data.local.DownloadEntity
import com.example.source.MangaModel
import com.example.ui.components.ExportZipDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MangaDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.ExportZipUiState
import com.example.ui.viewmodel.MangaDetailUiState
import com.example.ui.viewmodel.SettingsUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChapterZipExportTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `bundles single and multiple chapters into ordered zip entries`() {
        val ch1Dir = tempFolder.newFolder("ch1")
        File(ch1Dir, "page_0.jpg").writeBytes(byteArrayOf(1, 2, 3))
        File(ch1Dir, "page_1.jpg").writeBytes(byteArrayOf(4, 5, 6, 7))
        File(ch1Dir, "page_2.part").writeBytes(byteArrayOf(9, 9))

        val ch2Dir = tempFolder.newFolder("ch10")
        File(ch2Dir, "page_0.jpg").writeBytes(byteArrayOf(8, 9, 10))

        val ch2PendingDir = tempFolder.newFolder("ch2_pending")
        File(ch2PendingDir, "page_0.jpg").writeBytes(byteArrayOf(11))

        val downloads = listOf(
            DownloadEntity(
                chapterId = "ch10",
                chapterTitle = "[PT-BR] Capítulo 10",
                chapterUrl = "u10",
                mangaUrl = "manga1",
                mangaTitle = "One: Piece?",
                mangaCoverUrl = "",
                sourceId = "mangadex",
                totalPages = 1,
                downloadedPagesCount = 1,
                localPath = ch2Dir.absolutePath,
                downloadState = DownloadEntity.STATE_COMPLETED
            ),
            DownloadEntity(
                chapterId = "ch1",
                chapterTitle = "[PT-BR] Capítulo 1",
                chapterUrl = "u1",
                mangaUrl = "manga1",
                mangaTitle = "One: Piece?",
                mangaCoverUrl = "",
                sourceId = "mangadex",
                totalPages = 2,
                downloadedPagesCount = 2,
                localPath = ch1Dir.absolutePath,
                downloadState = DownloadEntity.STATE_COMPLETED
            ),
            DownloadEntity(
                chapterId = "ch2",
                chapterTitle = "Capítulo 2",
                chapterUrl = "u2",
                mangaUrl = "manga1",
                mangaTitle = "One: Piece?",
                mangaCoverUrl = "",
                sourceId = "mangadex",
                totalPages = 1,
                downloadedPagesCount = 0,
                localPath = ch2PendingDir.absolutePath,
                downloadState = DownloadEntity.STATE_DOWNLOADING
            )
        )

        val out = ByteArrayOutputStream()
        val result = ChapterZipExporter.writeChaptersToZipStream(downloads, out)

        assertEquals(2, result.chapterCount)
        assertEquals(3, result.pageCount)
        assertTrue(result.bytesWritten > 0L)

        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zipIn ->
            while (true) {
                val entry = zipIn.nextEntry ?: break
                entries[entry.name] = zipIn.readBytes()
                zipIn.closeEntry()
            }
        }

        assertEquals(
            listOf(
                "Capítulo 1/001.jpg",
                "Capítulo 1/002.jpg",
                "Capítulo 10/001.jpg"
            ),
            entries.keys.toList()
        )
        assertArrayEquals(byteArrayOf(1, 2, 3), entries["Capítulo 1/001.jpg"])
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), entries["Capítulo 1/002.jpg"])
        assertArrayEquals(byteArrayOf(8, 9, 10), entries["Capítulo 10/001.jpg"])
    }

    @Test
    fun `suggested filenames and saf contracts point to Downloads or custom folder`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val single = listOf(
            DownloadEntity(
                chapterId = "1",
                chapterTitle = "[PT-BR] Cap. 1: O Início?",
                chapterUrl = "u1",
                mangaUrl = "m1",
                mangaTitle = "Naruto / Shippuden",
                mangaCoverUrl = "",
                sourceId = "mangadex",
                downloadState = DownloadEntity.STATE_COMPLETED
            )
        )
        assertEquals("Naruto _ Shippuden - Cap. 1_ O Início.zip", ChapterZipExporter.suggestedZipFileName(single))
        assertEquals("meu_arquivo.zip", ChapterZipExporter.ensureZipExtension("meu_arquivo"))
        assertEquals("meu_arquivo.zip", ChapterZipExporter.ensureZipExtension("meu_arquivo.zip"))

        val createIntent = CreateZipDocumentContract().createIntent(context, "teste.zip")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, createIntent.action)
        assertEquals(ChapterZipExporter.ZIP_MIME_TYPE, createIntent.type)
        assertEquals("teste.zip", createIntent.getStringExtra(Intent.EXTRA_TITLE))
        val initialUri = createIntent.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        assertEquals(ChapterZipExporter.DEFAULT_DOWNLOADS_INITIAL_URI, initialUri)

        val treeIntent = OpenZipFolderTreeContract().createIntent(context, null)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, treeIntent.action)
        val treeUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload%2FMangas")
        assertEquals("Download/Mangas", ChapterZipExporter.formatSafUriLabel(context, treeUri.toString()))
    }

    @Test
    fun `library exposes zip export for individual chapters, manga groups, and multi-select`() {
        val ch1 = DownloadEntity(
            chapterId = "c1",
            chapterTitle = "Capítulo 1",
            chapterUrl = "u1",
            mangaUrl = "m1",
            mangaTitle = "Bleach",
            mangaCoverUrl = "",
            sourceId = "mangadex",
            totalPages = 12,
            downloadState = DownloadEntity.STATE_COMPLETED
        )
        val ch2 = DownloadEntity(
            chapterId = "c2",
            chapterTitle = "Capítulo 2",
            chapterUrl = "u2",
            mangaUrl = "m1",
            mangaTitle = "Bleach",
            mangaCoverUrl = "",
            sourceId = "mangadex",
            totalPages = 14,
            downloadState = DownloadEntity.STATE_COMPLETED
        )
        var exported = emptyList<DownloadEntity>()

        compose.setContent {
            MangaReaderTheme {
                Surface {
                    LibraryScreen(
                        favorites = emptyList(),
                        history = emptyList(),
                        downloads = listOf(ch1, ch2),
                        requestedTab = 3,
                        onMangaClick = {},
                        onContinueReading = {},
                        onReadDownloadedChapter = { _, _ -> },
                        onDeleteDownload = {},
                        onExportDownloads = { exported = it }
                    )
                }
            }
        }

        // Single chapter export
        compose.onNodeWithTag("export_download_c1").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("c1"), exported.map { it.chapterId }) }

        // Group export
        compose.onNodeWithTag("export_group_${"m1".hashCode()}").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(setOf("c1", "c2"), exported.map { it.chapterId }.toSet()) }

        // Batch selection export
        compose.onNodeWithTag("select_downloads").performClick()
        compose.onNodeWithTag("select_download_c2").performScrollTo().performClick()
        compose.onNodeWithTag("export_selected_downloads").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("c2"), exported.map { it.chapterId }) }
    }

    @Test
    fun `export dialog lets user edit filename, choose location via SAF, or save directly to Downloads`() {
        val ch = DownloadEntity(
            chapterId = "c1",
            chapterTitle = "Capítulo 1",
            chapterUrl = "u1",
            mangaUrl = "m1",
            mangaTitle = "Bleach",
            mangaCoverUrl = "",
            sourceId = "mangadex",
            totalPages = 12,
            downloadState = DownloadEntity.STATE_COMPLETED
        )
        var chosenLocationName: String? = null
        var directDownloadsName: String? = null
        var pickedFolder = false

        var showDialog by mutableStateOf(false)
        compose.setContent {
            MangaReaderTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Button(
                        onClick = { showDialog = true },
                        modifier = Modifier.testTag("open_export_test_dialog")
                    ) {
                        Text("Abrir")
                    }
                    if (showDialog) {
                        ExportZipDialog(
                            state = ExportZipUiState(
                                pendingChapters = listOf(ch),
                                suggestedFileName = "Bleach - Capítulo 1.zip",
                                totalChapters = 1
                            ),
                            customFolderUri = null,
                            customFolderLabel = "Downloads",
                            onChooseLocationAndSave = { chosenLocationName = it },
                            onSaveToPublicDownloads = { directDownloadsName = it },
                            onSaveToCustomFolder = {},
                            onPickCustomFolder = { pickedFolder = true },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("open_export_test_dialog").performClick()
        compose.onNodeWithTag("export_zip_dialog").assertExists()
        compose.onNodeWithTag("export_zip_filename_input").performTextReplacement("Bleach_Vol1")
        compose.onNodeWithTag("export_zip_choose_location_button").performClick()
        compose.runOnIdle { assertEquals("Bleach_Vol1.zip", chosenLocationName) }

        compose.onNodeWithTag("export_zip_direct_downloads_button").performClick()
        compose.runOnIdle { assertEquals("Bleach_Vol1.zip", directDownloadsName) }

        compose.onNodeWithTag("export_zip_pick_folder_button").performClick()
        compose.runOnIdle { assertTrue(pickedFolder) }
    }

    @Test
    fun `manga detail summary and settings storage expose zip export controls`() {
        val manga = MangaModel("m1", "m1", "Bleach", "", sourceId = "mangadex")
        val completed = DownloadEntity(
            chapterId = "c1",
            chapterTitle = "Capítulo 1",
            chapterUrl = "u1",
            mangaUrl = "m1",
            mangaTitle = "Bleach",
            mangaCoverUrl = "",
            sourceId = "mangadex",
            totalPages = 10,
            downloadState = DownloadEntity.STATE_COMPLETED
        )
        var detailExported = emptyList<DownloadEntity>()

        compose.setContent {
            MangaReaderTheme {
                Surface {
                    MangaDetailScreen(
                        state = MangaDetailUiState(manga = manga),
                        downloads = listOf(completed),
                        onBack = {},
                        onToggleFavorite = {},
                        onChapterClick = {},
                        onDownloadChapter = {},
                        onDeleteDownload = {},
                        onExportDownloadedChapters = { detailExported = it }
                    )
                }
            }
        }

        compose.onNodeWithTag("summary_export_zip").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("c1"), detailExported.map { it.chapterId }) }
    }

    @Test
    fun `settings storage disclosure shows export destination folder selector`() {
        var choseFolder = false
        var clearedFolder = false
        compose.setContent {
            MangaReaderTheme {
                Surface {
                    SettingsScreen(
                        state = SettingsUiState(
                            exportFolderUri = "content://tree/primary:Download/Mangas",
                            exportFolderLabel = "Download/Mangas"
                        ),
                        onSaveRulesJson = {},
                        onChooseExportFolder = { choseFolder = true },
                        onClearExportFolder = { clearedFolder = true }
                    )
                }
            }
        }

        compose.onNodeWithTag("disclosure_Armazenamento").performScrollTo().performClick()
        compose.onNodeWithTag("export_folder_preferences_card").performScrollTo().assertExists()
        compose.onNodeWithText("Destino: Download/Mangas", substring = true).assertExists()
        compose.onNodeWithTag("settings_choose_export_folder_button").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(choseFolder) }
        compose.onNodeWithTag("settings_clear_export_folder_button").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(clearedFolder) }
    }
}
