package com.example.tsuki.discord

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object DiscordAssetResolver {

    private const val TAG = "DiscordAssetResolver"
    private const val API_BASE = "https://discord.com/api/v10"
    private const val MAX_CACHE_SIZE = 100

    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, String>(MAX_CACHE_SIZE, 0.75f, true)
    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val snowflakeRegex = Regex("^[0-9]{17,19}$")
    private val directPrefixes = listOf("mp:", "youtube:", "spotify:", "twitch:")
    private val discordCdnPrefixes = listOf(
        "https://cdn.discordapp.com/",
        "http://cdn.discordapp.com/",
        "https://media.discordapp.net/",
        "http://media.discordapp.net/"
    )

    suspend fun resolveImage(
        accessToken: String,
        applicationId: String,
        imageUrl: String?
    ): String? = withContext(Dispatchers.IO) {
        val raw = imageUrl?.trim().orEmpty()
        if (raw.isBlank()) return@withContext null
        if (snowflakeRegex.matches(raw)) return@withContext raw
        if (directPrefixes.any { raw.startsWith(it) }) return@withContext raw
        if (raw.startsWith("external/")) return@withContext "mp:$raw"

        val matchedCdn = discordCdnPrefixes.firstOrNull { raw.startsWith(it) }
        if (matchedCdn != null) {
            return@withContext "mp:" + raw.removePrefix(matchedCdn)
        }

        if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            return@withContext raw
        }

        val cacheKey = "$applicationId|$raw"
        mutex.withLock {
            cache[cacheKey]?.let { return@withContext "mp:$it" }
        }

        val registered = registerExternalAsset(accessToken, applicationId, raw) ?: return@withContext null
        mutex.withLock {
            if (cache.size >= MAX_CACHE_SIZE) {
                val eldestKey = cache.entries.firstOrNull()?.key
                if (eldestKey != null) cache.remove(eldestKey)
            }
            cache[cacheKey] = registered
        }
        "mp:$registered"
    }

    fun clearCache() {
        cache.clear()
    }

    private fun registerExternalAsset(
        accessToken: String,
        applicationId: String,
        imageUrl: String
    ): String? {
        return try {
            val payload = buildJsonObject {
                put("urls", buildJsonArray { add(imageUrl) })
            }.toString()
            val body = payload.toRequestBody("application/json".toMediaType())
            val cleanToken = accessToken.trim()
            val authHeader = if (cleanToken.contains(".")) cleanToken else "Bearer $cleanToken"
            val request = Request.Builder()
                .url("$API_BASE/applications/$applicationId/external-assets")
                .addHeader("Authorization", authHeader)
                .post(body)
                .build()
            val response = httpClient.newCall(request).execute()
            val responseBody = response.body?.string().orEmpty()
            val code = response.code
            response.close()
            if (code !in 200..299) {
                Log.w(TAG, "external-assets HTTP $code")
                return null
            }
            val parsed = json.decodeFromString<List<ExternalAssetResponse>>(responseBody)
            parsed.firstOrNull()?.externalAssetPath?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.w(TAG, "external-assets failed: ${e.message}")
            null
        }
    }

    @Serializable
    private data class ExternalAssetResponse(
        @SerialName("external_asset_path") val externalAssetPath: String? = null
    )
}
