package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import com.example.ui.components.DownloadSummary
import com.example.ui.components.statusText
import com.example.ui.components.displayPriority
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.BookmarkEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.MangaEntity
import com.example.data.local.ProgressEntity
import com.example.source.ChapterModel
import com.example.source.MangaModel
import com.example.ui.components.MangaCard
import com.example.ui.theme.AccentGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.PrimaryPurple

@Composable
fun LibraryScreen(
    favorites: List<MangaEntity>,
    history: List<ProgressEntity>,
    downloads: List<DownloadEntity>,
    bookmarks: List<BookmarkEntity> = emptyList(),
    onMangaClick: (MangaModel) -> Unit,
    onContinueReading: (ProgressEntity) -> Unit,
    onReadDownloadedChapter: (MangaModel, ChapterModel) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onOpenBookmark: (BookmarkEntity) -> Unit = {},
    onDeleteBookmark: (Long) -> Unit = {},
    onDeleteHistory: (String) -> Unit = {},
    onDeleteFavorite: (String) -> Unit = {},
    onRestoreFavorite: (MangaModel) -> Unit = {},
    requestedTab: Int? = null,
    onRequestedTabConsumed: () -> Unit = {},
    isEnqueueingDownloads: Boolean = false,
    downloadQueueError: String? = null,
    onRetryDownload: (MangaModel, ChapterModel) -> Unit = { _, _ -> },
    onBack: (() -> Unit)? = null,
    onDeleteDownloads: (List<String>) -> Unit = { ids -> ids.forEach(onDeleteDownload) },
    isDeletingDownloads: Boolean = false,
    downloadDeletionError: String? = null,
    favoriteUpdateCounts: Map<String, Int> = emptyMap(),
    onExportDownloads: (List<DownloadEntity>) -> Unit = {},
    markedReadMangas: List<MangaEntity> = emptyList(),
    onMarkReadToggle: ((MangaModel) -> Unit)? = null,
    onRestoreMarkedRead: (String) -> Unit = {},
    notInterestedMangas: List<MangaEntity> = emptyList(),
    onNotInterestedToggle: ((MangaModel) -> Unit)? = null,
    onRestoreNotInterested: (String) -> Unit = {}
) {
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab.coerceIn(0, 3)
            onRequestedTabConsumed()
        }
    }
    val visibleTab = selectedTab.takeIf { it in 0..3 } ?: 0
    val tabs = listOf(
        "Favoritos (${favorites.size})",
        "Marcadores (${bookmarks.size})",
        "Histórico",
        "Downloads (${downloads.size})"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_screen")
    ) {
        if (onBack != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("library_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Acompanhamento de Downloads",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }

        ScrollableTabRow(
            edgePadding = 0.dp,
            selectedTabIndex = visibleTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = PrimaryPurple,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[visibleTab]),
                    color = PrimaryPurple
                )
            }
        ) {
            tabs.forEachIndexed { index, title ->
                val icon = when (index) {
                    0 -> Icons.Default.Favorite
                    1 -> Icons.Default.Bookmark
                    2 -> Icons.Default.History
                    3 -> Icons.Default.Download
                    else -> Icons.Default.Download
                }
                Tab(
                    selected = visibleTab == index,
                    onClick = { selectedTab = index },
                    modifier = Modifier.testTag("library_tab_$index"),
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                )
            }
        }

        androidx.compose.material3.Scaffold(
            snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
            containerColor = Color.Transparent
        ) { innerPadding ->
        AnimatedContent(
            targetState = visibleTab,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
            },
            label = "library_tab_transition",
            modifier = Modifier.padding(innerPadding)
        ) { targetTab ->
            when (targetTab) {
                0 -> FavoritesList(
                    favorites = favorites,
                    onMangaClick = onMangaClick,
                    onDeleteFavorite = { url ->
                        val removed = favorites.firstOrNull { it.url == url }
                        onDeleteFavorite(url)
                        if (removed != null) {
                            val restoreModel = MangaModel(
                                url = removed.url,
                                id = removed.id,
                                title = removed.title,
                                coverUrl = removed.coverUrl,
                                description = removed.description,
                                genres = if (removed.genres.isBlank()) emptyList() else removed.genres.split(","),
                                isNsfw = removed.isNsfw,
                                sourceId = removed.sourceId,
                                status = removed.status,
                                originalLanguage = removed.originalLanguage,
                                year = removed.year
                            )
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Removido dos favoritos: ${removed.title}",
                                    actionLabel = "Desfazer",
                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                )
                                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                    onRestoreFavorite(restoreModel)
                                }
                            }
                        }
                    },
                    updateCounts = favoriteUpdateCounts,
                    onMarkReadToggle = onMarkReadToggle?.let { toggle ->
                        { manga ->
                            toggle(manga)
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Marcado como já lido: ${manga.title}",
                                    actionLabel = "Desfazer",
                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                )
                                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                    onRestoreMarkedRead(manga.url)
                                }
                            }
                        }
                    },
                    onNotInterestedToggle = onNotInterestedToggle?.let { toggle ->
                        { manga ->
                            toggle(manga)
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Sem interesse: ${manga.title}",
                                    actionLabel = "Desfazer",
                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                )
                                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                    onRestoreNotInterested(manga.url)
                                }
                            }
                        }
                    }
                )
                1 -> BookmarksList(
                    bookmarks = bookmarks,
                    onOpenBookmark = onOpenBookmark,
                    onDeleteBookmark = onDeleteBookmark
                )
                2 -> HistoryList(
                    history = history,
                    markedReadMangas = markedReadMangas,
                    notInterestedMangas = notInterestedMangas,
                    onContinueReading = onContinueReading,
                    onDeleteHistory = onDeleteHistory,
                    onMangaClick = onMangaClick,
                    onRestoreMarkedRead = { url ->
                        val restored = markedReadMangas.firstOrNull { it.url == url }
                        onRestoreMarkedRead(url)
                        if (restored != null) {
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = "Reativado: ${restored.title}",
                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                )
                            }
                        }
                    },
                    onRestoreNotInterested = { url ->
                        val restored = notInterestedMangas.firstOrNull { it.url == url }
                        onRestoreNotInterested(url)
                        if (restored != null) {
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = "Reativado: ${restored.title}",
                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                )
                            }
                        }
                    }
                )
                3 -> DownloadsList(
                    downloads = downloads,
                    isEnqueueing = isEnqueueingDownloads,
                    queueError = downloadQueueError,
                    onRetryDownload = onRetryDownload,
                    onReadDownloadedChapter = onReadDownloadedChapter,
                    onDeleteDownload = onDeleteDownload,
                    onDeleteDownloads = onDeleteDownloads,
                    isDeleting = isDeletingDownloads,
                    deletionError = downloadDeletionError,
                    onExportDownloads = onExportDownloads
                )
            }
        }
        }
    }
}

