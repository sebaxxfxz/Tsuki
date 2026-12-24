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

internal class SearchInnerTubeClient(
    private val http: InnerTubeHttp
) {
suspend fun searchMusic(
    query: String,
    filter: MusicSearchFilter = MusicSearchFilter.SONGS,
    visitorData: String? = null,
    cookie: String? = null
): List<MediaTrack> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    val resp = searchMusicRaw(query, filter, visitorData, cookie) ?: return@withContext emptyList()
    MusicSearchParser.parseMusicSearchResults(resp)
}

suspend fun searchMusicTyped(
    query: String,
    visitorData: String? = null,
    cookie: String? = null,
    throwOnAllFailed: Boolean = false
): MusicTypedSearchResult = coroutineScope {
    val normalized = SearchResultPolicy.normalizeQuery(query)
    if (normalized.isBlank()) return@coroutineScope MusicTypedSearchResult()
    val outcome = withTimeoutOrNull(8_000L) {
        val coreFilters = listOf(
            MusicSearchFilter.SONGS,
            MusicSearchFilter.ALBUMS,
            MusicSearchFilter.ARTISTS,
            MusicSearchFilter.PLAYLISTS
        )
        val deferred = coreFilters.map { filter ->
            async {
                try {
                    val parsed = withTimeoutOrNull(4_500L) {
                        val resp = searchMusicRaw(normalized, filter, visitorData, cookie)
                            ?: return@withTimeoutOrNull null
                        MusicSearchParser.parseTypedSearchResults(resp)
                    }
                    if (parsed != null) Triple(filter, true, parsed)
                    else Triple(filter, false, emptyList())
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Triple(filter, false, emptyList())
                }
            }
        }
        deferred.awaitAll()
    }
    if (throwOnAllFailed && (outcome == null || outcome.none { it.second })) {
        throw java.io.IOException("Music search failed")
    }
    SearchResultPolicy.mergeTypedResults(outcome.orEmpty().map { it.first to it.third })
}

suspend fun searchCommunityPlaylists(
    query: String,
    visitorData: String? = null,
    cookie: String? = null
): List<TSukiPlaylist> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    val communityParams = "EgeKAQQoAEABagoQAxAEEAkQChAFEBEQEBAV"
    val firstResp = withTimeoutOrNull(8_000L) {
        searchMusicRawWithParams(query, communityParams, visitorData, cookie)
    }
    val firstList = firstResp?.let { extractPlaylistsFromSearchResponse(it) }.orEmpty()
    if (firstList.isNotEmpty()) return@withContext firstList
    val fallbackResp = withTimeoutOrNull(8_000L) {
        searchMusicRawWithParams(query, MusicSearchFilter.PLAYLISTS.params, visitorData, cookie)
    }
    fallbackResp?.let { extractPlaylistsFromSearchResponse(it) }.orEmpty()
}

suspend fun searchArtists(
    query: String,
    visitorData: String? = null,
    cookie: String? = null
): List<MusicArtistItem> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    val resp = withTimeoutOrNull(5_000L) {
        searchMusicRaw(query, MusicSearchFilter.ARTISTS, visitorData, cookie)
    } ?: return@withContext emptyList()
    MusicSearchParser.parseTypedSearchResults(resp)
        .filterIsInstance<MusicSearchResult.Artist>()
        .map { it.item }
        .filter { it.browseId.isNotBlank() && it.name.isNotBlank() }
}

suspend fun searchAlbums(
    query: String,
    visitorData: String? = null,
    cookie: String? = null
): List<MusicAlbumItem> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    val resp = withTimeoutOrNull(5_000L) {
        searchMusicRaw(query, MusicSearchFilter.ALBUMS, visitorData, cookie)
    } ?: return@withContext emptyList()
    MusicSearchParser.parseTypedSearchResults(resp)
        .filterIsInstance<MusicSearchResult.Album>()
        .map { it.item }
        .filter { it.browseId.isNotBlank() && it.title.isNotBlank() }
}

