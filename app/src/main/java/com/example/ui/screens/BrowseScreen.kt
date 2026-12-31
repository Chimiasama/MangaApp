package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.source.BrowseFilterRequest
import com.example.source.CatalogFilters
import com.example.source.CatalogTaxonomy
import com.example.source.FilterSelection
import com.example.source.MangaModel
import com.example.source.activeFilterCount
import com.example.ui.components.MangaCard
import com.example.ui.components.SearchFilterControls
import com.example.ui.components.languageLabel
import com.example.ui.theme.AccentGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.PrimaryPurple
import com.example.ui.viewmodel.BrowseFailure
import com.example.ui.viewmodel.BrowseUiState

private val quickGenres = listOf(
    "genre:action",
    "genre:adventure",
    "genre:comedy",
    "genre:drama",
    "genre:romance",
    "genre:fantasy",
    "genre:horror",
    "public:shounen"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
    state: BrowseUiState,
    onQueryChange: (String) -> Unit = {},
    onSearchSubmit: (String) -> Unit = {},
    onLanguageSelected: (String) -> Unit = {},
    onSourceSelected: (String) -> Unit = {},
    onGenreSelected: (String) -> Unit = {},
    onYearSelected: (String) -> Unit = {},
    onMangaClick: (MangaModel) -> Unit,
    onFavoriteToggle: (MangaModel) -> Unit,
    favoriteUrls: Set<String>,
    onDeleteSearchHistoryItem: (Long) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onClearFilters: () -> Unit = {},
    onCatalogFiltersChanged: (CatalogFilters) -> Unit = {},
    onApplyFilters: ((BrowseFilterRequest) -> Unit)? = null,
    onDiagnoseMangaDex: () -> Unit = {},
    onDismissConnectionDiagnostic: () -> Unit = {},
    diagnosticsEnabled: Boolean = false,
    onPreviewFilters: (BrowseFilterRequest) -> Unit = {},
    onDismissFilterPreview: () -> Unit = {},
    onBackFromSearch: (() -> Unit)? = null,
    markedReadUrls: Set<String> = emptySet(),
    onMarkReadToggle: ((MangaModel) -> Unit)? = null,
    notInterestedUrls: Set<String> = emptySet(),
    onNotInterestedToggle: ((MangaModel) -> Unit)? = null,
    enabledLanguages: Set<String> = com.example.source.ChapterLanguage.ALL_SUPPORTED.toSet()
) {
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var queryInput by remember { mutableStateOf(state.searchQuery) }
    var searchFocused by remember { mutableStateOf(false) }
    LaunchedEffect(state.searchQuery) {
        if (!searchFocused && queryInput != state.searchQuery) {
            queryInput = state.searchQuery
        }
    }

    val keyboardVisible = WindowInsets.isImeVisible
    fun dismissSearchKeyboard() {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    var filtersApplied by rememberSaveable { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }

    val visibleError = if (diagnosticsEnabled) state.errorMessage else when {
        state.errorMessage == null -> null
        state.failure == BrowseFailure.OFFLINE -> "Aguardando conexão para pesquisar novamente."
        state.failure == BrowseFailure.TIMEOUT -> "A fonte demorou para responder. Tente novamente em instantes."
        state.mangaList.isNotEmpty() || state.carouselSections.isNotEmpty() ->
            "Algumas fontes não responderam. Exibindo os mangás disponíveis."
        else -> "Não foi possível acessar a fonte. Tente novamente em instantes."
    }

    LaunchedEffect(diagnosticsEnabled) {
        if (!diagnosticsEnabled) onDismissConnectionDiagnostic()
    }

    val diagnostic = state.connectionDiagnostic
    if (diagnosticsEnabled && (diagnostic.isRunning || diagnostic.report != null)) {
        AlertDialog(
            onDismissRequest = onDismissConnectionDiagnostic,
            title = { Text("Diagnóstico da MangaDex") },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                    if (diagnostic.isRunning) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Comparando três clientes com a mesma consulta. Isso pode levar alguns segundos.")
                    } else SelectionContainer {
                        Text(diagnostic.report.orEmpty(), modifier = Modifier.testTag("mangadex_diagnostic_report"))
                    }
                }
            },
            confirmButton = {
                if (diagnostic.report != null) TextButton(
                    onClick = { clipboard.setText(AnnotatedString(diagnostic.report)) },
                    modifier = Modifier.testTag("copy_mangadex_diagnostic")
                ) { Text("Copiar diagnóstico") }
            },
            dismissButton = {
                TextButton(onClick = onDismissConnectionDiagnostic) {
                    Text(if (diagnostic.isRunning) "Cancelar" else "Fechar")
                }
            }
        )
    }

    val currentRequest = BrowseFilterRequest(
        query = queryInput,
        sourceId = state.selectedSourceId,
        language = state.selectedLanguage,
        yearRange = state.selectedYearRange,
        filters = state.catalogFilters.withLegacy(state.selectedGenre)
    )
    val activeCount = currentRequest.activeFilterCount

    if (showFilters) {
        BrowseFilterSheet(
            initialRequest = currentRequest,
            availableSources = state.availableSources,
            isNsfwEnabled = state.isNsfwEnabled,
            enabledLanguages = enabledLanguages,
            onDismiss = { showFilters = false },
            onApply = { draft ->
                dismissSearchKeyboard()
                filtersApplied = true
                showFilters = false
                if (onApplyFilters != null) {
                    onApplyFilters(draft)
                } else {
                    onSourceSelected(draft.sourceId)
                    onLanguageSelected(draft.language)
                    onYearSelected(draft.yearRange)
                    onCatalogFiltersChanged(draft.filters)
                    onSearchSubmit(queryInput)
                }
            }
        )
    }

    val isFilterOrSearchActive = state.catalogFilters.isActive ||
        filtersApplied ||
        state.searchQuery.isNotBlank() ||
        (state.selectedGenre.isNotBlank() && state.selectedGenre != "all") ||
        state.selectedSourceId != "all" ||
        (state.selectedYearRange.isNotBlank() && state.selectedYearRange != "all")

    BackHandler(enabled = !showFilters && (searchFocused || keyboardVisible || isFilterOrSearchActive || onBackFromSearch != null)) {
        if (searchFocused || keyboardVisible) {
            dismissSearchKeyboard()
        } else if (onBackFromSearch != null) {
            onBackFromSearch()
        } else {
            filtersApplied = false
            onClearFilters()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .testTag("browse_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBackFromSearch != null && isFilterOrSearchActive) {
                    IconButton(
                        onClick = {
                            dismissSearchKeyboard()
                            onBackFromSearch()
                        },
                        modifier = Modifier.testTag("search_back_to_browse")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar para Explorar"
                        )
                    }
                }
                OutlinedTextField(
                    value = queryInput,
                    onValueChange = { queryInput = it; onQueryChange(it) },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { searchFocused = it.isFocused }
                        .testTag("search_input"),
                    placeholder = { Text("Buscar mangás") },
                    leadingIcon = {
                        IconButton(
                            onClick = { dismissSearchKeyboard(); onSearchSubmit(queryInput) },
                            modifier = Modifier.testTag("search_icon_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Buscar")
                        }
                    },
                    trailingIcon = {
                        Row {
                            if (queryInput.isNotEmpty()) IconButton(
                                onClick = { queryInput = ""; onSearchSubmit("") },
                                modifier = Modifier.testTag("search_clear_button")
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpar busca")
                            }
                            if (searchFocused || keyboardVisible) IconButton(
                                onClick = { dismissSearchKeyboard() },
                                modifier = Modifier.testTag("hide_search_keyboard")
                            ) {
                                Icon(Icons.Default.KeyboardHide, contentDescription = "Ocultar teclado")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { dismissSearchKeyboard(); onSearchSubmit(queryInput) }),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )
                IconButton(
                    onClick = { dismissSearchKeyboard(); showFilters = true },
                    modifier = Modifier.testTag("open_filters_button")
                ) {
                    BadgedBox(badge = { if (activeCount > 0) Badge { Text(activeCount.toString()) } }) {
                        Icon(Icons.Default.FilterList, contentDescription = "Filtros: $activeCount ativos")
                    }
                }
            }

            if (activeCount > 0 || isFilterOrSearchActive) {
                Spacer(Modifier.height(6.dp))
                BrowseChipsRow(
                    state = state,
                    activeCount = activeCount,
                    onLanguageSelected = onLanguageSelected,
                    onSourceSelected = onSourceSelected,
                    onYearSelected = onYearSelected,
                    onCatalogFiltersChanged = onCatalogFiltersChanged
                )
            }
        }

        if (state.unclassifiedExcluded > 0) {
            Text(
                "${state.unclassifiedExcluded} obras ocultadas: faltam dados para verificar as exclusões.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("filter_unknown_notice")
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize().testTag("browse_loading"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = CrimsonRed)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if (state.catalogFilters.isActive) "Aplicando filtros…" else "Buscando mangás…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (state.selectedYearRange != "all") {
                                Text(
                                    "A consulta por data pode levar mais tempo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                !isFilterOrSearchActive -> {
                    BrowseIdleContent(
                        state = state,
                        onHistoryClick = { query ->
                            dismissSearchKeyboard()
                            queryInput = query
                            onSearchSubmit(query)
                        },
                        onDeleteHistory = onDeleteSearchHistoryItem,
                        onClearHistory = onClearSearchHistory,
                        onGenreClick = { genreId ->
                            dismissSearchKeyboard()
                            onCatalogFiltersChanged(state.catalogFilters.select(genreId, FilterSelection.INCLUDE))
                        },
                        onOpenFilters = {
                            dismissSearchKeyboard()
                            showFilters = true
                        }
                    )
                }

                state.mangaList.isEmpty() -> {
                    BrowseErrorContent(
                        state = state,
                        visibleError = visibleError,
                        diagnosticsEnabled = diagnosticsEnabled,
                        onCopyError = { error -> clipboard.setText(AnnotatedString(error)) },
                        onTryAllLanguages = { onLanguageSelected("all") },
                        onClearFilters = {
                            queryInput = ""
                            filtersApplied = false
                            onClearFilters()
                        },
                        onRetry = onRefresh,
                        onDiagnoseMangaDex = onDiagnoseMangaDex
                    )
                }

                else -> {
                    BrowseResultsGrid(
                        state = state,
                        visibleError = visibleError,
                        favoriteUrls = favoriteUrls,
                        markedReadUrls = markedReadUrls,
                        notInterestedUrls = notInterestedUrls,
                        isFilterOrSearchActive = isFilterOrSearchActive,
                        onRefresh = onRefresh,
                        onClear = {
                            queryInput = ""
                            filtersApplied = false
                            onClearFilters()
                            onSearchSubmit("")
                        },
                        onMangaClick = { manga ->
                            dismissSearchKeyboard()
                            onMangaClick(manga)
                        },
                        onFavoriteToggle = onFavoriteToggle,
                        onMarkReadToggle = onMarkReadToggle,
                        onNotInterestedToggle = onNotInterestedToggle
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseFilterSheet(
    initialRequest: BrowseFilterRequest,
    availableSources: List<com.example.source.MangaSource>,
    isNsfwEnabled: Boolean,
    enabledLanguages: Set<String> = com.example.source.ChapterLanguage.ALL_SUPPORTED.toSet(),
    onDismiss: () -> Unit,
    onApply: (BrowseFilterRequest) -> Unit
) {
    var draft by remember { mutableStateOf(initialRequest) }
    val draftCount = draft.activeFilterCount

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                Text("Filtros", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                SearchFilterControls(draft, availableSources, isNsfwEnabled = isNsfwEnabled, enabledLanguages = enabledLanguages) { draft = it }
            }
            Surface(shadowElevation = 4.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val defaultLang = if ("pt-br" in enabledLanguages) "pt-br" else (enabledLanguages.firstOrNull() ?: "pt-br")
                            draft = BrowseFilterRequest(draft.query, "all", defaultLang, "all", CatalogFilters())
                        },
                        modifier = Modifier.testTag("clear_all_filters_button")
                    ) {
                        Text("Limpar")
                    }
                    Button(
                        onClick = { onApply(draft) },
                        modifier = Modifier.weight(1f).testTag("close_filters_button")
                    ) {
                        Text(if (draftCount > 0) "Aplicar filtros ($draftCount)" else "Aplicar filtros")
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseChipsRow(
    state: BrowseUiState,
    activeCount: Int,
    onLanguageSelected: (String) -> Unit,
    onSourceSelected: (String) -> Unit,
    onYearSelected: (String) -> Unit,
    onCatalogFiltersChanged: (CatalogFilters) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (activeCount > 0) {
            if (state.selectedLanguage !in setOf("pt-br", "all")) {
                InputChip(
                    selected = false,
                    onClick = { onLanguageSelected("pt-br") },
                    label = { Text(languageLabel(state.selectedLanguage)) },
                    trailingIcon = { Icon(Icons.Default.Close, "Restaurar idioma padrão", Modifier.size(16.dp)) }
                )
            }
            CatalogTaxonomy.options
                .filter { it.id in state.catalogFilters.included || it.id in state.catalogFilters.excluded }
                .forEach { option ->
                    val excluded = option.id in state.catalogFilters.excluded
                    InputChip(
                        selected = false,
                        onClick = { onCatalogFiltersChanged(state.catalogFilters.without(option.id)) },
                        label = { Text((if (excluded) "− " else "+ ") + option.label) },
                        trailingIcon = { Icon(Icons.Default.Close, "Remover filtro ${option.label}", Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("active_filter_${option.id}")
                    )
                }
            if (state.selectedYearRange.isNotBlank() && state.selectedYearRange != "all") {
                val activeYearLabel = when (state.selectedYearRange) {
                    "unknown" -> "Sem data"
                    else -> state.selectedYearRange.replace("-", "–")
                }
                InputChip(
                    selected = false,
                    onClick = { onYearSelected("all") },
                    label = { Text(activeYearLabel) },
                    trailingIcon = { Icon(Icons.Default.Close, "Remover ano", Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("active_year_chip")
                )
            }
            if (state.selectedSourceId != "all") {
                InputChip(
                    selected = false,
                    onClick = { onSourceSelected("all") },
                    label = { Text(state.availableSources.find { it.id == state.selectedSourceId }?.name ?: state.selectedSourceId) },
                    trailingIcon = { Icon(Icons.Default.Close, "Remover fonte", Modifier.size(16.dp)) }
                )
            }
        } else {
            quickGenres.take(5).forEach { id ->
                val option = CatalogTaxonomy.byId.getValue(id)
                FilterChip(
                    selected = id in state.catalogFilters.included,
                    onClick = { onCatalogFiltersChanged(state.catalogFilters.select(id, FilterSelection.INCLUDE)) },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("quick_$id")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowseIdleContent(
    state: BrowseUiState,
    onHistoryClick: (String) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onGenreClick: (String) -> Unit,
    onOpenFilters: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (state.searchHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recentes", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("clear_history_button")
                    ) {
                        Text("Limpar", color = CrimsonRed)
                    }
                }
            }
            items(state.searchHistory, key = { it.id }) { history ->
                ListItem(
                    headlineContent = { Text(history.query, maxLines = 1) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { onDeleteHistory(history.id) }) {
                            Icon(Icons.Default.Close, "Remover do histórico", Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier
                        .clickable { onHistoryClick(history.query) }
                        .testTag("search_history_chip_${history.id}")
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        item {
            Text(
                "Explorar por gênero",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickGenres.forEach { id ->
                    val option = CatalogTaxonomy.byId.getValue(id)
                    FilterChip(
                        selected = false,
                        onClick = { onGenreClick(id) },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("quick_$id")
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = onOpenFilters,
                modifier = Modifier.testTag("open_filters_search_prompt")
            ) {
                Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mais filtros")
            }
        }
    }
}

@Composable
private fun BrowseErrorContent(
    state: BrowseUiState,
    visibleError: String?,
    diagnosticsEnabled: Boolean,
    onCopyError: (String) -> Unit,
    onTryAllLanguages: () -> Unit,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit,
    onDiagnoseMangaDex: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        ) {
            Icon(
                imageVector = if (state.errorMessage != null) Icons.Default.Warning else Icons.Default.FilterList,
                contentDescription = "Status",
                tint = if (state.errorMessage != null) CrimsonRed else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = when (state.failure) {
                    BrowseFailure.OFFLINE -> "Sem conexão com a internet"
                    BrowseFailure.TIMEOUT -> "A pesquisa demorou demais"
                    else -> when {
                        state.errorMessage != null -> "Não foi possível concluir a busca"
                        state.selectedSourceId != "all" && state.selectedLanguage != "all" ->
                            "Nenhum resultado em ${languageLabel(state.selectedLanguage)} nesta fonte."
                        else -> "Nenhum mangá encontrado"
                    }
                },
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(
                    text = visibleError ?: "Tente ajustar o título ou os filtros.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("browse_error_details")
                )
            }
            if (diagnosticsEnabled && state.errorMessage != null) {
                TextButton(
                    onClick = { onCopyError(state.errorMessage) },
                    modifier = Modifier.testTag("copy_browse_error_button")
                ) { Text("Copiar erro completo") }
            }
            if (state.errorMessage == null && state.selectedLanguage != "all") {
                TextButton(
                    onClick = onTryAllLanguages,
                    modifier = Modifier.testTag("try_all_languages")
                ) { Text("Tentar com todos os idiomas") }
            }
            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onClearFilters,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("clear_filter_empty_button")
                ) { Text("Limpar") }
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("retry_browse_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tentar novamente")
                }
            }
            if (diagnosticsEnabled && state.errorMessage != null && (state.selectedSourceId == "all" || state.selectedSourceId == "mangadex")) {
                TextButton(
                    onClick = onDiagnoseMangaDex,
                    modifier = Modifier.testTag("diagnose_mangadex_button")
                ) { Text("Testar conexão com a MangaDex") }
            }
        }
    }
}

@Composable
private fun BrowseResultsGrid(
    state: BrowseUiState,
    visibleError: String?,
    favoriteUrls: Set<String>,
    markedReadUrls: Set<String>,
    notInterestedUrls: Set<String> = emptySet(),
    isFilterOrSearchActive: Boolean,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onMangaClick: (MangaModel) -> Unit,
    onFavoriteToggle: (MangaModel) -> Unit,
    onMarkReadToggle: ((MangaModel) -> Unit)? = null,
    onNotInterestedToggle: ((MangaModel) -> Unit)? = null
) {
    var groupByWork by rememberSaveable { mutableStateOf(false) }
    val hiddenUrls = remember(markedReadUrls, notInterestedUrls) { markedReadUrls + notInterestedUrls }
    val visibleList = remember(state.mangaList, hiddenUrls) {
        if (hiddenUrls.isEmpty()) state.mangaList else state.mangaList.filterNot { it.url in hiddenUrls }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val countLabel = if (isFilterOrSearchActive) "${visibleList.size} resultados" else "Populares (${visibleList.size})"
            Text(countLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = groupByWork,
                    onClick = { groupByWork = !groupByWork },
                    label = { Text(if (groupByWork) "Por obra" else "Grade") },
                    modifier = Modifier.testTag("toggle_group_by_work")
                )
                if (isFilterOrSearchActive) {
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("clear_filter_header_button")
                    ) { Text("Limpar") }
                }
            }
        }

        if (state.errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .background(AccentGold.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                    .clickable { onRefresh() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = AccentGold, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = visibleError.orEmpty(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.Refresh, contentDescription = "Recarregar", tint = PrimaryPurple, modifier = Modifier.size(16.dp))
            }
        }

        val showSourceBadges = groupByWork || visibleList.map { it.sourceId }.distinct().size > 1
        if (groupByWork) {
            val groups = remember(visibleList) { groupSearchResultsByWork(visibleList) }
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().testTag("browse_grouped_list")
            ) {
                items(groups, key = { it.key }) { group ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.displayTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            if (group.sourceCount > 1) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${group.sourceCount} fontes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryPurple,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(group.items, key = { "${it.sourceId}|${it.url}" }) { manga ->
                                MangaCard(
                                    manga = manga,
                                    onClick = { onMangaClick(manga) },
                                    isFavorite = manga.url in favoriteUrls,
                                    onFavoriteToggle = { onFavoriteToggle(manga) },
                                    isMarkedRead = manga.url in markedReadUrls,
                                    onMarkReadToggle = onMarkReadToggle?.let { toggle -> { toggle(manga) } },
                                    isNotInterested = manga.url in notInterestedUrls,
                                    onNotInterestedToggle = onNotInterestedToggle?.let { toggle -> { toggle(manga) } },
                                    showSource = true,
                                    modifier = Modifier.width(136.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 140.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleList) { manga ->
                    MangaCard(
                        manga = manga,
                        onClick = { onMangaClick(manga) },
                        isFavorite = manga.url in favoriteUrls,
                        onFavoriteToggle = { onFavoriteToggle(manga) },
                        isMarkedRead = manga.url in markedReadUrls,
                        onMarkReadToggle = onMarkReadToggle?.let { toggle -> { toggle(manga) } },
                        isNotInterested = manga.url in notInterestedUrls,
                        onNotInterestedToggle = onNotInterestedToggle?.let { toggle -> { toggle(manga) } },
                        showSource = showSourceBadges
                    )
                }
            }
        }
    }
}
