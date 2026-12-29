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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
    onExportDownloads: (List<DownloadEntity>) -> Unit = {}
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
                    updateCounts = favoriteUpdateCounts
                )
                1 -> BookmarksList(
                    bookmarks = bookmarks,
                    onOpenBookmark = onOpenBookmark,
                    onDeleteBookmark = onDeleteBookmark
                )
                2 -> HistoryList(
                    history = history,
                    onContinueReading = onContinueReading,
                    onDeleteHistory = onDeleteHistory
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
private fun SwipeGestureHintHeader() {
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
    updateCounts: Map<String, Int> = emptyMap()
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
    onContinueReading: (ProgressEntity) -> Unit,
    onDeleteHistory: (String) -> Unit = {}
) {
    if (history.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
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
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            SwipeGestureHintHeader()
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(history) { progress ->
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
}

fun naturalAlphabeticalCompare(a: String, b: String): Int {
    val cleanA = formatChapterTitle(a).trim()
    val cleanB = formatChapterTitle(b).trim()

    val regex = Regex("(\\d+)|([^\\d]+)")
    val tokensA = regex.findAll(cleanA).map { it.value }.toList()
    val tokensB = regex.findAll(cleanB).map { it.value }.toList()

    val size = minOf(tokensA.size, tokensB.size)
    for (i in 0 until size) {
        val tA = tokensA[i]
        val tB = tokensB[i]
        val numA = tA.toLongOrNull()
        val numB = tB.toLongOrNull()

        val cmp = if (numA != null && numB != null) {
            numA.compareTo(numB)
        } else {
            tA.compareTo(tB, ignoreCase = true)
        }
        if (cmp != 0) return cmp
    }
    val sizeCmp = tokensA.size.compareTo(tokensB.size)
    return if (sizeCmp != 0) sizeCmp else cleanA.compareTo(cleanB, ignoreCase = true)
}

data class MangaDownloadGroup(
    val mangaUrl: String,
    val mangaTitle: String,
    val mangaCoverUrl: String,
    val sourceId: String,
    val chapters: List<DownloadEntity>
) {
    val totalCount: Int get() = chapters.size
    val completedCount: Int get() = chapters.count { it.downloadState == DownloadEntity.STATE_COMPLETED }
    val downloadingCount: Int get() = chapters.count { it.downloadState == DownloadEntity.STATE_DOWNLOADING }
    val preparingCount: Int get() = chapters.count { it.downloadState == DownloadEntity.STATE_PREPARING }
    val queuedCount: Int get() = chapters.count { it.downloadState == DownloadEntity.STATE_QUEUED }
    val retryingCount: Int get() = chapters.count { it.downloadState == DownloadEntity.STATE_RETRYING }
    val failedCount: Int get() = chapters.count { it.downloadState == DownloadEntity.STATE_FAILED }
    val isAllCompleted: Boolean get() = totalCount > 0 && completedCount == totalCount
    val progressFraction: Float get() = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
}

fun groupDownloadsByManga(downloads: List<DownloadEntity>): List<MangaDownloadGroup> {
    if (downloads.isEmpty() && downloads.none { true }) return emptyList()
    val grouped = downloads.groupBy { it.mangaUrl }
    return grouped.map { (url, items) ->
        val first = items.first()
        val sortedChapters = items.sortedWith(Comparator { a, b ->
            naturalAlphabeticalCompare(a.chapterTitle, b.chapterTitle)
        })
        MangaDownloadGroup(
            mangaUrl = url,
            mangaTitle = first.mangaTitle.ifBlank { "Sem título" },
            mangaCoverUrl = first.mangaCoverUrl,
            sourceId = first.sourceId,
            chapters = sortedChapters
        )
    }.sortedWith(Comparator { g1, g2 ->
        naturalAlphabeticalCompare(g1.mangaTitle, g2.mangaTitle)
    })
}

@Composable
private fun DownloadsList(
    downloads: List<DownloadEntity>,
    isEnqueueing: Boolean,
    queueError: String?,
    onRetryDownload: (MangaModel, ChapterModel) -> Unit,
    onReadDownloadedChapter: (MangaModel, ChapterModel) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onDeleteDownloads: (List<String>) -> Unit,
    isDeleting: Boolean,
    deletionError: String?,
    onExportDownloads: (List<DownloadEntity>) -> Unit = {}
) {
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    var rangeGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var rangeStart by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDeletion by remember { mutableStateOf<List<String>?>(null) }
    val available = downloads.map { it.chapterId }.toSet()
    val effectiveSelection = selected.intersect(available)
    if (confirmDeletion != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmDeletion = null },
        title = { Text("Excluir capítulos baixados?") },
        text = { Text("Excluir ${confirmDeletion!!.size} capítulo(s) do aparelho? Downloads em andamento serão cancelados. Favoritos e histórico serão mantidos.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            onDeleteDownloads(confirmDeletion!!)
            confirmDeletion = null
            selected = emptySet()
            rangeGroup = null
            rangeStart = null
        }, modifier = Modifier.testTag("confirm_delete_downloads")) { Text("Excluir") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDeletion = null }) { Text("Cancelar") } })
    if (downloads.isEmpty() && !isEnqueueing && queueError == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Sem Downloads",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Nenhum capítulo baixado",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Baixe capítulos para ler sem conexão com a internet.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        val groups = remember(downloads) { groupDownloadsByManga(downloads) }
        var expandedMangaUrls by rememberSaveable { mutableStateOf<Set<String>?>(null) }
        val effectiveExpanded = expandedMangaUrls ?: if (groups.size <= 1) groups.map { it.mangaUrl }.toSet() else emptySet()

        Column(modifier = Modifier.fillMaxSize()) {
            if (deletionError != null) Text(deletionError, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            if (isDeleting) Text("Excluindo capítulos…", modifier = Modifier.padding(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { selecting = !selecting; selected = emptySet(); rangeGroup = null; rangeStart = null }, enabled = !isDeleting,
                    modifier = Modifier.testTag("select_downloads")) { Text(if (selecting) "Concluir seleção" else "Selecionar") }
                if (selecting) TextButton(onClick = { selected = if (effectiveSelection.size == available.size) emptySet() else available }, enabled = !isDeleting,
                    modifier = Modifier.testTag("select_all_downloads")) { Text(if (effectiveSelection.size == available.size) "Desmarcar todos" else "Selecionar todos") }
            }
            if (selecting) {
                val selectedCompleted = remember(downloads, effectiveSelection) {
                    downloads.filter { it.chapterId in effectiveSelection && it.downloadState == DownloadEntity.STATE_COMPLETED }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${effectiveSelection.size} selecionados", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                onExportDownloads(selectedCompleted)
                                selecting = false
                                selected = emptySet()
                                rangeGroup = null
                                rangeStart = null
                            },
                            enabled = selectedCompleted.isNotEmpty() && !isDeleting,
                            modifier = Modifier.testTag("export_selected_downloads")
                        ) { Text("Exportar ZIP") }
                        TextButton(
                            onClick = { confirmDeletion = effectiveSelection.toList() },
                            enabled = effectiveSelection.isNotEmpty() && !isDeleting,
                            modifier = Modifier.testTag("delete_selected_downloads")
                        ) { Text("Excluir selecionados") }
                    }
                }
            }
            if (rangeGroup != null) Text(if (rangeStart == null) "Intervalo: toque no primeiro capítulo." else "Intervalo: toque no último capítulo.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            if (!selecting) SwipeGestureHintHeader()
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item { DownloadSummary(downloads, isEnqueueing = isEnqueueing, error = queueError) }

                if (groups.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Obras (${groups.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (groups.size > 1) {
                                val allExpanded = groups.all { effectiveExpanded.contains(it.mangaUrl) }
                                TextButton(
                                    onClick = {
                                        expandedMangaUrls = if (allExpanded) {
                                            emptySet()
                                        } else {
                                            groups.map { it.mangaUrl }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("toggle_expand_all_downloads")
                                ) {
                                    Icon(
                                        imageVector = if (allExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = PrimaryPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (allExpanded) "Recolher todos" else "Expandir todos",
                                        fontSize = 12.sp,
                                        color = PrimaryPurple,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    items(groups, key = { it.mangaUrl }) { group ->
                        val isExpanded = effectiveExpanded.contains(group.mangaUrl)
                        MangaDownloadGroupCard(
                            group = group,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedMangaUrls = if (isExpanded) {
                                    effectiveExpanded - group.mangaUrl
                                } else {
                                    effectiveExpanded + group.mangaUrl
                                }
                            },
                            onRetryDownload = onRetryDownload,
                            onReadDownloadedChapter = onReadDownloadedChapter,
                            onDeleteDownload = onDeleteDownload,
                            selecting = selecting,
                            selected = effectiveSelection,
                            selectionEnabled = !isDeleting,
                            onSelect = { id ->
                                if (rangeGroup == group.mangaUrl) {
                                    val first = rangeStart
                                    if (first == null) rangeStart = id else {
                                        selected = effectiveSelection + com.example.data.download.downloadInterval(group.chapters.map { it.chapterId }, first, id)
                                        rangeGroup = null; rangeStart = null
                                    }
                                } else selected = if (id in effectiveSelection) effectiveSelection - id else effectiveSelection + id
                            },
                            onSelectGroup = { selected = effectiveSelection + group.chapters.map { it.chapterId } },
                            onSelectRange = { rangeGroup = group.mangaUrl; rangeStart = null },
                            onExportDownloads = onExportDownloads
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaDownloadGroupCard(
    group: MangaDownloadGroup,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onRetryDownload: (MangaModel, ChapterModel) -> Unit,
    onReadDownloadedChapter: (MangaModel, ChapterModel) -> Unit,
    onDeleteDownload: (String) -> Unit,
    selecting: Boolean,
    selected: Set<String>,
    selectionEnabled: Boolean,
    onSelect: (String) -> Unit,
    onSelectGroup: () -> Unit,
    onSelectRange: () -> Unit,
    onExportDownloads: (List<DownloadEntity>) -> Unit = {}
) {
    val mangaModel = remember(group) {
        MangaModel(
            url = group.mangaUrl,
            id = group.mangaUrl.hashCode().toString(),
            title = group.mangaTitle,
            coverUrl = group.mangaCoverUrl,
            sourceId = group.sourceId
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .testTag("download_manga_group_${group.mangaUrl.hashCode()}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Group Header (always visible, tap anywhere on header to expand/collapse)
            Surface(
                color = if (isExpanded) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() }
                    .testTag("download_group_header_${group.mangaUrl.hashCode()}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(width = 46.dp, height = 62.dp)
                    ) {
                        AsyncImage(
                            model = group.mangaCoverUrl,
                            contentDescription = group.mangaTitle,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.mangaTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("download_group_title_${group.mangaUrl.hashCode()}")
                        )
                        Spacer(modifier = Modifier.height(3.dp))

                        val summaryText = if (group.isAllCompleted) {
                            "Baixou todos os ${group.totalCount} capítulos"
                        } else {
                            "Baixou ${group.completedCount} de ${group.totalCount}"
                        }

                        val statusDetail = buildList {
                            if (group.downloadingCount > 0) add("${group.downloadingCount} baixando")
                            if (group.queuedCount > 0) add("${group.queuedCount} na fila")
                            if (group.preparingCount > 0) add("${group.preparingCount} preparando")
                            if (group.failedCount > 0) add("${group.failedCount} com falha")
                        }.joinToString(" · ")

                        Text(
                            text = if (statusDetail.isNotEmpty() && !group.isAllCompleted) "$summaryText · $statusDetail" else summaryText,
                            fontSize = 12.sp,
                            color = when {
                                group.failedCount > 0 -> MaterialTheme.colorScheme.error
                                group.isAllCompleted -> Color(0xFF4CAF50)
                                else -> PrimaryPurple
                            },
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("download_group_summary_${group.mangaUrl.hashCode()}")
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        if (group.isAllCompleted) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Pronto para ler offline",
                                    fontSize = 11.sp,
                                    color = Color(0xFF4CAF50)
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                progress = { group.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = PrimaryPurple,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("toggle_expand_group_${group.mangaUrl.hashCode()}")
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Recolher capítulos" else "Mostrar capítulos",
                            tint = PrimaryPurple
                        )
                    }
                }
            }

            // Expanded Chapter List (Alphabetically sorted!)
            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Capítulos (${group.chapters.size}) em ordem alfabética:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (!selecting && group.completedCount > 0) {
                            TextButton(
                                onClick = {
                                    onExportDownloads(group.chapters.filter { it.downloadState == DownloadEntity.STATE_COMPLETED })
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("export_group_${group.mangaUrl.hashCode()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Archive,
                                    contentDescription = "Exportar ZIP",
                                    tint = PrimaryPurple,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Exportar ZIP",
                                    fontSize = 11.sp,
                                    color = PrimaryPurple,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (selecting) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onSelectGroup, enabled = selectionEnabled) { Text("Todos desta obra") }
                        TextButton(onClick = onSelectRange, enabled = selectionEnabled,
                            modifier = Modifier.testTag("select_range_${group.mangaUrl.hashCode()}")) { Text("Selecionar intervalo") }
                    }
                    group.chapters.forEach { download ->
                        val chapterModel = ChapterModel(
                            id = download.chapterId,
                            title = download.chapterTitle,
                            chapterUrl = download.chapterUrl
                        )

                        SwipeableLibraryItem(
                            onDelete = if (selecting) null else ({ onDeleteDownload(download.chapterId) }),
                            onRefresh = {
                                if (selecting) onSelect(download.chapterId)
                                else if (download.downloadState == DownloadEntity.STATE_COMPLETED) onReadDownloadedChapter(mangaModel, chapterModel)
                                else if (download.downloadState == DownloadEntity.STATE_FAILED) onRetryDownload(mangaModel, chapterModel)
                            },
                            deleteLabel = "Excluir Download",
                            refreshLabel = when (download.downloadState) {
                                DownloadEntity.STATE_COMPLETED -> "Ler Offline"
                                DownloadEntity.STATE_FAILED -> "Tentar novamente"
                                else -> "Aguardando conclusão"
                            },
                            testTag = "download_swipe_item_${download.chapterId}"
                        ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = if (selecting) selectionEnabled else download.downloadState == DownloadEntity.STATE_COMPLETED) {
                                        if (selecting) onSelect(download.chapterId) else onReadDownloadedChapter(mangaModel, chapterModel)
                                    }
                                    .testTag("download_item_${download.chapterId}"),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selecting) androidx.compose.material3.Checkbox(
                                        checked = download.chapterId in selected, enabled = selectionEnabled,
                                        onCheckedChange = { onSelect(download.chapterId) },
                                        modifier = Modifier.testTag("select_download_${download.chapterId}"))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = formatChapterTitle(download.chapterTitle),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        if (download.downloadState == DownloadEntity.STATE_COMPLETED) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = Color(0xFF4CAF50),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "${download.totalPages} páginas baixadas (Offline)",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = download.statusText(),
                                                fontSize = 11.sp,
                                                color = if (download.downloadState == DownloadEntity.STATE_FAILED) MaterialTheme.colorScheme.error else PrimaryPurple,
                                                modifier = Modifier.testTag("download_status_${download.chapterId}")
                                            )
                                        }
                                    }

                                    if (!selecting && download.downloadState == DownloadEntity.STATE_COMPLETED) {
                                        IconButton(
                                            onClick = { onExportDownloads(listOf(download)) },
                                            modifier = Modifier.testTag("export_download_${download.chapterId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Archive,
                                                contentDescription = "Exportar capítulo em ZIP",
                                                tint = PrimaryPurple,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    if (!selecting && download.downloadState == DownloadEntity.STATE_FAILED) {
                                        IconButton(
                                            onClick = { onRetryDownload(mangaModel, chapterModel) },
                                            modifier = Modifier.testTag("retry_download_${download.chapterId}")
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = "Tentar download novamente")
                                        }
                                    }
                                    if (!selecting) IconButton(onClick = { onDeleteDownload(download.chapterId) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Excluir Download",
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