@Composable
internal fun SwipeGestureHintHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Swipe,
            contentDescription = null,
            tint = PrimaryPurple,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Deslize para a esquerda para excluir • Deslize para a direita para atualizar/abrir",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SwipeableLibraryItem(
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    deleteLabel: String = "Excluir",
    refreshLabel: String = "Atualizar",
    testTag: String = "",
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { 90.dp.toPx() }
    val maxSwipePx = with(density) { 140.dp.toPx() }

    var offsetX by remember { mutableFloatStateOf(0f) }

    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "swipe_offset_anim"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    animatedOffsetX > 15f -> PrimaryPurple.copy(alpha = 0.85f)
                    animatedOffsetX < -15f -> CrimsonRed.copy(alpha = 0.9f)
                    else -> Color.Transparent
                }
            )
            .testTag(testTag)
    ) {
        // Left Background Action (Swipe Right -> Refresh / Action)
        if (animatedOffsetX > 10f && onRefresh != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = refreshLabel,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = refreshLabel,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        // Right Background Action (Swipe Left -> Delete)
        if (animatedOffsetX < -10f && onDelete != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = deleteLabel,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = deleteLabel,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Foreground Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = animatedOffsetX
                }
                .pointerInput(onDelete, onRefresh) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (offsetX > thresholdPx && onRefresh != null) {
                                onRefresh()
                            } else if (offsetX < -thresholdPx && onDelete != null) {
                                onDelete()
                            }
                            offsetX = 0f
                        },
                        onDragCancel = {
                            offsetX = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            val newOffset = offsetX + dragAmount
                            val minBound = if (onDelete != null) -maxSwipePx else 0f
                            val maxBound = if (onRefresh != null) maxSwipePx else 0f
                            offsetX = newOffset.coerceIn(minBound, maxBound)
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@Composable
private fun FavoritesList(
    favorites: List<MangaEntity>,
    onMangaClick: (MangaModel) -> Unit,
    onDeleteFavorite: (String) -> Unit = {},
    updateCounts: Map<String, Int> = emptyMap(),
    onMarkReadToggle: ((MangaModel) -> Unit)? = null,
    onNotInterestedToggle: ((MangaModel) -> Unit)? = null
) {
    if (favorites.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = "Sem Favoritos",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Sua biblioteca está vazia",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Adicione mangás aos favoritos na aba Explorar.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var filterMode by rememberSaveable { mutableStateOf("all") }
        var sortMode by rememberSaveable { mutableStateOf("recent") }
        var showHint by rememberSaveable { mutableStateOf(true) }

        val hasUpdates = remember(favorites, updateCounts) {
            favorites.any { (updateCounts[it.url] ?: 0) > 0 }
        }
        val filtered = remember(favorites, updateCounts, searchQuery, filterMode, sortMode) {
            val q = searchQuery.trim().lowercase()
            val base = favorites.filter { entity ->
                val matchesSearch = q.isEmpty() || entity.title.lowercase().contains(q)
                val matchesFilter = when (filterMode) {
                    "updates" -> (updateCounts[entity.url] ?: 0) > 0
                    "ongoing" -> entity.status.equals("ongoing", ignoreCase = true) || entity.status.contains("andamento", ignoreCase = true)
                    "completed" -> entity.status.equals("completed", ignoreCase = true) || entity.status.contains("conclu", ignoreCase = true)
                    else -> true
                }
                matchesSearch && matchesFilter
            }
            when (sortMode) {
                "alpha" -> base.sortedBy { it.title.lowercase() }
                "updates" -> base.sortedByDescending { updateCounts[it.url] ?: 0 }
                else -> base.sortedByDescending { it.addedTimestamp }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (showHint) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Swipe, contentDescription = null, tint = PrimaryPurple, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Deslize para remover ou abrir",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { showHint = false }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text("OK", fontSize = 11.sp)
                    }
                }
            }

            if (favorites.size >= 4 || searchQuery.isNotBlank()) {
                androidx.compose.material3.OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filtrar favoritos") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("favorites_search_input")
                )
            }

            if (favorites.size >= 2 || hasUpdates) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.FilterChip(
                        selected = filterMode == "all",
                        onClick = { filterMode = "all" },
                        label = { Text("Todos", fontSize = 12.sp) }
                    )
                    if (hasUpdates) {
                        androidx.compose.material3.FilterChip(
                            selected = filterMode == "updates",
                            onClick = { filterMode = "updates" },
                            label = { Text("Novos", fontSize = 12.sp) }
                        )
                    }
                    androidx.compose.material3.FilterChip(
                        selected = filterMode == "ongoing",
                        onClick = { filterMode = "ongoing" },
                        label = { Text("Em andamento", fontSize = 12.sp) }
                    )
                    androidx.compose.material3.FilterChip(
                        selected = filterMode == "completed",
                        onClick = { filterMode = "completed" },
                        label = { Text("Concluídos", fontSize = 12.sp) }
                    )
                    TextButton(
                        onClick = {
                            sortMode = when (sortMode) {
                                "recent" -> "alpha"
                                "alpha" -> if (hasUpdates) "updates" else "recent"
                                else -> "recent"
                            }
                        }
                    ) {
                        Text(
                            when (sortMode) {
                                "alpha" -> "Ordem: A–Z"
                                "updates" -> "Ordem: Novos"
                                else -> "Ordem: Recentes"
                            },
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nenhum favorito corresponde ao filtro.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 140.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.url }) { entity ->
                        val model = MangaModel(
                            url = entity.url,
                            id = entity.id,
                            title = entity.title,
                            coverUrl = entity.coverUrl,
                            description = entity.description,
                            genres = if (entity.genres.isBlank()) emptyList() else entity.genres.split(","),
                            isNsfw = entity.isNsfw,
                            sourceId = entity.sourceId,
                            status = entity.status,
                            originalLanguage = entity.originalLanguage,
                            year = entity.year
                        )
                        val newCount = updateCounts[entity.url] ?: 0
                        SwipeableLibraryItem(
                            onDelete = { onDeleteFavorite(entity.url) },
                            onRefresh = { onMangaClick(model) },
                            deleteLabel = "Remover",
                            refreshLabel = "Abrir",
                            testTag = "favorite_swipe_item_${entity.id}"
                        ) {
                            MangaCard(
                                manga = model,
                                onClick = { onMangaClick(model) },
                                isFavorite = true,
                                onMarkReadToggle = onMarkReadToggle?.let { toggle -> { toggle(model) } },
                                onNotInterestedToggle = onNotInterestedToggle?.let { toggle -> { toggle(model) } },
                                badgeText = if (newCount > 0) "+$newCount" else null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryList(
    history: List<ProgressEntity>,
    markedReadMangas: List<MangaEntity> = emptyList(),
    notInterestedMangas: List<MangaEntity> = emptyList(),
    onContinueReading: (ProgressEntity) -> Unit,
    onDeleteHistory: (String) -> Unit = {},
    onMangaClick: (MangaModel) -> Unit = {},
    onRestoreMarkedRead: (String) -> Unit = {},
    onRestoreNotInterested: (String) -> Unit = {}
) {
    val hiddenUrls = remember(markedReadMangas, notInterestedMangas) {
        (markedReadMangas + notInterestedMangas).mapTo(mutableSetOf()) { it.url }
    }
    val activeHistory = remember(history, hiddenUrls) {
        if (hiddenUrls.isEmpty()) history else history.filterNot { it.mangaUrl in hiddenUrls }
    }
    var showMarkedReadFolder by rememberSaveable { mutableStateOf(false) }
    var showNotInterestedFolder by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("history_list")
    ) {
        item(key = "marked_read_folder") {
            MarkedReadFolderSection(
                markedReadMangas = markedReadMangas,
                expanded = showMarkedReadFolder,
                onToggleExpanded = { showMarkedReadFolder = !showMarkedReadFolder },
                onMangaClick = onMangaClick,
                onRestoreMarkedRead = onRestoreMarkedRead
            )
        }
        item(key = "not_interested_folder") {
            NotInterestedFolderSection(
                notInterestedMangas = notInterestedMangas,
                expanded = showNotInterestedFolder,
                onToggleExpanded = { showNotInterestedFolder = !showNotInterestedFolder },
                onMangaClick = onMangaClick,
                onRestoreNotInterested = onRestoreNotInterested
            )
        }

        if (activeHistory.isEmpty()) {
            item(key = "empty_history") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Sem Histórico",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Nenhum histórico recente",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "O progresso de leitura será salvo automaticamente aqui.",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item(key = "swipe_hint") {
                SwipeGestureHintHeader()
            }
            items(activeHistory, key = { "${it.mangaUrl}_${it.chapterId}" }) { progress ->
                SwipeableLibraryItem(
                    onDelete = { onDeleteHistory(progress.mangaUrl) },
                    onRefresh = { onContinueReading(progress) },
                    deleteLabel = "Excluir Histórico",
                    refreshLabel = "Continuar",
                    testTag = "history_swipe_item_${progress.chapterId}"
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onContinueReading(progress) }
                            .testTag("history_item_${progress.chapterId}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(PrimaryPurple.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Book,
                                    contentDescription = null,
                                    tint = PrimaryPurple
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = progress.chapterTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val currentPage = progress.lastPageRead + 1
                                val total = progress.totalPages
                                val offsetText = if (progress.scrollOffset > 0) " • Posição exata" else ""
                                Text(
                                    text = "Progresso: Página $currentPage de $total$offsetText",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val progressFraction = if (total > 0) currentPage.toFloat() / total.toFloat() else 0f
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = AccentGold,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Continuar",
                                tint = PrimaryPurple
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkedReadFolderSection(
    markedReadMangas: List<MangaEntity>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onMangaClick: (MangaModel) -> Unit,
    onRestoreMarkedRead: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("read_hidden_folder_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("read_hidden_folder_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Já lidos (${markedReadMangas.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (markedReadMangas.isEmpty()) "Nenhuma obra oculta"
                        else "Ocultos das pesquisas e da tela inicial",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Fechar pasta Já lidos" else "Abrir pasta Já lidos",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (markedReadMangas.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Toque no ícone de livro em uma obra para marcá-la como já lida e ocultá-la. Ela ficará salva aqui para você reativar quando quiser.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        markedReadMangas.forEach { entity ->
                            val model = MangaModel(
                                url = entity.url,
                                id = entity.id,
                                title = entity.title,
                                coverUrl = entity.coverUrl,
                                description = entity.description,
                                genres = if (entity.genres.isBlank()) emptyList() else entity.genres.split(","),
                                isNsfw = entity.isNsfw,
                                sourceId = entity.sourceId,
                                status = entity.status,
                                originalLanguage = entity.originalLanguage,
                                year = entity.year
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onMangaClick(model) }
                                    .testTag("read_hidden_item_${entity.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = entity.coverUrl,
                                        contentDescription = entity.title,
                                        modifier = Modifier
                                            .size(width = 40.dp, height = 56.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entity.title,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = entity.sourceId.uppercase(),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = { onRestoreMarkedRead(entity.url) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("restore_read_manga_${entity.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Restore,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reativar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotInterestedFolderSection(
    notInterestedMangas: List<MangaEntity>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onMangaClick: (MangaModel) -> Unit,
    onRestoreNotInterested: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("not_interested_folder_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("not_interested_folder_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sem interesse (${notInterestedMangas.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (notInterestedMangas.isEmpty()) "Nenhuma obra oculta"
                        else "Ocultos das pesquisas e da tela inicial",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Fechar pasta Sem interesse" else "Abrir pasta Sem interesse",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (notInterestedMangas.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Toque no ícone de bloqueio em uma obra para marcá-la como sem interesse. Ela ficará separada aqui para você reativar quando quiser.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        notInterestedMangas.forEach { entity ->
                            val model = MangaModel(
                                url = entity.url,
                                id = entity.id,
                                title = entity.title,
                                coverUrl = entity.coverUrl,
                                description = entity.description,
                                genres = if (entity.genres.isBlank()) emptyList() else entity.genres.split(","),
                                isNsfw = entity.isNsfw,
                                sourceId = entity.sourceId,
                                status = entity.status,
                                originalLanguage = entity.originalLanguage,
                                year = entity.year
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onMangaClick(model) }
                                    .testTag("not_interested_item_${entity.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = entity.coverUrl,
                                        contentDescription = entity.title,
                                        modifier = Modifier
                                            .size(width = 40.dp, height = 56.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entity.title,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = entity.sourceId.uppercase(),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = { onRestoreNotInterested(entity.url) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("restore_not_interested_manga_${entity.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Restore,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reativar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksList(
    bookmarks: List<BookmarkEntity>,
    onOpenBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (Long) -> Unit
) {
    if (bookmarks.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = "Sem Marcadores",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Nenhum marcador salvo",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Toque no ícone de marcador durante a leitura para salvar páginas favoritas.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            SwipeGestureHintHeader()
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(bookmarks) { bookmark ->
                    SwipeableLibraryItem(
                        onDelete = { onDeleteBookmark(bookmark.id) },
                        onRefresh = { onOpenBookmark(bookmark) },
                        deleteLabel = "Excluir Marcador",
                        refreshLabel = "Abrir Página",
                        testTag = "bookmark_swipe_item_${bookmark.id}"
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenBookmark(bookmark) }
                                .testTag("bookmark_item_${bookmark.id}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Card(
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    if (bookmark.mangaCoverUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = bookmark.mangaCoverUrl,
                                            contentDescription = bookmark.mangaTitle,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(PrimaryPurple.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Bookmark,
                                                contentDescription = null,
                                                tint = AccentGold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bookmark.mangaTitle,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${bookmark.chapterTitle} • Página ${bookmark.pageIndex + 1}",
                                            fontSize = 13.sp,
                                            color = PrimaryPurple,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (bookmark.isAutoBookmark) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "AUTO",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AccentGold,
                                                modifier = Modifier
                                                    .background(AccentGold.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    if (bookmark.scrollOffset > 0) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (bookmark.isAutoBookmark) "Posição exata salva automaticamente (+${bookmark.scrollOffset}px)" else "Posição exata: +${bookmark.scrollOffset}px",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (bookmark.note.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = bookmark.note,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(onClick = { onDeleteBookmark(bookmark.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Excluir Marcador",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
