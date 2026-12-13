package com.example

import android.content.Context
import androidx.lifecycle.*
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.unit.IntRect
import com.example.data.download.ChapterDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.data.synopsis.PortugueseSynopsis
import com.example.source.MangaModel
import com.example.ui.viewmodel.MangaViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SynopsisViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: MangaRepository
    private val store = ViewModelStore()
    private val manga = MangaModel("/obra", "1", "Uma obra", "", sourceId = "fixture")
    @Before fun prepare() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repository = MangaRepository(db.mangaDao(), db.progressDao(), db.downloadDao(), db.readingSessionDao(),
            ChapterDownloadManager(context, db.downloadDao()), UserPreferencesRepository(context), db.chapterDao(), db.bookmarkDao())
        repository.clearSources()
    }
    @After fun close() { store.clear(); db.close(); Dispatchers.resetMain() }
    private fun model(loader: suspend (MangaModel) -> PortugueseSynopsis) = ViewModelProvider(store, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MangaViewModel(repository, loadBrowseOnInit = false, synopsisLoader = loader) as T
    })[MangaViewModel::class.java]

    @Test fun `closing preview cannot reopen it when an old lookup finishes`() = runBlocking {
        val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); val finished = CompletableDeferred<Unit>()
        val vm = model {
            withContext(NonCancellable) {
                started.complete(Unit); release.await(); finished.complete(Unit)
                PortugueseSynopsis("Uma sinopse.", "MyAnimeList", true)
            }
        }
        vm.openSynopsis(manga, IntRect.Zero)
        withTimeout(10_000) { started.await() }
        assertTrue(vm.synopsisPreview.value.loading)
        vm.closeSynopsis(); release.complete(Unit)
        withTimeout(10_000) { finished.await() }; delay(50)
        assertNull(vm.synopsisPreview.value.manga); assertNull(vm.synopsisPreview.value.synopsis)
    }
    @Test fun `missing model offers a download instead of a generic connection failure`() = runBlocking {
        val vm = model { throw com.example.data.synopsis.TranslationModelRequiredException() }
        vm.openSynopsis(manga, IntRect.Zero)
        val result = withTimeout(10_000) { vm.synopsisPreview.first { it.needsTranslationModel } }
        assertFalse(result.loading); assertNull(result.synopsis)
        assertTrue(result.error!!.contains("Baixe o tradutor"))
    }
    @Test fun `failed preview exposes Portuguese retry and retry loads the same cover`() = runBlocking {
        var attempts = 0
        val vm = model {
            if (++attempts == 1) throw IOException("English transport error")
            PortugueseSynopsis("Uma sinopse em português.", "MyAnimeList", true)
        }
        vm.openSynopsis(manga, IntRect(1,2,3,4))
        val failed = withTimeout(10_000) { vm.synopsisPreview.first { it.error != null } }
        assertFalse(failed.error!!.contains("English")); assertNull(failed.synopsis)
        vm.retrySynopsis()
        val result = withTimeout(10_000) { vm.synopsisPreview.first { it.synopsis != null } }
        assertEquals(manga, result.manga); assertEquals(IntRect(1,2,3,4), result.anchor)
        assertEquals("Uma sinopse em português.", result.synopsis!!.text)
    }
}
