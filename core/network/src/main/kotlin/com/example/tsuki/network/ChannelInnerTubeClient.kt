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

internal class ChannelInnerTubeClient(
    private val http: InnerTubeHttp
) {
    private val channelMetadataCache = LinkedHashMap<String, Pair<Long, TSukiInnerTubeClient.ChannelMetadata>>(64, 0.75f, true)

    private fun getCachedChannelMetadata(key: String): Pair<Long, TSukiInnerTubeClient.ChannelMetadata>? =
        synchronized(channelMetadataCache) { channelMetadataCache[key] }

    private fun putCachedChannelMetadata(key: String, value: Pair<Long, TSukiInnerTubeClient.ChannelMetadata>) {
        synchronized(channelMetadataCache) {
            channelMetadataCache[key] = value
            while (channelMetadataCache.size > 60) {
                val eldest = channelMetadataCache.entries.firstOrNull()?.key ?: break
                channelMetadataCache.remove(eldest)
            }
        }
    }

suspend fun fetchChannelPlaylists(channelId: String): List<TSukiInnerTubeClient.ChannelPlaylist> =
    withContext(Dispatchers.IO) {
        if (channelId.isBlank() || !channelId.startsWith("UC")) return@withContext emptyList()
        try {
            val tabsResponse = http.httpClient.post("${YT_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(
                    http.buildBrowseBody(
                        browseId = channelId,
                        visitorData = null,
                        dataSyncId = null,
                        clientName = WEB_CLIENT_NAME,
                        clientVersion = WEB_CLIENT_VERSION,
                        clientId = WEB_CLIENT_ID
                    )
                )
            }.body<JsonElement>()

            val tabEndpoint = ChannelInnerTubeParser.findPlaylistsTabEndpoint(tabsResponse)
            val browseId = tabEndpoint?.first ?: return@withContext emptyList()
            val params = tabEndpoint.second

            val playlistsResponse = http.httpClient.post("${YT_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(
                    http.buildBrowseBody(
                        browseId = browseId,
                        visitorData = null,
                        dataSyncId = null,
                        clientName = WEB_CLIENT_NAME,
                        clientVersion = WEB_CLIENT_VERSION,
                        clientId = WEB_CLIENT_ID,
                        params = params
                    )
                )
            }.body<JsonElement>()

            ChannelInnerTubeParser.parseChannelPlaylists(playlistsResponse)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchChannelPlaylists failed for $channelId: ${e.message}")
            emptyList()
        }
    }


suspend fun fetchYouTubePlaylistVideos(playlistId: String): List<MediaTrack> =
    withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL")
        if (cleanId.isBlank()) return@withContext emptyList()
        try {
            val body = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", http.getClientHl())
                        put("gl", http.getClientGl())
                    }
                }
                put("browseId", "VL$cleanId")
            }
            val response = http.httpClient.post("${YT_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(body)
            }.body<JsonElement>()

            ChannelInnerTubeParser.parseYouTubePlaylistVideos(response)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchYouTubePlaylistVideos failed for $cleanId: ${e.message}")
            emptyList()
        }
    }


suspend fun fetchChannelMetadata(channelId: String): TSukiInnerTubeClient.ChannelMetadata? =
    withContext(Dispatchers.IO) {
        if (channelId.isBlank() || !channelId.startsWith("UC")) return@withContext null
        val cached = getCachedChannelMetadata(channelId)
        if (cached != null && System.currentTimeMillis() - cached.first < 20L * 60L * 1000L) {
            return@withContext cached.second
        }
        try {
            val body = http.buildBrowseBody(
                browseId = channelId,
                visitorData = null,
                dataSyncId = null,
                clientName = WEB_CLIENT_NAME,
                clientVersion = WEB_CLIENT_VERSION,
                clientId = WEB_CLIENT_ID
            )
            val response = http.httpClient.post("${YT_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(body)
            }.body<JsonElement>()

            val parsed = ChannelInnerTubeParser.parseChannelMetadata(response, channelId)
            putCachedChannelMetadata(channelId, System.currentTimeMillis() to parsed)
            parsed
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchChannelMetadata failed for $channelId: ${e.message}")
            null
        }
    }