fun extractPlaylistsFromSearchResponse(root: JsonElement): List<TSukiPlaylist> {
    val out = mutableListOf<TSukiPlaylist>()
    try {
        val tabs = root.jsonObject["contents"]?.jsonObject
            ?.get("tabbedSearchResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray
            ?: root.jsonObject["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
            ?: JsonArray(emptyList())
        val tabRenderer = tabs.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject
        val sectionList = tabRenderer?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject
        val contents = sectionList?.get("contents")?.jsonArray ?: JsonArray(emptyList())
        for (section in contents) {
            val shelf = section.jsonObject["musicShelfRenderer"]?.jsonObject
                ?: section.jsonObject["musicCardShelfRenderer"]?.jsonObject
                ?: continue
            val items = shelf["contents"]?.jsonArray ?: continue
            for (item in items) {
                val renderer = item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                    ?: item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                    ?: continue
                MusicSearchParser.extractPlaylistFromRenderer(renderer)?.let { out.add(it) }
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
    }
    return out.distinctBy { it.id }
}

suspend fun searchVideosWeb(
    query: String,
    params: String? = null,
    continuation: String? = null,
    visitorData: String? = null,
    cookie: String? = null,
    dataSyncId: String? = null
): VideoSearchPage = withContext(Dispatchers.IO) {
    if (continuation.isNullOrBlank() && query.isBlank()) {
        return@withContext VideoSearchPage(emptyList(), null)
    }
    val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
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
            if (cleanSyncId != null) {
                putJsonObject("user") {
                    put("onBehalfOfUser", cleanSyncId)
                    put("lockedSafetyMode", false)
                }
            }
        }
        if (!continuation.isNullOrBlank()) {
            put("continuation", continuation)
        } else {
            put("query", query)
            if (!params.isNullOrBlank()) put("params", params)
        }
    }
    val root = withTimeout(10_000L) {
        http.withRetry(maxAttempts = 2, initialDelay = 300L) {
            http.httpClient.post("${YT_API_BASE}search") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Origin", YT_ORIGIN)
                    append(HttpHeaders.Referrer, YT_REFERER)
                    append("Accept-Language", http.getAcceptLanguageHeader())
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                    if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                    if (sapisidHash != null) append("Authorization", sapisidHash)
                }
                setBody(body)
            }.body<JsonElement>()
        }
    }
    VideoSearchParser.parseVideoSearchPage(root)
}

suspend fun searchMusicPage(
    query: String,
    filter: MusicSearchFilter,
    continuation: String? = null,
    visitorData: String? = null,
    cookie: String? = null
): MusicSearchPage = withContext(Dispatchers.IO) {
    if (continuation.isNullOrBlank() && query.isBlank()) {
        return@withContext MusicSearchPage(filter = filter)
    }
    val root = requestMusicSearch(query, filter.params, continuation, visitorData, cookie)
    MusicSearchParser.parseMusicSearchPage(root, filter)
}

suspend fun searchMusicGlobal(
    query: String,
    visitorData: String? = null,
    cookie: String? = null
): MusicSearchPage = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext MusicSearchPage(filter = MusicSearchFilter.SONGS, isGlobal = true)
    MusicSearchParser.parseMusicGlobalSearchPage(requestMusicSearch(query, null, null, visitorData, cookie))
}

private suspend fun requestMusicSearch(
    query: String,
    params: String?,
    continuation: String?,
    visitorData: String?,
    cookie: String?
): JsonElement {
    val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { http.buildSapisidHash(it) }
    val body = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", WEB_REMIX_CLIENT_NAME)
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", http.getClientHl())
                put("gl", http.getClientGl())
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
            }
            putJsonObject("user") {
                put("lockedSafetyMode", false)
            }
        }
        if (!continuation.isNullOrBlank()) {
            put("continuation", continuation)
        } else {
            put("query", query)
            if (params != null) put("params", params)
        }
    }
    return withTimeout(8_000L) {
        http.withRetry(maxAttempts = 2, initialDelay = 300L) {
            http.httpClient.post("${YTM_API_BASE}search") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                    append("X-Origin", YTM_ORIGIN)
                    append("Origin", YTM_ORIGIN)
                    append(HttpHeaders.Referrer, YTM_REFERER)
                    append("Accept-Language", http.getAcceptLanguageHeader())
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                    if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                    if (sapisidHash != null) append("Authorization", sapisidHash)
                }
                setBody(body)
            }.body<JsonElement>()
        }
    }
}

