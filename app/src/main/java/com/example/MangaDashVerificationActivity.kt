package com.example

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.source.MangaDashSession
import com.example.source.SourceSessions
import com.example.ui.theme.MangaReaderTheme
import java.io.ByteArrayInputStream

/** Explicit human verification for any HTTPS source. Foreign top-level navigation never leaves this screen. */
class MangaDashVerificationActivity : ComponentActivity() {
    private var browser: WebView? = null
    private var targetHost: String = ""
    private var completed = false

    private val commonChallengeHosts = setOf(
        "challenges.cloudflare.com",
        "www.google.com",
        "www.gstatic.com",
        "recaptcha.net",
        "www.recaptcha.net",
        "hcaptcha.com",
        "newassets.hcaptcha.com",
        "imgs.hcaptcha.com",
        "cdn.jsdelivr.net",
        "cdnjs.cloudflare.com",
        "code.jquery.com",
        "fonts.googleapis.com",
        "fonts.gstatic.com"
    )

    private fun hostCandidates(): List<String> {
        val base = SourceSessions.baseDomain(targetHost)
        val set = linkedSetOf(targetHost, base, "www.$base")
        if (base == "mangadash.net") {
            set.add("leitor.mangadash.net")
        }
        return set.filter { it.isNotBlank() }
    }

    private fun saveSession() {
        val view = browser ?: return
        val cookies = CookieManager.getInstance()
        cookies.flush()
        val ua = view.settings.userAgentString.orEmpty()
        val cookieMap = hostCandidates().associateWith { cookies.getCookie("https://$it/").orEmpty() }
        SourceSessions.save(targetHost, ua, cookieMap)
        if (SourceSessions.baseDomain(targetHost) == "mangadash.net") {
            MangaDashSession.save(ua, cookieMap)
        }
    }

    private fun complete() {
        if (completed || isFinishing || isDestroyed) return
        completed = true
        saveSession()
        setResult(RESULT_OK)
        finish()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra("url")
        val uri = url?.let { runCatching { java.net.URI(it) }.getOrNull() }
        val host = uri?.host?.lowercase(java.util.Locale.ROOT).orEmpty()
        if (url == null || uri == null || uri.scheme != "https" || uri.userInfo != null || host.isBlank()) {
            finish()
            return
        }
        targetHost = host
        SourceSessions.initialize(this)
        val displayHost = SourceSessions.baseDomain(targetHost)
        setContent {
            MangaReaderTheme(themeMode = "DARK") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        Text("Verificar acesso à $displayHost", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                        Text("Conclua a verificação do site. Depois volte ao leitor nativo. Redirecionamentos externos são bloqueados.",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                        AndroidView(modifier = Modifier.weight(1f).fillMaxWidth(), factory = { context ->
                            WebView(context).apply {
                                browser = this
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.setSupportMultipleWindows(true)
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        if (!request.isForMainFrame) return false
                                        val blocked = !SourceSessions.allowedNavigation(request.url.toString(), targetHost)
                                        if (blocked) Toast.makeText(context, "Redirecionamento externo bloqueado", Toast.LENGTH_SHORT).show()
                                        return blocked
                                    }
                                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                        val reqHost = request.url.host.orEmpty().lowercase(java.util.Locale.ROOT)
                                        val allowed = SourceSessions.isSameSite(reqHost, targetHost) ||
                                            reqHost in commonChallengeHosts ||
                                            reqHost.endsWith(".cloudflare.com") ||
                                            reqHost.endsWith(".hcaptcha.com")
                                        return if (request.url.scheme == "https" && allowed) null else
                                            WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                    override fun onPageFinished(view: WebView, finished: String) {
                                        if (!SourceSessions.allowedNavigation(finished, targetHost)) return
                                        saveSession()
                                        val isMangaDash = displayHost == "mangadash.net"
                                        val checkScript = if (isMangaDash) {
                                            "Boolean(document.querySelector('script#chapterViewerData, img.page-img, .reader-images img'))"
                                        } else {
                                            """Boolean(!document.querySelector('#chapter-turnstile-form, .turnstile-page, .cf-turnstile, #challenge-running, #challenge-form, .g-recaptcha, .h-captcha') && !/just a moment|attention required|verify you are human|access denied|captcha/i.test(document.title || '') && document.querySelectorAll('img').length > 0)"""
                                        }
                                        view.evaluateJavascript(checkScript) {
                                            if (it == "true") {
                                                // Small delay lets cookies flush cleanly and avoids an abrupt instant close.
                                                view.postDelayed({ complete() }, 450L)
                                            }
                                        }
                                    }
                                }
                                loadUrl(url)
                            }
                        })
                        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { finish() }) { Text("Cancelar") }
                            Button(onClick = { complete() }) { Text("Voltar e tentar novamente") }
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() {
        browser?.apply { stopLoading(); (parent as? android.view.ViewGroup)?.removeView(this); webViewClient = WebViewClient(); destroy() }
        browser = null
        super.onDestroy()
    }
}
