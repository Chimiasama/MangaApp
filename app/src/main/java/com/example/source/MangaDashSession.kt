package com.example.source

import android.content.Context
import android.content.SharedPreferences
import okhttp3.HttpUrl
import java.io.IOException

class SourceVerificationRequiredException(val verificationUrl: String) : IOException(
    "A MangaDash exige uma verificação de segurança antes de liberar este capítulo. Toque em Verificar acesso e conclua a verificação do site.")

/** Only the user's real WebView session; never invent clearance tokens or change certificate checks. */
object MangaDashSession {
    @Volatile private var preferences: SharedPreferences? = null
    private val hosts = setOf("mangadash.net", "www.mangadash.net", "leitor.mangadash.net")
    fun initialize(context: Context) { preferences = context.applicationContext.getSharedPreferences("mangadash_session", Context.MODE_PRIVATE) }
    // Network interceptor runs again for every redirect, so cookies never reach another host.
    val headers = okhttp3.Interceptor { chain ->
        val request = chain.request()
        val builder = request.newBuilder().removeHeader("Cookie")
        // Preserve the MangaDex/API identity; only remove our WebView UA if it followed a redirect.
        val webUserAgent = preferences?.getString("user_agent", null)?.takeIf { it.isNotBlank() }
        if (!accepts(request.url) && webUserAgent != null && request.header("User-Agent") == webUserAgent)
            builder.header("User-Agent", SourceHttp.USER_AGENT)
        if (accepts(request.url)) {
            userAgent(request.url)?.let { builder.header("User-Agent", it) }
            cookie(request.url)?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        }
        chain.proceed(builder.build())
    }
    fun accepts(url: HttpUrl) = url.scheme == "https" && url.host in hosts
    fun userAgent(url: HttpUrl): String? = if (accepts(url)) preferences?.getString("user_agent", null)?.takeIf { it.isNotBlank() } else null
    fun cookie(url: HttpUrl): String? = if (accepts(url)) preferences?.getString("cookie_${url.host}", null) else null
    fun save(userAgent: String, cookies: Map<String, String>) {
        preferences?.edit()?.apply {
            putString("user_agent", userAgent)
            hosts.forEach { host -> putString("cookie_$host", cookies[host].orEmpty()) }
        }?.apply()
    }
    fun isVerification(doc: org.jsoup.nodes.Document): Boolean =
        doc.selectFirst("#chapter-turnstile-form, .turnstile-page, .cf-turnstile, #challenge-running, #challenge-form") != null ||
            doc.title().contains("Just a moment", true)
    fun allowedNavigation(url: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        uri.scheme == "https" && uri.host in setOf("mangadash.net", "www.mangadash.net") && uri.userInfo == null
    }.getOrDefault(false)
}