suspend fun fetchMusicSearchSuggestionsRaw(query: String): JsonElement? = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext null
    val body = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", WEB_REMIX_CLIENT_NAME)
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", http.getClientHl())
                put("gl", http.getClientGl())
            }
        }
        put("input", query)
    }
    try {
        withTimeoutOrNull(3_500L) {
            http.httpClient.post("${YTM_API_BASE}music/get_search_suggestions") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                    append("X-Origin", YTM_ORIGIN)
                    append("Origin", YTM_ORIGIN)
                    append(HttpHeaders.Referrer, YTM_REFERER)
                    append("Accept-Language", http.getAcceptLanguageHeader())
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
                setBody(body)
            }.body<JsonElement>()
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

suspend fun fetchGoogleSuggestRaw(query: String, hl: String = http.getClientHl()): String? = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext null
    try {
        withTimeoutOrNull(3_500L) {
            val response = http.httpClient.get("https://suggestqueries.google.com/complete/search") {
                parameter("client", "firefox")
                parameter("ds", "yt")
                parameter("hl", hl)
                parameter("q", query)
                headers {
                    append(HttpHeaders.UserAgent, USER_AGENT)
                }
            }
            if (response.status.isSuccess()) response.bodyAsText() else null
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

suspend fun searchMusicRaw(
    query: String,
    filter: MusicSearchFilter,
    visitorData: String?,
    cookie: String?
): JsonElement? = searchMusicRawWithParams(query, filter.params, visitorData, cookie)

suspend fun searchMusicRawWithParams(
    query: String,
    params: String,
    visitorData: String?,
    cookie: String?
): JsonElement? = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext null
    val sapisidHash = cookie?.let { http.buildSapisidHash(it) }

    val body = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", WEB_REMIX_CLIENT_NAME)
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", http.getClientHl())
                put("gl", http.getClientGl())
                if (visitorData != null) put("visitorData", visitorData)
            }
            putJsonObject("user") {
                put("lockedSafetyMode", false)
            }
        }
        put("query", query)
        put("params", params)
    }

    try {
        http.withRetry {
            http.httpClient.post("${YTM_API_BASE}search") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                    append("X-Origin", YTM_ORIGIN)
                    append("Origin", YTM_ORIGIN)
                    append(HttpHeaders.Referrer, YTM_REFERER)
                    append("Accept-Language", http.getAcceptLanguageHeader())
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (visitorData != null) append("X-Goog-Visitor-Id", visitorData)
                    if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                    if (sapisidHash != null) append("Authorization", sapisidHash)
                }
                setBody(body)
            }.body<JsonElement>()
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "searchMusic failed for '$query': ${e.message}")
        null
    }
}

suspend fun fetchMoodsAndGenres(
    visitorData: String? = null,
    cookie: String? = null
): List<MusicMoodGenreItem> = withContext(Dispatchers.IO) {
    val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { http.buildSapisidHash(it) }
    val body = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", WEB_REMIX_CLIENT_NAME)
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", http.getClientHl())
                put("gl", http.getClientGl())
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
            }
        }
        put("browseId", "FEmusic_moods_and_genres")
    }
    try {
        val root = withTimeoutOrNull(6_000L) {
            http.httpClient.post("${YTM_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                    append("X-Origin", YTM_ORIGIN)
                    append("Origin", YTM_ORIGIN)
                    append(HttpHeaders.Referrer, YTM_REFERER)
                    append("Accept-Language", http.getAcceptLanguageHeader())
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                    if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                    if (sapisidHash != null) append("Authorization", sapisidHash)
                }
                setBody(body)
            }.body<JsonElement>()
        } ?: return@withContext emptyList()
        MusicSearchParser.parseMoodsAndGenres(root)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        emptyList()
    }
}

suspend fun fetchMoodCategoryArtwork(
    params: String,
    visitorData: String? = null,
    cookie: String? = null
): String? = withContext(Dispatchers.IO) {
    if (params.isBlank()) return@withContext null
    val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { http.buildSapisidHash(it) }
    val body = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", WEB_REMIX_CLIENT_NAME)
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", http.getClientHl())
                put("gl", http.getClientGl())
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
            }
        }
        put("browseId", "FEmusic_moods_and_genres_category")
        put("params", params)
    }
    try {
        val root = withTimeoutOrNull(4_500L) {
            http.httpClient.post("${YTM_API_BASE}browse") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                    append("X-Origin", YTM_ORIGIN)
                    append("Origin", YTM_ORIGIN)
                    append(HttpHeaders.Referrer, YTM_REFERER)
                    append("Accept-Language", http.getAcceptLanguageHeader())
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                    if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                    if (sapisidHash != null) append("Authorization", sapisidHash)
                }
                setBody(body)
            }.body<JsonElement>()
        } ?: return@withContext null
        MusicSearchParser.parseFirstCategoryArtwork(root)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}
}
