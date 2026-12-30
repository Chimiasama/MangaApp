package com.example.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Concrete [MangaSource] backed by Geass Comics' public JSON API (https://api.geasscomics.xyz).
 * Uses [SourceHttp.get] so rate limiting and human verification handling are shared with all sources.
 */
class GeassComicsSource(
    private val fetch: suspend (String) -> String = SourceHttp::get
) : MangaSource {

    override val id: String = "geasscomics"
    override val name: String = "Geass Comics"
    override val baseUrl: String = "https://geasscomics.xyz"
    private val apiUrl: String = "https://api.geasscomics.xyz"
    override val isNsfw: Boolean = false
    override val lang: String = "pt-BR"
    override val supportedLanguages: Set<String> = setOf("pt-br")
    override val supportsNativeCatalogFiltering: Boolean = true
    override val canAggregateChapters: Boolean = false
    override val filterSupportNote: String =
        "Geass Comics fornece catálogo PT-BR via API JSON com tags, status e origem."

    private fun absoluteUrl(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        val resolved = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.startsWith("/") -> "$apiUrl$value"
            else -> "$apiUrl/$value"
        }
        return resolved.replace(" ", "%20")
    }

    internal fun extractSlug(mangaUrl: String): String {
        val clean = mangaUrl.trim().trimEnd('/').substringBefore('?')
        return when {
            clean.contains("/obra/") -> clean.substringAfter("/obra/").substringBefore('/')
            clean.contains("/manga/") -> clean.substringAfter("/manga/").substringBefore('/')
            else -> clean.substringAfterLast('/')
        }.trim()
    }

    override suspend fun getPopularManga(): List<MangaModel> = getPopularManga(lang)

    override suspend fun getPopularManga(language: String): List<MangaModel> = withContext(Dispatchers.IO) {
        if (!supportsLanguage(language)) return@withContext emptyList()
        val url = "$apiUrl/api/works".toHttpUrl().newBuilder()
            .addQueryParameter("page", "1")
            .addQueryParameter("limit", "24")
            .addQueryParameter("sortBy", "rating")
            .addQueryParameter("sortDir", "desc")
            .build()
            .toString()
        parseList(fetch(url))
    }

    override suspend fun searchManga(query: String): List<MangaModel> = searchManga(query, lang)

    override suspend fun searchManga(query: String, language: String): List<MangaModel> = withContext(Dispatchers.IO) {
        if (!supportsLanguage(language)) return@withContext emptyList()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext getPopularManga(language)
        val url = "$apiUrl/api/works".toHttpUrl().newBuilder()
            .addQueryParameter("page", "1")
            .addQueryParameter("limit", "24")
            .addQueryParameter("q", trimmed)
            .build()
            .toString()
        parseList(fetch(url))
    }

    // /api/works already includes tags, status, kind, rating, and isNsfw.
    override suspend fun getFilteredCatalog(
        query: String,
        language: String,
        yearRange: String,
        filters: CatalogFilters
    ): List<MangaModel> = getCatalogManga(query, language, yearRange)

    internal fun parseList(json: String): List<MangaModel> {
        val root = JSONObject(json)
        val items = root.optJSONObject("data")?.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<MangaModel>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            parseWork(obj)?.takeIf { !it.isNsfw }?.let(list::add)
        }
        return list.distinctBy { it.url }
    }

    private fun parseWork(obj: JSONObject): MangaModel? {
        val slug = obj.optString("slug").trim()
        val title = obj.optString("title").trim()
        if (slug.isEmpty() || title.isEmpty()) return null
        val isNsfw = obj.optBoolean("isNsfw", false)
        val cover = absoluteUrl(obj.optString("coverLarge").ifBlank { obj.optString("cover") })
        val tags = obj.optJSONArray("tags").toStringList()
        val status = when (obj.optString("status").trim().lowercase()) {
            "ongoing" -> "ongoing"
            "completed", "complete" -> "completed"
            "hiatus", "on_hold", "on hold" -> "hiatus"
            "cancelled", "canceled", "dropped" -> "cancelled"
            else -> "Unknown"
        }
        val origLang = when (obj.optString("kind").trim().lowercase()) {
            "manhwa", "manwha" -> "ko"
            "manhua" -> "zh"
            "manga" -> "ja"
            else -> ""
        }
        val rating = obj.optDouble("rating", Double.NaN).takeUnless { it.isNaN() || it <= 0.0 }
        return MangaModel(
            url = "$baseUrl/obra/$slug",
            id = obj.optString("id").ifBlank { "geasscomics:$slug" },
            title = title,
            coverUrl = cover,
            description = obj.optString("synopsis").trim(),
            genres = tags,
            isNsfw = isNsfw,
            sourceId = id,
            status = status,
            author = obj.optString("author").trim(),
            originalLanguage = origLang,
            rating = rating
        )
    }

    override suspend fun getMangaDetails(mangaUrl: String): MangaModel = withContext(Dispatchers.IO) {
        val slug = extractSlug(mangaUrl)
        if (slug.isEmpty()) throw IOException("URL de obra inválida para Geass Comics.")
        val response = JSONObject(fetch("$apiUrl/api/works/$slug"))
        val data = response.optJSONObject("data") ?: response
        parseWork(data) ?: throw IOException("Não foi possível ler detalhes em Geass Comics.")
    }

    override suspend fun getChapters(mangaUrl: String): List<ChapterModel> = getChapters(mangaUrl, lang)

    override suspend fun getChapters(mangaUrl: String, language: String): List<ChapterModel> = withContext(Dispatchers.IO) {
        if (!supportsLanguage(language)) return@withContext emptyList()
        val slug = extractSlug(mangaUrl)
        if (slug.isEmpty()) throw IOException("URL de obra inválida para Geass Comics.")
        parseChapters(fetch("$apiUrl/api/works/$slug"), slug)
    }

    internal fun parseChapters(json: String, slug: String): List<ChapterModel> {
        val root = JSONObject(json)
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONArray("chapters") ?: return emptyList()
        val chapters = mutableListOf<ChapterModel>()
        for (i in 0 until arr.length()) {
            val ch = arr.optJSONObject(i) ?: continue
            val chId = ch.optString("id").trim()
            val number = ch.optDouble("number", 0.0).toFloat()
            val suffix = if (number == number.toInt().toFloat()) number.toInt().toString() else number.toString()
            val title = ch.optString("title").trim().ifBlank { "Capítulo $suffix" }
            val dateUpload = ch.optString("releasedAt").trim().take(10)
            chapters += ChapterModel(
                id = if (chId.isNotEmpty()) "geasscomics:$chId" else "geasscomics:$slug:$suffix",
                title = title,
                chapterUrl = "$baseUrl/read/$slug/$suffix",
                chapterNumber = number,
                dateUpload = dateUpload,
                language = "pt-br"
            )
        }
        return chapters
            .distinctBy { it.chapterNumber }
            .sortedByDescending { it.chapterNumber }
    }

    override suspend fun getPages(chapterUrl: String): List<String> = withContext(Dispatchers.IO) {
        val clean = chapterUrl.trim().trimEnd('/').substringBefore('?')
        val parts = if (clean.contains("/read/")) {
            clean.substringAfter("/read/").split('/').filter { it.isNotBlank() }
        } else {
            clean.split('/').filter { it.isNotBlank() }.takeLast(2)
        }
        if (parts.size < 2) throw IOException("URL de capítulo inválida para Geass Comics.")
        val slug = parts[0]
        val number = parts[1]
        val pages = parsePages(fetch("$apiUrl/api/works/$slug/chapters/$number"))
        if (pages.isEmpty()) throw IOException("Geass Comics não retornou páginas para este capítulo.")
        pages
    }

    internal fun parsePages(json: String): List<String> {
        val root = JSONObject(json)
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONArray("pages") ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val raw = arr.optString(i)
            val resolved = absoluteUrl(raw)
            if (resolved.isNotBlank()) list += resolved
        }
        return list
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).trim().takeIf(String::isNotBlank) }
    }
}
