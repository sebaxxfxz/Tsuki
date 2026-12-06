package com.example.tsuki.lyrics.providers

import android.util.Log
import com.example.tsuki.lyrics.LyricsProvider
import com.example.tsuki.lyrics.LyricsSanitizer
import com.example.tsuki.lyrics.LyricsUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object BetterLyricsProvider : LyricsProvider {

    override val name: String = "BetterLyrics"

    private val httpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = LyricsSanitizer.cleanTitle(title)
            val cleanArtist = LyricsSanitizer.cleanArtist(artist)
            val encodedTitle = URLEncoder.encode(cleanTitle, "UTF-8")
            val encodedArtist = URLEncoder.encode(cleanArtist, "UTF-8")
            val durSec = if (duration > 1000) duration / 1000 else duration
            val durParam = if (durSec > 0) "&d=$durSec" else ""

            val endpoints = listOf(
                "https://lyrics-api.boidu.dev/getLyrics?s=$encodedTitle&a=$encodedArtist$durParam",
                "https://lyrics-api.boidu.dev/kugou/getLyrics?s=$encodedTitle&a=$encodedArtist$durParam"
            )

            for (url in endpoints) {
                val request = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "TSuki/1.0")
                    .addHeader("Accept", "application/json")
                    .build()

                val body = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    response.body?.string()
                } ?: continue

                val json = JSONObject(body)

                val ttml = json.optString("ttml", "").takeIf { it.isNotBlank() }
                if (ttml != null) {
                    val entries = LyricsUtils.parseTtmlLyrics(ttml)
                    if (entries.isNotEmpty()) {
                        return@withContext Result.success(ttml)
                    }
                }

                val lrc = json.optString("lrc", "").takeIf { it.isNotBlank() }
                    ?: json.optString("syncedLyrics", "").takeIf { it.isNotBlank() }
                    ?: json.optString("lyrics", "").takeIf { it.isNotBlank() }
                    ?: json.optString("plainLyrics", "").takeIf { it.isNotBlank() }

                if (!lrc.isNullOrBlank()) {
                    return@withContext Result.success(lrc)
                }
            }

            Result.failure(Exception("No lyrics from BetterLyrics"))
        } catch (e: Exception) {
            Log.w("BetterLyricsProvider", "Fetch failed: ${e.message}")
            Result.failure(e)
        }
    }
}
