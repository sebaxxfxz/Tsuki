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
import kotlinx.coroutines.sync.withLock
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

internal class BrowseInnerTubeClient(
    private val http: InnerTubeHttp
) {
    private val albumMemoryCache = java.util.concurrent.ConcurrentHashMap<String, AlbumDetail>()
    val artistCache = ArtistCache()
    private val artistLoader = ArtistLoader(
        fetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(
                browseId: String,
                visitorData: String?,
                cookie: String?
            ): ArtistBrowseOutcome {
                val response = try {
                    withTimeout(10_000L) {
                        http.postAuthorizedBrowse(browseId, cookie, visitorData, null)
                    }
                } catch (_: TimeoutCancellationException) {
                    return ArtistBrowseOutcome.NetworkError
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(INNERTUBE_TAG, "fetchArtistBrowse failed: ${e.message}", e)
                    return ArtistBrowseOutcome.NetworkError
                }
                val parsed = AlbumArtistParser.parseArtistBrowse(response, browseId)
                    ?: return ArtistBrowseOutcome.ParseError
                return ArtistBrowseOutcome.Success(parsed)
            }

            override suspend fun fetchTopSongsPlaylist(
                playlistId: String,
                visitorData: String?,
                cookie: String?
            ): List<MediaTrack> {
                return try {
                    withTimeout(10_000L) {
                        fetchPlaylistTracks(
                            playlistId = playlistId,
                            cookie = cookie ?: "",
                            visitorData = visitorData,
                            maxTracks = ArtistLoader.MAX_TOP_SONGS
                        ).take(ArtistLoader.MAX_TOP_SONGS)
                    }
                } catch (_: TimeoutCancellationException) {
                    emptyList()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(INNERTUBE_TAG, "fetchTopSongsPlaylist failed: ${e.message}", e)
                    emptyList()
                }
            }
        },
        cache = artistCache
    )

    fun clearArtistCache() {
        artistCache.clear()
    }

    fun invalidateArtistCache(browseId: String) {
        artistCache.invalidate(browseId)
    }

suspend fun fetchGuestHomeFeed(visitorData: String? = null): TSukiHomeFeed =
    withContext(Dispatchers.IO) {
        try {
            http.withRetry {
                val body = http.buildBrowseBody(
                    browseId      = "FEwhat_to_watch",
                    visitorData   = visitorData,
                    dataSyncId    = null,
                    clientName    = WEB_CLIENT_NAME,
                    clientVersion = WEB_CLIENT_VERSION,
                    clientId      = WEB_CLIENT_ID
                )
                val response = http.httpClient.post("${YT_API_BASE}browse") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name",    WEB_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                        append("X-Origin",  YT_ORIGIN)
                        append("Referer",   YT_REFERER)
                        append("Origin",    YT_ORIGIN)
                        visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                        append(HttpHeaders.UserAgent, USER_AGENT)
                    }
                    setBody(body)
                }.body<JsonElement>()

                BrowseFeedParser.parseYouTubeHomeFeed(response)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e(INNERTUBE_TAG, "fetchGuestHomeFeed failed: ${e.message}", e)
            TSukiHomeFeed(emptyList())
        }
    }

suspend fun fetchMusicExploreFeed(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null,
    kind: String = "explore"
): List<TSukiFeedSection> = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext emptyList()
    try {
        http.withRetry {
            val response = http.postAuthorizedBrowse("FEmusic_explore", cookie, visitorData, dataSyncId)
            BrowseFeedParser.parseMusicHomeFeed(response).sections
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.e(INNERTUBE_TAG, "fetchMusicExploreFeed failed: ${e.message}", e)
        emptyList()
    }
}


