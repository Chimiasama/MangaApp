package com.example

import com.example.data.network.MangaDexApiService
import com.example.data.network.RetrofitClient
import com.example.source.MangaDexSource
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class ChapterLanguageTest {
    private val requests = mutableListOf<List<String>>()
    private fun chapter(id: String, lang: String?, number: Int = 115): String =
        """{"id":"$id","attributes":{"chapter":"$number","title":"Final","translatedLanguage":${lang?.let { "\"$it\"" } ?: "null"},"pages":20}}"""
    private fun source(vararg chapters: String): MangaDexSource {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request().url.queryParameterValues("translatedLanguage[]").filterNotNull()
            val body = """{"data":[${chapters.joinToString(",")}],"total":${chapters.size}}"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://api.mangadex.org/").client(client)
            .addConverterFactory(MoshiConverterFactory.create(RetrofitClient.moshi)).build().create(MangaDexApiService::class.java)
        return MangaDexSource(api)
    }
    @Test fun `Portuguese selection excludes Russian Spanish English and unknown metadata`() = runBlocking {
        val chapters = source(chapter("pt", "pt-br"), chapter("ru", "ru"), chapter("es", "es"), chapter("en", "en"), chapter("unknown", null))
            .getChapters("https://api.mangadex.org/manga/test", "pt-br")
        assertEquals(listOf("pt"), chapters.map { it.id })
        assertEquals("pt-br", chapters.single().language)
        assertEquals(listOf(listOf("pt-br", "pt")), requests)
    }
    @Test fun `missing Portuguese chapters stay empty without global or English requests`() = runBlocking {
        MangaDexSource.clearEmptyFeedCache()
        assertTrue(source().getChapters("test-empty-pt", "pt-br").isEmpty())
        assertEquals(listOf(listOf("pt-br", "pt")), requests)
        assertTrue(MangaDexSource.isKnownEmptyFeed("test-empty-pt", "pt-br"))
        MangaDexSource.clearEmptyFeedCache()
    }
    @Test fun `all languages explicitly includes translations with the same chapter number`() = runBlocking {
        val chapters = source(chapter("pt", "pt-br"), chapter("ru", "ru"), chapter("en", "en")).getChapters("test", "all")
        assertEquals(setOf("pt-br", "ru", "en"), chapters.map { it.language }.toSet())
        assertEquals(listOf(emptyList<String>()), requests)
    }
    @Test fun `Italian selection requests it and excludes chapters in other languages`() = runBlocking {
        val chapters = source(chapter("italian", "it"), chapter("portuguese", "pt-br"), chapter("english", "en"), chapter("unknown", null))
            .getChapters("test", "it")
        assertEquals(listOf("italian"), chapters.map { it.id })
        assertEquals("it", chapters.single().language)
        assertEquals(listOf(listOf("it")), requests)
    }
    @Test fun `English selection never fills missing chapters from Russian`() = runBlocking {
        val chapters = source(chapter("ru", "ru"), chapter("en", "en", 114)).getChapters("test", "en")
        assertEquals(listOf("en"), chapters.map { it.id })
        assertEquals(listOf(listOf("en")), requests)
    }
    @Test fun `smart Portuguese prefers pt-br over pt-pt on same chapter and keeps pt-pt for gaps`() = runBlocking {
        val chapters = source(
            chapter("pt-1", "pt", 1),
            chapter("br-1", "pt-br", 1),
            chapter("pt-2", "pt", 2)
        ).getChapters("test", "PT_BR")
        assertEquals(listOf("br-1", "pt-2"), chapters.map { it.id })
    }
    @Test fun `Brazilian Portuguese catalog and search request pt-br and pt`() = runBlocking {
        MangaDexSource.clearEmptyFeedCache()
        val catalogRequests = mutableListOf<List<String>>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            catalogRequests += chain.request().url.queryParameterValues("availableTranslatedLanguage[]").filterNotNull()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                .body("""{"data":[],"total":0}""".toResponseBody("application/json".toMediaType())).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://api.mangadex.org/").client(client)
            .addConverterFactory(MoshiConverterFactory.create(RetrofitClient.moshi)).build().create(MangaDexApiService::class.java)
        val src = MangaDexSource(api)
        src.getPopularManga("pt-br")
        src.searchManga("Dragon Ball", "pt-br")
        assertEquals(listOf(listOf("pt-br", "pt"), listOf("pt-br", "pt")), catalogRequests)
    }
}