suspend fun fetchChannelAbout(channelId: String, continuationToken: String? = null): TSukiInnerTubeClient.ChannelMetadata? =
    withContext(Dispatchers.IO) {
        if (channelId.isBlank() && continuationToken.isNullOrBlank()) return@withContext null
        try {
            val body = http.buildBrowseBody(
                browseId = channelId,
                visitorData = null,
                dataSyncId = null,
                clientName = WEB_CLIENT_NAME,
                clientVersion = WEB_CLIENT_VERSION,
                clientId = WEB_CLIENT_ID,
                continuation = continuationToken,
                params = if (continuationToken.isNullOrBlank()) "EgVhYm91dPIGBAoCEgA%3D" else null
            )
            val response = http.httpClient.post("${YT_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(body)
            }.body<JsonElement>()
            ChannelInnerTubeParser.parseChannelAboutResponse(response.jsonObject)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchChannelAbout failed for $channelId: ${e.message}")
            null
        }
    }


suspend fun fetchChannelTabPage(
    channelId: String,
    tab: TSukiInnerTubeClient.ChannelTabKind,
    tabParams: String? = null,
    continuation: String? = null
): TSukiInnerTubeClient.ChannelVideosPage = withContext(Dispatchers.IO) {
    if (channelId.isBlank() && continuation.isNullOrBlank()) return@withContext TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null)
    try {
        val effectiveParams = tabParams ?: when (tab) {
            TSukiInnerTubeClient.ChannelTabKind.VIDEOS -> CHANNEL_VIDEOS_PARAMS
            TSukiInnerTubeClient.ChannelTabKind.SHORTS -> CHANNEL_SHORTS_PARAMS
            TSukiInnerTubeClient.ChannelTabKind.LIVE -> CHANNEL_LIVE_PARAMS
            else -> null
        }
        val body = http.buildBrowseBody(
            browseId = channelId,
            visitorData = null,
            dataSyncId = null,
            clientName = WEB_CLIENT_NAME,
            clientVersion = WEB_CLIENT_VERSION,
            clientId = WEB_CLIENT_ID,
            continuation = continuation,
            params = if (continuation == null) effectiveParams else null
        )
        val response = http.httpClient.post("${YT_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                append("X-Origin", YT_ORIGIN)
                append("Referer", YT_REFERER)
                append(HttpHeaders.UserAgent, USER_AGENT)
            }
            setBody(body)
        }.body<JsonElement>()
        ChannelInnerTubeParser.parseChannelTabResponse(response.jsonObject, tab, isContinuation = continuation != null)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchChannelTabPage failed for $channelId ($tab): ${e.message}")
        TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null)
    }
}


suspend fun fetchChannelPlaylistsPage(
    channelId: String,
    tabParams: String? = null,
    continuation: String? = null
): TSukiInnerTubeClient.ChannelPlaylistsPage = withContext(Dispatchers.IO) {
    if (channelId.isBlank() && continuation.isNullOrBlank()) return@withContext TSukiInnerTubeClient.ChannelPlaylistsPage(emptyList(), null)
    try {
        val effectiveParams = if (continuation == null) {
            tabParams ?: run {
                val rootBody = http.buildBrowseBody(
                    browseId = channelId,
                    visitorData = null,
                    dataSyncId = null,
                    clientName = WEB_CLIENT_NAME,
                    clientVersion = WEB_CLIENT_VERSION,
                    clientId = WEB_CLIENT_ID
                )
                val tabsResp = http.httpClient.post("${YT_API_BASE}browse") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                        append("X-Origin", YT_ORIGIN)
                        append("Referer", YT_REFERER)
                        append(HttpHeaders.UserAgent, USER_AGENT)
                    }
                    setBody(rootBody)
                }.body<JsonElement>()
                ChannelInnerTubeParser.findPlaylistsTabEndpoint(tabsResp)?.second ?: return@withContext TSukiInnerTubeClient.ChannelPlaylistsPage(emptyList(), null)
            }
        } else null

        val response = http.httpClient.post("${YT_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                append("X-Origin", YT_ORIGIN)
                append("Referer", YT_REFERER)
                append(HttpHeaders.UserAgent, USER_AGENT)
            }
            setBody(
                http.buildBrowseBody(
                    browseId = channelId,
                    visitorData = null,
                    dataSyncId = null,
                    clientName = WEB_CLIENT_NAME,
                    clientVersion = WEB_CLIENT_VERSION,
                    clientId = WEB_CLIENT_ID,
                    continuation = continuation,
                    params = effectiveParams
                )
            )
        }.body<JsonElement>()

        val playlists = ChannelInnerTubeParser.parseChannelPlaylists(response)
        val nextToken = InnerTubeJson.findFirstRenderer(response, "continuationItemRenderer")
            ?.get("continuationEndpoint")?.jsonObject
            ?.get("continuationCommand")?.jsonObject
            ?.get("token")?.jsonPrimitive?.contentOrNull
            ?: response.jsonObject["continuationContents"]?.jsonObject
                ?.get("gridContinuation")?.jsonObject
                ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("nextContinuationData")?.jsonObject
                ?.get("continuation")?.jsonPrimitive?.contentOrNull
        TSukiInnerTubeClient.ChannelPlaylistsPage(playlists, nextToken)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchChannelPlaylistsPage failed for $channelId: ${e.message}")
        TSukiInnerTubeClient.ChannelPlaylistsPage(emptyList(), null)
    }
}