suspend fun fetchAccountInfo(
    cookie: String,
    visitorData: String? = null
): YouTubeAccountInfo? = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext null
    val sapisidHash = http.buildSapisidHash(cookie) ?: return@withContext null

    val body = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", WEB_REMIX_CLIENT_NAME)
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", http.getClientHl())
                put("gl", http.getClientGl())
                if (visitorData != null) put("visitorData", visitorData)
            }
        }
    }

    try {
        val resp = http.withRetry {
            http.httpClient.post("${YTM_API_BASE}account/account_menu") {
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
                    append("Cookie", cookie)
                    append("Authorization", sapisidHash)
                }
                setBody(body)
            }.body<JsonElement>()
        }
        val actions = resp.jsonObject["actions"]?.jsonArray
        val popup = actions?.firstOrNull()?.jsonObject
            ?.get("openPopupAction")?.jsonObject
            ?.get("popup")?.jsonObject
            ?.get("multiPageMenuRenderer")?.jsonObject
        val header = popup?.get("header")?.jsonObject?.get("activeAccountHeaderRenderer")?.jsonObject
            ?: return@withContext null
        val name = header["accountName"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: header["accountName"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
            ?: return@withContext null
        val email = header["email"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: header["email"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
        val handle = header["channelHandle"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: header["channelHandle"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
        val rawAvatar = header["accountPhoto"]?.jsonObject?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
        val avatar = when {
            rawAvatar.isNullOrBlank() -> null
            rawAvatar.startsWith("//") -> "https:$rawAvatar"
            else -> rawAvatar
        }

        YouTubeAccountInfo(
            name = name,
            email = email,
            channelHandle = handle,
            avatarUrl = avatar
        )
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "fetchAccountInfo error: ${e.message}")
        null
    }
}

suspend fun fetchPersonalizedHomeFeed(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): TSukiHomeFeed = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext TSukiHomeFeed(emptyList())
    val allSections = mutableListOf<TSukiFeedSection>()

    try {
        val likedTracks = fetchLikedMusicTracks(cookie, visitorData, dataSyncId)
        if (likedTracks.isNotEmpty()) {
            allSections.add(TSukiFeedSection("Tus Canciones que te Gustan", likedTracks))
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "Liked songs fetch error: ${e.message}")
    }

    try {
        val sapisidHash = http.buildSapisidHash(cookie)

        val libBody = http.buildBrowseBody(
            browseId = "FEmusic_library_landing",
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            clientName = WEB_REMIX_CLIENT_NAME,
            clientVersion = WEB_REMIX_CLIENT_VERSION,
            clientId = WEB_REMIX_CLIENT_ID
        )
        val libResp = http.httpClient.post("${YTM_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                if (sapisidHash != null) append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(libBody)
        }.body<JsonElement>()
        val libFeed = BrowseFeedParser.parseMusicHomeFeed(libResp)
        allSections.addAll(libFeed.sections)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "Library landing fetch error: ${e.message}")
    }

    try {
        val sapisidHash = http.buildSapisidHash(cookie)

        val body = http.buildBrowseBody(
            browseId = "FEmusic_home",
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            clientName = WEB_REMIX_CLIENT_NAME,
            clientVersion = WEB_REMIX_CLIENT_VERSION,
            clientId = WEB_REMIX_CLIENT_ID
        )
        val response = http.httpClient.post("${YTM_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                if (sapisidHash != null) append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }.body<JsonElement>()
        val homeFeed = BrowseFeedParser.parseMusicHomeFeed(response)
        allSections.addAll(homeFeed.sections)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
        } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchPersonalizedHomeFeed failed: ${e.message}", e)
    }

    TSukiHomeFeed(allSections.distinctBy { it.title })
}

suspend fun fetchLikedMusicTracks(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): List<MediaTrack> = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext emptyList()
    try {
        val viaPlaylist = fetchPlaylistTracks("LM", cookie, visitorData, dataSyncId)
        if (viaPlaylist.isNotEmpty()) return@withContext viaPlaylist
    } catch (_: Exception) {}
    var bestVia: List<MediaTrack> = emptyList()
    try {
        val userPls = try { fetchUserPlaylists(cookie, visitorData, dataSyncId) } catch (_: Exception) { emptyList() }
        val syncPl = userPls.firstOrNull { it.title.contains("ME GUSTA", ignoreCase = true) || it.title.contains("SINCRONIZADOS", ignoreCase = true) }
        if (syncPl != null) {
            try {
                val syncTracks = fetchPlaylistTracks(syncPl.id, cookie, visitorData, dataSyncId)
                if (syncTracks.size > bestVia.size) bestVia = syncTracks
            } catch (_: Exception) {}
        }
    } catch (_: Exception) {}
    if (cookie.isBlank()) return@withContext emptyList()
    val sapisidHash = http.buildSapisidHash(cookie)
    val allTracks = mutableListOf<MediaTrack>()
    val seen = mutableSetOf<String>()
    var continuation: String? = null
    var isFirst = true
    var pages = 0
    try {
        while (pages < 8) {
            val response = if (isFirst) {
                isFirst = false
                val body = http.buildBrowseBody(
                    browseId = "FEmusic_liked_videos",
                    visitorData = visitorData,
                    dataSyncId = dataSyncId,
                    clientName = WEB_REMIX_CLIENT_NAME,
                    clientVersion = WEB_REMIX_CLIENT_VERSION,
                    clientId = WEB_REMIX_CLIENT_ID
                )
                http.httpClient.post("${YTM_API_BASE}browse") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Referer", YTM_REFERER)
                        append("Origin", YTM_ORIGIN)
                        append(HttpHeaders.UserAgent, USER_AGENT)
                        append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                        visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                    }
                    setBody(body)
                }.body<JsonElement>()
            } else {
                if (continuation.isNullOrBlank()) break
                http.postBrowseContinuation(continuation, cookie, visitorData, dataSyncId)
            }
            val feed = if (response.jsonObject.containsKey("continuationContents")) {
                BrowseFeedParser.parseLikedContinuationFeed(response)
            } else {
                BrowseFeedParser.parseMusicHomeFeed(response)
            }
            val tracks = feed.sections.flatMap { it.tracks }
            var added = 0
            for (t in tracks) if (seen.add(t.id)) { allTracks.add(t); added++ }
            if (tracks.isEmpty()) {
                val fallback = AlbumArtistParser.parsePlaylistTracks(response)
                for (t in fallback) if (seen.add(t.id)) { allTracks.add(t); added++ }
            }
            continuation = BrowseFeedParser.extractLikedContinuation(response)
            if (continuation.isNullOrBlank()) {
                continuation = AlbumArtistParser.extractPlaylistContinuation(response)
                if (continuation.isNullOrBlank()) {
                    continuation = BrowseFeedParser.parseLikedContinuationTokenFallback(response)
                }
            }
            if (added == 0 && pages > 0) break
            if (continuation.isNullOrBlank()) break
            pages++
        }
        val viaResult = allTracks.distinctBy { it.id }
        val best = if (bestVia.size > viaResult.size) bestVia else viaResult
        Log.d(INNERTUBE_TAG, "fetchLikedMusicTracks result=${best.size} via=${bestVia.size} pages=${pages + 1}")
        best
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(INNERTUBE_TAG, "fetchLikedMusicTracks failed: ${e.message}", e)
        val viaResult = allTracks.distinctBy { it.id }
        if (bestVia.size > viaResult.size) bestVia else viaResult
    }
}


