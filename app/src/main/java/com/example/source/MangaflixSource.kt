package com.example.source

import com.squareup.moshi.Moshi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.URLEncoder

/**
 * Mangaflix source integration (https://mangaflix.net).
 *
 * Features:
 * - Popular/browse manga from https://mangaflix.net/br/browse (and latest-releases fallback)
 * - Fast, structured JSON search via https://api.mangaflix.net/v1/search/mangas
 * - Manga details and complete chapter feed via https://api.mangaflix.net/v1/mangas/{id}
 * - Page extraction via https://api.mangaflix.net/v1/chapters/{id}
 * - Direct image delivery via https://static.mangaflix.net
 * - Strictly non-adult (isNsfw = false)
 */
class MangaflixSource(
    private val fetch: suspend (String) -> String = SourceHttp::get
) : MangaSource {

    override val id: String = "mangaflix"
    override val name: String = "Mangaflix"
    override val baseUrl: String = "https://mangaflix.net"
    val apiUrl: String = "https://api.mangaflix.net"

    override val supportedLanguages: Set<String> = setOf("pt-br")
    override val lang: String get() = "pt-br"
    override val isNsfw: Boolean = false
    override val canAggregateChapters: Boolean = false
    override val supportsNativeCatalogFiltering: Boolean = true
    override val filterSupportNote: String =
        "Mangaflix fornece mangás e manhwas em português (pt-BR) com filtro nativo por gênero e categoria. Status, origem e alguns temas não são informados na listagem."

    private data class GenreEntry(val id: String, val name: String)

    private val jsonAdapter = Moshi.Builder().build().adapter(Map::class.java)
    private val genresMutex = Mutex()
    @Volatile private var cachedGenres: List<GenreEntry>? = null
    @Volatile private var cachedGenreNamesById: Map<String, String> = emptyMap()

    @Suppress("UNCHECKED_CAST")
    private fun parseJson(text: String): Map<String, Any?>? = try {
        jsonAdapter.fromJson(text) as? Map<String, Any?>
    } catch (_: Exception) {
        null
    }

    private suspend fun fetchDocument(url: String): Document {
        val html = fetch(url)
        val doc = Jsoup.parse(html, url)
        if (SourceSessions.isVerificationDocument(doc)) {
            throw SourceVerificationRequiredException(url, "$name está solicitando verificação de segurança. Toque em Verificar acesso e conclua a verificação.")
        }
        return doc
    }

    override suspend fun getPopularManga(): List<MangaModel> = getPopularManga(lang)

    override suspend fun getPopularManga(language: String): List<MangaModel> {
        if (!supportsLanguage(language)) return emptyList()

        val browseUrl = "$baseUrl/br/browse"
        return try {
            val doc = fetchDocument(browseUrl)
            val parsed = parseCatalogCards(doc)
            if (parsed.isNotEmpty()) parsed else parseFromLatestReleases()
        } catch (e: Exception) {
            if (e is IOException && e.message?.contains("WAF") == true) throw e
            parseFromLatestReleases()
        }
    }

    private suspend fun parseFromLatestReleases(): List<MangaModel> {
        val releasesUrl = "$baseUrl/br/latest-releases"
        val doc = fetchDocument(releasesUrl)
        return parseCatalogCards(doc)
    }

    private fun parseCatalogCards(doc: Document): List<MangaModel> {
        val cards = doc.select("a[href*=/br/manga/], a[href*=/manga/]")
        val result = mutableListOf<MangaModel>()

        for (card in cards) {
            val href = card.absUrl("href")
            val rawId = extractMangaId(href)
            if (rawId.isBlank()) continue

            val img = card.selectFirst("img")
            val coverUrl = img?.let {
                it.absUrl("data-src").ifBlank { it.absUrl("src") }
            }.orEmpty()

            // Prefer semantic headings / clamped title spans before generic bold spans so
            // featured badges ("Em destaque") and rank numbers ("1", "2") are never picked as titles.
            val title = card.selectFirst("h2, h3, h4, .card-title, span.line-clamp-2, span.line-clamp-3, span.text-white.font-bold")
                ?.text()?.trim()
                ?: card.select("span.font-bold").firstOrNull { it.attr("aria-hidden") != "true" && !it.text().trim().all(Char::isDigit) && !it.text().trim().equals("Em destaque", true) }
                    ?.text()?.trim()
                ?: img?.attr("alt")?.removePrefix("Poster do Manga ")?.trim()
                ?: ""

            if (title.isBlank()) continue

            val synopsis = card.selectFirst("p.line-clamp-4, p.text-gray-100, p")?.text()?.trim().orEmpty()

            result.add(
                MangaModel(
                    url = "$baseUrl/br/manga/$rawId",
                    id = "$id:$rawId",
                    title = title,
                    coverUrl = coverUrl,
                    description = synopsis,
                    sourceId = id,
                    isNsfw = false
                )
            )
        }

        return result.distinctBy { it.url }
    }

    override suspend fun searchManga(query: String): List<MangaModel> = searchManga(query, lang)

    override suspend fun searchManga(query: String, language: String): List<MangaModel> {
        if (!supportsLanguage(language)) return emptyList()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return getPopularManga(language)

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val searchUrl = "$apiUrl/v1/search/mangas?query=$encoded&selected_language=pt-br"

        val responseText = try {
            fetch(searchUrl)
        } catch (e: Exception) {
            // If API fails, fall back to searching in popular titles
            return getPopularManga(language).filter { it.title.contains(trimmed, ignoreCase = true) }
        }

        val parsed = parseJson(responseText) ?: return emptyList()
        val dataObj = parsed["data"] as? Map<*, *> ?: return emptyList()
        val works = dataObj["works"] as? List<*> ?: return emptyList()

        val results = mutableListOf<MangaModel>()
        for (item in works) {
            val work = item as? Map<*, *> ?: continue
            parseApiWork(work)?.let(results::add)
        }
        return results.distinctBy { it.url }
    }

    private fun parseApiWork(work: Map<*, *>): MangaModel? {
        val rawId = work["_id"]?.toString()?.trim().orEmpty()
        val name = work["name"]?.toString()?.trim().orEmpty()
        if (rawId.isBlank() || name.isBlank()) return null
        if (work["is_adult"] == true) return null
        if (work["is_novel"] == true || name.endsWith("(Novel)", ignoreCase = true)) return null

        val desc = work["description"]?.toString()?.trim().orEmpty()
        val posterMap = work["poster"] as? Map<*, *>
        val poster = posterMap?.get("default_url")?.toString()?.trim().orEmpty()
        val genres = parseGenresList(work["genres"] as? List<*>)

        return MangaModel(
            url = "$baseUrl/br/manga/$rawId",
            id = "$id:$rawId",
            title = name,
            coverUrl = poster,
            description = desc,
            genres = genres,
            sourceId = id,
            isNsfw = false
        )
    }

    private fun parseGenresList(genresList: List<*>?): List<String> {
        if (genresList == null) return emptyList()
        val namesById = cachedGenreNamesById
        val genres = mutableListOf<String>()
        for (g in genresList) {
            val gName = when (g) {
                is Map<*, *> -> g["name"]?.toString()?.trim()
                is String -> namesById[g.trim()] ?: g.trim().takeUnless { it.matches(HEX_OBJECT_ID) }
                else -> null
            }
            if (!gName.isNullOrBlank()) {
                genres.add(gName)
            }
        }
        return genres.distinct()
    }

    private suspend fun ensureGenresLoaded(): List<GenreEntry> {
        cachedGenres?.let { return it }
        return genresMutex.withLock {
            cachedGenres?.let { return@withLock it }
            val responseText = fetch("$apiUrl/v1/genres?selected_language=pt-br")
            val parsed = parseJson(responseText) ?: throw IOException("Lista de gêneros indisponível no Mangaflix")
            val dataList = parsed["data"] as? List<*> ?: return@withLock emptyList()
            val entries = dataList.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                if (map["adult"] == true) return@mapNotNull null
                val genreId = map["_id"]?.toString()?.trim().orEmpty()
                val genreName = map["name"]?.toString()?.trim().orEmpty()
                if (genreId.isBlank() || genreName.isBlank()) null else GenreEntry(genreId, genreName)
            }.sortedBy { it.id }
            cachedGenres = entries
            cachedGenreNamesById = entries.associate { it.id to it.name }
            entries
        }
    }

    private fun resolveMatchingGenreIds(option: CatalogFilterOption, genres: List<GenreEntry>): List<String> {
        if (option.group in UNSUPPORTED_FILTER_GROUPS) return emptyList()
        val targets = (option.aliases + option.label).map(::normalizedClassification).toSet()
        return genres.filter { normalizedClassification(it.name) in targets }.map { it.id }
    }

    override fun unsupportedFilterMessage(filters: CatalogFilters, language: String): String? {
        if (!supportsLanguage(language)) return "A fonte Mangaflix não possui catálogo neste idioma."
        if (!filters.isActive) return null
        val includedOptions = (filters.included - filters.excluded).mapNotNull(CatalogTaxonomy.byId::get)
        if (includedOptions.isEmpty() && filters.excluded.isNotEmpty()) {
            return "O Mangaflix precisa de pelo menos um gênero incluído para filtrar na listagem."
        }
        val genres = cachedGenres ?: run {
            if (filters.includeMode == IncludeMode.ALL && includedOptions.any { it.group in UNSUPPORTED_FILTER_GROUPS }) {
                return "O Mangaflix não disponibiliza filtro por status, origem ou classificação na listagem."
            }
            return null
        }
        val missing = includedOptions.filter { resolveMatchingGenreIds(it, genres).isEmpty() }
        return when (filters.includeMode) {
            IncludeMode.ALL -> missing.firstOrNull()?.let {
                "O Mangaflix não disponibiliza o filtro \"${it.label}\" na listagem."
            }
            IncludeMode.ANY -> if (missing.size == includedOptions.size && includedOptions.isNotEmpty()) {
                "O Mangaflix não disponibiliza esses filtros na listagem."
            } else null
        }
    }

    override suspend fun getFilteredCatalog(
        query: String,
        language: String,
        yearRange: String,
        filters: CatalogFilters
    ): List<MangaModel> = getFilteredCatalogPage(query, language, yearRange, filters, limit = 50, offset = 0)

    override suspend fun getFilteredCatalogPage(
        query: String,
        language: String,
        yearRange: String,
        filters: CatalogFilters,
        limit: Int,
        offset: Int
    ): List<MangaModel> {
        if (!supportsLanguage(language)) return emptyList()
        if (!filters.isActive && (yearRange.isBlank() || yearRange == "all")) {
            return if (offset == 0) getCatalogManga(query, language, yearRange) else emptyList()
        }

        val genres = ensureGenresLoaded()
        if (query.isNotBlank()) {
            return if (offset == 0) searchManga(query, language).filter { filters.matches(it) } else emptyList()
        }

        val includedOptions = (filters.included - filters.excluded).mapNotNull(CatalogTaxonomy.byId::get)
        if (includedOptions.isEmpty()) return emptyList()

        val matchedPerOption = includedOptions.map { it to resolveMatchingGenreIds(it, genres) }
        val pageLimit = limit.coerceIn(1, 100)

        return when (filters.includeMode) {
            IncludeMode.ALL -> {
                if (matchedPerOption.any { it.second.isEmpty() }) return emptyList()
                val primaryGenreId = matchedPerOption.first().second.first()
                val requestLimit = if (offset == 0 && (includedOptions.size > 1 || filters.excluded.isNotEmpty())) {
                    maxOf(pageLimit, 100)
                } else {
                    pageLimit
                }
                fetchGenreMangas(primaryGenreId, requestLimit, offset).filter { filters.matches(it) }
            }
            IncludeMode.ANY -> {
                val targetIds = matchedPerOption.mapNotNull { it.second.firstOrNull() }.distinct().take(3)
                if (targetIds.isEmpty()) return emptyList()
                if (offset > 0 && targetIds.size > 1) return emptyList()
                targetIds.flatMap { genreId ->
                    fetchGenreMangas(genreId, pageLimit, offset)
                }.distinctBy { it.url }.filter { filters.matches(it) }
            }
        }
    }

    private suspend fun fetchGenreMangas(genreId: String, limit: Int, offset: Int): List<MangaModel> {
        val url = "$apiUrl/v1/genres/$genreId/mangas?selected_language=pt-br&offset=$offset&limit=$limit"
        val responseText = fetch(url)
        val parsed = parseJson(responseText) ?: return emptyList()
        val works = parsed["data"] as? List<*> ?: return emptyList()
        return works.mapNotNull { item ->
            val work = item as? Map<*, *> ?: return@mapNotNull null
            parseApiWork(work)
        }.distinctBy { it.url }
    }

    override suspend fun getMangaDetails(mangaUrl: String): MangaModel {
        val rawId = extractMangaId(mangaUrl)
        if (rawId.isBlank()) {
            throw IOException("URL de mangá inválida para Mangaflix: $mangaUrl")
        }

        val detailApiUrl = "$apiUrl/v1/mangas/$rawId?selected_language=pt-br"
        try {
            val responseText = fetch(detailApiUrl)
            val parsed = parseJson(responseText)
                ?: throw IOException("Dados do mangá indisponíveis no Mangaflix")
            val data = parsed["data"] as? Map<*, *>
                ?: throw IOException("Dados do mangá indisponíveis no Mangaflix")

            val title = data["name"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
                ?: throw IOException("Título do mangá indisponível no Mangaflix")

            val desc = data["description"]?.toString()?.trim().orEmpty()
            val posterMap = data["poster"] as? Map<*, *>
            val cover = posterMap?.get("default_url")?.toString()?.trim().orEmpty()

            val genres = mutableListOf<String>()
            val genresList = data["genres"] as? List<*>
            if (genresList != null) {
                for (g in genresList) {
                    val gName = when (g) {
                        is Map<*, *> -> g["name"]?.toString()?.trim()
                        is String -> g.trim()
                        else -> null
                    }
                    if (!gName.isNullOrBlank()) {
                        genres.add(gName)
                    }
                }
            }

            return MangaModel(
                url = "$baseUrl/br/manga/$rawId",
                id = "$id:$rawId",
                title = title,
                coverUrl = cover,
                description = desc,
                genres = genres,
                sourceId = id,
                isNsfw = false
            )
        } catch (e: Exception) {
            if (e is IOException && (e.message?.contains("WAF") == true || e.message?.contains("indisponível") == true)) throw e
            // Fallback to HTML parsing if API detail fails
            return getMangaDetailsFromHtml(mangaUrl, rawId)
        }
    }

    private suspend fun getMangaDetailsFromHtml(mangaUrl: String, rawId: String): MangaModel {
        val doc = fetchDocument(mangaUrl)
        val title = doc.selectFirst("h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
                ?.removePrefix("Ler ")?.removeSuffix(" online gratis")?.trim()
            ?: throw IOException("Não foi possível carregar os detalhes do mangá no Mangaflix")

        val cover = doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty()
        val desc = doc.selectFirst("meta[property=og:description]")?.attr("content").orEmpty()
        val genres = doc.select("a[href*=/categories/]").map { it.text().trim() }.filter { it.isNotBlank() }

        return MangaModel(
            url = "$baseUrl/br/manga/$rawId",
            id = "$id:$rawId",
            title = title,
            coverUrl = cover,
            description = desc,
            genres = genres,
            sourceId = id,
            isNsfw = false
        )
    }

    override suspend fun getChapters(mangaUrl: String): List<ChapterModel> = getChapters(mangaUrl, lang)

    override suspend fun getChapters(mangaUrl: String, language: String): List<ChapterModel> {
        if (!supportsLanguage(language)) return emptyList()

        val rawId = extractMangaId(mangaUrl)
        if (rawId.isBlank()) return emptyList()

        val detailApiUrl = "$apiUrl/v1/mangas/$rawId?selected_language=pt-br"
        val responseText = fetch(detailApiUrl)
        val parsed = parseJson(responseText) ?: return emptyList()
        val data = parsed["data"] as? Map<*, *> ?: return emptyList()
        val chaptersList = data["chapters"] as? List<*> ?: return emptyList()

        data class ParsedChapter(val chapter: ChapterModel, val isFull: Boolean)
        val list = mutableListOf<ParsedChapter>()
        for (item in chaptersList) {
            val ch = item as? Map<*, *> ?: continue
            val chId = ch["_id"]?.toString()?.trim().orEmpty()
            if (chId.isBlank()) continue

            val integrity = ch["pages_integrity_status"]?.toString()?.trim()?.lowercase()
            if (integrity == "missing") continue
            val totalPages = (ch["number_of_pages"] as? Number)?.toInt()
            val completePages = (ch["number_of_complete_pages"] as? Number)?.toInt()
            if (totalPages != null && totalPages > 0 && completePages == 0) continue

            val numberStr = ch["number"]?.toString()?.trim() ?: "1"
            val chapterNumber = numberStr.toFloatOrNull() ?: 1f

            val ownersList = ch["owners"] as? List<*>
            val firstOwner = ownersList?.firstOrNull() as? Map<*, *>
            val scan = firstOwner?.get("name")?.toString()?.trim()

            val title = if (!scan.isNullOrBlank()) "Capítulo $numberStr - $scan" else "Capítulo $numberStr"
            val date = (ch["date"] ?: ch["iso_date"])?.toString()?.trim().orEmpty()
            val chapterUrl = "$apiUrl/v1/chapters/$chId?selected_language=pt-br"

            list.add(
                ParsedChapter(
                    chapter = ChapterModel(
                        id = "mangaflix_$chId",
                        title = title,
                        chapterUrl = chapterUrl,
                        chapterNumber = chapterNumber,
                        dateUpload = date,
                        language = "pt-br"
                    ),
                    isFull = integrity == null || integrity == "full"
                )
            )
        }

        return list
            .sortedWith(compareByDescending<ParsedChapter> { it.chapter.chapterNumber }.thenByDescending { it.isFull })
            .map { it.chapter }
    }

    override suspend fun getPages(chapterUrl: String): List<String> {
        val chapterId = extractChapterId(chapterUrl)
        if (chapterId.isBlank()) {
            throw IOException("Identificador de capítulo inválido no Mangaflix")
        }

        val chapterApiUrl = "$apiUrl/v1/chapters/$chapterId?selected_language=pt-br"
        val responseText = fetch(chapterApiUrl)
        val parsed = parseJson(responseText)
            ?: throw IOException("Dados do capítulo não encontrados no Mangaflix")
        val data = parsed["data"] as? Map<*, *>
            ?: throw IOException("Dados do capítulo não encontrados no Mangaflix")

        val imagesList = data["images"] as? List<*>
            ?: throw IOException("Nenhuma página encontrada para o capítulo no Mangaflix")

        data class PageItem(val url: String, val order: Int)
        val pages = mutableListOf<PageItem>()

        for ((index, item) in imagesList.withIndex()) {
            val imgMap = item as? Map<*, *> ?: continue
            val url = imgMap["default_url"]?.toString()?.trim().orEmpty()
            val order = (imgMap["order"] as? Number)?.toInt() ?: index
            if (url.isNotBlank()) {
                pages.add(PageItem(url, order))
            }
        }

        if (pages.isEmpty()) {
            throw IOException("Nenhuma página disponível neste capítulo do Mangaflix")
        }

        return pages.sortedBy { it.order }.map { it.url }
    }

    private fun extractMangaId(url: String): String {
        return when {
            url.contains("/manga/") -> url.substringAfterLast("/manga/").substringBefore("?").substringBefore("/").trim()
            url.contains(":") -> url.substringAfterLast(":").trim()
            else -> url.substringAfterLast("/").substringBefore("?").trim()
        }
    }

    private fun extractChapterId(url: String): String {
        return when {
            url.contains("/v1/chapters/") -> url.substringAfter("/v1/chapters/").substringBefore("?").substringBefore("/").trim()
            url.contains("/chapters/") -> url.substringAfter("/chapters/").substringBefore("?").substringBefore("/").trim()
            url.contains("/chapter/") -> url.substringAfterLast("/chapter/").substringBefore("?").substringBefore("/").trim()
            url.startsWith("mangaflix_") -> url.removePrefix("mangaflix_").trim()
            else -> url.substringAfterLast("/").substringBefore("?").trim()
        }
    }

    companion object {
        private val HEX_OBJECT_ID = Regex("^[0-9a-fA-F]{24}$")
        private val UNSUPPORTED_FILTER_GROUPS = setOf(
            FilterGroup.STATUS,
            FilterGroup.ORIGIN,
            FilterGroup.CONTENT_RATING
        )
    }
}
