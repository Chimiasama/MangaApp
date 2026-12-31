package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DownloadEntity
import com.example.source.ChapterModel

@Composable
internal fun ChapterGroupHeader(
    groupTitle: String,
    chapterCount: Int,
    isExpanded: Boolean,
    hasReadingProgress: Boolean,
    allDownloaded: Boolean,
    isSelectionMode: Boolean,
    allSelectedInGroup: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelectGroup: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onToggleExpand)
            .testTag("chapter_group_header_$groupTitle"),
        colors = CardDefaults.cardColors(
            containerColor = if (isExpanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            }
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = groupTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (hasReadingProgress) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Lendo",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (allDownloaded) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Baixado",
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$chapterCount capítulos",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSelectionMode) {
                    TextButton(
                        onClick = onToggleSelectGroup,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (allSelectedInGroup) "Desmarcar 50" else "Marcar 50",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Recolher" else "Expandir",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChapterRowItem(
    chapter: ChapterModel,
    isCurrentReading: Boolean,
    isRead: Boolean,
    onToggleRead: () -> Unit,
    downloadRecord: DownloadEntity?,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onChapterClick: () -> Unit,
    onLongPress: () -> Unit,
    onDownloadChapter: () -> Unit,
    onDeleteDownload: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (chapter.isUnavailable) {
                    Modifier.clickable(onClick = onChapterClick)
                } else if (isSelectionMode) {
                    Modifier.clickable(onClick = onToggleSelect)
                } else {
                    Modifier.pointerInput(chapter.id) {
                        detectTapGestures(
                            onTap = { onChapterClick() },
                            onLongPress = { onLongPress() }
                        )
                    }
                }
            )
            .testTag("chapter_item_${chapter.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (chapter.isUnavailable) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
            } else if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            } else if (isCurrentReading) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode && !chapter.isUnavailable) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("chapter_checkbox_${chapter.id}")
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                if (chapter.isUnavailable) {
                    Text(
                        text = "Indisponível (DMCA)",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("chapter_unavailable_${chapter.id}")
                    )
                } else if (isRead) {
                    Text(
                        text = "✓ Lido",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("chapter_read_${chapter.id}")
                    )
                }
                Text(
                    text = formatChapterTitle(chapter.title),
                    fontWeight = if (chapter.isUnavailable) FontWeight.Normal else FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = when {
                        chapter.isUnavailable -> MaterialTheme.colorScheme.onSurfaceVariant
                        isCurrentReading || isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (chapter.dateUpload.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = chapter.dateUpload,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (chapter.isUnavailable) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = "Indisponível por DMCA",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "DMCA",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                return@Row
            }

            // Read status is independent of download status.
            IconButton(onClick = onToggleRead, modifier = Modifier.testTag("chapter_toggle_read_${chapter.id}")) {
                Icon(
                    imageVector = if (isRead) Icons.Default.CheckCircle else Icons.Default.Checklist,
                    contentDescription = if (isRead) "Marcar como não lido" else "Marcar como lido",
                    tint = if (isRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Download Action / Status
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (downloadRecord?.downloadState) {
                    DownloadEntity.STATE_COMPLETED -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Capítulo Baixado",
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = onDeleteDownload,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Excluir Download",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    DownloadEntity.STATE_FAILED -> {
                        Text("Falha", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                        IconButton(onClick = onDownloadChapter, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Download, contentDescription = "Tentar download novamente", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    DownloadEntity.STATE_QUEUED, DownloadEntity.STATE_PREPARING, DownloadEntity.STATE_RETRYING -> {
                        Text(
                            when (downloadRecord.downloadState) {
                                DownloadEntity.STATE_PREPARING -> "Preparando…"
                                DownloadEntity.STATE_RETRYING -> "Aguardando…"
                                else -> "Na fila"
                            },
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            modifier = Modifier.testTag("chapter_download_pending_${chapter.id}")
                        )
                    }
                    DownloadEntity.STATE_DOWNLOADING -> {
                        val percent = (downloadRecord.downloadProgress * 100).toInt()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                progress = { downloadRecord.downloadProgress },
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$percent%",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    else -> {
                        IconButton(
                            onClick = onDownloadChapter,
                            modifier = Modifier.size(32.dp).testTag("download_button_${chapter.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Baixar Capítulo",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Ler Capítulo",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatChapterNumDisplay(num: Float): String {
    return if (num % 1f == 0f) num.toInt().toString() else num.toString()
}

internal fun getChunkTitle(chunk: List<ChapterModel>, sortAscending: Boolean, chunkIndex: Int, totalChunks: Int): String {
    if (chunk.isEmpty()) return "Grupo ${chunkIndex + 1}"
    val nums = chunk.map { it.chapterNumber }.filter { it > 0 }
    return if (nums.isNotEmpty()) {
        val firstNum = chunk.first().chapterNumber
        val lastNum = chunk.last().chapterNumber
        val firstStr = if (firstNum > 0) formatChapterNumDisplay(firstNum) else "1"
        val lastStr = if (lastNum > 0) formatChapterNumDisplay(lastNum) else "${chunk.size}"
        if (firstStr == lastStr) "Capítulo $firstStr" else "Capítulos $firstStr a $lastStr"
    } else {
        "Grupo ${chunkIndex + 1} (${chunk.size} capítulos)"
    }
}

internal sealed interface ChapterDisplayEntry {
    val key: String
    val chapters: List<ChapterModel>

    data class AvailableChunk(
        override val key: String,
        override val chapters: List<ChapterModel>,
        val chunkIndex: Int,
        val totalChunks: Int
    ) : ChapterDisplayEntry

    data class UnavailableGroup(
        override val key: String,
        override val chapters: List<ChapterModel>
    ) : ChapterDisplayEntry
}

/**
 * Splits a sorted chapter list into consecutive available chunks (up to [chunkSize] each)
 * and consecutive unavailable/DMCA blocks so removed chapters never clutter the list.
 */
internal fun buildChapterDisplayEntries(
    sortedChapters: List<ChapterModel>,
    chunkSize: Int = 50
): List<ChapterDisplayEntry> {
    if (sortedChapters.isEmpty()) return emptyList()
    val rawRuns = mutableListOf<Pair<Boolean, List<ChapterModel>>>()
    var currentUnavailable = sortedChapters.first().isUnavailable
    var currentRun = mutableListOf<ChapterModel>()
    for (ch in sortedChapters) {
        if (ch.isUnavailable != currentUnavailable) {
            rawRuns.add(currentUnavailable to currentRun)
            currentUnavailable = ch.isUnavailable
            currentRun = mutableListOf()
        }
        currentRun.add(ch)
    }
    if (currentRun.isNotEmpty()) rawRuns.add(currentUnavailable to currentRun)

    val availableTotal = rawRuns.filterNot { it.first }.sumOf { (_, run) -> (run.size + chunkSize - 1) / chunkSize }
    var availableIndex = 0
    return rawRuns.flatMapIndexed { runIdx, (unavailable, run) ->
        if (unavailable) {
            val firstId = run.first().id
            val lastId = run.last().id
            listOf(ChapterDisplayEntry.UnavailableGroup("dmca_${runIdx}_${firstId}_$lastId", run))
        } else {
            run.chunked(chunkSize).map { chunk ->
                val idx = availableIndex++
                ChapterDisplayEntry.AvailableChunk("avail_${idx}_${chunk.first().id}", chunk, idx, availableTotal)
            }
        }
    }
}

@Composable
internal fun UnavailableChapterGroupHeader(
    chapters: List<ChapterModel>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val firstStr = formatChapterNumDisplay(chapters.first().chapterNumber)
    val lastStr = formatChapterNumDisplay(chapters.last().chapterNumber)
    val title = if (chapters.size == 1 || firstStr == lastStr) {
        "Capítulo $firstStr"
    } else {
        "Capítulos $firstStr a $lastStr"
    }
    val subtitle = if (chapters.size == 1) {
        "1 capítulo indisponível (DMCA / removido)"
    } else {
        "${chapters.size} capítulos indisponíveis (DMCA / removidos)"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onToggleExpand)
            .testTag("dmca_group_header_$title"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isExpanded) 0.42f else 0.28f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = "Indisponíveis por DMCA",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Recolher" else "Expandir",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * Removes leading language/origin tags such as [PT-BR], [EN], [PT], [Scan], etc.
 */
fun formatChapterTitle(title: String): String {
    if (title.isBlank()) return title
    return title.replace(Regex("^\\[[^\\]]+\\]\\s*"), "").trim()
}

/**
 * Cleans synopsis by removing markdown dividers, external source links, origin notes, and junk tags.
 */
fun cleanDescription(description: String): String {
    if (description.isBlank()) return "Sem descrição disponível."

    val lines = description.lines()
    val cleanedLines = mutableListOf<String>()

    for (line in lines) {
        val trimmed = line.trim()
        val lower = trimmed.lowercase()

        // Discard markdown dividers
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            continue
        }

        // Discard origin/source metadata headers and scan links
        if (lower.startsWith("origem:") || lower.startsWith("fonte:") ||
            lower.startsWith("source:") || lower.startsWith("links:") ||
            lower.startsWith("**links:**") || lower.startsWith("scan:") ||
            lower.startsWith("scanlator:") || lower.startsWith("raw:") ||
            lower.startsWith("official raw:") || lower.startsWith("original webcomic:") ||
            lower.startsWith("track on") || lower.startsWith("alternative titles:")
        ) {
            continue
        }

        // Discard markdown link list items like "* [Official English](...)" or "[Pixiv](...)"
        if (trimmed.startsWith("* [") || trimmed.startsWith("- [") || (trimmed.startsWith("[") && trimmed.contains("]("))) {
            continue
        }

        // Convert [Title](url) -> Title
        var cleanedLine = trimmed.replace(Regex("\\[([^\\]]+)\\]\\([^\\)]+\\)"), "$1")
        // Strip bold/italics markers
        cleanedLine = cleanedLine.replace("**", "").replace("*", "")
        // Strip basic HTML tags
        cleanedLine = cleanedLine.replace(Regex("<[^>]*>"), "")

        cleanedLines.add(cleanedLine)
    }

    val result = cleanedLines.joinToString("\n").trim()
    return if (result.isBlank()) "Sem descrição disponível." else result
}
