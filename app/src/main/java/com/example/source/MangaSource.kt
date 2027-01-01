package com.example.source

interface MangaSource {
    val id: String
    val name: String
    val baseUrl: String
    val isNsfw: Boolean
    /** Provider capability metadata; "all" means the provider resolves languages dynamically. */
    val supportedLanguages: Set<String> get() = setOf(lang)
    fun supportsLanguage(language: String): Boolean = language == "all" || supportedLanguages.any {
        it == "all" || ChapterLanguage.matches(it, language)
    }
    val canAggregateChapters: Boolean get() = true
    val lang: String

    suspend fun getPopularManga(): List<MangaModel>
    suspend fun getPopularManga(language: String): List<MangaModel> = getPopularManga()
    suspend fun getPopularMangaPage(language: String, limit: Int, offset: Int): List<MangaModel> =
        if (offset == 0) getPopularManga(language) else emptyList()

    suspend fun searchManga(query: String): List<MangaModel>
    suspend fun searchManga(query: String, language: String): List<MangaModel> = searchManga(query)

    /** A blank title browses the catalog; publication filters must not depend on popular titles. */
    suspend fun getCatalogManga(query: String, language: String, yearRange: String): List<MangaModel> =
        if (query.isBlank()) getPopularManga(language) else searchManga(query, language)

    /** True when the source filters server-side without firing N+1 detail requests per title. */
    val supportsNativeCatalogFiltering: Boolean get() = false

    /** Sources without a catalog API can enrich missing classification from their detail pages. */
    suspend fun getFilteredCatalog(query: String, language: String, yearRange: String, filters: CatalogFilters): List<MangaModel> {
        val candidates = getCatalogManga(query, language, yearRange)
        if (!filters.isActive) return candidates
        return candidates.map { manga ->
            try {
                val details = getMangaDetails(manga.url)
                details.copy(id = manga.id, url = manga.url, sourceId = manga.sourceId,
                    year = details.year ?: manga.year, coverUrl = details.coverUrl.ifBlank { manga.coverUrl },
                    genres = details.genres.ifEmpty { manga.genres }, originalLanguage = details.originalLanguage.ifBlank { manga.originalLanguage },
                    status = details.status.takeUnless { it.isBlank() || it.equals("Unknown", true) } ?: manga.status)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { manga }
        }
    }

    suspend fun getFilteredCatalogPage(
        query: String,
        language: String,
        yearRange: String,
        filters: CatalogFilters,
        limit: Int,
        offset: Int
    ): List<MangaModel> =
        if (offset == 0) getFilteredCatalog(query, language, yearRange, filters) else emptyList()

    fun unsupportedFilterMessage(filters: CatalogFilters, language: String): String? = null

    val filterSupportNote: String get() = "A classificação depende dos dados disponíveis nesta fonte. Dados ausentes não são deduzidos do título."

    suspend fun getMangaDetails(mangaUrl: String): MangaModel

    val supportsAuthorRecommendations: Boolean get() = false

    /** Verified author catalogs only; unsupported sources do not guess by title. */
    suspend fun getAuthorManga(manga: MangaModel, language: String): List<MangaModel> = emptyList()

    suspend fun getChapters(mangaUrl: String): List<ChapterModel>
    suspend fun getChapters(mangaUrl: String, language: String): List<ChapterModel> = getChapters(mangaUrl)

    suspend fun getPages(chapterUrl: String): List<String>
}

/** Shared by the UI repository and scheduled favorite checks. */
fun defaultMangaSources(cacheDir: java.io.File? = null): List<MangaSource> =
    listOf(MangaDexSource(), AtsumaruSource(), GeassComicsSource(), MangaDashSource(cacheDir = cacheDir), MangaflixSource()) +
        HtmlMangaSource.Site.entries.map { HtmlMangaSource(it) }
