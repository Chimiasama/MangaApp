package com.example.data.network.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class KitsuMangaResponse(
    val data: List<KitsuMangaData>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class KitsuMangaData(
    val id: String? = null,
    val type: String? = null,
    val attributes: KitsuMangaAttributes? = null
)

@JsonClass(generateAdapter = true)
data class KitsuMangaAttributes(
    val canonicalTitle: String? = null,
    val titles: Map<String, String>? = emptyMap(),
    val abbreviatedTitles: List<String>? = emptyList(),
    val synopsis: String? = null,
    val averageRating: String? = null,
    val subtype: String? = null,
    val status: String? = null,
    @param:Json(name = "posterImage") val posterImage: KitsuImageDto? = null
)

@JsonClass(generateAdapter = true)
data class KitsuImageDto(
    val tiny: String? = null,
    val small: String? = null,
    val medium: String? = null,
    val large: String? = null,
    val original: String? = null
)
