package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.*
import com.example.data.local.*
import com.example.data.preferences.UserPreferencesRepository
import com.example.home.HomeSections
import com.example.ui.reader.ReaderOptions
import com.example.ui.reader.ReaderViewport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ReadingBackupTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun database() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private fun manga(url: String = "https://api.mangadex.org/manga/book") = MangaEntity(url, "book", "Livro", "https://example.test/cover.jpg", "Sinopse", "mangadex")
    private fun fileBackup(book: MangaEntity = manga()) = ReadingBackup(BACKUP_FORMAT, BACKUP_VERSION, 100, "1.4.0", mangas = listOf(book),
        progress = listOf(ProgressEntity(book.url, "chapter", "Capítulo 1", "https://api.mangadex.org/chapter/chapter", 8, 14, 37, 200)),
        chapters = listOf(ChapterEntity("chapter", book.url, "Capítulo 1", "https://api.mangadex.org/chapter/chapter", 1f, language = "it")),
        readChapters = listOf(ReadChapterEntity(book.url, "mangadex", "older", 100)),
        bookmarks = listOf(BookmarkEntity(99, book.url, book.title, chapterId = "chapter", chapterTitle = "Capítulo 1", pageIndex = 8, pageUrl = "file:///old-device/private/page.jpg", note = "Rever", timestamp = 120)))

    @Test fun `actual document round trip into an empty database restores resume position favorites marks settings and viewport`() = runBlocking {
        val old = database()
        val fresh = database()
        val prefs = UserPreferencesRepository(context)
        val book = manga("https://api.mangadex.org/manga/${UUID.randomUUID()}")
        val backup = fileBackup(book)
        val document = File(context.cacheDir, "backup-${UUID.randomUUID()}.json")
        try {
            val markedReadBook = manga("https://api.mangadex.org/manga/read-${UUID.randomUUID()}").copy(
                title = "Já Lido", isFavorite = false, isMarkedRead = true, markedReadAt = 555L,
                year = 2015, originalLanguage = "ja", status = "Completed"
            )
            val notInterestedBook = manga("https://api.mangadex.org/manga/skip-${UUID.randomUUID()}").copy(
                title = "Sem Interesse", isFavorite = false, isNotInterested = true, notInterestedAt = 777L
            )
            old.mangaDao().insertManga(book)
            old.mangaDao().insertManga(markedReadBook)
            old.mangaDao().insertManga(notInterestedBook)
            old.mangaDao().insertManga(manga("search-only").copy(isFavorite = false))
            old.chapterDao().insertChapters(backup.chapters)
            old.progressDao().saveProgress(backup.progress.single())
            old.progressDao().markChapterRead(backup.readChapters.single())
            old.bookmarkDao().insertBookmark(backup.bookmarks.single())
            old.bookmarkDao().insertBookmark(backup.bookmarks.single().copy(id = 0, isAutoBookmark = true, pageIndex = 1, timestamp = 110))
            old.bookmarkDao().insertBookmark(backup.bookmarks.single().copy(id = 0, isAutoBookmark = true, pageIndex = 8, timestamp = 130))
            old.searchHistoryDao().insertOrUpdateSearchQuery(SearchHistoryEntity(query = "Dragon Ball", timestamp = 100))
            old.downloadDao().insertDownload(DownloadEntity("download", "Capítulo", "url", book.url, book.title, "", book.sourceId,
                localPath = "/old-device/download", downloadState = DownloadEntity.STATE_COMPLETED))
            prefs.setSelectedLanguage("it")
            prefs.setThemeMode("LIGHT")
            prefs.setReaderOptions(ReaderOptions(true, 5, 2f, "compact", "top", true))
            prefs.setHomeSections(HomeSections.defaults.reversed().mapIndexed { i, s -> s.copy(position = i) })
            prefs.saveReaderViewport(book.url, ReaderViewport("chapter", 8, .42f, 2f, -.2f, .1f, "PAGED_LTR"))
            prefs.setExportTreeUri("content://old-device/no-longer-authorized")
            prefs.setConnectionDiagnosticsEnabled(true)
            val manager = ReadingBackupManager(old, prefs)
            val savedSummary = manager.save(context, Uri.fromFile(document))
            assertEquals(1, savedSummary.favorites)
            assertEquals(1, savedSummary.markedRead)
            assertEquals(1, savedSummary.notInterested)
            val bytes = document.readBytes()
            val json = bytes.toString(Charsets.UTF_8)
            assertFalse(json.contains("old-device"))
            assertFalse(json.contains("export_tree_uri"))
            assertFalse(json.contains("connection_diagnostics"))
            assertFalse(json.contains("search-only"))
            assertTrue(json.contains("isMarkedRead"))
            assertTrue(json.contains("isNotInterested"))
            val parsed = manager.read(context, Uri.fromFile(document))
            val savedPreferences = prefs.exportPortablePreferences()
            prefs.rollbackPortablePreferences(emptyList(), savedPreferences.map { it.key }.toSet())
            prefs.setExportTreeUri(null)
            prefs.setConnectionDiagnosticsEnabled(false)
            // Seed a sparse cached copy of markedReadBook to verify metadata + status merge.
            fresh.mangaDao().insertManga(markedReadBook.copy(isMarkedRead = false, markedReadAt = 0L, year = null, originalLanguage = "", status = "Unknown"))
            ReadingBackupManager(fresh, UserPreferencesRepository(context)).restore(parsed)
            assertEquals(listOf(book.url), fresh.mangaDao().getAllFavoritesSync().map { it.url })
            val restoredRead = fresh.mangaDao().getMangaByUrlSync(markedReadBook.url)!!
            assertTrue(restoredRead.isMarkedRead)
            assertEquals(555L, restoredRead.markedReadAt)
            assertEquals(2015, restoredRead.year)
            assertEquals("ja", restoredRead.originalLanguage)
            assertEquals("Completed", restoredRead.status)
            val restoredSkip = fresh.mangaDao().getMangaByUrlSync(notInterestedBook.url)!!
            assertTrue(restoredSkip.isNotInterested)
            assertEquals(777L, restoredSkip.notInterestedAt)
            assertEquals(8, fresh.progressDao().getProgressForMangaSync(book.url)!!.lastPageRead)
            assertEquals(37, fresh.progressDao().getProgressForMangaSync(book.url)!!.scrollOffset)
            assertEquals("older", fresh.progressDao().getAllReadChaptersSync().single().chapterId)
            assertEquals("it", fresh.chapterDao().getChapterByIdSync("chapter")!!.language)
            assertEquals("Rever", fresh.bookmarkDao().getAllBookmarksSync().single { !it.isAutoBookmark }.note)
            assertEquals("", fresh.bookmarkDao().getAllBookmarksSync().single { !it.isAutoBookmark }.pageUrl)
            assertEquals(8, fresh.bookmarkDao().getAllBookmarksSync().single { it.isAutoBookmark }.pageIndex)
            assertTrue(fresh.downloadDao().getAllDownloadsSync().isEmpty())
            assertEquals("it", prefs.selectedLanguage.first())
            assertEquals("LIGHT", prefs.themeMode.first())
            assertEquals(8, prefs.getReaderViewport(book.url)!!.pageIndex)
            assertEquals(.42f, prefs.getReaderViewport(book.url)!!.offsetFraction)
            assertEquals("top", prefs.readerOptions.first().sliderPosition)
            assertEquals("recent", prefs.homeSections.first().first().id)
            assertNull(prefs.exportTreeUri.first())
            assertFalse(prefs.connectionDiagnosticsEnabled.first())
            assertEquals("Dragon Ball", fresh.searchHistoryDao().getAllSearchHistorySync().single().query)
        } finally { old.close(); fresh.close(); document.delete() }
    }

    @Test fun `merge preserves newer current progress and viewport and does not duplicate or replace unrelated bookmarks or downloads`() = runBlocking {
        val db = database()
        val prefs = UserPreferencesRepository(context)
        val book = manga("merge:${UUID.randomUUID()}").copy(addedTimestamp = 100)
        val backup = fileBackup(book)
        try {
            db.mangaDao().insertManga(book.copy(isFavorite = false, addedTimestamp = 300))
            db.progressDao().saveProgress(backup.progress.single().copy(lastPageRead = 12, timestamp = 300))
            prefs.saveReaderViewport(book.url, ReaderViewport("chapter", 12, .7f))
            db.bookmarkDao().insertBookmark(backup.bookmarks.single().copy(id = 0, pageIndex = 2, pageUrl = "https://example.test/page.jpg"))
            db.downloadDao().insertDownload(DownloadEntity("local", "Capítulo", "url", book.url, book.title, "", book.sourceId))
            val incoming = backup.copy(preferences = listOf(PortablePreference(prefs.viewportBackupKey(book.url), "string",
                """{"chapter":"chapter","page":8,"offset":0.42,"scale":2,"x":0,"y":0}""")))
            val manager = ReadingBackupManager(db, prefs)
            repeat(2) { manager.restore(ReadingBackupCodec.decode(ReadingBackupCodec.encode(incoming))) }
            assertEquals(12, db.progressDao().getProgressForMangaSync(book.url)!!.lastPageRead)
            assertEquals(12, prefs.getReaderViewport(book.url)!!.pageIndex)
            assertEquals(2, db.bookmarkDao().getAllBookmarksSync().size)
            assertEquals(1, db.progressDao().getAllReadChaptersSync().size)
            assertEquals(1, db.downloadDao().getAllDownloadsSync().size)
            assertTrue(db.mangaDao().getMangaByUrlSync(book.url)!!.isFavorite)
            assertEquals(100L, db.mangaDao().getMangaByUrlSync(book.url)!!.addedTimestamp)
            db.mangaDao().cacheMangaPreservingFavorite(book.copy(isFavorite = false, title = "Catálogo atualizado"))
            assertTrue(db.mangaDao().getMangaByUrlSync(book.url)!!.isFavorite)
        } finally { db.close() }
    }

    @Test fun `newer imported progress clears an obsolete viewport when the backup has no matching viewport`() = runBlocking {
        val db = database()
        val prefs = UserPreferencesRepository(context)
        val backup = fileBackup(manga("viewport:${UUID.randomUUID()}"))
        try {
            db.progressDao().saveProgress(backup.progress.single().copy(lastPageRead = 1, timestamp = 100))
            prefs.saveReaderViewport(backup.mangas.single().url, ReaderViewport("chapter", 1))
            ReadingBackupManager(db, prefs).restore(backup)
            assertEquals(8, db.progressDao().getAllProgressSync().single().lastPageRead)
            assertNull(prefs.getReaderViewport(backup.mangas.single().url))
        } finally { db.close() }
    }

    @Test fun `late conflict rolls back all database changes before applying settings`() = runBlocking {
        val db = database()
        val prefs = UserPreferencesRepository(context)
        val existing = manga("existing")
        try {
            db.mangaDao().insertManga(existing)
            prefs.setThemeMode("DARK")
            val backup = fileBackup().copy(mangas = listOf(manga(), existing.copy(sourceId = "different")),
                preferences = listOf(PortablePreference("theme_mode", "string", "LIGHT")))
            try { ReadingBackupManager(db, prefs).restore(backup); fail("Must reject collision") } catch (_: IOException) { }
            assertEquals(listOf(existing.url), db.mangaDao().getAllCachedMangasSync().map { it.url })
            assertTrue(db.progressDao().getAllProgressSync().isEmpty())
            assertEquals("DARK", prefs.themeMode.first())
        } finally { db.close() }
    }

    @Test fun `invalid and future files unsafe preferences duplicate records path traversal and invalid pages are rejected`() {
        val valid = fileBackup()
        val bad = listOf(valid.copy(format = "other"), valid.copy(version = 99),
            valid.copy(progress = listOf(valid.progress.single().copy(lastPageRead = -1))),
            valid.copy(chapters = listOf(valid.chapters.single().copy(id = "../../db"))),
            valid.copy(mangas = valid.mangas + valid.mangas),
            valid.copy(preferences = listOf(PortablePreference("export_tree_uri", "string", "content://fake"))),
            valid.copy(preferences = listOf(PortablePreference("reader_preferred_scale", "float", "NaN"))))
        bad.forEach { b -> try { ReadingBackupCodec.encode(b); fail("Must reject invalid file") } catch (_: IOException) { } }
        listOf("{}", "not JSON", "{\"format\":\"$BACKUP_FORMAT\",\"version\":1").forEach {
            try { ReadingBackupCodec.decode(it.toByteArray()); fail("Must reject incomplete file") } catch (_: IOException) { }
        }
        try { ReadingBackupCodec.decode(ByteArray(MAX_BACKUP_BYTES + 1)); fail("Must reject oversized document") } catch (_: IOException) { }
    }
}