suspend fun fetchMusicPersonalizedFeed(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null,
    params: String? = null
): MusicPersonalizedFeed = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext MusicPersonalizedFeed()
    try {
        val sapisidHash = http.buildSapisidHash(cookie)
        val body = http.buildBrowseBody(
            browseId = "FEmusic_home",
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            clientName = WEB_REMIX_CLIENT_NAME,
            clientVersion = WEB_REMIX_CLIENT_VERSION,
            clientId = WEB_REMIX_CLIENT_ID,
            params = params
        )
        val response = http.httpClient.post("${YTM_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                if (sapisidHash != null) append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }.body<JsonElement>()
        BrowseFeedParser.parseMusicPersonalizedFeed(response)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchMusicPersonalizedFeed failed: ${e.message}", e)
        MusicPersonalizedFeed()
    }
}

suspend fun fetchMusicHomeContinuation(
    continuation: String,
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): MusicPersonalizedFeed = withContext(Dispatchers.IO) {
    if (cookie.isBlank() || continuation.isBlank()) return@withContext MusicPersonalizedFeed()
    try {
        val sapisidHash = http.buildSapisidHash(cookie)
        val body = http.buildBrowseBody(
            browseId = "FEmusic_home",
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            clientName = WEB_REMIX_CLIENT_NAME,
            clientVersion = WEB_REMIX_CLIENT_VERSION,
            clientId = WEB_REMIX_CLIENT_ID,
            continuation = continuation
        )
        val response = http.httpClient.post("${YTM_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                if (sapisidHash != null) append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }.body<JsonElement>()
        BrowseFeedParser.parseMusicContinuationFeed(response)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchMusicHomeContinuation failed: ${e.message}", e)
        MusicPersonalizedFeed()
    }
}

suspend fun fetchUserPlaylists(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): List<TSukiPlaylist> = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext emptyList()
    try {
        val all = mutableListOf<TSukiPlaylist>()
        val seen = mutableSetOf<String>()
        var response = http.postAuthorizedBrowse("FEmusic_liked_playlists", cookie, visitorData, dataSyncId)
        var playlists = BrowseFeedParser.parseUserPlaylists(response)
        for (p in playlists) if (seen.add(p.id)) all.add(p)
        var continuation = BrowseFeedParser.extractPlaylistsContinuation(response)
        var pages = 0
        while (!continuation.isNullOrBlank() && pages < 6) {
            pages++
            try {
                response = http.postBrowseContinuation(continuation, cookie, visitorData, dataSyncId)
                playlists = BrowseFeedParser.parseUserPlaylists(response)
                if (playlists.isEmpty()) {
                    val alt = BrowseFeedParser.parseUserPlaylistsFromContinuation(response)
                    for (p in alt) if (seen.add(p.id)) all.add(p)
                    continuation = BrowseFeedParser.extractPlaylistsContinuation(response) ?: AlbumArtistParser.extractPlaylistContinuation(response)
                } else {
                    var added = 0
                    for (p in playlists) if (seen.add(p.id)) { all.add(p); added++ }
                    if (added == 0) break
                    continuation = BrowseFeedParser.extractPlaylistsContinuation(response)
                }
                if (continuation.isNullOrBlank()) break
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                Log.w(INNERTUBE_TAG, "fetchUserPlaylists continuation failed: ${e.message}")
                break
            }
        }
        Log.d(INNERTUBE_TAG, "fetchUserPlaylists result=${all.size} pages=${pages + 1}")
        all
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchUserPlaylists failed: ${e.message}", e)
        emptyList()
    }
}


