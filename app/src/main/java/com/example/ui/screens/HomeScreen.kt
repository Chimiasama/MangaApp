package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.home.HomeQuickFilters
import com.example.source.CatalogFilters
import com.example.source.CatalogTaxonomy
import com.example.source.MangaModel
import com.example.ui.components.CatalogFilterEditor
import com.example.ui.components.MangaCard
import com.example.ui.viewmodel.HomeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    favorites: Set<String>,
    availableSources: List<com.example.source.MangaSource> = emptyList(),
    onSearch: () -> Unit = {},
    onMangaClick: (MangaModel) -> Unit,
    onFavoriteToggle: (MangaModel) -> Unit,
    onMore: (String) -> Unit,
    onRefresh: () -> Unit,
    onContinue: (MangaModel) -> Unit = onMangaClick,
    onQuickFiltersChanged: (HomeQuickFilters) -> Unit = {},
    progressByUrl: Map<String, com.example.data.local.ProgressEntity> = emptyMap(),
    favoriteUpdateCounts: Map<String, Int> = emptyMap(),
    markedReadUrls: Set<String> = emptySet(),
    onMarkReadToggle: ((MangaModel) -> Unit)? = null,
    notInterestedUrls: Set<String> = emptySet(),
    onNotInterestedToggle: ((MangaModel) -> Unit)? = null,
    onVerifySource: ((String) -> Unit)? = null,
    enabledLanguages: Set<String> = com.example.source.ChapterLanguage.ALL_SUPPORTED.toSet()
) {
    val filters = state.quickFilters
    var showAdvancedFilters by rememberSaveable { mutableStateOf(false) }
    val quickSources = availableSources.filter { !it.isNsfw }.map { it.id to it.name }
    val quickLanguages = com.example.ui.components.searchLanguages.filter { it.first != "all" && it.first in enabledLanguages }
    val hasActiveFilter = filters.isActive
    val advancedCount = filters.classifications.activeCount
    fun clearFilters() = onQuickFiltersChanged(
        HomeQuickFilters(language = if ("pt-br" in enabledLanguages) "pt-br" else (enabledLanguages.firstOrNull() ?: "pt-br"))
    )

    if (showAdvancedFilters) {
        var draft by remember(filters.classifications) { mutableStateOf(filters.classifications) }
        ModalBottomSheet(
            onDismissRequest = { showAdvancedFilters = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).imePadding()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        "Filtros da tela inicial",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    CatalogFilterEditor(
                        filters = draft,
                        onChanged = { draft = it },
                        showCombine = true
                    )
                }
                Surface(shadowElevation = 4.dp) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { draft = CatalogFilters() },
                            modifier = Modifier.testTag("home_filters_sheet_clear")
                        ) {
                            Text("Limpar")
                        }
                        Button(
                            onClick = {
                                showAdvancedFilters = false
                                onQuickFiltersChanged(
                                    filters.copy(
                                        genreId = null,
                                        catalogFilters = draft
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("home_filters_sheet_apply")
                        ) {
                            Text(if (draft.activeCount > 0) "Aplicar filtros (${draft.activeCount})" else "Aplicar filtros")
                        }
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().testTag("home_screen")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Explorar", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (hasActiveFilter) {
                TextButton(
                    onClick = {
                        clearFilters()
                    },
                    modifier = Modifier.testTag("home_clear_filters")
                ) {
                    Text("Limpar filtros", style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(
                onClick = { showAdvancedFilters = true },
                modifier = Modifier.testTag("home_open_filters_button")
            ) {
                BadgedBox(
                    badge = {
                        if (advancedCount > 0) Badge { Text("$advancedCount") }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Filtros avançados (incluir e excluir gêneros)"
                    )
                }
            }
        }

        val selectedSourceLabel = quickSources.firstOrNull { it.first == filters.sourceId }?.second ?: "MangaDex"
        val selectedLangLabel = quickLanguages.firstOrNull { it.first == filters.language }?.second ?: "Português"
        var showSourceMenu by rememberSaveable { mutableStateOf(false) }
        var showLangMenu by rememberSaveable { mutableStateOf(false) }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { showSourceMenu = true },
                    modifier = Modifier.fillMaxWidth().testTag("home_source_dropdown"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Fonte: $selectedSourceLabel",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = showSourceMenu, onDismissRequest = { showSourceMenu = false }) {
                    quickSources.forEach { (id, label) ->
                        val source = availableSources.firstOrNull { it.id == id }
                        val singleLang = source?.supportedLanguages?.takeIf { it.size == 1 && "all" !in it }?.firstOrNull()?.uppercase()
                        DropdownMenuItem(
                            text = { Text(label) },
                            leadingIcon = {
                                Checkbox(
                                    checked = filters.sourceId == id,
                                    onCheckedChange = null
                                )
                            },
                            trailingIcon = singleLang?.let { code ->
                                {
                                    Text(
                                        code,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            modifier = Modifier.testTag("home_filter_source_$id"),
                            onClick = {
                                onQuickFiltersChanged(filters.copy(sourceId = id))
                                showSourceMenu = false
                            }
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { showLangMenu = true },
                    modifier = Modifier.fillMaxWidth().testTag("home_lang_dropdown"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Idioma: $selectedLangLabel",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = showLangMenu, onDismissRequest = { showLangMenu = false }) {
                    quickLanguages.forEach { (code, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            leadingIcon = {
                                Checkbox(
                                    checked = filters.language == code,
                                    onCheckedChange = null
                                )
                            },
                            modifier = Modifier.testTag("home_filter_lang_$code"),
                            onClick = {
                                onQuickFiltersChanged(filters.copy(language = code))
                                showLangMenu = false
                            }
                        )
                    }
                }
            }
        }
        val activeIncluded = filters.classifications.included.mapNotNull(CatalogTaxonomy.byId::get)
        val activeExcluded = filters.classifications.excluded.mapNotNull(CatalogTaxonomy.byId::get)
        if (activeExcluded.isNotEmpty() || activeIncluded.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).testTag("home_active_rules_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(activeIncluded, key = { "inc_${it.id}" }) { option ->
                    InputChip(
                        selected = true,
                        onClick = {
                            val next = filters.classifications.without(option.id)
                            onQuickFiltersChanged(filters.copy(genreId = null, catalogFilters = next))
                        },
                        label = { Text("+ ${option.label}", style = MaterialTheme.typography.labelSmall) },
                        trailingIcon = { Icon(Icons.Default.Close, "Remover ${option.label}", Modifier.size(14.dp)) }
                    )
                }
                items(activeExcluded, key = { "exc_${it.id}" }) { option ->
                    InputChip(
                        selected = true,
                        onClick = {
                            val next = filters.classifications.without(option.id)
                            onQuickFiltersChanged(filters.copy(genreId = null, catalogFilters = next))
                        },
                        label = {
                            Text(
                                "− ${option.label}",
                                style = MaterialTheme.typography.labelSmall,
                                textDecoration = TextDecoration.LineThrough
                            )
                        },
                        trailingIcon = { Icon(Icons.Default.Close, "Remover exclusão ${option.label}", Modifier.size(14.dp)) },
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.error,
                            selectedTrailingIconColor = MaterialTheme.colorScheme.error
                        )
                    )
                }
            }
        }
        PullToRefreshBox(isRefreshing = state.isLoading, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
            val hiddenUrls = remember(markedReadUrls, notInterestedUrls) { markedReadUrls + notInterestedUrls }
            val visibleSections = state.sections.mapNotNull { section ->
                if (hiddenUrls.isEmpty() || section.emptyMessage != null) section
                else section.copy(items = section.items.filterNot { it.url in hiddenUrls }).takeIf { it.items.isNotEmpty() }
            }
            LazyColumn(Modifier.fillMaxSize().testTag("home_carousels_list"), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (state.error != null) item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(
                            state.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val verifyUrl = state.verificationUrl
                            if (verifyUrl != null && onVerifySource != null) {
                                TextButton(onClick = { onVerifySource(verifyUrl) }) {
                                    Text("Verificar acesso")
                                }
                            }
                            TextButton(onClick = onRefresh) { Text("Tentar novamente") }
                        }
                    }
                }
                if (!state.isLoading && visibleSections.isEmpty() && state.error == null) item {
                    val currentSource = availableSources.firstOrNull { it.id == filters.sourceId }
                    val unsupportedLang = currentSource != null && !currentSource.supportsLanguage(filters.language)
                    val suggestedLang = if (unsupportedLang) {
                        currentSource.supportedLanguages.firstOrNull { it != "all" }
                    } else null
                    val suggestedLangLabel = suggestedLang?.let { com.example.ui.components.languageLabel(it) }
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when {
                                unsupportedLang -> "A fonte ${currentSource.name} não possui catálogo em $selectedLangLabel." +
                                    if (suggestedLangLabel != null) " Idioma disponível: $suggestedLangLabel." else ""
                                hasActiveFilter -> "Nenhuma obra encontrada com os filtros selecionados."
                                else -> "Nenhuma seção com resultados. Configure a tela inicial nos Ajustes."
                            }
                        )
                        if (suggestedLang != null && suggestedLangLabel != null) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { onQuickFiltersChanged(filters.copy(language = suggestedLang)) },
                                modifier = Modifier.testTag("home_switch_supported_lang")
                            ) {
                                Text("Mudar para $suggestedLangLabel")
                            }
                        }
                        if (hasActiveFilter) {
                            Spacer(Modifier.height(4.dp))
                            TextButton(onClick = {
                                clearFilters()
                            }) { Text("Limpar filtros") }
                        }
                    }
                }
                items(visibleSections, key = { it.id }) { section ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("carousel_section_${section.id}")) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(section.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (section.isLoadingMore) {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(horizontal = 12.dp).size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (section.hasMore) {
                                TextButton(
                                    onClick = { onMore(section.id) },
                                    modifier = Modifier.testTag("carousel_more_${section.id}")
                                ) {
                                    Text("Ver mais")
                                }
                            }
                        }
                        if (section.items.isEmpty() && section.emptyMessage != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .testTag("carousel_empty_${section.id}"),
                                shape = RoundedCornerShape(12.dp),
                                tonalElevation = 1.dp,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterAltOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = section.emptyMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(section.items, key = { it.url }) { manga ->
                                    val progress = if (section.isContinueReading) progressByUrl[manga.url] else null
                                    val progressFraction = progress?.let { p ->
                                        if (p.totalPages > 0) ((p.lastPageRead + 1).toFloat() / p.totalPages.toFloat()).coerceIn(0f, 1f) else null
                                    }
                                    val subtitle = progress?.let { p ->
                                        if (p.totalPages > 0) "${p.chapterTitle} · ${p.lastPageRead + 1}/${p.totalPages}"
                                        else p.chapterTitle
                                    }
                                    val newCount = favoriteUpdateCounts[manga.url] ?: 0
                                    MangaCard(
                                        manga = manga,
                                        onClick = { if (section.isContinueReading) onContinue(manga) else onMangaClick(manga) },
                                        isFavorite = manga.url in favorites,
                                        onFavoriteToggle = { onFavoriteToggle(manga) },
                                        isMarkedRead = manga.url in markedReadUrls,
                                        onMarkReadToggle = onMarkReadToggle?.let { toggle -> { toggle(manga) } },
                                        isNotInterested = manga.url in notInterestedUrls,
                                        onNotInterestedToggle = onNotInterestedToggle?.let { toggle -> { toggle(manga) } },
                                        badgeText = if (newCount > 0) "+$newCount" else null,
                                        subtitle = subtitle,
                                        progressFraction = progressFraction,
                                        modifier = Modifier.width(135.dp)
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
