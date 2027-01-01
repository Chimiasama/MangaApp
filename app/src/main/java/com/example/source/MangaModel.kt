package com.example.source

data class MangaModel(
    val url: String,
    val id: String,
    val title: String,
    val coverUrl: String,
    val description: String = "",
    val genres: List<String> = emptyList(),
    val isNsfw: Boolean = false,
    val sourceId: String,
    val author: String = "",
    val status: String = "Unknown",
    val year: Int? = null,
    val originalLanguage: String = "",
    val updatedAt: String = "",
    val rating: Double? = null,
    val contentRating: String? = null,
    val authorIds: List<String> = emptyList(),
    val malId: Int? = null,
    val alternativeTitles: List<String> = emptyList()
)

/**
 * Represents a categorized horizontal carousel section on the browse/explore home screen.
 */
data class GenreCarouselSection(
    val id: String,
    val title: String,
    val genreKey: String,
    val items: List<MangaModel> = emptyList(),
    val isContinueReading: Boolean = false,
    val displayLimit: Int = 0,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val emptyMessage: String? = null
)

