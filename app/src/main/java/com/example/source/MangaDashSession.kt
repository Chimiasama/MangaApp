package com.example.source

import android.content.Context
import android.content.SharedPreferences
import okhttp3.HttpUrl
import java.io.IOException

class SourceVerificationRequiredException(
    val verificationUrl: String,
    message: String = "Este site exige uma verificação de segurança antes de liberar este capítulo. Toque em Verificar acesso e conclua a verificação do site."
) : IOException(message)

/**
 * Per-host real WebView sessions (User-Agent + Cookie) saved after manual human verification.
 * Cookies are strictly scoped to the exact HTTPS host that issued them and never leak across domains.
 */
object SourceSessions {
    @Volatile private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.applicationContext.getSharedPreferences("source_verification_sessions", Context.MODE_PRIVATE)
        MangaDashSession.initialize(context)
    }

    private fun hostKey(host: String) = host.lowercase(java.util.Locale.ROOT).trim()

    fun save(host: String, userAgent: String, cookies: Map<String, String>) {
        val normalizedHost = hostKey(host)
        preferences?.edit()?.apply {
            if (userAgent.isNotBlank()) putString("ua_$normalizedHost", userAgent)
            cookies.forEach { (h, cookie) ->
                val nh = hostKey(h)
                if (nh.isNotBlank()) putString("cookie_$nh", cookie)
            }
        }?.commit()
    }

    fun userAgent(url: HttpUrl): String? {
        if (url.scheme != "https") return null
        val host = hostKey(url.host)
        val bare = host.removePrefix("www.")
        val prefs = preferences
        return prefs?.getString("ua_$host", null)?.takeIf { it.isNotBlank() }
            ?: prefs?.getString("ua_$bare", null)?.takeIf { it.isNotBlank() }
            ?: MangaDashSession.userAgent(url)
    }

    fun cookie(url: HttpUrl): String? {
        if (url.scheme != "https") return null
        val host = hostKey(url.host)
        val prefs = preferences
        return prefs?.getString("cookie_$host", null)?.takeIf { it.isNotBlank() }
            ?: MangaDashSession.cookie(url)?.takeIf { it.isNotBlank() }
    }

    // Network interceptor runs again for every redirect, so cookies never reach another host.
    val headers = okhttp3.Interceptor { chain ->
        val request = chain.request()
        val builder = request.newBuilder().removeHeader("Cookie")
        val savedUa = userAgent(request.url)
        val savedCookie = cookie(request.url)
        if (savedUa != null) {
            builder.header("User-Agent", savedUa)
        } else {
            val mdUa = MangaDashSession.rawUserAgent()
            if (!MangaDashSession.accepts(request.url) && mdUa != null && request.header("User-Agent") == mdUa) {
                builder.header("User-Agent", SourceHttp.USER_AGENT)
            }
        }
        if (!savedCookie.isNullOrBlank()) {
            builder.header("Cookie", savedCookie)
        }
        chain.proceed(builder.build())
    }

    fun isVerificationDocument(doc: org.jsoup.nodes.Document): Boolean {
        val selectorMatch = doc.selectFirst(
            "#chapter-turnstile-form, .turnstile-page, .cf-turnstile, #challenge-running, #challenge-form, " +
                ".g-recaptcha, .h-captcha, iframe[src*='challenges.cloudflare.com'], iframe[src*='recaptcha'], iframe[src*='hcaptcha']"
        ) != null
        if (selectorMatch) return true
        val title = doc.title().lowercase(java.util.Locale.ROOT)
        return title.contains("just a moment") ||
            title.contains("attention required") ||
            title.contains("access denied") ||
            title.contains("verify you are human") ||
            title.contains("verificação") ||
            title.contains("captcha")
    }

    fun isVerificationResponse(code: Int, body: String): Boolean {
        if (code !in setOf(403, 503)) return false
        val lower = body.lowercase(java.util.Locale.ROOT)
        return lower.contains("cf-turnstile") ||
            lower.contains("cf-browser-verification") ||
            lower.contains("challenge-form") ||
            lower.contains("challenge-running") ||
            lower.contains("just a moment") ||
            lower.contains("attention required") ||
            lower.contains("verify you are human") ||
            lower.contains("g-recaptcha") ||
            lower.contains("h-captcha") ||
            lower.contains("access denied")
    }

    fun baseDomain(host: String): String {
        val parts = hostKey(host).removePrefix("www.").split('.').filter { it.isNotBlank() }
        return if (parts.size >= 2) parts.takeLast(2).joinToString(".") else hostKey(host)
    }

    fun isSameSite(candidateHost: String, baseHost: String): Boolean {
        val candidate = hostKey(candidateHost)
        val base = baseDomain(baseHost)
        return candidate == base || candidate.endsWith(".$base")
    }

    fun allowedNavigation(url: String, allowedBaseHost: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        uri.scheme == "https" && uri.userInfo == null && !uri.host.isNullOrBlank() && isSameSite(uri.host, allowedBaseHost)
    }.getOrDefault(false)
}

/** Only the user's real WebView session; never invent clearance tokens or change certificate checks. */
object MangaDashSession {
    @Volatile private var preferences: SharedPreferences? = null
    private val hosts = setOf("mangadash.net", "www.mangadash.net", "leitor.mangadash.net")
    fun initialize(context: Context) { preferences = context.applicationContext.getSharedPreferences("mangadash_session", Context.MODE_PRIVATE) }
    internal fun rawUserAgent(): String? = preferences?.getString("user_agent", null)?.takeIf { it.isNotBlank() }
    // Kept for backwards compatibility; SourceSessions.headers covers MangaDash and all other verified hosts.
    val headers = SourceSessions.headers
    fun accepts(url: HttpUrl) = url.scheme == "https" && url.host in hosts
    fun userAgent(url: HttpUrl): String? = if (accepts(url)) rawUserAgent() else null
    fun cookie(url: HttpUrl): String? = if (accepts(url)) preferences?.getString("cookie_${url.host}", null) else null
    fun save(userAgent: String, cookies: Map<String, String>) {
        preferences?.edit()?.apply {
            putString("user_agent", userAgent)
            hosts.forEach { host -> putString("cookie_$host", cookies[host].orEmpty()) }
        }?.commit()
    }
    fun isVerification(doc: org.jsoup.nodes.Document): Boolean = SourceSessions.isVerificationDocument(doc)
    fun allowedNavigation(url: String): Boolean = SourceSessions.allowedNavigation(url, "mangadash.net")
}
