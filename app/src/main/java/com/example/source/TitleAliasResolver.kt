package com.example.source

import com.example.data.network.KitsuApiService
import com.example.data.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedTitleGroup(
    val aliases: List<String>
) {
    /** Best distinct Latin-script queries to try against sources that missed the original query. */
    fun searchCandidates(originalQuery: String, limit: Int = 3): List<String> {
        val originalNorm = normalizeAliasKey(originalQuery)
        val seen = mutableSetOf(originalNorm, originalNorm.replace(" ", ""))
        val latinAliases = aliases
            .map { it.trim() }
            .filter { it.length >= 4 && isMostlyLatin(it) }
            .sortedWith(
                compareByDescending<String> { it.contains(' ') && it.length in 6..48 }
                    .thenBy { it.length }
            )
        val picked = mutableListOf<String>()
        for (alias in latinAliases) {
            val norm = normalizeAliasKey(alias)
            val compact = norm.replace(" ", "")
            if (norm.length < 4 || norm in seen || compact in seen) continue
            seen += norm
            seen += compact
            picked += alias
            if (picked.size >= limit) break
        }
        return picked
    }

    /** True if a manga title matches any alias in this resolved work cluster. */
    fun matches(title: String, altTitles: List<String> = emptyList()): Boolean {
        val aliasKeys = aliases.map(::normalizeAliasKey).filter { it.length >= 4 }
        val aliasCompact = aliasKeys.map { it.replace(" ", "") }.filter { it.length >= 5 }
        val candidates = (listOf(title) + altTitles).map(::normalizeAliasKey).filter { it.length >= 4 }
        for (cand in candidates) {
            val candCompact = cand.replace(" ", "")
            if (aliasKeys.any { it == cand || (it.length >= 6 && cand.contains(it)) || (cand.length >= 6 && it.contains(cand)) }) {
                return true
            }
            if (candCompact.length >= 6 && aliasCompact.any { it == candCompact || (it.length >= 8 && candCompact.contains(it)) || (candCompact.length >= 8 && it.contains(candCompact)) }) {
                return true
            }
        }
        return false
    }
}

private val aliasCombiningMarks = Regex("""\p{M}+""")
private val aliasNonAlphaNum = Regex("""[^a-z0-9\s]""")
private val aliasSpaces = Regex("""\s+""")

internal fun normalizeAliasKey(raw: String): String {
    if (raw.isBlank()) return ""
    val nfd = Normalizer.normalize(raw, Normalizer.Form.NFD)
    return nfd.replace(aliasCombiningMarks, "")
        .lowercase(Locale.ROOT)
        .replace(aliasNonAlphaNum, " ")
        .replace(aliasSpaces, " ")
        .trim()
}

private fun isMostlyLatin(value: String): Boolean {
    val letters = value.filter { it.isLetter() }
    if (letters.isEmpty()) return value.any { it.isDigit() }
    val latin = letters.count { it.code < 0x0250 }
    return latin.toFloat() / letters.length.toFloat() >= 0.8f
}

/**
 * Resolves alternative manga titles across languages (EN, Romaji, JP, KR, PT, etc.)
 * using Kitsu and AniList public APIs with in-memory caching and tight timeouts.
 */
class TitleAliasResolver(
    private val kitsuLookup: suspend (String) -> List<ResolvedTitleGroup> = { query ->
        fetchKitsuAliases(RetrofitClient.kitsuApiService, query)
    },
    private val anilistLookup: suspend (String) -> List<ResolvedTitleGroup> = { query ->
        fetchAniListAliases(query)
    }
) {
    private val cache = ConcurrentHashMap<String, List<ResolvedTitleGroup>>()

    suspend fun resolve(query: String): List<ResolvedTitleGroup> {
        val trimmed = query.trim()
        if (trimmed.length < 3) return emptyList()
        val key = normalizeAliasKey(trimmed)
        if (key.length < 3) return emptyList()
        cache[key]?.let { return it }

        val groups = coroutineScope {
            val kitsuDeferred = async {
                withTimeoutOrNull(4_000L) {
                    runCatching { kitsuLookup(trimmed) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val anilistDeferred = async {
                withTimeoutOrNull(4_000L) {
                    runCatching { anilistLookup(trimmed) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            mergeOverlappingGroups(kitsuDeferred.await() + anilistDeferred.await())
        }

        if (groups.isNotEmpty()) {
            cache[key] = groups
        }
        return groups
    }

    companion object {
        val default = TitleAliasResolver()

        private val anilistClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS)
                .build()
        }

        private suspend fun fetchKitsuAliases(service: KitsuApiService, query: String): List<ResolvedTitleGroup> =
            withContext(Dispatchers.IO) {
                val response = service.searchManga(query = query, limit = 2)
                response.data.orEmpty().mapNotNull { item ->
                    val attrs = item.attributes ?: return@mapNotNull null
                    val collected = buildList {
                        attrs.canonicalTitle?.let(::add)
                        attrs.titles?.values?.let(::addAll)
                        attrs.abbreviatedTitles?.let(::addAll)
                    }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    if (collected.isEmpty()) null else ResolvedTitleGroup(collected)
                }
            }

        private suspend fun fetchAniListAliases(query: String): List<ResolvedTitleGroup> =
            withContext(Dispatchers.IO) {
                val payload = JSONObject()
                    .put(
                        "query",
                        "query(\$s:String){Page(perPage:2){media(search:\$s,type:MANGA){title{romaji english native} synonyms}}}"
                    )
                    .put("variables", JSONObject().put("s", query))
                    .toString()
                val request = Request.Builder()
                    .url("https://graphql.anilist.co")
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                anilistClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext emptyList()
                    val body = response.body?.string().orEmpty()
                    parseAniListAliasResponse(body)
                }
            }

        internal fun parseAniListAliasResponse(json: String): List<ResolvedTitleGroup> {
            val media = JSONObject(json)
                .optJSONObject("data")
                ?.optJSONObject("Page")
                ?.optJSONArray("media")
                ?: return emptyList()
            val result = mutableListOf<ResolvedTitleGroup>()
            for (i in 0 until media.length()) {
                val item = media.optJSONObject(i) ?: continue
                val title = item.optJSONObject("title")
                val collected = buildList {
                    title?.optString("romaji")?.let(::add)
                    title?.optString("english")?.let(::add)
                    title?.optString("native")?.let(::add)
                    val synonyms = item.optJSONArray("synonyms")
                    if (synonyms != null) {
                        for (j in 0 until synonyms.length()) {
                            synonyms.optString(j)?.let(::add)
                        }
                    }
                }.map { it.trim() }.filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }.distinct()
                if (collected.isNotEmpty()) {
                    result += ResolvedTitleGroup(collected)
                }
            }
            return result
        }

        internal fun mergeOverlappingGroups(groups: List<ResolvedTitleGroup>): List<ResolvedTitleGroup> {
            if (groups.size <= 1) return groups
            val merged = mutableListOf<MutableList<String>>()
            for (group in groups) {
                val keys = group.aliases.map(::normalizeAliasKey).filter { it.length >= 4 }.toSet()
                val existing = merged.firstOrNull { list ->
                    list.any { normalizeAliasKey(it) in keys }
                }
                if (existing != null) {
                    val existingLower = existing.map { it.lowercase(Locale.ROOT) }.toMutableSet()
                    for (alias in group.aliases) {
                        if (existingLower.add(alias.lowercase(Locale.ROOT))) {
                            existing += alias
                        }
                    }
                } else {
                    merged += group.aliases.toMutableList()
                }
            }
            return merged.map { ResolvedTitleGroup(it) }
        }
    }
}
