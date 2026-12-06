package com.example

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.*
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.ChapterDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.ui.MangaApp
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.MangaViewModel
import com.example.ui.viewmodel.SettingsViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadNotificationNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `notification request opens download tab on cold UI and from another screen`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val store = ViewModelStore()
        val prefs = UserPreferencesRepository(context)
        val repository = MangaRepository(db.mangaDao(), db.progressDao(), db.downloadDao(), db.readingSessionDao(),
            ChapterDownloadManager(context, db.downloadDao()), prefs, db.chapterDao(), db.bookmarkDao())
        repository.clearSources()
        val provider = ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                when (modelClass) {
                    MangaViewModel::class.java -> MangaViewModel(repository, loadBrowseOnInit = false, loadHomeOnInit = false)
                    else -> SettingsViewModel(repository, prefs)
                } as T
        })
        var request by mutableLongStateOf(1L)
        var favoriteRequest by mutableLongStateOf(0L)
        try {
            compose.setContent { MangaReaderTheme { MangaApp(provider[MangaViewModel::class.java], provider[SettingsViewModel::class.java], request, favoriteRequest) } }
            compose.onNodeWithTag("library_screen").assertIsDisplayed()
            compose.onNodeWithText("Nenhum capítulo baixado").assertExists()
            compose.onNodeWithTag("nav_item_settings").performClick()
            compose.onNodeWithTag("settings_screen").assertIsDisplayed()
            compose.runOnIdle { favoriteRequest++ }
            compose.onNodeWithText("Sua biblioteca está vazia").assertExists()
            compose.onNodeWithTag("nav_item_settings").performClick()
            compose.runOnIdle { request++ }
            compose.onNodeWithTag("library_screen").assertIsDisplayed()
            compose.onNodeWithText("Nenhum capítulo baixado").assertExists()
        } finally { store.clear(); db.close() }
    }
}
