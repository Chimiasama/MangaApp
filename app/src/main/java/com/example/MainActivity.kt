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
                return MangaViewModel(mangaRepository, loadBrowseOnInit = false, loadHomeOnInit = false) as T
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
            if (!preferencesRepository.languagesConfigured.first()) return@launch
            val enabled = preferencesRepository.enabledLanguages.first()
            mangaRepository.updateEnabledLanguages(enabled)
            val hours = preferencesRepository.favoriteUpdateIntervalHours.first()
            com.example.data.updates.FavoriteUpdateWork.schedule(applicationContext, hours)
            if (hours > 0) com.example.data.updates.FavoriteUpdateWork.onOpen(applicationContext)
        }
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        if (com.example.data.icons.AppIconManager.consumeSuppressedSync()) return
        lifecycleScope.launch {
            val now = java.util.Calendar.getInstance()
            val todayKey = com.example.data.icons.AppIconOption.dateKey(now)
            val mode = preferencesRepository.appIconMode.first()
            val lastSyncDate = preferencesRepository.lastAutoIconDate.first()
            val isAutoMode = mode == com.example.data.icons.APP_ICON_MODE_AUTO
            val isEverydayRotation = isAutoMode &&
                com.example.data.icons.AppIconOption.forCalendar(now) == com.example.data.icons.AppIconOption.DEFAULT &&
                !com.example.data.icons.AppIconOption.isCapybaraSurpriseDay(now)

            // Only advance/switch automatic launcher icons at most once per calendar day
            // so leaving MainActivity briefly never kills the app or flickers the icon.
            if (isEverydayRotation && lastSyncDate == todayKey) return@launch

            val nextDailyIdx = if (isEverydayRotation) {
                preferencesRepository.advanceDailyIconIndex()
            } else {
                preferencesRepository.dailyIconIndex.first()
            }
            // Persist the date before calling PackageManager in case the OS terminates the process.
            preferencesRepository.setLastAutoIconDate(todayKey)
            com.example.data.icons.AppIconManager.syncForMode(applicationContext, mode, now, nextDailyIdx)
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
            var languagesConfigured by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<Boolean?>(null)
            }
            var pendingGreeting by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<com.example.data.icons.SpecialDayGreeting?>(null)
            }

            // First-run gate: read language configuration BEFORE loading Home, updates, or greetings.
            androidx.compose.runtime.LaunchedEffect(Unit) {
                val configured = preferencesRepository.languagesConfigured.first()
                if (configured) {
                    mangaRepository.updateEnabledLanguages(preferencesRepository.enabledLanguages.first())
                }
                languagesConfigured = configured
            }

            // Only start Home loading, update checks, and special-day greetings AFTER languages are configured.
            androidx.compose.runtime.LaunchedEffect(languagesConfigured) {
                if (languagesConfigured != true) return@LaunchedEffect
                mangaViewModel.startHomeLoadIfNeeded()
                val hours = preferencesRepository.favoriteUpdateIntervalHours.first()
                com.example.data.updates.FavoriteUpdateWork.schedule(applicationContext, hours)
                if (hours > 0) com.example.data.updates.FavoriteUpdateWork.onOpen(applicationContext)

                val now = java.util.Calendar.getInstance()
                val mode = preferencesRepository.appIconMode.first()
                val dailyIdx = preferencesRepository.dailyIconIndex.first()
                val activeOption = com.example.data.icons.AppIconOption.resolveForMode(mode, now, dailyIdx)
                if (activeOption.isSpecialDay) {
                    val key = com.example.data.icons.AppIconOption.greetingKey(activeOption, now)
                    val lastKey = preferencesRepository.lastSpecialGreetingDate.first()
                    val lastCount = preferencesRepository.lastSpecialGreetingCount.first()
                    if (com.example.data.icons.AppIconOption.shouldShowGreeting(lastKey, lastCount, key)) {
                        pendingGreeting = com.example.data.icons.AppIconOption.greetingFor(activeOption, now)
                        preferencesRepository.recordSpecialGreetingShown(key)
                    }
                }
            }

            MangaReaderTheme(themeMode = settingsUiState.themeMode) {
                if (languagesConfigured == false) {
                    com.example.ui.components.LanguageSetupDialog(
                        onConfirm = { chosen ->
                            lifecycleScope.launch {
                                mangaRepository.updateEnabledLanguages(chosen)
                                preferencesRepository.setEnabledLanguages(chosen)
                                languagesConfigured = true
                            }
                        }
                    )
                } else if (languagesConfigured == true) {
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
                                pendingGreeting = null
                            }
                        )
                    }
                }
            }
        }
    }
}
