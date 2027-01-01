package com.example.data.repository

import com.example.data.mapping.toDomainModel
import com.example.data.download.ChapterDownloadManager
import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.ChapterDao
import com.example.data.local.ChapterEntity
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.MangaDao
import com.example.data.local.MangaEntity
import com.example.data.local.ProgressDao
import com.example.data.local.ProgressEntity
import com.example.data.local.ReadingSessionDao
import com.example.data.local.SearchHistoryDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.source.ChapterLanguage
import com.example.source.ChapterModel
import com.example.source.ConsumetMangaSource
import com.example.source.DynamicJsoupSource
import com.example.source.MangaDexSource
import com.example.source.MangaModel
import com.example.source.MangaSource
import com.example.source.SampleSources
import com.example.source.SourceRuleConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.Locale

class MangaRepository(
    private val mangaDao: MangaDao,
    private val progressDao: ProgressDao,
    val downloadDao: DownloadDao,
    private val readingSessionDao: ReadingSessionDao,
    val downloadManager: ChapterDownloadManager,
    val preferencesRepository: UserPreferencesRepository,
    private val chapterDao: ChapterDao? = null,
    private val bookmarkDao: BookmarkDao? = null,
    private val searchHistoryDao: SearchHistoryDao? = null,
    val appContext: android.content.Context? = null,
    private val aliasResolver: com.example.source.TitleAliasResolver = com.example.source.TitleAliasResolver.default
) {

    private val synopsisRepository by lazy {
        com.example.data.synopsis.MangaSynopsisRepository(
            com.example.data.network.RetrofitClient.jikanApiService,
            com.example.data.synopsis.OnDeviceSynopsisTranslator(),
            appContext?.let { com.example.data.synopsis.FileSynopsisCache(java.io.File(it.filesDir, "synopsis_pt_v1")) }
                ?: com.example.data.synopsis.MemorySynopsisCache(),
            details = { getMangaDetails(it.url, it.sourceId) },
            sourceName = { sourceRegistry[it]?.name ?: "Fonte da obra" })
    }
    suspend fun getPortugueseSynopsis(manga: MangaModel) = synopsisRepository.load(manga)

    fun isNetworkAvailable(): Boolean {
        val context = appContext ?: return true
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
        val capabilities = manager?.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    val connectivity: Flow<Boolean> = if (appContext == null) kotlinx.coroutines.flow.flowOf(true) else
        kotlinx.coroutines.flow.callbackFlow {
            val manager = appContext.getSystemService(android.net.ConnectivityManager::class.java)
            val callback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) { trySend(isNetworkAvailable()) }
                override fun onLost(network: android.net.Network) { trySend(isNetworkAvailable()) }
                override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                    trySend(isNetworkAvailable())
                }
            }
            manager.registerDefaultNetworkCallback(callback)
            trySend(isNetworkAvailable())
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }

    val recentSearchHistory: Flow<List<SearchHistoryEntity>> = searchHistoryDao?.getRecentSearchHistory() ?: kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun saveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        val dao = searchHistoryDao ?: return
        val existing = dao.getSearchHistoryByQuery(trimmed)
        val entity = SearchHistoryEntity(
            id = existing?.id ?: 0,
            query = trimmed,
            timestamp = System.currentTimeMillis()
        )
        dao.insertOrUpdateSearchQuery(entity)
    }

    suspend fun deleteSearchHistoryItem(id: Long) {
        searchHistoryDao?.deleteSearchHistoryById(id)
    }

    suspend fun clearSearchHistory() {
        searchHistoryDao?.clearSearchHistory()
    }

    val allBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao?.getAllBookmarks() ?: kotlinx.coroutines.flow.flowOf(emptyList())

    fun getBookmarksForChapter(chapterId: String): Flow<List<BookmarkEntity>> {
        return bookmarkDao?.getBookmarksForChapter(chapterId) ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    suspend fun toggleBookmark(
        mangaUrl: String,
        mangaTitle: String,
        mangaCoverUrl: String,
        chapterId: String,
        chapterTitle: String,
        pageIndex: Int,
        pageUrl: String,
        scrollOffset: Int = 0,
        note: String = ""
    ) {
        val dao = bookmarkDao ?: return
        if (dao.isPageBookmarked(chapterId, pageIndex)) {
            dao.deleteBookmark(chapterId, pageIndex)
        } else {
            val bookmark = BookmarkEntity(
                mangaUrl = mangaUrl,
                mangaTitle = mangaTitle,
                mangaCoverUrl = mangaCoverUrl,
                chapterId = chapterId,
                chapterTitle = chapterTitle,
                pageIndex = pageIndex,
                pageUrl = pageUrl,
                scrollOffset = scrollOffset,
                note = note,
                isAutoBookmark = false
            )
            dao.insertBookmark(bookmark)
        }
    }

    suspend fun saveAutoScrollBookmark(
        mangaUrl: String,
        mangaTitle: String,
        mangaCoverUrl: String,
        chapterId: String,
        chapterTitle: String,
        pageIndex: Int,
        pageUrl: String,
        scrollOffset: Int = 0
    ) {
        val dao = bookmarkDao ?: return
        val existing = dao.getAutoBookmarkForManga(mangaUrl)
        val autoBookmark = BookmarkEntity(
            id = existing?.id ?: 0,
            mangaUrl = mangaUrl,
            mangaTitle = mangaTitle,
            mangaCoverUrl = mangaCoverUrl,
            chapterId = chapterId,
            chapterTitle = chapterTitle,
            pageIndex = pageIndex,
            pageUrl = pageUrl,
            scrollOffset = scrollOffset,
            note = "Posição exata salva automaticamente",
            isAutoBookmark = true,
            timestamp = System.currentTimeMillis()
        )
        dao.insertBookmark(autoBookmark)
    }

    suspend fun getAutoBookmarkForManga(mangaUrl: String): BookmarkEntity? {
        return bookmarkDao?.getAutoBookmarkForManga(mangaUrl)
    }

    suspend fun deleteBookmarkById(id: Long) {
        bookmarkDao?.deleteBookmarkById(id)
    }

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private val sourceRegistry = mutableMapOf<String, MangaSource>()
    @Volatile private var enabledLanguagesCache: Set<String> = ChapterLanguage.ALL_SUPPORTED.toSet()

    init {
        com.example.source.defaultMangaSources(appContext?.cacheDir).forEach(::registerSource)
    }

    fun updateEnabledLanguages(languages: Set<String>) {
        enabledLanguagesCache = ChapterLanguage.sanitizeEnabled(languages)
    }

    fun getEnabledLanguages(): Set<String> = enabledLanguagesCache

    fun sourceMatchesEnabledLanguages(source: MangaSource, enabled: Set<String> = enabledLanguagesCache): Boolean =
        source.supportedLanguages.any { lang ->
            lang == "all" || enabled.any { enabledLang -> ChapterLanguage.matches(lang, enabledLang) }
        }

    fun registerSource(source: MangaSource) {
        sourceRegistry[source.id] = source
    }

    fun clearSources() {
        sourceRegistry.clear()
    }

    fun loadScraperRulesFromJson(json: String): Boolean {
        return try {
            val listType = Types.newParameterizedType(List::class.java, SourceRuleConfig::class.java)
            val adapter = moshi.adapter<List<SourceRuleConfig>>(listType)
            val rulesList = adapter.fromJson(json) ?: emptyList()
            
            for (rule in rulesList) {
                val dynamicSource = DynamicJsoupSource(rule)
                registerSource(dynamicSource)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun getAvailableSources(): List<MangaSource> {
        val enabled = enabledLanguagesCache
        return sourceRegistry.values.filter { !it.isNsfw && sourceMatchesEnabledLanguages(it, enabled) }
    }

    private fun resolveSourcesForQuery(sourceId: String?, language: String): List<MangaSource> {
        if (!sourceId.isNullOrBlank() && sourceId != "all") {
            return listOfNotNull(sourceRegistry[sourceId])
        }
        val available = getAvailableSources()
        if (language.isBlank() || language == "all") return available
        return available.filter { it.supportsLanguage(language) }
    }

    suspend fun getCachedHomeItems(
        sourceId: String?,
        filters: com.example.source.CatalogFilters = com.example.source.CatalogFilters(),
        yearRange: String = "all"
    ): List<MangaModel> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val adultTags = setOf("hentai", "+18", "adulto", "erotico", "erótica", "nsfw", "smut", "doujinshi", "ecchi", "hentai / 18+", "pornographic", "erotica")
        val cachedEntities = if (!sourceId.isNullOrBlank() && sourceId != "all") {
            mangaDao.getCachedMangasBySourceSync(sourceId)
        } else {
            mangaDao.getAllCachedMangasSync()
        }
        cachedEntities.filter { entity ->
            !MangaDexSource.isLegacyStarterRecord(entity.sourceId, entity.coverUrl, entity.originalLanguage, entity.status) &&
                !entity.isNsfw &&
                entity.genres.split(",").none { g -> adultTags.contains(g.trim().lowercase()) }
        }.map { entity ->
            MangaModel(
                url = entity.url,
                id = entity.id,
                title = entity.title,
                coverUrl = entity.coverUrl,
                description = entity.description,
                genres = if (entity.genres.isBlank()) emptyList() else entity.genres.split(",").map { it.trim() }.filter { it.isNotBlank() },
                sourceId = entity.sourceId,
                year = entity.year,
                originalLanguage = entity.originalLanguage,
                status = entity.status,
                isNsfw = entity.isNsfw
            )
        }.filter { manga ->
            (!filters.isActive || filters.matches(manga)) &&
                com.example.ui.viewmodel.matchesYearRange(manga.year, yearRange, manga.description)
        }
    }

    fun getSourceById(id: String): MangaSource? = sourceRegistry[id]

    private suspend fun cacheMangaToDb(mangaList: List<MangaModel>) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (mangaList.isEmpty()) return@withContext
            for (manga in mangaList) {
                val existing = mangaDao.getMangaByUrlSync(manga.url)
                val newDescription = manga.description.ifBlank { existing?.description ?: "" }
                val newGenres = if (manga.genres.isNotEmpty()) manga.genres.joinToString(",") else (existing?.genres ?: "")
                val newIsNsfw = manga.isNsfw || (existing?.isNsfw ?: false)
                val newYear = manga.year ?: existing?.year
                val newOriginalLanguage = manga.originalLanguage.ifBlank { existing?.originalLanguage.orEmpty() }
                val newStatus = manga.status.takeUnless { it.equals("Unknown", true) || it.isBlank() } ?: existing?.status ?: "Unknown"
                if (existing != null &&
                    existing.title == manga.title &&
                    existing.coverUrl == manga.coverUrl &&
                    existing.description == newDescription &&
                    existing.sourceId == manga.sourceId &&
                    existing.genres == newGenres &&
                    existing.isNsfw == newIsNsfw &&
                    existing.year == newYear &&
                    existing.originalLanguage == newOriginalLanguage &&
                    existing.status == newStatus
                ) {
                    continue
                }
                val entity = MangaEntity(
                    url = manga.url,
                    id = manga.id,
                    title = manga.title,
                    coverUrl = manga.coverUrl,
                    description = newDescription,
                    sourceId = manga.sourceId,
                    genres = newGenres,
                    isFavorite = existing?.isFavorite ?: false,
                    isNsfw = newIsNsfw,
                    addedTimestamp = existing?.addedTimestamp ?: System.currentTimeMillis(),
                    year = newYear,
                    originalLanguage = newOriginalLanguage,
                    status = newStatus,
                    isMarkedRead = existing?.isMarkedRead ?: false,
                    markedReadAt = existing?.markedReadAt ?: 0L,
                    isNotInterested = existing?.isNotInterested ?: false,
                    notInterestedAt = existing?.notInterestedAt ?: 0L
                )
                mangaDao.cacheMangaPreservingFavorite(entity)
            }
        }

    suspend fun getCatalogManga(query: String, sourceId: String?, language: String, yearRange: String,
        filters: com.example.source.CatalogFilters = com.example.source.CatalogFilters()): List<MangaModel> =
        loadCatalog(query, sourceId, language, yearRange, filters).items

    suspend fun loadCatalog(query: String, sourceId: String?, language: String, yearRange: String,
        filters: com.example.source.CatalogFilters = com.example.source.CatalogFilters(),
        allowCachedFallback: Boolean = true,
        fastHome: Boolean = false,
        perSourceTimeoutMs: Long = if (fastHome) 8_000L else 0L,
        maxItems: Int? = null): com.example.source.CatalogLoadResult {
        if (!filters.isActive && (yearRange.isBlank() || yearRange == "all")) {
            val items = if (query.isBlank()) getPopularManga(sourceId, language, allowCachedFallback, perSourceTimeoutMs, maxItems)
                else searchManga(query, sourceId, language, allowCachedFallback)
            return com.example.source.CatalogLoadResult(items)
        }
        val sources = resolveSourcesForQuery(sourceId, language)
        val adultTags = setOf("hentai", "+18", "adulto", "erotico", "erótica", "nsfw", "smut", "doujinshi", "ecchi", "hentai / 18+", "pornographic", "erotica")
        fun allowed(manga: MangaModel) = !manga.isNsfw && manga.genres.none { adultTags.contains(it.trim().lowercase()) }
        val responses = kotlinx.coroutines.coroutineScope {
            sources.map { source ->
                async {
                    try {
                        val fetch: suspend () -> List<MangaModel> = {
                            if (filters.isActive && (!fastHome || source.supportsNativeCatalogFiltering)) {
                                if (maxItems != null) {
                                    source.getFilteredCatalogPage(query, language, yearRange, filters, maxItems.coerceIn(1, 100), 0)
                                } else {
                                    source.getFilteredCatalog(query, language, yearRange, filters)
                                }
                            } else {
                                if (maxItems != null && query.isBlank() && (yearRange.isBlank() || yearRange == "all")) {
                                    source.getPopularMangaPage(language, maxItems.coerceIn(1, 100), 0)
                                } else {
                                    source.getCatalogManga(query, language, yearRange)
                                }
                            }
                        }
                        val items = if (perSourceTimeoutMs > 0L) {
                            kotlinx.coroutines.withTimeout(perSourceTimeoutMs) { fetch() }
                        } else {
                            fetch()
                        }
                        Result.success(items)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        if (cancelled is kotlinx.coroutines.TimeoutCancellationException) {
                            Result.failure<List<MangaModel>>(cancelled)
                        } else {
                            throw cancelled
                        }
                    } catch (error: Exception) { Result.failure<List<MangaModel>>(error) }
                }
            }.awaitAll()
        }
        val failedSources = sources.zip(responses).filter { it.second.isFailure }.map { it.first }
        val partial = responses.flatMap { response -> response.getOrNull()
            ?: (response.exceptionOrNull() as? com.example.source.SourceCatalogPartialException)?.items.orEmpty() }
            .filter(::allowed)
        cacheMangaToDb(partial)
        val cached = (if (allowCachedFallback) failedSources.flatMap { source -> mangaDao.getCachedMangasBySourceSync(source.id) } else emptyList())
            .filter { entity -> !MangaDexSource.isLegacyStarterRecord(entity.sourceId, entity.coverUrl, entity.originalLanguage, entity.status) &&
                (query.isBlank() || entity.title.contains(query.trim(), ignoreCase = true)) }
            .map { entity ->
                MangaModel(url = entity.url, id = entity.id, title = entity.title, coverUrl = entity.coverUrl,
                    description = entity.description, genres = entity.genres.split(',').map { it.trim() }.filter { it.isNotBlank() },
                    sourceId = entity.sourceId, year = entity.year, originalLanguage = entity.originalLanguage, status = entity.status,
                    isNsfw = entity.isNsfw)
            }.filter(::allowed)
        val items = (partial + cached).distinctBy { it.sourceId to it.url }
        val failures = sources.zip(responses).filter { it.second.isFailure }
        failures.forEach { (source, response) ->
            android.util.Log.w("BrowseSearch", "Catalog failure: source=${source.id} language=$language year=$yearRange",
                response.exceptionOrNull())
        }
        val warning = failures.takeIf { it.isNotEmpty() }?.joinToString(
            prefix = "Consulta incompleta: ", separator = "; ", postfix = ". Toque para tentar novamente."
        ) { (source, response) ->
            "${source.name}: ${com.example.source.catalogFailureDescription(response.exceptionOrNull()!!)}" +
                if (source.id == "mangadex") "\nTransporte: HTTPS / negociação automática; recuperação nativa em falhas de transporte" else ""
        }
        val verificationUrl = failures.firstNotNullOfOrNull { (_, response) ->
            generateSequence(response.exceptionOrNull()) { it.cause }
                .filterIsInstance<com.example.source.SourceVerificationRequiredException>()
                .firstOrNull()?.verificationUrl
        }
        return com.example.source.CatalogLoadResult(items, warning, verificationUrl)
    }

    suspend fun loadCatalogUpTo(
        query: String,
        sourceId: String?,
        language: String,
        yearRange: String,
        filters: com.example.source.CatalogFilters = com.example.source.CatalogFilters(),
        targetLimit: Int,
        allowCachedFallback: Boolean = true
    ): com.example.source.CatalogLoadResult {
        val cappedLimit = targetLimit.coerceIn(1, com.example.home.HOME_CAROUSEL_MAX_LIMIT)
        if (cappedLimit <= 50) {
            return loadCatalog(query, sourceId, language, yearRange, filters, allowCachedFallback)
        }
        val sources = resolveSourcesForQuery(sourceId, language)
        val adultTags = setOf("hentai", "+18", "adulto", "erotico", "erótica", "nsfw", "smut", "doujinshi", "ecchi", "hentai / 18+", "pornographic", "erotica")
        fun allowed(manga: MangaModel) = !manga.isNsfw && manga.genres.none { adultTags.contains(it.trim().lowercase()) }
        val perSourceTarget = cappedLimit
        val responses = kotlinx.coroutines.coroutineScope {
            sources.map { source ->
                async {
                    try {
                        val collected = mutableListOf<MangaModel>()
                        val seen = mutableSetOf<String>()
                        var offset = 0
                        val pageSize = 100
                        while (collected.size < perSourceTarget && offset < com.example.home.HOME_CAROUSEL_MAX_LIMIT) {
                            val page = if (filters.isActive || (yearRange.isNotBlank() && yearRange != "all")) {
                                source.getFilteredCatalogPage(query, language, yearRange, filters, pageSize, offset)
                            } else {
                                source.getPopularMangaPage(language, pageSize, offset)
                            }
                            if (page.isEmpty()) break
                            val fresh = page.filter { seen.add("${it.sourceId}|${it.url}") }
                            collected += fresh
                            if (page.size < pageSize || fresh.isEmpty()) break
                            offset += page.size
                            kotlinx.coroutines.delay(200)
                        }
                        Result.success(collected.take(perSourceTarget))
                    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (error: Exception) { Result.failure<List<MangaModel>>(error) }
                }
            }.awaitAll()
        }
        val failedSources = sources.zip(responses).filter { it.second.isFailure }.map { it.first }
        val partial = responses.flatMap { response ->
            response.getOrNull()
                ?: (response.exceptionOrNull() as? com.example.source.SourceCatalogPartialException)?.items.orEmpty()
        }.filter(::allowed)
        cacheMangaToDb(partial)
        val cached = (if (allowCachedFallback && partial.isEmpty()) failedSources.flatMap { source -> mangaDao.getCachedMangasBySourceSync(source.id) } else emptyList())
            .filter { entity -> !MangaDexSource.isLegacyStarterRecord(entity.sourceId, entity.coverUrl, entity.originalLanguage, entity.status) &&
                (query.isBlank() || entity.title.contains(query.trim(), ignoreCase = true)) }
            .map { entity ->
                MangaModel(url = entity.url, id = entity.id, title = entity.title, coverUrl = entity.coverUrl,
                    description = entity.description, genres = entity.genres.split(',').map { it.trim() }.filter { it.isNotBlank() },
                    sourceId = entity.sourceId, year = entity.year, originalLanguage = entity.originalLanguage, status = entity.status,
                    isNsfw = entity.isNsfw)
            }.filter(::allowed)
        val items = (partial + cached).distinctBy { it.sourceId to it.url }
        val warning = failedSources.takeIf { it.isNotEmpty() && items.isEmpty() }?.let { "Não foi possível atualizar todas as seções." }
        return com.example.source.CatalogLoadResult(items, warning)
    }

    suspend fun loadCatalogPage(
        query: String,
        sourceId: String?,
        language: String,
        yearRange: String,
        filters: com.example.source.CatalogFilters = com.example.source.CatalogFilters(),
        limit: Int,
        offset: Int,
        allowCachedFallback: Boolean = false,
        perSourceTimeoutMs: Long = 0L
    ): com.example.source.CatalogLoadResult {
        val sources = resolveSourcesForQuery(sourceId, language)
        val adultTags = setOf("hentai", "+18", "adulto", "erotico", "erótica", "nsfw", "smut", "doujinshi", "ecchi", "hentai / 18+", "pornographic", "erotica")
        fun allowed(manga: MangaModel) = !manga.isNsfw && manga.genres.none { adultTags.contains(it.trim().lowercase()) }
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val responses = kotlinx.coroutines.coroutineScope {
            sources.map { source ->
                async {
                    try {
                        val fetch: suspend () -> List<MangaModel> = {
                            if (filters.isActive || (yearRange.isNotBlank() && yearRange != "all")) {
                                source.getFilteredCatalogPage(query, language, yearRange, filters, safeLimit, safeOffset)
                            } else {
                                source.getPopularMangaPage(language, safeLimit, safeOffset)
                            }
                        }
                        val items = if (perSourceTimeoutMs > 0L) {
                            kotlinx.coroutines.withTimeout(perSourceTimeoutMs) { fetch() }
                        } else {
                            fetch()
                        }
                        Result.success(items)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        if (cancelled is kotlinx.coroutines.TimeoutCancellationException) {
                            Result.failure<List<MangaModel>>(cancelled)
                        } else {
                            throw cancelled
                        }
                    } catch (error: Exception) {
                        Result.failure<List<MangaModel>>(error)
                    }
                }
            }.awaitAll()
        }
        val items = responses.flatMap { it.getOrNull().orEmpty() }
            .filter(::allowed)
            .distinctBy { it.sourceId to it.url }
        cacheMangaToDb(items)
        val failed = sources.zip(responses).filter { it.second.isFailure }
        val warning = failed.takeIf { it.isNotEmpty() && items.isEmpty() }?.joinToString("; ") { (src, res) ->
            "${src.name}: ${com.example.source.catalogFailureDescription(res.exceptionOrNull()!!).lineSequence().first()}"
        }
        return com.example.source.CatalogLoadResult(items, warning)
    }

    suspend fun getPopularManga(
        sourceId: String?,
        language: String = "pt-br",
        allowCachedFallback: Boolean = true,
        perSourceTimeoutMs: Long = 0L,
        maxItems: Int? = null
    ): List<MangaModel> {
        val sourcesToFetch = resolveSourcesForQuery(sourceId, language)

        val adultTags = setOf("hentai", "+18", "adulto", "erotico", "erótica", "nsfw", "smut", "doujinshi", "ecchi", "hentai / 18+", "pornographic", "erotica")

        val responses = kotlinx.coroutines.coroutineScope {
            sourcesToFetch.map { src ->
                async {
                    try {
                        val fetch: suspend () -> List<MangaModel> = {
                            if (maxItems != null) {
                                src.getPopularMangaPage(language, maxItems.coerceIn(1, 100), 0)
                            } else {
                                src.getPopularManga(language)
                            }
                        }
                        val list = if (perSourceTimeoutMs > 0L) {
                            kotlinx.coroutines.withTimeout(perSourceTimeoutMs) { fetch() }
                        } else {
                            fetch()
                        }
                        Result.success(list.filter { manga ->
                            !manga.isNsfw && manga.genres.none { g -> adultTags.contains(g.trim().lowercase()) }
                        })
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        if (cancelled is kotlinx.coroutines.TimeoutCancellationException) {
                            Result.failure<List<MangaModel>>(cancelled)
                        } else {
                            throw cancelled
                        }
                    } catch (error: Exception) { Result.failure<List<MangaModel>>(error) }
                }
            }.awaitAll()
        }
        val results = responses.mapNotNull { it.getOrNull() }.flatten()
        cacheMangaToDb(results)

        if (results.isEmpty()) {
            if (!allowCachedFallback) {
                responses.firstOrNull { it.isFailure }?.exceptionOrNull()?.let { throw it }
                return emptyList()
            }
            val cachedEntities = if (!sourceId.isNullOrEmpty() && sourceId != "all") {
                mangaDao.getCachedMangasBySourceSync(sourceId)
            } else {
                mangaDao.getAllCachedMangasSync()
            }
            val filteredCached = cachedEntities.filter { entity ->
                if (MangaDexSource.isLegacyStarterRecord(entity.sourceId, entity.coverUrl, entity.originalLanguage, entity.status)) return@filter false
                if (entity.isNsfw || entity.genres.split(",").any { g -> adultTags.contains(g.trim().lowercase()) }) return@filter false
                true
            }
            if (filteredCached.isEmpty() && responses.any { it.isFailure }) {
                throw java.io.IOException("Não foi possível consultar o catálogo da fonte. Verifique a conexão e tente novamente.",
                    responses.first { it.isFailure }.exceptionOrNull())
            }
            return filteredCached.map { entity ->
                MangaModel(
                    url = entity.url,
                    id = entity.id,
                    title = entity.title,
                    coverUrl = entity.coverUrl,
                    description = entity.description,
                    sourceId = entity.sourceId,
                    year = entity.year,
                    status = entity.status,
                    originalLanguage = entity.originalLanguage,
                    genres = if (entity.genres.isBlank()) emptyList() else entity.genres.split(","),
                    isNsfw = entity.isNsfw
                )
            }
        }

        return results
    }

    suspend fun searchManga(
        query: String,
        sourceId: String?,
        language: String = "pt-br",
        allowCachedFallback: Boolean = true
    ): List<MangaModel> {
        val sourcesToFetch = if (!sourceId.isNullOrEmpty() && sourceId != "all") {
            listOfNotNull(sourceRegistry[sourceId])
        } else {
            getAvailableSources()
        }

        val adultTags = setOf("hentai", "+18", "adulto", "erotico", "erótica", "nsfw", "smut", "doujinshi", "ecchi", "hentai / 18+", "pornographic", "erotica")

        val perSourceTimeoutMs = 15_000L
        val trimmedQuery = query.trim()
        val (responses, aliasGroups) = kotlinx.coroutines.coroutineScope {
            val aliasesDeferred = async {
                if (trimmedQuery.length >= 3) aliasResolver.resolve(trimmedQuery) else emptyList()
            }
            val searchDeferreds = sourcesToFetch.map { src ->
                async {
                    src to try {
                        val list = kotlinx.coroutines.withTimeout(perSourceTimeoutMs) {
                            src.searchManga(query, language)
                        }
                        val filtered = list.filter { manga ->
                            !manga.isNsfw && manga.genres.none { g -> adultTags.contains(g.trim().lowercase()) }
                        }
                        Result.success(filtered)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        // Treat coroutine timeout as a per-source failure, but propagate caller cancellation.
                        if (cancelled is kotlinx.coroutines.TimeoutCancellationException) {
                            Result.failure<List<MangaModel>>(cancelled)
                        } else {
                            throw cancelled
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Result.failure<List<MangaModel>>(e)
                    }
                }
            }
            searchDeferreds.awaitAll() to aliasesDeferred.await()
        }

        val altQueries = aliasGroups
            .flatMap { it.searchCandidates(trimmedQuery, limit = 2) }
            .distinct()
            .take(2)
        val primaryQueryGroup = com.example.source.ResolvedTitleGroup(listOf(trimmedQuery))

        val finalResponses = if (altQueries.isNotEmpty()) {
            kotlinx.coroutines.coroutineScope {
                responses.map { (src, initialResult) ->
                    async {
                        val initialItems = initialResult.getOrNull().orEmpty()
                        val hasStrongMatch = initialItems.any { item ->
                            primaryQueryGroup.matches(item.title, item.alternativeTitles) ||
                                aliasGroups.any { it.matches(item.title, item.alternativeTitles) }
                        }
                        if (hasStrongMatch || initialResult.isFailure || !src.supportsLanguage(language)) {
                            initialResult
                        } else {
                            val extra = mutableListOf<MangaModel>()
                            for (altQuery in altQueries) {
                                val altList = runCatching {
                                    kotlinx.coroutines.withTimeout(8_000L) {
                                        src.searchManga(altQuery, language)
                                    }
                                }.getOrNull().orEmpty()
                                val filteredAlt = altList.filter { manga ->
                                    !manga.isNsfw && manga.genres.none { g -> adultTags.contains(g.trim().lowercase()) }
                                }
                                extra += filteredAlt
                                if (filteredAlt.any { item ->
                                        aliasGroups.any { it.matches(item.title, item.alternativeTitles) }
                                    }
                                ) {
                                    break
                                }
                            }
                            if (extra.isNotEmpty()) {
                                Result.success((extra + initialItems).distinctBy { it.sourceId to it.url })
                            } else {
                                initialResult
                            }
                        }
                    }
                }.awaitAll()
            }
        } else {
            responses.map { it.second }
        }

        // Cache merged results and enrich matching works with resolved aliases so cross-source grouping links them.
        val enrichedAll = finalResponses
            .mapNotNull { it.getOrNull() }
            .flatten()
            .distinctBy { it.sourceId to it.url }
            .map { manga ->
                val matchingGroup = aliasGroups.firstOrNull { it.matches(manga.title, manga.alternativeTitles) }
                if (matchingGroup != null) {
                    manga.copy(alternativeTitles = (manga.alternativeTitles + matchingGroup.aliases).distinct())
                } else {
                    manga
                }
            }
        if (enrichedAll.isNotEmpty()) {
            cacheMangaToDb(enrichedAll)
        }

        val lastFailure = finalResponses.lastOrNull { it.isFailure }?.exceptionOrNull()
        val queryLower = trimmedQuery.lowercase(Locale.getDefault())
        val results = enrichedAll.sortedBy { manga ->
            val titleLower = manga.title.trim().lowercase(Locale.getDefault())
            val matchesAlias = aliasGroups.any { it.matches(manga.title, manga.alternativeTitles) }
            when {
                titleLower == queryLower -> 0
                titleLower.startsWith(queryLower) -> 1
                titleLower.contains(queryLower) -> 2
                matchesAlias -> 2
                else -> 3
            }
        }

        if (results.isEmpty() && query.isNotBlank()) {
            if (!allowCachedFallback) {
                lastFailure?.let { throw it }
                return emptyList()
            }
            val cachedEntities = if (!sourceId.isNullOrEmpty() && sourceId != "all") {
                mangaDao.getCachedMangasBySourceSync(sourceId)
            } else {
                mangaDao.getAllCachedMangasSync()
            }
            val matched = cachedEntities.filter { entity ->
                if (MangaDexSource.isLegacyStarterRecord(entity.sourceId, entity.coverUrl, entity.originalLanguage, entity.status)) return@filter false
                if (entity.isNsfw || entity.genres.split(",").any { g -> adultTags.contains(g.trim().lowercase()) }) return@filter false
                entity.title.lowercase(Locale.getDefault()).contains(queryLower) ||
                entity.genres.lowercase(Locale.getDefault()).contains(queryLower)
            }
            if (matched.isEmpty() && lastFailure != null) {
                throw java.io.IOException("Não foi possível consultar as fontes de mangá. Verifique sua conexão e tente novamente.", lastFailure)
            }
            return matched.map { entity ->
                MangaModel(
                    url = entity.url,
                    id = entity.id,
                    title = entity.title,
                    coverUrl = entity.coverUrl,
                    description = entity.description,
                    sourceId = entity.sourceId,
                    year = entity.year,
                    status = entity.status,
                    originalLanguage = entity.originalLanguage,
                    genres = if (entity.genres.isBlank()) emptyList() else entity.genres.split(","),
                    isNsfw = entity.isNsfw
                )
            }
        }

        return results
    }

    suspend fun getAuthorSuggestions(manga: MangaModel, language: String, allowAdult: Boolean = false): com.example.source.AuthorSuggestions {
        val source = sourceRegistry[manga.sourceId]?.takeIf { it.supportsAuthorRecommendations } ?: return com.example.source.AuthorSuggestions()
        val detailed = if (manga.author.isBlank() || (manga.sourceId == "mangadex" && manga.authorIds.isEmpty()))
            getMangaDetails(manga.url, manga.sourceId) else manga
        if (!com.example.source.hasKnownAuthor(detailed.author)) return com.example.source.AuthorSuggestions()
        return com.example.source.authorSuggestions(detailed, source.getAuthorManga(detailed, language), allowAdult).copy(mangaUrl = manga.url, sourceId = manga.sourceId)
    }

    suspend fun getMangaDetails(mangaUrl: String, sourceId: String): MangaModel {
        val source = sourceRegistry[sourceId] ?: sourceRegistry.values.first()
        return try {
            val networkManga = source.getMangaDetails(mangaUrl)
            cacheMangaToDb(listOf(networkManga))
            networkManga
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch (e: Exception) {
            val cached = mangaDao.getMangaByUrlSync(mangaUrl)
            if (cached != null) {
                MangaModel(
                    url = cached.url,
                    id = cached.id,
                    title = cached.title,
                    coverUrl = cached.coverUrl,
                    description = cached.description,
                    sourceId = cached.sourceId,
                    year = cached.year,
                    status = cached.status,
                    originalLanguage = cached.originalLanguage,
                    genres = if (cached.genres.isBlank()) emptyList() else cached.genres.split(","),
                    isNsfw = cached.isNsfw
                )
            } else {
                MangaModel(
                    url = mangaUrl,
                    id = mangaUrl.hashCode().toString(),
                    title = "Manga",
                    coverUrl = "https://picsum.photos/300/450",
                    description = "Erro ao carregar detalhes.",
                    sourceId = sourceId
                )
            }
        }
    }

    suspend fun getAggregatedChapters(
        mangaTitle: String,
        mangaUrl: String,
        primarySourceId: String,
        language: String = "pt-br"
    ): List<ChapterModel> = kotlinx.coroutines.coroutineScope {
        val primarySource = sourceRegistry[primarySourceId] ?: sourceRegistry.values.first()
        var primaryFailure: Exception? = null
        val primaryChapters = try {
            getChapters(mangaUrl, primarySource.id, language)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            primaryFailure = e
            emptyList()
        }

        val normLang = ChapterLanguage.normalize(language)
        val enabledLangs = enabledLanguagesCache
        val chapterMap = LinkedHashMap<Pair<Float, String>, ChapterModel>()
        fun allowedChapter(chapter: ChapterModel): Boolean =
            if (normLang == "all") {
                enabledLangs.size == ChapterLanguage.ALL_SUPPORTED.size ||
                    enabledLangs.any { ChapterLanguage.matches(chapter.language, it) }
            } else {
                ChapterLanguage.matches(chapter.language, language)
            }
        fun addChapters(chapters: List<ChapterModel>) {
            chapters.filter(::allowedChapter).forEach { chapter ->
                if (chapter.chapterNumber >= 0f) {
                    if (normLang == "pt-br" || normLang.isEmpty()) {
                        val key = chapter.chapterNumber to "pt"
                        val existing = chapterMap[key]
                        val incomingIsBr = ChapterLanguage.normalize(chapter.language) == "pt-br"
                        val existingIsBr = existing != null && ChapterLanguage.normalize(existing.language) == "pt-br"
                        val replacesUnavailable = existing != null && existing.isUnavailable && !chapter.isUnavailable
                        if (existing == null || replacesUnavailable ||
                            (!chapter.isUnavailable && incomingIsBr && !existingIsBr)
                        ) {
                            chapterMap[key] = chapter
                        }
                    } else {
                        val key = chapter.chapterNumber to ChapterLanguage.normalize(chapter.language)
                        val existing = chapterMap[key]
                        if (existing == null || (existing.isUnavailable && !chapter.isUnavailable)) {
                            chapterMap[key] = chapter
                        }
                    }
                }
            }
        }
        addChapters(primaryChapters)

        // Cross-reference with other sources concurrently to fill missing chapter gaps
        val secondarySources = if (primarySource.canAggregateChapters) {
            sourceRegistry.values.filter { it.id != primarySourceId && it.canAggregateChapters && sourceMatchesEnabledLanguages(it, enabledLangs) }
        } else emptyList()
        val deferredList = secondarySources.map { src ->
            async {
                try {
                    suspend fun fetchFromSource(targetLang: String): List<ChapterModel> {
                        return if (mangaUrl.contains(src.id, ignoreCase = true)) {
                            src.getChapters(mangaUrl, targetLang)
                        } else if (mangaTitle.isNotBlank()) {
                            val searchResults = src.searchManga(mangaTitle, targetLang)
                            val match = searchResults.firstOrNull {
                                it.title.trim().equals(mangaTitle.trim(), ignoreCase = true)
                            }
                            if (match != null) src.getChapters(match.url, targetLang) else emptyList()
                        } else {
                            emptyList()
                        }
                    }

                    fetchFromSource(language)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        deferredList.forEach { addChapters(it.await()) }
        val mergedList = chapterMap.values.sortedByDescending { it.chapterNumber }

        if (mergedList.isNotEmpty() && chapterDao != null) {
            val entities = mergedList.mapIndexed { index, ch ->
                ChapterEntity(
                    id = ch.id,
                    mangaUrl = mangaUrl,
                    title = ch.title,
                    chapterUrl = ch.chapterUrl,
                    chapterNumber = if (ch.chapterNumber > 0) ch.chapterNumber else (index + 1).toFloat(),
                    dateUpload = ch.dateUpload,
                    language = ch.language,
                    isUnavailable = ch.isUnavailable
                )
            }
            chapterDao.insertChapters(entities)
        }

        if (mergedList.isEmpty() && primaryFailure != null) throw primaryFailure
        mergedList
    }

    suspend fun getChapters(
        mangaUrl: String,
        sourceId: String,
        language: String = "pt-br"
    ): List<ChapterModel> {
        val source = sourceRegistry[sourceId] ?: sourceRegistry.values.first()
        return try {
            val networkChapters = source.getChapters(mangaUrl, language).filter { ChapterLanguage.matches(it.language, language) }
            if (networkChapters.isNotEmpty() && chapterDao != null) {
                val entities = networkChapters.mapIndexed { index, ch ->
                    ChapterEntity(
                        id = ch.id,
                        mangaUrl = mangaUrl,
                        title = ch.title,
                        chapterUrl = ch.chapterUrl,
                        chapterNumber = if (ch.chapterNumber > 0) ch.chapterNumber else (index + 1).toFloat(),
                        dateUpload = ch.dateUpload,
                        language = ch.language,
                        isUnavailable = ch.isUnavailable
                    )
                }
                chapterDao.insertChapters(entities)
            }
            networkChapters
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            android.util.Log.w("MangaChapters", "Fallback para cache ao carregar capítulos de $sourceId ($language)", e)
            val cached = chapterDao?.getChaptersForMangaSync(mangaUrl).orEmpty()
                .filter { ChapterLanguage.matches(it.language, language) }
            if (cached.isEmpty()) throw e
            cached.map { entity ->
                ChapterModel(
                    id = entity.id,
                    title = entity.title,
                    chapterUrl = entity.chapterUrl,
                    chapterNumber = entity.chapterNumber,
                    dateUpload = entity.dateUpload,
                    language = entity.language,
                    isUnavailable = entity.isUnavailable
                )
            }
        }
    }

    suspend fun getPages(chapterUrl: String, chapterId: String, sourceId: String): List<String> {
        // First check if downloaded locally
        val localPages = downloadManager.getDownloadedPages(chapterId)
        if (localPages.isNotEmpty()) {
            return localPages
        }

        // Check if chapter exists in Room to retrieve real chapterUrl if empty
        val resolvedChapterUrl = if (chapterUrl.isBlank()) {
            chapterDao?.getChapterByIdSync(chapterId)?.chapterUrl ?: chapterId
        } else {
            chapterUrl
        }

        val resolvedSourceId = detectSourceIdFromUrl(resolvedChapterUrl) ?: sourceId.ifBlank { "mangadex" }
        val source = sourceRegistry[resolvedSourceId]
            ?: throw java.io.IOException("A fonte $resolvedSourceId não está disponível.")
        return source.getPages(resolvedChapterUrl)
    }

    suspend fun getMangaByUrlSync(url: String): MangaEntity? = mangaDao.getMangaByUrlSync(url)

    suspend fun getChaptersForMangaSync(mangaUrl: String): List<ChapterEntity> = chapterDao?.getChaptersForMangaSync(mangaUrl) ?: emptyList()

    suspend fun getChapterByIdSync(chapterId: String): ChapterEntity? = chapterDao?.getChapterByIdSync(chapterId)

    fun detectSourceIdFromUrl(url: String): String? {
        val host = runCatching { java.net.URI(url).host }.getOrNull()
        if (host != null) sourceRegistry.values.firstOrNull {
            runCatching { java.net.URI(it.baseUrl).host.equals(host, ignoreCase = true) }.getOrDefault(false)
        }?.let { return it.id }
        return when {
            url.contains("tsundoku", ignoreCase = true) -> "tsundoku"
            url.contains("lermanga", ignoreCase = true) -> "ler_manga"
            url.contains("manga-easy", ignoreCase = true) -> "manga_easy"
            url.contains("scansraw", ignoreCase = true) -> "scans_raw"
            url.contains("consumet", ignoreCase = true) -> "consumet"
            url.contains("mangadex", ignoreCase = true) -> "mangadex"
            url.contains("mangadash", ignoreCase = true) -> "mangadash"
            url.contains("mangaflix", ignoreCase = true) -> "mangaflix"
            url.contains("atsu.moe", ignoreCase = true) -> "atsumaru"
            url.contains("geasscomics", ignoreCase = true) -> "geasscomics"
            else -> null
        }
    }

    // Downloads
    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.getAllDownloads()
    val completedDownloads: Flow<List<DownloadEntity>> = downloadDao.getCompletedDownloads()

    suspend fun downloadChapter(manga: MangaModel, chapter: ChapterModel) {
        val pages = getPages(chapter.chapterUrl, chapter.id, manga.sourceId)
        if (pages.isNotEmpty()) {
            downloadManager.downloadChapter(manga, chapter, pages)
        }
    }

    suspend fun deleteDownload(chapterId: String) {
        downloadManager.deleteDownload(chapterId)
    }

    // Room Database Favorites
    val favorites: Flow<List<MangaEntity>> = mangaDao.getFavoriteMangas()

    fun isFavorite(url: String): Flow<Boolean> {
        return mangaDao.getMangaByUrl(url).map { entity ->
            entity?.isFavorite == true
        }
    }

    suspend fun toggleFavorite(manga: MangaModel) {
        val existing = mangaDao.getMangaByUrlSync(manga.url)
        val entity = MangaEntity(
            url = manga.url,
            id = manga.id,
            title = manga.title,
            coverUrl = manga.coverUrl,
            description = manga.description,
            sourceId = manga.sourceId,
            genres = manga.genres.joinToString(","),
            isFavorite = true,
            status = manga.status.takeUnless { it.isBlank() || it.equals("Unknown", true) } ?: existing?.status ?: "Unknown",
            originalLanguage = manga.originalLanguage.ifBlank { existing?.originalLanguage.orEmpty() },
            year = manga.year ?: existing?.year,
            isNsfw = manga.isNsfw,
            isMarkedRead = existing?.isMarkedRead ?: false,
            markedReadAt = existing?.markedReadAt ?: 0L,
            isNotInterested = existing?.isNotInterested ?: false,
            notInterestedAt = existing?.notInterestedAt ?: 0L
        )
        mangaDao.insertManga(entity)
        appContext?.let { com.example.data.updates.FavoriteUpdateWork.onOpen(it) }
    }

    suspend fun removeFavorite(url: String) {
        mangaDao.updateFavoriteStatus(url, false)
        appContext?.let {
            com.example.data.updates.FavoriteUpdatesStore(it).clear(url, remove = true)
            com.example.data.updates.FavoriteUpdateNotifications.dismiss(it, url)
        }
    }

    val markedReadMangas: Flow<List<MangaEntity>> = mangaDao.getMarkedReadMangas()

    fun isMarkedRead(url: String): Flow<Boolean> =
        mangaDao.getMangaByUrl(url).map { it?.isMarkedRead == true }

    suspend fun markMangaRead(manga: MangaModel) {
        val now = System.currentTimeMillis()
        val existing = mangaDao.getMangaByUrlSync(manga.url)
        if (existing != null) {
            mangaDao.updateMarkedReadStatus(manga.url, true, now)
        } else {
            val entity = MangaEntity(
                url = manga.url,
                id = manga.id,
                title = manga.title,
                coverUrl = manga.coverUrl,
                description = manga.description,
                sourceId = manga.sourceId,
                genres = manga.genres.joinToString(","),
                isFavorite = false,
                status = manga.status.ifBlank { "Unknown" },
                originalLanguage = manga.originalLanguage,
                year = manga.year,
                isNsfw = manga.isNsfw,
                addedTimestamp = now,
                isMarkedRead = true,
                markedReadAt = now
            )
            mangaDao.insertManga(entity)
        }
    }

    suspend fun unmarkMangaRead(url: String) {
        mangaDao.updateMarkedReadStatus(url, false, 0L)
    }

    val notInterestedMangas: Flow<List<MangaEntity>> = mangaDao.getNotInterestedMangas()

    fun isNotInterested(url: String): Flow<Boolean> =
        mangaDao.getMangaByUrl(url).map { it?.isNotInterested == true }

    suspend fun markMangaNotInterested(manga: MangaModel) {
        val now = System.currentTimeMillis()
        val existing = mangaDao.getMangaByUrlSync(manga.url)
        if (existing != null) {
            mangaDao.updateNotInterestedStatus(manga.url, true, now)
        } else {
            val entity = MangaEntity(
                url = manga.url,
                id = manga.id,
                title = manga.title,
                coverUrl = manga.coverUrl,
                description = manga.description,
                sourceId = manga.sourceId,
                genres = manga.genres.joinToString(","),
                isFavorite = false,
                status = manga.status.ifBlank { "Unknown" },
                originalLanguage = manga.originalLanguage,
                year = manga.year,
                isNsfw = manga.isNsfw,
                addedTimestamp = now,
                isNotInterested = true,
                notInterestedAt = now
            )
            mangaDao.insertManga(entity)
        }
    }

    suspend fun unmarkMangaNotInterested(url: String) {
        mangaDao.updateNotInterestedStatus(url, false, 0L)
    }

    fun getReadChapterIds(mangaUrl: String, sourceId: String): Flow<List<String>> =
        progressDao.getReadChapterIds(mangaUrl, sourceId)

    suspend fun markChapterRead(mangaUrl: String, sourceId: String, chapterId: String) {
        progressDao.markChapterRead(com.example.data.local.ReadChapterEntity(mangaUrl, sourceId, chapterId))
    }

    suspend fun markChapterUnread(mangaUrl: String, sourceId: String, chapterId: String) {
        progressDao.markChapterUnread(mangaUrl, sourceId, chapterId)
    }

    // Room Reading Progress
    val readingProgress: Flow<List<ProgressEntity>> = progressDao.getAllProgress()

    val continueReadingManga: Flow<List<MangaModel>> = mangaDao.getContinueReadingMangas().map { mangas ->
        mangas.map { it.toDomainModel() }
    }

    fun getProgressForManga(mangaUrl: String): Flow<ProgressEntity?> {
        return progressDao.getProgressForManga(mangaUrl)
    }

    suspend fun saveReadingProgress(
        mangaUrl: String,
        chapterId: String,
        chapterTitle: String,
        chapterUrl: String,
        lastPageRead: Int,
        totalPages: Int,
        scrollOffset: Int = 0
    ) {
        val progress = ProgressEntity(
            mangaUrl = mangaUrl,
            chapterId = chapterId,
            chapterTitle = chapterTitle,
            chapterUrl = chapterUrl,
            lastPageRead = lastPageRead,
            totalPages = totalPages,
            scrollOffset = scrollOffset,
            timestamp = System.currentTimeMillis()
        )
        progressDao.saveProgress(progress)

        // Ensure chapter record exists with the real chapterUrl in Room
        val existingChapter = chapterDao?.getChapterByIdSync(chapterId)
        if (existingChapter == null && chapterUrl.isNotBlank()) {
            chapterDao?.insertChapter(
                ChapterEntity(
                    id = chapterId,
                    mangaUrl = mangaUrl,
                    title = chapterTitle,
                    chapterUrl = chapterUrl,
                    isRead = true,
                    lastPageRead = lastPageRead,
                    totalPages = totalPages
                )
            )
        } else if (existingChapter != null) {
            chapterDao?.updateChapterReadStatus(chapterId, true, lastPageRead, totalPages)
        }
    }

    suspend fun deleteProgress(mangaUrl: String) {
        progressDao.deleteProgress(mangaUrl)
    }

    // Reading Sessions & Statistics
}
