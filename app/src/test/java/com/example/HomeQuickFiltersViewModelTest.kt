package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.ChapterDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.home.HomeQuickFilters
import com.example.source.*
import com.example.ui.viewmodel.MangaViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeQuickFiltersViewModelTest {
    @Test fun `home queries chapter language and filters before carousel limits with all choices retained`() = runBlocking {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val store = ViewModelStore()
        try {
            val repository = MangaRepository(db.mangaDao(), db.progressDao(), db.downloadDao(), db.readingSessionDao(),
                ChapterDownloadManager(context, db.downloadDao()), UserPreferencesRepository(context), db.chapterDao(), db.bookmarkDao())
            val requests = mutableListOf<Pair<String, CatalogFilters>>()
            val target = MangaModel("target", "target", "Romance alvo", "", genres = listOf("Romance", "Shounen"),
                sourceId = "home-fixture", originalLanguage = "ja")
            repository.registerSource(object : MangaSource {
                override val id = "home-fixture"
                override val name = "Teste"
                override val baseUrl = "https://example.test"
                override val isNsfw = false
                override val lang = "en"
                override val supportsNativeCatalogFiltering = true
                override suspend fun getFilteredCatalog(query: String, language: String, yearRange: String, filters: CatalogFilters): List<MangaModel> {
                    requests += language to filters
                    return (1..30).map { target.copy(id = "$it", url = "$it", genres = listOf("Action")) } +
                        target + target.copy(id = "wrong-source", url = "other", sourceId = "other")
                }
                override suspend fun getPopularManga() = emptyList<MangaModel>()
                override suspend fun searchManga(query: String) = emptyList<MangaModel>()
                override suspend fun getMangaDetails(mangaUrl: String) = target
                override suspend fun getChapters(mangaUrl: String) = emptyList<ChapterModel>()
                override suspend fun getPages(chapterUrl: String) = emptyList<String>()
            })
            val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MangaViewModel(repository, loadBrowseOnInit = false, loadHomeOnInit = false) as T
            })[MangaViewModel::class.java]
            val filters = HomeQuickFilters("home-fixture", "en", "genre:romance")
            vm.updateHomeQuickFilters(filters)
            main.scheduler.advanceTimeBy(300)
            main.scheduler.runCurrent()
            val state = withTimeout(10_000) { vm.homeUiState.first { !it.isLoading } }
            assertEquals(filters, state.quickFilters)
            assertEquals(listOf("target"), state.sections.flatMap { it.items }.map { it.id })
            assertEquals(listOf("en" to CatalogFilters(included = setOf("genre:romance"))), requests)
            // Clearing quick genre preserves each carousel's own configured filters (e.g. Shounen)
            // while sections without matching results stay empty (no Room cache leak).
            vm.updateHomeQuickFilters(filters.copy(genreId = null))
            main.scheduler.advanceTimeBy(300)
            main.scheduler.runCurrent()
            val refreshed = withTimeout(10_000) { vm.homeUiState.first { !it.isLoading } }
            assertEquals(filters.copy(genreId = null), refreshed.quickFilters)
            assertEquals(listOf("shounen"), refreshed.sections.map { it.id })
            assertEquals(listOf("target"), refreshed.sections.single().items.map { it.id })
            assertNull(refreshed.error)
        } finally {
            store.clear()
            db.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun `empty filtered carousel stays visible with source message instead of disappearing`() = runBlocking {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val store = ViewModelStore()
        try {
            val repository = MangaRepository(db.mangaDao(), db.progressDao(), db.downloadDao(), db.readingSessionDao(),
                ChapterDownloadManager(context, db.downloadDao()), UserPreferencesRepository(context), db.chapterDao(), db.bookmarkDao())
            val popular = MangaModel("pop1", "pop1", "Obra Popular", "", sourceId = "empty-filter-fixture")
            repository.registerSource(object : MangaSource {
                override val id = "empty-filter-fixture"
                override val name = "FonteTeste"
                override val baseUrl = "https://example.test"
                override val isNsfw = false
                override val lang = "pt-br"
                override val supportsNativeCatalogFiltering = true
                override fun unsupportedFilterMessage(filters: CatalogFilters, language: String): String? =
                    if ("public:shounen" in filters.included) "A FonteTeste não disponibiliza o filtro \"Shounen\" na listagem." else null
                override suspend fun getFilteredCatalog(query: String, language: String, yearRange: String, filters: CatalogFilters) = emptyList<MangaModel>()
                override suspend fun getPopularManga() = listOf(popular)
                override suspend fun searchManga(query: String) = emptyList<MangaModel>()
                override suspend fun getMangaDetails(mangaUrl: String) = popular
                override suspend fun getChapters(mangaUrl: String) = emptyList<ChapterModel>()
                override suspend fun getPages(chapterUrl: String) = emptyList<String>()
            })
            val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MangaViewModel(repository, loadBrowseOnInit = false, loadHomeOnInit = false) as T
            })[MangaViewModel::class.java]
            vm.updateHomeQuickFilters(HomeQuickFilters("empty-filter-fixture", "pt-br"))
            main.scheduler.advanceTimeBy(300)
            main.scheduler.runCurrent()
            val state = withTimeout(10_000) { vm.homeUiState.first { !it.isLoading } }
            val shounen = state.sections.find { it.id == "shounen" }
            assertNotNull("Filtered section should stay visible with emptyMessage", shounen)
            assertTrue(shounen!!.items.isEmpty())
            assertFalse(shounen.hasMore)
            assertEquals("A FonteTeste não disponibiliza o filtro \"Shounen\" na listagem.", shounen.emptyMessage)
        } finally {
            store.clear()
            db.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun `home requests exact carousel itemCount and expand fetches only the missing delta`() = runBlocking {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val store = ViewModelStore()
        try {
            val repository = MangaRepository(db.mangaDao(), db.progressDao(), db.downloadDao(), db.readingSessionDao(),
                ChapterDownloadManager(context, db.downloadDao()), UserPreferencesRepository(context), db.chapterDao(), db.bookmarkDao())
            val pageCalls = mutableListOf<Triple<String, Int, Int>>() // (kind, limit, offset)
            fun makeItems(prefix: String, offset: Int, count: Int) = (offset until offset + count).map { i ->
                MangaModel(
                    url = "https://example.test/$prefix/$i",
                    id = "$prefix-$i",
                    title = "$prefix $i",
                    coverUrl = "",
                    genres = if (prefix == "shounen") listOf("Shounen") else emptyList(),
                    sourceId = "delta-fixture"
                )
            }
            repository.registerSource(object : MangaSource {
                override val id = "delta-fixture"
                override val name = "DeltaTeste"
                override val baseUrl = "https://example.test"
                override val isNsfw = false
                override val lang = "pt-br"
                override val supportsNativeCatalogFiltering = true
                override suspend fun getPopularManga() = error("Should use getPopularMangaPage")
                override suspend fun getPopularMangaPage(language: String, limit: Int, offset: Int): List<MangaModel> {
                    pageCalls += Triple("popular", limit, offset)
                    return makeItems("pop", offset, limit)
                }
                override suspend fun getFilteredCatalog(query: String, language: String, yearRange: String, filters: CatalogFilters) =
                    error("Should use getFilteredCatalogPage")
                override suspend fun getFilteredCatalogPage(
                    query: String, language: String, yearRange: String, filters: CatalogFilters, limit: Int, offset: Int
                ): List<MangaModel> {
                    pageCalls += Triple("filtered", limit, offset)
                    return makeItems("shounen", offset, limit)
                }
                override suspend fun searchManga(query: String) = emptyList<MangaModel>()
                override suspend fun getMangaDetails(mangaUrl: String) = makeItems("pop", 0, 1).single()
                override suspend fun getChapters(mangaUrl: String) = emptyList<ChapterModel>()
                override suspend fun getPages(chapterUrl: String) = emptyList<String>()
            })
            val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MangaViewModel(repository, loadBrowseOnInit = false, loadHomeOnInit = false) as T
            })[MangaViewModel::class.java]
            vm.updateHomeQuickFilters(HomeQuickFilters("delta-fixture", "pt-br"))
            main.scheduler.advanceTimeBy(300)
            main.scheduler.runCurrent()
            val initial = withTimeout(10_000) { vm.homeUiState.first { !it.isLoading } }

            // Default carousels have itemCount = 20 -> must request limit=20 (not 50 or 100)
            assertEquals(
                listOf(Triple("popular", 20, 0), Triple("filtered", 20, 0)),
                pageCalls
            )
            assertEquals(20, initial.sections.first { it.id == "shounen" }.items.size)

            // Expand Shounen (20 -> 50): must fetch only the missing 30 starting at offset 20
            pageCalls.clear()
            vm.expandHomeSection("shounen")
            val afterFirstExpand = withTimeout(10_000) {
                vm.homeUiState.first { s -> s.sections.firstOrNull { it.id == "shounen" }?.let { !it.isLoadingMore && it.items.size == 50 } == true }
            }
            assertEquals(listOf(Triple("filtered", 30, 20)), pageCalls)
            assertEquals(50, afterFirstExpand.sections.first { it.id == "shounen" }.items.size)

            // Expand Shounen again (50 -> 100): must fetch only the missing 50 starting at offset 50
            pageCalls.clear()
            vm.expandHomeSection("shounen")
            val afterSecondExpand = withTimeout(10_000) {
                vm.homeUiState.first { s -> s.sections.firstOrNull { it.id == "shounen" }?.let { !it.isLoadingMore && it.items.size == 100 } == true }
            }
            assertEquals(listOf(Triple("filtered", 50, 50)), pageCalls)
            assertEquals(100, afterSecondExpand.sections.first { it.id == "shounen" }.items.size)
        } finally {
            store.clear()
            db.close()
            Dispatchers.resetMain()
        }
    }
}
