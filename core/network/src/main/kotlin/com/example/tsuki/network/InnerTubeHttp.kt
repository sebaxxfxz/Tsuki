package com.example.tsuki.network

import android.util.Log
import androidx.compose.runtime.Immutable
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
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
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
import io.ktor.serialization.kotlinx.json.json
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
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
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
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit


internal class InnerTubeHttp {
@OptIn(ExperimentalSerializationApi::class)
val httpClient: HttpClient = HttpClient(OkHttp) {
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            explicitNulls     = false
            encodeDefaults    = true
        })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 45_000
        connectTimeoutMillis = 15_000
        socketTimeoutMillis  = 30_000
    }
    engine {
        config {
            connectTimeout(15, TimeUnit.SECONDS)
            readTimeout   (30, TimeUnit.SECONDS)
            protocols     (listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            retryOnConnectionFailure(true)
        }
    }
}

fun parseCookieMap(cookieString: String): Map<String, String> {
    return cookieString.split(";").associate { pair ->
        val idx = pair.indexOf("=")
        if (idx < 0) pair.trim() to ""
        else pair.take(idx).trim() to pair.drop(idx + 1).trim()
    }
}

suspend fun <T> withRetry(
    maxAttempts  : Int    = 3,
    initialDelay : Long   = 500L,
    factor       : Double = 2.0,
    block        : suspend () -> T
): T {
    var currentDelay = initialDelay
    var attempt      = 0
    while (true) {
        try {
            return block()
        } catch (e: IOException) {
            attempt++
            if (attempt >= maxAttempts) throw e
            delay(currentDelay)
            currentDelay = (currentDelay * factor).toLong()
        }
    }
}

fun getClientHl(): String = TSukiContentLocale.hl()
fun getClientGl(): String = TSukiContentLocale.gl()
fun getAcceptLanguageHeader(): String = TSukiContentLocale.acceptLanguage()

internal fun sanitizeDataSyncId(dataSyncId: String?): String? =
    dataSyncId?.substringBefore("||")?.trim()?.takeIf { it.isNotBlank() }

fun buildBrowseBody(
    browseId      : String,
    visitorData   : String?,
    dataSyncId    : String?,
    clientName    : String,
    clientVersion : String,
    clientId      : String,
    continuation  : String? = null,
    params        : String? = null
): JsonObject = buildJsonObject {
    putJsonObject("context") {
        putJsonObject("client") {
            put("hl", getClientHl())
            put("gl", getClientGl())
            put("clientName", clientName)
            put("clientVersion", clientVersion)
            put("utcOffsetMinutes", 0)
            if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
        }
        sanitizeDataSyncId(dataSyncId)?.let { cleanSyncId ->
            putJsonObject("user") {
                put("onBehalfOfUser", cleanSyncId)
                put("lockedSafetyMode", false)
            }
        }
    }
    if (continuation != null) put("continuation", continuation) else put("browseId", browseId)
    if (params != null) put("params", params)
}


