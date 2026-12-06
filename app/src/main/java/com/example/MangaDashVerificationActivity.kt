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
import com.example.ui.theme.MangaReaderTheme
import java.io.ByteArrayInputStream

/** Explicit human verification. Foreign top-level navigation/popups never leave this screen. */
class MangaDashVerificationActivity : ComponentActivity() {
    private var browser: WebView? = null
    private fun saveSession() {
        val view = browser ?: return
        val cookies = CookieManager.getInstance()
        cookies.flush()
        MangaDashSession.save(view.settings.userAgentString, listOf("mangadash.net", "www.mangadash.net", "leitor.mangadash.net")
            .associateWith { cookies.getCookie("https://$it/").orEmpty() })
    }
    private fun complete() { saveSession(); setResult(RESULT_OK); finish() }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra("url")
        if (url == null || !MangaDashSession.allowedNavigation(url)) { finish(); return }
        MangaDashSession.initialize(this)
        setContent {
            MangaReaderTheme(themeMode = "DARK") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        Text("Verificar acesso à MangaDash", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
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
                                        val blocked = !MangaDashSession.allowedNavigation(request.url.toString())
                                        if (blocked) Toast.makeText(context, "Redirecionamento externo bloqueado", Toast.LENGTH_SHORT).show()
                                        return blocked
                                    }
                                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                        val host = request.url.host.orEmpty()
                                        val allowed = host in setOf("mangadash.net", "www.mangadash.net", "leitor.mangadash.net",
                                            "challenges.cloudflare.com", "cdn.jsdelivr.net", "cdnjs.cloudflare.com", "code.jquery.com",
                                            "fonts.googleapis.com", "fonts.gstatic.com")
                                        return if (request.url.scheme == "https" && allowed) null else
                                            WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                    override fun onPageFinished(view: WebView, finished: String) {
                                        if (!MangaDashSession.allowedNavigation(finished)) return
                                        saveSession()
                                        view.evaluateJavascript("Boolean(document.querySelector('script#chapterViewerData, img.page-img, .reader-images img'))") {
                                            if (it == "true") complete()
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
