package com.example.tsuki.ui.player.canvas

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object AppleMusicTokenStore {

    private const val FALLBACK_TOKEN =
        "eyJ0eXAiOiJKV1QiLCJhbGciOiJFUzI1NiIsImtpZCI6IldlYlBsYXlLaWQifQ.eyJpc3MiOiJBTVBXZWJQbGF5IiwiaWF0IjoxNzkzOTAwNzA4LCJleHAiOjE3OTk5NDg3MDgsInJvb3RfaHR0cHNfb3JpZ2luIjpbImFwcGxlLmNvbSJdfQ.7L-PYJHjO8PpFdhKS-OSkf_snyFvg5cq-JDERUs_N_UcUX9Vk0kf1WLatgDeEvhB_Arg1b5Tl-99G1v6hUwH0A"

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val REFRESH_MARGIN_MS = 300_000L
    private const val FALLBACK_COOLDOWN_MS = 900_000L

    private val bundleRegex = Regex("""/assets/index[^"'\s]*\.js""")
    private val mutex = Mutex()
    private var cachedToken: String? = null
    private var tokenExpiryMs: Long = 0L

    private val httpClient by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 15_000
                socketTimeoutMillis = 15_000
            }
            expectSuccess = false
        }
    }

    suspend fun invalidate() {
        mutex.withLock {
            cachedToken = null
            tokenExpiryMs = 0L
        }
    }

    suspend fun getToken(forceRefresh: Boolean = false): String {
        return mutex.withLock {
            val now = System.currentTimeMillis()
            val current = cachedToken
            if (!forceRefresh && current != null && tokenExpiryMs > now + REFRESH_MARGIN_MS) {
                return@withLock current
            }
            val live = fetchLiveToken(now)
            if (live != null) {
                cachedToken = live.first
                tokenExpiryMs = live.second
                return@withLock live.first
            }
            cachedToken = FALLBACK_TOKEN
            tokenExpiryMs = now + REFRESH_MARGIN_MS + FALLBACK_COOLDOWN_MS
            FALLBACK_TOKEN
        }
    }

    private suspend fun fetchLiveToken(nowMs: Long): Pair<String, Long>? {
        val candidatePages = listOf(
            "https://music.apple.com/us/browse",
            "https://beta.music.apple.com"
        )
        for (pageUrl in candidatePages) {
            val found = runCatching {
                val htmlResponse = httpClient.get(pageUrl) {
                    header("User-Agent", USER_AGENT)
                    header("Accept", "text/html")
                }
                val htmlBody = htmlResponse.bodyAsText()
                val bundlePath = bundleRegex.find(htmlBody)?.value ?: return@runCatching null
                val jsUrl = if (bundlePath.startsWith("http")) {
                    bundlePath
                } else {
                    "https://music.apple.com$bundlePath"
                }
                val jsBody = httpClient.get(jsUrl) {
                    header("User-Agent", USER_AGENT)
                }.bodyAsText()
                AppleEditorialParser.extractJwtFromBundle(jsBody, nowMs)
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrNull()

            if (found != null) return found
        }
        return null
    }
}
