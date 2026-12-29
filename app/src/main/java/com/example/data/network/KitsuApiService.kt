package com.example.data.network

import com.example.data.network.model.KitsuMangaResponse
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query

/** Public Kitsu JSON:API service (no API key required for public GET metadata). */
interface KitsuApiService {
    @Headers("Accept: application/vnd.api+json")
    @GET("manga")
    suspend fun searchManga(
        @Query("filter[text]") query: String,
        @Query("page[limit]") limit: Int = 10
    ): KitsuMangaResponse

    @Headers("Accept: application/vnd.api+json")
    @GET("trending/manga")
    suspend fun getTrendingManga(
        @Query("limit") limit: Int = 15
    ): KitsuMangaResponse
}