suspend fun fetchMusicHistory(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): List<MediaTrack> = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext emptyList()
    try {
        val response = http.postAuthorizedBrowse("FEmusic_history", cookie, visitorData, dataSyncId)
        BrowseFeedParser.parseMusicHomeFeed(response).sections
            .flatMap { it.tracks }
            .distinctBy { it.id }
            .take(30)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
        } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchMusicHistory failed: ${e.message}", e)
        emptyList()
    }
}

suspend fun fetchPlaylistTracks(
    playlistId: String,
    cookie: String = "",
    visitorData: String? = null,
    dataSyncId: String? = null,
    maxTracks: Int = Int.MAX_VALUE
): List<MediaTrack> = withContext(Dispatchers.IO) {
    if (playlistId.isBlank()) return@withContext emptyList()
    val cacheKey = if (playlistId == "LM") "$cookie|${dataSyncId.orEmpty()}|$maxTracks" else ""
    if (playlistId == "LM") {
        val now = System.currentTimeMillis()
        val cached = PlaylistFetchCache.lmTracks
        if (cached.isNotEmpty() && PlaylistFetchCache.lmKey == cacheKey && (now - PlaylistFetchCache.lmSavedAtMs) < PlaylistFetchCache.LM_TTL_MS) {
            return@withContext cached
        }
    }
    val browseId = if (playlistId.startsWith("VL") || playlistId.startsWith("RD")) playlistId else "VL$playlistId"
    try {
        val allTracks = mutableListOf<MediaTrack>()
        val seen = mutableSetOf<String>()
        var response = http.postAuthorizedBrowse(browseId, cookie, visitorData, dataSyncId)
        var continuation = AlbumArtistParser.extractPlaylistContinuation(response)
        var parsed = AlbumArtistParser.parsePlaylistTracks(response)
        for (t in parsed) if (seen.add(t.id)) allTracks.add(t)
        var pages = 0
        while (!continuation.isNullOrBlank() && pages < 12 && allTracks.size < maxTracks) {
            pages++
            try {
                response = http.postBrowseContinuation(continuation, cookie, visitorData, dataSyncId)
                parsed = AlbumArtistParser.parsePlaylistTracks(response)
                if (parsed.isEmpty()) break
                var added = 0
                for (t in parsed) if (seen.add(t.id)) { allTracks.add(t); added++ }
                if (added == 0) break
                continuation = AlbumArtistParser.extractPlaylistContinuation(response)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                Log.w(INNERTUBE_TAG, "fetchPlaylistTracks continuation failed: ${e.message}")
                break
            }
        }
        Log.d(INNERTUBE_TAG, "fetchPlaylistTracks id=$playlistId result=${allTracks.size} pages=${pages + 1}")
        if (playlistId == "LM" && allTracks.isNotEmpty()) {
            PlaylistFetchCache.lmKey = cacheKey
            PlaylistFetchCache.lmSavedAtMs = System.currentTimeMillis()
            PlaylistFetchCache.lmTracks = allTracks
        }
        allTracks
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchPlaylistTracks failed: ${e.message}", e)
        emptyList()
    }
}


