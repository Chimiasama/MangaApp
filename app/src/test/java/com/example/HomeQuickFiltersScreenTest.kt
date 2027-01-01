package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.example.home.HomeQuickFilters
import com.example.source.ChapterModel
import com.example.source.MangaModel
import com.example.source.MangaSource
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.HomeUiState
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
class HomeQuickFiltersScreenTest {
    @get:Rule val compose = createComposeRule()
    private val source = object : MangaSource {
        override val id = "mangadash"
        override val name = "MangaDash"
        override val baseUrl = "https://example.test"
        override val isNsfw = false
        override val lang = "pt-br"
        override suspend fun getPopularManga() = emptyList<MangaModel>()
        override suspend fun searchManga(query: String) = emptyList<MangaModel>()
        override suspend fun getMangaDetails(mangaUrl: String): MangaModel = error("Unused")
        override suspend fun getChapters(mangaUrl: String) = emptyList<ChapterModel>()
        override suspend fun getPages(chapterUrl: String) = emptyList<String>()
    }

    @Test fun `independent source and language dropdowns preserve each other without all options`() {
        var state by mutableStateOf(HomeUiState(isLoading = false))
        var changes = 0
        compose.setContent {
            MangaReaderTheme { androidx.compose.material3.Surface(
                color = androidx.compose.material3.MaterialTheme.colorScheme.background,
                contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) { HomeScreen(state, emptySet(), availableSources = listOf(source),
                onMangaClick = {}, onFavoriteToggle = {}, onMore = {}, onRefresh = {},
                onQuickFiltersChanged = { state = state.copy(quickFilters = it); changes++ }) } }
        }
        compose.onNodeWithTag("home_source_dropdown").assertTextContains("Fonte: MangaDex").performClick()
        compose.onNodeWithTag("home_filter_source_all").assertDoesNotExist()
        compose.onNodeWithTag("home_filter_source_mangadash").performClick()
        compose.runOnIdle {
            assertEquals(1, changes)
            assertEquals(HomeQuickFilters(sourceId = "mangadash", language = "pt-br"), state.quickFilters)
        }
        compose.onNodeWithTag("home_lang_dropdown").assertTextContains("Idioma: Português").performClick()
        compose.onNodeWithTag("home_filter_lang_all").assertDoesNotExist()
        compose.onNodeWithTag("home_filter_lang_en").performClick()
        compose.runOnIdle {
            assertEquals(2, changes)
            assertEquals(HomeQuickFilters(sourceId = "mangadash", language = "en"), state.quickFilters)
        }
        compose.onNodeWithTag("home_source_dropdown").assertTextContains("Fonte: MangaDash")
        compose.onNodeWithTag("home_lang_dropdown").assertTextContains("Idioma: Inglês")
        compose.onNodeWithTag("home_filters_summary").assertDoesNotExist()
        compose.onNodeWithTag("home_clear_filters").performClick()
        compose.runOnIdle { assertEquals(HomeQuickFilters("mangadex", "pt-br"), state.quickFilters) }
    }

    @Test fun `incompatible source and language shows actionable switch button`() {
        val enSource = object : MangaSource {
            override val id = "atsumaru"
            override val name = "Atsumaru"
            override val baseUrl = "https://example.test"
            override val isNsfw = false
            override val lang = "en"
            override val supportedLanguages = setOf("en")
            override suspend fun getPopularManga() = emptyList<MangaModel>()
            override suspend fun searchManga(query: String) = emptyList<MangaModel>()
            override suspend fun getMangaDetails(mangaUrl: String): MangaModel = error("Unused")
            override suspend fun getChapters(mangaUrl: String) = emptyList<ChapterModel>()
            override suspend fun getPages(chapterUrl: String) = emptyList<String>()
        }
        var state by mutableStateOf(HomeUiState(isLoading = false, quickFilters = HomeQuickFilters("atsumaru", "pt-br")))
        compose.setContent {
            MangaReaderTheme {
                androidx.compose.material3.Surface(
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                ) {
                    HomeScreen(
                        state, emptySet(), availableSources = listOf(enSource),
                        onMangaClick = {}, onFavoriteToggle = {}, onMore = {}, onRefresh = {},
                        onQuickFiltersChanged = { state = state.copy(quickFilters = it) }
                    )
                }
            }
        }
        compose.onNodeWithText("A fonte Atsumaru não possui catálogo em Português. Idioma disponível: Inglês.").assertExists()
        compose.onNodeWithTag("home_switch_supported_lang").performClick()
        compose.runOnIdle {
            assertEquals(HomeQuickFilters("atsumaru", "en"), state.quickFilters)
        }
    }

    @Test fun `empty filtered carousel remains visible with explanatory message`() {
        val state = HomeUiState(
            isLoading = false,
            sections = listOf(
                com.example.source.GenreCarouselSection(
                    id = "drama",
                    title = "Drama",
                    genreKey = "all",
                    items = emptyList(),
                    emptyMessage = "Nenhuma obra encontrada em Mangaflix para este filtro."
                )
            )
        )
        compose.setContent {
            MangaReaderTheme {
                androidx.compose.material3.Surface(
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                ) {
                    HomeScreen(
                        state = state,
                        favorites = emptySet(),
                        availableSources = listOf(source),
                        onMangaClick = {},
                        onFavoriteToggle = {},
                        onMore = {},
                        onRefresh = {},
                        markedReadUrls = setOf("https://example.test/already-read")
                    )
                }
            }
        }
        compose.onNodeWithTag("carousel_section_drama").assertExists()
        compose.onNodeWithTag("carousel_empty_drama").assertExists()
        compose.onNodeWithText("Nenhuma obra encontrada em Mangaflix para este filtro.").assertExists()
    }
}
