package com.example.home

import com.example.source.BrowseFilterRequest
import com.example.source.CatalogFilters
import com.example.source.MangaModel

/** Temporary home selections; language is resolved by the source's chapter-language query. */
data class HomeQuickFilters(
    val sourceId: String = "all",
    val language: String = "all",
    val genreId: String? = null,
    val catalogFilters: CatalogFilters = CatalogFilters()
) {
    val classifications: CatalogFilters get() =
        if (genreId != null && genreId !in catalogFilters.excluded) {
            catalogFilters.copy(included = catalogFilters.included + genreId)
        } else {
            catalogFilters
        }

    val isActive get() = sourceId != "all" || language != "all" || classifications.isActive

    fun catalogRequest(section: BrowseFilterRequest): BrowseFilterRequest = section.copy(
        sourceId = if (sourceId != "all") sourceId else section.sourceId,
        language = if (language != "all") language else section.language,
        filters = if (classifications.isActive) classifications else section.filters
    )

    fun matches(manga: MangaModel): Boolean =
        (sourceId == "all" || manga.sourceId == sourceId) && classifications.matches(manga)

    fun searchRequest() = BrowseFilterRequest("", sourceId, language, "all", classifications)
}
