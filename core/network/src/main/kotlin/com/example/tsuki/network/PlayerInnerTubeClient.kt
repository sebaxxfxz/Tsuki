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

internal class PlayerInnerTubeClient(
    private val http: InnerTubeHttp,
    private val channelClient: ChannelInnerTubeClient
) {
suspend fun fetchMixTracks(seedId: String): List<MediaTrack> = withContext(Dispatchers.IO) {
    try {
        val clean = seedId.removePrefix("RDAMVM").removePrefix("RD")
        if (clean.length == 11 && clean != seedId) fetchRelatedVideos(clean)
        else channelClient.fetchYouTubePlaylistVideos(seedId)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.e(INNERTUBE_TAG, "fetchMixTracks failed: ${e.message}", e)
        emptyList()
    }
}

suspend fun fetchRelatedTracks(videoId: String, visitorData: String? = null): List<MediaTrack> =
    fetchRelatedVideos(videoId, visitorData)

suspend fun fetchRadioBatch(
    videoId: String,
    continuation: String? = null,
    playlistId: String? = null,
    visitorData: String? = null
): RadioTracksBatch = withContext(Dispatchers.IO) {
    try {
        http.withRetry {
            val resolvedPlaylistId = playlistId?.takeIf { it.isNotBlank() } ?: "RDAMVM$videoId"
            val radioBody = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_REMIX_CLIENT_NAME)
                        put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                        put("hl", http.getClientHl())
                        put("gl", http.getClientGl())
                    }
                }
                if (!continuation.isNullOrBlank()) {
                    put("continuation", continuation)
                    put("playlistId", resolvedPlaylistId)
                } else {
                    put("videoId", videoId)
                    put("playlistId", resolvedPlaylistId)
                }
            }
            val radioResponse = http.postNext(radioBody, visitorData)
            val (batch, automixFromRadio) = parseWatchNextRadioBatch(radioResponse)
            val seenIds = mutableSetOf(videoId)
            val collected = mutableListOf<MediaTrack>()
            for (track in batch.tracks) {
                val tid = track.videoId ?: track.id
                if (seenIds.add(tid)) collected.add(track)
            }
            var nextCont = batch.continuation

            if (continuation.isNullOrBlank() && collected.size < 3) {
                try {
                    val bareBody = buildJsonObject {
                        putJsonObject("context") {
                            putJsonObject("client") {
                                put("clientName", WEB_REMIX_CLIENT_NAME)
                                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                put("hl", http.getClientHl())
                                put("gl", http.getClientGl())
                            }
                        }
                        put("videoId", videoId)
                    }
                    val (bareBatch, automixPlaylistId) = parseWatchNextRadioBatch(http.postNext(bareBody, visitorData))
                    for (track in bareBatch.tracks) {
                        val tid = track.videoId ?: track.id
                        if (seenIds.add(tid)) collected.add(track)
                    }
                    if (nextCont == null) nextCont = bareBatch.continuation
                    val fallbackPlaylistId = automixPlaylistId ?: automixFromRadio
                    if (collected.size < 3 && fallbackPlaylistId != null) {
                        val mixBody = buildJsonObject {
                            putJsonObject("context") {
                                putJsonObject("client") {
                                    put("clientName", WEB_REMIX_CLIENT_NAME)
                                    put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                    put("hl", http.getClientHl())
                                    put("gl", http.getClientGl())
                                }
                            }
                            put("videoId", videoId)
                            put("playlistId", fallbackPlaylistId)
                        }
                        val (mixBatch, _) = parseWatchNextRadioBatch(http.postNext(mixBody, visitorData))
                        for (track in mixBatch.tracks) {
                            val tid = track.videoId ?: track.id
                            if (seenIds.add(tid)) collected.add(track)
                        }
                        if (nextCont == null) nextCont = mixBatch.continuation
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.d(INNERTUBE_TAG, "Automix fallback failed for $videoId: ${e.message}")
                }
            }
            RadioTracksBatch(tracks = collected, continuation = nextCont)
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "fetchRadioBatch failed for $videoId: ${e.message}")
        RadioTracksBatch()
    }
}

suspend fun fetchRelatedVideos(videoId: String, visitorData: String? = null): List<MediaTrack> =
    fetchRadioBatch(videoId = videoId, continuation = null, visitorData = visitorData).tracks

private val audioConfigCache = java.util.concurrent.ConcurrentHashMap<String, TSukiInnerTubeClient.PlayerAudioConfig>()

fun getCachedLoudnessDb(videoId: String): Double? = audioConfigCache[videoId]?.loudnessDb