suspend fun fetchAlbumTracks(
    browseId: String,
    visitorData: String? = null,
    cookie: String? = null
): AlbumDetail? = withContext(Dispatchers.IO) {
    if (browseId.isBlank()) return@withContext null
    albumMemoryCache[browseId]?.let { return@withContext it }
    try {
        val response = http.postAuthorizedBrowse(browseId, cookie, visitorData, null)
        AlbumArtistParser.parseAlbumBrowse(response)?.let { parsed ->
            val full = parsed.copy(header = parsed.header.copy(browseId = browseId))
            if (albumMemoryCache.size > 50) albumMemoryCache.clear()
            albumMemoryCache[browseId] = full
            return@withContext full
        }
        val playlistId = AlbumArtistParser.extractResponsiveHeaderButtonPlaylistId(response) ?: return@withContext null
        val rawTracks = fetchPlaylistTracks(playlistId, cookie ?: "", visitorData, null)
        if (rawTracks.isEmpty()) return@withContext null
        val header = AlbumArtistParser.parseResponsiveAlbumHeader(response, browseId, rawTracks.size)
            ?: MusicAlbumItem(browseId, "", "", null, emptyList(), rawTracks.size)
        val enriched = rawTracks.map { track ->
            track.copy(
                album = if (track.album.isBlank()) header.title else track.album,
                artist = if ((track.artist.isBlank() || track.artist == "YouTube Music") && header.artist.isNotBlank()) header.artist else track.artist,
                artworkUrl = if ((track.artworkUrl.isNullOrBlank() || track.artworkUrl?.contains("hqdefault.jpg") == true) && header.thumbnails.isNotEmpty()) header.thumbnails.last() else track.artworkUrl
            )
        }
        val result = AlbumDetail(header = header, tracks = enriched)
        if (albumMemoryCache.size > 50) albumMemoryCache.clear()
        albumMemoryCache[browseId] = result
        result
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchAlbumTracks failed: ${e.message}", e)
        null
    }
}


suspend fun fetchArtistPage(
    browseId: String,
    accountKey: String,
    visitorData: String? = null,
    cookie: String? = null,
    isOnline: Boolean = true,
    forceRefresh: Boolean = false
): ArtistLoadResult = withContext(Dispatchers.IO) {
    artistLoader.load(
        browseId = browseId,
        accountKey = accountKey,
        visitorData = visitorData,
        cookie = cookie,
        isOnline = isOnline,
        forceRefresh = forceRefresh
    )
}

