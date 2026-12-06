package com.example.tsuki.network.video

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

internal object VideoNetworkClient {
    const val YT_API_BASE = "https://www.youtube.com/youtubei/v1/"
    const val YT_ORIGIN = "https://www.youtube.com"
    const val YT_REFERER = "https://www.youtube.com/"
    const val WEB_CLIENT_NAME = "WEB"
    const val WEB_CLIENT_VERSION = "2.20260710.06.00"
    const val WEB_CLIENT_ID = "1"
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    val jsonParser = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    val httpClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(jsonParser)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 35_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 25_000
            }
            engine {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(25, TimeUnit.SECONDS)
                    protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
                    retryOnConnectionFailure(true)
                }
            }
        }
    }

    fun getClientHl(): String = Locale.getDefault().toLanguageTag()
    fun getClientGl(): String = Locale.getDefault().country.ifBlank { "ES" }
    fun getAcceptLanguage(): String {
        val tag = getClientHl()
        return "$tag,${tag.substringBefore('-')};q=0.9,en;q=0.8"
    }

    fun buildClientContext(visitorData: String? = null, dataSyncId: String? = null): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", WEB_CLIENT_NAME)
            put("clientVersion", WEB_CLIENT_VERSION)
            put("hl", getClientHl())
            put("gl", getClientGl())
            if (!visitorData.isNullOrBlank()) {
                put("visitorData", visitorData)
            }
        }
        val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
        if (cleanSyncId != null) {
            putJsonObject("user") {
                put("onBehalfOfUser", cleanSyncId)
                put("lockedSafetyMode", false)
            }
        }
    }

    fun buildSapisidHash(cookie: String, origin: String = YT_ORIGIN): String? {
        val cookieMap = cookie.split(";").associate { part ->
            val idx = part.indexOf("=")
            if (idx < 0) part.trim() to "" else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
        }
        val sapisid = cookieMap["SAPISID"] ?: cookieMap["__Secure-3PAPISID"] ?: return null
        val timeSec = System.currentTimeMillis() / 1000
        val payload = "$timeSec $sapisid $origin"
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timeSec}_$sha1"
    }

    suspend fun postInnerTube(
        endpoint: String,
        body: JsonObject,
        cookie: String? = null,
        visitorData: String? = null
    ): JsonElement = withContext(Dispatchers.IO) {
        val url = if (endpoint.startsWith("http")) endpoint else "$YT_API_BASE$endpoint"
        val sapisidAuth = cookie?.takeIf { it.isNotBlank() }?.let { buildSapisidHash(it, YT_ORIGIN) }

        val response = httpClient.post(url) {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                append("X-Origin", YT_ORIGIN)
                append("Origin", YT_ORIGIN)
                append("Referer", YT_REFERER)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Accept-Language", getAcceptLanguage())
                if (!cookie.isNullOrBlank()) {
                    append("Cookie", cookie)
                    if (sapisidAuth != null) {
                        append("Authorization", sapisidAuth)
                    }
                }
                visitorData?.takeIf { it.isNotBlank() }?.let {
                    append("X-Goog-Visitor-Id", it)
                }
            }
            setBody(body)
        }
        response.body<JsonElement>()
    }

    suspend fun fetchRawText(url: String): String = withContext(Dispatchers.IO) {
        val response = httpClient.get(url) {
            headers {
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Referer", YT_REFERER)
            }
        }
        if (!response.status.isSuccess()) {
            throw java.io.IOException("HTTP ${response.status.value} fetching text from $url")
        }
        response.bodyAsText()
    }
}

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject
internal fun JsonElement?.asArray(): JsonArray? = this as? JsonArray
internal fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.contentOrNull

internal fun JsonElement?.extractText(): String? {
    if (this == null) return null
    if (this is JsonPrimitive) return this.content.takeIf { it.isNotBlank() }
    val obj = this as? JsonObject ?: return null
    obj["simpleText"]?.let { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }?.let { return it }
    obj["content"]?.let { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }?.let { return it }
    obj["text"]?.let { it.extractText() }?.takeIf { it.isNotBlank() }?.let { return it }
    val runs = obj["runs"] as? JsonArray
    if (runs != null && runs.isNotEmpty()) {
        val combined = runs.mapNotNull { it.extractText() }.joinToString("")
        if (combined.isNotBlank()) return combined
    }
    return null
}

internal fun JsonElement?.extractBestThumbnail(): String? {
    val obj = this as? JsonObject ?: return null
    val list = (obj["thumbnails"] as? JsonArray) ?: (obj["sources"] as? JsonArray)
    if (list != null && list.isNotEmpty()) {
        val lastUrl = ((list.lastOrNull() as? JsonObject)?.get("url") as? JsonPrimitive)?.content
        if (!lastUrl.isNullOrBlank()) {
            return if (lastUrl.startsWith("//")) "https:$lastUrl" else lastUrl
        }
    }
    val singleUrl = (obj["url"] as? JsonPrimitive)?.content
    if (!singleUrl.isNullOrBlank()) {
        return if (singleUrl.startsWith("//")) "https:$singleUrl" else singleUrl
    }
    return null
}

internal fun parseTimestampToSeconds(text: String?): Int? {
    if (text.isNullOrBlank()) return null
    val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        1 -> parts[0]
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> null
    }
}
