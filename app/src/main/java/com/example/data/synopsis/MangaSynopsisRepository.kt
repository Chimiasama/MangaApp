package com.example.data.synopsis

import com.example.data.network.JikanApiService
import com.example.data.network.model.JikanMangaDataDto
import com.example.source.MangaModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.text.Normalizer
import java.util.Locale

class MangaSynopsisRepository(
    private val api: JikanApiService,
    private val translator: SynopsisTranslator,
    private val cache: SynopsisCache,
    private val details: suspend (MangaModel) -> MangaModel,
    private val sourceName: (String) -> String = { "Fonte da obra" },
    private val externalSynopsisLookup: suspend (MangaModel) -> Pair<String, String>? = ::fetchExternalSynopsis
) {
    private val lock = Mutex()

    suspend fun load(manga: MangaModel): PortugueseSynopsis = lock.withLock {
        val key = "${manga.sourceId}:${manga.url}"
        cache.get(key)?.let { return@withLock it }
        manga.malId?.let { cache.get("mal:$it") }?.let { return@withLock it }
        val original = cleanSynopsis(manga.description).takeIf { it.isNotBlank() }
            ?.let { text -> optional { translator.originalPortuguese(text) } }
        if (original != null) return@withLock PortugueseSynopsis(original.text, sourceName(manga.sourceId), false)
            .also { save(key, it) }
        var enriched = manga
        if (manga.sourceId == "mangadex" && manga.malId == null) {
            enriched = optional { withTimeoutOrNull(15_000) { details(manga) } } ?: manga
        }
        val cached = enriched.malId?.let { cache.get("mal:$it") }
        if (cached != null) { save(key, cached); return@withLock cached }
        val candidate = optional { withTimeoutOrNull(8_000) { findMalManga(enriched) } }
        val malText = candidate?.synopsis?.let(::cleanSynopsis).orEmpty()
        var missingModel: TranslationModelRequiredException? = null
        if (malText.isNotBlank()) {
            // A translation failure never causes foreign MAL text to be shown as Portuguese.
            val result = optional {
                try { translator.toPortuguese(malText, "en") }
                catch (missing: TranslationModelRequiredException) { missingModel = missing; null }
            }
            if (result != null) {
                currentCoroutineContext().ensureActive()
                return@withLock PortugueseSynopsis(result.text, "MyAnimeList", result.translated, candidate!!.malId)
                    .also { save(key, it); save("mal:${candidate.malId}", it) }
            }
        }
        // Fallback to AniList & Kitsu (fast public metadata APIs unaffected by Cloudflare on HTML sources like MangaDash).
        val externalSynopsis = optional { withTimeoutOrNull(8_000) { externalSynopsisLookup(enriched) } }
        if (externalSynopsis != null) {
            val (extText, extSource) = externalSynopsis
            val result = optional {
                try { translator.toPortuguese(extText, "en") }
                catch (missing: TranslationModelRequiredException) { missingModel = missing; null }
            }
            if (result != null) {
                currentCoroutineContext().ensureActive()
                return@withLock PortugueseSynopsis(result.text, extSource, result.translated)
                    .also { save(key, it) }
            }
        }
        if (cleanSynopsis(enriched.description).isBlank()) enriched = optional { details(enriched) } ?: enriched
        val description = cleanSynopsis(enriched.description)
        if (description.isBlank()) throw (missingModel ?: IOException("Sinopse indisponível para esta obra."))
        val result = try { translator.toPortuguese(description, null) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { throw (missingModel ?: error) }
        currentCoroutineContext().ensureActive()
        PortugueseSynopsis(result.text, sourceName(manga.sourceId), result.translated).also { save(key, it) }
    }
    private suspend fun findMalManga(manga: MangaModel): JikanMangaDataDto? {
        manga.malId?.takeIf { it > 0 }?.let { id ->
            return api.getManga(id).data?.takeIf { it.malId == id }
        }
        val queries = (listOf(manga.title) + manga.alternativeTitles).map(::cleanSynopsisTitle).filter { it.isNotBlank() }.distinct().take(3)
        for (query in queries) {
            val results = api.searchManga(query, 12).data.orEmpty()
            selectMalSynopsis(manga, results)?.let { return it }
        }
        return null
    }
    private suspend fun <T> optional(block: suspend () -> T): T? = try { block() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    private fun save(key: String, result: PortugueseSynopsis) {
        try { cache.put(key, result) } catch (error: Exception) { android.util.Log.w("Synopsis", "Não foi possível guardar a sinopse em cache", error) }
    }
}
internal fun cleanSynopsisTitle(title: String) = title.replace(Regex("(?i)\\((?:pt-br|color|full color|colored|official)\\)|\\[(?:pt-br|color|full color|colored)\\]"), "").trim()
internal fun synopsisTitleKey(title: String) = Normalizer.normalize(cleanSynopsisTitle(title).replace('×', 'x'), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
internal fun selectMalSynopsis(manga: MangaModel, results: List<JikanMangaDataDto>): JikanMangaDataDto? {
    val names = (listOf(manga.title) + manga.alternativeTitles).map(::synopsisTitleKey).filter { it.isNotBlank() }.toSet()
    val matches = results.filter { result ->
        val titles = listOfNotNull(result.title, result.titleEnglish, result.titleJapanese) + result.titleSynonyms.orEmpty() + result.titles.orEmpty().mapNotNull { it.title }
        result.type?.lowercase(Locale.ROOT) !in setOf("novel", "light novel") && titles.any { synopsisTitleKey(it) in names }
    }.distinctBy { it.malId }
    if (matches.size == 1) return matches.single()
    return manga.year?.let { year -> matches.filter { it.published?.from?.take(4)?.toIntOrNull() == year }.singleOrNull() }
}
internal fun cleanSynopsis(raw: String): String {
    val text = org.jsoup.Jsoup.parse(raw.replace("<br>", "\n").replace("<br/>", "\n")).wholeText()
        .replace(Regex("\\[Written by MAL Rewrite\\]", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
        .replace("**", "").trim()
    if (text.lowercase(Locale.ROOT) in setOf("", "sem descrição disponível.", "sem sinopse disponível.", "no synopsis available", "no synopsis information has been added to this title. help improve our database by adding a synopsis here.")) return ""
    if (text.length > 40_000) throw IOException("A sinopse é longa demais para a prévia.")
    return text
}

private val synopsisHttpClient by lazy {
    okhttp3.OkHttpClient.Builder()
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
        .build()
}

internal suspend fun fetchExternalSynopsis(manga: MangaModel): Pair<String, String>? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val queries = (listOf(manga.title) + manga.alternativeTitles)
            .map(::cleanSynopsisTitle)
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
        val allowedKeys = (listOf(manga.title) + manga.alternativeTitles)
            .map(::synopsisTitleKey)
            .filter { it.isNotBlank() }
            .toSet()

        // 1. Try AniList GraphQL (fast, rich descriptions, no Cloudflare block).
        for (query in queries) {
            val aniList = runCatching { fetchAniListSynopsis(query, allowedKeys) }.getOrNull()
            if (aniList != null) return@withContext aniList to "AniList"
        }

        // 2. Fallback to Kitsu JSON:API.
        for (query in queries) {
            val kitsu = runCatching {
                val response = com.example.data.network.RetrofitClient.kitsuApiService.searchManga(query, limit = 3)
                response.data.orEmpty().firstNotNullOfOrNull { item ->
                    val attrs = item.attributes ?: return@firstNotNullOfOrNull null
                    val titles = buildList {
                        attrs.canonicalTitle?.let(::add)
                        attrs.titles?.values?.let(::addAll)
                        attrs.abbreviatedTitles?.let(::addAll)
                    }
                    if (titles.none { synopsisTitleKey(it) in allowedKeys }) return@firstNotNullOfOrNull null
                    attrs.synopsis?.let(::cleanSynopsis)?.takeIf { it.isNotBlank() }
                }
            }.getOrNull()
            if (kitsu != null) return@withContext kitsu to "Kitsu"
        }
        null
    }

private fun fetchAniListSynopsis(query: String, allowedKeys: Set<String>): String? {
    val payload = org.json.JSONObject()
        .put(
            "query",
            "query(\$s:String){Page(perPage:3){media(search:\$s,type:MANGA){title{romaji english native} synonyms description(asHtml:false)}}}"
        )
        .put("variables", org.json.JSONObject().put("s", query))
        .toString()
    val mediaType = "application/json".toMediaTypeOrNull() ?: return null
    val request = okhttp3.Request.Builder()
        .url("https://graphql.anilist.co")
        .header("Content-Type", "application/json")
        .header("Accept", "application/json")
        .post(okhttp3.RequestBody.Companion.run { payload.toRequestBody(mediaType) })
        .build()
    return synopsisHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@use null
        val media = org.json.JSONObject(response.body?.string().orEmpty())
            .optJSONObject("data")
            ?.optJSONObject("Page")
            ?.optJSONArray("media")
            ?: return@use null
        for (i in 0 until media.length()) {
            val item = media.optJSONObject(i) ?: continue
            val titleObj = item.optJSONObject("title")
            val titles = buildList {
                titleObj?.optString("romaji")?.let(::add)
                titleObj?.optString("english")?.let(::add)
                titleObj?.optString("native")?.let(::add)
                val syn = item.optJSONArray("synonyms")
                if (syn != null) for (j in 0 until syn.length()) syn.optString(j)?.let(::add)
            }
            if (titles.none { synopsisTitleKey(it) in allowedKeys }) continue
            val desc = item.optString("description").let(::cleanSynopsis)
            if (desc.isNotBlank()) return@use desc
        }
        null
    }
}

private fun String.toMediaTypeOrNull(): okhttp3.MediaType? =
    runCatching { okhttp3.MediaType.Companion.run { this@toMediaTypeOrNull.toMediaType() } }.getOrNull()

