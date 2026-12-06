package com.example.tsuki.data.scrobble

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ListenBrainzScrobbleClient(
    private val client: OkHttpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {

    companion object {
        const val DEFAULT_API_URL = "https://api.listenbrainz.org/1/"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    fun updateNowPlaying(
        track: ScrobbleTrack,
        token: String,
        apiUrl: String = DEFAULT_API_URL
    ): ScrobbleResult {
        val payload = buildPayload(track, isNowPlaying = true)
        return executeSubmit(payload, token, apiUrl)
    }

    fun scrobble(
        track: ScrobbleTrack,
        token: String,
        apiUrl: String = DEFAULT_API_URL
    ): ScrobbleResult {
        val payload = buildPayload(track, isNowPlaying = false)
        return executeSubmit(payload, token, apiUrl)
    }

    private fun buildPayload(track: ScrobbleTrack, isNowPlaying: Boolean): JSONObject {
        val trackMetadata = JSONObject().apply {
            put("artist_name", track.artist)
            put("track_name", track.title)
            if (!track.album.isNullOrBlank()) {
                put("release_name", track.album)
            }
            val additionalInfo = JSONObject().apply {
                put("submission_client", "TSuki")
                put("submission_client_version", "1.0")
                put("media_player", "TSuki")
                if (track.durationSeconds > 0) {
                    put("duration_ms", track.durationSeconds * 1000L)
                }
            }
            put("additional_info", additionalInfo)
        }

        val listenItem = JSONObject().apply {
            if (!isNowPlaying) {
                put("listened_at", track.timestampSeconds)
            }
            put("track_metadata", trackMetadata)
        }

        val payloadArray = JSONArray().apply {
            put(listenItem)
        }

        return JSONObject().apply {
            put("listen_type", if (isNowPlaying) "playing_now" else "single")
            put("payload", payloadArray)
        }
    }

    private fun executeSubmit(payload: JSONObject, token: String, apiUrl: String): ScrobbleResult {
        val endpoint = if (apiUrl.endsWith("/")) "${apiUrl}submit-listens" else "$apiUrl/submit-listens"
        val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(endpoint)
            .post(requestBody)
            .header("Authorization", "Token ${token.trim()}")
            .header("User-Agent", "TSuki/1.0")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    ScrobbleResult(isSuccess = true, canRetry = false)
                } else {
                    val fatal = response.code == 400 || response.code == 401 || response.code == 403
                    ScrobbleResult(isSuccess = false, canRetry = !fatal, errorMessage = "HTTP ${response.code}: ${body.take(100)}")
                }
            }
        } catch (e: IOException) {
            ScrobbleResult(isSuccess = false, canRetry = true, errorMessage = e.message)
        } catch (e: Exception) {
            ScrobbleResult(isSuccess = false, canRetry = false, errorMessage = e.message)
        }
    }
}
