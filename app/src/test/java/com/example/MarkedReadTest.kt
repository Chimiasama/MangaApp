package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.MangaEntity
import com.example.data.local.ProgressEntity
import com.example.source.GenreCarouselSection
import com.example.source.MangaModel
import com.example.ui.screens.BrowseScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.BrowseUiState
import com.example.ui.viewmodel.HomeUiState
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MarkedReadTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `migration 11 to 12 and marked read hides manga from favorites and continue reading while preserving favorite flag`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "marked-read-${java.util.UUID.randomUUID()}"
        var db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).build()
        db.mangaDao().insertManga(
            MangaEntity(
                url = "https://example.org/db",
                id = "db-1",
                title = "Dragon Ball",
                coverUrl = "",
                description = "",
                sourceId = "mangadex",
                isFavorite = true
            )
        )
        db.progressDao().saveProgress(
            ProgressEntity("https://example.org/db", "ch-1", "Capítulo 1", "u1", 3, 20)
        )
        db.close()

        val sqlite = SQLiteDatabase.openDatabase(context.getDatabasePath(dbName).path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.execSQL("ALTER TABLE manga_favorites DROP COLUMN isMarkedRead")
        sqlite.execSQL("ALTER TABLE manga_favorites DROP COLUMN markedReadAt")
        sqlite.execSQL("ALTER TABLE manga_favorites DROP COLUMN isNotInterested")
        sqlite.execSQL("ALTER TABLE manga_favorites DROP COLUMN notInterestedAt")
        sqlite.execSQL("ALTER TABLE chapters DROP COLUMN isUnavailable")
        sqlite.version = 11
        sqlite.close()

        db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14)
            .build()
        try {
            val migrated = db.mangaDao().getMangaByUrlSync("https://example.org/db")!!
            assertTrue(migrated.isFavorite)
            assertFalse(migrated.isMarkedRead)
            assertEquals(0L, migrated.markedReadAt)

            // Mark as already read
            db.mangaDao().updateMarkedReadStatus(migrated.url, true, 123456L)
            assertTrue(db.mangaDao().getFavoriteMangas().first().isEmpty())
            assertTrue(db.mangaDao().getContinueReadingMangas().first().isEmpty())
            assertEquals(listOf("https://example.org/db"), db.mangaDao().getMarkedReadMangas().first().map { it.url })

            // Catalog cache update must preserve isMarkedRead and isFavorite
            db.mangaDao().cacheMangaPreservingFavorite(
                migrated.copy(title = "Dragon Ball (Atualizado)", isFavorite = false, isMarkedRead = false, markedReadAt = 0L)
            )
            val cached = db.mangaDao().getMangaByUrlSync(migrated.url)!!
            assertTrue(cached.isFavorite)
            assertTrue(cached.isMarkedRead)
            assertEquals(123456L, cached.markedReadAt)

            // Restoring brings it back to favorites and continue reading
            db.mangaDao().updateMarkedReadStatus(migrated.url, false, 0L)
            assertEquals(listOf("https://example.org/db"), db.mangaDao().getFavoriteMangas().first().map { it.url })
            assertEquals(listOf("https://example.org/db"), db.mangaDao().getContinueReadingMangas().first().map { it.url })
            assertTrue(db.mangaDao().getMarkedReadMangas().first().isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `home and browse hide marked read mangas and expose book button`() {
        val db = MangaModel(url = "u-db", id = "db", title = "Dragon Ball", coverUrl = "", sourceId = "mangadex")
        val op = MangaModel(url = "u-op", id = "op", title = "One Piece", coverUrl = "", sourceId = "mangadex")
        var toggled: MangaModel? = null

        compose.setContent {
            MangaReaderTheme {
                Surface {
                    HomeScreen(
                        state = HomeUiState(
                            sections = listOf(GenreCarouselSection("sec", "Populares", "all", listOf(db, op))),
                            isLoading = false
                        ),
                        favorites = emptySet(),
                        markedReadUrls = setOf("u-db"),
                        onMangaClick = {},
                        onFavoriteToggle = {},
                        onMarkReadToggle = { toggled = it },
                        onMore = {},
                        onRefresh = {}
                    )
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("manga_card_db").assertDoesNotExist()
        compose.onNodeWithTag("manga_card_op").assertExists()
        compose.onNodeWithTag("mark_read_button_op").performClick()
        compose.runOnIdle { assertEquals("u-op", toggled?.url) }
    }

    @Test
    fun `browse search hides marked read items`() {
        val db = MangaModel(url = "u-db", id = "db", title = "Dragon Ball", coverUrl = "", sourceId = "mangadex")
        val naruto = MangaModel(url = "u-naruto", id = "naruto", title = "Naruto", coverUrl = "", sourceId = "mangadex")

        compose.setContent {
            MangaReaderTheme {
                Surface {
                    BrowseScreen(
                        state = BrowseUiState(
                            searchQuery = "a",
                            mangaList = listOf(db, naruto),
                            isLoading = false
                        ),
                        onMangaClick = {},
                        onFavoriteToggle = {},
                        favoriteUrls = emptySet(),
                        markedReadUrls = setOf("u-db"),
                        onMarkReadToggle = {}
                    )
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("manga_card_db").assertDoesNotExist()
        compose.onNodeWithTag("manga_card_naruto").assertExists()
        compose.onNodeWithTag("mark_read_button_naruto").assertExists()
    }

    @Test
    fun `history tab shows Já lidos folder even with empty history and restores manga`() {
        val hidden = MangaEntity(
            url = "u-db",
            id = "db",
            title = "Dragon Ball",
            coverUrl = "",
            description = "",
            sourceId = "mangadex",
            isFavorite = true,
            isMarkedRead = true,
            markedReadAt = 1000L
        )
        val hiddenProgress = ProgressEntity("u-db", "c1", "Dragon Ball Cap. 1", "u1", 5, 20)
        var restoredUrl: String? = null

        compose.setContent {
            MangaReaderTheme {
                Surface {
                    LibraryScreen(
                        favorites = emptyList(),
                        history = listOf(hiddenProgress),
                        downloads = emptyList(),
                        markedReadMangas = listOf(hidden),
                        requestedTab = 2,
                        onMangaClick = {},
                        onContinueReading = {},
                        onReadDownloadedChapter = { _, _ -> },
                        onDeleteDownload = {},
                        onRestoreMarkedRead = { restoredUrl = it }
                    )
                }
            }
        }

        compose.waitForIdle()
        // Hidden item is excluded from active history list
        compose.onNodeWithTag("history_item_c1").assertDoesNotExist()
        compose.onNodeWithText("Já lidos (1)").assertExists()

        // Expand folder and restore
        compose.onNodeWithTag("read_hidden_folder_toggle").performClick()
        compose.onNodeWithTag("read_hidden_item_db").assertExists()
        compose.onNodeWithTag("restore_read_manga_db").performClick()
        compose.runOnIdle { assertEquals("u-db", restoredUrl) }
    }
}
