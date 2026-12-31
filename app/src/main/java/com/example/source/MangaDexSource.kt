package com.example.source

import com.example.data.local.Chapter
import com.example.data.local.ChapterEntity
import com.example.data.local.Manga
import com.example.data.local.MangaEntity
import com.example.data.mapping.MangaDexMapper
import com.example.data.mapping.toChapter
import com.example.data.mapping.toChapterModel
import com.example.data.mapping.toManga
import com.example.data.mapping.toMangaModel
import com.example.data.network.MangaDexApiService
import com.example.data.network.RetrofitClient
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Concrete implementation of [MangaSource] communicating with the MangaDex REST API v5
 * using Retrofit and converting responses via [MangaDexMapper] into standard Room database
 * entities ([MangaEntity], [ChapterEntity]) and domain models ([MangaModel], [ChapterModel]).
 */
class MangaDexSource(
    private val apiService: MangaDexApiService = RetrofitClient.mangaDexApiService,
    private val mapper: MangaDexMapper = MangaDexMapper,
    private val catalogApi: com.example.data.network.MangaDexCatalogFilterApi =
        RetrofitClient.mangaDexRetrofit.create(com.example.data.network.MangaDexCatalogFilterApi::class.java)
) : MangaSource {

    override val supportsAuthorRecommendations = true
    override val supportsNativeCatalogFiltering = true
    override val id: String = "mangadex"
    override val name: String = "MangaDex (API Oficial)"
    override val baseUrl: String = "https://api.mangadex.org"
    override val isNsfw: Boolean = false
    override val lang: String = "pt-BR"
    override val supportedLanguages = setOf("all")

    // =========================================================================
    // MangaSource Contract Implementations
    // =========================================================================

    override suspend fun getPopularManga(): List<MangaModel> = getPopularManga("pt-br")

    override suspend fun getPopularManga(language: String): List<MangaModel> = getPopularMangaPage(language, limit = 50, offset = 0)

    private fun catalogLanguages(language: String): List<String>? =
        if (language.isBlank() || language.equals("all", ignoreCase = true)) null
        else ChapterLanguage.requested(language)?.toList()

    override suspend fun getPopularMangaPage(language: String, limit: Int, offset: Int): List<MangaModel> = withContext(Dispatchers.IO) {
        val targetLanguages = catalogLanguages(language)

        val response = mangaDexCatalogRequest {
            apiService.getMangaList(
                limit = limit.coerceIn(1, 100), offset = offset.coerceAtLeast(0), translatedLanguages = targetLanguages,
                orderFollowedCount = "desc", includes = listOf("cover_art", "author")
            )
        }
        val items = response.data.orEmpty().map { it.toMangaModel(baseUrl, id) }
        val langKey = ChapterLanguage.normalize(language)
        if (langKey in setOf("pt-br", "pt-pt", "es", "en", "it")) {
            items.filterNot { isKnownEmptyFeed(it.id, langKey) }
        } else {
            items
        }
    }

    override val filterSupportNote = "MangaDex fornece gêneros, temas, formatos, público editorial, origem e publicação. A classificação depende das etiquetas de cada obra."

    override suspend fun getFilteredCatalog(query: String, language: String, yearRange: String, filters: CatalogFilters): List<MangaModel> =
        getFilteredCatalogPage(query, language, yearRange, filters, limit = 100, offset = 0)

    override suspend fun getFilteredCatalogPage(
        query: String,
        language: String,
        yearRange: String,
        filters: CatalogFilters,
        limit: Int,
        offset: Int
    ): List<MangaModel> = withContext(Dispatchers.IO) {
        val bounds = yearRange.split("-").mapNotNull { it.toIntOrNull() }
        val historic = bounds.size == 2 && bounds[0] <= 1900 && bounds[1] <= 1950
        if (!filters.isActive && !historic) {
            return@withContext if (offset == 0) getCatalogManga(query, language, yearRange)
            else if (query.isBlank() && (bounds.size != 2 || bounds[0] > bounds[1])) getPopularMangaPage(language, limit, offset)
            else emptyList()
        }
        val wanted = (filters.included - filters.excluded).mapNotNull(CatalogTaxonomy.byId::get)
        val excluded = filters.excluded.mapNotNull(CatalogTaxonomy.byId::get)
        // AND across native API fields is safe for ALL. For ANY across different native fields,
        // fetch a superset and apply the complete expression locally to avoid false negatives.
        val family: (CatalogFilterOption) -> String = { if (it.mangaDexTagId != null) "tag" else it.group.name }
        val pushIncludes = filters.includeMode == IncludeMode.ALL || wanted.map(family).distinct().size <= 1
        val included = if (pushIncludes) wanted else emptyList()
        fun groupValues(group: FilterGroup) = included.filter { it.group == group }.map { it.id.substringAfter(':') }.takeIf { it.isNotEmpty() }
        val years: List<Int?> = if (bounds.size == 2 && bounds[0] <= bounds[1]) (bounds[0]..bounds[1]).toList() else listOf(null)
        val languages = catalogLanguages(language)
        val ratingValues = listOf("safe", "suggestive")
        suspend fun page(year: Int?, pageOffset: Int = 0, chronological: Boolean = false) = catalogApi.getFilteredCatalog(
            limit = limit.coerceIn(1, 100),
            title = query.trim().takeIf { it.isNotEmpty() }, year = year, offset = pageOffset.coerceAtLeast(0),
            languages = languages, includedTags = included.mapNotNull { it.mangaDexTagId }.takeIf { it.isNotEmpty() },
            includedMode = if (filters.includeMode == IncludeMode.ALL) "AND" else "OR",
            excludedTags = excluded.mapNotNull { it.mangaDexTagId }.takeIf { it.isNotEmpty() },
            demographics = groupValues(FilterGroup.PUBLIC), statuses = groupValues(FilterGroup.STATUS),
            originalLanguages = groupValues(FilterGroup.ORIGIN)?.flatMap { if (it == "zh") listOf("zh", "zh-hk") else listOf(it) },
            ratings = ratingValues,
            popularity = if (chronological) null else "desc", orderYear = if (chronological) "asc" else null)
        if (historic) return@withContext if (offset == 0) historicMangaDexCatalog(bounds[0], bounds[1]) { p -> page(null, p, true) } else emptyList()
        val result = mutableListOf<MangaModel>()
        try {
            for ((index, year) in years.withIndex()) {
                kotlin.coroutines.coroutineContext.ensureActive()
                if (index > 0) kotlinx.coroutines.delay(350)
                result += mangaDexCatalogRequest { page(year, offset) }.data.orEmpty().map { it.toMangaModel(baseUrl, id) }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) {
            if (result.isEmpty()) throw error
            throw SourceCatalogPartialException(result.distinctBy { it.url }, error)
        }
        val distinct = result.distinctBy { it.url }
        if ("status:completed" in filters.included && "format:oneshot" !in filters.included) {
            filterCompletedStubs(distinct, language)
        } else {
            distinct
        }
    }

    private val feedTotalCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private suspend fun filterCompletedStubs(items: List<MangaModel>, language: String): List<MangaModel> {
        val languages = catalogLanguages(language)
        val toCheck = items.take(30)
        val excludedUrls = mutableSetOf<String>()
        for (chunk in toCheck.chunked(5)) {
            kotlinx.coroutines.coroutineScope {
                chunk.map { manga ->
                    async {
                        val cacheKey = "${manga.id}|$language"
                        val total = feedTotalCache[cacheKey] ?: runCatching {
                            kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                                apiService.getChapterFeed(
                                    mangaId = manga.id,
                                    limit = 1,
                                    offset = 0,
                                    translatedLanguages = languages
                                ).total
                            }
                        }.getOrNull()?.also { feedTotalCache[cacheKey] = it }
                        if (total != null && total <= 1) manga.url else null
                    }
                }.mapNotNull { it.await() }.let(excludedUrls::addAll)
            }
        }
        return if (excludedUrls.isEmpty()) items else items.filterNot { it.url in excludedUrls }
    }

    override suspend fun getCatalogManga(query: String, language: String, yearRange: String): List<MangaModel> = withContext(Dispatchers.IO) {
        val bounds = yearRange.split("-").mapNotNull { it.toIntOrNull() }
        if (bounds.size != 2 || bounds[0] > bounds[1]) {
            return@withContext if (query.isBlank()) getPopularManga(language) else searchManga(query, language)
        }
        if (bounds[0] <= 1900 && bounds[1] <= 1950) {
            return@withContext getFilteredCatalog(query, language, yearRange, CatalogFilters())
        }
        val languages = catalogLanguages(language)
        val results = mutableListOf<MangaModel>()
        try {
            for (year in bounds[0]..bounds[1]) {
                kotlin.coroutines.coroutineContext.ensureActive()
                // MangaDex accepts an exact year, so query every year in the requested interval.
                // Keep requests below its per-second rate limit.
                if (year != bounds[0]) kotlinx.coroutines.delay(350)
                var offset = 0
                do {
                    val response = mangaDexCatalogRequest { apiService.getMangaList(limit = 100, offset = offset,
                        title = query.trim().takeIf { it.isNotEmpty() }, year = year,
                        translatedLanguages = languages, orderFollowedCount = "desc") }
                    val page = response.data.orEmpty()
                    results += page.map { it.toMangaModel(baseUrl, id) }
                    offset += page.size
                    val hasMore = page.size == 100 && offset < (response.total ?: 0).coerceAtMost(10_000)
                    if (!hasMore) break
                    kotlinx.coroutines.delay(350)
                } while (true)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) {
            if (results.isEmpty()) throw error
            throw SourceCatalogPartialException(results.distinctBy { it.url }, error)
        }
        results.distinctBy { it.url }
    }

    override suspend fun searchManga(query: String): List<MangaModel> = searchManga(query, "pt-br")

    override suspend fun searchManga(query: String, language: String): List<MangaModel> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val targetLanguages = catalogLanguages(language)

        var lastFailure: Exception? = null

        // 1. Try search with selected language preference
        var dtos: List<com.example.data.network.model.MangaDexMangaDto> = try {
            val responseLang = apiService.getMangaList(
                title = trimmed,
                limit = 25,
                translatedLanguages = targetLanguages,
                includes = listOf("cover_art", "author")
            )
            lastFailure = null
            responseLang.data.orEmpty()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            lastFailure = e
            emptyList()
        }

        if (dtos.isNotEmpty()) {
            return@withContext dtos.map { it.toMangaModel(baseUrl, id) }
        }

        lastFailure?.let { throw java.io.IOException("Não foi possível consultar a MangaDex.", it) }
        emptyList()
    }

    override suspend fun getMangaDetails(mangaUrl: String): MangaModel = withContext(Dispatchers.IO) {
        val mangaId = mangaUrl.substringAfterLast("/").trim()
        val response = apiService.getMangaDetails(mangaId, includes = listOf("cover_art", "author"))
        val dto = response.data ?: throw java.io.IOException("A MangaDex não retornou os detalhes da obra.")
        dto.toMangaModel(baseUrl, id)
    }

    override suspend fun getAuthorManga(manga: MangaModel, language: String): List<MangaModel> = withContext(Dispatchers.IO) {
        if (!hasKnownAuthor(manga.author) || manga.authorIds.isEmpty()) return@withContext emptyList()
        apiService.getMangaList(limit = 30, authors = manga.authorIds.distinct(),
            translatedLanguages = ChapterLanguage.requested(language)?.toList(),
            orderFollowedCount = "desc").data.orEmpty()
            .filter { dto -> dto.relationships.orEmpty().any { it.type == "author" && it.id in manga.authorIds } }
            .map { it.toMangaModel(baseUrl, id) }
    }

    override suspend fun getChapters(mangaUrl: String): List<ChapterModel> = getChapters(mangaUrl, "pt-br")

    override suspend fun getChapters(mangaUrl: String, language: String): List<ChapterModel> = withContext(Dispatchers.IO) {
        val mangaId = mangaUrl.substringAfterLast("/").trim()
        fetchChaptersForLanguage(mangaId, language, includeUnavailable = true).mapIndexed { index, dto ->
            dto.toChapterModel(baseUrl, (index + 1).toFloat())
        }
    }

    override suspend fun getPages(chapterUrl: String): List<String> = withContext(Dispatchers.IO) {
        val chapterId = chapterUrl.substringBefore('?').trimEnd('/').substringAfterLast('/').trim()
        try {
            val response = apiService.getAtHomeServer(chapterId)
            com.example.data.network.MangaDexPages.registry.register(chapterId, response)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) {
            throw java.io.IOException("Não foi possível carregar as páginas do capítulo. Verifique a conexão e tente novamente.", error)
        }
    }

    // =========================================================================
    // Direct Room Database Models Mapping API (Manga & Chapter Entities)
    // =========================================================================

    /**
     * Fetches popular mangas mapped directly into the Room database [Manga] ([MangaEntity]) model.
     */
    suspend fun getPopularMangaAsEntities(): List<Manga> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getMangaList(
                limit = 25,
                translatedLanguages = listOf("pt-br"),
                orderFollowedCount = "desc",
                includes = listOf("cover_art", "author")
            )
            val dtos = response.data.orEmpty()
            val targetDtos = if (dtos.isNotEmpty()) {
                dtos
            } else {
                apiService.getMangaList(
                    limit = 25,
                    orderFollowedCount = "desc",
                    includes = listOf("cover_art", "author")
                ).data.orEmpty()
            }
            targetDtos.map { it.toManga(baseUrl, id) }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * Searches mangas mapped directly into the Room database [Manga] ([MangaEntity]) model.
     */
    suspend fun searchMangaAsEntities(query: String): List<Manga> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        try {
            val responsePt = apiService.getMangaList(
                title = trimmed,
                limit = 25,
                translatedLanguages = listOf("pt-br"),
                includes = listOf("cover_art", "author")
            )
            val ptResults = responsePt.data.orEmpty()
            val targetDtos = if (ptResults.isNotEmpty()) {
                ptResults
            } else {
                apiService.getMangaList(
                    title = trimmed,
                    limit = 25,
                    includes = listOf("cover_art", "author")
                ).data.orEmpty()
            }
            targetDtos.map { it.toManga(baseUrl, id) }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * Fetches details mapped directly into the Room database [Manga] ([MangaEntity]) model.
     */
    suspend fun getMangaDetailsAsEntity(mangaUrl: String): Manga = withContext(Dispatchers.IO) {
        val mangaId = mangaUrl.substringAfterLast("/").trim()
        try {
            val response = apiService.getMangaDetails(mangaId, includes = listOf("cover_art", "author"))
            val dto = response.data
            dto?.toManga(baseUrl, id) ?: mapper.toMangaEntity(
                dto = com.example.data.network.model.MangaDexMangaDto(id = mangaId),
                baseUrl = baseUrl,
                sourceId = id
            )
        } catch (e: Exception) {
            mapper.toMangaEntity(
                dto = com.example.data.network.model.MangaDexMangaDto(id = mangaId),
                baseUrl = baseUrl,
                sourceId = id
            )
        }
    }

    /**
     * Fetches chapters mapped directly into the Room database [Chapter] ([ChapterEntity]) model.
     */
    suspend fun getChaptersAsEntities(mangaUrl: String): List<Chapter> = withContext(Dispatchers.IO) {
        val mangaId = mangaUrl.substringAfterLast("/").trim()
        try {
            val rawChapters = fetchMergedChapters(mangaId)
            rawChapters.mapIndexed { index, dto ->
                val fallbackNum = (index + 1).toFloat()
                dto.toChapter(
                    mangaUrl = mangaUrl,
                    baseUrl = baseUrl,
                    fallbackNumber = fallbackNum
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    // =========================================================================
    // Helper Methods
    // =========================================================================

    private suspend fun fetchAllChapters(
        mangaId: String,
        languages: List<String>?,
        includeUnavailable: Boolean = false
    ): List<com.example.data.network.model.MangaDexChapterDto> {
        val allChapters = mutableListOf<com.example.data.network.model.MangaDexChapterDto>()
        var offset = 0
        val pageSize = 100
        var total = Int.MAX_VALUE

        // Paginate up to 3000 chapters to cover complete long-running series
        while (offset < total && allChapters.size < 3000) {
            if (offset > 0) kotlinx.coroutines.delay(250)
            val response = try {
                apiService.getChapterFeed(
                    mangaId = mangaId,
                    limit = pageSize,
                    offset = offset,
                    translatedLanguages = languages,
                    orderChapter = "asc",
                    includeUnavailable = if (includeUnavailable) 1 else null
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            }

            val data = response.data.orEmpty()
            if (data.isEmpty()) break

            total = response.total ?: data.size
            allChapters.addAll(data)
            offset += data.size
            if (data.size < pageSize) break
        }

        return allChapters.filter { ch ->
            val attr = ch.attributes
            if (attr?.isUnavailable == true) return@filter includeUnavailable
            val externalUrl = attr?.externalUrl
            val isExternal = !externalUrl.isNullOrBlank() && externalUrl != "null"
            val pageCount = attr?.pages ?: 0
            !isExternal && (pageCount > 0 || attr?.pages == null)
        }
    }

    private suspend fun fetchChaptersForLanguage(
        mangaId: String,
        language: String,
        includeUnavailable: Boolean = false
    ): List<com.example.data.network.model.MangaDexChapterDto> {
        val normLang = ChapterLanguage.normalize(language)
        val targets = ChapterLanguage.requested(language)?.toList()
        val matched = fetchAllChapters(mangaId, targets, includeUnavailable)
            .filter { ChapterLanguage.matches(it.attributes?.translatedLanguage.orEmpty(), language) }
        if (normLang in setOf("pt-br", "pt-pt", "es", "en", "it")) {
            val cacheKey = "$mangaId|$normLang"
            if (matched.none { it.attributes?.isUnavailable != true }) {
                emptyFeedCache[cacheKey] = System.currentTimeMillis()
            } else {
                emptyFeedCache.remove(cacheKey)
            }
        }
        val ordered = matched.sortedBy { if (it.attributes?.isUnavailable == true) 1 else 0 }
        val deduplicated = if (normLang == "pt-br" || normLang.isEmpty()) {
            // Prefer readable chapters over DMCA duplicates, and pt-br over pt (PT-PT) for the same volume/chapter.
            ordered.groupBy { Pair(it.attributes?.volume, it.attributes?.chapter ?: it.id) }
                .values
                .map { group ->
                    group.firstOrNull {
                        it.attributes?.isUnavailable != true &&
                            ChapterLanguage.normalize(it.attributes?.translatedLanguage.orEmpty()) == "pt-br"
                    } ?: group.firstOrNull {
                        it.attributes?.isUnavailable != true
                    } ?: group.firstOrNull {
                        ChapterLanguage.normalize(it.attributes?.translatedLanguage.orEmpty()) == "pt-br"
                    } ?: group.first()
                }
        } else {
            ordered.distinctBy {
                Triple(
                    it.attributes?.volume,
                    it.attributes?.chapter ?: it.id,
                    ChapterLanguage.normalize(it.attributes?.translatedLanguage.orEmpty())
                )
            }
        }
        return deduplicated.sortedBy { it.attributes?.chapter?.toFloatOrNull() ?: Float.MAX_VALUE }
    }

    private suspend fun fetchMergedChapters(mangaId: String) = fetchChaptersForLanguage(mangaId, "all", includeUnavailable = false)

    companion object {
        private const val EMPTY_FEED_TTL_MS = 24L * 60 * 60 * 1000
        private val emptyFeedCache = java.util.concurrent.ConcurrentHashMap<String, Long>()

        internal fun isKnownEmptyFeed(mangaId: String, language: String): Boolean {
            val key = "$mangaId|${ChapterLanguage.normalize(language)}"
            val timestamp = emptyFeedCache[key] ?: return false
            return if (System.currentTimeMillis() - timestamp < EMPTY_FEED_TTL_MS) {
                true
            } else {
                emptyFeedCache.remove(key)
                false
            }
        }

        internal fun clearEmptyFeedCache() {
            emptyFeedCache.clear()
        }
        // Only used to reject obsolete demonstration records already cached by older versions.
        // Keep favorites/history untouched; a real API response replaces their old cover metadata.
        private val legacyStarterCoverUrls = setOf(
            "https://uploads.mangadex.org/covers/ade0306c-f4b6-4890-9edb-1ddf04df2039/fe76445d-387f-4ff6-8340-f06403c20dbe.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/a1c7c817-4e59-43b7-9365-09675a149a6f/2f4aca53-64c7-46ac-ae85-3bc9b3169890.png.256.jpg",
            "https://uploads.mangadex.org/covers/c52b2ce3-7f95-469c-96b0-479524fb7a1a/6d9134b2-21ea-4d02-ac2b-7c0d1c6a2aaa.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/e896c48c-3150-437d-ba57-d8567eb399ae/fa06e4e4-ef2a-477b-bfb6-a2a88793620b.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/275c3ee8-bdeb-4070-a333-6add23a8415a/b95e8e7c-c510-4a52-a759-9fe6d195afe9.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/789642f8-ca89-4e4e-8f7b-eee4d17ea08b/60530e72-f76f-45d5-b6f9-f95e05058fc3.png.256.jpg",
            "https://uploads.mangadex.org/covers/6b958848-c885-4735-9201-12ee77abcb3c/91a35e78-62b2-41fe-9869-ce051f2d1070.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/a460ab18-22c1-47eb-a08a-9ee85fe37ec8/7c8f9203-2b82-41f2-beb3-e7fb00e151e2.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/529d7d4e-54ad-4370-8d12-163bf437c9d4/512c61d2-bed8-449c-a7d1-fb03a045f05a.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/1a051bb3-094e-4494-aa2e-fdac29b9ab5b/a9d17668-36d4-414b-b146-e15dd8cdafb9.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/b0b721ff-c388-4486-aa0f-c2b0bb321512/b9a049b0-186b-4714-a83e-bb965458914a.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/61d81be6-2759-4cc4-9815-7952a3449149/1eebb672-3aa3-4f1d-99c6-ba298420bf54.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/6114f59f-4047-496b-8605-c6264c76d49f/f9a50ba5-b50c-42b6-b524-9037199da109.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/a84264f6-a979-4573-89b3-09dd5c050c2b/d92bee6c-a04a-404e-afb2-185066508d30.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/a25e46ec-30f7-4db6-89df-cacbc1d9a900/04feed00-d919-4c72-b355-15b37555eb1e.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/a96676e5-8ae2-425e-b549-7f15dd34a6d8/f8f44329-1dd7-4301-9ec7-a4a76182e8eb.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/29c42e49-d6f5-4084-9cec-771f5660c90f/e477f308-bd50-4197-96e1-a14ffbc8a563.png.256.jpg",
            "https://uploads.mangadex.org/covers/6e2d91b9-81b4-448c-8ace-fb17d4a99d44/5f1ebcf0-bfb0-4f5c-8a0d-11a93c04f039.png.256.jpg",
            "https://uploads.mangadex.org/covers/869ad120-7341-4ea9-a980-f3545bc0503c/93fe851b-4ec5-41d3-8014-ed860b32eef9.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/801513ba-a712-498c-8f57-cae55b38cc92/81e1c82d-6672-400c-8c58-4ff9bfb89031.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/91d928a1-7237-4d03-abc3-4b1440cc7d55/33439369-8fe5-4306-abab-cece3befe57b.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/f9c9614d-0657-44c6-9c33-47fd58cd51b3/2ccc4501-f3e8-4608-9789-d8308185f4c1.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/158e8c61-8146-45fc-b945-d8d08a405477/dc90c861-7805-4deb-a259-4ad71c895a3c.jpg.256.jpg",
            "https://uploads.mangadex.org/covers/db692d58-4b13-4174-ae8c-30c515c0689c/aa112927-f1e5-4fe4-a4db-7fd4a1536e3c.jpg.256.jpg"
        )
        fun isLegacyStarterRecord(sourceId: String, coverUrl: String, originalLanguage: String, status: String): Boolean =
            sourceId == "mangadex" && originalLanguage.isBlank() && status.equals("Unknown", true) &&
                coverUrl in legacyStarterCoverUrls
    }
}
