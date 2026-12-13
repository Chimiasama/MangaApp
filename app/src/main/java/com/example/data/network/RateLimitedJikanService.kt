package com.example.data.network

import com.example.data.network.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Jikan allows only a few requests per second; metadata previews share the existing client. */
class RateLimitedJikanService(private val delegate: JikanApiService) : JikanApiService {
    private val lock = Mutex()
    private var lastRequest = 0L
    private suspend fun <T> request(block: suspend () -> T): T = lock.withLock {
        val elapsed = (System.nanoTime() - lastRequest) / 1_000_000
        if (elapsed < 500) delay(500 - elapsed)
        lastRequest = System.nanoTime()
        block()
    }
    override suspend fun searchManga(query: String, limit: Int) = request { delegate.searchManga(query, limit) }
    override suspend fun getManga(malId: Int) = request { delegate.getManga(malId) }
    override suspend fun getRecommendations(malId: Int) = request { delegate.getRecommendations(malId) }
}