suspend fun fetchArtistContent(
    browseId: String,
    visitorData: String? = null,
    cookie: String? = null
): ArtistPage? {
    val accountKey = ArtistCache.accountKeyFor(null, cookie, null)
    return when (val result = fetchArtistPage(browseId, accountKey, visitorData, cookie, isOnline = true, forceRefresh = false)) {
        is ArtistLoadResult.Success -> result.page
        is ArtistLoadResult.Failure -> null
    }
}


suspend fun fetchForYouVideos(
    cookie: String,
    visitorData: String? = null,
    continuation: String? = null,
    dataSyncId: String? = null
): ForYouPage = browseWebGridFeed("FEwhat_to_watch", cookie, visitorData, continuation, dataSyncId)

suspend fun browseWebGridFeed(
    browseId: String,
    cookie: String,
    visitorData: String?,
    continuation: String?,
    dataSyncId: String? = null
): ForYouPage = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext ForYouPage(emptyList())
    try {
        val sapisidHash = http.buildSapisidHash(cookie, YT_ORIGIN)
        val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }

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
            if (continuation == null) put("browseId", browseId)
            else put("continuation", continuation)
        }
        val response = http.httpClient.post("${YT_API_BASE}browse") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                append("X-Origin", YT_ORIGIN)
                append("Referer", YT_REFERER)
                append("Origin", YT_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                if (sapisidHash != null) append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }.body<JsonElement>()

        BrowseFeedParser.parseWebGridFeedResponse(response.jsonObject, isContinuation = continuation != null)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "browseWebGridFeed failed: ${e.message}", e)
        ForYouPage(emptyList())
    }
}


suspend fun fetchSubscriptionsFeed(
    cookie: String,
    visitorData: String? = null,
    continuation: String? = null,
    dataSyncId: String? = null
): ForYouPage = browseWebGridFeed("FEsubscriptions", cookie, visitorData, continuation, dataSyncId)

suspend fun fetchAccountSubscriptions(
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): List<TSukiAccountChannel> = withContext(Dispatchers.IO) {
    if (cookie.isBlank()) return@withContext emptyList()
    try {
        val sapisidHash = http.buildSapisidHash(cookie, YT_ORIGIN)
        val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
        val merged = LinkedHashMap<String, TSukiAccountChannel>()

        try {
            var feCont: String? = null
            repeat(4) { pageIdx ->
                val feBody = buildJsonObject {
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
                    if (pageIdx == 0 || feCont == null) put("browseId", "FEchannels")
                    else put("continuation", feCont)
                }
                val feResponse = http.httpClient.post("${YT_API_BASE}browse") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                        append("X-Origin", YT_ORIGIN)
                        append("Referer", YT_REFERER)
                        append("Origin", YT_ORIGIN)
                        append(HttpHeaders.UserAgent, USER_AGENT)
                        append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                        visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                    }
                    setBody(feBody)
                }.body<JsonElement>()
                val (parsedChannels, nextToken) = BrowseFeedParser.parseFEChannelsResponse(feResponse.jsonObject)
                parsedChannels.forEach { merged[it.channelId] = it }
                feCont = nextToken ?: return@repeat
            }
        } catch (_: Exception) {}

        try {
            val guideBody = buildJsonObject {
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
            }
            val response = http.httpClient.post("${YT_API_BASE}guide") {
                contentType(ContentType.Application.Json)
                parameter("prettyPrint", false)
                headers {
                    append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                    append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    append("X-Origin", YT_ORIGIN)
                    append("Referer", YT_REFERER)
                    append("Origin", YT_ORIGIN)
                    append(HttpHeaders.UserAgent, USER_AGENT)
                    append("Cookie", cookie)
                    if (sapisidHash != null) append("Authorization", sapisidHash)
                    visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                }
                setBody(guideBody)
            }.body<JsonElement>()
            BrowseFeedParser.parseAccountChannels(response).forEach { ch ->
                val existing = merged[ch.channelId]
                if (existing == null || (existing.avatarUrl.isBlank() && ch.avatarUrl.isNotBlank())) {
                    merged[ch.channelId] = ch
                }
            }
        } catch (_: Exception) {}

        if (merged.isEmpty()) {
            try {
                val page = browseWebGridFeed("FEsubscriptions", cookie, visitorData, null, dataSyncId)
                page.tracks.forEach { track ->
                    val cid = track.channelId
                    if (!cid.isNullOrBlank() && cid.startsWith("UC") && !merged.containsKey(cid)) {
                        merged[cid] = TSukiAccountChannel(cid, track.artist, track.channelThumbnailUrl ?: "")
                    }
                }
            } catch (_: Exception) {}
        }

        val channels = merged.values.toList()
        Log.d(INNERTUBE_TAG, "fetchAccountSubscriptions result=${channels.size}")
        channels
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "fetchAccountSubscriptions failed: ${e.message}", e)
        emptyList()
    }
}

