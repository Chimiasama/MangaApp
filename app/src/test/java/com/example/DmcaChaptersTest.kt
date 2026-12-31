package com.example

import com.example.data.mapping.MangaDexMapper
import com.example.data.network.MangaDexApiService
import com.example.data.network.model.MangaDexAtHomeResponse
import com.example.data.network.model.MangaDexChapterAttributesDto
import com.example.data.network.model.MangaDexChapterDto
import com.example.data.network.model.MangaDexChapterFeedResponse
import com.example.data.network.model.MangaDexMangaDetailsResponse
import com.example.data.network.model.MangaDexMangaListResponse
import com.example.source.ChapterModel
import com.example.source.MangaDexSource
import com.example.ui.screens.ChapterDisplayEntry
import com.example.ui.screens.buildChapterDisplayEntries
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DmcaChaptersTest {

    private fun chapter(num: Float, unavailable: Boolean, id: String = "ch-$num") = ChapterModel(
        id = id,
        title = "Capítulo ${if (num % 1f == 0f) num.toInt() else num}",
        chapterUrl = "https://api.mangadex.org/chapter/$id",
        chapterNumber = num,
        language = "pt-br",
        isUnavailable = unavailable
    )

    @Test
    fun `groups consecutive unavailable chapters while keeping available runs intact`() {
        val sorted = listOf(
            chapter(1f, unavailable = true),
            chapter(2f, unavailable = true),
            chapter(3f, unavailable = true),
            chapter(4f, unavailable = false),
            chapter(5f, unavailable = false),
            chapter(6f, unavailable = true),
            chapter(7f, unavailable = false)
        )

        val entries = buildChapterDisplayEntries(sorted, chunkSize = 50)
        assertEquals(4, entries.size)
        assertTrue(entries[0] is ChapterDisplayEntry.UnavailableGroup)
        assertEquals(listOf(1f, 2f, 3f), entries[0].chapters.map { it.chapterNumber })

        assertTrue(entries[1] is ChapterDisplayEntry.AvailableChunk)
        assertEquals(listOf(4f, 5f), entries[1].chapters.map { it.chapterNumber })

        assertTrue(entries[2] is ChapterDisplayEntry.UnavailableGroup)
        assertEquals(listOf(6f), entries[2].chapters.map { it.chapterNumber })

        assertTrue(entries[3] is ChapterDisplayEntry.AvailableChunk)
        assertEquals(listOf(7f), entries[3].chapters.map { it.chapterNumber })
    }

    @Test
    fun `maps isUnavailable from MangaDex DTO to ChapterModel`() {
        val dto = MangaDexChapterDto(
            id = "dmca-1",
            attributes = MangaDexChapterAttributesDto(
                chapter = "1",
                translatedLanguage = "pt-br",
                pages = 25,
                isUnavailable = true
            )
        )
        val model = MangaDexMapper.toChapterModel(dto)
        assertTrue(model.isUnavailable)
    }

    @Test
    fun `getChapters passes includeUnavailable and prefers readable duplicate over DMCA`() = runBlocking {
        var capturedIncludeUnavailable: Int? = null
        val fakeApi = object : MangaDexApiService {
            override suspend fun getMangaList(
                limit: Int,
                offset: Int,
                title: String?,
                year: Int?,
                translatedLanguages: List<String>?,
                orderFollowedCount: String?,
                orderRelevance: String?,
                includes: List<String>,
                contentRatings: List<String>,
                userAgent: String,
                authors: List<String>?
            ): MangaDexMangaListResponse = MangaDexMangaListResponse()

            override suspend fun getMangaDetails(
                mangaId: String,
                includes: List<String>,
                userAgent: String
            ): MangaDexMangaDetailsResponse = MangaDexMangaDetailsResponse()

            override suspend fun getChapterFeed(
                mangaId: String,
                limit: Int,
                offset: Int,
                translatedLanguages: List<String>?,
                orderChapter: String,
                contentRatings: List<String>,
                includeUnavailable: Int?,
                userAgent: String
            ): MangaDexChapterFeedResponse {
                capturedIncludeUnavailable = includeUnavailable
                return MangaDexChapterFeedResponse(
                    total = 3,
                    data = listOf(
                        MangaDexChapterDto(
                            id = "ch1-dmca",
                            attributes = MangaDexChapterAttributesDto(
                                volume = "1",
                                chapter = "1",
                                translatedLanguage = "pt-br",
                                pages = 22,
                                isUnavailable = true
                            )
                        ),
                        MangaDexChapterDto(
                            id = "ch2-dmca",
                            attributes = MangaDexChapterAttributesDto(
                                volume = "1",
                                chapter = "2",
                                translatedLanguage = "pt-br",
                                pages = 20,
                                isUnavailable = true
                            )
                        ),
                        MangaDexChapterDto(
                            id = "ch2-ok",
                            attributes = MangaDexChapterAttributesDto(
                                volume = "1",
                                chapter = "2",
                                translatedLanguage = "pt-br",
                                pages = 20,
                                isUnavailable = false
                            )
                        )
                    )
                )
            }

            override suspend fun getAtHomeServer(
                chapterId: String,
                userAgent: String
            ): MangaDexAtHomeResponse = MangaDexAtHomeResponse()
        }

        val source = MangaDexSource(apiService = fakeApi)
        val chapters = source.getChapters("https://api.mangadex.org/manga/test-id", "pt-br")

        assertEquals(1, capturedIncludeUnavailable)
        assertEquals(2, chapters.size)
        assertTrue(chapters[0].isUnavailable)
        assertEquals("ch1-dmca", chapters[0].id)
        assertFalse(chapters[1].isUnavailable)
        assertEquals("ch2-ok", chapters[1].id)
    }
}
