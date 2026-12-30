package com.example

import com.example.source.GeassComicsSource
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeassComicsSourceTest {

    @Test
    fun `parses PT-BR works filtering NSFW and handles chapters and pages`() = runBlocking {
        val listJson = """
            {"success":true,"data":{"items":[
              {"id":"w1","slug":"obra-safe","title":"Obra Safe","cover":"https://cdn.geasscomics.xyz/c1.webp","kind":"manhwa","status":"ongoing","tags":["Ação","Fantasia"],"isNsfw":false,"rating":4.5},
              {"id":"w2","slug":"obra-nsfw","title":"Obra NSFW","cover":"https://cdn.geasscomics.xyz/c2.webp","isNsfw":true}
            ]}}
        """.trimIndent()
        val detailJson = """
            {"success":true,"data":{
              "id":"w1","slug":"obra-safe","title":"Obra Safe","cover":"https://cdn.geasscomics.xyz/c1.webp",
              "synopsis":"Sinopse teste","status":"ongoing","kind":"manhwa","tags":["Ação"],
              "chapters":[
                {"id":"c1","number":1,"title":"Capítulo 1","releasedAt":"2026-06-01T00:00:00Z"},
                {"id":"c2","number":2.5,"title":"Extra","releasedAt":"2026-06-02T00:00:00Z"}
              ]
            }}
        """.trimIndent()
        val pagesJson = """
            {"success":true,"data":{"pages":["https://cdn.geasscomics.xyz/p1.webp","/cdn/p2.webp"]}}
        """.trimIndent()

        val source = GeassComicsSource { url ->
            when {
                url.contains("/chapters/") -> pagesJson
                url.contains("/api/works/obra-safe") -> detailJson
                else -> listJson
            }
        }

        val popular = source.getPopularManga("pt-br")
        assertEquals(1, popular.size)
        assertEquals("obra-safe", source.extractSlug(popular[0].url))
        assertEquals("ko", popular[0].originalLanguage)
        assertTrue(source.getPopularManga("en").isEmpty())

        val chapters = source.getChapters(popular[0].url, "pt-br")
        assertEquals(2, chapters.size)
        assertEquals(2.5f, chapters[0].chapterNumber)
        assertEquals("pt-br", chapters[0].language)

        val pages = source.getPages(chapters[0].chapterUrl)
        assertEquals(
            listOf("https://cdn.geasscomics.xyz/p1.webp", "https://api.geasscomics.xyz/cdn/p2.webp"),
            pages
        )
    }

    @Test
    fun `SourceHttp sends site origin Referer for cdn geasscomics images`() {
        var referer = ""
        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor(com.example.source.SourceHttp.imageHeaders)
            .addInterceptor { chain ->
                referer = chain.request().header("Referer").orEmpty()
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ByteArray(0).toResponseBody())
                    .build()
            }
            .build()
        client.newCall(okhttp3.Request.Builder().url("https://cdn.geasscomics.xyz/pages/abc/001.jpg").build()).execute().close()
        assertEquals("https://geasscomics.xyz/", referer)
    }
}
