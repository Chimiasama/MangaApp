package com.example

import android.graphics.BitmapFactory
import com.example.data.network.*
import com.example.source.MangaDexSource
import com.example.source.SourceHttp
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import javax.net.ssl.HttpsURLConnection

/** Opt-in network investigation: uses production source, DTOs, headers, page registry and transport. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveHajimeIppoCheck {
    @Test fun realPortugueseCatalogAndHostedChapterPages() = runBlocking {
        val proxy = System.getenv("HTTPS_PROXY")?.takeIf { it.isNotBlank() }?.let {
            val uri = URI(it)
            Proxy(Proxy.Type.HTTP, InetSocketAddress(uri.host, uri.port))
        }
        val client = RetrofitClient.okHttpClient.newBuilder().addInterceptor(SourceHttp.imageHeaders)
            .apply { if (proxy != null) proxy(proxy) }.build()
        val calls = MangaDexCallFactory(client, nativeConnection = { url ->
            (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpsURLConnection
        })
        val api = Retrofit.Builder().baseUrl(RetrofitClient.MANGADEX_BASE_URL).callFactory(calls)
            .addConverterFactory(MoshiConverterFactory.create(RetrofitClient.moshi)).build().create(MangaDexApiService::class.java)
        val source = MangaDexSource(api)
        var decoded = 0
        fun image(url: String) {
            calls.newCall(Request.Builder().url(url).build()).execute().use { response ->
                assertEquals("Image HTTP $url", 200, response.code)
                val bytes = response.body!!.bytes()
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                assertNotNull("Android image decoder: $url; type=${response.header("Content-Type")}", bitmap)
                assertTrue(bitmap!!.width > 0 && bitmap.height > 0)
                bitmap.recycle(); decoded++
            }
        }
        try {
            val results = source.searchManga("Hajime no Ippo", "pt-br")
            val manga = results.single { it.id == "f7888782-0727-49b0-95ec-a3530c70f83b" }
            image(manga.coverUrl)
            val raw = api.getChapterFeed(manga.id, translatedLanguages = listOf("pt-br"), orderChapter = "asc")
            val chapters = source.getChapters(manga.url, "pt-br")
            assertTrue("Portuguese chapter feed is not empty", chapters.isNotEmpty())
            assertTrue(chapters.all { it.language == "pt-br" })
            println("IPPO catalog=${results.size}; raw=${raw.total}; nativeUnique=${chapters.size}; numbers=${chapters.map { it.chapterNumber }}")
            for (chapter in listOf(chapters.first(), chapters.last()).distinctBy { it.id }) {
                val pages = source.getPages(chapter.chapterUrl)
                assertTrue("Hosted pages for ${chapter.id}", pages.isNotEmpty())
                // Complete first/last chapters, including middle pages, not only cover thumbnails.
                pages.forEach(::image)
                println("IPPO chapter=${chapter.chapterNumber}; id=${chapter.id}; decodedPages=${pages.size}")
            }
            val english = api.getChapterFeed(manga.id, limit = 10, translatedLanguages = listOf("en"), orderChapter = "asc")
            println("IPPO English raw=${english.total}; external=${english.data.orEmpty().filter { !it.attributes?.externalUrl.isNullOrBlank() }.map { it.attributes?.chapter }}")
            println("IPPO totalDecodedImages=$decoded")
        } finally { client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll() }
    }
}
