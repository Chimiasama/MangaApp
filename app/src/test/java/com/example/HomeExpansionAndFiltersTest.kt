package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.home.HOME_CAROUSEL_LIMIT_STEPS
import com.example.home.HomeQuickFilters
import com.example.home.HomeSection
import com.example.home.HomeSections
import com.example.home.nextHomeCarouselLimit
import com.example.source.CatalogFilters
import com.example.source.GenreCarouselSection
import com.example.source.MangaModel
import com.example.ui.screens.HomeScreen
import com.example.ui.viewmodel.HomeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeExpansionAndFiltersTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun carouselLimitStepsAdvanceFrom30To500AndPersistInHomeSections() {
        assertEquals(listOf(50, 100, 150, 200, 250, 300, 350, 400, 450, 500), HOME_CAROUSEL_LIMIT_STEPS)
        assertEquals(50, nextHomeCarouselLimit(20))
        assertEquals(50, nextHomeCarouselLimit(30))
        assertEquals(50, nextHomeCarouselLimit(40))
        assertEquals(100, nextHomeCarouselLimit(50))
        assertEquals(150, nextHomeCarouselLimit(100))
        assertEquals(200, nextHomeCarouselLimit(150))
        assertEquals(250, nextHomeCarouselLimit(200))
        assertEquals(300, nextHomeCarouselLimit(250))
        assertEquals(350, nextHomeCarouselLimit(300))
        assertEquals(400, nextHomeCarouselLimit(350))
        assertEquals(450, nextHomeCarouselLimit(400))
        assertEquals(500, nextHomeCarouselLimit(450))
        assertNull(nextHomeCarouselLimit(500))

        val section = HomeSection("expanded", "Populares", itemCount = 350)
        val roundTrip = HomeSections.decode(HomeSections.encode(listOf(section)))
        assertEquals(350, roundTrip.single().itemCount)
    }

    @Test
    fun includeAndExcludeFiltersRejectWorksMatchingBothTags() {
        val filters = CatalogFilters(
            included = setOf("public:seinen"),
            excluded = setOf("genre:horror")
        )
        val homeFilters = HomeQuickFilters(catalogFilters = filters)
        assertTrue(homeFilters.isActive)

        val seinenDrama = MangaModel(
            url = "u1", id = "1", title = "Seinen Drama", coverUrl = "",
            genres = listOf("Seinen", "Drama"), sourceId = "mangadex"
        )
        val seinenHorror = MangaModel(
            url = "u2", id = "2", title = "Seinen Horror", coverUrl = "",
            genres = listOf("Seinen", "Horror"), sourceId = "mangadex"
        )
        val shounenDrama = MangaModel(
            url = "u3", id = "3", title = "Shounen Drama", coverUrl = "",
            genres = listOf("Shounen", "Drama"), sourceId = "mangadex"
        )

        assertTrue(homeFilters.matches(seinenDrama))
        assertFalse(homeFilters.matches(seinenHorror))
        assertFalse(homeFilters.matches(shounenDrama))
        assertEquals(filters, homeFilters.catalogRequest(HomeSection().filters).filters)
        assertEquals(filters, homeFilters.searchRequest().filters)
    }

    @Test
    fun homeScreenShowsInlineVerMaisAndAdvancedIncludeExcludeSheet() {
        var expandedId: String? = null
        var updatedFilters: HomeQuickFilters? = null
        val item = MangaModel("u1", "m1", "Obra Teste", "", genres = listOf("Seinen"), sourceId = "mangadex")
        val state = HomeUiState(
            sections = listOf(
                GenreCarouselSection(
                    id = "highlights",
                    title = "Destaques",
                    genreKey = "all",
                    items = listOf(item),
                    displayLimit = 30,
                    hasMore = true
                )
            ),
            isLoading = false,
            quickFilters = HomeQuickFilters(
                catalogFilters = CatalogFilters(
                    included = setOf("public:seinen"),
                    excluded = setOf("genre:horror")
                )
            )
        )

        compose.setContent {
            MaterialTheme {
                HomeScreen(
                    state = state,
                    favorites = emptySet(),
                    onMangaClick = {},
                    onFavoriteToggle = {},
                    onMore = { expandedId = it },
                    onRefresh = {},
                    onQuickFiltersChanged = { updatedFilters = it }
                )
            }
        }

        // Active include/exclude chips appear clearly on Home
        compose.onNodeWithTag("home_active_rules_row").assertExists()
        compose.onNodeWithText("+ Seinen").assertExists()
        compose.onNodeWithText("− Terror").assertExists()

        // Inline Ver mais invokes callback with section id
        compose.onNodeWithTag("carousel_more_highlights").performClick()
        assertEquals("highlights", expandedId)

        // Advanced filter sheet opens on Home and exposes tri-state hint
        compose.onNodeWithTag("home_open_filters_button").performClick()
        compose.onNodeWithTag("filter_tristate_hint").assertExists()
        compose.onNodeWithTag("home_filters_sheet_apply").performClick()
        assertEquals(state.quickFilters.classifications, updatedFilters?.classifications)
    }
}
