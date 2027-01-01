package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BookmarkEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.MangaEntity
import com.example.data.local.ProgressEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.repository.MangaRepository
import com.example.source.ChapterModel
import com.example.source.GenreCarouselSection
import com.example.source.MangaDexSource
import com.example.source.MangaModel
import com.example.source.CatalogFilters
import com.example.source.IncludeMode
import com.example.source.BrowseFilterRequest
import com.example.source.MangaSource
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import com.example.home.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import com.example.ui.reader.ReaderViewport
import com.example.ui.reader.adjacentChapter

import com.example.data.network.RetrofitClient
import com.example.data.network.model.MalRecommendationItem
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.drop

class MangaViewModel(
    val repository: MangaRepository,
    private val loadBrowseOnInit: Boolean = true,
    private val loadHomeOnInit: Boolean = false,
    private val readerPages: suspend (ChapterModel, String) -> List<String> = { chapter, source ->
        repository.getPages(chapter.chapterUrl, chapter.id, source)
    },
    private val connectionDiagnosticRunner: suspend () -> String = {
        com.example.data.network.MangaDexConnectionDiagnostic().run()
    },
    private val synopsisLoader: suspend (MangaModel) -> com.example.data.synopsis.PortugueseSynopsis = repository::getPortugueseSynopsis
) : ViewModel() {

    private data class DetailSynopsis(val key: String = "", val value: com.example.data.synopsis.PortugueseSynopsis? = null,
        val loading: Boolean = false, val error: String? = null, val needsModel: Boolean = false)
    private val _detailSynopsis = MutableStateFlow(DetailSynopsis())
    private var detailSynopsisJob: Job? = null

    fun retryDetailSynopsis() { _detailManga.value?.let(::loadDetailSynopsis) }
    private fun loadDetailSynopsis(manga: MangaModel) {
        val key = "${manga.sourceId}:${manga.url}"
        detailSynopsisJob?.cancel()
        _detailSynopsis.value = DetailSynopsis(key, loading = true)
        detailSynopsisJob = viewModelScope.launch {
            try {
                val value = kotlinx.coroutines.withTimeout(120_000) { withContext(Dispatchers.IO) { synopsisLoader(manga) } }
                if (_detailSynopsis.value.key == key) _detailSynopsis.value = DetailSynopsis(key, value)
            } catch (missing: com.example.data.synopsis.TranslationModelRequiredException) {
                if (_detailSynopsis.value.key == key) _detailSynopsis.value = DetailSynopsis(key, error = missing.message, needsModel = true)
            } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                if (_detailSynopsis.value.key == key) _detailSynopsis.value = DetailSynopsis(key, error = "A sinopse em português demorou para ficar pronta. Tente novamente.")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                android.util.Log.w("Synopsis", "Falha ao preparar a sinopse da obra", error)
                if (_detailSynopsis.value.key == key) _detailSynopsis.value = DetailSynopsis(key, error = "Sinopse em português indisponível no momento.")
            }
        }
    }

    private val _synopsisPreview = MutableStateFlow(com.example.ui.components.SynopsisUiState())
    val synopsisPreview: StateFlow<com.example.ui.components.SynopsisUiState> = _synopsisPreview
    private var synopsisJob: Job? = null
    private var synopsisRequest = 0L

    fun openSynopsis(manga: MangaModel, anchor: androidx.compose.ui.unit.IntRect) {
        val request = ++synopsisRequest
        synopsisJob?.cancel()
        if (detailSynopsisJob?.isActive == true) {
            detailSynopsisJob?.cancel()
            _detailSynopsis.value = _detailSynopsis.value.copy(loading = false, error = "Toque para tentar a sinopse em português novamente.")
        }
        _synopsisPreview.value = com.example.ui.components.SynopsisUiState(manga, anchor, loading = true)
        synopsisJob = viewModelScope.launch {
            try {
                val synopsis = kotlinx.coroutines.withTimeout(120_000) { withContext(Dispatchers.IO) { synopsisLoader(manga) } }
                if (request == synopsisRequest) {
                    _synopsisPreview.value = com.example.ui.components.SynopsisUiState(manga, anchor, synopsis = synopsis)
                    if (_detailSynopsis.value.key == "${manga.sourceId}:${manga.url}")
                        _detailSynopsis.value = DetailSynopsis(_detailSynopsis.value.key, synopsis)
                }
            } catch (missing: com.example.data.synopsis.TranslationModelRequiredException) {
                if (request == synopsisRequest) _synopsisPreview.value = com.example.ui.components.SynopsisUiState(manga, anchor,
                    error = missing.message, needsTranslationModel = true)
            } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                if (request == synopsisRequest) _synopsisPreview.value = com.example.ui.components.SynopsisUiState(manga, anchor,
                    error = "A sinopse em português demorou para ficar pronta. Confira a conexão e tente novamente.")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                android.util.Log.w("Synopsis", "Não foi possível preparar a sinopse em português", error)
                if (request == synopsisRequest) _synopsisPreview.value = com.example.ui.components.SynopsisUiState(manga, anchor,
                    error = "Não foi possível carregar a sinopse em português. Confira a conexão e tente novamente.")
            }
        }
    }
    fun closeSynopsis() { ++synopsisRequest; synopsisJob?.cancel(); _synopsisPreview.value = com.example.ui.components.SynopsisUiState() }
    fun retrySynopsis() { _synopsisPreview.value.let { it.manga?.let { manga -> openSynopsis(manga, it.anchor) } } }

    private var filterPreviewJob: Job? = null
    private val _filterPreview = MutableStateFlow(FilterPreviewState())
    private var diagnosticJob: Job? = null
    private var diagnosticRequestId = 0L
    private val _connectionDiagnostic = MutableStateFlow(ConnectionDiagnosticState())

    private var applyFiltersJob: Job? = null
    private var browseJob: Job? = null
    private var browseRequestId = 0L

    private val _catalogFilters = MutableStateFlow(CatalogFilters())
    private val _selectedSourceId = MutableStateFlow("all")
    private val _selectedGenre = MutableStateFlow("all")
    private val _selectedYearRange = MutableStateFlow("all")
    private val _searchQuery = MutableStateFlow("")
    private val _isLoadingBrowse = MutableStateFlow(false)
    private val _browseData = MutableStateFlow(MangaData(
        emptyList(), emptyList()
    ))

    private val _homeUiState = MutableStateFlow(HomeUiState())
    val homeUiState: StateFlow<HomeUiState> = _homeUiState
    private var homeJob: Job? = null

    private var homeConfigurations: List<HomeSection> = HomeSections.defaults
    private var homeCatalogSections = emptyList<GenreCarouselSection>()
    private var homeHistoryItems = emptyList<MangaModel>()
    private val homeSectionLimits = mutableMapOf<String, Int>()
    private val homeSectionLoadingMore = mutableSetOf<String>()
    private val homeSectionExhausted = mutableSetOf<String>()
    private var markedReadUrlsCache: Set<String> = emptySet()
    private var notInterestedUrlsCache: Set<String> = emptySet()
    private var browseRequested = false

    private fun hiddenUrls(): Set<String> = markedReadUrlsCache + notInterestedUrlsCache

    fun updateHomeQuickFilters(filters: HomeQuickFilters) {
        if (filters == _homeUiState.value.quickFilters) return
        homeCatalogSections = emptyList()
        homeSectionLimits.clear()
        homeSectionLoadingMore.clear()
        homeSectionExhausted.clear()
        _homeUiState.update { it.copy(quickFilters = filters, sections = emptyList(), isLoading = true, error = null) }
        refreshHome()
    }

    fun expandHomeSection(sectionId: String) {
        val section = homeConfigurations.find { it.id == sectionId } ?: return
        val currentLimit = homeSectionLimits[sectionId] ?: section.itemCount
        val nextLimit = nextHomeCarouselLimit(currentLimit) ?: return
        if (sectionId in homeSectionLoadingMore) return

        homeSectionLimits[sectionId] = nextLimit
        if (section.type == HomeSectionType.CONTINUE_READING) {
            publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
            return
        }

        val quick = _homeUiState.value.quickFilters
        val filter = quick.catalogRequest(section.filters)
        val existingSection = homeCatalogSections.find { it.id == sectionId }
        val existingCount = existingSection?.items?.size ?: 0
        if (existingCount >= nextLimit && existingCount >= HOME_CAROUSEL_MAX_LIMIT) {
            homeSectionExhausted += sectionId
            publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
            return
        }

        homeSectionLoadingMore += sectionId
        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
        viewModelScope.launch {
            try {
                val existingItems = existingSection?.items.orEmpty()
                val startOffset = existingItems.size
                val delta = (nextLimit - startOffset).coerceAtLeast(1)
                val catalog = if (startOffset == 0 && nextLimit > 100) {
                    repository.loadCatalogUpTo(
                        query = "",
                        sourceId = filter.sourceId,
                        language = filter.language,
                        yearRange = filter.yearRange,
                        filters = filter.filters,
                        targetLimit = nextLimit,
                        allowCachedFallback = !quick.isActive || quick.language == "all"
                    )
                } else {
                    repository.loadCatalogPage(
                        query = "",
                        sourceId = filter.sourceId,
                        language = filter.language,
                        yearRange = filter.yearRange,
                        filters = filter.filters,
                        limit = delta,
                        offset = startOffset,
                        allowCachedFallback = false,
                        perSourceTimeoutMs = if (filter.sourceId == "mangadex") 15_000L else 10_000L
                    )
                }
                val newItems = catalog.items.filter {
                    filter.filters.matches(it) &&
                        (quick.sourceId == "all" || it.sourceId == quick.sourceId) &&
                        matchesYearRange(it.year, filter.yearRange, it.description)
                }
                val merged = sortHomeItems(
                    (existingItems + newItems).distinctBy { it.sourceId to it.url },
                    section.sort
                )
                val updated = GenreCarouselSection(section.id, section.title, "all", merged)
                homeCatalogSections = if (homeCatalogSections.any { it.id == sectionId }) {
                    homeCatalogSections.map { if (it.id == sectionId) updated else it }
                } else {
                    homeCatalogSections + updated
                }
                val exhausted = catalog.items.isEmpty() || catalog.items.size < delta
                if (exhausted) {
                    homeSectionExhausted += sectionId
                } else {
                    homeSectionExhausted -= sectionId
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                homeSectionLimits[sectionId] = currentLimit
            } finally {
                homeSectionLoadingMore -= sectionId
                publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
            }
        }
    }

    fun ensureSearchLoaded() { if (!browseRequested) loadBrowseManga() }

    fun refreshHome() {
        homeJob?.cancel()
        val filters = _homeUiState.value.quickFilters
        homeJob = viewModelScope.launch {
            kotlinx.coroutines.delay(250)
            loadHomeSections(homeConfigurations, filters)
        }
    }

    private data class HomePoolKey(
        val sourceId: String,
        val language: String,
        val yearRange: String,
        val filters: CatalogFilters
    )

    private fun publishHome(loading: Boolean = false, error: String? = null, verificationUrl: String? = null) {
        val filters = _homeUiState.value.quickFilters
        val hidden = hiddenUrls()
        val sections = homeConfigurations.filter { it.active }.sortedBy { it.position }.mapNotNull { section ->
            if (section.type == HomeSectionType.CONTINUE_READING)
                GenreCarouselSection(
                    section.id,
                    section.title,
                    "all",
                    homeHistoryItems.filterNot { it.url in hidden },
                    true
                )
            else homeCatalogSections.find { it.id == section.id }?.let { catalogSection ->
                catalogSection.copy(
                    title = section.title,
                    items = catalogSection.items.filterNot { it.url in hidden }
                )
            }
        }
        val availableById = sections.associate { it.id to it.items.size }
        val limits = homeConfigurations.associate { it.id to (homeSectionLimits[it.id] ?: it.itemCount) }
        val deduplicated = deduplicateHomeSections(sections, limits)
        // When no quick filter is active, avoid completely hiding a configured section (e.g. a user-created
        // carousel from Settings whose items overlap with Highlights).
        val baseResolved = if (filters.isActive || deduplicated.size == sections.size) {
            deduplicated
        } else {
            val byId = deduplicated.associateBy { it.id }
            sections.mapNotNull { section ->
                byId[section.id] ?: section.takeIf { it.items.isNotEmpty() }?.copy(
                    items = section.items.distinctBy { it.id.ifBlank { it.url } }.take(limits[section.id] ?: Int.MAX_VALUE)
                )
            }
        }
        val source = repository.getSourceById(filters.sourceId)
        val sourceName = source?.name ?: filters.sourceId
        val isSourceLangSupported = source == null || source.supportsLanguage(filters.language)
        fun isFilteredSection(config: HomeSection): Boolean =
            config.type == HomeSectionType.CATALOG && (
                config.filters.filters.isActive ||
                    (config.filters.yearRange.isNotBlank() && config.filters.yearRange != "all") ||
                    filters.classifications.isActive
                )
        val rawCountsById = homeCatalogSections.associate { it.id to it.items.size }
        val resolvedById = baseResolved.associateBy { it.id }
        val withEmptyStates = if (!loading && isSourceLangSupported) {
            homeConfigurations.filter { it.active }.sortedBy { it.position }.mapNotNull { config ->
                resolvedById[config.id] ?: if (isFilteredSection(config) && config.id in rawCountsById) {
                    val effectiveFilters = filters.catalogRequest(config.filters).filters
                    val rawCount = rawCountsById[config.id] ?: 0
                    val message = when {
                        error != null && rawCount == 0 -> "Não foi possível carregar obras de $sourceName no momento."
                        rawCount > 0 -> "Todas as obras deste filtro em $sourceName foram ocultadas ou marcadas como lidas."
                        else -> source?.unsupportedFilterMessage(effectiveFilters, filters.language)
                            ?: "Nenhuma obra encontrada em $sourceName para este filtro."
                    }
                    GenreCarouselSection(
                        id = config.id,
                        title = config.title,
                        genreKey = "all",
                        items = emptyList(),
                        emptyMessage = message
                    )
                } else null
            }
        } else {
            baseResolved
        }
        val resolved = withEmptyStates.map { section ->
            val currentLimit = limits[section.id] ?: section.items.size
            val available = availableById[section.id] ?: section.items.size
            val canAdvance = currentLimit < HOME_CAROUSEL_MAX_LIMIT
            val hasMore = if (section.emptyMessage != null || section.items.isEmpty()) {
                false
            } else if (section.isContinueReading) {
                canAdvance && available > section.items.size
            } else {
                canAdvance && section.id !in homeSectionExhausted &&
                    (available > section.items.size || available >= currentLimit)
            }
            section.copy(
                displayLimit = currentLimit,
                hasMore = hasMore,
                isLoadingMore = section.id in homeSectionLoadingMore
            )
        }
        _homeUiState.value = HomeUiState(resolved, loading, error, homeConfigurations, filters, verificationUrl)
    }

    private suspend fun loadHomeSections(configurations: List<HomeSection>, quick: HomeQuickFilters = _homeUiState.value.quickFilters) {
        homeConfigurations = configurations
        homeCatalogSections = emptyList()
        homeSectionLoadingMore.clear()
        homeSectionExhausted.clear()

        val activeSections = configurations
            .filter { it.active && it.type == HomeSectionType.CATALOG }
            .sortedBy { it.position }

        fun buildSections(pools: Map<HomePoolKey, List<MangaModel>>): List<GenreCarouselSection> =
            activeSections.mapNotNull { section ->
                val filter = quick.catalogRequest(section.filters)
                val key = HomePoolKey(filter.sourceId, filter.language, filter.yearRange, filter.filters)
                val candidates = pools[key] ?: return@mapNotNull null
                val items = sortHomeItems(candidates.filter {
                    filter.filters.matches(it) && (quick.sourceId == "all" || it.sourceId == quick.sourceId) &&
                        matchesYearRange(it.year, filter.yearRange, it.description)
                }, section.sort)
                GenreCarouselSection(section.id, section.title, "all", items)
            }

        val sectionsByKey = activeSections.groupBy { section ->
            val filter = quick.catalogRequest(section.filters)
            HomePoolKey(filter.sourceId, filter.language, filter.yearRange, filter.filters)
        }

        val pools = mutableMapOf<HomePoolKey, List<MangaModel>>()

        // 1. Show cached manga immediately on startup when no explicit quick filter is active.
        if (!quick.isActive && sectionsByKey.isNotEmpty()) {
            sectionsByKey.keys.forEach { key ->
                val cached = runCatching {
                    repository.getCachedHomeItems(key.sourceId, key.filters, key.yearRange)
                }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    pools[key] = cached
                }
            }
            homeCatalogSections = buildSections(pools)
        }
        publishHome(loading = true)

        // 2. Refresh distinct pools sequentially in carousel order so the first carousel
        // renders smoothly without a burst of concurrent network and DB work on startup.
        var failure: String? = null
        var verificationUrl: String? = null
        for ((key, sectionsInPool) in sectionsByKey) {
            val sectionNames = sectionsInPool.joinToString(", ") { it.title }
            val poolLimit = sectionsInPool.maxOfOrNull { it.itemCount }?.coerceIn(1, 100) ?: 20
            try {
                val timeoutMs = when (key.sourceId) {
                    "mangadash" -> 15_000L
                    "mangadex" -> 15_000L
                    else -> 10_000L
                }
                val catalog = repository.loadCatalog(
                    query = "",
                    sourceId = key.sourceId,
                    language = key.language,
                    yearRange = key.yearRange,
                    filters = key.filters,
                    allowCachedFallback = !quick.isActive || quick.language == "all",
                    fastHome = !quick.classifications.isActive,
                    perSourceTimeoutMs = timeoutMs,
                    maxItems = poolLimit
                )
                if (catalog.verificationUrl != null) {
                    verificationUrl = catalog.verificationUrl
                    failure = "A fonte exige verificação de segurança (CAPTCHA) para carregar as seções."
                } else if (catalog.warning != null && failure == null) {
                    val reason = catalog.warning.lineSequence().firstOrNull()?.removePrefix("Consulta incompleta: ")?.trim().orEmpty()
                    failure = if (reason.isNotBlank()) {
                        "Não foi possível atualizar \"$sectionNames\": $reason"
                    } else {
                        "Não foi possível atualizar \"$sectionNames\"."
                    }
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (catalog.items.isNotEmpty() || (catalog.warning == null && quick.isActive) || key !in pools) {
                    pools[key] = catalog.items
                }
                homeCatalogSections = buildSections(pools)
                publishHome(loading = true, error = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (verification: com.example.source.SourceVerificationRequiredException) {
                verificationUrl = verification.verificationUrl
                failure = "A fonte exige verificação de segurança (CAPTCHA) para carregar as seções."
            } catch (error: Exception) {
                if (failure == null) {
                    val reason = com.example.source.catalogFailureDescription(error).lineSequence().firstOrNull().orEmpty()
                    failure = if (reason.isNotBlank()) {
                        "Não foi possível atualizar \"$sectionNames\": $reason."
                    } else {
                        "Não foi possível atualizar \"$sectionNames\"."
                    }
                }
            }
        }
        homeCatalogSections = buildSections(pools)
        publishHome(error = failure, verificationUrl = verificationUrl)
    }

    // Room Flows
    val favorites: StateFlow<List<MangaEntity>> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val markedReadMangas: StateFlow<List<MangaEntity>> = repository.markedReadMangas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notInterestedMangas: StateFlow<List<MangaEntity>> = repository.notInterestedMangas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteUpdates = (repository.appContext?.let { com.example.data.updates.FavoriteUpdatesStore(it).snapshots }
        ?: kotlinx.coroutines.flow.flowOf(emptyMap<String, com.example.data.updates.FavoriteChapterSnapshot>()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val readingHistory: StateFlow<List<ProgressEntity>> = repository.readingProgress
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = repository.recentSearchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedLanguage: StateFlow<String> = repository.preferencesRepository.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "pt-br")

    val isNsfwEnabled: StateFlow<Boolean> = repository.preferencesRepository.nsfwEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.preferencesRepository.cachedNsfw)

    val browseUiState: StateFlow<BrowseUiState> = combine(
        combine(_selectedSourceId, _selectedGenre, _selectedYearRange, selectedLanguage, _searchQuery) { sourceId, genre, yearRange, language, query ->
            Triple(sourceId, genre, yearRange) to (language to query)
        },
        _isLoadingBrowse,
        _browseData,
        _catalogFilters,
        combine(searchHistory, isNsfwEnabled) { history, nsfw -> history to nsfw }
    ) { (filters, langAndQuery), loading, mangaData, advanced, (history, isNsfw) ->
        val sources = repository.getAvailableSources()
        val effectiveFilters = advanced.withLegacy(filters.second)
        val selection = BrowseSelection(filters.first, filters.second, filters.third,
            langAndQuery.first, normalizedBrowseQuery(langAndQuery.second), effectiveFilters)
        val matchesSelection = mangaData.selection == selection
        BrowseUiState(
            selectedSourceId = filters.first,
            selectedGenre = filters.second,
            selectedYearRange = filters.third,
            selectedLanguage = langAndQuery.first,
            searchQuery = langAndQuery.second,
            isLoading = loading || !matchesSelection,
            mangaList = if (matchesSelection) mangaData.list else emptyList(),
            carouselSections = if (matchesSelection) mangaData.carousels else emptyList(),
            availableSources = sources,
            searchHistory = history,
            errorMessage = if (matchesSelection) mangaData.error else null,
            failure = if (matchesSelection) mangaData.failure else null,
            catalogFilters = effectiveFilters,
            unclassifiedExcluded = if (matchesSelection) mangaData.unclassified else 0,
            isNsfwEnabled = isNsfw
        )
    }.combine(_filterPreview) { state, preview -> state.copy(filterPreview = preview)
    }.combine(_connectionDiagnostic) { state, diagnostic ->
        state.copy(connectionDiagnostic = diagnostic)
    }.combine(combine(markedReadMangas, notInterestedMangas) { read, ignored ->
        (read + ignored).mapTo(mutableSetOf()) { it.url }
    }) { state, hidden ->
        if (hidden.isEmpty()) state else state.copy(
            mangaList = state.mangaList.filterNot { it.url in hidden },
            carouselSections = state.carouselSections.map { section ->
                section.copy(items = section.items.filterNot { it.url in hidden })
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BrowseUiState())

    // Manga Detail State
    private val _detailManga = MutableStateFlow<MangaModel?>(null)
    private val _detailChapters = MutableStateFlow<List<ChapterModel>>(emptyList())
    private val _detailChapterError = MutableStateFlow<String?>(null)
    private val _detailChapterLanguage = MutableStateFlow("pt-br")
    private val _isLoadingDetail = MutableStateFlow(false)
    private val _isFavorite = MutableStateFlow(false)
    private val _isMarkedRead = MutableStateFlow(false)
    private val _isNotInterested = MutableStateFlow(false)
    private val _currentMangaProgress = MutableStateFlow<ProgressEntity?>(null)

    private val _detailMalRecommendations = MutableStateFlow<List<MalRecommendationItem>>(emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val authorSuggestions = combine(_detailManga, _detailChapterLanguage, isNsfwEnabled) { manga, language, adult ->
        Triple(manga, language, adult)
    }.distinctUntilChanged().flatMapLatest { (manga, language, adult) ->
        kotlinx.coroutines.flow.flow {
            emit(com.example.source.AuthorSuggestions())
            if (manga != null) {
                try { emit(repository.getAuthorSuggestions(manga, language, adult)) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { /* Optional discovery must not interrupt chapter loading. */ }
            }
        }.flowOn(Dispatchers.IO)
    }

    private val baseDetailUiState = combine(
        _detailManga,
        _detailChapters,
        _isLoadingDetail,
        _isFavorite,
        combine(_currentMangaProgress, _detailMalRecommendations) { progress, recs ->
            Pair(progress, recs)
        }
    ) { manga, chapters, loading, isFav, (progress, recs) ->
        MangaDetailUiState(
            manga = manga,
            chapters = chapters,
            isLoading = loading,
            isFavorite = isFav,
            readingProgress = progress,
            malRecommendations = recs
        )
    }.combine(_detailChapterError) { state, error -> state.copy(
        chapterError = error?.let { "Não foi possível carregar os capítulos. Verifique a conexão e tente novamente." },
        chapterErrorDetails = error) }
        .combine(_detailChapterLanguage) { state, language -> state.copy(chapterLanguage = language) }
        .combine(_detailSynopsis) { state, synopsis ->
            val matches = synopsis.key == state.manga?.let { "${it.sourceId}:${it.url}" }
            state.copy(synopsis = synopsis.value.takeIf { matches }, synopsisLoading = matches && synopsis.loading,
                synopsisError = synopsis.error.takeIf { matches }, needsTranslationModel = matches && synopsis.needsModel)
        }
        .combine(authorSuggestions) { state, suggestions -> state.copy(authorSuggestions =
            suggestions.takeIf { it.mangaUrl == state.manga?.url && it.sourceId == state.manga?.sourceId }
                ?: com.example.source.AuthorSuggestions()) }
        .combine(_isMarkedRead) { state, markedRead ->
            state.copy(isMarkedRead = markedRead)
        }
        .combine(_isNotInterested) { state, notInterested ->
            state.copy(isNotInterested = notInterested)
        }
        .combine(combine(markedReadMangas, notInterestedMangas) { read, ignored ->
            (read + ignored).mapTo(mutableSetOf()) { it.url }
        }) { state, hidden ->
            if (hidden.isEmpty()) state else state.copy(
                authorSuggestions = state.authorSuggestions.copy(
                    items = state.authorSuggestions.items.filterNot { it.url in hidden }
                )
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MangaDetailUiState())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val detailUiState: StateFlow<MangaDetailUiState> = combine(
        baseDetailUiState,
        _detailManga.flatMapLatest { manga ->
            if (manga == null) kotlinx.coroutines.flow.flowOf(Triple("", "", emptyList<String>()))
            else repository.getReadChapterIds(manga.url, manga.sourceId)
                .map { ids -> Triple(manga.url, manga.sourceId, ids) }
        }
    ) { detail, read ->
        val matchesManga = detail.manga?.url == read.first && detail.manga?.sourceId == read.second
        detail.copy(readChapterIds = if (matchesManga) read.third.toSet() else emptySet())
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MangaDetailUiState())

    // Reader State
    private val _readerState = MutableStateFlow(ReaderUiState())
    val readerUiState: StateFlow<ReaderUiState> = _readerState

    private var homeLoadStarted = false

    fun startHomeLoadIfNeeded() {
        if (homeLoadStarted) return
        homeLoadStarted = true
        viewModelScope.launch {
            repository.preferencesRepository.homeSections.collectLatest { sections ->
                loadHomeSections(sections)
            }
        }
        viewModelScope.launch {
            repository.continueReadingManga.distinctUntilChanged().collectLatest { mangas ->
                if (mangas != homeHistoryItems) {
                    homeHistoryItems = mangas
                    publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
                }
            }
        }
    }

    init {
        // Initial load of browse items
        if (loadBrowseOnInit) loadBrowseManga()
        if (loadHomeOnInit) startHomeLoadIfNeeded()
        viewModelScope.launch {
            repository.preferencesRepository.enabledLanguages.collectLatest { enabled ->
                val sanitized = com.example.source.ChapterLanguage.sanitizeEnabled(enabled)
                val previous = repository.getEnabledLanguages()
                repository.updateEnabledLanguages(sanitized)
                if (sanitized != previous) {
                    val currentQuick = _homeUiState.value.quickFilters
                    val validSource = currentQuick.sourceId == "all" || repository.getSourceById(currentQuick.sourceId)?.let {
                        repository.sourceMatchesEnabledLanguages(it, sanitized)
                    } == true
                    val validLang = currentQuick.language == "all" || currentQuick.language in sanitized
                    val nextQuick = currentQuick.copy(
                        sourceId = if (validSource) currentQuick.sourceId else "mangadex",
                        language = if (validLang) currentQuick.language else sanitized.first()
                    )
                    if (nextQuick != currentQuick) {
                        updateHomeQuickFilters(nextQuick)
                    } else if (homeLoadStarted) {
                        refreshHome()
                    }
                    if (_selectedSourceId.value != "all" && repository.getSourceById(_selectedSourceId.value)?.let {
                            repository.sourceMatchesEnabledLanguages(it, sanitized)
                        } != true
                    ) {
                        _selectedSourceId.value = "all"
                    }
                    if (browseRequested) loadBrowseManga()
                }
            }
        }
        viewModelScope.launch {
            repository.markedReadMangas
                .map { hidden -> hidden.mapTo(mutableSetOf()) { it.url } }
                .distinctUntilChanged()
                .collect { urls ->
                    if (urls != markedReadUrlsCache) {
                        markedReadUrlsCache = urls
                        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
                    }
                }
        }
        viewModelScope.launch {
            repository.notInterestedMangas
                .map { hidden -> hidden.mapTo(mutableSetOf()) { it.url } }
                .distinctUntilChanged()
                .collect { urls ->
                    if (urls != notInterestedUrlsCache) {
                        notInterestedUrlsCache = urls
                        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
                    }
                }
        }
        viewModelScope.launch {
            repository.connectivity.distinctUntilChanged().collect { online ->
                if (applyFiltersJob?.isActive != true &&
                    ((online && _browseData.value.failure == BrowseFailure.OFFLINE) ||
                        (!online && _isLoadingBrowse.value))) loadBrowseManga()
            }
        }
        viewModelScope.launch {
            isNsfwEnabled.drop(1).collect {
                refreshHome()
                loadBrowseManga()
            }
        }
        repository.appContext?.let { ctx ->
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    kotlinx.coroutines.delay(2000)
                    com.example.util.CacheCleanupManager.performAutoCleanup(ctx, repository)
                } catch (_: Throwable) {}
            }
        }
    }

    fun previewBrowseFilters(request: BrowseFilterRequest) {
        filterPreviewJob?.cancel()
        val current = browseUiState.value
        val currentRequest = BrowseFilterRequest(current.searchQuery, current.selectedSourceId, current.selectedLanguage,
            current.selectedYearRange, current.catalogFilters)
        if (request == currentRequest && !current.isLoading) {
            _filterPreview.value = FilterPreviewState(request, current.mangaList.size)
            return
        }
        _filterPreview.value = FilterPreviewState(request)
        filterPreviewJob = viewModelScope.launch {
            kotlinx.coroutines.delay(600)
            try {
                if (!repository.isNetworkAvailable()) return@launch
                val result = kotlinx.coroutines.withTimeout(120_000) {
                    repository.loadCatalog(request.query, request.sourceId, request.language, request.yearRange, request.filters)
                }
                ensureActive()
                val hidden = hiddenUrls()
                _filterPreview.value = FilterPreviewState(request, result.items.count {
                    it.url !in hidden &&
                        request.filters.matches(it) && matchesYearRange(it.year, request.yearRange, it.description)
                })
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _filterPreview.value = FilterPreviewState(request) }
        }
    }

    fun dismissFilterPreview() { filterPreviewJob?.cancel(); _filterPreview.value = FilterPreviewState() }

    fun applyBrowseFilters(request: BrowseFilterRequest) {
        dismissFilterPreview()
        val applyRequest = ++browseRequestId
        browseJob?.cancel()
        _isLoadingBrowse.value = true
        _selectedSourceId.value = request.sourceId
        _selectedGenre.value = "all"
        _selectedYearRange.value = request.yearRange
        _searchQuery.value = request.query.trim()
        _catalogFilters.value = request.filters
        applyFiltersJob?.cancel()
        applyFiltersJob = viewModelScope.launch {
            repository.preferencesRepository.setSelectedLanguage(request.language)
            if (request.query.trim().length >= 2) repository.saveSearchQuery(request.query.trim())
            if (applyRequest == browseRequestId) loadBrowseManga()
        }
    }

    fun setCatalogFilters(filters: CatalogFilters) {
        _selectedGenre.value = "all"
        _catalogFilters.value = filters
        loadBrowseManga()
    }

    fun loadBrowseManga(debounceMillis: Long = 0) {
        browseRequested = true
        val request = ++browseRequestId
        browseJob?.cancel()
        val currentSource = _selectedSourceId.value
        val currentGenre = _selectedGenre.value
        val currentYearRange = _selectedYearRange.value
        val catalogFilters = _catalogFilters.value.withLegacy(currentGenre)
        val query = normalizedBrowseQuery(_searchQuery.value)
        var requestLanguage = selectedLanguage.value
        fun selection() = BrowseSelection(currentSource, currentGenre, currentYearRange, requestLanguage, query, catalogFilters)
        if (debounceMillis == 0L) _isLoadingBrowse.value = true
        _browseData.update { it.copy(error = null, failure = null) }
        browseJob = viewModelScope.launch {
            try {
                if (debounceMillis > 0) kotlinx.coroutines.delay(debounceMillis)
                if (request != browseRequestId) return@launch
                _isLoadingBrowse.value = true
                val currentLanguage = repository.preferencesRepository.selectedLanguage.first()
                requestLanguage = currentLanguage
                if (!repository.isNetworkAvailable()) throw java.net.UnknownHostException("offline")
                val hasYearFilter = currentYearRange != "all" && currentYearRange.isNotBlank()
                val popular = query.isBlank() && !catalogFilters.isActive
                var sourceWarning: String? = null
                val timeoutMs = if (hasYearFilter) 120_000L else 30_000L
                val baseResults = kotlinx.coroutines.withTimeout(timeoutMs) { when {
                    catalogFilters.isActive || hasYearFilter -> {
                        val catalog = repository.loadCatalog(query, currentSource, currentLanguage, currentYearRange, catalogFilters)
                        sourceWarning = catalog.warning
                        catalog.items
                    }
                    popular -> repository.getPopularManga(currentSource, currentLanguage)
                    query.isNotBlank() -> repository.searchManga(query, currentSource, currentLanguage)
                    else -> repository.getPopularManga(currentSource, currentLanguage)
                }

                }

                val results = if (currentYearRange != "all" && currentYearRange.isNotBlank()) {
                    baseResults.filter { manga ->
                        matchesYearRange(manga.year, currentYearRange, manga.description)
                    }
                } else {
                    baseResults
                }

                ensureActive()
                if (request != browseRequestId) return@launch
                _browseData.value = MangaData(
                    list = results.filter(catalogFilters::matches),
                    carousels = emptyList(),
                    selection = selection(),
                    error = sourceWarning,
                    unclassified = results.count { catalogFilters.missingExclusionData(it) }
                )
            } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
                if (request == browseRequestId) _browseData.value = browseError(selection(), error, BrowseFailure.TIMEOUT)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (request == browseRequestId) _browseData.value = browseError(selection(), error)
            } finally {
                if (request == browseRequestId) _isLoadingBrowse.value = false
            }
        }
    }

    private fun browseError(selection: BrowseSelection, error: Throwable, kind: BrowseFailure? = null): MangaData {
        val causes = generateSequence(error) { it.cause }.take(10).toList()
        val failure = kind ?: when {
            !repository.isNetworkAvailable() -> BrowseFailure.OFFLINE
            causes.any { it is java.net.SocketTimeoutException } -> BrowseFailure.TIMEOUT
            else -> BrowseFailure.SOURCE
        }
        val message = when (failure) {
            BrowseFailure.OFFLINE -> "Aguardando conexão para pesquisar novamente. A busca será retomada quando a internet voltar."
            BrowseFailure.TIMEOUT -> "A consulta demorou demais e foi interrompida. Tente novamente."
            BrowseFailure.SOURCE -> "Não foi possível concluir a consulta às fontes. Tente novamente."
        }
        android.util.Log.w("BrowseSearch", "failure=$failure source=${selection.source} year=${selection.year} language=${selection.language}", error)
        return MangaData(emptyList(), emptyList(), selection,
            error = "$message\n\nDetalhes:\n${com.example.source.catalogFailureDetails(error)}", failure = failure)
    }

    fun diagnoseMangaDexConnection() {
        if (_connectionDiagnostic.value.isRunning) return
        val request = ++diagnosticRequestId
        _connectionDiagnostic.value = ConnectionDiagnosticState(isRunning = true)
        diagnosticJob = viewModelScope.launch {
            try {
                val report = connectionDiagnosticRunner()
                if (request == diagnosticRequestId) _connectionDiagnostic.value = ConnectionDiagnosticState(report = report)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (request == diagnosticRequestId) _connectionDiagnostic.value = ConnectionDiagnosticState(
                    report = "Não foi possível concluir o diagnóstico.\n${com.example.source.catalogFailureDetails(error)}")
            }
        }
    }

    fun dismissConnectionDiagnostic() {
        diagnosticRequestId++
        diagnosticJob?.cancel()
        _connectionDiagnostic.value = ConnectionDiagnosticState()
    }

    fun refresh() {
        loadBrowseManga()
    }

    fun clearFiltersAndReload() {
        _searchQuery.value = ""
        _catalogFilters.value = CatalogFilters()
        _selectedGenre.value = "all"
        _selectedSourceId.value = "all"
        _selectedYearRange.value = "all"
        viewModelScope.launch {
            repository.preferencesRepository.setSelectedLanguage("pt-br")
        }
        loadBrowseManga()
    }

    fun selectGenre(genre: String) {
        _selectedGenre.value = genre
        loadBrowseManga()
    }

    fun selectYearRange(yearRange: String) {
        _selectedYearRange.value = yearRange
        loadBrowseManga()
    }

    fun deleteSearchHistoryItem(id: Long) {
        viewModelScope.launch {
            repository.deleteSearchHistoryItem(id)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
        }
    }

    fun selectSource(sourceId: String) {
        _selectedSourceId.value = sourceId
        loadBrowseManga()
    }

    private var detailChapterJob: Job? = null
    private var detailChapterRequest = 0L

    private fun loadDetailChapters(manga: MangaModel, language: String? = null) {
        val request = ++detailChapterRequest
        detailChapterJob?.cancel()
        _detailChapters.value = emptyList()
        _detailChapterError.value = null
        _isLoadingDetail.value = true
        detailChapterJob = viewModelScope.launch {
            try {
                val savedMangaLang = if (language == null) {
                    repository.preferencesRepository.getMangaChapterLanguage(manga.sourceId, manga.url)
                } else null
                val prefLang = repository.preferencesRepository.selectedLanguage.first()
                val target = language ?: savedMangaLang ?: if (prefLang.isBlank() || prefLang == "all") "pt-br" else prefLang
                _detailChapterLanguage.value = target
                val chapters = repository.getAggregatedChapters(manga.title, manga.url, manga.sourceId, target)
                ensureActive()
                if (request == detailChapterRequest) {
                    _detailChapters.value = chapters
                    if (chapters.isNotEmpty()) repository.appContext?.let {
                        com.example.data.updates.FavoriteUpdatesStore(it).clear(manga.url, target, seenIds = chapters.map { chapter -> chapter.id }.toSet())
                        com.example.data.updates.FavoriteUpdateNotifications.dismiss(it, manga.url)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (request == detailChapterRequest) {
                    _detailChapters.value = emptyList()
                    _detailChapterError.value = com.example.source.catalogFailureDetails(error)
                    android.util.Log.w("MangaChapters", "Falha ao consultar capítulos de ${manga.sourceId}", error)
                }
            } finally {
                if (request == detailChapterRequest) _isLoadingDetail.value = false
            }
        }
    }

    fun retryDetailChapters() {
        _detailManga.value?.let { loadDetailChapters(it, _detailChapterLanguage.value) }
    }

    fun selectDetailChapterLanguage(language: String) {
        val manga = _detailManga.value ?: return
        viewModelScope.launch {
            repository.preferencesRepository.setMangaChapterLanguage(manga.sourceId, manga.url, language)
        }
        loadDetailChapters(manga, language)
    }

    fun selectLanguage(language: String) {
        viewModelScope.launch {
            repository.preferencesRepository.setSelectedLanguage(language)
            loadBrowseManga()
        }
    }

    fun submitSearch(query: String) {
        val trimmed = query.trim()
        _isLoadingBrowse.value = true
        _searchQuery.value = trimmed
        if (trimmed.length >= 2) {
            viewModelScope.launch {
                repository.saveSearchQuery(trimmed)
            }
        }
        loadBrowseManga()
    }

    fun searchManga(query: String, saveToHistory: Boolean = false) {
        val trimmed = query.trim()
        _searchQuery.value = query
        if (saveToHistory && trimmed.length >= 2) {
            viewModelScope.launch {
                repository.saveSearchQuery(trimmed)
            }
        }
        loadBrowseManga(debounceMillis = if (saveToHistory || trimmed.isEmpty()) 0 else 350)
    }

    private var detailFavoriteJob: Job? = null
    private var detailMarkedReadJob: Job? = null
    private var detailNotInterestedJob: Job? = null
    private var detailProgressJob: Job? = null
    private var detailMalJob: Job? = null

    fun openMangaDetails(manga: MangaModel, language: String? = null) {
        closeSynopsis()
        detailSynopsisJob?.cancel()
        _detailSynopsis.value = DetailSynopsis()
        if (repository.appContext != null) loadDetailSynopsis(manga)
        detailFavoriteJob?.cancel()
        detailMarkedReadJob?.cancel()
        detailNotInterestedJob?.cancel()
        detailProgressJob?.cancel()
        detailMalJob?.cancel()
        _currentMangaProgress.value = null
        _isFavorite.value = false
        _isMarkedRead.value = manga.url in markedReadUrlsCache
        _isNotInterested.value = manga.url in notInterestedUrlsCache
        _detailMalRecommendations.value = emptyList()
        detailFavoriteJob = viewModelScope.launch {
            _isLoadingDetail.value = true
            _detailManga.value = manga
            
            // Check favorite status from Room
            repository.isFavorite(manga.url).collect { isFav ->
                _isFavorite.value = isFav
            }
        }
        detailMarkedReadJob = viewModelScope.launch {
            repository.isMarkedRead(manga.url).collect { marked ->
                _isMarkedRead.value = marked
            }
        }
        detailNotInterestedJob = viewModelScope.launch {
            repository.isNotInterested(manga.url).collect { ignored ->
                _isNotInterested.value = ignored
            }
        }
        detailProgressJob = viewModelScope.launch {
            // Check progress from Room
            repository.getProgressForManga(manga.url).collect { prog ->
                _currentMangaProgress.value = prog
            }
        }
        loadDetailChapters(manga, language)
        if (repository.getSourceById(manga.sourceId) is com.example.source.HtmlMangaSource) {
            viewModelScope.launch {
                val detailed = repository.getMangaDetails(manga.url, manga.sourceId)
                if (_detailManga.value?.url == manga.url) _detailManga.value = detailed
            }
        }

        detailMalJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                _detailMalRecommendations.value = emptyList()
                val cleanTitle = manga.title.replace(Regex("""(?i)\(pt-br\)|\[pt-br\]|\(color\)|\[color\]|manhwa|webtoon"""), "").trim()
                val jikanRecs = runCatching {
                    val searchRes = RetrofitClient.jikanApiService.searchManga(query = cleanTitle, limit = 1)
                    val malId = searchRes.data?.firstOrNull()?.malId
                    if (malId != null) {
                        val recRes = RetrofitClient.jikanApiService.getRecommendations(malId)
                        recRes.data.orEmpty().take(15).mapNotNull { rec ->
                            val entry = rec.entry ?: return@mapNotNull null
                            val imageUrl = entry.images?.jpg?.largeImageUrl
                                ?: entry.images?.jpg?.imageUrl
                                ?: entry.images?.webp?.imageUrl
                                ?: return@mapNotNull null
                            MalRecommendationItem(
                                malId = entry.malId,
                                title = entry.title ?: "Sem título",
                                imageUrl = imageUrl,
                                votes = rec.votes ?: 0
                            )
                        }
                    } else emptyList()
                }.getOrDefault(emptyList())

                val recs = if (jikanRecs.isNotEmpty()) {
                    jikanRecs
                } else {
                    runCatching {
                        RetrofitClient.kitsuApiService.searchManga(query = cleanTitle, limit = 10)
                            .data.orEmpty()
                            .filter { item ->
                                !item.attributes?.canonicalTitle.isNullOrBlank() &&
                                    !item.attributes?.canonicalTitle.equals(cleanTitle, ignoreCase = true)
                            }
                            .mapNotNull { item ->
                                val attrs = item.attributes ?: return@mapNotNull null
                                val cover = attrs.posterImage?.large
                                    ?: attrs.posterImage?.medium
                                    ?: attrs.posterImage?.original
                                    ?: return@mapNotNull null
                                MalRecommendationItem(
                                    malId = item.id?.toIntOrNull() ?: 0,
                                    title = attrs.canonicalTitle ?: return@mapNotNull null,
                                    imageUrl = cover,
                                    votes = 0
                                )
                            }
                    }.getOrDefault(emptyList())
                }

                if (_detailManga.value?.url == manga.url && _detailManga.value?.sourceId == manga.sourceId) {
                    _detailMalRecommendations.value = recs
                }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) {
                if (_detailManga.value?.url == manga.url) _detailMalRecommendations.value = emptyList()
            }
        }
    }

    fun toggleFavorite(manga: MangaModel) {
        val wasFavorite = if (_detailManga.value?.url == manga.url) {
            _isFavorite.value
        } else {
            favorites.value.any { it.url == manga.url }
        }
        val newFavorite = !wasFavorite
        if (_detailManga.value?.url == manga.url) {
            _isFavorite.value = newFavorite
        }
        viewModelScope.launch {
            try {
                if (wasFavorite) {
                    repository.removeFavorite(manga.url)
                } else {
                    repository.toggleFavorite(manga)
                }
            } catch (e: Exception) {
                if (_detailManga.value?.url == manga.url) {
                    _isFavorite.value = wasFavorite
                }
            }
        }
    }

    fun removeFavoriteByUrl(mangaUrl: String) {
        viewModelScope.launch {
            repository.removeFavorite(mangaUrl)
        }
    }

    fun toggleMarkedRead(manga: MangaModel) {
        val wasMarked = if (_detailManga.value?.url == manga.url) {
            _isMarkedRead.value
        } else {
            manga.url in markedReadUrlsCache
        }
        val newMarked = !wasMarked
        if (_detailManga.value?.url == manga.url) {
            _isMarkedRead.value = newMarked
        }
        markedReadUrlsCache = if (newMarked) markedReadUrlsCache + manga.url else markedReadUrlsCache - manga.url
        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
        viewModelScope.launch {
            try {
                if (newMarked) {
                    repository.markMangaRead(manga)
                } else {
                    repository.unmarkMangaRead(manga.url)
                }
            } catch (_: Exception) {
                if (_detailManga.value?.url == manga.url) {
                    _isMarkedRead.value = wasMarked
                }
                markedReadUrlsCache = if (wasMarked) markedReadUrlsCache + manga.url else markedReadUrlsCache - manga.url
                publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
            }
        }
    }

    fun restoreMarkedRead(mangaUrl: String) {
        if (_detailManga.value?.url == mangaUrl) {
            _isMarkedRead.value = false
        }
        markedReadUrlsCache = markedReadUrlsCache - mangaUrl
        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
        viewModelScope.launch {
            try {
                repository.unmarkMangaRead(mangaUrl)
            } catch (_: Exception) {}
        }
    }

    fun toggleNotInterested(manga: MangaModel) {
        val wasIgnored = if (_detailManga.value?.url == manga.url) {
            _isNotInterested.value
        } else {
            manga.url in notInterestedUrlsCache
        }
        val newIgnored = !wasIgnored
        if (_detailManga.value?.url == manga.url) {
            _isNotInterested.value = newIgnored
        }
        notInterestedUrlsCache = if (newIgnored) notInterestedUrlsCache + manga.url else notInterestedUrlsCache - manga.url
        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
        viewModelScope.launch {
            try {
                if (newIgnored) {
                    repository.markMangaNotInterested(manga)
                } else {
                    repository.unmarkMangaNotInterested(manga.url)
                }
            } catch (_: Exception) {
                if (_detailManga.value?.url == manga.url) {
                    _isNotInterested.value = wasIgnored
                }
                notInterestedUrlsCache = if (wasIgnored) notInterestedUrlsCache + manga.url else notInterestedUrlsCache - manga.url
                publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
            }
        }
    }

    fun restoreNotInterested(mangaUrl: String) {
        if (_detailManga.value?.url == mangaUrl) {
            _isNotInterested.value = false
        }
        notInterestedUrlsCache = notInterestedUrlsCache - mangaUrl
        publishHome(_homeUiState.value.isLoading, _homeUiState.value.error)
        viewModelScope.launch {
            try {
                repository.unmarkMangaNotInterested(mangaUrl)
            } catch (_: Exception) {}
        }
    }

    private val historyRevisions = mutableMapOf<String, Long>()
    private val readerProgressLock = kotlinx.coroutines.sync.Mutex()

    fun deleteHistory(mangaUrl: String) {
        historyRevisions[mangaUrl] = (historyRevisions[mangaUrl] ?: 0L) + 1L
        if (_readerState.value.mangaUrl == mangaUrl) scrollSyncJob?.cancel()
        viewModelScope.launch {
            readerProgressLock.withLock { repository.deleteProgress(mangaUrl) }
        }
    }

    fun downloadChapter(manga: MangaModel, chapter: ChapterModel) {
        viewModelScope.launch {
            repository.downloadChapter(manga, chapter)
        }
    }

    fun downloadMultipleChaptersWorkManager(context: android.content.Context, manga: MangaModel, chapters: List<ChapterModel>) {
        viewModelScope.launch {
            downloadEnqueueLock.withLock {
                _downloadQueueState.value = DownloadQueueUiState(manga.url, true)
                try {
                    com.example.data.download.DownloadWorkHelper.enqueueMultipleChapterDownloads(context.applicationContext, manga, chapters)
                    _downloadQueueState.value = DownloadQueueUiState(manga.url)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    android.util.Log.w("ChapterDownloads", "Falha ao enfileirar capítulos", error)
                    _downloadQueueState.value = DownloadQueueUiState(manga.url, error = "Não foi possível adicionar todos os capítulos. Tente novamente.")
                }
            }
        }
    }

    private val downloadEnqueueLock = kotlinx.coroutines.sync.Mutex()
    private val _downloadQueueState = MutableStateFlow(DownloadQueueUiState())
    val downloadQueueState: StateFlow<DownloadQueueUiState> = _downloadQueueState

    private val _isDeletingDownloads = MutableStateFlow(false)
    val isDeletingDownloads: StateFlow<Boolean> = _isDeletingDownloads
    private val _downloadDeletionError = MutableStateFlow<String?>(null)
    val downloadDeletionError: StateFlow<String?> = _downloadDeletionError

    fun deleteDownloads(chapterIds: List<String>, context: android.content.Context? = null) {
        viewModelScope.launch {
            downloadEnqueueLock.withLock {
                _isDeletingDownloads.value = true
                _downloadDeletionError.value = null
                try {
                    val failed = com.example.data.download.DownloadWorkHelper.cancelAndDeleteMany(context?.applicationContext ?: repository.appContext,
                        chapterIds, repository::deleteDownload)
                    if (failed.isNotEmpty()) _downloadDeletionError.value = "Não foi possível excluir ${failed.size} capítulo(s). Tente novamente."
                } finally { _isDeletingDownloads.value = false }
            }
        }
    }

    fun deleteDownload(chapterId: String, context: android.content.Context? = null) {
        viewModelScope.launch {
            downloadEnqueueLock.withLock {
                com.example.data.download.DownloadWorkHelper.cancelAndDelete(context?.applicationContext ?: repository.appContext, chapterId) {
                    repository.deleteDownload(chapterId)
                }
            }
        }
    }

    private val _exportZipState = MutableStateFlow(ExportZipUiState())
    val exportZipState: StateFlow<ExportZipUiState> = _exportZipState

    val customExportFolderUri: StateFlow<String?> = repository.preferencesRepository.exportTreeUri
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun prepareZipExport(chapters: List<DownloadEntity>) {
        val completed = chapters.filter { it.downloadState == DownloadEntity.STATE_COMPLETED }
        if (completed.isEmpty()) {
            _exportZipState.value = ExportZipUiState(
                errorMessage = "Conclua o download de pelo menos um capítulo antes de exportar."
            )
            return
        }
        val sorted = completed.sortedWith { a, b ->
            val mangaCmp = com.example.ui.screens.naturalAlphabeticalCompare(a.mangaTitle, b.mangaTitle)
            if (mangaCmp != 0) mangaCmp else com.example.ui.screens.naturalAlphabeticalCompare(a.chapterTitle, b.chapterTitle)
        }
        _exportZipState.value = ExportZipUiState(
            pendingChapters = sorted,
            suggestedFileName = com.example.data.download.ChapterZipExporter.suggestedZipFileName(sorted),
            totalChapters = sorted.size
        )
    }

    fun dismissZipExport() {
        if (!_exportZipState.value.isExporting) {
            _exportZipState.value = ExportZipUiState()
        }
    }

    fun setCustomExportFolderUri(context: android.content.Context, uri: android.net.Uri?) {
        if (uri != null) {
            com.example.data.download.ChapterZipExporter.takePersistableFolderPermission(context, uri)
        }
        viewModelScope.launch {
            repository.preferencesRepository.setExportTreeUri(uri?.toString())
        }
    }

    fun exportChaptersToUri(
        context: android.content.Context,
        chapters: List<DownloadEntity>,
        targetUri: android.net.Uri,
        displayName: String
    ) {
        if (chapters.isEmpty()) return
        viewModelScope.launch {
            _exportZipState.value = ExportZipUiState(
                pendingChapters = chapters,
                suggestedFileName = displayName,
                isExporting = true,
                totalChapters = chapters.size
            )
            try {
                val result = com.example.data.download.ChapterZipExporter.exportToUri(
                    context = context.applicationContext,
                    chapters = chapters,
                    targetUri = targetUri,
                    displayName = displayName
                ) { done, total ->
                    _exportZipState.update { it.copy(exportedChapters = done, totalChapters = total) }
                }
                _exportZipState.value = ExportZipUiState(
                    successMessage = "Exportado: ${result.chapterCount} capítulo(s) (${result.pageCount} páginas) em ${result.destinationLabel}."
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _exportZipState.value = ExportZipUiState(
                    pendingChapters = chapters,
                    suggestedFileName = displayName,
                    errorMessage = e.message ?: "Não foi possível exportar o arquivo ZIP."
                )
            }
        }
    }

    fun exportChaptersToSavedFolder(
        context: android.content.Context,
        chapters: List<DownloadEntity>,
        treeUri: android.net.Uri,
        fileName: String
    ) {
        if (chapters.isEmpty()) return
        viewModelScope.launch {
            _exportZipState.value = ExportZipUiState(
                pendingChapters = chapters,
                suggestedFileName = fileName,
                isExporting = true,
                totalChapters = chapters.size
            )
            try {
                val (_, result) = com.example.data.download.ChapterZipExporter.exportToTreeUri(
                    context = context.applicationContext,
                    chapters = chapters,
                    treeUri = treeUri,
                    fileName = fileName
                ) { done, total ->
                    _exportZipState.update { it.copy(exportedChapters = done, totalChapters = total) }
                }
                _exportZipState.value = ExportZipUiState(
                    successMessage = "ZIP salvo em ${result.destinationLabel} (${result.pageCount} páginas)."
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _exportZipState.value = ExportZipUiState(
                    pendingChapters = chapters,
                    suggestedFileName = fileName,
                    errorMessage = e.message ?: "Não foi possível salvar na pasta selecionada."
                )
            }
        }
    }

    fun exportChaptersToPublicDownloads(
        context: android.content.Context,
        chapters: List<DownloadEntity>,
        fileName: String
    ) {
        if (chapters.isEmpty()) return
        viewModelScope.launch {
            _exportZipState.value = ExportZipUiState(
                pendingChapters = chapters,
                suggestedFileName = fileName,
                isExporting = true,
                totalChapters = chapters.size
            )
            try {
                val (_, result) = com.example.data.download.ChapterZipExporter.exportToPublicDownloads(
                    context = context.applicationContext,
                    chapters = chapters,
                    fileName = fileName
                ) { done, total ->
                    _exportZipState.update { it.copy(exportedChapters = done, totalChapters = total) }
                }
                _exportZipState.value = ExportZipUiState(
                    successMessage = "ZIP salvo em ${result.destinationLabel} (${result.pageCount} páginas)."
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _exportZipState.value = ExportZipUiState(
                    pendingChapters = chapters,
                    suggestedFileName = fileName,
                    errorMessage = e.message ?: "Não foi possível salvar na pasta Downloads."
                )
            }
        }
    }

    private var readerJob: Job? = null
    private var readerBookmarksJob: Job? = null
    private var chapterPrefetchJob: Job? = null
    private var readerRequestId = 0L
    private var retryReaderRequest: (() -> Unit)? = null
    private var prefetchedChapter: Pair<String, List<String>>? = null

    fun openReader(
        manga: MangaModel,
        chapter: ChapterModel,
        chaptersList: List<ChapterModel>,
        initialPage: Int? = null,
        initialScrollOffset: Int? = null,
        restoreViewport: Boolean = initialPage == null
    ) {
        val previous = _readerState.value
        val historyRevision = historyRevisions[manga.url] ?: 0L
        val request = ++readerRequestId
        readerJob?.cancel()
        if (previous.mangaUrl != manga.url) readerBookmarksJob?.cancel()
        chapterPrefetchJob?.cancel()
        scrollSyncJob?.cancel()
        retryReaderRequest = { openReader(manga, chapter, chaptersList, initialPage, initialScrollOffset, restoreViewport) }
        val retained = if (previous.mangaUrl == manga.url) previous else ReaderUiState(
            mangaUrl = manga.url, mangaTitle = manga.title, mangaCoverUrl = manga.coverUrl,
            sourceId = manga.sourceId, chaptersList = chaptersList
        )
        _readerState.value = retained.copy(isLoading = true, pendingChapter = chapter, errorMessage = null, verificationUrl = null)
        readerJob = viewModelScope.launch {
            try {
                if (previous.pages.isNotEmpty()) persistReaderSnapshot(previous)
                val cacheKey = "${manga.url}|${manga.sourceId}|${chapter.id}"
                val pages = prefetchedChapter?.takeIf { it.first == cacheKey }?.second
                    ?: readerPages(chapter, manga.sourceId)
                ensureActive()
                if (request != readerRequestId) return@launch
                check(pages.isNotEmpty()) { "Nenhuma página disponível. Verifique a conexão ou tente outra fonte." }
                val progress = repository.getProgressForManga(manga.url).first()
                val saved = repository.preferencesRepository.getReaderViewport(manga.url)
                    ?.takeIf { it.chapterId == chapter.id && restoreViewport }
                val savedPage = if (progress?.chapterId == chapter.id) progress.lastPageRead else 0
                val savedOffset = if (progress?.chapterId == chapter.id) progress.scrollOffset else 0
                val scale = if (previous.mangaUrl == manga.url) previous.viewport?.scale
                    ?: repository.preferencesRepository.readerOptions.first().preferredScale
                    else repository.preferencesRepository.readerOptions.first().preferredScale
                val target = (saved?.pageIndex ?: initialPage ?: savedPage).coerceIn(0, pages.lastIndex)
                _readerState.value = ReaderUiState(
                    mangaUrl = manga.url, mangaTitle = manga.title, mangaCoverUrl = manga.coverUrl,
                    sourceId = manga.sourceId, currentChapter = chapter, pages = pages,
                    currentPageIndex = target, scrollOffset = initialScrollOffset ?: savedOffset,
                    chaptersList = chaptersList, isOfflineDownloaded = pages.any { it.startsWith("file:") },
                    viewport = saved?.copy(pageIndex = target) ?: ReaderViewport(chapter.id, target, scale = scale),
                    contentVersion = request, historyRevision = historyRevision
                )
                readerBookmarksJob?.cancel()
                readerBookmarksJob = viewModelScope.launch {
                    repository.getBookmarksForChapter(chapter.id).collect { bookmarks ->
                        val markedPages = bookmarks.map { it.pageIndex }.toSet()
                        _readerState.update { current ->
                            if (current.contentVersion == request && current.currentChapter?.id == chapter.id)
                                current.copy(bookmarkedPages = markedPages)
                            else current
                        }
                    }
                }
                prefetchNextChapter()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (request == readerRequestId) _readerState.value = _readerState.value.copy(
                    isLoading = false, errorMessage = error.message ?: "Não foi possível carregar o capítulo.",
                    pendingChapter = chapter,
                    verificationUrl = (error as? com.example.source.SourceVerificationRequiredException)?.verificationUrl
                )
            }
        }
    }

    fun retryReaderChapter(force: Boolean = false) {
        if (force || !_readerState.value.isLoading) retryReaderRequest?.invoke()
    }

    fun selectReaderChapter(chapter: ChapterModel) {
        val state = _readerState.value
        if (state.isLoading || chapter.id == state.currentChapter?.id) return
        openReader(MangaModel(url = state.mangaUrl, id = state.mangaUrl, title = state.mangaTitle,
            coverUrl = state.mangaCoverUrl, sourceId = state.sourceId), chapter, state.chaptersList, 0, 0)
    }

    fun updateReaderOptions(options: com.example.ui.reader.ReaderOptions) {
        viewModelScope.launch { repository.preferencesRepository.setReaderOptions(options) }
    }

    fun updateReaderViewport(viewport: ReaderViewport) {
        val state = _readerState.value
        if (state.isLoading || state.currentChapter?.id != viewport.chapterId) return
        _readerState.value = state.copy(viewport = viewport)
        scheduleReaderSave()
    }

    private fun prefetchNextChapter() {
        val state = _readerState.value
        if (state.isLoading || state.currentPageIndex < state.pages.size - 2) return
        val next = adjacentChapter(state.chaptersList, state.currentChapter?.id, true) ?: return
        val key = "${state.mangaUrl}|${state.sourceId}|${next.id}"
        if (prefetchedChapter?.first == key || chapterPrefetchJob?.isActive == true) return
        chapterPrefetchJob = viewModelScope.launch {
            if (!repository.preferencesRepository.pagePreloadEnabled.first() ||
                repository.preferencesRepository.batterySaverEnabled.first()) return@launch
            try {
                val pages = readerPages(next, state.sourceId)
                ensureActive()
                if (_readerState.value.currentChapter?.id == state.currentChapter?.id && pages.isNotEmpty()) {
                    prefetchedChapter = key to pages
                    _readerState.update { current ->
                        if (current.contentVersion == state.contentVersion && !current.isLoading)
                            current.copy(nextChapterFirstPages = pages.take(2))
                        else current
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Speculative loading must never interrupt reading. */ }
        }
    }

    fun togglePageBookmark(pageIndex: Int, note: String = "") {
        val currentState = _readerState.value
        val chapter = currentState.currentChapter ?: return
        val pages = currentState.pages
        if (pageIndex !in pages.indices) return

        val pageUrl = pages[pageIndex]
        val mangaTitle = if (currentState.mangaTitle.isBlank()) "Mangá" else currentState.mangaTitle

        viewModelScope.launch {
            repository.toggleBookmark(
                mangaUrl = currentState.mangaUrl,
                mangaTitle = mangaTitle,
                mangaCoverUrl = currentState.mangaCoverUrl,
                chapterId = chapter.id,
                chapterTitle = chapter.title,
                pageIndex = pageIndex,
                pageUrl = pageUrl,
                scrollOffset = currentState.scrollOffset,
                note = note
            )
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            repository.deleteBookmarkById(bookmarkId)
        }
    }

    fun resumeReadingFromProgress(progress: ProgressEntity) {
        viewModelScope.launch {
            val cachedManga = repository.getMangaByUrlSync(progress.mangaUrl)
            val cachedChapter = repository.getChapterByIdSync(progress.chapterId)
            val cachedChapters = repository.getChaptersForMangaSync(progress.mangaUrl)
            val detectedSource = repository.detectSourceIdFromUrl(progress.mangaUrl)
                ?: repository.detectSourceIdFromUrl(progress.chapterUrl)
                ?: repository.detectSourceIdFromUrl(cachedChapter?.chapterUrl ?: "")
                ?: "mangadex"
            val realSourceId = cachedManga?.sourceId?.takeIf { it.isNotBlank() && it != "mangadex" } ?: detectedSource

            val realChapterUrl = progress.chapterUrl.ifBlank {
                cachedChapter?.chapterUrl ?: progress.chapterId
            }

            val mangaTitle = cachedManga?.title?.takeIf { it.isNotBlank() }
                ?: progress.chapterTitle.substringBefore(" - Cap").takeIf { it.isNotBlank() }
                ?: "Mangá"

            val manga = MangaModel(
                url = progress.mangaUrl,
                id = cachedManga?.id ?: progress.mangaUrl.hashCode().toString(),
                title = mangaTitle,
                coverUrl = cachedManga?.coverUrl ?: "",
                description = cachedManga?.description ?: "",
                sourceId = realSourceId,
                genres = if (!cachedManga?.genres.isNullOrBlank()) cachedManga!!.genres.split(",") else emptyList()
            )

            val chapter = ChapterModel(
                id = progress.chapterId,
                title = progress.chapterTitle.ifBlank { cachedChapter?.title ?: "Capítulo" },
                chapterUrl = realChapterUrl,
                language = cachedChapter?.language.orEmpty()
            )

            val targetLanguage = repository.preferencesRepository.selectedLanguage.first()
            val chaptersList = cachedChapters.filter { com.example.source.ChapterLanguage.matches(it.language, targetLanguage) }.map { entity ->
                ChapterModel(
                    id = entity.id,
                    title = entity.title,
                    chapterUrl = entity.chapterUrl,
                    chapterNumber = entity.chapterNumber,
                    dateUpload = entity.dateUpload,
                    language = entity.language
                )
            }.ifEmpty { listOf(chapter) }

            _detailManga.value = manga
            _detailChapterLanguage.value = com.example.source.ChapterLanguage.normalize(chapter.language).ifBlank {
                com.example.source.ChapterLanguage.normalize(targetLanguage).ifBlank { "pt-br" }
            }
            _detailChapterError.value = null
            _detailChapters.value = chaptersList

            openReader(
                manga = manga,
                chapter = chapter,
                chaptersList = chaptersList,
                initialPage = progress.lastPageRead,
                initialScrollOffset = progress.scrollOffset,
                restoreViewport = true
            )

            if (cachedChapters.isEmpty()) {
                launch(Dispatchers.IO) {
                    try {
                        val currentLang = repository.preferencesRepository.selectedLanguage.first()
                        val fullChapters = repository.getAggregatedChapters(
                            mangaTitle = manga.title,
                            mangaUrl = manga.url,
                            primarySourceId = manga.sourceId,
                            language = currentLang
                        )
                        if (fullChapters.isNotEmpty()) {
                            _detailChapters.value = fullChapters
                            val readerCurrent = _readerState.value
                            if (readerCurrent.mangaUrl == manga.url) {
                                _readerState.value = readerCurrent.copy(chaptersList = fullChapters)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun openBookmark(bookmark: BookmarkEntity) {
        viewModelScope.launch {
            val cachedManga = repository.getMangaByUrlSync(bookmark.mangaUrl)
            val cachedChapter = repository.getChapterByIdSync(bookmark.chapterId)
            val cachedChapters = repository.getChaptersForMangaSync(bookmark.mangaUrl)
            val detectedSource = repository.detectSourceIdFromUrl(bookmark.mangaUrl)
                ?: repository.detectSourceIdFromUrl(cachedChapter?.chapterUrl ?: "")
                ?: "mangadex"
            val realSourceId = cachedManga?.sourceId?.takeIf { it.isNotBlank() && it != "mangadex" } ?: detectedSource

            val realChapterUrl = cachedChapter?.chapterUrl?.ifBlank { bookmark.chapterId } ?: bookmark.chapterId

            val mangaTitle = bookmark.mangaTitle.ifBlank { cachedManga?.title ?: "Mangá" }
            val mangaCover = bookmark.mangaCoverUrl.ifBlank { cachedManga?.coverUrl ?: "" }

            val manga = MangaModel(
                url = bookmark.mangaUrl,
                id = cachedManga?.id ?: bookmark.mangaUrl.hashCode().toString(),
                title = mangaTitle,
                coverUrl = mangaCover,
                description = cachedManga?.description ?: "",
                sourceId = realSourceId,
                genres = if (!cachedManga?.genres.isNullOrBlank()) cachedManga!!.genres.split(",") else emptyList()
            )

            val chapter = ChapterModel(
                id = bookmark.chapterId,
                title = bookmark.chapterTitle.ifBlank { cachedChapter?.title ?: "Capítulo" },
                chapterUrl = realChapterUrl,
                language = cachedChapter?.language.orEmpty()
            )

            val targetLanguage = repository.preferencesRepository.selectedLanguage.first()
            val chaptersList = cachedChapters.filter { com.example.source.ChapterLanguage.matches(it.language, targetLanguage) }.map { entity ->
                ChapterModel(
                    id = entity.id,
                    title = entity.title,
                    chapterUrl = entity.chapterUrl,
                    chapterNumber = entity.chapterNumber,
                    dateUpload = entity.dateUpload,
                    language = entity.language
                )
            }.ifEmpty { listOf(chapter) }

            _detailManga.value = manga
            _detailChapterLanguage.value = com.example.source.ChapterLanguage.normalize(chapter.language).ifBlank {
                com.example.source.ChapterLanguage.normalize(targetLanguage).ifBlank { "pt-br" }
            }
            _detailChapterError.value = null
            _detailChapters.value = chaptersList

            openReader(
                manga = manga,
                chapter = chapter,
                chaptersList = chaptersList,
                initialPage = bookmark.pageIndex,
                initialScrollOffset = bookmark.scrollOffset
            )

            if (cachedChapters.isEmpty()) {
                launch(Dispatchers.IO) {
                    try {
                        val currentLang = repository.preferencesRepository.selectedLanguage.first()
                        val fullChapters = repository.getAggregatedChapters(
                            mangaTitle = manga.title,
                            mangaUrl = manga.url,
                            primarySourceId = manga.sourceId,
                            language = currentLang
                        )
                        if (fullChapters.isNotEmpty()) {
                            _detailChapters.value = fullChapters
                            val readerCurrent = _readerState.value
                            if (readerCurrent.mangaUrl == manga.url) {
                                _readerState.value = readerCurrent.copy(chaptersList = fullChapters)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun setChapterRead(chapter: ChapterModel, read: Boolean) {
        val manga = _detailManga.value ?: return
        viewModelScope.launch {
            if (read) repository.markChapterRead(manga.url, manga.sourceId, chapter.id)
            else repository.markChapterUnread(manga.url, manga.sourceId, chapter.id)
        }
    }

    fun markPreviousChaptersRead(chapter: ChapterModel) {
        val manga = _detailManga.value ?: return
        val targets = _detailChapters.value.filter { it.chapterNumber <= chapter.chapterNumber }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            targets.forEach { ch ->
                repository.markChapterRead(manga.url, manga.sourceId, ch.id)
            }
        }
    }

    fun completeReaderChapter(chapterId: String) {
        val state = _readerState.value
        if (state.isLoading || state.pages.isEmpty() || state.currentChapter?.id != chapterId) return
        viewModelScope.launch { repository.markChapterRead(state.mangaUrl, state.sourceId, chapterId) }
    }

    private var scrollSyncJob: kotlinx.coroutines.Job? = null

    fun updateReaderScrollPosition(pageIndex: Int, scrollOffset: Int) {
        val state = _readerState.value
        if (state.isLoading || state.pages.isEmpty()) return
        _readerState.value = state.copy(currentPageIndex = pageIndex.coerceIn(state.pages.indices), scrollOffset = scrollOffset)
        scheduleReaderSave()
        prefetchNextChapter()
    }

    private fun scheduleReaderSave() {
        scrollSyncJob?.cancel()
        val snapshot = _readerState.value
        scrollSyncJob = viewModelScope.launch {
            kotlinx.coroutines.delay(300)
            persistReaderSnapshot(snapshot)
        }
    }

    suspend fun flushReadingDataForBackup() {
        scrollSyncJob?.cancelAndJoin()
        val snapshot = _readerState.value
        if (snapshot.pages.isEmpty()) return
        val current = repository.getProgressForManga(snapshot.mangaUrl).first()
        if (current == null || current.chapterId != snapshot.currentChapter?.id || current.lastPageRead != snapshot.currentPageIndex ||
            current.totalPages != snapshot.pages.size || current.scrollOffset != snapshot.scrollOffset) {
            persistReaderSnapshot(snapshot)
        } else if (snapshot.historyRevision == (historyRevisions[snapshot.mangaUrl] ?: 0L)) {
            snapshot.viewport?.let { repository.preferencesRepository.saveReaderViewport(snapshot.mangaUrl, it) }
        }
    }

    suspend fun prepareForBackupRestore() {
        readerJob?.cancelAndJoin()
        chapterPrefetchJob?.cancelAndJoin()
        readerBookmarksJob?.cancelAndJoin()
        flushReadingDataForBackup()
        val previous = _readerState.value
        historyRevisions[previous.mangaUrl] = (historyRevisions[previous.mangaUrl] ?: 0L) + 1L
        ++readerRequestId
        _readerState.value = ReaderUiState()
        prefetchedChapter = null
        retryReaderRequest = null
        // Wait for already running writes. Older queued snapshots fail the revision check above.
        readerProgressLock.withLock { }
    }

    fun flushReaderScrollPosition() {
        scrollSyncJob?.cancel()
        val snapshot = _readerState.value
        if (snapshot.pages.isNotEmpty()) viewModelScope.launch { persistReaderSnapshot(snapshot) }
    }

    private suspend fun persistReaderSnapshot(state: ReaderUiState) {
        readerProgressLock.withLock {
            if (state.historyRevision != (historyRevisions[state.mangaUrl] ?: 0L)) return@withLock
            val chapter = state.currentChapter ?: return@withLock
            if (state.pages.isEmpty()) return@withLock
            state.viewport?.let { repository.preferencesRepository.saveReaderViewport(state.mangaUrl, it) }
            if (state.currentPageIndex >= state.pages.lastIndex) {
                repository.markChapterRead(state.mangaUrl, state.sourceId, chapter.id)
            }
            repository.saveReadingProgress(state.mangaUrl, chapter.id, chapter.title, chapter.chapterUrl,
                state.currentPageIndex, state.pages.size, state.scrollOffset)
            repository.saveAutoScrollBookmark(mangaUrl = state.mangaUrl, mangaTitle = state.mangaTitle.ifBlank { "Mangá" },
                mangaCoverUrl = state.mangaCoverUrl, chapterId = chapter.id, chapterTitle = chapter.title,
                pageIndex = state.currentPageIndex, pageUrl = state.pages.getOrElse(state.currentPageIndex) { "" },
                scrollOffset = state.scrollOffset)
        }
    }

    fun updateReaderPageIndex(pageIndex: Int) {
        updateReaderScrollPosition(pageIndex, 0)
    }

    fun navigateChapter(next: Boolean) {
        val state = _readerState.value
        if (state.isLoading) return
        adjacentChapter(state.chaptersList, state.currentChapter?.id, next)?.let(::selectReaderChapter)
    }
}
