package com.example.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.io.IOException

/**
 * Concrete [MangaSource] backed by Atsumaru's public JSON endpoints (https://atsu.moe).
 * Uses [SourceHttp.get] so rate limiting and human verification handling are shared with all sources.
 */
class AtsumaruSource(
    private val fetch: suspend (String) -> String = SourceHttp::get
) : MangaSource {

    override val id: String = "atsumaru"
    override val name: String = "Atsumaru"
    override val baseUrl: String = "https://atsu.moe"
    private val cdnBaseUrl: String = "https://cdn.atsu.moe"
    override val isNsfw: Boolean = false
    override val lang: String = "en"
    override val supportedLanguages: Set<String> = setOf("en")
    override val canAggregateChapters: Boolean = false
    override val filterSupportNote: String =
        "Atsumaru fornece catálogo em inglês via API JSON. Gêneros e detalhes são carregados da página da obra."

    internal fun resolveAssetUrl(path: String?): String {
        val raw = path?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return when {
            raw.startsWith("https://atsu.moe/static/") -> "$cdnBaseUrl${raw.removePrefix(baseUrl)}"
            raw.startsWith("http://atsu.moe/static/") -> "$cdnBaseUrl${raw.removePrefix("http://atsu.moe")}"
            raw.startsWith("https://") || raw.startsWith("http://") -> raw
            raw.startsWith("/static/") -> "$cdnBaseUrl$raw"
            raw.startsWith("/") -> "$cdnBaseUrl/static$raw"
            else -> "$cdnBaseUrl/static/$raw"
        }
    }

    internal fun extractMangaId(mangaUrl: String): String {
        val trimmed = mangaUrl.trim().trimEnd('/')
        return when {
            trimmed.contains("/manga/") -> trimmed.substringAfter("/manga/").substringBefore('/').substringBefore('?')
            trimmed.contains("/read/") -> trimmed.substringAfter("/read/").substringBefore('/').substringBefore('?')
            else -> trimmed.substringAfterLast('/').substringBefore('?')
        }.trim()
    }

    override suspend fun getPopularManga(): List<MangaModel> = getPopularManga(lang)

    override suspend fun getPopularManga(language: String): List<MangaModel> = withContext(Dispatchers.IO) {
        if (!supportsLanguage(language)) return@withContext emptyList()
        val url = "$baseUrl/api/home2/popular".toHttpUrl().newBuilder()
            .addQueryParameter("offset", "0")
            .addQueryParameter("limit", "30")
            .addQueryParameter("types", "Manga,Manhwa,Manhua")
            .addQueryParameter("mediums", "Comic")
            .addQueryParameter("timeframe", "daily")
            .build()
            .toString()
        parseBrowseItems(fetch(url))
    }

    internal fun parseBrowseItems(json: String): List<MangaModel> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<MangaModel>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val mangaId = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (mangaId.isEmpty() || title.isEmpty()) continue
            if (obj.optBoolean("isAdult", false)) continue
            val cover = obj.optString("largeImage")
                .ifBlank { obj.optString("image") }
                .ifBlank { obj.optString("mediumImage") }
                .ifBlank { obj.optString("posterMedium").replace("-medium.", "-large.") }
            val rating = obj.optDouble("mbRating", Double.NaN).takeUnless { it.isNaN() || it <= 0.0 }
            list += MangaModel(
                url = "$baseUrl/manga/$mangaId",
                id = mangaId,
                title = title,
                coverUrl = resolveAssetUrl(cover),
                sourceId = id,
                rating = rating,
                isNsfw = false,
                updatedAt = obj.optLong("updatedAt", 0L).takeIf { it > 0L }?.let { millis ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date(millis))
                }.orEmpty()
            )
        }
        return list.distinctBy { it.url }
    }

    override suspend fun searchManga(query: String): List<MangaModel> = searchManga(query, lang)

    override suspend fun searchManga(query: String, language: String): List<MangaModel> = withContext(Dispatchers.IO) {
        if (!supportsLanguage(language)) return@withContext emptyList()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext getPopularManga(language)
        val url = "$baseUrl/collections/manga/documents/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", trimmed)
            .addQueryParameter("query_by", "title,englishTitle,otherNames,authors,acronyms")
            .addQueryParameter("query_by_weights", "4,3,2,2,1")
            .addQueryParameter("num_typos", "4,3,2,1,0")
            .addQueryParameter("prefix", "true,true,true,true,false")
            .addQueryParameter("include_fields", "id,title,posterMedium,englishTitle,otherNames")
            .addQueryParameter("filter_by", "medium:!=[`Novel`] && isAdult:=false && hidden:!=true")
            .addQueryParameter("page", "1")
            .addQueryParameter("per_page", "25")
            .addQueryParameter("infix", "off,off,fallback,off,off")
            .build()
            .toString()
        parseSearchResults(fetch(url))
    }

    internal fun parseSearchResults(json: String): List<MangaModel> {
        val root = JSONObject(json)
        val hits = root.optJSONArray("hits") ?: return emptyList()
        val list = mutableListOf<MangaModel>()
        for (i in 0 until hits.length()) {
            val doc = hits.optJSONObject(i)?.optJSONObject("document") ?: continue
            val mangaId = doc.optString("id").trim()
            val title = doc.optString("title").trim()
            if (mangaId.isEmpty() || title.isEmpty()) continue
            val cover = doc.optString("posterMedium").replace("-medium.", "-large.")
                .ifBlank { doc.optString("largeImage") }
            val altTitles = buildList {
                doc.optString("englishTitle").trim().takeIf { it.isNotEmpty() }?.let(::add)
                val otherNames = doc.optJSONArray("otherNames")
                if (otherNames != null) {
                    for (j in 0 until otherNames.length()) {
                        otherNames.optString(j).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }.distinct()
            list += MangaModel(
                url = "$baseUrl/manga/$mangaId",
                id = mangaId,
                title = title,
                coverUrl = resolveAssetUrl(cover),
                sourceId = id,
                isNsfw = false,
                alternativeTitles = altTitles
            )
        }
        return list.distinctBy { it.url }
    }

    override suspend fun getMangaDetails(mangaUrl: String): MangaModel = withContext(Dispatchers.IO) {
        val mangaId = extractMangaId(mangaUrl)
        if (mangaId.isEmpty()) throw IOException("URL de mangá inválida para Atsumaru.")
        val url = "$baseUrl/api/manga/page".toHttpUrl().newBuilder()
            .addQueryParameter("id", mangaId)
            .build()
            .toString()
        parseMangaDetails(fetch(url), mangaId)
    }

    internal fun parseMangaDetails(json: String, fallbackId: String): MangaModel {
        val page = JSONObject(json).optJSONObject("mangaPage")
            ?: throw IOException("Resposta inválida da Atsumaru ao carregar detalhes.")
        val mangaId = page.optString("id").ifBlank { fallbackId }
        val title = page.optString("title").trim().ifBlank { throw IOException("Obra sem título na Atsumaru.") }
        val posterObj = page.optJSONObject("poster")
        val coverPath = posterObj?.optString("image").orEmpty()
            .ifBlank { posterObj?.optString("mediumImage").orEmpty() }
        val description = page.optString("synopsis").trim()
        val status = page.optString("status").trim().ifBlank { "Unknown" }
        val year = page.optLong("released", 0L).takeIf { it > 0L }?.let { millis ->
            java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = millis
            }.get(java.util.Calendar.YEAR).takeIf { it in 1900..2100 }
        }
        val authors = page.optJSONArray("authors")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name")?.trim()?.takeIf(String::isNotBlank) }
        }.orEmpty().joinToString(", ")
        val genres = buildList {
            page.optJSONArray("genres")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf(String::isNotBlank)?.let(::add)
                }
            }
            page.optJSONArray("tags")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf(String::isNotBlank)?.let(::add)
                }
            }
        }.distinct()
        val rating = page.optDouble("avgRating", Double.NaN).takeUnless { it.isNaN() || it <= 0.0 }
        val origLang = when (page.optString("type").lowercase()) {
            "manhwa", "manwha" -> "ko"
            "manhua" -> "zh"
            "manga" -> "ja"
            else -> ""
        }
        return MangaModel(
            url = "$baseUrl/manga/$mangaId",
            id = mangaId,
            title = title,
            coverUrl = resolveAssetUrl(coverPath),
            description = description,
            genres = genres,
            sourceId = id,
            status = status,
            author = authors,
            year = year,
            originalLanguage = origLang,
            rating = rating,
            isNsfw = false
        )
    }

    override suspend fun getChapters(mangaUrl: String): List<ChapterModel> = getChapters(mangaUrl, lang)

    override suspend fun getChapters(mangaUrl: String, language: String): List<ChapterModel> = withContext(Dispatchers.IO) {
        if (!supportsLanguage(language)) return@withContext emptyList()
        val mangaId = extractMangaId(mangaUrl)
        if (mangaId.isEmpty()) throw IOException("URL de mangá inválida para Atsumaru.")
        val url = "$baseUrl/api/manga/allChapters".toHttpUrl().newBuilder()
            .addQueryParameter("mangaId", mangaId)
            .build()
            .toString()
        parseChapters(fetch(url), mangaId)
    }

    internal fun parseChapters(json: String, mangaId: String): List<ChapterModel> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("chapters") ?: return emptyList()
        val chapters = mutableListOf<ChapterModel>()
        for (i in 0 until arr.length()) {
            val ch = arr.optJSONObject(i) ?: continue
            val chId = ch.optString("id").trim()
            if (chId.isEmpty()) continue
            val number = ch.optDouble("number", 0.0).toFloat()
            val title = ch.optString("title").trim().ifBlank { "Chapter $number" }
            val dateRaw = ch.opt("createdAt")
            val dateUpload = when (dateRaw) {
                is Number -> dateRaw.toLong().takeIf { it > 0L }?.let { millis ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date(millis))
                }.orEmpty()
                is String -> dateRaw.take(10)
                else -> ""
            }
            chapters += ChapterModel(
                id = "atsumaru:$mangaId:$chId",
                title = title,
                chapterUrl = "$baseUrl/read/$mangaId/$chId",
                chapterNumber = number,
                dateUpload = dateUpload,
                language = "en"
            )
        }
        return chapters
            .distinctBy { it.chapterNumber }
            .sortedByDescending { it.chapterNumber }
    }

    override suspend fun getPages(chapterUrl: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = chapterUrl.trim().trimEnd('/').substringBefore('?')
        val parts = if (trimmed.contains("/read/")) {
            trimmed.substringAfter("/read/").split('/').filter { it.isNotBlank() }
        } else {
            trimmed.split('/').filter { it.isNotBlank() }.takeLast(2)
        }
        if (parts.size < 2) throw IOException("URL de capítulo inválida para Atsumaru.")
        val mangaId = parts[0]
        val chapterId = parts[1]
        val url = "$baseUrl/api/read/chapter".toHttpUrl().newBuilder()
            .addQueryParameter("mangaId", mangaId)
            .addQueryParameter("chapterId", chapterId)
            .build()
            .toString()
        val pages = parsePages(fetch(url))
        if (pages.isEmpty()) throw IOException("Atsumaru não retornou páginas para este capítulo.")
        pages
    }

    internal fun parsePages(json: String): List<String> {
        val pagesArr = JSONObject(json).optJSONObject("readChapter")?.optJSONArray("pages") ?: return emptyList()
        val pages = mutableListOf<String>()
        for (i in 0 until pagesArr.length()) {
            val image = pagesArr.optJSONObject(i)?.optString("image").orEmpty()
            if (image.isBlank() || image.startsWith("/static/promo/")) continue
            val resolved = resolveAssetUrl(image)
            if (resolved.isNotBlank()) pages += resolved
        }
        return pages
    }
}
