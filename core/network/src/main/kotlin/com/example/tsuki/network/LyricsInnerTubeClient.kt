package com.example.tsuki.network

import android.util.Log
import com.example.tsuki.artist.ArtistBrowseOutcome
import com.example.tsuki.artist.ArtistLoadResult
import com.example.tsuki.artist.ArtistLoader
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.artist.ArtistRelease
import com.example.tsuki.artist.ArtistReleaseClassifier
import com.example.tsuki.artist.ArtistRemoteFetcher
import com.example.tsuki.data.local.ArtistNameNormalizer
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.search.MusicSearchPage
import com.example.tsuki.search.VideoSearchItem
import com.example.tsuki.search.VideoSearchPage
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.util.Locale

internal class LyricsInnerTubeClient(
    private val http: InnerTubeHttp
) {
suspend fun fetchLyricsForVideo(
    videoId: String,
    cookie: String? = null,
    visitorData: String? = null,
    dataSyncId: String? = null
): String? =
    withContext(Dispatchers.IO) {
        try {
            http.withRetry {
                val sapisidHash = cookie?.let { http.buildSapisidHash(it, YTM_ORIGIN) }
                val body = buildJsonObject {
                    putJsonObject("context") {
                        putJsonObject("client") {
                            put("clientName",    WEB_REMIX_CLIENT_NAME)
                            put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                            put("hl",            http.getClientHl())
                            put("gl",            http.getClientGl())
                            if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                        }
                        http.sanitizeDataSyncId(dataSyncId)?.let { cleanSyncId ->
                            putJsonObject("user") {
                                put("onBehalfOfUser", cleanSyncId)
                            }
                        }
                    }
                    put("videoId", videoId)
                }
                val nextResp = http.httpClient.post("${YTM_API_BASE}next") {
                    contentType(ContentType.Application.Json)
                    headers {
                        append("X-YouTube-Client-Name",    WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Origin",   YTM_ORIGIN)
                        append("Accept-Language", http.getAcceptLanguageHeader())
                        append(HttpHeaders.UserAgent, USER_AGENT)
                        if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                        if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                    }
                    setBody(body)
                }.body<JsonElement>()

                val tabs = nextResp.jsonObject["contents"]
                    ?.jsonObject?.get("singleColumnBrowseResultsRenderer")
                    ?.jsonObject?.get("tabs")
                    ?.jsonArray ?: return@withRetry null

                var lyricsBrowseId: String? = null
                for (tab in tabs) {
                    val tabRenderer = tab.jsonObject["tabRenderer"]?.jsonObject ?: continue
                    val title = tabRenderer["title"]?.jsonPrimitive?.content
                    val browseId = tabRenderer["endpoint"]?.jsonObject
                        ?.get("browseEndpoint")?.jsonObject
                        ?.get("browseId")?.jsonPrimitive?.content

                    val isLyricsTab = title.equals("Lyrics", ignoreCase = true) ||
                        title.equals("Letra", ignoreCase = true) ||
                        title.equals("Letras", ignoreCase = true) ||
                        title.equals("Liedtext", ignoreCase = true) ||
                        title.equals("Paroles", ignoreCase = true) ||
                        browseId?.startsWith("FEmusic_lyrics") == true ||
                        browseId?.contains("lyrics", ignoreCase = true) == true

                    if (isLyricsTab && browseId != null) {
                        lyricsBrowseId = browseId
                        break
                    }
                }

                if (lyricsBrowseId == null) return@withRetry null

                val browseBody = buildJsonObject {
                    putJsonObject("context") {
                        putJsonObject("client") {
                            put("clientName",    WEB_REMIX_CLIENT_NAME)
                            put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                            put("hl",            http.getClientHl())
                            put("gl",            http.getClientGl())
                            if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                        }
                        http.sanitizeDataSyncId(dataSyncId)?.let { cleanSyncId ->
                            putJsonObject("user") {
                                put("onBehalfOfUser", cleanSyncId)
                            }
                        }
                    }
                    put("browseId", lyricsBrowseId)
                }

                val browseResp = http.httpClient.post("${YTM_API_BASE}browse") {
                    contentType(ContentType.Application.Json)
                    headers {
                        append("X-YouTube-Client-Name",    WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Origin",   YTM_ORIGIN)
                        append("Accept-Language", http.getAcceptLanguageHeader())
                        append(HttpHeaders.UserAgent, USER_AGENT)
                        if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                        if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                    }
                    setBody(browseBody)
                }.body<JsonElement>()

                val descriptionRuns = browseResp.jsonObject["contents"]
                    ?.jsonObject?.get("sectionListRenderer")
                    ?.jsonObject?.get("contents")
                    ?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("musicDescriptionShelfRenderer")
                    ?.jsonObject?.get("description")
                    ?.jsonObject?.get("runs")
                    ?.jsonArray

                val lyricsText = descriptionRuns?.joinToString("") {
                    it.jsonObject["text"]?.jsonPrimitive?.content ?: ""
                }?.trim()

                if (!lyricsText.isNullOrBlank()) lyricsText else null
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(INNERTUBE_TAG, "fetchLyricsForVideo failed for $videoId: ${e.message}")
            null
        }
    }


}