fun cacheLoudnessDb(videoId: String, loudnessDb: Double) {
    if (videoId.isBlank()) return
    audioConfigCache[videoId] = TSukiInnerTubeClient.PlayerAudioConfig(loudnessDb = loudnessDb)
}

suspend fun fetchPlayerAudioConfig(videoId: String): TSukiInnerTubeClient.PlayerAudioConfig? =
    withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        audioConfigCache[videoId]?.let { return@withContext it }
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
                put("videoId", videoId)
            }
            val response = http.httpClient.post("${YT_API_BASE}player") {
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

            extractAudioConfig(response)?.also {
                audioConfigCache[videoId] = it
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchPlayerAudioConfig failed for $videoId: ${e.message}")
            null
        }
    }

fun extractAudioConfig(element: JsonElement?): TSukiInnerTubeClient.PlayerAudioConfig? {
    val obj = element as? JsonObject ?: return null
    val audioConfig = obj["playerConfig"]?.jsonObject?.get("audioConfig")?.jsonObject
        ?: obj["audioConfig"]?.jsonObject
    val loudnessDb = audioConfig?.get("loudnessDb")?.jsonPrimitive?.doubleOrNull
    val perceptualLoudnessDb = audioConfig?.get("perceptualLoudnessDb")?.jsonPrimitive?.doubleOrNull
    if (loudnessDb != null || perceptualLoudnessDb != null) {
        return TSukiInnerTubeClient.PlayerAudioConfig(loudnessDb, perceptualLoudnessDb)
    }
    return null
}

suspend fun fetchVideoDescription(videoId: String): String? =
    withContext(Dispatchers.IO) {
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
                put("videoId", videoId)
            }
            val response = http.httpClient.post("${YT_API_BASE}player") {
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

            extractAudioConfig(response)?.also {
                audioConfigCache[videoId] = it
            }

            findDescriptionText(response)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchVideoDescription failed for $videoId: ${e.message}")
            null
        }
    }

fun findDescriptionText(element: JsonElement?, depth: Int = 0): String? {
    if (depth > 20 || element == null) return null
    when (element) {
        is JsonObject -> {
            if (element.containsKey("playerMicroformatRenderer")) {
                val micro = element["playerMicroformatRenderer"]?.jsonObject
                val desc = micro?.get("description")?.jsonObject
                val simple = desc?.get("simpleText")?.jsonPrimitive?.content
                if (!simple.isNullOrBlank()) return simple
                val runs = desc?.get("runs")?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
                if (!runs.isNullOrBlank()) return runs
            }
            if (element.containsKey("attributedDescription")) {
                val attr = element["attributedDescription"]?.jsonObject
                val content = attr?.get("content")?.jsonPrimitive?.content
                if (!content.isNullOrBlank()) return content
            }
            for ((_, value) in element) {
                findDescriptionText(value, depth + 1)?.let { return it }
            }
        }
        is JsonArray -> {
            for (item in element) {
                findDescriptionText(item, depth + 1)?.let { return it }
            }
        }
        else -> {}
    }
    return null
}


suspend fun fetchComments(videoId: String, visitorData: String? = null, cookie: String? = null): List<TSukiInnerTubeClient.YouTubeComment> =
    withContext(Dispatchers.IO) {
        try {
            val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { http.buildSapisidHash(it, YT_ORIGIN) }
            val body = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", http.getClientHl())
                        put("gl", http.getClientGl())
                        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    }
                }
                put("videoId", videoId)
            }
            val firstResponse = http.httpClient.post("${YT_API_BASE}next") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (!cookie.isNullOrBlank()) {
                        append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                    }
                    visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                }
                setBody(body)
            }.body<JsonElement>()

            val token = findCommentsContinuationToken(firstResponse)
            if (token.isNullOrBlank()) {
                Log.d(INNERTUBE_TAG, "fetchComments no token for $videoId keys=${firstResponse.jsonObject.keys.take(8)}")
                val fallback = tryFallbackNewPipeComments(videoId)
                if (fallback.isNotEmpty()) return@withContext fallback
                return@withContext emptyList()
            }

            val contBody = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", http.getClientHl())
                        put("gl", http.getClientGl())
                        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    }
                }
                put("continuation", token)
            }
            val commentsResponse = http.httpClient.post("${YT_API_BASE}next") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (!cookie.isNullOrBlank()) {
                        append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                    }
                    visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                }
                setBody(contBody)
            }.body<JsonElement>()

            val parsed = parseCommentsResponse(commentsResponse)
            if (parsed.isEmpty()) {
                val fallback = tryFallbackNewPipeComments(videoId)
                if (fallback.isNotEmpty()) return@withContext fallback
            }
            parsed
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(INNERTUBE_TAG, "fetchComments failed for $videoId: ${e.message}")
            tryFallbackNewPipeComments(videoId).ifEmpty { emptyList() }
        }
    }

