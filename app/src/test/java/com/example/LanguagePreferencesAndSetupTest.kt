package com.example

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.ChapterDownloadManager
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.source.MangaModel
import com.example.ui.components.LanguageSetupDialog
import com.example.ui.screens.MangaDetailScreen
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.MangaDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LanguagePreferencesAndSetupTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `first-run popup starts with pt-br, accepts es, and prevents zero selection`() {
        var confirmed: Set<String>? = null
        compose.setContent {
            MangaReaderTheme {
                Surface {
                    LanguageSetupDialog(
                        initialSelection = setOf("pt-br"),
                        onConfirm = { confirmed = it }
                    )
                }
            }
        }
        compose.onNodeWithTag("language_setup_dialog").assertIsDisplayed()
        // Trying to uncheck the only active language keeps pt-br selected
        compose.onNodeWithTag("setup_lang_pt-br").performClick()
        compose.onNodeWithTag("setup_lang_es").performClick()
        compose.onNodeWithTag("setup_lang_confirm").performClick()
        compose.runOnIdle {
            assertEquals(setOf("pt-br", "es"), confirmed)
        }
    }

    @Test
    fun `repository hides English-only sources when only pt-br and es are enabled`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val downloadDao = MangaRepositoryTest.FakeDownloadDao()
        val repo = MangaRepository(
            mangaDao = MangaRepositoryTest.FakeMangaDao(),
            progressDao = MangaRepositoryTest.FakeProgressDao(),
            downloadDao = downloadDao,
            readingSessionDao = MangaRepositoryTest.FakeReadingSessionDao(),
            downloadManager = ChapterDownloadManager(context, downloadDao),
            preferencesRepository = UserPreferencesRepository(context)
        )
        repo.updateEnabledLanguages(setOf("pt-br", "es"))
        val ids = repo.getAvailableSources().map { it.id }.toSet()
        assertFalse("atsumaru must be hidden", "atsumaru" in ids)
        assertFalse("weebcentral must be hidden", "weebcentral" in ids)
        assertTrue("mangadex must stay", "mangadex" in ids)
        assertTrue("leercapitulo must stay", "leercapitulo" in ids)
        assertTrue("geasscomics must stay", "geasscomics" in ids)
        assertTrue("mangadash must stay", "mangadash" in ids)
        assertTrue("mangaflix must stay", "mangaflix" in ids)
    }

    @Test
    fun `empty chapters in pt-br explain the cause and suggest enabled Spanish only`() {
        var switchedTo: String? = null
        val manga = MangaModel("https://api.mangadex.org/manga/frieren", "frieren", "Sousou no Frieren", "", sourceId = "mangadex")
        compose.setContent {
            MangaReaderTheme {
                Surface {
                    MangaDetailScreen(
                        state = MangaDetailUiState(manga = manga, chapters = emptyList(), isLoading = false, chapterLanguage = "pt-br"),
                        downloads = emptyList(),
                        selectedLanguage = "pt-br",
                        enabledLanguages = setOf("pt-br", "es"),
                        onLanguageSelected = { switchedTo = it },
                        onBack = {},
                        onToggleFavorite = {},
                        onChapterClick = {},
                        onDownloadChapter = {},
                        onDeleteDownload = {}
                    )
                }
            }
        }
        compose.onNodeWithTag("filter_chip_en").assertDoesNotExist()
        compose.onNodeWithTag("filter_chip_it").assertDoesNotExist()
        compose.onNodeWithText("Nenhum capítulo disponível em Português nesta fonte.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("empty_try_lang_es").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals("es", switchedTo)
        }
    }
}