suspend fun fetchChannelVideos(
    channelId: String,
    maxPages: Int = 10,
    onPageLoaded: suspend (List<MediaTrack>) -> Unit = {}
): List<MediaTrack> =
    withContext(Dispatchers.IO) {
        if (channelId.isBlank() || !channelId.startsWith("UC")) return@withContext emptyList()
        val all = mutableListOf<MediaTrack>()
        val seen = mutableSetOf<String>()
        var continuation: String? = null
        try {
            for (i in 0 until maxPages) {
                val page = fetchChannelVideosPage(channelId, continuation)
                val fresh = page.tracks.filter { seen.add(it.id) }
                if (fresh.isNotEmpty()) {
                    all.addAll(fresh)
                    onPageLoaded(all.toList())
                }
                continuation = page.continuation
                if (continuation.isNullOrBlank()) break
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchChannelVideos failed for $channelId: ${e.message}")
        }
        all
    }

suspend fun fetchChannelVideosPage(channelId: String, continuation: String?): TSukiInnerTubeClient.ChannelVideosPage =
    withContext(Dispatchers.IO) {
        try {
            val body = http.buildBrowseBody(
                browseId = channelId,
                visitorData = null,
                dataSyncId = null,
                clientName = WEB_CLIENT_NAME,
                clientVersion = WEB_CLIENT_VERSION,
                clientId = WEB_CLIENT_ID,
                continuation = continuation,
                params = if (continuation == null) CHANNEL_VIDEOS_PARAMS else null
            )
            val response = http.httpClient.post("${YT_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(body)
            }.body<JsonElement>()

            val items: JsonArray? = if (continuation == null) {
                ChannelInnerTubeParser.findChannelTabContents(response)
            } else {
                response.jsonObject["onResponseReceivedActions"]?.jsonArray
                    ?.firstNotNullOfOrNull { action ->
                        action.jsonObject["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray
                    }
                    ?: response.jsonObject["continuationContents"]?.jsonObject
                        ?.get("richGridContinuation")?.jsonObject?.get("contents")?.jsonArray
            }

            val tracks = mutableListOf<MediaTrack>()
            for (item in items ?: JsonArray(emptyList())) {
                val content = item.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject ?: continue
                val renderer = content["videoRenderer"]?.jsonObject
                val lockup = content["lockupViewModel"]?.jsonObject
                val gridVideo = content["gridVideoRenderer"]?.jsonObject
                val track = when {
                    renderer != null -> VideoSearchParser.parseVideoRenderer(renderer)
                    lockup != null -> VideoSearchParser.parseLockupViewModel(lockup)?.copy(isVideoItem = true)
                    gridVideo != null -> ChannelInnerTubeParser.parseGridVideoRenderer(gridVideo)
                    else -> null
                }
                if (track != null) tracks.add(track.copy(isVideoItem = true))
            }

            val nextToken = ChannelInnerTubeParser.findLastContinuationToken(items)
                ?: response.jsonObject["continuationContents"]?.jsonObject
                    ?.get("richGridContinuation")?.jsonObject
                    ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content

            TSukiInnerTubeClient.ChannelVideosPage(tracks, nextToken)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(INNERTUBE_TAG, "fetchChannelVideosPage failed: ${e.message}")
            TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null)
        }
    }


}
