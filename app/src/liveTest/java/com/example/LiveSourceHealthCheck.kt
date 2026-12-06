package com.example

import android.graphics.BitmapFactory
import com.example.source.*
import com.example.data.network.*
import kotlinx.coroutines.*
import okhttp3.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.*

/** Opt-in health audit; uses the app parsers and only a cloud-infrastructure proxy override. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveSourceHealthCheck {
    private val client = SourceHttp.client.newBuilder().apply {
        System.getenv("HTTPS_PROXY")?.takeIf { it.isNotBlank() }?.let {
            val uri = URI(it); proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(uri.host, uri.port)))
        }
    }.build()
    private val fetch: suspend (String) -> String = { url -> withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use {
            check(it.isSuccessful) { "HTTP ${it.code}: $url" }; it.body!!.string()
        }
    } }
    private fun image(url: String) {
        assertTrue("Missing image URL", url.startsWith("https://"))
        MangaDexCallFactory(client).newCall(Request.Builder().url(url).build()).execute().use {
            assertTrue("Image HTTP ${it.code}", it.isSuccessful)
            val bytes = it.body!!.bytes()
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertNotNull("Image must decode, not HTML", bitmap); bitmap!!.recycle()
        }
    }
    private suspend fun check(source: MangaSource, query: String, language: String, expectChallenge: Boolean = false) {
        val found = source.searchManga(query, language)
        assertTrue("${source.id} search is empty", found.isNotEmpty())
        val book = found.firstOrNull { it.title.equals(query, true) } ?: found.first()
        val details = source.getMangaDetails(book.url)
        assertTrue(details.title.isNotBlank())
        var coverFailure: AssertionError? = null
        try { image(book.coverUrl) } catch (failure: AssertionError) {
            coverFailure = failure
            println("HEALTH ${source.id}: cover FAILED (${failure.message}); continuing chapter audit")
        }
        val chapters = source.getChapters(book.url, language)
        assertTrue("${source.id} chapters empty", chapters.isNotEmpty())
        val first = chapters.minBy { it.chapterNumber }
        try {
            val pages = source.getPages(first.chapterUrl)
            assertTrue("${source.id} pages empty", pages.isNotEmpty())
            image(pages.first())
            println("HEALTH ${source.id}: search=${found.size}; title=${book.title}; cover=${if (coverFailure == null) "decoded" else "BLOCKED"}; chapters=${chapters.size}; first chapter pages=${pages.size}; page1 decoded")
        } catch (verification: SourceVerificationRequiredException) {
            if (!expectChallenge) throw verification
            println("HEALTH ${source.id}: search=${found.size}; title=${book.title}; cover=${if (coverFailure == null) "decoded" else "BLOCKED"}; chapters=${chapters.size}; pages REQUIRE HUMAN VERIFICATION (no bypass attempted)")
        }
        coverFailure?.let { throw it }
    }
    @Test fun mangadex() = runBlocking {
        val apiClient = RetrofitClient.okHttpClient.newBuilder().proxy(client.proxy).build()
        val api = Retrofit.Builder().baseUrl(RetrofitClient.MANGADEX_BASE_URL).callFactory(MangaDexCallFactory(apiClient))
            .addConverterFactory(MoshiConverterFactory.create(RetrofitClient.moshi)).build().create(MangaDexApiService::class.java)
        check(MangaDexSource(apiService = api), "Dragon Ball", "pt-br")
    }
    @Test fun mangadash() = runBlocking { check(MangaDashSource(fetch = fetch), "The Apothecary Diaries", "pt-br", expectChallenge = true) }
    @Test fun mangaflix() = runBlocking { check(MangaflixSource(fetch), "Dragon Ball", "pt-br") }
    @Test fun weebcentral() = runBlocking { check(HtmlMangaSource(HtmlMangaSource.Site.WEEBCENTRAL, fetch = fetch), "Dragon Ball", "en") }
    @Test fun leercapitulo() = runBlocking { check(HtmlMangaSource(HtmlMangaSource.Site.LEERCAPITULO, fetch = fetch), "Dragon Ball Full Color", "es") }
}