suspend fun tryFallbackNewPipeComments(videoId: String): List<TSukiInnerTubeClient.YouTubeComment> = withContext(Dispatchers.IO) {
    try {
        val extractor = org.schabi.newpipe.extractor.ServiceList.YouTube.getCommentsExtractor("https://www.youtube.com/watch?v=$videoId")
        extractor.fetchPage()
        val comments = extractor.initialPage?.items?.mapNotNull { item ->
            try {
                val text = item.commentText?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val author = item.uploaderName?.takeIf { it.isNotBlank() } ?: item.name?.takeIf { it.isNotBlank() } ?: "Anónimo"
                val avatar = ImageUrlPolicy.normalizeImageUrl(
                    item.uploaderAvatars?.maxByOrNull { it.height }?.url
                        ?: item.thumbnails?.maxByOrNull { it.height }?.url
                )
                val id = item.url?.ifBlank { null } ?: (author + text).hashCode().toString()
                TSukiInnerTubeClient.YouTubeComment(id = id, author = author, avatarUrl = avatar, text = text)
            } catch (_: Exception) { null }
        } ?: emptyList()
        comments.take(50)
    } catch (_: Exception) { emptyList() }
}


fun findCommentsContinuationToken(root: JsonElement?): String? {
    if (root == null || root !is JsonObject) return null
    try {
        val panels = root.jsonObject["engagementPanels"]?.jsonArray
        if (panels != null) {
            for (panel in panels) {
                val renderer = panel.jsonObject["engagementPanelSectionListRenderer"]?.jsonObject ?: continue
                val identifier = renderer["panelIdentifier"]?.jsonPrimitive?.content ?: ""
                if (!identifier.contains("comment", ignoreCase = true)) continue
                val contentObj = renderer["content"]?.jsonObject?.get("continuationItemRenderer")?.jsonObject ?: continue
                val token = contentObj["continuationEndpoint"]?.jsonObject
                    ?.get("continuationCommand")?.jsonObject
                    ?.get("token")?.jsonPrimitive?.content
                if (!token.isNullOrBlank()) return token
            }
        }
    } catch (_: Exception) {}
    return InnerTubeJson.findFirstContinuationToken(root, 0)
}


