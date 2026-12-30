package com.example

import com.example.source.AtsumaruSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AtsumaruSourceTest {

    @Test
    fun `parses popular items skipping adult entries and resolving cover urls`() = runBlocking {
        val sample = """
            {"items":[
              {"id":"0OElQ","title":"Blue Lock","largeImage":"posters/blue-large.avif","isAdult":false,"mbRating":8.24,"updatedAt":1752295945579},
              {"id":"nsfw1","title":"Adult Work","largeImage":"posters/nsfw.avif","isAdult":true}
            ]}
        """.trimIndent()
        val source = AtsumaruSource { sample }
        val items = source.getPopularManga("en")
        assertEquals(1, items.size)
        assertEquals("0OElQ", items[0].id)
        assertEquals("https://atsu.moe/manga/0OElQ", items[0].url)
        assertEquals("https://cdn.atsu.moe/static/posters/blue-large.avif", items[0].coverUrl)
        assertEquals("atsumaru", items[0].sourceId)
        assertTrue(source.getPopularManga("pt-br").isEmpty())
    }

    @Test
    fun `parses search results chapters and pages filtering promo images`() = runBlocking {
        val searchJson = """
            {"hits":[
              {"document":{"id":"abc12","title":"Witch Hat Atelier","posterMedium":"posters/witch-medium.avif"}}
            ]}
        """.trimIndent()
        val chaptersJson = """
            {"chapters":[
              {"id":"ch1","number":1.0,"title":"Chapter 1","createdAt":1752295945579},
              {"id":"ch2","number":2.0,"title":"Chapter 2","createdAt":"2026-05-01T12:00:00Z"}
            ]}
        """.trimIndent()
        val pagesJson = """
            {"readChapter":{"pages":[
              {"image":"/static/promo/banner.jpg"},
              {"image":"/static/pages/p1.webp"},
              {"image":"pages/p2.webp"},
              {"image":"https://atsu.moe/static/pages/p3.webp"}
            ]}}
        """.trimIndent()

        val source = AtsumaruSource { url ->
            when {
                url.contains("/documents/search") -> searchJson
                url.contains("/allChapters") -> chaptersJson
                url.contains("/read/chapter") -> pagesJson
                else -> "{}"
            }
        }

        val search = source.searchManga("witch", "en")
        assertEquals(1, search.size)
        assertEquals("https://cdn.atsu.moe/static/posters/witch-large.avif", search[0].coverUrl)

        val chapters = source.getChapters("https://atsu.moe/manga/abc12", "en")
        assertEquals(2, chapters.size)
        assertEquals(2.0f, chapters[0].chapterNumber)
        assertEquals("en", chapters[0].language)

        val pages = source.getPages("https://atsu.moe/read/abc12/ch2")
        assertEquals(
            listOf(
                "https://cdn.atsu.moe/static/pages/p1.webp",
                "https://cdn.atsu.moe/static/pages/p2.webp",
                "https://cdn.atsu.moe/static/pages/p3.webp"
            ),
            pages
        )
    }
}
