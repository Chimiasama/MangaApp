package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.DownloadEntity
import com.example.source.ChapterModel
import com.example.source.MangaModel
import com.example.ui.components.DownloadSummary
import com.example.ui.components.statusText
import com.example.ui.theme.PrimaryPurple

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
internal fun DownloadsList(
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
    if (confirmDeletion != null) AlertDialog(
        onDismissRequest = { confirmDeletion = null },
        title = { Text("Excluir capítulos baixados?") },
        text = { Text("Excluir ${confirmDeletion!!.size} capítulo(s) do aparelho? Downloads em andamento serão cancelados. Favoritos e histórico serão mantidos.") },
        confirmButton = {
            TextButton(onClick = {
                onDeleteDownloads(confirmDeletion!!)
                confirmDeletion = null
                selected = emptySet()
                rangeGroup = null
                rangeStart = null
            }, modifier = Modifier.testTag("confirm_delete_downloads")) { Text("Excluir") }
        },
        dismissButton = { TextButton(onClick = { confirmDeletion = null }) { Text("Cancelar") } }
    )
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
                TextButton(
                    onClick = { selecting = !selecting; selected = emptySet(); rangeGroup = null; rangeStart = null },
                    enabled = !isDeleting,
                    modifier = Modifier.testTag("select_downloads")
                ) { Text(if (selecting) "Concluir seleção" else "Selecionar") }
                if (selecting) TextButton(
                    onClick = { selected = if (effectiveSelection.size == available.size) emptySet() else available },
                    enabled = !isDeleting,
                    modifier = Modifier.testTag("select_all_downloads")
                ) { Text(if (effectiveSelection.size == available.size) "Desmarcar todos" else "Selecionar todos") }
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
            if (rangeGroup != null) Text(
                if (rangeStart == null) "Intervalo: toque no primeiro capítulo." else "Intervalo: toque no último capítulo.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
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
                        TextButton(
                            onClick = onSelectRange,
                            enabled = selectionEnabled,
                            modifier = Modifier.testTag("select_range_${group.mangaUrl.hashCode()}")
                        ) { Text("Selecionar intervalo") }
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
                                    if (selecting) Checkbox(
                                        checked = download.chapterId in selected,
                                        enabled = selectionEnabled,
                                        onCheckedChange = { onSelect(download.chapterId) },
                                        modifier = Modifier.testTag("select_download_${download.chapterId}")
                                    )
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
