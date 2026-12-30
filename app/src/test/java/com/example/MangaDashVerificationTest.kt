package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.source.*
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class MangaDashVerificationTest {
    @Test fun `real chapter verification markup gives explicit action instead of missing PDF`() = runBlocking {
        // Sanitized fragment observed on Apothecary Diaries, 2026-12-06.
        val html = """<div class="turnstile-page"><h1>Verificação de segurança</h1>
            <form id="chapter-turnstile-form" method="POST"><div class="cf-turnstile"></div></form></div>"""
        val source = MangaDashSource(fetch = { html })
        val url = "https://mangadash.net/capitulo/80-the-apothecary-diaries/1.0"
        try { source.getPages(url); fail("Must identify challenge") }
        catch (error: SourceVerificationRequiredException) {
            assertEquals(url, error.verificationUrl)
            assertTrue(error.message!!.contains("Verificar acesso"))
            assertFalse(com.example.data.download.shouldRetryDownload(error, 0))
        }
        assertFalse(MangaDashSession.isVerification(Jsoup.parse("<script id='chapterViewerData'>{}</script>")))
    }
    @Test fun `session headers stay on trusted hosts and foreign redirects are rejected`() {
        MangaDashSession.initialize(ApplicationProvider.getApplicationContext<Application>())
        MangaDashSession.save("Real WebView UA", mapOf("mangadash.net" to "session=legitimate-test-session", "evil.test" to "secret"))
        var sent: Request? = null
        val client = OkHttpClient.Builder().addInterceptor(SourceHttp.imageHeaders).addInterceptor(MangaDashSession.headers).addInterceptor { chain ->
            sent = chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("ok".toResponseBody(null)).build()
        }.build()
        client.newCall(Request.Builder().url("https://mangadash.net/capitulo/test/1").build()).execute().close()
        assertEquals("session=legitimate-test-session", sent!!.header("Cookie"))
        assertEquals("Real WebView UA", sent!!.header("User-Agent"))
        client.newCall(Request.Builder().url("https://other.example/").build()).execute().close()
        assertNull(sent!!.header("Cookie"))
        assertEquals(SourceHttp.USER_AGENT, sent!!.header("User-Agent"))
        val apiClient = OkHttpClient.Builder().addInterceptor(MangaDashSession.headers).addInterceptor { chain ->
            assertEquals("MangaReaderApp/1.1.0", chain.request().header("User-Agent"))
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("ok".toResponseBody(null)).build()
        }.build()
        apiClient.newCall(Request.Builder().url("https://api.mangadex.org/manga").header("User-Agent", "MangaReaderApp/1.1.0").build()).execute().close()
        assertTrue(MangaDashSession.allowedNavigation("https://mangadash.net/capitulo/test/1"))
        listOf("https://bet.example/", "https://mangadash.net.evil.test/", "http://mangadash.net/", "https://evil.test@mangadash.net/", "intent://test").forEach {
            assertFalse(it, MangaDashSession.allowedNavigation(it))
        }
        MangaDashSession.save("", emptyMap())
    }
    @Test fun `redirect strips session cookies before reaching a different host`() {
        MangaDashSession.initialize(ApplicationProvider.getApplicationContext<Application>())
        MangaDashSession.save("WebView UA", mapOf("mangadash.net" to "session=private"))
        val certificate = okhttp3.tls.HeldCertificate.Builder().addSubjectAlternativeName("mangadash.net")
            .addSubjectAlternativeName("foreign.example").build()
        val serverTls = okhttp3.tls.HandshakeCertificates.Builder().heldCertificate(certificate).build()
        val clientTls = okhttp3.tls.HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        val server = okhttp3.mockwebserver.MockWebServer()
        server.useHttps(serverTls.sslSocketFactory(), false)
        server.start()
        try {
            val target = server.url("/foreign").newBuilder().host("foreign.example").build()
            server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(302).setHeader("Location", target.toString()))
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("ok"))
            val client = OkHttpClient.Builder().dns(object : Dns { override fun lookup(hostname: String) = listOf(java.net.InetAddress.getByName("127.0.0.1")) })
                .proxy(java.net.Proxy.NO_PROXY).sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
                .addNetworkInterceptor(MangaDashSession.headers).build()
            client.newCall(Request.Builder().url(server.url("/chapter").newBuilder().host("mangadash.net").build()).build()).execute().close()
            assertEquals("session=private", server.takeRequest().getHeader("Cookie"))
            val redirected = server.takeRequest()
            assertNull(redirected.getHeader("Cookie"))
            assertNotEquals("WebView UA", redirected.getHeader("User-Agent"))
        } finally { server.shutdown(); MangaDashSession.save("", emptyMap()) }
    }

    @Test fun `filtered catalog does not trigger per-card detail fetches`() = runBlocking {
        val requested = mutableListOf<String>()
        val catalogHtml = """
            <div id="mangasGrid">
                <div class="card-new"><a href="https://mangadash.net/manga/1-obra-um"><h3 class="card-title">Obra Um</h3><img src="https://mangadash.net/1.jpg"/></a></div>
                <div class="card-new"><a href="https://mangadash.net/manga/2-obra-dois"><h3 class="card-title">Obra Dois</h3><img src="https://mangadash.net/2.jpg"/></a></div>
            </div>
        """.trimIndent()
        val source = MangaDashSource(fetch = { url ->
            requested.add(url)
            catalogHtml
        })
        val results = source.getFilteredCatalog(
            query = "",
            language = "pt-br",
            yearRange = "all",
            filters = CatalogFilters(included = setOf("public:shounen"))
        )
        assertEquals(2, results.size)
        assertEquals(1, requested.size)
        assertEquals("https://mangadash.net/mangas?categoria=shounen", requested.single())
    }
}
