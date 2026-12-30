package com.example

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import android.content.Intent
import com.example.data.download.DownloadNotifications
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import coil.Coil
import com.example.data.download.ChapterDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.ui.MangaApp
import com.example.ui.theme.MangaReaderTheme
import com.example.ui.viewmodel.MangaViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.util.ImageCacheConfig

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    private var openFavoritesRequest by mutableLongStateOf(0L)
    private var openDownloadsRequest by mutableLongStateOf(0L)

    private fun consumeDownloadIntent(intent: Intent) {
        if (intent.getBooleanExtra(com.example.data.updates.FavoriteUpdateNotifications.EXTRA_OPEN_FAVORITES, false)) {
            intent.removeExtra(com.example.data.updates.FavoriteUpdateNotifications.EXTRA_OPEN_FAVORITES)
            openFavoritesRequest++
        }
        if (intent.getBooleanExtra(DownloadNotifications.EXTRA_OPEN_DOWNLOADS, false)) {
            intent.removeExtra(DownloadNotifications.EXTRA_OPEN_DOWNLOADS)
            openDownloadsRequest++
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDownloadIntent(intent)
    }


    private val mangaRepository: MangaRepository by lazy {
        val db = AppDatabase.getDatabase(applicationContext)
        val preferencesRepository = UserPreferencesRepository(applicationContext)
        val downloadManager = ChapterDownloadManager(
            context = applicationContext,
            downloadDao = db.downloadDao()
        )
        MangaRepository(
            mangaDao = db.mangaDao(),
            progressDao = db.progressDao(),
            downloadDao = db.downloadDao(),
            readingSessionDao = db.readingSessionDao(),
            downloadManager = downloadManager,
            preferencesRepository = preferencesRepository,
            chapterDao = db.chapterDao(),
            bookmarkDao = db.bookmarkDao(),
            searchHistoryDao = db.searchHistoryDao(),
            appContext = applicationContext
        )
    }

    private val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(applicationContext)
    }

    private val mangaViewModel: MangaViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MangaViewModel(mangaRepository, loadBrowseOnInit = false, loadHomeOnInit = true) as T
            }
        }
    }

    private val settingsViewModel: SettingsViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(mangaRepository, preferencesRepository) as T
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            val hours = preferencesRepository.favoriteUpdateIntervalHours.first()
            com.example.data.updates.FavoriteUpdateWork.schedule(applicationContext, hours)
            if (hours > 0) com.example.data.updates.FavoriteUpdateWork.onOpen(applicationContext)
        }
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch {
            val mode = preferencesRepository.appIconMode.first()
            com.example.data.icons.AppIconManager.syncForMode(applicationContext, mode)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeDownloadIntent(intent)

        // Configure Coil Disk & Memory Image Caching for Manga Pages and Covers
        val customImageLoader = ImageCacheConfig.setupCoilImageLoader(applicationContext)
        Coil.setImageLoader(customImageLoader)

        setContent {
            val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
            var pendingGreeting by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<com.example.data.icons.SpecialDayGreeting?>(null)
            }
            var pendingGreetingDateKey by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<String?>(null)
            }

            androidx.compose.runtime.LaunchedEffect(Unit) {
                val now = java.util.Calendar.getInstance()
                val todayOption = com.example.data.icons.AppIconOption.resolveForMode(
                    com.example.data.icons.APP_ICON_MODE_AUTO,
                    now
                )
                val todayKey = com.example.data.icons.AppIconOption.dateKey(now)
                val lastShown = preferencesRepository.lastSpecialGreetingDate.first()
                if (todayOption.isSpecialDay && lastShown != todayKey) {
                    pendingGreeting = com.example.data.icons.AppIconOption.greetingFor(todayOption, now)
                    pendingGreetingDateKey = todayKey
                }
            }

            MangaReaderTheme(themeMode = settingsUiState.themeMode) {
                MangaApp(
                    mangaViewModel = mangaViewModel,
                    settingsViewModel = settingsViewModel,
                    openFavoritesRequest = openFavoritesRequest,
                    openDownloadsRequest = openDownloadsRequest
                )
                pendingGreeting?.let { greeting ->
                    com.example.ui.components.SpecialDayGreetingDialog(
                        greeting = greeting,
                        onDismiss = {
                            val key = pendingGreetingDateKey
                            pendingGreeting = null
                            pendingGreetingDateKey = null
                            if (key != null) {
                                lifecycleScope.launch {
                                    preferencesRepository.setLastSpecialGreetingDate(key)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
