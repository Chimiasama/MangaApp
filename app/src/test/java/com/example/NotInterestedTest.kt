package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.MangaEntity
import com.example.data.local.ProgressEntity
import com.example.source.MangaModel
import com.example.ui.screens.LibraryScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotInterestedTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun migration12To13PreservesFavoritesAndNotInterestedSurvivesCache() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "not-interested-${java.util.UUID.randomUUID()}"
        var db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).build()
        db.mangaDao().insertManga(
            MangaEntity(
                url = "https://example.org/ignored",
                id = "ignored-1",
                title = "Obra Sem Interesse",
                coverUrl = "",
                description = "",
                sourceId = "mangadex",
                isFavorite = true
            )
        )
        db.progressDao().saveProgress(
            ProgressEntity("https://example.org/ignored", "ch-1", "Capítulo 1", "u1", 2, 18)
        )
        db.close()

        val sqlite = SQLiteDatabase.openDatabase(context.getDatabasePath(dbName).path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.execSQL("ALTER TABLE manga_favorites DROP COLUMN isNotInterested")
        sqlite.execSQL("ALTER TABLE manga_favorites DROP COLUMN notInterestedAt")
        sqlite.execSQL("ALTER TABLE chapters DROP COLUMN isUnavailable")
        sqlite.version = 12
        sqlite.close()

        db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14)
            .build()
        try {
            val migrated = db.mangaDao().getMangaByUrlSync("https://example.org/ignored")!!
            assertTrue(migrated.isFavorite)
            assertFalse(migrated.isNotInterested)
            assertEquals(0L, migrated.notInterestedAt)

            db.mangaDao().updateNotInterestedStatus(migrated.url, true, 987654L)
            assertTrue(db.mangaDao().getFavoriteMangas().first().isEmpty())
            assertTrue(db.mangaDao().getContinueReadingMangas().first().isEmpty())
            assertTrue(db.mangaDao().getMarkedReadMangas().first().isEmpty())
            assertEquals(listOf(migrated.url), db.mangaDao().getNotInterestedMangas().first().map { it.url })

            // Catalog cache refresh must preserve isNotInterested
            db.mangaDao().cacheMangaPreservingFavorite(
                migrated.copy(title = "Obra Atualizada", isFavorite = false, isNotInterested = false, notInterestedAt = 0L)
            )
            val cached = db.mangaDao().getMangaByUrlSync(migrated.url)!!
            assertTrue(cached.isFavorite)
            assertTrue(cached.isNotInterested)
            assertEquals(987654L, cached.notInterestedAt)

            // Restore brings it back
            db.mangaDao().updateNotInterestedStatus(migrated.url, false, 0L)
            assertEquals(listOf(migrated.url), db.mangaDao().getFavoriteMangas().first().map { it.url })
            assertEquals(listOf(migrated.url), db.mangaDao().getContinueReadingMangas().first().map { it.url })
            assertTrue(db.mangaDao().getNotInterestedMangas().first().isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun libraryHistoryDisplaysSeparateAlreadyReadAndNotInterestedFolders() {
        val restoredRead = mutableListOf<String>()
        val restoredIgnored = mutableListOf<String>()
        val readEntity = MangaEntity(
            url = "https://example.org/read",
            id = "read-1",
            title = "Dragon Ball",
            coverUrl = "",
            description = "",
            sourceId = "mangadex",
            isFavorite = false,
            isMarkedRead = true,
            markedReadAt = 1000L
        )
        val ignoredEntity = MangaEntity(
            url = "https://example.org/ignored",
            id = "ignored-1",
            title = "Terror Sombrio",
            coverUrl = "",
            description = "",
            sourceId = "mangadex",
            isFavorite = false,
            isNotInterested = true,
            notInterestedAt = 2000L
        )
        val activeProgress = ProgressEntity("https://example.org/active", "ch-a", "Capítulo Ativo", "u", 1, 10)
        val ignoredProgress = ProgressEntity("https://example.org/ignored", "ch-i", "Capítulo Oculto", "u", 1, 10)

        compose.setContent {
            MaterialTheme {
                LibraryScreen(
                    favorites = emptyList(),
                    history = listOf(activeProgress, ignoredProgress),
                    downloads = emptyList(),
                    requestedTab = 2,
                    markedReadMangas = listOf(readEntity),
                    notInterestedMangas = listOf(ignoredEntity),
                    onRestoreMarkedRead = { restoredRead += it },
                    onRestoreNotInterested = { restoredIgnored += it },
                    onMangaClick = {},
                    onContinueReading = {},
                    onReadDownloadedChapter = { _, _ -> },
                    onDeleteDownload = {}
                )
            }
        }

        // Active item visible, hidden progress excluded
        compose.onNodeWithText("Capítulo Ativo").assertExists()
        compose.onNodeWithText("Capítulo Oculto").assertDoesNotExist()

        // Both folders exist separately with accurate counts
        compose.onNodeWithText("Já lidos (1)").assertExists()
        compose.onNodeWithText("Sem interesse (1)").assertExists()

        // Open "Sem interesse" folder and restore item
        compose.onNodeWithTag("not_interested_folder_toggle").performClick()
        compose.onNodeWithText("Terror Sombrio").assertExists()
        compose.onNodeWithText("Dragon Ball").assertDoesNotExist()
        compose.onNodeWithTag("restore_not_interested_manga_ignored-1").performClick()
        assertEquals(listOf("https://example.org/ignored"), restoredIgnored)
        assertTrue(restoredRead.isEmpty())

        // Open "Já lidos" folder and confirm separation
        compose.onNodeWithTag("read_hidden_folder_toggle").performClick()
        compose.onNodeWithText("Dragon Ball").assertExists()
        compose.onNodeWithTag("restore_read_manga_read-1").performClick()
        assertEquals(listOf("https://example.org/read"), restoredRead)
    }
}
