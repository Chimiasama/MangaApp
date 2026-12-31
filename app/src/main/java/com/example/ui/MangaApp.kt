package com.example.ui

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import com.example.source.ChapterModel
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.example.ui.components.downloadCounts
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import android.app.Activity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.source.MangaModel
import com.example.ui.screens.HomeScreen
import androidx.compose.material.icons.filled.Search
import com.example.ui.screens.BrowseScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MangaDetailScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.MangaViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.reader.ReaderOptions

object MangaDestinations {
    const val BROWSE = "browse"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val DETAIL = "detail"
    const val READER = "reader"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MangaApp(
    mangaViewModel: MangaViewModel,
    settingsViewModel: SettingsViewModel,
    openDownloadsRequest: Long = 0L,
    openFavoritesRequest: Long = 0L
) {
    var retryAfterVerification by rememberSaveable { mutableStateOf(0L) }
    val verification = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            retryAfterVerification++
        }
    }
    LaunchedEffect(retryAfterVerification) {
        if (retryAfterVerification > 0L) {
            kotlinx.coroutines.delay(150L)
            if (mangaViewModel.readerUiState.value.verificationUrl != null) {
                mangaViewModel.retryReaderChapter(force = true)
            } else if (mangaViewModel.homeUiState.value.verificationUrl != null) {
                mangaViewModel.refreshHome()
            } else {
                mangaViewModel.retryReaderChapter(force = true)
            }
        }
    }
    val navController = rememberNavController()
    val downloadContext = LocalContext.current
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionRequested &&
            ContextCompat.checkSelfPermission(downloadContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionRequested = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    fun enqueueDownload(manga: MangaModel, chapters: List<ChapterModel>) {
        requestNotifications()
        mangaViewModel.downloadMultipleChaptersWorkManager(downloadContext.applicationContext, manga, chapters)
    }


    val homeState by mangaViewModel.homeUiState.collectAsStateWithLifecycle()
    val browseState by mangaViewModel.browseUiState.collectAsStateWithLifecycle()
    val detailState by mangaViewModel.detailUiState.collectAsStateWithLifecycle()
    val readerState by mangaViewModel.readerUiState.collectAsStateWithLifecycle()
    val readerOptions by mangaViewModel.repository.preferencesRepository.readerOptions.collectAsStateWithLifecycle(initialValue = ReaderOptions())
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val exportZipState by mangaViewModel.exportZipState.collectAsStateWithLifecycle()
    val customExportFolderUri by mangaViewModel.customExportFolderUri.collectAsStateWithLifecycle()
    val currentCustomFolderUri by androidx.compose.runtime.rememberUpdatedState(customExportFolderUri)
    var safExportPayload by remember {
        mutableStateOf<Pair<List<com.example.data.local.DownloadEntity>, String>?>(null)
    }

    val exportZipFileLauncher = rememberLauncherForActivityResult(
        com.example.data.download.CreateZipDocumentContract {
            currentCustomFolderUri?.let { android.net.Uri.parse(it) }
                ?: com.example.data.download.ChapterZipExporter.DEFAULT_DOWNLOADS_INITIAL_URI
        }
    ) { uri ->
        val payload = safExportPayload
        safExportPayload = null
        if (uri != null && payload != null) {
            mangaViewModel.exportChaptersToUri(downloadContext, payload.first, uri, payload.second)
        }
    }

    val pickExportFolderLauncher = rememberLauncherForActivityResult(
        com.example.data.download.OpenZipFolderTreeContract {
            currentCustomFolderUri?.let { android.net.Uri.parse(it) }
                ?: com.example.data.download.ChapterZipExporter.DEFAULT_DOWNLOADS_INITIAL_URI
        }
    ) { uri ->
        if (uri != null) {
            mangaViewModel.setCustomExportFolderUri(downloadContext, uri)
        }
    }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) settingsViewModel.saveBackup(downloadContext.applicationContext, uri, mangaViewModel::flushReadingDataForBackup)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) settingsViewModel.previewBackup(downloadContext.applicationContext, uri)
    }
    val backupState by settingsViewModel.backupUiState.collectAsStateWithLifecycle()

    val favorites by mangaViewModel.favorites.collectAsStateWithLifecycle()
    val markedReadMangas by mangaViewModel.markedReadMangas.collectAsStateWithLifecycle()
    val markedReadUrls = remember(markedReadMangas) { markedReadMangas.mapTo(mutableSetOf()) { it.url } }
    val notInterestedMangas by mangaViewModel.notInterestedMangas.collectAsStateWithLifecycle()
    val notInterestedUrls = remember(notInterestedMangas) { notInterestedMangas.mapTo(mutableSetOf()) { it.url } }
    fun toggleFavorite(manga: MangaModel) {
        if (favorites.none { it.url == manga.url }) requestNotifications()
        mangaViewModel.toggleFavorite(manga)
    }
    val favoriteUpdates by mangaViewModel.favoriteUpdates.collectAsStateWithLifecycle()
    val isDeletingDownloads by mangaViewModel.isDeletingDownloads.collectAsStateWithLifecycle()
    val downloadDeletionError by mangaViewModel.downloadDeletionError.collectAsStateWithLifecycle()
    val history by mangaViewModel.readingHistory.collectAsStateWithLifecycle()
    val downloads by mangaViewModel.downloads.collectAsStateWithLifecycle()
    val downloadQueue by mangaViewModel.downloadQueueState.collectAsStateWithLifecycle()
    val downloadTotals = downloadCounts(downloads)
    var requestedLibraryTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var navigatedToDownloadsFromDetail by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openFavoritesRequest) {
        if (openFavoritesRequest != 0L) {
            navController.currentBackStackEntryFlow.first()
            requestedLibraryTab = 0
            navigatedToDownloadsFromDetail = false
            navController.navigate(MangaDestinations.LIBRARY) {
                popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                launchSingleTop = true
            }
        }
    }
    LaunchedEffect(openDownloadsRequest) {
        if (openDownloadsRequest != 0L) {
            // A cold notification launch can arrive before NavHost attaches its graph.
            navController.currentBackStackEntryFlow.first()
            requestedLibraryTab = 3
            navigatedToDownloadsFromDetail = false
            navController.navigate(MangaDestinations.LIBRARY) {
                popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                launchSingleTop = true
            }
        }
    }
    val bookmarks by mangaViewModel.bookmarks.collectAsStateWithLifecycle()
    val selectedLanguage by mangaViewModel.selectedLanguage.collectAsStateWithLifecycle()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    var showExitDialog by remember { mutableStateOf(false) }

    // Intercept back button when on root/browse screen to confirm exit
    BackHandler(enabled = currentRoute == MangaDestinations.BROWSE) {
        showExitDialog = true
    }

    // Intercept back button on library screen when opened from manga details
    BackHandler(enabled = currentRoute == MangaDestinations.LIBRARY && navigatedToDownloadsFromDetail) {
        navigatedToDownloadsFromDetail = false
        navController.popBackStack()
    }

    if (showExitDialog) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = {
                Text(text = "Fechar aplicativo", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(text = "Deseja fechar o app?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExitDialog = false
                        (context as? Activity)?.finishAffinity()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                    modifier = Modifier.testTag("confirm_exit_button")
                ) {
                    Text("Fechar")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showExitDialog = false },
                    modifier = Modifier.testTag("cancel_exit_button")
                ) {
                    Text("Cancelar")
                }
            },
            modifier = Modifier.testTag("exit_confirmation_dialog")
        )
    }

    com.example.ui.components.ExportZipDialog(
        state = exportZipState,
        customFolderUri = customExportFolderUri,
        customFolderLabel = com.example.data.download.ChapterZipExporter.formatSafUriLabel(downloadContext, customExportFolderUri),
        onChooseLocationAndSave = { fileName ->
            val chapters = exportZipState.pendingChapters
            if (chapters.isNotEmpty()) {
                safExportPayload = chapters to fileName
                com.example.data.icons.AppIconManager.suppressNextSync()
                exportZipFileLauncher.launch(fileName)
            }
        },
        onSaveToPublicDownloads = { fileName ->
            mangaViewModel.exportChaptersToPublicDownloads(downloadContext, exportZipState.pendingChapters, fileName)
        },
        onSaveToCustomFolder = { fileName ->
            val folderUri = customExportFolderUri?.let { android.net.Uri.parse(it) }
            if (folderUri != null) {
                mangaViewModel.exportChaptersToSavedFolder(downloadContext, exportZipState.pendingChapters, folderUri, fileName)
            }
        },
        onPickCustomFolder = {
            com.example.data.icons.AppIconManager.suppressNextSync()
            pickExportFolderLauncher.launch(null)
        },
        onDismiss = mangaViewModel::dismissZipExport
    )

    val bottomNavRoutes = listOf(
        MangaDestinations.BROWSE,
        MangaDestinations.SEARCH,
        MangaDestinations.LIBRARY,
        MangaDestinations.SETTINGS
    )

    val browsingWithKeyboard = currentRoute == MangaDestinations.SEARCH && WindowInsets.isImeVisible
    val synopsisPreview by mangaViewModel.synopsisPreview.collectAsStateWithLifecycle()
    val translationModelState by settingsViewModel.translationModelState.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        settingsViewModel.refreshTranslationModel()
    }
    val previewFocus = androidx.compose.ui.platform.LocalFocusManager.current
    val previewKeyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    androidx.compose.runtime.CompositionLocalProvider(
        com.example.ui.components.LocalSynopsisPreview provides { manga, anchor ->
            previewFocus.clearFocus()
            previewKeyboard?.hide()
            mangaViewModel.openSynopsis(manga, anchor)
        }
    ) {
    com.example.ui.components.SynopsisPreview(synopsisPreview, mangaViewModel::closeSynopsis, mangaViewModel::retrySynopsis,
        translationModelState, settingsViewModel::downloadTranslationModel)
    val appSnackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val appScope = androidx.compose.runtime.rememberCoroutineScope()
    fun toggleMarkedReadWithUndo(manga: MangaModel) {
        val wasMarked = manga.url in markedReadUrls
        mangaViewModel.toggleMarkedRead(manga)
        appScope.launch {
            appSnackbarHostState.currentSnackbarData?.dismiss()
            if (!wasMarked) {
                val res = appSnackbarHostState.showSnackbar(
                    message = "Já lido (oculto): ${manga.title}",
                    actionLabel = "Desfazer",
                    duration = androidx.compose.material3.SnackbarDuration.Short
                )
                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    mangaViewModel.restoreMarkedRead(manga.url)
                }
            } else {
                appSnackbarHostState.showSnackbar(
                    message = "Reativado: ${manga.title}",
                    duration = androidx.compose.material3.SnackbarDuration.Short
                )
            }
        }
    }
    fun toggleNotInterestedWithUndo(manga: MangaModel) {
        val wasIgnored = manga.url in notInterestedUrls
        mangaViewModel.toggleNotInterested(manga)
        appScope.launch {
            appSnackbarHostState.currentSnackbarData?.dismiss()
            if (!wasIgnored) {
                val res = appSnackbarHostState.showSnackbar(
                    message = "Sem interesse (oculto): ${manga.title}",
                    actionLabel = "Desfazer",
                    duration = androidx.compose.material3.SnackbarDuration.Short
                )
                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    mangaViewModel.restoreNotInterested(manga.url)
                }
            } else {
                appSnackbarHostState.showSnackbar(
                    message = "Reativado: ${manga.title}",
                    duration = androidx.compose.material3.SnackbarDuration.Short
                )
            }
        }
    }
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(appSnackbarHostState) },
        bottomBar = {
            if (currentRoute in bottomNavRoutes && !browsingWithKeyboard) {
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    modifier = Modifier.testTag("bottom_nav_bar")
                ) {
                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                        selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                        indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    NavigationBarItem(
                        selected = currentRoute == MangaDestinations.BROWSE,
                        onClick = {
                            navigatedToDownloadsFromDetail = false
                            if (currentRoute != MangaDestinations.BROWSE) {
                                navController.navigate(MangaDestinations.BROWSE) {
                                    popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = { Icon(Icons.Default.Explore, contentDescription = "Explorar", modifier = Modifier.size(22.dp)) },
                        label = { Text("Explorar", fontWeight = FontWeight.Normal) },
                        modifier = Modifier.testTag("nav_item_browse"),
                        colors = navItemColors
                    )

                    NavigationBarItem(
                        selected = currentRoute == MangaDestinations.SEARCH,
                        onClick = {
                            navigatedToDownloadsFromDetail = false
                            if (currentRoute != MangaDestinations.SEARCH) {
                                navController.navigate(MangaDestinations.SEARCH) {
                                    popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = { Icon(Icons.Default.Search, "Pesquisar", Modifier.size(22.dp)) },
                        label = { Text("Pesquisar") }, colors = navItemColors,
                        modifier = Modifier.testTag("nav_item_search")
                    )

                    NavigationBarItem(
                        selected = currentRoute == MangaDestinations.LIBRARY,
                        onClick = {
                            navigatedToDownloadsFromDetail = false
                            if (currentRoute != MangaDestinations.LIBRARY) {
                                navController.navigate(MangaDestinations.LIBRARY) {
                                    popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = { BadgedBox(badge = {
                            if (downloadTotals.pending > 0 || downloadTotals.failed > 0) Badge {
                                Text(if (downloadTotals.pending > 0) downloadTotals.pending.toString() else "!")
                            }
                        }) { Icon(Icons.Default.Bookmark, contentDescription = "Biblioteca", modifier = Modifier.size(22.dp)) } },
                        label = { Text("Biblioteca", fontWeight = FontWeight.Normal) },
                        modifier = Modifier.testTag("nav_item_library"),
                        colors = navItemColors
                    )

                    NavigationBarItem(
                        selected = currentRoute == MangaDestinations.SETTINGS,
                        onClick = {
                            navigatedToDownloadsFromDetail = false
                            if (currentRoute != MangaDestinations.SETTINGS) {
                                navController.navigate(MangaDestinations.SETTINGS) {
                                    popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Ajustes", modifier = Modifier.size(22.dp)) },
                        label = { Text("Ajustes", fontWeight = FontWeight.Normal) },
                        modifier = Modifier.testTag("nav_item_settings"),
                        colors = navItemColors
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MangaDestinations.BROWSE,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(250)) },
            exitTransition = { fadeOut(animationSpec = tween(250)) },
            popEnterTransition = { fadeIn(animationSpec = tween(250)) },
            popExitTransition = { fadeOut(animationSpec = tween(250)) }
        ) {
            composable(MangaDestinations.BROWSE) {
                val homeUpdateCounts = favoriteUpdates.values
                    .filter { it.language == browseState.selectedLanguage }
                    .groupBy { it.mangaUrl }
                    .mapValues { (_, entries) -> entries.sumOf { it.pending.size } }
                HomeScreen(homeState, favorites.map { it.url }.toSet(),
                    onQuickFiltersChanged = mangaViewModel::updateHomeQuickFilters,
                    availableSources = browseState.availableSources,
                    enabledLanguages = settingsState.enabledLanguages,
                    progressByUrl = history.associateBy { it.mangaUrl },
                    favoriteUpdateCounts = homeUpdateCounts,
                    onSearch = { navController.navigate(MangaDestinations.SEARCH) { launchSingleTop = true } },
                    onMangaClick = { manga ->
                        mangaViewModel.openMangaDetails(manga, homeState.quickFilters.language.takeIf { homeState.quickFilters.isActive })
                        navController.navigate(MangaDestinations.DETAIL)
                    },
                    onFavoriteToggle = ::toggleFavorite,
                    markedReadUrls = markedReadUrls,
                    onMarkReadToggle = ::toggleMarkedReadWithUndo,
                    notInterestedUrls = notInterestedUrls,
                    onNotInterestedToggle = ::toggleNotInterestedWithUndo,
                    onContinue = { manga ->
                        history.find { it.mangaUrl == manga.url }?.let {
                            mangaViewModel.resumeReadingFromProgress(it)
                            navController.navigate(MangaDestinations.READER)
                        }
                    },
                    onMore = { id ->
                        mangaViewModel.expandHomeSection(id)
                    },
                    onRefresh = mangaViewModel::refreshHome,
                    onVerifySource = { url ->
                        com.example.data.icons.AppIconManager.suppressNextSync()
                        verification.launch(android.content.Intent(downloadContext, com.example.MangaDashVerificationActivity::class.java).putExtra("url", url))
                    })
            }
            composable(MangaDestinations.SEARCH) {
                BrowseScreen(
                    onBackFromSearch = {
                        val popped = navController.popBackStack(MangaDestinations.BROWSE, inclusive = false)
                        if (!popped) {
                            navController.navigate(MangaDestinations.BROWSE) {
                                popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    },
                    diagnosticsEnabled = settingsState.connectionDiagnosticsEnabled,
                    onApplyFilters = mangaViewModel::applyBrowseFilters,
                    onPreviewFilters = mangaViewModel::previewBrowseFilters,
                    onDismissFilterPreview = mangaViewModel::dismissFilterPreview,
                    onDiagnoseMangaDex = mangaViewModel::diagnoseMangaDexConnection,
                    onDismissConnectionDiagnostic = mangaViewModel::dismissConnectionDiagnostic,
                    onCatalogFiltersChanged = mangaViewModel::setCatalogFilters,
                    enabledLanguages = settingsState.enabledLanguages,
                    state = browseState,
                    onQueryChange = { query -> mangaViewModel.searchManga(query, saveToHistory = false) },
                    onSearchSubmit = { query -> mangaViewModel.submitSearch(query) },
                    onLanguageSelected = { lang -> mangaViewModel.selectLanguage(lang) },
                    onSourceSelected = { sourceId -> mangaViewModel.selectSource(sourceId) },
                    onGenreSelected = { genre -> mangaViewModel.selectGenre(genre) },
                    onYearSelected = { range -> mangaViewModel.selectYearRange(range) },
                    onMangaClick = { manga ->
                        mangaViewModel.openMangaDetails(manga)
                        navController.navigate(MangaDestinations.DETAIL)
                    },
                    onFavoriteToggle = ::toggleFavorite,
                    favoriteUrls = favorites.map { it.url }.toSet(),
                    markedReadUrls = markedReadUrls,
                    onMarkReadToggle = ::toggleMarkedReadWithUndo,
                    notInterestedUrls = notInterestedUrls,
                    onNotInterestedToggle = ::toggleNotInterestedWithUndo,
                    onDeleteSearchHistoryItem = { id -> mangaViewModel.deleteSearchHistoryItem(id) },
                    onClearSearchHistory = { mangaViewModel.clearSearchHistory() },
                    onRefresh = { mangaViewModel.refresh() },
                    onClearFilters = { mangaViewModel.clearFiltersAndReload() }
                )
            }

            composable(MangaDestinations.LIBRARY) {
                val context = LocalContext.current
                LibraryScreen(
                    onDeleteDownloads = { ids -> mangaViewModel.deleteDownloads(ids, context) },
                    isDeletingDownloads = isDeletingDownloads,
                    downloadDeletionError = downloadDeletionError,
                    favoriteUpdateCounts = favoriteUpdates.values.filter { it.language == browseState.selectedLanguage }.groupBy { it.mangaUrl }
                        .mapValues { (_, entries) -> entries.sumOf { it.pending.size } },
                    requestedTab = requestedLibraryTab,
                    onRequestedTabConsumed = { requestedLibraryTab = null },
                    isEnqueueingDownloads = downloadQueue.isEnqueueing,
                    downloadQueueError = downloadQueue.error,
                    onRetryDownload = { manga, chapter -> enqueueDownload(manga, listOf(chapter)) },
                    favorites = favorites,
                    history = history,
                    downloads = downloads,
                    bookmarks = bookmarks,
                    onMangaClick = { manga ->
                        mangaViewModel.openMangaDetails(manga)
                        navController.navigate(MangaDestinations.DETAIL)
                    },
                    onContinueReading = { progress ->
                        mangaViewModel.resumeReadingFromProgress(progress)
                        navController.navigate(MangaDestinations.READER)
                    },
                    onReadDownloadedChapter = { manga, chapter ->
                        mangaViewModel.openReader(manga, chapter, listOf(chapter))
                        navController.navigate(MangaDestinations.READER)
                    },
                    onDeleteDownload = { chapterId ->
                        mangaViewModel.deleteDownload(chapterId, context)
                    },
                    onOpenBookmark = { bookmark ->
                        mangaViewModel.openBookmark(bookmark)
                        navController.navigate(MangaDestinations.READER)
                    },
                    onDeleteBookmark = { bookmarkId ->
                        mangaViewModel.deleteBookmark(bookmarkId)
                    },
                    onDeleteHistory = { mangaUrl ->
                        mangaViewModel.deleteHistory(mangaUrl)
                    },
                    onDeleteFavorite = { mangaUrl ->
                        mangaViewModel.removeFavoriteByUrl(mangaUrl)
                    },
                    onRestoreFavorite = ::toggleFavorite,
                    onBack = if (navigatedToDownloadsFromDetail) {
                        {
                            navigatedToDownloadsFromDetail = false
                            navController.popBackStack()
                        }
                    } else null,
                    onExportDownloads = mangaViewModel::prepareZipExport,
                    markedReadMangas = markedReadMangas,
                    onMarkReadToggle = mangaViewModel::toggleMarkedRead,
                    onRestoreMarkedRead = mangaViewModel::restoreMarkedRead,
                    notInterestedMangas = notInterestedMangas,
                    onNotInterestedToggle = mangaViewModel::toggleNotInterested,
                    onRestoreNotInterested = mangaViewModel::restoreNotInterested
                )
            }

            composable(MangaDestinations.SETTINGS) {
                val context = LocalContext.current
                SettingsScreen(
                    translationModelState = translationModelState,
                    onDownloadTranslationModel = settingsViewModel::downloadTranslationModel,
                    backupState = backupState,
                    onSaveBackup = {
                        com.example.data.icons.AppIconManager.suppressNextSync()
                        createBackup.launch("MangaReader-backup-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())}.json")
                    },
                    onOpenBackup = {
                        com.example.data.icons.AppIconManager.suppressNextSync()
                        openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                    },
                    onRestoreBackup = { settingsViewModel.restoreBackup(context.applicationContext, mangaViewModel::prepareForBackupRestore) },
                    onCancelBackupRestore = settingsViewModel::cancelBackupRestore,
                    onFavoriteUpdateIntervalChanged = { hours ->
                        if (hours > 0) requestNotifications()
                        settingsViewModel.setFavoriteUpdateIntervalHours(hours)
                    },
                    homeSources = mangaViewModel.repository.getAvailableSources(),
                    onHomeSectionsChanged = settingsViewModel::setHomeSections,
                    onConnectionDiagnosticsToggled = settingsViewModel::setConnectionDiagnosticsEnabled,
                    state = settingsState,
                    onSaveRulesJson = { json -> settingsViewModel.importScraperRulesJson(json) },
                    onThemeModeSelected = { mode -> settingsViewModel.setThemeMode(mode) },
                    onReaderModeSelected = { mode -> settingsViewModel.setReaderMode(mode) },
                    onReaderOrientationSelected = { orientation -> settingsViewModel.setReaderOrientation(orientation) },
                    onDefaultFullscreenToggled = { enabled -> settingsViewModel.setDefaultFullscreenReader(enabled) },
                    onReaderBackgroundColorSelected = { color -> settingsViewModel.setReaderBackgroundColor(color) },
                    onReaderInvertColorsToggled = { inverted -> settingsViewModel.setReaderInvertColors(inverted) },
                    onPagePreloadToggled = { enabled -> settingsViewModel.setPagePreloadEnabled(enabled) },
                    onClearCacheClicked = { settingsViewModel.clearImageCache(context) },
                    onRefreshCacheSize = { settingsViewModel.refreshCacheSize(context) },
                    onClearOldDownloadsAndCacheClicked = { settingsViewModel.clearOldDownloadsAndCache(context) },
                    onClearAllDownloadsClicked = { settingsViewModel.clearAllDownloads(context) },
                    onAutoCleanCacheToggled = { enabled -> settingsViewModel.setAutoCleanCacheEnabled(enabled) },
                    onKeepFavoritesDownloadsToggled = { keep -> settingsViewModel.setKeepFavoritesDownloads(keep) },
                    onBatterySaverToggled = { enabled -> settingsViewModel.setBatterySaverEnabled(enabled) },
                    onBatterySaverDimPercentChanged = { percent -> settingsViewModel.setBatterySaverDimPercent(percent) },
                    onNsfwToggled = { enabled -> settingsViewModel.setNsfwEnabled(enabled) },
                    onChooseExportFolder = {
                        com.example.data.icons.AppIconManager.suppressNextSync()
                        pickExportFolderLauncher.launch(null)
                    },
                    onClearExportFolder = { settingsViewModel.setExportFolderUri(context, null) },
                    onAppIconModeSelected = { mode -> settingsViewModel.setAppIconMode(context, mode) },
                    onEnabledLanguagesChanged = settingsViewModel::setEnabledLanguages
                )
            }

            composable(
                route = MangaDestinations.DETAIL,
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) + fadeIn(animationSpec = tween(300))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
                }
            ) {
                val context = LocalContext.current
                MangaDetailScreen(
                    translationModelState = translationModelState,
                    onDownloadTranslationModel = settingsViewModel::downloadTranslationModel,
                    onChapterReadChanged = mangaViewModel::setChapterRead,
                    onMarkPreviousRead = mangaViewModel::markPreviousChaptersRead,
                    onRetryChapters = mangaViewModel::retryDetailChapters,
                    onRetrySynopsis = mangaViewModel::retryDetailSynopsis,
                    diagnosticsEnabled = settingsState.connectionDiagnosticsEnabled,
                    state = detailState,
                    onAuthorMangaClick = { mangaViewModel.openMangaDetails(it, detailState.chapterLanguage) },
                    isEnqueueingDownloads = downloadQueue.isEnqueueing && downloadQueue.mangaUrl == detailState.manga?.url,
                    downloadQueueError = downloadQueue.error.takeIf { downloadQueue.mangaUrl == detailState.manga?.url },
                    onOpenDownloads = {
                        requestedLibraryTab = 3
                        navigatedToDownloadsFromDetail = true
                        navController.navigate(MangaDestinations.LIBRARY) { launchSingleTop = true }
                    },
                    downloads = downloads,
                    selectedLanguage = detailState.chapterLanguage,
                    enabledLanguages = settingsState.enabledLanguages,
                    onLanguageSelected = { lang -> mangaViewModel.selectDetailChapterLanguage(lang) },
                    onBack = { navController.popBackStack() },
                    onToggleFavorite = ::toggleFavorite,
                    onChapterClick = { chapter ->
                        val manga = detailState.manga ?: return@MangaDetailScreen
                        mangaViewModel.openReader(manga, chapter, detailState.chapters)
                        navController.navigate(MangaDestinations.READER)
                    },
                    onDownloadChapter = { chapter ->
                        val manga = detailState.manga ?: return@MangaDetailScreen
                        enqueueDownload(manga, listOf(chapter))
                    },
                    onDownloadMultipleChapters = { chapters ->
                        val manga = detailState.manga ?: return@MangaDetailScreen
                        enqueueDownload(manga, chapters)
                    },
                    onDeleteDownload = { chapterId ->
                        mangaViewModel.deleteDownload(chapterId, context)
                    },
                    onSearchRecommendation = { title ->
                        mangaViewModel.searchManga(title, saveToHistory = true)
                        navController.navigate(MangaDestinations.SEARCH) {
                            popUpTo(MangaDestinations.BROWSE) { inclusive = false }
                        }
                    },
                    onExportDownloadedChapters = mangaViewModel::prepareZipExport,
                    onToggleMarkedRead = ::toggleMarkedReadWithUndo,
                    onToggleNotInterested = ::toggleNotInterestedWithUndo
                )
            }

            composable(
                route = MangaDestinations.READER,
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Up, animationSpec = tween(350)) + fadeIn(animationSpec = tween(300))
                },
                exitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Down, animationSpec = tween(350)) + fadeOut(animationSpec = tween(300))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Down, animationSpec = tween(350)) + fadeOut(animationSpec = tween(300))
                }
            ) {
                ReaderScreen(
                    state = readerState,
                    options = readerOptions,
                    onOptionsChanged = mangaViewModel::updateReaderOptions,
                    onViewportChanged = mangaViewModel::updateReaderViewport,
                    onChapterSelected = mangaViewModel::selectReaderChapter,
                    onRetryChapter = { mangaViewModel.retryReaderChapter() },
                    onVerifySource = { url ->
                        com.example.data.icons.AppIconManager.suppressNextSync()
                        verification.launch(android.content.Intent(downloadContext, com.example.MangaDashVerificationActivity::class.java).putExtra("url", url))
                    },
                    readerMode = settingsState.readerMode,
                    readerOrientation = settingsState.readerOrientation,
                    onReaderOrientationChanged = settingsViewModel::setReaderOrientation,
                    onChapterCompleted = mangaViewModel::completeReaderChapter,
                    defaultFullscreen = settingsState.defaultFullscreenReader,
                    readerBackgroundColor = settingsState.readerBackgroundColor,
                    readerInvertColors = settingsState.readerInvertColors,
                    pagePreloadEnabled = settingsState.pagePreloadEnabled,
                    onBack = { navController.popBackStack() },
                    onPageSelected = { index -> mangaViewModel.updateReaderPageIndex(index) },
                    onScrollPositionChanged = { index, offset -> mangaViewModel.updateReaderScrollPosition(index, offset) },
                    onFlushScrollPosition = { mangaViewModel.flushReaderScrollPosition() },
                    onNavigateChapter = { next -> mangaViewModel.navigateChapter(next) },
                    onToggleBookmark = { pageIndex -> mangaViewModel.togglePageBookmark(pageIndex) },
                    onReaderModeChanged = { mode -> settingsViewModel.setReaderMode(mode) },
                    onReaderBackgroundColorChanged = { color -> settingsViewModel.setReaderBackgroundColor(color) },
                    onReaderInvertColorsChanged = { inverted -> settingsViewModel.setReaderInvertColors(inverted) },
                    batterySaverEnabled = settingsState.batterySaverEnabled,
                    batterySaverDimPercent = settingsState.batterySaverDimPercent,
                    onBatterySaverToggled = { enabled -> settingsViewModel.setBatterySaverEnabled(enabled) },
                    onBatterySaverDimPercentChanged = { percent -> settingsViewModel.setBatterySaverDimPercent(percent) }
                )
            }
        }
    }
    }
}
