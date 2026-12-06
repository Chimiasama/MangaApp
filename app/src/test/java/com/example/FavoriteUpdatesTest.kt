package com.example

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MangaEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.updates.*
import com.example.source.ChapterModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class FavoriteUpdatesTest {
    private fun manga(url: String = "book") = MangaEntity(url, url, "Livro", "", "", "mangadash")
    @Test fun `first check creates baseline later changes notify once and empty failures never erase it`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = FavoriteUpdatesStore(context)
        var time = 10_000L
        var ids = listOf("1", "2")
        var calls = 0
        var fail = false
        val notices = mutableListOf<Int>()
        val book = manga()
        suspend fun check() = checkFavoriteUpdates(store, "pt-br", { listOf(book) }, fetch = { item, language ->
            assertEquals(book.url, item.url); assertEquals("pt-br", language); calls++
            if (fail) throw java.io.IOException("offline")
            ids.map { ChapterModel(it, it, "chapter:$it", language = language) }
        }, notify = { _, snapshot -> notices += snapshot.pending.size }, now = { time }, pause = {})
        check()
        assertTrue(notices.isEmpty())
        check(); assertEquals(1, calls) // App reopen within one hour is free.
        time += 3_600_001; ids += "3"; check()
        assertEquals(listOf(1), notices)
        time += 3_600_001; check(); assertEquals(listOf(1), notices)
        store.clear(book.url, "pt-br")
        time += 3_600_001; ids = emptyList(); check()
        time += 3_600_001; fail = true; check()
        time += 3_600_001; fail = false; ids = listOf("1", "2", "3", "4"); check()
        assertEquals(listOf(1, 1), notices)
        val state = store.all().values.single()
        assertEquals(setOf("1", "2", "3", "4"), state.known)
        assertEquals(setOf("4"), state.pending)
    }
    @Test fun `language baselines are separate removal during request does not produce a notice and disabled skips network`() = runBlocking {
        val store = FavoriteUpdatesStore(ApplicationProvider.getApplicationContext<Application>())
        val book = manga("other")
        var favorite = true
        var calls = 0
        val fetch: suspend (MangaEntity, String) -> List<ChapterModel> = { _, _ -> calls++; favorite = false; listOf(ChapterModel("1", "1", "1")) }
        checkFavoriteUpdates(store, "pt-br", { if (favorite) listOf(book) else emptyList() }, fetch,
            notify = { _, _ -> fail("Removed favorites must not notify") }, pause = {})
        assertTrue(store.all().values.none { it.mangaUrl == book.url })
        favorite = true
        checkFavoriteUpdates(store, "en", { listOf(book) }, fetch, enabled = { false }, notify = { _, _ -> fail() }, pause = {})
        assertEquals(1, calls)
        val pt = FavoriteChapterSnapshot("book", "mangadex", "pt-br").received(setOf("a"))
        val en = FavoriteChapterSnapshot("book", "mangadex", "en").received(setOf("b"))
        assertNotEquals(pt.key, en.key)
        assertEquals(mapOf(pt.key to pt, en.key to en), FavoriteUpdatesStore.decode(FavoriteUpdatesStore.encode(mapOf(pt.key to pt, en.key to en))))
    }
    @Test fun `frequency is persisted constraints avoid low battery and notification opens favorites`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = UserPreferencesRepository(context)
        prefs.setFavoriteUpdateIntervalHours(24)
        assertEquals(24, prefs.favoriteUpdateIntervalHours.first())
        assertTrue(FavoriteUpdateWork.constraints().requiresBatteryNotLow())
        assertEquals(androidx.work.NetworkType.CONNECTED, FavoriteUpdateWork.constraints().requiredNetworkType)
        FavoriteUpdateNotifications.show(context, manga(), 2)
        val posted = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("2 novos capítulos disponíveis", posted.extras.getString(Notification.EXTRA_TEXT))
        assertTrue(shadowOf(posted.contentIntent).savedIntent.getBooleanExtra(FavoriteUpdateNotifications.EXTRA_OPEN_FAVORITES, false))
        FavoriteUpdateNotifications.dismiss(context, "book")
        assertTrue(shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.isEmpty())
    }
}
