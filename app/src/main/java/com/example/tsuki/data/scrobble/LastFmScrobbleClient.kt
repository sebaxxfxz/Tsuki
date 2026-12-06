package com.example.tsuki.data.scrobble

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class LastFmScrobbleClient(
    private val client: OkHttpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {

    companion object {
        private const val API_ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
        const val DEFAULT_API_KEY = "8a20d40e1b12b591b98b0a9df03da9e2"
        const val DEFAULT_API_SECRET = "0b58e7b1c31274092b7caef62985b9b7"
    }

    fun updateNowPlaying(
        track: ScrobbleTrack,
        sessionKey: String,
        apiKey: String = DEFAULT_API_KEY,
        secret: String = DEFAULT_API_SECRET
    ): ScrobbleResult {
        val params = mutableMapOf(
            "method" to "track.updateNowPlaying",
            "artist" to track.artist,
            "track" to track.title,
            "api_key" to apiKey,
            "sk" to sessionKey
        )
        if (!track.album.isNullOrBlank()) {
            params["album"] = track.album
        }
        if (track.durationSeconds > 0) {
            params["duration"] = track.durationSeconds.toString()
        }
        val sig = LastFmSignatureHelper.generateSignature(params, secret)
        params["api_sig"] = sig
        params["format"] = "json"

        return executePost(params)
    }

    fun scrobble(
        track: ScrobbleTrack,
        sessionKey: String,
        apiKey: String = DEFAULT_API_KEY,
        secret: String = DEFAULT_API_SECRET
    ): ScrobbleResult {
        val params = mutableMapOf(
            "method" to "track.scrobble",
            "artist" to track.artist,
            "track" to track.title,
            "timestamp" to track.timestampSeconds.toString(),
            "api_key" to apiKey,
            "sk" to sessionKey
        )
        if (!track.album.isNullOrBlank()) {
            params["album"] = track.album
        }
        if (track.durationSeconds > 0) {
            params["duration"] = track.durationSeconds.toString()
        }
        val sig = LastFmSignatureHelper.generateSignature(params, secret)
        params["api_sig"] = sig
        params["format"] = "json"

        return executePost(params)
    }

    private fun executePost(params: Map<String, String>): ScrobbleResult {
        val formBuilder = FormBody.Builder()
        for ((k, v) in params) {
            formBuilder.add(k, v)
        }
        val request = Request.Builder()
            .url(API_ENDPOINT)
            .post(formBuilder.build())
            .header("User-Agent", "TSuki/1.0")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    if (body.contains("\"error\":") || body.contains("<error code=")) {
                        val fatal = body.contains("\"error\":9") || body.contains("\"error\":4")
                        ScrobbleResult(isSuccess = false, canRetry = !fatal, errorMessage = body.take(200))
                    } else {
                        ScrobbleResult(isSuccess = true, canRetry = false)
                    }
                } else {
                    val fatal = response.code in 400..404
                    ScrobbleResult(isSuccess = false, canRetry = !fatal, errorMessage = "HTTP ${response.code}")
                }
            }
        } catch (e: IOException) {
            ScrobbleResult(isSuccess = false, canRetry = true, errorMessage = e.message)
        } catch (e: Exception) {
            ScrobbleResult(isSuccess = false, canRetry = false, errorMessage = e.message)
        }
    }
}
