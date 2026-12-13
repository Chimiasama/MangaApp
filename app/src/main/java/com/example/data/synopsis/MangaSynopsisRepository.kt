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
    private val sourceName: (String) -> String = { "Fonte da obra" }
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