suspend fun setChannelSubscribed(
    channelId: String,
    subscribe: Boolean,
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): Boolean = withContext(Dispatchers.IO) {
    if (cookie.isBlank() || channelId.isBlank()) return@withContext false
    try {
        val sapisidHash = http.buildSapisidHash(cookie, YT_ORIGIN) ?: return@withContext false
        val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
        val endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe"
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
            putJsonArray("channelIds") { add(channelId) }
        }
        val response = http.httpClient.post("${YT_API_BASE}$endpoint") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                append("X-Origin", YT_ORIGIN)
                append("Referer", YT_REFERER)
                append("Origin", YT_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }
        if (!response.status.isSuccess()) return@withContext false
        val text = response.bodyAsText()
        val parsed = Json.parseToJsonElement(text).jsonObject
        parsed["error"] == null && parsed["errors"] == null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "setChannelSubscribed failed: ${e.message}")
        false
    }
}

suspend fun setVideoRating(
    videoId: String,
    rating: String,
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): Boolean {
    val endpoint = when (rating.uppercase()) {
        "LIKE" -> "like/like"
        "DISLIKE" -> "like/dislike"
        else -> "like/removelike"
    }
    return postRating(endpoint, "videoId", videoId, cookie, visitorData, dataSyncId)
}

suspend fun setPlaylistRating(
    playlistId: String,
    liked: Boolean,
    cookie: String,
    visitorData: String? = null,
    dataSyncId: String? = null
): Boolean = postRating(
    if (liked) "like/like" else "like/removelike",
    "playlistId",
    playlistId.removePrefix("VL"),
    cookie,
    visitorData,
    dataSyncId
)

private suspend fun postRating(
    endpoint: String,
    targetKey: String,
    targetId: String,
    cookie: String,
    visitorData: String?,
    dataSyncId: String?
): Boolean = withContext(Dispatchers.IO) {
    if (cookie.isBlank() || targetId.isBlank()) return@withContext false
    try {
        val sapisidHash = http.buildSapisidHash(cookie, YT_ORIGIN) ?: return@withContext false
        val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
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
            putJsonObject("target") { put(targetKey, targetId) }
        }
        val response = http.httpClient.post("${YT_API_BASE}$endpoint") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                append("X-Origin", YT_ORIGIN)
                append("Referer", YT_REFERER)
                append("Origin", YT_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                append("Authorization", sapisidHash)
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }
        if (!response.status.isSuccess()) return@withContext false
        val text = response.bodyAsText()
        val parsed = Json.parseToJsonElement(text).jsonObject
        parsed["error"] == null && parsed["errors"] == null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(INNERTUBE_TAG, "$endpoint $targetKey failed: ${e.message}")
        false
    }
}