fun buildSapisidHash(cookie: String, origin: String = YTM_ORIGIN): String? {
    val cookieMap = parseCookieMap(cookie)
    val sapisid = cookieMap["SAPISID"] ?: cookieMap["__Secure-3PAPISID"] ?: return null
    val currentTime = System.currentTimeMillis() / 1000
    val sha1 = MessageDigest.getInstance("SHA-1")
        .digest("$currentTime $sapisid $origin".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return "SAPISIDHASH ${currentTime}_$sha1"
}

suspend fun postAuthorizedBrowse(
    browseId: String,
    cookie: String?,
    visitorData: String?,
    dataSyncId: String?
): JsonElement = withContext(Dispatchers.IO) {
    val body = buildBrowseBody(
        browseId = browseId,
        visitorData = visitorData,
        dataSyncId = dataSyncId,
        clientName = WEB_REMIX_CLIENT_NAME,
        clientVersion = WEB_REMIX_CLIENT_VERSION,
        clientId = WEB_REMIX_CLIENT_ID
    )
    httpClient.post("${YTM_API_BASE}browse") {
        contentType(ContentType.Application.Json)
        parameter("prettyPrint", false)
        headers {
            append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
            append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
            append("X-Origin", YTM_ORIGIN)
            append("Referer", YTM_REFERER)
            append("Origin", YTM_ORIGIN)
            append(HttpHeaders.UserAgent, USER_AGENT)
            if (!cookie.isNullOrBlank()) {
                append("Cookie", cookie)
                buildSapisidHash(cookie)?.let { append("Authorization", it) }
            }
            visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
        }
        setBody(body)
    }.body<JsonElement>()
}

suspend fun postBrowseContinuation(
    continuation: String,
    cookie: String?,
    visitorData: String?,
    dataSyncId: String?
): JsonElement = withContext(Dispatchers.IO) {
    val body = buildBrowseBody(
        browseId = "",
        visitorData = visitorData,
        dataSyncId = dataSyncId,
        clientName = WEB_REMIX_CLIENT_NAME,
        clientVersion = WEB_REMIX_CLIENT_VERSION,
        clientId = WEB_REMIX_CLIENT_ID,
        continuation = continuation
    )
    httpClient.post("${YTM_API_BASE}browse") {
        contentType(ContentType.Application.Json)
        parameter("prettyPrint", false)
        headers {
            append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
            append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
            append("X-Origin", YTM_ORIGIN)
            append("Referer", YTM_REFERER)
            append("Origin", YTM_ORIGIN)
            append(HttpHeaders.UserAgent, USER_AGENT)
            if (!cookie.isNullOrBlank()) {
                append("Cookie", cookie)
                buildSapisidHash(cookie)?.let { append("Authorization", it) }
            }
            visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
        }
        setBody(body)
    }.body<JsonElement>()
}


suspend fun postNext(body: JsonObject, visitorData: String?): JsonElement =
    httpClient.post("${YTM_API_BASE}next") {
        contentType(ContentType.Application.Json)
        parameter("prettyPrint", false)
        headers {
            append("X-YouTube-Client-Name",    WEB_REMIX_CLIENT_ID)
            append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
            append("X-Origin", YTM_ORIGIN)
            append("Origin",   YTM_ORIGIN)
            visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            append("Accept-Language", getAcceptLanguageHeader())
            append(HttpHeaders.UserAgent, USER_AGENT)
        }
        setBody(body)
    }.body<JsonElement>()


}