fun extractCommentText(props: JsonObject?): String? {
    val content = props?.get("content") as? JsonObject ?: return null
    val ct = content["contentText"] ?: return null
    return when (ct) {
        is kotlinx.serialization.json.JsonPrimitive -> ct.contentOrNull?.takeIf { it.isNotBlank() }
        is JsonObject -> {
            (ct["runs"] as? JsonArray)?.joinToString("") { elem ->
                ((elem as? JsonObject)?.get("text") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: ""
            }?.takeIf { it.isNotBlank() }
                ?: (ct["simpleText"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }
        is JsonArray -> ct.joinToString("") { elem ->
            ((elem as? JsonObject)?.get("text") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                ?: (elem as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                ?: ""
        }.takeIf { it.isNotBlank() }
    }
}

fun extractPublishedText(props: JsonObject?): String? {
    val raw = props?.get("publishedTimeText") ?: return null
    return when (raw) {
        is kotlinx.serialization.json.JsonPrimitive -> raw.contentOrNull?.takeIf { it.isNotBlank() }
        is JsonObject -> (raw["runs"] as? JsonArray)?.joinToString("") { elem ->
            ((elem as? JsonObject)?.get("text") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: ""
        }?.takeIf { it.isNotBlank() }
            ?: (raw["simpleText"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        else -> null
    }
}

fun parseCommentsResponse(response: JsonElement): List<TSukiInnerTubeClient.YouTubeComment> {
    val comments = mutableListOf<TSukiInnerTubeClient.YouTubeComment>()
    try {
        val payloads = response.jsonObject["frameworkUpdates"]?.jsonObject
            ?.get("entityBatchUpdate")?.jsonObject
            ?.get("payloads")?.jsonArray

        val entities = mutableMapOf<String, JsonObject>()
        val authorEntities = mutableMapOf<String, JsonObject>()
        if (payloads != null) {
            for (p in payloads) {
                val commentEntity = p.jsonObject["commentEntityPayload"]?.jsonObject
                if (commentEntity != null) {
                    val key = commentEntity["key"]?.jsonPrimitive?.content ?: continue
                    entities[key] = commentEntity
                }
                val authorEntity = p.jsonObject["authorEntityPayload"]?.jsonObject
                if (authorEntity != null) {
                    val key = authorEntity["key"]?.jsonPrimitive?.content ?: continue
                    authorEntities[key] = authorEntity
                }
            }
        }

        collectCommentThreadKeys(response, 0).forEach { key ->
            val entity = entities.entries.firstOrNull { it.key == key || it.key.endsWith(key) }?.value ?: return@forEach
            val props = entity["properties"]?.jsonObject
            val authorObj = entity["author"]?.jsonObject
            val toolbar = entity["toolbar"]?.jsonObject
            val text = extractCommentText(props) ?: return@forEach
            val id = key.removePrefix("comment:")

            val authorKey = authorObj?.get("key")?.jsonPrimitive?.content
            val resolvedAuthor = if (authorKey != null) authorEntities[authorKey] else null

            val displayName = resolvedAuthor?.get("displayName")?.jsonPrimitive?.content
                ?: authorObj?.get("displayName")?.jsonPrimitive?.content
                ?: "Anónimo"
            val avatar = resolvedAuthor?.get("avatar")?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                ?: resolvedAuthor?.get("avatarThumbnailUrl")?.jsonPrimitive?.content
                ?: authorObj?.get("avatarThumbnailUrl")?.jsonPrimitive?.content

            comments.add(
                TSukiInnerTubeClient.YouTubeComment(
                    id = id,
                    author = displayName,
                    avatarUrl = avatar,
                    text = text,
                    likesText = toolbar?.get("likeCountNotliked")?.jsonPrimitive?.content?.takeIf { it != "0" },
                    publishedText = extractPublishedText(props)
                )
            )
        }

        if (comments.isEmpty()) {
            entities.values.forEach { entity ->
                val props = entity["properties"]?.jsonObject ?: return@forEach
                val text = extractCommentText(props) ?: return@forEach
                val authorObj = entity["author"]?.jsonObject
                val toolbar = entity["toolbar"]?.jsonObject

                val authorKey = authorObj?.get("key")?.jsonPrimitive?.content
                val resolvedAuthor = if (authorKey != null) authorEntities[authorKey] else null

                val displayName = resolvedAuthor?.get("displayName")?.jsonPrimitive?.content
                    ?: authorObj?.get("displayName")?.jsonPrimitive?.content
                    ?: "Anónimo"
                val avatar = resolvedAuthor?.get("avatar")?.jsonObject
                    ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                    ?: resolvedAuthor?.get("avatarThumbnailUrl")?.jsonPrimitive?.content
                    ?: authorObj?.get("avatarThumbnailUrl")?.jsonPrimitive?.content

                comments.add(
                    TSukiInnerTubeClient.YouTubeComment(
                        id = entity["key"]?.jsonPrimitive?.content ?: "",
                        author = displayName,
                        avatarUrl = avatar,
                        text = text,
                        likesText = toolbar?.get("likeCountNotliked")?.jsonPrimitive?.content?.takeIf { it != "0" },
                        publishedText = extractPublishedText(props)
                    )
                )
            }
        }
        if (comments.isEmpty()) {
            collectLegacyCommentRenderers(response, 0).forEach { rend ->
                val text = rend["contentText"]?.jsonObject?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
                    ?: rend["contentText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content ?: return@forEach
                if (text.isBlank()) return@forEach
                val author = rend["authorText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                    ?: rend["authorText"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: "Anónimo"
                val avatar = rend["authorThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                val likes = rend["voteCount"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "0" }
                val published = rend["publishedTimeText"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
                comments.add(TSukiInnerTubeClient.YouTubeComment(id = text.hashCode().toString(), author = author, avatarUrl = avatar, text = text, likesText = likes, publishedText = published))
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseCommentsResponse error: ${e.message}")
    }
    return comments.distinctBy { it.id }.filter { it.text.isNotBlank() }.take(50)
}

fun collectLegacyCommentRenderers(element: JsonElement?, depth: Int): List<JsonObject> {
    if (depth > 25 || element == null) return emptyList()
    val out = mutableListOf<JsonObject>()
    when (element) {
        is JsonObject -> {
            element["commentRenderer"]?.jsonObject?.let { out.add(it) }
            for ((k, v) in element) {
                if (k == "commentEntityPayload") continue
                out.addAll(collectLegacyCommentRenderers(v, depth + 1))
            }
        }
        is JsonArray -> for (i in element) out.addAll(collectLegacyCommentRenderers(i, depth + 1))
        else -> {}
    }
    return out
}

fun collectCommentThreadKeys(element: JsonElement?, depth: Int): List<String> {
    if (depth > 25) return emptyList()
    val keys = mutableListOf<String>()
    when (element) {
        is JsonObject -> {
            val tez = element["commentThreadRenderer"]?.jsonObject
                ?.get("commentViewModel")?.jsonObject
                ?.get("commentKey")?.jsonPrimitive?.content
            if (tez != null) keys.add(tez)
            for ((key, value) in element) {
                if (key == "commentEntityPayload") continue
                keys.addAll(collectCommentThreadKeys(value, depth + 1))
            }
        }
        is JsonArray -> {
            for (item in element) keys.addAll(collectCommentThreadKeys(item, depth + 1))
        }
        else -> {}
    }
    return keys
}

suspend fun fetchSimilarBlocks(
    seedTracks: List<MediaTrack>,
    visitorData: String? = null,
    maxBlocks: Int = 5,
    perBlock: Int = 8
): List<Pair<String, List<MediaTrack>>> = withContext(Dispatchers.IO) {
    if (seedTracks.isEmpty()) return@withContext emptyList()
    val shuffled = seedTracks.shuffled().take(maxBlocks)
    kotlinx.coroutines.coroutineScope {
        val deferred = shuffled.map { seed ->
            async {
                val vid = seed.videoId ?: seed.id
                if (vid.isBlank()) return@async null
                try {
                    val related = fetchRelatedVideos(vid, visitorData).take(perBlock)
                    if (related.isNotEmpty()) "Similar a ${seed.title.take(24)}" to related else null
                } catch (_: Exception) { null }
            }
        }
        deferred.awaitAll().filterNotNull().shuffled()
    }
}


fun parseWatchNextQueue(root: JsonElement): Pair<List<MediaTrack>, String?> {
    val (batch, automix) = parseWatchNextRadioBatch(root)
    return batch.tracks to automix
}

fun parseWatchNextRadioBatch(root: JsonElement): Pair<RadioTracksBatch, String?> {
    val tracks = mutableListOf<MediaTrack>()
    var automixPlaylistId: String? = null
    var continuation: String? = null
    try {
        val panel = root.jsonObject["contents"]?.jsonObject
            ?.get("singleColumnMusicWatchNextResultsRenderer")?.jsonObject
            ?.get("tabbedRenderer")?.jsonObject
            ?.get("watchNextTabbedResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("tabRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("musicQueueRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("playlistPanelRenderer")?.jsonObject
            ?: root.jsonObject["continuationContents"]?.jsonObject
                ?.get("playlistPanelContinuation")?.jsonObject
            ?: return RadioTracksBatch() to null

        continuation = extractRadioContinuationToken(panel["continuations"]?.jsonArray)
        val queueItems = panel["contents"]?.jsonArray ?: return RadioTracksBatch(emptyList(), continuation) to null
        for (item in queueItems) {
            if (item !is JsonObject) continue
            if (item.containsKey("automixPlaylistVideoRenderer")) {
                automixPlaylistId = item["automixPlaylistVideoRenderer"]?.jsonObject
                    ?.get("navigationEndpoint")?.jsonObject
                    ?.get("watchEndpoint")?.jsonObject
                    ?.get("playlistId")?.jsonPrimitive?.content
                continue
            }
            val renderer = (item["playlistPanelVideoRenderer"]
                ?: item["playlistPanelVideoWrapperRenderer"]?.jsonObject
                    ?.get("primaryRenderer")?.jsonObject
                    ?.get("playlistPanelVideoRenderer"))?.jsonObject ?: continue
            val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: continue
            val title = renderer["title"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content ?: continue
            val artist = renderer["shortBylineText"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content ?: "YouTube Music"
            val thumb = renderer["thumbnail"]?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.content
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            tracks.add(
                MediaTrack(
                    id = videoId,
                    title = title,
                    artist = artist,
                    artworkUrl = thumb,
                    isLocal = false,
                    mediaType = MediaType.STREAM_AUDIO,
                    videoId = videoId,
                    isVideoItem = false
                )
            )
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseWatchNextRadioBatch error: ${e.message}")
    }
    return RadioTracksBatch(tracks = tracks, continuation = continuation) to automixPlaylistId
}

private fun extractRadioContinuationToken(continuations: JsonArray?): String? {
    if (continuations == null) return null
    for (entry in continuations) {
        val obj = entry as? JsonObject ?: continue
        val radioTok = obj["nextRadioContinuationData"]?.jsonObject
            ?.get("continuation")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        if (radioTok != null) return radioTok
        val nextTok = obj["nextContinuationData"]?.jsonObject
            ?.get("continuation")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        if (nextTok != null) return nextTok
    }
    return null
}


}
