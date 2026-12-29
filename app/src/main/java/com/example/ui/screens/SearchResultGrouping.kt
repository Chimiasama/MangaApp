package com.example.ui.screens

import com.example.source.MangaModel
import java.text.Normalizer
import java.util.Locale

data class SearchWorkGroup(
    val key: String,
    val displayTitle: String,
    val items: List<MangaModel>
) {
    val sourceCount: Int get() = items.map { it.sourceId }.distinct().size
}

private val bracketTagRegex = Regex("""\[[^\]]+\]""")
private val combiningMarksRegex = Regex("""\p{M}+""")
private val nonAlphaNumSpaceRegex = Regex("""[^a-z0-9\s]""")
private val multiSpaceRegex = Regex("""\s+""")

/** Words that distinguish different editions/spin-offs and must not collapse together via prefix matching. */
private val editionMarkers = setOf(
    "color", "colored", "colorido", "digital", "full",
    "super", "gt", "daima", "kai", "gaiden", "novel",
    "anthology", "doujinshi", "oneshot", "one", "spin"
)

internal fun normalizeTitleForGrouping(raw: String): String {
    if (raw.isBlank()) return ""
    val withoutTags = raw.replace(bracketTagRegex, " ")
    val nfd = Normalizer.normalize(withoutTags, Normalizer.Form.NFD)
    val ascii = nfd.replace(combiningMarksRegex, "").lowercase(Locale.ROOT)
    return ascii
        .replace(nonAlphaNumSpaceRegex, " ")
        .replace(multiSpaceRegex, " ")
        .trim()
}

private fun compactAliasKey(normalized: String): String = normalized.replace(" ", "")

private fun aliasKeysFor(manga: MangaModel): Set<String> {
    val keys = linkedSetOf<String>()
    val candidates = listOf(manga.title) + manga.alternativeTitles
    for (raw in candidates) {
        val norm = normalizeTitleForGrouping(raw)
        if (norm.length < 3) continue
        keys += norm
        val compact = compactAliasKey(norm)
        if (compact.length >= 6) {
            keys += compact
        }
        // Handle "Main Title: Subtitle" titles from aggregators (e.g. MangaDex),
        // only when the prefix is long enough and has no edition marker difference.
        if (raw.contains(':')) {
            val prefix = normalizeTitleForGrouping(raw.substringBefore(':'))
            if (prefix.length >= 14 && prefix.split(' ').none { it in editionMarkers }) {
                keys += prefix
                val compactPrefix = compactAliasKey(prefix)
                if (compactPrefix.length >= 10) keys += compactPrefix
            }
        }
    }
    return keys
}

private fun editionSignature(title: String): Set<String> =
    normalizeTitleForGrouping(title)
        .split(' ')
        .filter { it in editionMarkers }
        .toSet()

/**
 * Groups search results that represent the same manga across different sources
 * using normalized titles, alternate titles/aliases, and Japanese spacing normalization,
 * while keeping distinct editions (e.g. Colored vs standard) separated.
 */
fun groupSearchResultsByWork(items: List<MangaModel>): List<SearchWorkGroup> {
    if (items.isEmpty()) return emptyList()
    val parent = IntArray(items.size) { it }
    fun find(x: Int): Int {
        var r = x
        while (parent[r] != r) r = parent[r]
        var cur = x
        while (cur != r) {
            val next = parent[cur]
            parent[cur] = r
            cur = next
        }
        return r
    }
    fun union(a: Int, b: Int) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) {
            // Keep the earlier (higher-relevance) index as root.
            if (ra < rb) parent[rb] = ra else parent[ra] = rb
        }
    }

    val editions = items.map { editionSignature(it.title) }
    val keyOwner = HashMap<Pair<Set<String>, String>, Int>()

    for (i in items.indices) {
        val sig = editions[i]
        for (key in aliasKeysFor(items[i])) {
            val bucketKey = sig to key
            val owner = keyOwner[bucketKey]
            if (owner == null) {
                keyOwner[bucketKey] = i
            } else {
                union(owner, i)
            }
        }
    }

    val grouped = linkedMapOf<Int, MutableList<MangaModel>>()
    for (i in items.indices) {
        val root = find(i)
        grouped.getOrPut(root) { mutableListOf() }.add(items[i])
    }

    return grouped.entries.map { (_, groupItems) ->
        val displayTitle = groupItems.first().title.trim()
        val sortedItems = groupItems.sortedBy { it.sourceId.lowercase(Locale.ROOT) }
        val key = "${normalizeTitleForGrouping(displayTitle)}#${groupItems.first().url.hashCode()}"
        SearchWorkGroup(
            key = key,
            displayTitle = displayTitle,
            items = sortedItems
        )
    }
}