internal object InnerTubeJson {
fun collectRenderersByName(root: JsonElement?, rendererName: String, depth: Int = 0): List<JsonObject> {
    if (depth > 22 || root == null) return emptyList()
    val found = mutableListOf<JsonObject>()
    when (root) {
        is JsonObject -> {
            root[rendererName]?.jsonObject?.let { found.add(it) }
            for ((_, value) in root) {
                if (value is JsonObject && value.containsKey(rendererName)) continue
                found.addAll(collectRenderersByName(value, rendererName, depth + 1))
            }
        }
        is JsonArray -> {
            for (item in root) found.addAll(collectRenderersByName(item, rendererName, depth + 1))
        }
        else -> {}
    }
    return found
}


fun findFirstRenderer(root: JsonElement?, rendererName: String, depth: Int = 0): JsonObject? {
    if (depth > 22 || root == null) return null
    when (root) {
        is JsonObject -> {
            if (root.containsKey(rendererName)) return root[rendererName]?.jsonObject
            for ((_, value) in root) {
                findFirstRenderer(value, rendererName, depth + 1)?.let { return it }
            }
        }
        is JsonArray -> {
            for (item in root) {
                findFirstRenderer(item, rendererName, depth + 1)?.let { return it }
            }
        }
        else -> {}
    }
    return null
}


fun extractRunsOrSimpleText(obj: JsonObject?): String? {
    if (obj == null) return null
    val runs = obj["runs"]?.jsonArray
    if (runs != null && runs.isNotEmpty()) {
        val joined = runs.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
        if (joined.isNotBlank()) return joined.trim()
    }
    return obj["simpleText"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
}


fun extractNextContinuationDataToken(continuations: JsonArray?): String? {
    if (continuations == null) return null
    for (entry in continuations) {
        val obj = entry.jsonObject
        val tok = obj["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
            ?: obj["reloadContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
        if (!tok.isNullOrBlank()) return tok
    }
    return null
}

fun extractContinuationItemToken(obj: JsonObject): String? {
    val cir = obj["continuationItemRenderer"]?.jsonObject ?: return null
    return cir["continuationEndpoint"]?.jsonObject
        ?.get("continuationCommand")?.jsonObject
        ?.get("token")?.jsonPrimitive?.contentOrNull
        ?.takeIf { it.isNotBlank() }
}


fun findVideoId(obj: JsonObject): String? {
    val watchEndpoint = obj["navigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject
        ?: obj["overlay"]?.jsonObject
            ?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("musicPlayButtonRenderer")?.jsonObject
            ?.get("playNavigationEndpoint")?.jsonObject
            ?.get("watchEndpoint")?.jsonObject
        ?: obj["thumbnailOverlay"]?.jsonObject
            ?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("musicPlayButtonRenderer")?.jsonObject
            ?.get("playNavigationEndpoint")?.jsonObject
            ?.get("watchEndpoint")?.jsonObject
        ?: obj["playNavigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject
        ?: obj["navigationEndpoint"]?.jsonObject?.get("watchPlaylistEndpoint")?.jsonObject

    val videoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    val candidate = watchEndpoint?.get("videoId")?.jsonPrimitive?.content
        ?: obj["onTap"]?.jsonObject?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.content
        ?: obj["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
        ?: obj["flexColumns"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("navigationEndpoint")?.jsonObject?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.content
    return candidate?.takeIf { videoIdRegex.matches(it) }
}



fun parseDuration(text: String): Int {
    val parts = text.split(":").map { it.trim().toIntOrNull() ?: 0 }
    return when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> 0
    }
}


fun findFirstContinuationToken(element: JsonElement?, depth: Int): String? {
    if (depth > 25) return null
    when (element) {
        is JsonObject -> {
            if (element.containsKey("continuationItemRenderer")) {
                val cir = element["continuationItemRenderer"]?.jsonObject
                val token = cir?.get("continuationEndpoint")?.jsonObject
                    ?.get("continuationCommand")?.jsonObject?.get("token")?.jsonPrimitive?.content
                    ?: cir?.get("button")?.jsonObject?.get("buttonRenderer")?.jsonObject
                        ?.get("command")?.jsonObject?.get("continuationCommand")?.jsonObject
                        ?.get("token")?.jsonPrimitive?.content
                if (!token.isNullOrBlank()) return token
            }
            for ((_, value) in element) {
                findFirstContinuationToken(value, depth + 1)?.let { return it }
            }
        }
        is JsonArray -> {
            for (item in element) {
                findFirstContinuationToken(item, depth + 1)?.let { return it }
            }
        }
        else -> {}
    }
    return null
}

}

internal const val CHANNEL_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
internal const val CHANNEL_SHORTS_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA%3D%3D"
internal const val CHANNEL_LIVE_PARAMS = "EgdzdHJlYW1z8gYECgJ6AA%3D%3D"

internal val typedVideoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
internal val typedYearRegex = Regex("^\\d{4}$")
internal val typedTrackCountRegex = Regex("(\\d[\\d\\s.,]*)\\s*(canci|songs?|tracks?|temas?|t[ií]tulos?|videos?|chansons?|titres?|brani|tracce|musik)", RegexOption.IGNORE_CASE)
internal val typedLabelRegex = Regex("^(álbum|album|single|sencillo|ep|lp|compilation|recopilatorio|playlist|lista de reproducci[oó]n|artista|artist)$", RegexOption.IGNORE_CASE)
