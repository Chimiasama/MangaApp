package com.example.source

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The same identification is used for documents, covers, reader images and downloads. */
object SourceHttp {
    const val USER_AGENT = "Mozilla/5.0 MangaApp/1.1"
    val imageHeaders = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
        if (original.header("User-Agent") == null) {
            builder.header("User-Agent", USER_AGENT)
        }
        if (original.header("Accept") == null) {
            builder.header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        }
        if (original.header("Referer") == null && original.url.isHttps) {
            val host = original.url.host.lowercase()
            // Avoid sending synthetic Referer to official API hosts that don't expect it.
            if (!host.startsWith("api.")) {
                val refererHost = when {
                    host.endsWith(".geasscomics.xyz") -> "geasscomics.xyz"
                    host.endsWith(".atsu.moe") -> "atsu.moe"
                    host.endsWith(".mangaflix.net") -> "mangaflix.net"
                    else -> original.url.host
                }
                builder.header("Referer", "https://$refererHost/")
            }
        }
        chain.proceed(builder.build())
    }
    val client = OkHttpClient.Builder().addInterceptor(imageHeaders)
        .addNetworkInterceptor(SourceSessions.headers)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true).build()

    private val gates = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()
    private val lastRequest = java.util.concurrent.ConcurrentHashMap<String, Long>()

    suspend fun get(url: String): String {
        val host = java.net.URI(url).host ?: throw IOException("URL de fonte inválida")
        val gate = gates.getOrPut(host) { kotlinx.coroutines.sync.Mutex() }
        gate.lock()
        try {
            val elapsed = (System.nanoTime() - (lastRequest[host] ?: 0L)) / 1_000_000
            if (elapsed < 1500) kotlinx.coroutines.delay(1500 - elapsed)
            lastRequest[host] = System.nanoTime()
            return try {
                request(url)
            } catch (e: SourceVerificationRequiredException) {
                throw e
            } catch (e: IOException) {
                if (isTransientFailure(e)) {
                    kotlinx.coroutines.delay(600)
                    lastRequest[host] = System.nanoTime()
                    request(url)
                } else {
                    throw e
                }
            }
        } finally { gate.unlock() }
    }

    private fun isTransientFailure(error: IOException): Boolean {
        val msg = error.message.orEmpty()
        return msg.contains("HTTP 502") ||
            msg.contains("HTTP 503") ||
            msg.contains("HTTP 504") ||
            msg.contains("timeout", ignoreCase = true) ||
            msg.contains("reset", ignoreCase = true)
    }

    private suspend fun request(url: String): String = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url(url).header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8").build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
            override fun onResponse(call: Call, response: Response) {
                try {
                    val text = response.use {
                        val body = it.body?.string().orEmpty()
                        if (!it.isSuccessful) {
                            if (SourceSessions.isVerificationResponse(it.code, body)) {
                                throw SourceVerificationRequiredException(
                                    url,
                                    "Este site exige uma verificação de segurança (HTTP ${it.code}). Toque em Verificar acesso e conclua a verificação."
                                )
                            }
                            throw IOException("Fonte respondeu HTTP ${it.code}")
                        }
                        body.ifEmpty { throw IOException("Resposta vazia da fonte") }
                    }
                    if (continuation.isActive) continuation.resume(text)
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
            }
        })
    }
}