suspend fun setLikedVideo(
    videoId: String,
    liked: Boolean,
    cookie: String,
    visitorData: String? = null
): Boolean = withContext(Dispatchers.IO) {
    if (cookie.isBlank() || videoId.isBlank()) return@withContext false
    try {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", WEB_REMIX_CLIENT_NAME)
                    put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                    put("hl", http.getClientHl())
                    put("gl", http.getClientGl())
                }
            }
            put("target", buildJsonObject { put("videoId", videoId) })
        }
        val response = http.httpClient.post("${YTM_API_BASE}like/${if (liked) "like" else "removelike"}") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                http.buildSapisidHash(cookie)?.let { append("Authorization", it) }
            }
            setBody(body)
        }
        if (!response.status.isSuccess()) {
            Log.w(INNERTUBE_TAG, "setLikedVideo failed: ${response.status} body=${response.bodyAsText().take(300)}")
            return@withContext false
        }
        true
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "setLikedVideo failed: ${e.message}")
        false
    }
}

suspend fun createYTMPlaylist(
    title: String,
    videoIds: List<String>,
    cookie: String,
    visitorData: String? = null,
    onProgress: ((Int, Int) -> Unit)? = null
): String? = withContext(Dispatchers.IO) {
    if (cookie.isBlank() || title.isBlank()) return@withContext null
    try {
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
            put("title", title)
            put("privacyStatus", "PRIVATE")
        }
        val response = http.httpClient.post("${YTM_API_BASE}playlist/create") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                http.buildSapisidHash(cookie)?.let { append("Authorization", it) }
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }.body<JsonElement>()
        val pid = response.jsonObject["playlistId"]?.jsonPrimitive?.content
            ?: response.jsonObject["id"]?.jsonPrimitive?.content
            ?: response.jsonObject["playlist"]?.jsonPrimitive?.content
        if (!pid.isNullOrBlank()) {
            val clean = pid.removePrefix("VL")
            if (videoIds.isNotEmpty()) {
                val addMutex = kotlinx.coroutines.sync.Mutex()
                val addedCount = java.util.concurrent.atomic.AtomicInteger(0)
                coroutineScope {
                    val jobs: List<kotlinx.coroutines.Deferred<Unit>> = videoIds.chunked(12).map { chunk ->
                        val job = async {
                            val ok = addMutex.withLock {
                                try {
                                    addVideosToYTMPlaylist(clean, chunk, cookie, visitorData)
                                } catch (_: Exception) {
                                    false
                                }
                            }
                            if (ok) {
                                val current = addedCount.addAndGet(chunk.size)
                                onProgress?.invoke(current, videoIds.size)
                            }
                            Unit
                        }
                        delay(60)
                        job
                    }
                    jobs.awaitAll()
                }
            } else {
                onProgress?.invoke(videoIds.size, videoIds.size)
            }
            return@withContext clean
        }
        null
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "createYTMPlaylist failed: ${e.message}")
        null
    }
}

suspend fun addVideosToYTMPlaylist(
    playlistId: String,
    videoIds: List<String>,
    cookie: String,
    visitorData: String? = null
): Boolean = withContext(Dispatchers.IO) {
    if (cookie.isBlank() || playlistId.isBlank() || videoIds.isEmpty()) return@withContext false
    try {
        val cleanId = playlistId.removePrefix("VL")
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
            put("playlistId", "VL$cleanId")
            put("actions", buildJsonArray {
                for (videoId in videoIds) {
                    add(buildJsonObject {
                        put("addedVideoId", videoId)
                        put("action", "ACTION_ADD_VIDEO")
                    })
                }
            })
        }
        val response = http.httpClient.post("${YTM_API_BASE}browse/edit_playlist") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", false)
            headers {
                append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                append("X-Origin", YTM_ORIGIN)
                append("Referer", YTM_REFERER)
                append("Origin", YTM_ORIGIN)
                append(HttpHeaders.UserAgent, USER_AGENT)
                append("Cookie", cookie)
                http.buildSapisidHash(cookie)?.let { append("Authorization", it) }
                visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
            }
            setBody(body)
        }
        if (!response.status.isSuccess()) return@withContext false
        val respJson = response.body<JsonElement>()
        val status = respJson.jsonObject["status"]?.jsonPrimitive?.content
        val hasErrors = respJson.jsonObject["error"] != null || respJson.jsonObject["errors"] != null
        status != "STATUS_FAILED" && !hasErrors
    } catch (_: Exception) { false }
}


}
