package com.example.tsuki.network

import android.util.Log
import kotlinx.coroutines.sync.withLock
import androidx.compose.runtime.Immutable
import com.example.tsuki.artist.ArtistBrowseOutcome
import com.example.tsuki.artist.ArtistLoadResult
import com.example.tsuki.artist.ArtistLoader
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.artist.ArtistRelease
import com.example.tsuki.artist.ArtistReleaseClassifier
import com.example.tsuki.artist.ArtistRemoteFetcher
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
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "TSukiInnerTubeClient"

private const val YTM_API_BASE  = "https://music.youtube.com/youtubei/v1/"
private const val YT_API_BASE   = "https://www.youtube.com/youtubei/v1/"
private const val YTM_ORIGIN    = "https://music.youtube.com"
private const val YT_ORIGIN     = "https://www.youtube.com"
private const val YTM_REFERER   = "https://music.youtube.com/"
private const val YT_REFERER    = "https://www.youtube.com/"

private const val WEB_REMIX_CLIENT_NAME    = "WEB_REMIX"
private const val WEB_REMIX_CLIENT_VERSION = "1.20260213.01.00"
private const val WEB_REMIX_CLIENT_ID      = "67"
private const val WEB_CLIENT_NAME          = "WEB"
const val INNERTUBE_CLIENT_VERSION         = "2.20260710.06.00"
private const val WEB_CLIENT_VERSION       = INNERTUBE_CLIENT_VERSION
private const val WEB_CLIENT_ID            = "1"
private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

private val AUTO_LIST_IDS = setOf("SE", "LM")

internal fun formatSubtitleRuns(texts: Iterable<String?>): String =
    texts.asSequence()
        .mapNotNull { it?.trim() }
        .filter { it.isNotEmpty() && it != "•" && it != "·" }
        .joinToString(" • ")

internal fun cleanCachedSubtitle(raw: String): String =
    formatSubtitleRuns(raw.split("•"))

private fun JsonArray.joinCleanSubtitleRuns(): String =
    formatSubtitleRuns(map { it.jsonObject["text"]?.jsonPrimitive?.content })

private object PlaylistFetchCache {
    const val LM_TTL_MS = 20_000L
    @Volatile var lmKey: String = ""
    @Volatile var lmSavedAtMs: Long = 0L
    @Volatile var lmTracks: List<MediaTrack> = emptyList()
}

object TSukiContentLocale {
    @Volatile var languageTag: String? = null
    @Volatile var countryCode: String? = null

    fun hl(): String = languageTag ?: Locale.getDefault().toLanguageTag()
    fun gl(): String = countryCode ?: Locale.getDefault().country.ifBlank { "ES" }
    fun acceptLanguage(): String {
        val tag = hl()
        return "$tag,${tag.substringBefore('-')};q=0.9,en;q=0.8"
    }
}

@Serializable
data class TSukiHomeFeed(
    val sections: List<TSukiFeedSection>
)

@Immutable
@Serializable
data class TSukiFeedSection(
    val title: String,
    val tracks: List<MediaTrack>
)

@Immutable
@Serializable
data class TSukiPlaylist(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null
)

@Immutable
@Serializable
data class MusicChip(
    val title: String,
    val params: String? = null,
    val browseId: String? = null
)

@Immutable
@Serializable
data class MusicPersonalizedFeed(
    val sections: List<TSukiFeedSection> = emptyList(),
    val chips: List<MusicChip> = emptyList(),
    val continuation: String? = null,
    val communityPlaylists: List<TSukiPlaylist> = emptyList(),
    val artists: List<MusicArtistItem> = emptyList(),
    val albums: List<MusicAlbumItem> = emptyList()
)

sealed interface MusicSearchResult {
    data class Song(val track: MediaTrack) : MusicSearchResult
    data class Album(val item: MusicAlbumItem) : MusicSearchResult
    data class Artist(val item: MusicArtistItem) : MusicSearchResult
    data class Playlist(val item: MusicPlaylistItem) : MusicSearchResult
}

@Immutable
@Serializable
data class MusicAlbumItem(
    val browseId: String,
    val title: String,
    val artist: String,
    val year: String?,
    val thumbnails: List<String>,
    val trackCount: Int?
)

@Immutable
@Serializable
data class MusicArtistItem(
    val browseId: String,
    val name: String,
    val subscribers: String?,
    val thumbnails: List<String>
)

@Immutable
data class MusicPlaylistItem(
    val playlistId: String,
    val title: String,
    val author: String?,
    val trackCount: Int?,
    val thumbnails: List<String>
)

@Immutable
data class AlbumDetail(
    val header: MusicAlbumItem,
    val tracks: List<MediaTrack>
)

@Immutable
@Serializable
data class TSukiAccountChannel(
    val channelId: String,
    val channelName: String,
    val avatarUrl: String = ""
)

@Immutable
@Serializable
data class YouTubeFeedChip(
    val title: String,
    val continuationToken: String? = null,
    val isSelected: Boolean = false
)

@Immutable
@Serializable
data class ForYouPage(
    val tracks: List<MediaTrack>,
    val continuation: String? = null,
    val chips: List<YouTubeFeedChip> = emptyList(),
    val shorts: List<MediaTrack> = emptyList()
)

@Immutable
@Serializable
data class YouTubeAccountInfo(
    val name: String,
    val email: String? = null,
    val channelHandle: String? = null,
    val avatarUrl: String? = null
)

enum class MusicSearchFilter(val label: String, val params: String) {
    SONGS("Canciones", "EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ=="),
    ALBUMS("Álbumes", "EgWKAQIYAWoQEAMQBBAJEAoQBRAREBAQFQ=="),
    ARTISTS("Artistas", "EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ=="),
    PLAYLISTS("Playlists", "EgWKAQIwAWoQEAMQBBAJEAoQBRAREBAQFQ==")
}

@Immutable
data class MusicTypedSearchResult(
    val songs: List<MediaTrack> = emptyList(),
    val albums: List<MusicAlbumItem> = emptyList(),
    val artists: List<MusicArtistItem> = emptyList(),
    val playlists: List<MusicPlaylistItem> = emptyList()
)

object SearchResultPolicy {

    private val whitespaceRegex = Regex("\\s+")

    fun normalizeQuery(query: String): String = query.trim().replace(whitespaceRegex, " ")

    fun isLatestRequest(
        requestId: Long,
        latestRequestId: Long,
        requestedQuery: String,
        currentQuery: String
    ): Boolean = requestId == latestRequestId &&
        normalizeQuery(requestedQuery) == normalizeQuery(currentQuery)

    fun <T> deduplicateById(items: List<T>, idSelector: (T) -> String): List<T> {
        if (items.size <= 1) return items
        val seen = LinkedHashSet<String>(items.size)
        val result = ArrayList<T>(items.size)
        for (item in items) {
            val id = idSelector(item).trim()
            if (id.isEmpty() || seen.add(id)) {
                result.add(item)
            }
        }
        return result
    }

    fun mergeTypedResults(
        filterResults: List<Pair<MusicSearchFilter, List<MusicSearchResult>>>
    ): MusicTypedSearchResult {
        val songsOrdered = buildList {
            filterResults.filter { it.first == MusicSearchFilter.SONGS }.forEach { addAll(it.second) }
            filterResults.filter { it.first != MusicSearchFilter.SONGS }.forEach { addAll(it.second) }
        }.filterIsInstance<MusicSearchResult.Song>().map { it.track }

        val albumsOrdered = buildList {
            filterResults.filter { it.first == MusicSearchFilter.ALBUMS }.forEach { addAll(it.second) }
            filterResults.filter { it.first != MusicSearchFilter.ALBUMS }.forEach { addAll(it.second) }
        }.filterIsInstance<MusicSearchResult.Album>().map { it.item }

        val artistsOrdered = buildList {
            filterResults.filter { it.first == MusicSearchFilter.ARTISTS }.forEach { addAll(it.second) }
            filterResults.filter { it.first != MusicSearchFilter.ARTISTS }.forEach { addAll(it.second) }
        }.filterIsInstance<MusicSearchResult.Artist>().map { it.item }

        val playlistsOrdered = buildList {
            filterResults.filter { it.first == MusicSearchFilter.PLAYLISTS }.forEach { addAll(it.second) }
            filterResults.filter { it.first != MusicSearchFilter.PLAYLISTS }.forEach { addAll(it.second) }
        }.filterIsInstance<MusicSearchResult.Playlist>().map { it.item }

        return MusicTypedSearchResult(
            songs = deduplicateById(songsOrdered) { it.videoId ?: it.id },
            albums = deduplicateById(albumsOrdered) { it.browseId },
            artists = deduplicateById(artistsOrdered) { it.browseId },
            playlists = deduplicateById(playlistsOrdered) { it.playlistId }
        )
    }

    fun buildSearchPlaybackQueue(
        selected: MediaTrack,
        existingQueue: List<MediaTrack>,
        existingIndex: Int,
        searchResults: List<MediaTrack>
    ): Pair<List<MediaTrack>, Int> {
        val selectedKey = (selected.videoId ?: selected.id).trim()
        if (existingQueue.isNotEmpty()) {
            val foundIndex = existingQueue.indexOfFirst { (it.videoId ?: it.id).trim() == selectedKey }
            if (foundIndex >= 0) {
                return existingQueue to foundIndex
            }
            val insertIndex = (existingIndex + 1).coerceIn(0, existingQueue.size)
            val updatedQueue = existingQueue.toMutableList().apply { add(insertIndex, selected) }
            return updatedQueue to insertIndex
        }
        val dedup = deduplicateById(searchResults) { it.videoId ?: it.id }
        val foundIndex = dedup.indexOfFirst { (it.videoId ?: it.id).trim() == selectedKey }
        return if (foundIndex >= 0) {
            dedup to foundIndex
        } else {
            (listOf(selected) + dedup) to 0
        }
    }
}

class TSukiInnerTubeClient private constructor() {

    companion object {

        @Volatile private var shared: TSukiInnerTubeClient? = null

        fun getInstance(): TSukiInnerTubeClient =
            shared ?: synchronized(this) {
                shared ?: TSukiInnerTubeClient().also { shared = it }
            }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private val httpClient: HttpClient = HttpClient(OkHttp) {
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

    private val albumMemoryCache = java.util.concurrent.ConcurrentHashMap<String, AlbumDetail>()
    private val channelMetadataCache = android.util.LruCache<String, Pair<Long, ChannelMetadata>>(60)
    internal val artistCache = ArtistCache()

    private val artistLoader = ArtistLoader(
        fetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(
                browseId: String,
                visitorData: String?,
                cookie: String?
            ): ArtistBrowseOutcome {
                val response = try {
                    withTimeout(10_000L) {
                        postAuthorizedBrowse(browseId, cookie, visitorData, null)
                    }
                } catch (_: TimeoutCancellationException) {
                    return ArtistBrowseOutcome.NetworkError
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "fetchArtistBrowse failed: ${e.message}", e)
                    return ArtistBrowseOutcome.NetworkError
                }
                val parsed = parseArtistBrowse(response, browseId)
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
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "fetchTopSongsPlaylist failed: ${e.message}", e)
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

    private fun parseCookieMap(cookieString: String): Map<String, String> {
        return cookieString.split(";").associate { pair ->
            val idx = pair.indexOf("=")
            if (idx < 0) pair.trim() to ""
            else pair.take(idx).trim() to pair.drop(idx + 1).trim()
        }
    }

    private suspend fun <T> withRetry(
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

    private fun getClientHl(): String = TSukiContentLocale.hl()
    private fun getClientGl(): String = TSukiContentLocale.gl()
    private fun getAcceptLanguageHeader(): String = TSukiContentLocale.acceptLanguage()

    internal fun sanitizeDataSyncId(dataSyncId: String?): String? =
        dataSyncId?.substringBefore("||")?.trim()?.takeIf { it.isNotBlank() }

    private fun buildBrowseBody(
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

    suspend fun fetchGuestHomeFeed(visitorData: String? = null): TSukiHomeFeed =
        withContext(Dispatchers.IO) {
            try {
                withRetry {
                    val body = buildBrowseBody(
                        browseId      = "FEwhat_to_watch",
                        visitorData   = visitorData,
                        dataSyncId    = null,
                        clientName    = WEB_CLIENT_NAME,
                        clientVersion = WEB_CLIENT_VERSION,
                        clientId      = WEB_CLIENT_ID
                    )
                    val response = httpClient.post("${YT_API_BASE}browse") {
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

                    parseYouTubeHomeFeed(response)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e(TAG, "fetchGuestHomeFeed failed: ${e.message}", e)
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
            withRetry {
                val response = postAuthorizedBrowse("FEmusic_explore", cookie, visitorData, dataSyncId)
                parseMusicHomeFeed(response).sections
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e(TAG, "fetchMusicExploreFeed failed: ${e.message}", e)
            emptyList()
        }
    }

    suspend fun fetchMixTracks(seedId: String): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            val clean = seedId.removePrefix("RDAMVM").removePrefix("RD")
            if (clean.length == 11 && clean != seedId) fetchRelatedVideos(clean)
            else fetchYouTubePlaylistVideos(seedId)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e(TAG, "fetchMixTracks failed: ${e.message}", e)
            emptyList()
        }
    }

    suspend fun fetchRelatedTracks(videoId: String, visitorData: String? = null): List<MediaTrack> =
        fetchRelatedVideos(videoId, visitorData)

    suspend fun fetchRelatedVideos(videoId: String, visitorData: String? = null): List<MediaTrack> =
        withContext(Dispatchers.IO) {
            try {
                withRetry {


                    val radioBody = buildJsonObject {
                        putJsonObject("context") {
                            putJsonObject("client") {
                                put("clientName",    WEB_REMIX_CLIENT_NAME)
                                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                put("hl",            getClientHl())
                                put("gl",            getClientGl())
                            }
                        }
                        put("videoId", videoId)
                        put("playlistId", "RDAMVM$videoId")
                    }
                    val radioResponse = postNext(radioBody, visitorData)
                    val (radioTracks, _) = parseWatchNextQueue(radioResponse)

                    val seenIds = mutableSetOf(videoId)
                    val collected = mutableListOf<MediaTrack>()
                    for (track in radioTracks) {
                        val tid = track.videoId ?: track.id
                        if (seenIds.add(tid)) collected.add(track)
                    }


                    if (collected.size < 3) {
                        try {
                            val bareBody = buildJsonObject {
                                putJsonObject("context") {
                                    putJsonObject("client") {
                                        put("clientName",    WEB_REMIX_CLIENT_NAME)
                                        put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                        put("hl",            getClientHl())
                                        put("gl",            getClientGl())
                                    }
                                }
                                put("videoId", videoId)
                            }
                            val (initialTracks, automixPlaylistId) = parseWatchNextQueue(postNext(bareBody, visitorData))
                            for (track in initialTracks) {
                                val tid = track.videoId ?: track.id
                                if (seenIds.add(tid)) collected.add(track)
                            }
                            if (collected.size < 3 && automixPlaylistId != null) {
                                val mixBody = buildJsonObject {
                                    putJsonObject("context") {
                                        putJsonObject("client") {
                                            put("clientName",    WEB_REMIX_CLIENT_NAME)
                                            put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                            put("hl",            getClientHl())
                                            put("gl",            getClientGl())
                                        }
                                    }
                                    put("videoId", videoId)
                                    put("playlistId", automixPlaylistId)
                                }
                                val (mixTracks, _) = parseWatchNextQueue(postNext(mixBody, visitorData))
                                for (track in mixTracks) {
                                    val tid = track.videoId ?: track.id
                                    if (seenIds.add(tid)) collected.add(track)
                                }
                            }
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            Log.d(TAG, "Automix fallback failed for $videoId: ${e.message}")
                        }
                    }
                    collected
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.w(TAG, "fetchRelatedVideos failed for $videoId: ${e.message}")
                emptyList()
            }
        }

    @Serializable
    data class ChannelPlaylist(
        val id: String,
        val title: String,
        val thumbnailUrl: String? = null,
        val videoCountText: String? = null
    )

    suspend fun fetchChannelPlaylists(channelId: String): List<ChannelPlaylist> =
        withContext(Dispatchers.IO) {
            if (channelId.isBlank() || !channelId.startsWith("UC")) return@withContext emptyList()
            try {
                val tabsResponse = httpClient.post("${YT_API_BASE}browse") {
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
                        buildBrowseBody(
                            browseId = channelId,
                            visitorData = null,
                            dataSyncId = null,
                            clientName = WEB_CLIENT_NAME,
                            clientVersion = WEB_CLIENT_VERSION,
                            clientId = WEB_CLIENT_ID
                        )
                    )
                }.body<JsonElement>()

                val tabEndpoint = findPlaylistsTabEndpoint(tabsResponse)
                val browseId = tabEndpoint?.first ?: return@withContext emptyList()
                val params = tabEndpoint.second

                val playlistsResponse = httpClient.post("${YT_API_BASE}browse") {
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
                        buildBrowseBody(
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

                parseChannelPlaylists(playlistsResponse)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "fetchChannelPlaylists failed for $channelId: ${e.message}")
                emptyList()
            }
        }

    private fun findPlaylistsTabEndpoint(root: JsonElement?): Pair<String, String?>? {
        if (root == null || root !is JsonObject) return null
        return try {
            val tabs = root.jsonObject["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray ?: return null
            for (tab in tabs) {
                val tabRenderer = tab.jsonObject["tabRenderer"]?.jsonObject ?: continue
                val title = tabRenderer["title"]?.jsonPrimitive?.content ?: continue
                val isPlaylistsTab = title.contains("playlist", ignoreCase = true) ||
                    title.startsWith("Lista", ignoreCase = true)
                if (isPlaylistsTab) {
                    val endpoint = tabRenderer["endpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject ?: continue
                    val bid = endpoint["browseId"]?.jsonPrimitive?.content ?: continue
                    val params = endpoint["params"]?.jsonPrimitive?.content
                    return bid to params
                }
            }
            null
        } catch (_: Exception) { null }
    }

    private fun parseChannelPlaylists(root: JsonElement): List<ChannelPlaylist> {
        val playlists = mutableListOf<ChannelPlaylist>()
        try {
            collectRenderersByName(root, "lockupViewModel").forEach { lockup ->
                val playlistId = lockup["contentId"]?.jsonPrimitive?.content ?: return@forEach
                val metadata = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
                val title = metadata?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.content ?: return@forEach
                val thumb = lockup["contentImage"]?.jsonObject?.get("thumbnailViewModel")?.jsonObject
                    ?.get("image")?.jsonObject?.get("sources")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                val parts = metadata?.get("metadata")?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
                    ?.get("metadataRows")?.jsonArray.orEmpty()
                    .flatMap { row -> row.jsonObject["metadataParts"]?.jsonArray.orEmpty() }
                    .mapNotNull { it.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.content }
                playlists.add(ChannelPlaylist(playlistId.removePrefix("VL"), title, thumb, parts.lastOrNull()))
            }
            collectRenderersByName(root, "gridPlaylistRenderer").forEach { g ->
                val playlistId = g["playlistId"]?.jsonPrimitive?.content ?: return@forEach
                val title = g["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content ?: return@forEach
                val thumb = g["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                val videos = g["videoCountText"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content
                playlists.add(ChannelPlaylist(playlistId.removePrefix("VL"), title, thumb, videos))
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseChannelPlaylists error: ${e.message}")
        }
        return playlists.distinctBy { it.id }
    }

    private fun collectRenderersByName(root: JsonElement?, rendererName: String, depth: Int = 0): List<JsonObject> {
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
                            put("hl", getClientHl())
                            put("gl", getClientGl())
                        }
                    }
                    put("browseId", "VL$cleanId")
                }
                val response = httpClient.post("${YT_API_BASE}browse") {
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

                parseYouTubePlaylistVideos(response)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "fetchYouTubePlaylistVideos failed for $cleanId: ${e.message}")
                emptyList()
            }
        }

    private fun parseYouTubePlaylistVideos(root: JsonElement): List<MediaTrack> {
        val tracks = mutableListOf<MediaTrack>()
        try {
            collectRenderersByName(root, "playlistVideoRenderer").forEach { renderer ->
                val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: return@forEach
                val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content ?: return@forEach
                val thumb = renderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                val durationSec = renderer["lengthText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                    ?.let { parseDuration(it) } ?: 0
                val views = renderer["viewCountText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                val shortByline = renderer["shortBylineText"]?.jsonObject?.get("runs")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
                tracks.add(
                    MediaTrack(
                        id = videoId,
                        title = title,
                        artist = shortByline ?: "",
                        artworkUrl = thumb,
                        isLocal = false,
                        mediaType = MediaType.STREAM_VIDEO,
                        videoId = videoId,
                        viewCountText = views,
                        isVideoItem = true,
                        durationMs = durationSec * 1000L,
                        durationSeconds = durationSec,
                        channelId = renderer["shortBylineText"]?.jsonObject?.get("runs")?.jsonArray
                            ?.firstOrNull()?.jsonObject?.get("navigationEndpoint")?.jsonObject
                            ?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.content
                    )
                )
            }

            if (tracks.isEmpty()) {
                collectRenderersByName(root, "lockupViewModel").forEach { lockup ->
                    val videoId = lockup["contentId"]?.jsonPrimitive?.content ?: return@forEach
                    val metadata = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
                    val title = metadata?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.content ?: return@forEach
                    val thumb = lockup["contentImage"]?.jsonObject?.get("thumbnailViewModel")?.jsonObject
                        ?.get("image")?.jsonObject?.get("sources")?.jsonArray
                        ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                        ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                    val parts = metadata?.get("metadata")?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
                        ?.get("metadataRows")?.jsonArray.orEmpty()
                        .flatMap { row -> row.jsonObject["metadataParts"]?.jsonArray.orEmpty() }
                        .mapNotNull { it.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.content }
                    val durationSec = parts.firstOrNull { Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$").matches(it.trim()) }
                        ?.let { parseDuration(it.trim()) } ?: 0
                    tracks.add(
                        MediaTrack(
                            id = videoId,
                            title = title,
                            artist = parts.firstOrNull().orEmpty(),
                            artworkUrl = thumb,
                            isLocal = false,
                            mediaType = MediaType.STREAM_VIDEO,
                            videoId = videoId,
                            isVideoItem = true,
                            durationMs = durationSec * 1000L,
                            durationSeconds = durationSec
                        )
                    )
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseYouTubePlaylistVideos error: ${e.message}")
        }
        return tracks.distinctBy { it.id }.filter { it.videoId?.length == 11 }
    }

    @Serializable
    enum class ChannelTabKind { HOME, VIDEOS, SHORTS, LIVE, PLAYLISTS, ABOUT }

    @Serializable
    data class ChannelLink(
        val title: String,
        val url: String
    )

    @Serializable
    data class ChannelHomeShelf(
        val title: String,
        val tracks: List<MediaTrack>,
        val isShortsShelf: Boolean = false
    )

    @Serializable
    data class ChannelTabEndpoint(
        val kind: ChannelTabKind,
        val title: String,
        val browseId: String,
        val params: String? = null
    )

    @Serializable
    data class ChannelSortChip(
        val title: String,
        val continuationToken: String,
        val isSelected: Boolean = false
    )

    @Serializable
    data class ChannelMetadata(
        val title: String,
        val avatarUrl: String? = null,
        val bannerUrl: String? = null,
        val subscriberText: String? = null,
        val videoCountText: String? = null,
        val description: String? = null,
        val handle: String? = null,
        val viewCountText: String? = null,
        val joinedDateText: String? = null,
        val country: String? = null,
        val links: List<ChannelLink> = emptyList(),
        val aboutContinuationToken: String? = null,
        val availableTabs: List<ChannelTabEndpoint> = emptyList(),
        val homeShelves: List<ChannelHomeShelf> = emptyList()
    )

    data class ChannelPlaylistsPage(
        val playlists: List<ChannelPlaylist>,
        val continuation: String? = null
    )

    data class PlayerAudioConfig(
        val loudnessDb: Double?,
        val perceptualLoudnessDb: Double? = null
    )

    private val audioConfigCache = java.util.concurrent.ConcurrentHashMap<String, PlayerAudioConfig>()

    fun getCachedLoudnessDb(videoId: String): Double? = audioConfigCache[videoId]?.loudnessDb

    fun cacheLoudnessDb(videoId: String, loudnessDb: Double) {
        if (videoId.isBlank()) return
        audioConfigCache[videoId] = PlayerAudioConfig(loudnessDb = loudnessDb)
    }

    suspend fun fetchPlayerAudioConfig(videoId: String): PlayerAudioConfig? =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext null
            audioConfigCache[videoId]?.let { return@withContext it }
            try {
                val body = buildJsonObject {
                    putJsonObject("context") {
                        putJsonObject("client") {
                            put("clientName", WEB_CLIENT_NAME)
                            put("clientVersion", WEB_CLIENT_VERSION)
                            put("hl", getClientHl())
                            put("gl", getClientGl())
                        }
                    }
                    put("videoId", videoId)
                }
                val response = httpClient.post("${YT_API_BASE}player") {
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
                Log.w(TAG, "fetchPlayerAudioConfig failed for $videoId: ${e.message}")
                null
            }
        }

    private fun extractAudioConfig(element: JsonElement?): PlayerAudioConfig? {
        val obj = element as? JsonObject ?: return null
        val audioConfig = obj["playerConfig"]?.jsonObject?.get("audioConfig")?.jsonObject
            ?: obj["audioConfig"]?.jsonObject
        val loudnessDb = audioConfig?.get("loudnessDb")?.jsonPrimitive?.doubleOrNull
        val perceptualLoudnessDb = audioConfig?.get("perceptualLoudnessDb")?.jsonPrimitive?.doubleOrNull
        if (loudnessDb != null || perceptualLoudnessDb != null) {
            return PlayerAudioConfig(loudnessDb, perceptualLoudnessDb)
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
                            put("hl", getClientHl())
                            put("gl", getClientGl())
                        }
                    }
                    put("videoId", videoId)
                }
                val response = httpClient.post("${YT_API_BASE}player") {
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
                Log.w(TAG, "fetchVideoDescription failed for $videoId: ${e.message}")
                null
            }
        }

    private fun findDescriptionText(element: JsonElement?, depth: Int = 0): String? {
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

    suspend fun fetchChannelMetadata(channelId: String): ChannelMetadata? =
        withContext(Dispatchers.IO) {
            if (channelId.isBlank() || !channelId.startsWith("UC")) return@withContext null
            val cached = channelMetadataCache.get(channelId)
            if (cached != null && System.currentTimeMillis() - cached.first < 20L * 60L * 1000L) {
                return@withContext cached.second
            }
            try {
                val body = buildBrowseBody(
                    browseId = channelId,
                    visitorData = null,
                    dataSyncId = null,
                    clientName = WEB_CLIENT_NAME,
                    clientVersion = WEB_CLIENT_VERSION,
                    clientId = WEB_CLIENT_ID
                )
                val response = httpClient.post("${YT_API_BASE}browse") {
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

                val parsed = parseChannelMetadata(response, channelId)
                channelMetadataCache.put(channelId, System.currentTimeMillis() to parsed)
                parsed
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "fetchChannelMetadata failed for $channelId: ${e.message}")
                null
            }
        }

    internal fun parseChannelMetadata(response: JsonElement, fallbackName: String): ChannelMetadata {
        var title = fallbackName
        var avatarUrl: String? = null
        var bannerUrl: String? = null
        var subscriberText: String? = null
        var videoCountText: String? = null
        var description: String? = null
        var handle: String? = null
        var viewCountText: String? = null
        var joinedDateText: String? = null
        var country: String? = null
        var links: List<ChannelLink> = emptyList()
        var aboutContinuationToken: String? = null
        val availableTabs = mutableListOf<ChannelTabEndpoint>()
        val homeShelves = mutableListOf<ChannelHomeShelf>()
        try {
            findFirstRenderer(response, "c4TabbedHeaderRenderer")?.let { header ->
                title = header["title"]?.jsonPrimitive?.contentOrNull ?: title
                avatarUrl = ImageUrlPolicy.normalizeImageUrl(
                    header["avatar"]?.jsonObject?.get("thumbnails")?.jsonArray
                        ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                ) ?: avatarUrl
                bannerUrl = ImageUrlPolicy.normalizeImageUrl(
                    header["banner"]?.jsonObject?.get("thumbnails")?.jsonArray
                        ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                ) ?: bannerUrl
                val subsRuns = header["subscriberCountText"]?.jsonObject?.get("runs")?.jsonArray
                subscriberText = subsRuns?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    ?: header["subscriberCountText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    ?: subscriberText
                val videosInfo = header["videosCountText"]?.jsonObject?.get("runs")?.jsonArray
                videoCountText = videosInfo?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    ?: header["videosCountText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    ?: videoCountText
                handle = header["channelHandleText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    ?: header["channelHandleText"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    ?: handle
            }
            findFirstRenderer(response, "pageHeaderViewModel")?.let { header ->
                val dynamicTitle = header["title"]?.jsonObject
                    ?.get("dynamicTextViewModel")?.jsonObject
                    ?.get("text")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                val staticTitle = header["title"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                val metaTitle = header["metadata"]?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
                    ?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                if (title == fallbackName || title.startsWith("UC")) {
                    title = dynamicTitle ?: staticTitle ?: metaTitle ?: title
                }
                val meta = header["metadata"]?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
                val rows = meta?.get("metadataRows")?.jsonArray.orEmpty()
                val texts = rows.flatMap { row -> row.jsonObject["metadataParts"]?.jsonArray.orEmpty() }
                    .mapNotNull { part ->
                        part.jsonObject["text"]?.jsonObject?.let { t ->
                            t["content"]?.jsonPrimitive?.contentOrNull
                                ?: t["runs"]?.jsonArray?.joinToString("") { r -> r.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        }
                    }
                texts.firstOrNull { it.trim().startsWith("@") }?.let { handle = it.trim() }
                texts.firstOrNull {
                    it.contains("suscriptor", true) || it.contains("subscriber", true)
                }?.let { subscriberText = it }
                texts.firstOrNull { it.contains("video", true) && !it.contains("suscriptor", true) }?.let { videoCountText = it }
                val imgDecorated = header["image"]?.jsonObject?.get("decoratedAvatarViewModel")?.jsonObject
                    ?.get("avatar")?.jsonObject?.get("avatarViewModel")?.jsonObject?.get("image")?.jsonObject
                val imgDirect = header["image"]?.jsonObject?.get("avatarViewModel")?.jsonObject?.get("image")?.jsonObject
                val parsedAvatar = (imgDecorated ?: imgDirect)?.get("sources")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                avatarUrl = avatarUrl ?: ImageUrlPolicy.normalizeImageUrl(parsedAvatar)
                val bannerModel = header["banner"]?.jsonObject?.get("imageBannerViewModel")?.jsonObject
                val parsedBanner = bannerModel?.get("image")?.jsonObject?.get("sources")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    ?: bannerModel?.get("imageSources")?.jsonArray
                        ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                bannerUrl = bannerUrl ?: ImageUrlPolicy.normalizeImageUrl(parsedBanner)

                val descPreview = header["description"]?.jsonObject?.get("descriptionPreviewViewModel")?.jsonObject
                if (description.isNullOrBlank()) {
                    description = descPreview?.get("description")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                }
                aboutContinuationToken = findAboutContinuationToken(descPreview) ?: findAboutContinuationToken(header)
            }
            if (aboutContinuationToken == null) {
                aboutContinuationToken = findAboutContinuationToken(response)
            }

            val aboutParsed = parseAboutFields(response)
            description = aboutParsed.description ?: description
            subscriberText = subscriberText ?: aboutParsed.subscriberText
            videoCountText = videoCountText ?: aboutParsed.videoCountText
            viewCountText = aboutParsed.viewCountText
            joinedDateText = aboutParsed.joinedDateText
            country = aboutParsed.country
            links = aboutParsed.links

            val tabs = response.jsonObject["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray.orEmpty()
            val seenTabKinds = mutableSetOf<ChannelTabKind>()
            var homeTabObj: JsonObject? = null
            for (tab in tabs) {
                val tabRenderer = tab.jsonObject["tabRenderer"]?.jsonObject ?: continue
                val tabTitle = tabRenderer["title"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                val endpoint = tabRenderer["endpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val bid = endpoint?.get("browseId")?.jsonPrimitive?.contentOrNull ?: ""
                val params = endpoint?.get("params")?.jsonPrimitive?.contentOrNull
                val webUrl = endpoint?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull
                    ?: tabRenderer["endpoint"]?.jsonObject?.get("commandMetadata")?.jsonObject
                        ?.get("webCommandMetadata")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    ?: ""
                val kind = when {
                    webUrl.endsWith("/featured", ignoreCase = true) ||
                        tabTitle.equals("Home", ignoreCase = true) ||
                        tabTitle.equals("Inicio", ignoreCase = true) ||
                        tabTitle.equals("Principal", ignoreCase = true) -> ChannelTabKind.HOME
                    webUrl.endsWith("/videos", ignoreCase = true) ||
                        tabTitle.equals("Videos", ignoreCase = true) ||
                        tabTitle.equals("Vídeos", ignoreCase = true) -> ChannelTabKind.VIDEOS
                    webUrl.endsWith("/shorts", ignoreCase = true) ||
                        tabTitle.equals("Shorts", ignoreCase = true) -> ChannelTabKind.SHORTS
                    webUrl.endsWith("/streams", ignoreCase = true) ||
                        tabTitle.equals("Live", ignoreCase = true) ||
                        tabTitle.equals("En directo", ignoreCase = true) ||
                        tabTitle.equals("Directos", ignoreCase = true) ||
                        tabTitle.equals("En vivo", ignoreCase = true) -> ChannelTabKind.LIVE
                    webUrl.endsWith("/playlists", ignoreCase = true) ||
                        tabTitle.contains("playlist", ignoreCase = true) ||
                        tabTitle.startsWith("Lista", ignoreCase = true) -> ChannelTabKind.PLAYLISTS
                    else -> null
                }
                if (kind != null && bid.isNotBlank() && seenTabKinds.add(kind)) {
                    availableTabs.add(ChannelTabEndpoint(kind, tabTitle, bid, params))
                }
                if (homeTabObj == null && (tabRenderer["selected"]?.jsonPrimitive?.booleanOrNull == true || kind == ChannelTabKind.HOME)) {
                    if (tabRenderer["content"]?.jsonObject?.get("sectionListRenderer") != null) {
                        homeTabObj = tabRenderer
                    }
                }
            }
            if (homeTabObj == null) {
                homeTabObj = tabs.firstNotNullOfOrNull { tab ->
                    val tr = tab.jsonObject["tabRenderer"]?.jsonObject ?: return@firstNotNullOfOrNull null
                    if (tr["content"]?.jsonObject?.get("sectionListRenderer") != null) tr else null
                }
            }
            homeTabObj?.let { parseChannelHomeShelves(it, homeShelves) }

            if (title == fallbackName || title.startsWith("UC")) {
                title = "Canal"
            }
        } catch (_: Exception) {}
        return ChannelMetadata(
            title = title,
            avatarUrl = avatarUrl,
            bannerUrl = bannerUrl,
            subscriberText = subscriberText,
            videoCountText = videoCountText,
            description = description,
            handle = handle,
            viewCountText = viewCountText,
            joinedDateText = joinedDateText,
            country = country,
            links = links,
            aboutContinuationToken = aboutContinuationToken,
            availableTabs = availableTabs,
            homeShelves = homeShelves
        )
    }

    private fun findAboutContinuationToken(root: JsonElement?, depth: Int = 0): String? {
        if (root == null || depth > 14) return null
        when (root) {
            is JsonObject -> {
                root["showEngagementPanelEndpoint"]?.jsonObject?.let { panel ->
                    val panelId = panel["panelIdentifier"]?.jsonPrimitive?.contentOrNull
                        ?: panel["identifier"]?.jsonObject?.get("tag")?.jsonPrimitive?.contentOrNull
                        ?: ""
                    if (panelId.contains("about", ignoreCase = true)) {
                        findContinuationCommandToken(panel)?.let { return it }
                    }
                }
                root["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull?.let { tok ->
                    if (depth > 0) return tok
                }
                for ((_, v) in root) {
                    findAboutContinuationToken(v, depth + 1)?.let { return it }
                }
            }
            is JsonArray -> {
                for (item in root) {
                    findAboutContinuationToken(item, depth + 1)?.let { return it }
                }
            }
            else -> {}
        }
        return null
    }

    private fun findContinuationCommandToken(root: JsonElement?, depth: Int = 0): String? {
        if (root == null || depth > 10) return null
        when (root) {
            is JsonObject -> {
                root["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull?.let { return it }
                for ((_, v) in root) {
                    findContinuationCommandToken(v, depth + 1)?.let { return it }
                }
            }
            is JsonArray -> {
                for (item in root) {
                    findContinuationCommandToken(item, depth + 1)?.let { return it }
                }
            }
            else -> {}
        }
        return null
    }

    private fun parseAboutFields(root: JsonElement): ChannelMetadata {
        var subscriberText: String? = null
        var videoCountText: String? = null
        var description: String? = null
        var viewCountText: String? = null
        var joinedDateText: String? = null
        var country: String? = null
        val links = mutableListOf<ChannelLink>()

        findFirstRenderer(root, "aboutChannelViewModel")?.let { about ->
            description = about["description"]?.jsonPrimitive?.contentOrNull ?: description
            subscriberText = about["subscriberCountText"]?.jsonPrimitive?.contentOrNull ?: subscriberText
            videoCountText = about["videoCountText"]?.jsonPrimitive?.contentOrNull ?: videoCountText
            viewCountText = about["viewCountText"]?.jsonPrimitive?.contentOrNull ?: viewCountText
            joinedDateText = about["joinedDateText"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?: about["joinedDateText"]?.jsonPrimitive?.contentOrNull
                ?: joinedDateText
            country = about["country"]?.jsonPrimitive?.contentOrNull ?: country
            about["links"]?.jsonArray.orEmpty().forEach { item ->
                val vm = item.jsonObject["channelExternalLinkViewModel"]?.jsonObject ?: return@forEach
                val linkTitle = vm["title"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull ?: ""
                val rawUrl = vm["link"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull ?: return@forEach
                val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
                links.add(ChannelLink(linkTitle.ifBlank { rawUrl }, normalized))
            }
        }
        findFirstRenderer(root, "channelAboutFullMetadataRenderer")?.let { about ->
            if (description.isNullOrBlank()) {
                description = about["description"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    ?: about["description"]?.jsonObject?.get("runs")?.jsonArray
                        ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        ?.takeIf { it.isNotBlank() }
            }
            if (viewCountText.isNullOrBlank()) {
                viewCountText = about["viewCountText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
            }
            if (joinedDateText.isNullOrBlank()) {
                joinedDateText = about["joinedDateText"]?.jsonObject?.get("runs")?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                    ?.takeIf { it.isNotBlank() }
                    ?: about["joinedDateText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
            }
            if (country.isNullOrBlank()) {
                country = about["country"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
            }
            if (links.isEmpty()) {
                about["primaryLinks"]?.jsonArray.orEmpty().forEach { item ->
                    val linkTitle = item.jsonObject["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull ?: ""
                    val rawUrl = item.jsonObject["navigationEndpoint"]?.jsonObject
                        ?.get("urlEndpoint")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: return@forEach
                    val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
                    links.add(ChannelLink(linkTitle.ifBlank { rawUrl }, normalized))
                }
            }
        }
        return ChannelMetadata(
            title = "",
            subscriberText = subscriberText,
            videoCountText = videoCountText,
            description = description,
            viewCountText = viewCountText,
            joinedDateText = joinedDateText,
            country = country,
            links = links
        )
    }

    internal fun parseChannelAboutResponse(root: JsonObject): ChannelMetadata = parseAboutFields(root)

    suspend fun fetchChannelAbout(channelId: String, continuationToken: String? = null): ChannelMetadata? =
        withContext(Dispatchers.IO) {
            if (channelId.isBlank() && continuationToken.isNullOrBlank()) return@withContext null
            try {
                val body = buildBrowseBody(
                    browseId = channelId,
                    visitorData = null,
                    dataSyncId = null,
                    clientName = WEB_CLIENT_NAME,
                    clientVersion = WEB_CLIENT_VERSION,
                    clientId = WEB_CLIENT_ID,
                    continuation = continuationToken,
                    params = if (continuationToken.isNullOrBlank()) "EgVhYm91dPIGBAoCEgA%3D" else null
                )
                val response = httpClient.post("${YT_API_BASE}browse") {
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
                parseChannelAboutResponse(response.jsonObject)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "fetchChannelAbout failed for $channelId: ${e.message}")
                null
            }
        }

    private fun parseChannelHomeShelves(tabRenderer: JsonObject, out: MutableList<ChannelHomeShelf>) {
        val sections = tabRenderer["content"]?.jsonObject
            ?.get("sectionListRenderer")?.jsonObject
            ?.get("contents")?.jsonArray.orEmpty()
        for (section in sections) {
            val items = section.jsonObject["itemSectionRenderer"]?.jsonObject
                ?.get("contents")?.jsonArray.orEmpty()
            for (item in items) {
                val obj = item.jsonObject
                obj["channelVideoPlayerRenderer"]?.jsonObject?.let { player ->
                    val vid = player["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length == 11 }
                    val t = player["title"]?.jsonObject?.get("runs")?.jsonArray
                        ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        ?: player["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    if (vid != null && !t.isNullOrBlank()) {
                        out.add(
                            ChannelHomeShelf(
                                title = "Destacado",
                                tracks = listOf(
                                    MediaTrack(
                                        id = vid,
                                        title = t,
                                        artist = "Canal",
                                        artworkUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                                        isLocal = false,
                                        mediaType = MediaType.STREAM_VIDEO,
                                        videoId = vid,
                                        isVideoItem = true
                                    )
                                )
                            )
                        )
                    }
                }
                obj["channelFeaturedContentRenderer"]?.jsonObject?.let { featured ->
                    val shelfTitle = featured["title"]?.jsonObject?.get("runs")?.jsonArray
                        ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        ?: featured["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                        ?: "Destacado"
                    val tracks = featured["items"]?.jsonArray.orEmpty()
                        .mapNotNull { it.jsonObject["videoRenderer"]?.jsonObject?.let { vr -> parseVideoRenderer(vr) } }
                    if (tracks.isNotEmpty()) out.add(ChannelHomeShelf(shelfTitle, tracks))
                }
                obj["shelfRenderer"]?.jsonObject?.let { shelf ->
                    val shelfTitle = shelf["title"]?.jsonObject?.get("runs")?.jsonArray
                        ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        ?: shelf["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                        ?: "Videos"
                    val shelfContent = shelf["content"]?.jsonObject
                    val rawList = shelfContent?.get("horizontalListRenderer")?.jsonObject?.get("items")?.jsonArray
                        ?: shelfContent?.get("expandedShelfContentsRenderer")?.jsonObject?.get("items")?.jsonArray
                        ?: JsonArray(emptyList())
                    val tracks = rawList.mapNotNull { entry ->
                        val eObj = entry.jsonObject
                        val tr = eObj["gridVideoRenderer"]?.jsonObject?.let { parseGridVideoRenderer(it) }
                            ?: eObj["videoRenderer"]?.jsonObject?.let { parseVideoRenderer(it) }
                            ?: eObj["lockupViewModel"]?.jsonObject?.let { parseLockupViewModel(it) }
                        tr?.copy(isVideoItem = true)
                    }
                    if (tracks.isNotEmpty()) out.add(ChannelHomeShelf(shelfTitle, tracks))
                }
                obj["reelShelfRenderer"]?.jsonObject?.let { reel ->
                    val shelfTitle = reel["title"]?.jsonObject?.get("runs")?.jsonArray
                        ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        ?: reel["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                        ?: "Shorts"
                    val shorts = reel["items"]?.jsonArray.orEmpty().mapNotNull { entry ->
                        val eObj = entry.jsonObject
                        eObj["shortsLockupViewModel"]?.jsonObject?.let { parseShortsLockupViewModel(it) }
                            ?: eObj["reelItemRenderer"]?.jsonObject?.let { parseReelItemRenderer(it) }
                    }
                    if (shorts.isNotEmpty()) out.add(ChannelHomeShelf(shelfTitle, shorts, isShortsShelf = true))
                }
                obj["richShelfRenderer"]?.jsonObject?.let { rich ->
                    val shelfTitle = rich["title"]?.jsonObject?.get("runs")?.jsonArray
                        ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        ?: rich["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                        ?: "Shorts"
                    val shorts = rich["contents"]?.jsonArray.orEmpty().mapNotNull { entry ->
                        val content = entry.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject
                            ?: entry.jsonObject
                        content["shortsLockupViewModel"]?.jsonObject?.let { parseShortsLockupViewModel(it) }
                            ?: content["reelItemRenderer"]?.jsonObject?.let { parseReelItemRenderer(it) }
                    }
                    if (shorts.isNotEmpty()) out.add(ChannelHomeShelf(shelfTitle, shorts, isShortsShelf = true))
                }
            }
        }
    }

    private fun findFirstRenderer(root: JsonElement?, rendererName: String, depth: Int = 0): JsonObject? {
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

    data class ChannelVideosPage(
        val tracks: List<MediaTrack>,
        val continuation: String?,
        val sortChips: List<ChannelSortChip> = emptyList()
    )

    private val CHANNEL_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
    private val CHANNEL_SHORTS_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA%3D%3D"
    private val CHANNEL_LIVE_PARAMS = "EgdzdHJlYW1z8gYECgJ6AA%3D%3D"

    suspend fun fetchChannelTabPage(
        channelId: String,
        tab: ChannelTabKind,
        tabParams: String? = null,
        continuation: String? = null
    ): ChannelVideosPage = withContext(Dispatchers.IO) {
        if (channelId.isBlank() && continuation.isNullOrBlank()) return@withContext ChannelVideosPage(emptyList(), null)
        try {
            val effectiveParams = tabParams ?: when (tab) {
                ChannelTabKind.VIDEOS -> CHANNEL_VIDEOS_PARAMS
                ChannelTabKind.SHORTS -> CHANNEL_SHORTS_PARAMS
                ChannelTabKind.LIVE -> CHANNEL_LIVE_PARAMS
                else -> null
            }
            val body = buildBrowseBody(
                browseId = channelId,
                visitorData = null,
                dataSyncId = null,
                clientName = WEB_CLIENT_NAME,
                clientVersion = WEB_CLIENT_VERSION,
                clientId = WEB_CLIENT_ID,
                continuation = continuation,
                params = if (continuation == null) effectiveParams else null
            )
            val response = httpClient.post("${YT_API_BASE}browse") {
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
            parseChannelTabResponse(response.jsonObject, tab, isContinuation = continuation != null)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchChannelTabPage failed for $channelId ($tab): ${e.message}")
            ChannelVideosPage(emptyList(), null)
        }
    }

    internal fun parseChannelTabResponse(
        root: JsonObject,
        tab: ChannelTabKind,
        isContinuation: Boolean
    ): ChannelVideosPage {
        val sortChips = mutableListOf<ChannelSortChip>()
        val items: JsonArray?
        if (!isContinuation) {
            val tabs = root["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray.orEmpty()
            var selectedGrid: JsonObject? = null
            var fallbackGrid: JsonObject? = null
            for (t in tabs) {
                val tr = t.jsonObject["tabRenderer"]?.jsonObject ?: continue
                val grid = tr["content"]?.jsonObject?.get("richGridRenderer")?.jsonObject ?: continue
                if (fallbackGrid == null) fallbackGrid = grid
                if (tr["selected"]?.jsonPrimitive?.booleanOrNull == true) {
                    selectedGrid = grid
                    break
                }
            }
            val grid = selectedGrid ?: fallbackGrid
            val chipArray = grid?.get("header")?.jsonObject
                ?.get("feedFilterChipBarRenderer")?.jsonObject
                ?.get("contents")?.jsonArray.orEmpty()
            for (chipItem in chipArray) {
                val chipRenderer = chipItem.jsonObject["chipCloudChipRenderer"]?.jsonObject ?: continue
                val textObj = chipRenderer["text"]?.jsonObject ?: continue
                val chipTitle = textObj["simpleText"]?.jsonPrimitive?.contentOrNull
                    ?: textObj["runs"]?.jsonArray?.joinToString("") {
                        it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: ""
                    }
                val cleanTitle = chipTitle?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val token = chipRenderer["navigationEndpoint"]?.jsonObject
                    ?.get("continuationCommand")?.jsonObject
                    ?.get("token")?.jsonPrimitive?.contentOrNull ?: continue
                val isSelected = chipRenderer["isSelected"]?.jsonPrimitive?.booleanOrNull ?: false
                sortChips.add(ChannelSortChip(cleanTitle, token, isSelected))
            }
            items = grid?.get("contents")?.jsonArray
        } else {
            val actions = root["onResponseReceivedActions"]?.jsonArray.orEmpty()
            val reloadItems = actions.firstNotNullOfOrNull { action ->
                val cmd = action.jsonObject["reloadContinuationItemsCommand"]?.jsonObject ?: return@firstNotNullOfOrNull null
                val slot = cmd["slot"]?.jsonPrimitive?.contentOrNull
                if (slot == null || slot == "RELOAD_CONTINUATION_SLOT_BODY") {
                    cmd["continuationItems"]?.jsonArray
                } else null
            }
            val appendItems = actions.firstNotNullOfOrNull {
                it.jsonObject["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray
            }
            items = reloadItems
                ?: appendItems
                ?: root["continuationContents"]?.jsonObject
                    ?.get("richGridContinuation")?.jsonObject
                    ?.get("contents")?.jsonArray
        }

        val tracks = mutableListOf<MediaTrack>()
        for (item in items ?: JsonArray(emptyList())) {
            val content = item.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject
                ?: item.jsonObject
            val track = when {
                content["videoRenderer"]?.jsonObject != null -> parseVideoRenderer(content["videoRenderer"]!!.jsonObject)
                content["lockupViewModel"]?.jsonObject != null -> parseLockupViewModel(content["lockupViewModel"]!!.jsonObject)
                content["gridVideoRenderer"]?.jsonObject != null -> parseGridVideoRenderer(content["gridVideoRenderer"]!!.jsonObject)
                content["shortsLockupViewModel"]?.jsonObject != null -> parseShortsLockupViewModel(content["shortsLockupViewModel"]!!.jsonObject)
                content["reelItemRenderer"]?.jsonObject != null -> parseReelItemRenderer(content["reelItemRenderer"]!!.jsonObject)
                else -> null
            }
            if (track != null) {
                tracks.add(
                    if (tab == ChannelTabKind.SHORTS) track.copy(isVideoItem = true, isShort = true)
                    else track.copy(isVideoItem = true)
                )
            }
        }

        val nextToken = findLastContinuationToken(items)
            ?: root["continuationContents"]?.jsonObject
                ?.get("richGridContinuation")?.jsonObject
                ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull

        return ChannelVideosPage(
            tracks = tracks.distinctBy { it.id },
            continuation = nextToken,
            sortChips = sortChips
        )
    }

    suspend fun fetchChannelPlaylistsPage(
        channelId: String,
        tabParams: String? = null,
        continuation: String? = null
    ): ChannelPlaylistsPage = withContext(Dispatchers.IO) {
        if (channelId.isBlank() && continuation.isNullOrBlank()) return@withContext ChannelPlaylistsPage(emptyList(), null)
        try {
            val effectiveParams = if (continuation == null) {
                tabParams ?: run {
                    val rootBody = buildBrowseBody(
                        browseId = channelId,
                        visitorData = null,
                        dataSyncId = null,
                        clientName = WEB_CLIENT_NAME,
                        clientVersion = WEB_CLIENT_VERSION,
                        clientId = WEB_CLIENT_ID
                    )
                    val tabsResp = httpClient.post("${YT_API_BASE}browse") {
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
                    findPlaylistsTabEndpoint(tabsResp)?.second ?: return@withContext ChannelPlaylistsPage(emptyList(), null)
                }
            } else null

            val response = httpClient.post("${YT_API_BASE}browse") {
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
                    buildBrowseBody(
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

            val playlists = parseChannelPlaylists(response)
            val nextToken = findFirstRenderer(response, "continuationItemRenderer")
                ?.get("continuationEndpoint")?.jsonObject
                ?.get("continuationCommand")?.jsonObject
                ?.get("token")?.jsonPrimitive?.contentOrNull
                ?: response.jsonObject["continuationContents"]?.jsonObject
                    ?.get("gridContinuation")?.jsonObject
                    ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("nextContinuationData")?.jsonObject
                    ?.get("continuation")?.jsonPrimitive?.contentOrNull
            ChannelPlaylistsPage(playlists, nextToken)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchChannelPlaylistsPage failed for $channelId: ${e.message}")
            ChannelPlaylistsPage(emptyList(), null)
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
                Log.w(TAG, "fetchChannelVideos failed for $channelId: ${e.message}")
            }
            all
        }

    private suspend fun fetchChannelVideosPage(channelId: String, continuation: String?): ChannelVideosPage =
        withContext(Dispatchers.IO) {
            try {
                val body = buildBrowseBody(
                    browseId = channelId,
                    visitorData = null,
                    dataSyncId = null,
                    clientName = WEB_CLIENT_NAME,
                    clientVersion = WEB_CLIENT_VERSION,
                    clientId = WEB_CLIENT_ID,
                    continuation = continuation,
                    params = if (continuation == null) CHANNEL_VIDEOS_PARAMS else null
                )
                val response = httpClient.post("${YT_API_BASE}browse") {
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
                    findChannelTabContents(response)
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
                        renderer != null -> parseVideoRenderer(renderer)
                        lockup != null -> parseLockupViewModel(lockup)?.copy(isVideoItem = true)
                        gridVideo != null -> parseGridVideoRenderer(gridVideo)
                        else -> null
                    }
                    if (track != null) tracks.add(track.copy(isVideoItem = true))
                }

                val nextToken = findLastContinuationToken(items)
                    ?: response.jsonObject["continuationContents"]?.jsonObject
                        ?.get("richGridContinuation")?.jsonObject
                        ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content

                ChannelVideosPage(tracks, nextToken)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.w(TAG, "fetchChannelVideosPage failed: ${e.message}")
                ChannelVideosPage(emptyList(), null)
            }
        }

    private fun findChannelTabContents(root: JsonElement?): JsonArray? {
        if (root == null || root !is JsonObject) return null
        return try {
            val tabs = root.jsonObject["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray ?: return null
            var fallback: JsonArray? = null
            for (tab in tabs) {
                val tabRenderer = tab.jsonObject["tabRenderer"]?.jsonObject ?: continue
                val tabTitle = tabRenderer["title"]?.jsonPrimitive?.content ?: ""
                val content = tabRenderer["content"]?.jsonObject?.get("richGridRenderer")?.jsonObject?.get("contents")?.jsonArray
                if (content != null) {
                    if (tabTitle.equals("Videos", ignoreCase = true) || tabTitle.equals("Vídeos", ignoreCase = true)) return content
                    if (fallback == null) fallback = content
                }
            }
            fallback
        } catch (_: Exception) { null }
    }

    private fun findLastContinuationToken(items: JsonArray?): String? {
        if (items == null) return null
        for (i in items.indices.reversed()) {
            val cir = items[i].jsonObject["continuationItemRenderer"]?.jsonObject ?: continue
            val token = cir["continuationEndpoint"]?.jsonObject
                ?.get("continuationCommand")?.jsonObject?.get("token")?.jsonPrimitive?.content
                ?: cir["button"]?.jsonObject?.get("buttonRenderer")?.jsonObject
                    ?.get("command")?.jsonObject?.get("continuationCommand")?.jsonObject
                    ?.get("token")?.jsonPrimitive?.content
            if (!token.isNullOrBlank()) return token
        }
        return null
    }

    private fun parseGridVideoRenderer(renderer: JsonObject): MediaTrack? {
        return try {
            val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: return null
            val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: renderer["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content ?: return null
            val thumb = renderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val views = renderer["viewCountText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                ?: renderer["shortViewCountText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
            val published = renderer["publishedTimeText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
            val durationSec = renderer["lengthText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content?.let { parseDuration(it) } ?: 0
            MediaTrack(
                id = videoId,
                title = title,
                artist = "",
                artworkUrl = thumb,
                isLocal = false,
                mediaType = MediaType.STREAM_VIDEO,
                videoId = videoId,
                viewCountText = views,
                publishedTimeText = published,
                isVideoItem = true,
                durationMs = durationSec * 1000L,
                durationSeconds = durationSec
            )
        } catch (_: Exception) { null }
    }

    @Serializable
    data class YouTubeComment(
        val id: String,
        val author: String,
        val avatarUrl: String? = null,
        val text: String,
        val likesText: String? = null,
        val publishedText: String? = null
    )

    suspend fun fetchComments(videoId: String, visitorData: String? = null, cookie: String? = null): List<YouTubeComment> =
        withContext(Dispatchers.IO) {
            try {
                val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { buildSapisidHash(it, YT_ORIGIN) }
                val body = buildJsonObject {
                    putJsonObject("context") {
                        putJsonObject("client") {
                            put("clientName", WEB_CLIENT_NAME)
                            put("clientVersion", WEB_CLIENT_VERSION)
                            put("hl", getClientHl())
                            put("gl", getClientGl())
                            if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                        }
                    }
                    put("videoId", videoId)
                }
                val firstResponse = httpClient.post("${YT_API_BASE}next") {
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
                    Log.d(TAG, "fetchComments no token for $videoId keys=${firstResponse.jsonObject.keys.take(8)}")
                    val fallback = tryFallbackNewPipeComments(videoId)
                    if (fallback.isNotEmpty()) return@withContext fallback
                    return@withContext emptyList()
                }

                val contBody = buildJsonObject {
                    putJsonObject("context") {
                        putJsonObject("client") {
                            put("clientName", WEB_CLIENT_NAME)
                            put("clientVersion", WEB_CLIENT_VERSION)
                            put("hl", getClientHl())
                            put("gl", getClientGl())
                            if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                        }
                    }
                    put("continuation", token)
                }
                val commentsResponse = httpClient.post("${YT_API_BASE}next") {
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
                Log.w(TAG, "fetchComments failed for $videoId: ${e.message}")
                tryFallbackNewPipeComments(videoId).ifEmpty { emptyList() }
            }
        }

    private suspend fun tryFallbackNewPipeComments(videoId: String): List<YouTubeComment> = withContext(Dispatchers.IO) {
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
                    YouTubeComment(id = id, author = author, avatarUrl = avatar, text = text)
                } catch (_: Exception) { null }
            } ?: emptyList()
            comments.take(50)
        } catch (_: Exception) { emptyList() }
    }


    private fun findCommentsContinuationToken(root: JsonElement?): String? {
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
        return findFirstContinuationToken(root, 0)
    }

    private fun findFirstContinuationToken(element: JsonElement?, depth: Int): String? {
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

    private fun extractCommentText(props: JsonObject?): String? {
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

    private fun extractPublishedText(props: JsonObject?): String? {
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

    private fun parseCommentsResponse(response: JsonElement): List<YouTubeComment> {
        val comments = mutableListOf<YouTubeComment>()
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
                    YouTubeComment(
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
                        YouTubeComment(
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
                    comments.add(YouTubeComment(id = text.hashCode().toString(), author = author, avatarUrl = avatar, text = text, likesText = likes, publishedText = published))
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseCommentsResponse error: ${e.message}")
        }
        return comments.distinctBy { it.id }.filter { it.text.isNotBlank() }.take(50)
    }

    private fun collectLegacyCommentRenderers(element: JsonElement?, depth: Int): List<JsonObject> {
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

    private fun collectCommentThreadKeys(element: JsonElement?, depth: Int): List<String> {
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

    private suspend fun postNext(body: JsonObject, visitorData: String?): JsonElement =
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

    suspend fun fetchLyricsForVideo(
        videoId: String,
        cookie: String? = null,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): String? =
        withContext(Dispatchers.IO) {
            try {
                withRetry {
                    val sapisidHash = cookie?.let { buildSapisidHash(it, YTM_ORIGIN) }
                    val body = buildJsonObject {
                        putJsonObject("context") {
                            putJsonObject("client") {
                                put("clientName",    WEB_REMIX_CLIENT_NAME)
                                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                put("hl",            getClientHl())
                                put("gl",            getClientGl())
                                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                            }
                            sanitizeDataSyncId(dataSyncId)?.let { cleanSyncId ->
                                putJsonObject("user") {
                                    put("onBehalfOfUser", cleanSyncId)
                                }
                            }
                        }
                        put("videoId", videoId)
                    }
                    val nextResp = httpClient.post("${YTM_API_BASE}next") {
                        contentType(ContentType.Application.Json)
                        headers {
                            append("X-YouTube-Client-Name",    WEB_REMIX_CLIENT_ID)
                            append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                            append("X-Origin", YTM_ORIGIN)
                            append("Origin",   YTM_ORIGIN)
                            append("Accept-Language", getAcceptLanguageHeader())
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
                                put("hl",            getClientHl())
                                put("gl",            getClientGl())
                                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                            }
                            sanitizeDataSyncId(dataSyncId)?.let { cleanSyncId ->
                                putJsonObject("user") {
                                    put("onBehalfOfUser", cleanSyncId)
                                }
                            }
                        }
                        put("browseId", lyricsBrowseId)
                    }

                    val browseResp = httpClient.post("${YTM_API_BASE}browse") {
                        contentType(ContentType.Application.Json)
                        headers {
                            append("X-YouTube-Client-Name",    WEB_REMIX_CLIENT_ID)
                            append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                            append("X-Origin", YTM_ORIGIN)
                            append("Origin",   YTM_ORIGIN)
                            append("Accept-Language", getAcceptLanguageHeader())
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
                Log.w(TAG, "fetchLyricsForVideo failed for $videoId: ${e.message}")
                null
            }
        }

    suspend fun searchMusic(
        query: String,
        filter: MusicSearchFilter = MusicSearchFilter.SONGS,
        visitorData: String? = null,
        cookie: String? = null
    ): List<MediaTrack> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val resp = searchMusicRaw(query, filter, visitorData, cookie) ?: return@withContext emptyList()
        parseMusicSearchResults(resp)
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
            val deferred = MusicSearchFilter.entries.map { filter ->
                async {
                    try {
                        val parsed = withTimeoutOrNull(4_500L) {
                            val resp = searchMusicRaw(normalized, filter, visitorData, cookie)
                                ?: return@withTimeoutOrNull null
                            parseTypedSearchResults(resp)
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
        parseTypedSearchResults(resp)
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
        parseTypedSearchResults(resp)
            .filterIsInstance<MusicSearchResult.Album>()
            .map { it.item }
            .filter { it.browseId.isNotBlank() && it.title.isNotBlank() }
    }

    private fun extractPlaylistsFromSearchResponse(root: JsonElement): List<TSukiPlaylist> {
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
                    extractPlaylistFromRenderer(renderer)?.let { out.add(it) }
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
        val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { buildSapisidHash(it, YT_ORIGIN) }
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", WEB_CLIENT_NAME)
                    put("clientVersion", WEB_CLIENT_VERSION)
                    put("hl", getClientHl())
                    put("gl", getClientGl())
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
            withRetry(maxAttempts = 2, initialDelay = 300L) {
                httpClient.post("${YT_API_BASE}search") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                        append("X-Origin", YT_ORIGIN)
                        append("Origin", YT_ORIGIN)
                        append(HttpHeaders.Referrer, YT_REFERER)
                        append("Accept-Language", getAcceptLanguageHeader())
                        append(HttpHeaders.UserAgent, USER_AGENT)
                        if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                        if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                    }
                    setBody(body)
                }.body<JsonElement>()
            }
        }
        parseVideoSearchPage(root)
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
        val sapisidHash = cookie?.takeIf { it.isNotBlank() }?.let { buildSapisidHash(it) }
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", WEB_REMIX_CLIENT_NAME)
                    put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                    put("hl", getClientHl())
                    put("gl", getClientGl())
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
                put("params", filter.params)
            }
        }
        val root = withTimeout(8_000L) {
            withRetry(maxAttempts = 2, initialDelay = 300L) {
                httpClient.post("${YTM_API_BASE}search") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Origin", YTM_ORIGIN)
                        append(HttpHeaders.Referrer, YTM_REFERER)
                        append("Accept-Language", getAcceptLanguageHeader())
                        append(HttpHeaders.UserAgent, USER_AGENT)
                        if (!visitorData.isNullOrBlank()) append("X-Goog-Visitor-Id", visitorData)
                        if (!cookie.isNullOrBlank()) append("Cookie", cookie)
                        if (sapisidHash != null) append("Authorization", sapisidHash)
                    }
                    setBody(body)
                }.body<JsonElement>()
            }
        }
        parseMusicSearchPage(root, filter)
    }

    suspend fun fetchMusicSearchSuggestionsRaw(query: String): JsonElement? = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext null
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", WEB_REMIX_CLIENT_NAME)
                    put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                    put("hl", getClientHl())
                    put("gl", getClientGl())
                }
            }
            put("input", query)
        }
        try {
            withTimeoutOrNull(3_500L) {
                httpClient.post("${YTM_API_BASE}music/get_search_suggestions") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Origin", YTM_ORIGIN)
                        append(HttpHeaders.Referrer, YTM_REFERER)
                        append("Accept-Language", getAcceptLanguageHeader())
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

    suspend fun fetchGoogleSuggestRaw(query: String, hl: String = getClientHl()): String? = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext null
        try {
            withTimeoutOrNull(3_500L) {
                val response = httpClient.get("https://suggestqueries.google.com/complete/search") {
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

    private suspend fun searchMusicRaw(
        query: String,
        filter: MusicSearchFilter,
        visitorData: String?,
        cookie: String?
    ): JsonElement? = searchMusicRawWithParams(query, filter.params, visitorData, cookie)

    private suspend fun searchMusicRawWithParams(
        query: String,
        params: String,
        visitorData: String?,
        cookie: String?
    ): JsonElement? = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext null
        val sapisidHash = cookie?.let { buildSapisidHash(it) }

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", WEB_REMIX_CLIENT_NAME)
                    put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                    put("hl", getClientHl())
                    put("gl", getClientGl())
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
            withRetry {
                httpClient.post("${YTM_API_BASE}search") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Origin", YTM_ORIGIN)
                        append(HttpHeaders.Referrer, YTM_REFERER)
                        append("Accept-Language", getAcceptLanguageHeader())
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
            Log.w(TAG, "searchMusic failed for '$query': ${e.message}")
            null
        }
    }

    suspend fun fetchAccountInfo(
        cookie: String,
        visitorData: String? = null
    ): YouTubeAccountInfo? = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext null
        val sapisidHash = buildSapisidHash(cookie) ?: return@withContext null

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", WEB_REMIX_CLIENT_NAME)
                    put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                    put("hl", getClientHl())
                    put("gl", getClientGl())
                    if (visitorData != null) put("visitorData", visitorData)
                }
            }
        }

        try {
            val resp = withRetry {
                httpClient.post("${YTM_API_BASE}account/account_menu") {
                    contentType(ContentType.Application.Json)
                    parameter("prettyPrint", false)
                    headers {
                        append("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
                        append("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
                        append("X-Origin", YTM_ORIGIN)
                        append("Origin", YTM_ORIGIN)
                        append(HttpHeaders.Referrer, YTM_REFERER)
                        append("Accept-Language", getAcceptLanguageHeader())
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
            Log.w(TAG, "fetchAccountInfo error: ${e.message}")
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
            Log.w(TAG, "Liked songs fetch error: ${e.message}")
        }

        try {
            val sapisidHash = buildSapisidHash(cookie)

            val libBody = buildBrowseBody(
                browseId = "FEmusic_library_landing",
                visitorData = visitorData,
                dataSyncId = dataSyncId,
                clientName = WEB_REMIX_CLIENT_NAME,
                clientVersion = WEB_REMIX_CLIENT_VERSION,
                clientId = WEB_REMIX_CLIENT_ID
            )
            val libResp = httpClient.post("${YTM_API_BASE}browse") {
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
            val libFeed = parseMusicHomeFeed(libResp)
            allSections.addAll(libFeed.sections)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "Library landing fetch error: ${e.message}")
        }

        try {
            val sapisidHash = buildSapisidHash(cookie)

            val body = buildBrowseBody(
                browseId = "FEmusic_home",
                visitorData = visitorData,
                dataSyncId = dataSyncId,
                clientName = WEB_REMIX_CLIENT_NAME,
                clientVersion = WEB_REMIX_CLIENT_VERSION,
                clientId = WEB_REMIX_CLIENT_ID
            )
            val response = httpClient.post("${YTM_API_BASE}browse") {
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
            val homeFeed = parseMusicHomeFeed(response)
            allSections.addAll(homeFeed.sections)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
            } catch (e: Exception) {
            Log.w(TAG, "fetchPersonalizedHomeFeed failed: ${e.message}", e)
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
        val sapisidHash = buildSapisidHash(cookie)
        val allTracks = mutableListOf<MediaTrack>()
        val seen = mutableSetOf<String>()
        var continuation: String? = null
        var isFirst = true
        var pages = 0
        try {
            while (pages < 8) {
                val response = if (isFirst) {
                    isFirst = false
                    val body = buildBrowseBody(
                        browseId = "FEmusic_liked_videos",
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
                            append("Cookie", cookie)
                            if (sapisidHash != null) append("Authorization", sapisidHash)
                            visitorData?.takeIf { it.isNotBlank() }?.let { append("X-Goog-Visitor-Id", it) }
                        }
                        setBody(body)
                    }.body<JsonElement>()
                } else {
                    if (continuation.isNullOrBlank()) break
                    postBrowseContinuation(continuation, cookie, visitorData, dataSyncId)
                }
                val feed = if (response.jsonObject.containsKey("continuationContents")) {
                    parseLikedContinuationFeed(response)
                } else {
                    parseMusicHomeFeed(response)
                }
                val tracks = feed.sections.flatMap { it.tracks }
                var added = 0
                for (t in tracks) if (seen.add(t.id)) { allTracks.add(t); added++ }
                if (tracks.isEmpty()) {
                    val fallback = parsePlaylistTracks(response)
                    for (t in fallback) if (seen.add(t.id)) { allTracks.add(t); added++ }
                }
                continuation = extractLikedContinuation(response)
                if (continuation.isNullOrBlank()) {
                    continuation = extractPlaylistContinuation(response)
                    if (continuation.isNullOrBlank()) {
                        continuation = parseLikedContinuationTokenFallback(response)
                    }
                }
                if (added == 0 && pages > 0) break
                if (continuation.isNullOrBlank()) break
                pages++
            }
            val viaResult = allTracks.distinctBy { it.id }
            val best = if (bestVia.size > viaResult.size) bestVia else viaResult
            Log.d(TAG, "fetchLikedMusicTracks result=${best.size} via=${bestVia.size} pages=${pages + 1}")
            best
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "fetchLikedMusicTracks failed: ${e.message}", e)
            val viaResult = allTracks.distinctBy { it.id }
            if (bestVia.size > viaResult.size) bestVia else viaResult
        }
    }

    private fun parseLikedContinuationFeed(root: JsonElement): TSukiHomeFeed {
        val sections = mutableListOf<TSukiFeedSection>()
        try {
            val cont = root.jsonObject["continuationContents"]?.jsonObject
            val musicShelfCont = cont?.get("musicShelfContinuation")?.jsonObject
            val sectionListCont = cont?.get("sectionListContinuation")?.jsonObject
            val candidates = listOfNotNull(
                musicShelfCont?.get("contents")?.jsonArray,
                sectionListCont?.get("contents")?.jsonArray,
                cont?.get("musicPlaylistShelfContinuation")?.jsonObject?.get("contents")?.jsonArray
            )
            for (arr in candidates) {
                if (arr.isEmpty()) continue
                val firstHasShelf = arr.firstOrNull()?.jsonObject?.containsKey("musicShelfRenderer") == true ||
                    arr.firstOrNull()?.jsonObject?.containsKey("musicCarouselShelfRenderer") == true
                if (firstHasShelf) {
                    val feed = parseMusicHomeFeed(root)
                    if (feed.sections.isNotEmpty()) return feed
                }
                val tracks = mutableListOf<MediaTrack>()
                for (el in arr) {
                    if (el.jsonObject.containsKey("continuationItemRenderer")) continue
                    if (el.jsonObject.containsKey("musicShelfRenderer")) {
                        val shelf = el.jsonObject["musicShelfRenderer"]?.jsonObject
                        shelf?.get("contents")?.jsonArray?.let { tracks.addAll(parseMusicShelfItems(it, "")) }
                    } else {
                        val r = el.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                            ?: el.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                        if (r != null) parseMusicRenderer(r, "")?.let { tracks.add(it) }
                    }
                }
                if (tracks.isNotEmpty()) sections.add(TSukiFeedSection("Tus Me Gusta", tracks))
            }
            if (sections.isEmpty()) {
                val fallback = parseMusicHomeFeed(root)
                if (fallback.sections.isNotEmpty()) return fallback
                val fallback2 = parsePlaylistTracks(root)
                if (fallback2.isNotEmpty()) sections.add(TSukiFeedSection("Tus Me Gusta", fallback2))
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseLikedContinuationFeed error: ${e.message}")
        }
        return TSukiHomeFeed(sections)
    }

    private fun extractLikedContinuation(root: JsonElement): String? {
        try {
            root.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
                cont["musicShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["sectionListContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["musicPlaylistShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["musicShelfContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                cont["sectionListContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { arr ->
                    arr.forEach { sec ->
                        sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                        sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                        sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
            val sectionListArr = root.jsonObject["contents"]?.jsonObject
                ?.get("singleColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject
            sectionListArr?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            sectionListArr?.get("contents")?.jsonArray?.let { arr ->
                arr.forEach { item ->
                    item.jsonObject["musicShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    item.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                    item.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    item.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun parseLikedContinuationTokenFallback(root: JsonElement): String? {
        return extractPlaylistContinuation(root) ?: findFirstContinuationToken(root, 0)
    }

    private fun buildSapisidHash(cookie: String, origin: String = YTM_ORIGIN): String? {
        val cookieMap = parseCookieMap(cookie)
        val sapisid = cookieMap["SAPISID"] ?: cookieMap["__Secure-3PAPISID"] ?: return null
        val currentTime = System.currentTimeMillis() / 1000
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest("$currentTime $sapisid $origin".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${currentTime}_$sha1"
    }

    private suspend fun postAuthorizedBrowse(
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

    private suspend fun postBrowseContinuation(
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

    suspend fun fetchMusicPersonalizedFeed(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        params: String? = null
    ): MusicPersonalizedFeed = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext MusicPersonalizedFeed()
        try {
            val sapisidHash = buildSapisidHash(cookie)
            val body = buildBrowseBody(
                browseId = "FEmusic_home",
                visitorData = visitorData,
                dataSyncId = dataSyncId,
                clientName = WEB_REMIX_CLIENT_NAME,
                clientVersion = WEB_REMIX_CLIENT_VERSION,
                clientId = WEB_REMIX_CLIENT_ID,
                params = params
            )
            val response = httpClient.post("${YTM_API_BASE}browse") {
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
            parseMusicPersonalizedFeed(response)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchMusicPersonalizedFeed failed: ${e.message}", e)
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
            val sapisidHash = buildSapisidHash(cookie)
            val body = buildBrowseBody(
                browseId = "FEmusic_home",
                visitorData = visitorData,
                dataSyncId = dataSyncId,
                clientName = WEB_REMIX_CLIENT_NAME,
                clientVersion = WEB_REMIX_CLIENT_VERSION,
                clientId = WEB_REMIX_CLIENT_ID,
                continuation = continuation
            )
            val response = httpClient.post("${YTM_API_BASE}browse") {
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
            parseMusicContinuationFeed(response)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchMusicHomeContinuation failed: ${e.message}", e)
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
            var response = postAuthorizedBrowse("FEmusic_liked_playlists", cookie, visitorData, dataSyncId)
            var playlists = parseUserPlaylists(response)
            for (p in playlists) if (seen.add(p.id)) all.add(p)
            var continuation = extractPlaylistsContinuation(response)
            var pages = 0
            while (!continuation.isNullOrBlank() && pages < 6) {
                pages++
                try {
                    response = postBrowseContinuation(continuation, cookie, visitorData, dataSyncId)
                    playlists = parseUserPlaylists(response)
                    if (playlists.isEmpty()) {
                        val alt = parseUserPlaylistsFromContinuation(response)
                        for (p in alt) if (seen.add(p.id)) all.add(p)
                        continuation = extractPlaylistsContinuation(response) ?: extractPlaylistContinuation(response)
                    } else {
                        var added = 0
                        for (p in playlists) if (seen.add(p.id)) { all.add(p); added++ }
                        if (added == 0) break
                        continuation = extractPlaylistsContinuation(response)
                    }
                    if (continuation.isNullOrBlank()) break
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    Log.w(TAG, "fetchUserPlaylists continuation failed: ${e.message}")
                    break
                }
            }
            Log.d(TAG, "fetchUserPlaylists result=${all.size} pages=${pages + 1}")
            all
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchUserPlaylists failed: ${e.message}", e)
            emptyList()
        }
    }

    private fun extractPlaylistsContinuation(response: JsonElement): String? {
        try {
            response.jsonObject["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject
                ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }?.let { return it }
            response.jsonObject["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject
                ?.get("contents")?.jsonArray?.let { arr ->
                    for (sec in arr) {
                        sec.jsonObject["gridRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                        sec.jsonObject["gridRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                        sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            response.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
                cont["gridContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["sectionListContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["gridContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
            }
            response.jsonObject["onResponseReceivedActions"]?.jsonArray?.firstOrNull()?.jsonObject?.get("appendContinuationItemsAction")?.jsonObject?.get("continuationItems")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
        } catch (_: Exception) {}
        return null
    }

    private fun parseUserPlaylistsFromContinuation(response: JsonElement): List<TSukiPlaylist> {
        val out = mutableListOf<TSukiPlaylist>()
        try {
            val cont = response.jsonObject["continuationContents"]?.jsonObject
            val gridCont = cont?.get("gridContinuation")?.jsonObject?.get("contents")?.jsonArray
            val sectionCont = cont?.get("sectionListContinuation")?.jsonObject?.get("contents")?.jsonArray
            val appendItems = response.jsonObject["onResponseReceivedActions"]?.jsonArray?.firstOrNull()?.jsonObject?.get("appendContinuationItemsAction")?.jsonObject?.get("continuationItems")?.jsonArray
            val candidates = listOfNotNull(gridCont, sectionCont, appendItems)
            for (arr in candidates) {
                for (item in arr) {
                    if (item.jsonObject.containsKey("continuationItemRenderer")) continue
                    item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject?.let { r ->
                        val rawId = r["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.content ?: return@let
                        val id = rawId.removePrefix("VL")
                        if (id in AUTO_LIST_IDS) return@let
                        val title = r["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return@let
                        val subtitle = r["subtitle"]?.jsonObject?.get("runs")?.jsonArray?.joinCleanSubtitleRuns() ?: ""
                        val thumb = extractTwoRowThumbnail(r)
                        out.add(TSukiPlaylist(id, title, subtitle, thumb))
                    }
                    item.jsonObject["gridPlaylistRenderer"]?.jsonObject?.let { r ->
                        val pid = r["playlistId"]?.jsonPrimitive?.content ?: return@let
                        val id = pid.removePrefix("VL")
                        if (id in AUTO_LIST_IDS) return@let
                        val title = r["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return@let
                        val thumb = r["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                        out.add(TSukiPlaylist(id, title, "", thumb))
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { e.printStackTrace() }
        return out.distinctBy { it.id }
    }

    private fun parseUserPlaylists(response: JsonElement): List<TSukiPlaylist> {
        val playlists = mutableListOf<TSukiPlaylist>()
        try {
            val contentsArr = response.jsonObject["contents"]
                ?.jsonObject?.get("singleColumnBrowseResultsRenderer")
                ?.jsonObject?.get("tabs")?.jsonArray?.asSequence()
                ?.mapNotNull { it.jsonObject["tabRenderer"]?.jsonObject }
                ?.mapNotNull { it["content"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray }
                ?.flatten()
                ?.toList()
                ?: emptyList()

            val twoRowRenderers = mutableListOf<JsonObject>()
            val listRenderers = mutableListOf<JsonObject>()
            for (section in contentsArr) {
                val grid = section.jsonObject["gridRenderer"]?.jsonObject
                grid?.get("items")?.jsonArray?.forEach { item ->
                    item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject?.let { twoRowRenderers.add(it) }
                }
                val shelf = section.jsonObject["musicPlaylistShelfRenderer"]
                    ?: section.jsonObject["musicShelfRenderer"]
                    ?: section.jsonObject["itemSectionRenderer"]?.jsonObject?.get("contents")
                val shelfItems = (shelf as? JsonObject)?.get("contents")?.jsonArray
                shelfItems?.forEach { item ->
                    item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject?.let { listRenderers.add(it) }
                }
            }

            for (renderer in twoRowRenderers) {
                val rawId = renderer["navigationEndpoint"]?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("browseId")?.jsonPrimitive?.content ?: continue
                val id = rawId.removePrefix("VL")
                if (id in AUTO_LIST_IDS) continue
                val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: continue
                val subtitle = renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray
                    ?.joinCleanSubtitleRuns() ?: ""
                val thumb = extractTwoRowThumbnail(renderer)
                playlists.add(TSukiPlaylist(id, title, subtitle, thumb))
            }
            for (renderer in listRenderers) {
                val rawId = renderer["menu"]?.jsonObject?.get("menuRenderer")?.jsonObject
                    ?.get("items")?.jsonArray?.asSequence()
                    ?.mapNotNull { it.jsonObject["menuNavigationItemRenderer"]?.jsonObject }
                    ?.mapNotNull { it["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.content }
                    ?.firstOrNull() ?: continue
                val id = rawId.removePrefix("VL")
                if (id in AUTO_LIST_IDS) continue
                val title = renderer["flexColumns"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                    ?.get("text")?.jsonObject?.get("runs")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: continue
                val subtitle = renderer["flexColumns"]?.jsonArray?.getOrNull(1)
                    ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                    ?.get("text")?.jsonObject?.get("runs")?.jsonArray
                    ?.joinCleanSubtitleRuns() ?: ""
                val thumb = renderer["thumbnail"]?.jsonObject?.get("musicThumbnailRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                playlists.add(TSukiPlaylist(id, title, subtitle, thumb))
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseUserPlaylists error: ${e.message}")
        }
        return playlists.distinctBy { it.id }
    }

    private fun extractTwoRowThumbnail(renderer: JsonObject): String? =
        renderer["thumbnailRenderer"]?.jsonObject?.get("musicThumbnailRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
            ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
            ?: renderer["thumbnail"]?.jsonObject?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content

    suspend fun fetchMusicHistory(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<MediaTrack> = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext emptyList()
        try {
            val response = postAuthorizedBrowse("FEmusic_history", cookie, visitorData, dataSyncId)
            parseMusicHomeFeed(response).sections
                .flatMap { it.tracks }
                .distinctBy { it.id }
                .take(30)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
            } catch (e: Exception) {
            Log.w(TAG, "fetchMusicHistory failed: ${e.message}", e)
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
            var response = postAuthorizedBrowse(browseId, cookie, visitorData, dataSyncId)
            var continuation = extractPlaylistContinuation(response)
            var parsed = parsePlaylistTracks(response)
            for (t in parsed) if (seen.add(t.id)) allTracks.add(t)
            var pages = 0
            while (!continuation.isNullOrBlank() && pages < 12 && allTracks.size < maxTracks) {
                pages++
                try {
                    response = postBrowseContinuation(continuation, cookie, visitorData, dataSyncId)
                    parsed = parsePlaylistTracks(response)
                    if (parsed.isEmpty()) break
                    var added = 0
                    for (t in parsed) if (seen.add(t.id)) { allTracks.add(t); added++ }
                    if (added == 0) break
                    continuation = extractPlaylistContinuation(response)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    Log.w(TAG, "fetchPlaylistTracks continuation failed: ${e.message}")
                    break
                }
            }
            Log.d(TAG, "fetchPlaylistTracks id=$playlistId result=${allTracks.size} pages=${pages + 1}")
            if (playlistId == "LM" && allTracks.isNotEmpty()) {
                PlaylistFetchCache.lmKey = cacheKey
                PlaylistFetchCache.lmSavedAtMs = System.currentTimeMillis()
                PlaylistFetchCache.lmTracks = allTracks
            }
            allTracks
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchPlaylistTracks failed: ${e.message}", e)
            emptyList()
        }
    }

    private fun responsiveAlbumHeaders(root: JsonElement): Sequence<JsonObject> = sequence {
        try {
            root.jsonObject["header"]?.jsonObject?.get("musicResponsiveHeaderRenderer")?.jsonObject?.let { yield(it) }
            val twoCol = root.jsonObject["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject
            twoCol?.get("tabs")?.jsonArray?.forEach { tab ->
                val contents = tab.jsonObject["tabRenderer"]?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray ?: return@forEach
                for (section in contents) {
                    section.jsonObject["musicResponsiveHeaderRenderer"]?.jsonObject?.let { yield(it) }
                }
            }
            val singleCol = root.jsonObject["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject
            singleCol?.get("tabs")?.jsonArray?.forEach { tab ->
                val contents = tab.jsonObject["tabRenderer"]?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray ?: return@forEach
                for (section in contents) {
                    section.jsonObject["musicResponsiveHeaderRenderer"]?.jsonObject?.let { yield(it) }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    private fun extractResponsiveHeaderButtonPlaylistId(root: JsonElement): String? {
        for (h in responsiveAlbumHeaders(root)) {
            h["buttons"]?.jsonArray?.forEach { b ->
                val ep = b.jsonObject["musicPlayButtonRenderer"]?.jsonObject?.get("playNavigationEndpoint")?.jsonObject ?: return@forEach
                ep["watchEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.content?.let { return it }
                ep["watchPlaylistEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.content?.let { return it }
            }
        }
        return null
    }

    private fun parseResponsiveAlbumHeader(root: JsonElement, browseId: String, trackCount: Int): MusicAlbumItem? {
        for (h in responsiveAlbumHeaders(root)) {
            val title = h["title"]?.jsonObject?.get("runs")?.jsonArray
                ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
                ?.takeIf { it.isNotBlank() } ?: continue
            val subtitle = h["subtitle"]?.jsonObject?.get("runs")?.jsonArray
                ?.joinToString(" ") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" } ?: ""
            val straplineArtist = h["straplineTextOne"]?.jsonObject?.get("runs")?.jsonArray
                ?.let { extractArtistAndAlbumFromRuns(it).first }
                ?.takeIf { it.isNotBlank() }
                ?: com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(subtitle)
                    .ifBlank { subtitle }
            val thumb = h["thumbnail"]?.jsonObject?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content ?: ""
            return MusicAlbumItem(
                browseId = browseId,
                title = title,
                artist = straplineArtist,
                year = null,
                thumbnails = listOfNotNull(thumb.takeIf { it.isNotBlank() }),
                trackCount = trackCount
            )
        }
        return null
    }

    suspend fun fetchAlbumTracks(
        browseId: String,
        visitorData: String? = null,
        cookie: String? = null
    ): AlbumDetail? = withContext(Dispatchers.IO) {
        if (browseId.isBlank()) return@withContext null
        albumMemoryCache[browseId]?.let { return@withContext it }
        try {
            val response = postAuthorizedBrowse(browseId, cookie, visitorData, null)
            parseAlbumBrowse(response)?.let { parsed ->
                val full = parsed.copy(header = parsed.header.copy(browseId = browseId))
                if (albumMemoryCache.size > 50) albumMemoryCache.clear()
                albumMemoryCache[browseId] = full
                return@withContext full
            }
            val playlistId = extractResponsiveHeaderButtonPlaylistId(response) ?: return@withContext null
            val rawTracks = fetchPlaylistTracks(playlistId, cookie ?: "", visitorData, null)
            if (rawTracks.isEmpty()) return@withContext null
            val header = parseResponsiveAlbumHeader(response, browseId, rawTracks.size)
                ?: MusicAlbumItem(browseId, "", "", null, emptyList(), rawTracks.size)
            val enriched = rawTracks.map { track ->
                track.copy(
                    album = if (track.album.isBlank()) header.title else track.album,
                    artist = if ((track.artist.isBlank() || track.artist == "YouTube Music") && header.artist.isNotBlank()) header.artist else track.artist,
                    artworkUrl = if ((track.artworkUrl.isNullOrBlank() || track.artworkUrl.contains("hqdefault.jpg")) && header.thumbnails.isNotEmpty()) header.thumbnails.last() else track.artworkUrl
                )
            }
            val result = AlbumDetail(header = header, tracks = enriched)
            if (albumMemoryCache.size > 50) albumMemoryCache.clear()
            albumMemoryCache[browseId] = result
            result
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchAlbumTracks failed: ${e.message}", e)
            null
        }
    }

    internal fun parseAlbumBrowse(root: JsonElement): AlbumDetail? {
        return try {
            val obj = root.jsonObject
            val headerRenderer = obj["header"]?.jsonObject?.get("musicDetailHeaderRenderer")?.jsonObject
                ?: obj["header"]?.jsonObject?.get("musicImmersiveHeaderRenderer")?.jsonObject
                ?: obj["header"]?.jsonObject?.get("musicVisualHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicDetailHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicImmersiveHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicDetailHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicImmersiveHeaderRenderer")?.jsonObject

            val respHeader = if (headerRenderer == null) responsiveAlbumHeaders(root).firstOrNull() else null
            if (headerRenderer == null && respHeader == null) return null

            val title = (headerRenderer?.get("title") ?: respHeader?.get("title"))?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: respHeader?.get("title")?.jsonObject?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
                ?: return null
            val subtitle = (headerRenderer?.get("subtitle") ?: respHeader?.get("subtitle"))?.jsonObject
                ?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" } ?: ""
            val secondSubtitle = (headerRenderer?.get("secondSubtitle") ?: respHeader?.get("secondSubtitle"))?.jsonObject
                ?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" } ?: ""
            val strapline = respHeader?.get("straplineTextOne")?.jsonObject
                ?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" } ?: ""
            val body = typedSubtitleBody(subtitle)
            val year = body.lastOrNull()?.takeIf { typedYearRegex.matches(it) }
                ?: Regex("\\b(19\\d\\d|20\\d\\d)\\b").find(subtitle)?.value
            val countPart = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) }
                ?: secondSubtitle.takeIf { typedTrackCountRegex.containsMatchIn(it) }
            val artist = strapline.takeIf { it.isNotBlank() }
                ?: body.filter { it != year && it != countPart }.joinToString(" • ")
            val thumbObj = headerRenderer?.get("thumbnail")?.jsonObject ?: respHeader?.get("thumbnail")?.jsonObject
            val thumbArray = thumbObj?.get("croppedSquareThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
                ?: thumbObj?.get("musicThumbnailRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
            val thumbnails = thumbArray?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.content } ?: emptyList()
            val contents = obj["contents"]?.jsonObject
            val sections = mutableListOf<JsonArray>()
            contents?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.forEach { tab ->
                tab.jsonObject["tabRenderer"]?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            }
            contents?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.forEach { tab ->
                tab.jsonObject["tabRenderer"]?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            }
            contents?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("secondaryContents")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            contents?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            val tracks = mutableListOf<MediaTrack>()
            for (sectionArr in sections) {
                for (section in sectionArr) {
                    val shelfItems = section.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray
                        ?: section.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray
                    val items = shelfItems ?: continue
                    val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                    tracks.addAll(parseMusicShelfItems(JsonArray(filtered), ""))
                }
            }
            val enriched = tracks.map { track ->
                track.copy(
                    album = if (track.album.isBlank()) title else track.album,
                    artist = if ((track.artist.isBlank() || track.artist == "YouTube Music") && artist.isNotBlank()) artist else track.artist,
                    artworkUrl = if ((track.artworkUrl.isNullOrBlank() || track.artworkUrl.contains("hqdefault.jpg")) && thumbnails.isNotEmpty()) thumbnails.last() else track.artworkUrl
                )
            }
            AlbumDetail(
                header = MusicAlbumItem(
                    browseId = "",
                    title = title,
                    artist = artist,
                    year = year,
                    thumbnails = thumbnails,
                    trackCount = countPart?.let { typedTrackCount(listOf(it)) } ?: enriched.size
                ),
                tracks = enriched
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseAlbumBrowse error: ${e.message}")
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

    private fun extractArtistText(node: JsonObject?): String? {
        if (node == null) return null
        node["simpleText"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return node["runs"]?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractHeaderStats(headerRenderer: JsonObject): Pair<String?, String?> {
        val candidates = mutableListOf<String>()
        fun addTextParts(raw: String?) {
            if (raw.isNullOrBlank()) return
            val parts = raw.split("•", "·", "\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size > 1) {
                candidates.addAll(parts)
            } else {
                candidates.add(raw.trim())
            }
        }
        addTextParts(extractArtistText(headerRenderer["subtitle"]?.jsonObject))
        addTextParts(extractArtistText(headerRenderer["secondSubtitle"]?.jsonObject))
        val subButton = headerRenderer["subscriptionButton"]?.jsonObject
            ?.get("subscribeButtonRenderer")?.jsonObject
        if (subButton != null) {
            addTextParts(extractArtistText(subButton["longSubscriberCountText"]?.jsonObject))
            addTextParts(extractArtistText(subButton["subscriberCountText"]?.jsonObject))
            addTextParts(extractArtistText(subButton["shortSubscriberCountText"]?.jsonObject))
        }

        var subscriberText: String? = null
        var monthlyListenersText: String? = null
        for (candidate in candidates) {
            val norm = ArtistReleaseClassifier.normalize(candidate)
            if (monthlyListenersText == null &&
                (norm.contains("oyente") || norm.contains("listener") || norm.contains("mensual") || norm.contains("monthly"))
            ) {
                monthlyListenersText = candidate
            } else if (subscriberText == null &&
                (norm.contains("suscriptor") || norm.contains("subscriber") || norm.contains("seguidor"))
            ) {
                subscriberText = candidate
            }
        }
        return subscriberText to monthlyListenersText
    }

    private fun extractHeaderChannelId(headerRenderer: JsonObject, fallbackBrowseId: String): String? {
        val fromSubButton = headerRenderer["subscriptionButton"]?.jsonObject
            ?.get("subscribeButtonRenderer")?.jsonObject
            ?.get("channelId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("UC") }
        if (fromSubButton != null) return fromSubButton

        val fromHeaderNav = headerRenderer["navigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("UC") }
        if (fromHeaderNav != null) return fromHeaderNav

        return fallbackBrowseId.takeIf { it.startsWith("UC") }
    }

    private fun extractHeaderRadioPlaylistId(headerRenderer: JsonObject): String? {
        val startRadio = headerRenderer["startRadioButton"]?.jsonObject ?: return null
        val nav = startRadio["buttonRenderer"]?.jsonObject?.get("navigationEndpoint")?.jsonObject
            ?: startRadio["navigationEndpoint"]?.jsonObject
            ?: return null
        return nav["watchPlaylistEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: nav["watchEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
    }

    private fun extractHeaderAvatarUrl(headerRenderer: JsonObject): String? {
        val foreground = headerRenderer["foregroundThumbnail"]?.jsonObject
            ?.get("musicThumbnailRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject
            ?.get("thumbnails")?.jsonArray
            ?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }
            ?.lastOrNull()
        return typedRendererThumbnails(headerRenderer).lastOrNull()
            ?: foreground
            ?: headerRenderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                ?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }?.lastOrNull()
            ?: headerRenderer["thumbnails"]?.jsonArray
                ?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }?.lastOrNull()
    }

    internal fun parseArtistBrowse(root: JsonElement, browseId: String = ""): ArtistPage? {
        return try {
            val obj = root.jsonObject
            val headerRenderer = obj["header"]?.jsonObject?.get("musicImmersiveHeaderRenderer")?.jsonObject
                ?: obj["header"]?.jsonObject?.get("musicVisualHeaderRenderer")?.jsonObject
                ?: obj["header"]?.jsonObject?.get("musicDetailHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicImmersiveHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicVisualHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicDetailHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicImmersiveHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicVisualHeaderRenderer")?.jsonObject
                ?: obj["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("header")?.jsonObject?.get("musicDetailHeaderRenderer")?.jsonObject
                ?: return null
            val name = extractArtistText(headerRenderer["title"]?.jsonObject) ?: return null
            val avatarUrl = extractHeaderAvatarUrl(headerRenderer)
            val (subscriberText, monthlyListenersText) = extractHeaderStats(headerRenderer)
            val channelId = extractHeaderChannelId(headerRenderer, browseId)
            val radioPlaylistId = extractHeaderRadioPlaylistId(headerRenderer)

            val contents = obj["contents"]?.jsonObject
            val sections = mutableListOf<JsonArray>()
            contents?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.forEach { tab ->
                tab.jsonObject["tabRenderer"]?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            }
            contents?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.forEach { tab ->
                tab.jsonObject["tabRenderer"]?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            }
            contents?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("secondaryContents")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }
            contents?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.let { sections.add(it) }

            val topSongs = mutableListOf<MediaTrack>()
            val releases = mutableListOf<ArtistRelease>()
            var topSongsPlaylistId: String? = null
            var topSongsSectionTitle: String? = null

            for (sectionArr in sections) {
                for (section in sectionArr) {
                    val shelf = section.jsonObject["musicShelfRenderer"]?.jsonObject
                        ?: section.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject
                    if (shelf != null) {
                        if (topSongsSectionTitle == null) {
                            topSongsSectionTitle = extractArtistText(shelf["title"]?.jsonObject)
                        }
                        val playlistId = shelf["bottomEndpoint"]?.jsonObject
                            ?.get("browseEndpoint")?.jsonObject
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                            ?: shelf["title"]?.jsonObject
                                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                                ?.get("navigationEndpoint")?.jsonObject
                                ?.get("browseEndpoint")?.jsonObject
                                ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        if (!playlistId.isNullOrBlank() && topSongsPlaylistId == null) {
                            topSongsPlaylistId = playlistId
                        }
                        val shelfItems = shelf["contents"]?.jsonArray
                        shelfItems?.let { items ->
                            val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                            topSongs.addAll(parseMusicShelfItems(JsonArray(filtered), ""))
                        }
                    }
                    val carousel = section.jsonObject["musicCarouselShelfRenderer"]?.jsonObject
                    if (carousel != null) {
                        val sectionTitle = extractArtistText(
                            carousel["header"]?.jsonObject
                                ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                                ?.get("title")?.jsonObject
                        ).orEmpty()
                        carousel["contents"]?.jsonArray?.forEach { item ->
                            val itemObj = item.jsonObject
                            val renderer = itemObj["musicTwoRowItemRenderer"]?.jsonObject ?: return@forEach
                            val nav = renderer["navigationEndpoint"]?.jsonObject ?: return@forEach
                            if (nav.containsKey("watchEndpoint") || nav.containsKey("watchPlaylistEndpoint")) return@forEach
                            val itemBrowseId = nav["browseEndpoint"]?.jsonObject
                                ?.get("browseId")?.jsonPrimitive?.contentOrNull ?: return@forEach
                            if (!itemBrowseId.startsWith("MPRE")) return@forEach
                            val album = parseCarouselAlbumItem(itemObj, name) ?: return@forEach
                            val rawSubtitle = typedRendererSubtitle(renderer)
                            val kind = ArtistReleaseClassifier.classify(sectionTitle, rawSubtitle)
                            releases.add(
                                ArtistRelease(
                                    album = album,
                                    kind = kind,
                                    sectionTitle = sectionTitle
                                )
                            )
                        }
                    }
                }
            }

            ArtistPage(
                browseId = browseId.ifBlank { channelId.orEmpty() },
                name = name,
                avatarUrl = avatarUrl,
                subscriberText = subscriberText,
                monthlyListenersText = monthlyListenersText,
                channelId = channelId,
                topSongsPlaylistId = topSongsPlaylistId,
                radioPlaylistId = radioPlaylistId,
                topSongsSectionTitle = topSongsSectionTitle,
                topSongs = ArtistReleaseClassifier.normalizeTopSongs(topSongs, ArtistLoader.MAX_TOP_SONGS),
                releases = ArtistReleaseClassifier.dedupeReleases(releases)
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseArtistBrowse error: ${e.message}")
            null
        }
    }

    private fun parseCarouselAlbumItem(obj: JsonObject, fallbackArtist: String): MusicAlbumItem? {
        return try {
            val renderer = obj["musicTwoRowItemRenderer"]?.jsonObject ?: return null
            val browseId = renderer["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.content
                ?.takeIf { it.startsWith("MPRE") } ?: return null
            val title = typedRendererTitle(renderer) ?: return null
            val body = typedSubtitleBody(typedRendererSubtitle(renderer))
            val year = body.lastOrNull()?.takeIf { typedYearRegex.matches(it) }
            val countPart = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) }
            val artist = body.filter { it != year && it != countPart }.joinToString(" • ").ifBlank { fallbackArtist }
            MusicAlbumItem(
                browseId = browseId,
                title = title,
                artist = artist,
                year = year,
                thumbnails = typedRendererThumbnails(renderer),
                trackCount = countPart?.let { typedTrackCount(listOf(it)) }
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun extractPlaylistContinuation(response: JsonElement): String? {
        try {
            response.jsonObject["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.let { two ->
                two["secondaryContents"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.forEach { sec ->
                    val shelf = sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject
                        ?: sec.jsonObject["musicShelfRenderer"]?.jsonObject ?: return@forEach
                    shelf["continuations"]?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    shelf["contents"]?.jsonArray?.let { contentsArr ->
                        findLastContinuationToken(contentsArr)?.let { return it }
                    }
                }
                two["secondaryContents"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                two["secondaryContents"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.forEach { sec ->
                    sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
            response.jsonObject["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject?.let { sec ->
                sec["continuations"]?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                sec["contents"]?.jsonArray?.forEach { item ->
                    item.jsonObject["musicShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    item.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                    item.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
            response.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
                cont["musicPlaylistShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["musicShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["sectionListContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                cont["musicPlaylistShelfContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                cont["musicShelfContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                cont["sectionListContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { secArr ->
                    secArr.forEach { sec ->
                        sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { findLastContinuationToken(it)?.let { t -> return t } }
                        sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
            response.jsonObject["onResponseReceivedActions"]?.jsonArray?.forEach { action ->
                val items = action.jsonObject["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray ?: return@forEach
                findLastContinuationToken(items)?.let { return it }
                items.forEach { el ->
                    el.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
            response.jsonObject["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
        } catch (_: Exception) {}
        return null
    }

    private fun parsePlaylistTracks(response: JsonElement): List<MediaTrack> {
        val tracks = mutableListOf<MediaTrack>()
        try {
            val twoColumn = response.jsonObject["contents"]
                ?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject
            val contentsArr = twoColumn
                ?.get("secondaryContents")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray
                ?: twoColumn
                    ?.get("tabs")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray
                ?: response.jsonObject["contents"]?.jsonObject
                    ?.get("singleColumnBrowseResultsRenderer")?.jsonObject
                    ?.get("tabs")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray

            if (contentsArr != null) {
                for (section in contentsArr) {
                    val items = section.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray
                        ?: section.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray
                        ?: section.jsonObject["itemSectionRenderer"]?.jsonObject?.get("contents")?.jsonArray
                        ?: continue
                    val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                    tracks.addAll(parseMusicShelfItems(JsonArray(filtered), ""))
                }
                if (tracks.isNotEmpty()) return tracks.distinctBy { it.id }
            }
            response.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
                val shelfCont = cont["musicPlaylistShelfContinuation"]?.jsonObject ?: cont["musicShelfContinuation"]?.jsonObject
                shelfCont?.get("contents")?.jsonArray?.let { arr ->
                    val filtered = arr.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                    tracks.addAll(parseMusicShelfItems(JsonArray(filtered), ""))
                    if (tracks.isNotEmpty()) return tracks.distinctBy { it.id }
                }
                cont["sectionListContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { secArr ->
                    for (sec in secArr) {
                        val items = sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray
                            ?: sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray ?: continue
                        val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                        tracks.addAll(parseMusicShelfItems(JsonArray(filtered), ""))
                    }
                    if (tracks.isNotEmpty()) return tracks.distinctBy { it.id }
                }
            }
            response.jsonObject["onResponseReceivedActions"]?.jsonArray?.forEach { action ->
                val items = action.jsonObject["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray ?: return@forEach
                val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                val parsed = parseMusicShelfItems(JsonArray(filtered), "")
                if (parsed.isNotEmpty()) tracks.addAll(parsed)
                items.forEach { el ->
                    el.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { sub ->
                        val f = sub.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                        tracks.addAll(parseMusicShelfItems(JsonArray(f), ""))
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parsePlaylistTracks error: ${e.message}")
        }
        return tracks.distinctBy { it.id }
    }

    suspend fun fetchForYouVideos(
        cookie: String,
        visitorData: String? = null,
        continuation: String? = null,
        dataSyncId: String? = null
    ): ForYouPage = browseWebGridFeed("FEwhat_to_watch", cookie, visitorData, continuation, dataSyncId)

    private suspend fun browseWebGridFeed(
        browseId: String,
        cookie: String,
        visitorData: String?,
        continuation: String?,
        dataSyncId: String? = null
    ): ForYouPage = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext ForYouPage(emptyList())
        try {
            val sapisidHash = buildSapisidHash(cookie, YT_ORIGIN)
            val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }

            val body = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", getClientHl())
                        put("gl", getClientGl())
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
            val response = httpClient.post("${YT_API_BASE}browse") {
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

            parseWebGridFeedResponse(response.jsonObject, isContinuation = continuation != null)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "browseWebGridFeed failed: ${e.message}", e)
            ForYouPage(emptyList())
        }
    }

    internal fun parseWebGridFeedResponse(root: JsonObject, isContinuation: Boolean): ForYouPage {
        val gridObj: JsonObject?
        val gridItems: JsonArray?
        val chips: List<YouTubeFeedChip>
        if (!isContinuation) {
            val grid = root["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject
                ?.get("richGridRenderer")?.jsonObject
            gridObj = grid
            gridItems = grid?.get("contents")?.jsonArray
            val chipArray = grid?.get("header")?.jsonObject
                ?.get("feedFilterChipBarRenderer")?.jsonObject
                ?.get("contents")?.jsonArray
            chips = parseFeedFilterChips(chipArray)
        } else {
            val actions = root["onResponseReceivedActions"]?.jsonArray.orEmpty()
            val appendAction = actions.firstNotNullOfOrNull {
                it.jsonObject["appendContinuationItemsAction"]?.jsonObject
            }
            val reloadAction = actions.firstNotNullOfOrNull { action ->
                val cmd = action.jsonObject["reloadContinuationItemsCommand"]?.jsonObject ?: return@firstNotNullOfOrNull null
                val slot = cmd["slot"]?.jsonPrimitive?.contentOrNull
                if (slot == null || slot == "RELOAD_CONTINUATION_SLOT_BODY") cmd else null
            }
            val actionObj = reloadAction ?: appendAction
            val actionItems = actionObj?.get("continuationItems")?.jsonArray
            val richCont = root["continuationContents"]?.jsonObject
                ?.get("richGridContinuation")?.jsonObject
            gridObj = actionObj ?: richCont
            gridItems = actionItems ?: richCont?.get("contents")?.jsonArray
            chips = emptyList()
        }
        val items = gridItems ?: JsonArray(emptyList())
        val tracks = parseRichGridItems(items).distinctBy { it.id }
        val shorts = parseRichSectionShorts(items).distinctBy { it.id }
        val nextContinuation = extractGridContinuation(gridObj, gridItems)
        return ForYouPage(
            tracks = tracks,
            continuation = nextContinuation,
            chips = chips,
            shorts = shorts
        )
    }

    private fun parseFeedFilterChips(chipArray: JsonArray?): List<YouTubeFeedChip> {
        if (chipArray == null) return emptyList()
        val seen = mutableSetOf<String>()
        val result = mutableListOf<YouTubeFeedChip>()
        for (item in chipArray) {
            val renderer = item.jsonObject["chipCloudChipRenderer"]?.jsonObject ?: continue
            val textObj = renderer["text"]?.jsonObject ?: continue
            val title = textObj["simpleText"]?.jsonPrimitive?.contentOrNull
                ?: textObj["runs"]?.jsonArray?.joinToString("") {
                    it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: ""
                }
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (!seen.add(cleanTitle)) continue
            val isSelected = renderer["isSelected"]?.jsonPrimitive?.booleanOrNull ?: false
            val token = renderer["navigationEndpoint"]?.jsonObject
                ?.get("continuationCommand")?.jsonObject
                ?.get("token")?.jsonPrimitive?.contentOrNull
            result.add(YouTubeFeedChip(title = cleanTitle, continuationToken = token, isSelected = isSelected))
        }
        return result
    }

    private fun parseRichSectionShorts(items: JsonArray): List<MediaTrack> {
        val shorts = mutableListOf<MediaTrack>()
        for (item in items) {
            val sectionContent = item.jsonObject["richSectionRenderer"]?.jsonObject
                ?.get("content")?.jsonObject ?: continue
            val richShelfItems = sectionContent["richShelfRenderer"]?.jsonObject
                ?.get("contents")?.jsonArray.orEmpty()
            for (shelfItem in richShelfItems) {
                val content = shelfItem.jsonObject["richItemRenderer"]?.jsonObject
                    ?.get("content")?.jsonObject ?: shelfItem.jsonObject
                val shortTrack = content["shortsLockupViewModel"]?.jsonObject?.let { parseShortsLockupViewModel(it) }
                    ?: content["reelItemRenderer"]?.jsonObject?.let { parseReelItemRenderer(it) }
                if (shortTrack != null) shorts.add(shortTrack)
            }
            val reelShelfItems = sectionContent["reelShelfRenderer"]?.jsonObject
                ?.get("items")?.jsonArray.orEmpty()
            for (reelItem in reelShelfItems) {
                val obj = reelItem.jsonObject
                val shortTrack = obj["shortsLockupViewModel"]?.jsonObject?.let { parseShortsLockupViewModel(it) }
                    ?: obj["reelItemRenderer"]?.jsonObject?.let { parseReelItemRenderer(it) }
                if (shortTrack != null) shorts.add(shortTrack)
            }
        }
        return shorts
    }

    private fun parseShortsLockupViewModel(lockup: JsonObject): MediaTrack? {
        return try {
            val videoId = lockup["onTap"]?.jsonObject
                ?.get("innertubeCommand")?.jsonObject
                ?.get("reelWatchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.length == 11 }
                ?: return null
            val overlay = lockup["overlayMetadata"]?.jsonObject
            val title = overlay?.get("primaryText")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: lockup["accessibilityText"]?.jsonPrimitive?.contentOrNull
                ?: return null
            val viewText = overlay?.get("secondaryText")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
            val thumbnail = lockup["thumbnail"]?.jsonObject
                ?.get("sources")?.jsonArray
                ?.maxByOrNull { it.jsonObject["width"]?.jsonPrimitive?.intOrNull ?: 0 }
                ?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            MediaTrack(
                id = videoId,
                title = title,
                artist = "Shorts",
                artworkUrl = thumbnail,
                isLocal = false,
                mediaType = MediaType.STREAM_VIDEO,
                videoId = videoId,
                viewCountText = viewText,
                isVideoItem = true,
                isShort = true
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parseReelItemRenderer(renderer: JsonObject): MediaTrack? {
        return try {
            val videoId = renderer["videoId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.length == 11 } ?: return null
            val title = renderer["headline"]?.jsonObject
                ?.get("simpleText")?.jsonPrimitive?.contentOrNull ?: return null
            val viewText = renderer["viewCountText"]?.jsonObject
                ?.get("simpleText")?.jsonPrimitive?.contentOrNull
            val thumbnail = renderer["thumbnail"]?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            MediaTrack(
                id = videoId,
                title = title,
                artist = "Shorts",
                artworkUrl = thumbnail,
                isLocal = false,
                mediaType = MediaType.STREAM_VIDEO,
                videoId = videoId,
                viewCountText = viewText,
                isVideoItem = true,
                isShort = true
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parseRichGridItems(items: JsonArray): List<MediaTrack> {
        val tracks = mutableListOf<MediaTrack>()
        for (item in items) {
            val content = item.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject
            val videoRenderer = content?.get("videoRenderer")?.jsonObject
                ?: item.jsonObject["videoRenderer"]?.jsonObject
                ?: item.jsonObject["itemSectionRenderer"]?.jsonObject
                    ?.get("contents")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("videoRenderer")?.jsonObject
            val track = videoRenderer?.let { parseVideoRenderer(it) }

                ?: content?.get("lockupViewModel")?.jsonObject?.let { parseLockupViewModel(it) }
            if (track != null) tracks.add(track)
        }
        return tracks
    }

    private fun extractGridContinuation(gridObj: JsonObject?, items: JsonArray?): String? {

        for (item in items?.asReversed() ?: emptyList()) {
            val cir = item.jsonObject["continuationItemRenderer"]?.jsonObject
                ?: item.jsonObject["richItemRenderer"]?.jsonObject
                    ?.get("content")?.jsonObject?.get("continuationItemRenderer")?.jsonObject
                ?: continue
            val token = cir["continuationEndpoint"]?.jsonObject?.get("continuationCommand")?.jsonObject
                ?.get("token")?.jsonPrimitive?.content
                ?: cir["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.content
                ?: cir["gridContinuation"]?.jsonObject?.get("continuation")?.jsonPrimitive?.content
                ?: cir["button"]?.jsonObject?.get("buttonRenderer")?.jsonObject
                    ?.get("command")?.jsonObject?.get("continuationCommand")?.jsonObject
                    ?.get("token")?.jsonPrimitive?.content
            if (token != null) return token
        }
        return gridObj?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content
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
            val sapisidHash = buildSapisidHash(cookie, YT_ORIGIN)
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
                                put("hl", getClientHl())
                                put("gl", getClientGl())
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
                    val feResponse = httpClient.post("${YT_API_BASE}browse") {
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
                    val (parsedChannels, nextToken) = parseFEChannelsResponse(feResponse.jsonObject)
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
                            put("hl", getClientHl())
                            put("gl", getClientGl())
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
                val response = httpClient.post("${YT_API_BASE}guide") {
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
                parseAccountChannels(response).forEach { ch ->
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
            Log.d(TAG, "fetchAccountSubscriptions result=${channels.size}")
            channels
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchAccountSubscriptions failed: ${e.message}", e)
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
            val sapisidHash = buildSapisidHash(cookie, YT_ORIGIN) ?: return@withContext false
            val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
            val endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe"
            val body = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", getClientHl())
                        put("gl", getClientGl())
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
            val response = httpClient.post("${YT_API_BASE}$endpoint") {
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
            Log.w(TAG, "setChannelSubscribed failed: ${e.message}")
            false
        }
    }

    suspend fun setVideoRating(
        videoId: String,
        rating: String,
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (cookie.isBlank() || videoId.isBlank()) return@withContext false
        try {
            val sapisidHash = buildSapisidHash(cookie, YT_ORIGIN) ?: return@withContext false
            val cleanSyncId = dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
            val endpoint = when (rating.uppercase()) {
                "LIKE" -> "like/like"
                "DISLIKE" -> "like/dislike"
                else -> "like/removelike"
            }
            val body = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", getClientHl())
                        put("gl", getClientGl())
                        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    }
                    if (cleanSyncId != null) {
                        putJsonObject("user") {
                            put("onBehalfOfUser", cleanSyncId)
                            put("lockedSafetyMode", false)
                        }
                    }
                }
                putJsonObject("target") { put("videoId", videoId) }
            }
            val response = httpClient.post("${YT_API_BASE}$endpoint") {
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
            Log.w(TAG, "setVideoRating failed: ${e.message}")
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
                        put("hl", getClientHl())
                        put("gl", getClientGl())
                    }
                }
                put("target", buildJsonObject { put("videoId", videoId) })
            }
            val response = httpClient.post("${YTM_API_BASE}like/${if (liked) "like" else "removelike"}") {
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
                    buildSapisidHash(cookie)?.let { append("Authorization", it) }
                }
                setBody(body)
            }
            if (!response.status.isSuccess()) {
                Log.w(TAG, "setLikedVideo failed: ${response.status} body=${response.bodyAsText().take(300)}")
                return@withContext false
            }
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "setLikedVideo failed: ${e.message}")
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
                        put("hl", getClientHl())
                        put("gl", getClientGl())
                        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    }
                }
                put("title", title)
                put("privacyStatus", "PRIVATE")
            }
            val response = httpClient.post("${YTM_API_BASE}playlist/create") {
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
                    buildSapisidHash(cookie)?.let { append("Authorization", it) }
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
            Log.w(TAG, "createYTMPlaylist failed: ${e.message}")
            null
        }
    }

    private suspend fun addVideosToYTMPlaylist(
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
                        put("hl", getClientHl())
                        put("gl", getClientGl())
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
            val response = httpClient.post("${YTM_API_BASE}browse/edit_playlist") {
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
                    buildSapisidHash(cookie)?.let { append("Authorization", it) }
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

    internal fun parseAccountChannels(response: JsonElement): List<TSukiAccountChannel> {
        val channels = mutableListOf<TSukiAccountChannel>()
        try {
            val sections = response.jsonObject["items"]?.jsonArray ?: return emptyList()
            for (section in sections) {
                val sectionObj = section.jsonObject["guideSectionRenderer"]?.jsonObject
                    ?: section.jsonObject["guideSubscriptionsSectionRenderer"]?.jsonObject
                    ?: continue
                val sectionItems = sectionObj["items"]?.jsonArray ?: continue
                for (entry in sectionItems) {
                    val entryObj = entry.jsonObject
                    val direct = entryObj["guideEntryRenderer"]?.jsonObject
                    if (direct != null) {
                        parseGuideEntryChannel(direct)?.let { channels.add(it) }
                    }
                    val collapsible = entryObj["guideCollapsibleEntryRenderer"]?.jsonObject
                    if (collapsible != null) {
                        parseGuideEntryChannel(collapsible)?.let { channels.add(it) }
                        collapsible["expandableItems"]?.jsonArray?.forEach { subEntry ->
                            val subRenderer = subEntry.jsonObject["guideEntryRenderer"]?.jsonObject
                            if (subRenderer != null) {
                                parseGuideEntryChannel(subRenderer)?.let { channels.add(it) }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseAccountChannels error: ${e.message}")
        }
        return channels.distinctBy { it.channelId }
    }

    private fun parseGuideEntryChannel(renderer: JsonObject): TSukiAccountChannel? {
        val channelId = renderer["navigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("UC") } ?: return null
        val title = renderer["formattedTitle"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
            ?: renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?: renderer["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
            ?: return null
        val rawAvatar = renderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
            ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""
        val avatar = if (rawAvatar.startsWith("//")) "https:$rawAvatar" else rawAvatar
        return TSukiAccountChannel(channelId, title, avatar)
    }

    internal fun parseFEChannelsResponse(root: JsonObject): Pair<List<TSukiAccountChannel>, String?> {
        val channels = mutableListOf<TSukiAccountChannel>()
        var continuation: String? = null

        fun parseChannelRenderer(renderer: JsonObject) {
            val channelId = renderer["channelId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("UC") } ?: return
            val title = renderer["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                ?: renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                    ?.takeIf { it.isNotBlank() }
                ?: return
            val rawAvatar = renderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""
            val avatar = if (rawAvatar.startsWith("//")) "https:$rawAvatar" else rawAvatar
            channels.add(TSukiAccountChannel(channelId, title, avatar))
        }

        fun scanItems(items: JsonArray?) {
            if (items == null) return
            for (item in items) {
                val obj = item.jsonObject
                obj["channelRenderer"]?.jsonObject?.let { parseChannelRenderer(it) }
                obj["gridChannelRenderer"]?.jsonObject?.let { parseChannelRenderer(it) }
                obj["continuationItemRenderer"]?.jsonObject?.let { cir ->
                    val token = cir["continuationEndpoint"]?.jsonObject
                        ?.get("continuationCommand")?.jsonObject
                        ?.get("token")?.jsonPrimitive?.contentOrNull
                    if (token != null) continuation = token
                }
                obj["itemSectionRenderer"]?.jsonObject?.let { isr ->
                    scanItems(isr["contents"]?.jsonArray)
                }
                obj["shelfRenderer"]?.jsonObject?.get("content")?.jsonObject?.let { sc ->
                    scanItems(sc["expandedShelfContentsRenderer"]?.jsonObject?.get("items")?.jsonArray)
                    scanItems(sc["gridRenderer"]?.jsonObject?.get("items")?.jsonArray)
                }
            }
        }

        val tabs = root["contents"]?.jsonObject
            ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray.orEmpty()
        for (tab in tabs) {
            val sectionList = tab.jsonObject["tabRenderer"]?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject
            scanItems(sectionList?.get("contents")?.jsonArray)
        }

        root["onResponseReceivedActions"]?.jsonArray.orEmpty().forEach { action ->
            val appendItems = action.jsonObject["appendContinuationItemsAction"]?.jsonObject
                ?.get("continuationItems")?.jsonArray
            scanItems(appendItems)
        }

        val contContents = root["continuationContents"]?.jsonObject
        scanItems(contContents?.get("itemSectionContinuation")?.jsonObject?.get("contents")?.jsonArray)
        scanItems(contContents?.get("sectionListContinuation")?.jsonObject?.get("contents")?.jsonArray)

        if (continuation == null) {
            continuation = contContents?.get("itemSectionContinuation")?.jsonObject
                ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("nextContinuationData")?.jsonObject
                ?.get("continuation")?.jsonPrimitive?.contentOrNull
        }

        return channels.distinctBy { it.channelId } to continuation
    }

    private fun parseMusicSearchResults(root: JsonElement): List<MediaTrack> {
        val tracks = mutableListOf<MediaTrack>()
        try {
            val tabs = root.jsonObject["contents"]?.jsonObject
                ?.get("tabbedSearchResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
                ?: root.jsonObject["contents"]?.jsonObject
                    ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                    ?.get("tabs")?.jsonArray
                ?: JsonArray(emptyList())

            val tabRenderer = tabs.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject
            val sectionListRenderer = tabRenderer?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject
            val contents = sectionListRenderer?.get("contents")?.jsonArray ?: JsonArray(emptyList())

            for (section in contents) {
                val musicShelf = section.jsonObject["musicShelfRenderer"]?.jsonObject
                    ?: section.jsonObject["musicCardShelfRenderer"]?.jsonObject
                val items = musicShelf?.get("contents")?.jsonArray ?: continue
                for (item in items) {
                    val renderer = item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                        ?: item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                        ?: continue
                    val track = parseMusicRenderer(renderer, "Search")
                    if (track != null) tracks.add(track)
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseMusicSearchResults error: ${e.message}")
        }
        return tracks
    }

    internal fun parseMusicSearchPage(root: JsonElement, filter: MusicSearchFilter): MusicSearchPage {
        val rawTyped = mutableListOf<MusicSearchResult>()
        var nextContinuation: String? = null
        try {
            val rootObj = root.jsonObject
            val tabs = rootObj["contents"]?.jsonObject
                ?.get("tabbedSearchResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
                ?: rootObj["contents"]?.jsonObject
                    ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                    ?.get("tabs")?.jsonArray

            if (tabs != null) {
                val sectionList = tabs.firstOrNull()?.jsonObject
                    ?.get("tabRenderer")?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject
                val sections = sectionList?.get("contents")?.jsonArray.orEmpty()
                for (section in sections) {
                    val obj = section.jsonObject
                    val shelf = obj["musicShelfRenderer"]?.jsonObject
                        ?: obj["musicCardShelfRenderer"]?.jsonObject
                    if (shelf != null) {
                        val shelfItems = shelf["contents"]?.jsonArray.orEmpty()
                        collectTypedMusicRenderers(shelfItems, rawTyped)
                        if (nextContinuation == null) {
                            nextContinuation = extractNextContinuationDataToken(shelf["continuations"]?.jsonArray)
                        }
                    }
                    if (nextContinuation == null) {
                        nextContinuation = extractContinuationItemToken(obj)
                    }
                }
                if (nextContinuation == null) {
                    nextContinuation = extractNextContinuationDataToken(sectionList?.get("continuations")?.jsonArray)
                }
            }

            val contContents = rootObj["continuationContents"]?.jsonObject
            if (contContents != null) {
                val shelfCont = contContents["musicShelfContinuation"]?.jsonObject
                if (shelfCont != null) {
                    collectTypedMusicRenderers(shelfCont["contents"]?.jsonArray.orEmpty(), rawTyped)
                    nextContinuation = extractNextContinuationDataToken(shelfCont["continuations"]?.jsonArray)
                }
                val secCont = contContents["sectionListContinuation"]?.jsonObject
                if (secCont != null) {
                    for (section in secCont["contents"]?.jsonArray.orEmpty()) {
                        val obj = section.jsonObject
                        val shelf = obj["musicShelfRenderer"]?.jsonObject
                            ?: obj["musicCardShelfRenderer"]?.jsonObject
                        if (shelf != null) {
                            collectTypedMusicRenderers(shelf["contents"]?.jsonArray.orEmpty(), rawTyped)
                            if (nextContinuation == null) {
                                nextContinuation = extractNextContinuationDataToken(shelf["continuations"]?.jsonArray)
                            }
                        }
                    }
                    if (nextContinuation == null) {
                        nextContinuation = extractNextContinuationDataToken(secCont["continuations"]?.jsonArray)
                    }
                }
            }

            val commands = rootObj["onResponseReceivedCommands"]?.jsonArray
                ?: rootObj["onResponseReceivedActions"]?.jsonArray
            if (commands != null) {
                for (cmd in commands) {
                    val append = cmd.jsonObject["appendContinuationItemsAction"]?.jsonObject ?: continue
                    val items = append["continuationItems"]?.jsonArray.orEmpty()
                    collectTypedMusicRenderers(items, rawTyped)
                    for (item in items) {
                        val tok = extractContinuationItemToken(item.jsonObject)
                        if (tok != null) nextContinuation = tok
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }

        val merged = SearchResultPolicy.mergeTypedResults(listOf(filter to rawTyped))
        return MusicSearchPage(
            filter = filter,
            songs = merged.songs,
            albums = merged.albums,
            artists = merged.artists,
            playlists = merged.playlists,
            continuation = nextContinuation
        )
    }

    private fun collectTypedMusicRenderers(items: List<JsonElement>, out: MutableList<MusicSearchResult>) {
        for (item in items) {
            val obj = item.jsonObject
            val renderer = obj["musicResponsiveListItemRenderer"]?.jsonObject
                ?: obj["musicTwoRowItemRenderer"]?.jsonObject
                ?: continue
            val parsed = parseMusicRendererTyped(renderer, "Search")
            if (parsed != null) out.add(parsed)
        }
    }

    private fun extractNextContinuationDataToken(continuations: JsonArray?): String? {
        if (continuations == null) return null
        for (entry in continuations) {
            val obj = entry.jsonObject
            val tok = obj["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                ?: obj["reloadContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
            if (!tok.isNullOrBlank()) return tok
        }
        return null
    }

    private fun extractContinuationItemToken(obj: JsonObject): String? {
        val cir = obj["continuationItemRenderer"]?.jsonObject ?: return null
        return cir["continuationEndpoint"]?.jsonObject
            ?.get("continuationCommand")?.jsonObject
            ?.get("token")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
    }

    internal fun parseVideoSearchPage(root: JsonElement): VideoSearchPage {
        val items = mutableListOf<VideoSearchItem>()
        var continuation: String? = null
        var didYouMean: String? = null
        try {
            val rootObj = root.jsonObject
            val sectionListContents = rootObj["contents"]?.jsonObject
                ?.get("twoColumnSearchResultsRenderer")?.jsonObject
                ?.get("primaryContents")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject
                ?.get("contents")?.jsonArray

            if (sectionListContents != null) {
                for (sec in sectionListContents) {
                    val secObj = sec.jsonObject
                    val itemSection = secObj["itemSectionRenderer"]?.jsonObject
                    if (itemSection != null) {
                        val contentArray = itemSection["contents"]?.jsonArray.orEmpty()
                        val suggestion = parseVideoSearchItemArray(contentArray, items)
                        if (didYouMean == null && suggestion != null) didYouMean = suggestion
                    }
                    val contTok = extractContinuationItemToken(secObj)
                    if (contTok != null) continuation = contTok
                }
            }

            val commands = rootObj["onResponseReceivedCommands"]?.jsonArray
            if (commands != null) {
                for (cmd in commands) {
                    val append = cmd.jsonObject["appendContinuationItemsAction"]?.jsonObject ?: continue
                    val contItems = append["continuationItems"]?.jsonArray.orEmpty()
                    for (entry in contItems) {
                        val entryObj = entry.jsonObject
                        val itemSection = entryObj["itemSectionRenderer"]?.jsonObject
                        if (itemSection != null) {
                            val suggestion = parseVideoSearchItemArray(
                                itemSection["contents"]?.jsonArray.orEmpty(),
                                items
                            )
                            if (didYouMean == null && suggestion != null) didYouMean = suggestion
                        } else {
                            parseSingleVideoSearchEntry(entryObj, items)?.let {
                                if (didYouMean == null) didYouMean = it
                            }
                        }
                        val contTok = extractContinuationItemToken(entryObj)
                        if (contTok != null) continuation = contTok
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }

        val deduped = SearchResultPolicy.deduplicateById(items) { it.stableKey }
        return VideoSearchPage(
            items = deduped,
            continuation = continuation,
            didYouMean = didYouMean
        )
    }

    private fun parseVideoSearchItemArray(
        contentArray: List<JsonElement>,
        out: MutableList<VideoSearchItem>
    ): String? {
        var didYouMean: String? = null
        for (entry in contentArray) {
            val suggestion = parseSingleVideoSearchEntry(entry.jsonObject, out)
            if (didYouMean == null && suggestion != null) didYouMean = suggestion
        }
        return didYouMean
    }

    private fun parseSingleVideoSearchEntry(
        obj: JsonObject,
        out: MutableList<VideoSearchItem>
    ): String? {
        obj["didYouMeanRenderer"]?.jsonObject?.let { dym ->
            val corrected = extractRunsOrSimpleText(dym["correctedQuery"]?.jsonObject)
            if (!corrected.isNullOrBlank()) return corrected
        }
        obj["showingResultsForRenderer"]?.jsonObject?.let { srf ->
            val corrected = extractRunsOrSimpleText(srf["correctedQuery"]?.jsonObject)
            if (!corrected.isNullOrBlank()) return corrected
        }
        obj["videoRenderer"]?.jsonObject?.let { vr ->
            val track = parseVideoRenderer(vr)
            if (track != null && !track.isShort && !track.videoId.isNullOrBlank()) {
                out.add(VideoSearchItem.Video(track))
            }
            return null
        }
        obj["channelRenderer"]?.jsonObject?.let { cr ->
            parseChannelRenderer(cr)?.let { out.add(VideoSearchItem.Channel(it)) }
            return null
        }
        obj["playlistRenderer"]?.jsonObject?.let { pr ->
            parsePlaylistRenderer(pr)?.let { out.add(VideoSearchItem.Playlist(it)) }
            return null
        }
        obj["lockupViewModel"]?.jsonObject?.let { lvm ->
            val contentType = lvm["contentType"]?.jsonPrimitive?.contentOrNull
            when (contentType) {
                "LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_PODCAST" -> {
                    parseLockupPlaylist(lvm)?.let { out.add(VideoSearchItem.Playlist(it)) }
                }
                else -> {
                    parseLockupViewModel(lvm)?.let { track ->
                        if (!track.isShort && !track.videoId.isNullOrBlank()) {
                            out.add(VideoSearchItem.Video(track))
                        }
                    }
                }
            }
            return null
        }
        return null
    }

    private fun extractRunsOrSimpleText(obj: JsonObject?): String? {
        if (obj == null) return null
        val runs = obj["runs"]?.jsonArray
        if (runs != null && runs.isNotEmpty()) {
            val joined = runs.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
            if (joined.isNotBlank()) return joined.trim()
        }
        return obj["simpleText"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseChannelRenderer(renderer: JsonObject): YouTubeExtractor.ChannelResult? {
        return try {
            val channelId = renderer["channelId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return null
            val name = extractRunsOrSimpleText(renderer["title"]?.jsonObject) ?: return null
            val rawAvatar = renderer["thumbnail"]?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull
            val avatar = when {
                rawAvatar == null -> null
                rawAvatar.startsWith("//") -> "https:$rawAvatar"
                else -> rawAvatar
            }
            val subText = extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
                ?.takeIf { it.contains("@") || it.contains("sub", ignoreCase = true) || it.contains("susc", ignoreCase = true) }
                ?: extractRunsOrSimpleText(renderer["subscriberCountText"]?.jsonObject)
            val videoText = extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
                ?.takeIf { it != subText }
            val description = extractRunsOrSimpleText(renderer["descriptionSnippet"]?.jsonObject)
            YouTubeExtractor.ChannelResult(
                channelId = channelId,
                name = name,
                avatarUrl = avatar,
                subscriberText = subText,
                videoCountText = videoText,
                description = description
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parsePlaylistRenderer(renderer: JsonObject): TSukiPlaylist? {
        return try {
            val playlistId = renderer["playlistId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return null
            val title = extractRunsOrSimpleText(renderer["title"]?.jsonObject) ?: return null
            val author = extractRunsOrSimpleText(renderer["shortBylineText"]?.jsonObject)
                ?: extractRunsOrSimpleText(renderer["longBylineText"]?.jsonObject)
            val videoCount = renderer["videoCount"]?.jsonPrimitive?.contentOrNull
                ?: extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
            val subtitleParts = listOfNotNull(
                author?.takeIf { it.isNotBlank() },
                videoCount?.takeIf { it.isNotBlank() }?.let { count ->
                    if (count.all { it.isDigit() }) "$count videos" else count
                }
            )
            val thumb = renderer["thumbnails"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull
                ?: renderer["thumbnail"]?.jsonObject
                    ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("url")?.jsonPrimitive?.contentOrNull
            TSukiPlaylist(
                id = playlistId,
                title = title,
                subtitle = subtitleParts.joinToString(" • "),
                thumbnailUrl = thumb
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parseLockupPlaylist(lockup: JsonObject): TSukiPlaylist? {
        return try {
            val playlistId = lockup["contentId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return null
            val meta = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
            val title = meta?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return null
            val metaTexts = meta["metadata"]?.jsonObject
                ?.get("contentMetadataViewModel")?.jsonObject
                ?.get("metadataRows")?.jsonArray.orEmpty()
                .flatMap { row -> row.jsonObject["metadataParts"]?.jsonArray.orEmpty() }
                .mapNotNull { part ->
                    part.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                        ?.trim()?.takeIf { it.isNotBlank() }
                }
            val contentImage = lockup["contentImage"]?.jsonObject
            val thumb = contentImage?.get("collectionThumbnailViewModel")?.jsonObject
                ?.get("primaryThumbnail")?.jsonObject
                ?.get("thumbnailViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
                ?.maxByOrNull { it.jsonObject["width"]?.jsonPrimitive?.intOrNull ?: 0 }
                ?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                ?: contentImage?.get("thumbnailViewModel")?.jsonObject
                    ?.get("image")?.jsonObject
                    ?.get("sources")?.jsonArray
                    ?.maxByOrNull { it.jsonObject["width"]?.jsonPrimitive?.intOrNull ?: 0 }
                    ?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            val badgeCount = contentImage?.get("collectionThumbnailViewModel")?.jsonObject
                ?.get("primaryThumbnail")?.jsonObject
                ?.get("thumbnailViewModel")?.jsonObject
                ?.get("overlays")?.jsonArray.orEmpty()
                .flatMap { ov ->
                    ov.jsonObject["thumbnailOverlayBadgeViewModel"]?.jsonObject
                        ?.get("thumbnailBadges")?.jsonArray.orEmpty()
                }
                .mapNotNull { b ->
                    b.jsonObject["thumbnailBadgeViewModel"]?.jsonObject
                        ?.get("text")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                }
                .firstOrNull()
            val subtitle = (metaTexts.take(2) + listOfNotNull(badgeCount))
                .distinct()
                .joinToString(" • ")
            TSukiPlaylist(
                id = playlistId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumb
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    internal fun parseTypedSearchResults(root: JsonElement): List<MusicSearchResult> {
        val results = mutableListOf<MusicSearchResult>()
        try {
            val tabs = root.jsonObject["contents"]?.jsonObject
                ?.get("tabbedSearchResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
                ?: root.jsonObject["contents"]?.jsonObject
                    ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                    ?.get("tabs")?.jsonArray
                ?: JsonArray(emptyList())

            val tabRenderer = tabs.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject
            val sectionListRenderer = tabRenderer?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject
            val contents = sectionListRenderer?.get("contents")?.jsonArray ?: JsonArray(emptyList())

            for (section in contents) {
                val musicShelf = section.jsonObject["musicShelfRenderer"]?.jsonObject
                    ?: section.jsonObject["musicCardShelfRenderer"]?.jsonObject
                val items = musicShelf?.get("contents")?.jsonArray ?: continue
                for (item in items) {
                    val renderer = item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                        ?: item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                        ?: continue
                    val typed = parseMusicRendererTyped(renderer, "Search")
                    if (typed != null) results.add(typed)
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseTypedSearchResults error: ${e.message}")
        }
        return results
    }

    private fun extractPlaylistFromRenderer(renderer: JsonObject): TSukiPlaylist? {
        val nav = renderer["navigationEndpoint"]?.jsonObject
        val navBrowseId = nav?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.content
            ?.takeIf {
                it.startsWith("VL") || it.startsWith("PL") || it.startsWith("RDCLAK") || it.startsWith("OLAK")
            }
        val navWatchPl = nav?.get("watchPlaylistEndpoint")?.jsonObject?.get("playlistId")?.jsonPrimitive?.content
        val overlayWatchPl = renderer["overlay"]?.jsonObject
            ?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("musicPlayButtonRenderer")?.jsonObject
            ?.get("playNavigationEndpoint")?.jsonObject
            ?.get("watchPlaylistEndpoint")?.jsonObject
            ?.get("playlistId")?.jsonPrimitive?.content
        val flexBrowseId = renderer["flexColumns"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("navigationEndpoint")?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.content
            ?.takeIf { it.startsWith("VL") || it.startsWith("PL") }

        val rawId = navBrowseId ?: navWatchPl ?: overlayWatchPl ?: flexBrowseId ?: return null
        val id = rawId.removePrefix("VL").trim()
        if (id.isBlank() || id == "LM") return null
        val title = typedRendererTitle(renderer) ?: return null
        val subtitle = typedRendererSubtitle(renderer).trim()
        val thumb = typedRendererThumbnails(renderer).lastOrNull()
        return TSukiPlaylist(id = id, title = title, subtitle = subtitle, thumbnailUrl = thumb)
    }

    private fun parseMusicPersonalizedFeed(root: JsonElement): MusicPersonalizedFeed {
        val sections = mutableListOf<TSukiFeedSection>()
        val explicitCommunity = mutableListOf<TSukiPlaylist>()
        val fallbackPlaylists = mutableListOf<TSukiPlaylist>()
        val artists = mutableListOf<MusicArtistItem>()
        val albums = mutableListOf<MusicAlbumItem>()
        var chips: List<MusicChip> = emptyList()
        var continuation: String? = null
        try {
            val rootObj = root.jsonObject
            val sectionListRenderer = rootObj["contents"]
                ?.jsonObject?.get("singleColumnBrowseResultsRenderer")
                ?.jsonObject?.get("tabs")
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("tabRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("sectionListRenderer")
                ?.jsonObject
            val contentsArr = sectionListRenderer?.get("contents")?.jsonArray
                ?: rootObj["contents"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray
                ?: rootObj["continuationContents"]?.jsonObject?.get("sectionListContinuation")?.jsonObject?.get("contents")?.jsonArray
            chips = extractMusicChips(sectionListRenderer)
            continuation = extractMusicContinuation(sectionListRenderer, contentsArr, rootObj)
            if (contentsArr != null) {
                for (item in contentsArr) {
                    val shelf = item.jsonObject["musicCarouselShelfRenderer"]?.jsonObject
                        ?: item.jsonObject["musicImmersiveCarouselShelfRenderer"]?.jsonObject
                        ?: item.jsonObject["musicShelfRenderer"]?.jsonObject
                        ?: continue
                    val title = shelf["header"]?.jsonObject
                        ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                        ?.get("title")?.jsonObject
                        ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
                        ?: shelf["header"]?.jsonObject
                            ?.get("musicImmersiveHeaderRenderer")?.jsonObject
                            ?.get("title")?.jsonObject
                            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("text")?.jsonPrimitive?.content
                        ?: shelf["title"]?.jsonObject
                            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("text")?.jsonPrimitive?.content
                        ?: "Recomendados"
                    val items = shelf["contents"]?.jsonArray ?: continue
                    val tracks = parseMusicShelfItems(items, title)
                    if (tracks.isNotEmpty()) sections.add(TSukiFeedSection(title, tracks))

                    val isCommunityShelf = title.contains("comunidad", ignoreCase = true) ||
                        title.contains("community", ignoreCase = true)
                    for (entry in items) {
                        val renderer = entry.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                            ?: entry.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                            ?: continue
                        when (val typed = parseMusicRendererTyped(renderer, title)) {
                            is MusicSearchResult.Artist -> {
                                if (typed.item.browseId.isNotBlank() && typed.item.name.isNotBlank()) {
                                    artists.add(typed.item)
                                }
                            }
                            is MusicSearchResult.Album -> {
                                if (typed.item.browseId.isNotBlank() && typed.item.title.isNotBlank()) {
                                    albums.add(typed.item)
                                }
                            }
                            else -> Unit
                        }
                        val pl = extractPlaylistFromRenderer(renderer) ?: continue
                        if (isCommunityShelf) {
                            explicitCommunity.add(pl)
                        } else if (!pl.id.startsWith("OLAK") && !pl.id.startsWith("MPRE")) {
                            fallbackPlaylists.add(pl)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseMusicPersonalizedFeed error: ${e.message}")
        }
        val community = (explicitCommunity.ifEmpty { fallbackPlaylists }).distinctBy { it.id }
        return MusicPersonalizedFeed(
            sections = sections,
            chips = chips,
            continuation = continuation,
            communityPlaylists = community,
            artists = artists.distinctBy { it.browseId },
            albums = albums.distinctBy { it.browseId }
        )
    }

    private fun parseMusicContinuationFeed(root: JsonElement): MusicPersonalizedFeed {
        val sections = mutableListOf<TSukiFeedSection>()
        val explicitCommunity = mutableListOf<TSukiPlaylist>()
        val fallbackPlaylists = mutableListOf<TSukiPlaylist>()
        val artists = mutableListOf<MusicArtistItem>()
        val albums = mutableListOf<MusicAlbumItem>()
        var continuation: String? = null
        try {
            val rootObj = root.jsonObject
            val cont = rootObj["continuationContents"]?.jsonObject?.get("sectionListContinuation")?.jsonObject
            val contentsArr = cont?.get("contents")?.jsonArray
            continuation = cont?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content
                ?: cont?.get("contents")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("musicCarouselShelfRenderer")?.jsonObject
                    ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content
            if (contentsArr != null) {
                for (item in contentsArr) {
                    val shelf = item.jsonObject["musicCarouselShelfRenderer"]?.jsonObject
                        ?: item.jsonObject["musicImmersiveCarouselShelfRenderer"]?.jsonObject
                        ?: item.jsonObject["musicShelfRenderer"]?.jsonObject
                        ?: continue
                    val title = shelf["header"]?.jsonObject
                        ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                        ?.get("title")?.jsonObject
                        ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
                        ?: shelf["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("text")?.jsonPrimitive?.content
                        ?: "Recomendados"
                    val items = shelf["contents"]?.jsonArray ?: continue
                    val tracks = parseMusicShelfItems(items, title)
                    if (tracks.isNotEmpty()) sections.add(TSukiFeedSection(title, tracks))

                    val isCommunityShelf = title.contains("comunidad", ignoreCase = true) ||
                        title.contains("community", ignoreCase = true)
                    for (entry in items) {
                        val renderer = entry.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                            ?: entry.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                            ?: continue
                        when (val typed = parseMusicRendererTyped(renderer, title)) {
                            is MusicSearchResult.Artist -> {
                                if (typed.item.browseId.isNotBlank() && typed.item.name.isNotBlank()) {
                                    artists.add(typed.item)
                                }
                            }
                            is MusicSearchResult.Album -> {
                                if (typed.item.browseId.isNotBlank() && typed.item.title.isNotBlank()) {
                                    albums.add(typed.item)
                                }
                            }
                            else -> Unit
                        }
                        val pl = extractPlaylistFromRenderer(renderer) ?: continue
                        if (isCommunityShelf) {
                            explicitCommunity.add(pl)
                        } else if (!pl.id.startsWith("OLAK") && !pl.id.startsWith("MPRE")) {
                            fallbackPlaylists.add(pl)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseMusicContinuationFeed error: ${e.message}")
        }
        val community = (explicitCommunity.ifEmpty { fallbackPlaylists }).distinctBy { it.id }
        return MusicPersonalizedFeed(
            sections = sections,
            chips = emptyList(),
            continuation = continuation,
            communityPlaylists = community,
            artists = artists.distinctBy { it.browseId },
            albums = albums.distinctBy { it.browseId }
        )
    }

    private fun extractMusicChips(sectionListRenderer: JsonObject?): List<MusicChip> {
        return try {
            val chipsArr = sectionListRenderer?.get("header")?.jsonObject
                ?.get("chipCloudRenderer")?.jsonObject?.get("chips")?.jsonArray ?: return emptyList()
            chipsArr.mapNotNull { chipEl ->
                val chipRenderer = chipEl.jsonObject["chipCloudChipRenderer"]?.jsonObject ?: return@mapNotNull null
                val title = chipRenderer["text"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content ?: return@mapNotNull null
                if (title.contains("podcast", ignoreCase = true)) return@mapNotNull null
                val navEndpoint = chipRenderer["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val params = navEndpoint?.get("params")?.jsonPrimitive?.content
                val browseId = navEndpoint?.get("browseId")?.jsonPrimitive?.content
                MusicChip(title = title, params = params, browseId = browseId)
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun extractMusicContinuation(sectionListRenderer: JsonObject?, contentsArr: JsonArray?, rootObj: JsonObject): String? {
        return try {
            sectionListRenderer?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content
                ?: sectionListRenderer?.get("contents")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("continuationItemRenderer")?.jsonObject?.get("continuationEndpoint")?.jsonObject
                    ?.get("continuationCommand")?.jsonObject?.get("token")?.jsonPrimitive?.content
                ?: rootObj["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject
                    ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject
                    ?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject
                    ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content
        } catch (_: Exception) { null }
    }

    private fun parseMusicHomeFeed(root: JsonElement): TSukiHomeFeed {
        val sections = mutableListOf<TSukiFeedSection>()
        try {
            val rootObj = root.jsonObject
            val contentsArr = rootObj["contents"]
                ?.jsonObject?.get("singleColumnBrowseResultsRenderer")
                ?.jsonObject?.get("tabs")
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("tabRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("sectionListRenderer")
                ?.jsonObject?.get("contents")
                ?.jsonArray
                ?: rootObj["contents"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray
                ?: rootObj["continuationContents"]?.jsonObject?.get("sectionListContinuation")?.jsonObject?.get("contents")?.jsonArray

            if (contentsArr != null) {
                for (item in contentsArr) {
                    val shelf = item.jsonObject["musicCarouselShelfRenderer"]?.jsonObject
                        ?: item.jsonObject["musicImmersiveCarouselShelfRenderer"]?.jsonObject
                        ?: item.jsonObject["musicShelfRenderer"]?.jsonObject
                        ?: continue
                    val title  = shelf["header"]?.jsonObject
                        ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                        ?.get("title")?.jsonObject
                        ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
                        ?: shelf["header"]?.jsonObject
                            ?.get("musicImmersiveHeaderRenderer")?.jsonObject
                            ?.get("title")?.jsonObject
                            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("text")?.jsonPrimitive?.content
                        ?: shelf["title"]?.jsonObject
                            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("text")?.jsonPrimitive?.content
                        ?: "Recomendados"
                    val items  = shelf["contents"]?.jsonArray ?: continue
                    val tracks = parseMusicShelfItems(items, title)
                    if (tracks.isNotEmpty()) sections.add(TSukiFeedSection(title, tracks))
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseMusicHomeFeed error: ${e.message}")
        }
        return TSukiHomeFeed(sections)
    }

    private fun parseMusicShelfItems(items: JsonArray, sectionTitle: String): List<MediaTrack> {
        val tracks = mutableListOf<MediaTrack>()
        for (item in items) {
            val renderer = item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                ?: item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                ?: continue
            val track = parseMusicRenderer(renderer, sectionTitle)
            if (track != null) tracks.add(track)
        }
        return tracks
    }

    private fun parseMusicRenderer(renderer: JsonObject, sectionTitle: String): MediaTrack? {
        return try {
            val title = renderer["title"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: renderer["flexColumns"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                    ?.get("text")?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content
                ?: return null

            val subtitleRuns = renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray
                ?: renderer["flexColumns"]?.jsonArray?.getOrNull(1)?.jsonObject
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                    ?.get("text")?.jsonObject
                    ?.get("runs")?.jsonArray
            val (resolvedArtist, resolvedAlbum) = extractArtistAndAlbumFromRuns(subtitleRuns)

            val videoId = findVideoId(renderer) ?: return null

            val thumbnail = renderer["thumbnailRenderer"]?.jsonObject
                ?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.content
                ?: renderer["thumbnail"]?.jsonObject
                    ?.get("musicThumbnailRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject
                    ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("url")?.jsonPrimitive?.content
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

            MediaTrack(
                id                = videoId,
                title             = title,
                artist            = resolvedArtist.ifBlank { "YouTube Music" },
                album             = resolvedAlbum ?: "",
                artworkUrl        = thumbnail,
                isLocal           = false,
                mediaType         = MediaType.STREAM_AUDIO,
                videoId           = videoId,
                isVideoItem       = false
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun extractArtistAndAlbumFromRuns(runs: JsonArray?): Pair<String, String?> {
        if (runs == null || runs.isEmpty()) return "" to null
        val artistRuns = mutableListOf<String>()
        val nonAlbumTexts = mutableListOf<String>()
        var albumText: String? = null
        for (el in runs) {
            val obj = el.jsonObject
            val text = obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (text.isEmpty()) continue
            val browse = obj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
            val browseId = browse?.get("browseId")?.jsonPrimitive?.content
            val pageType = browse?.get("browseEndpointContextSupportedConfigs")?.jsonObject
                ?.get("browseEndpointContextMusicConfig")?.jsonObject
                ?.get("pageType")?.jsonPrimitive?.content
            val isArtist = pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId?.startsWith("UC") == true
            val isAlbum = pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId?.startsWith("MPREb_") == true
            if (isArtist) {
                artistRuns.add(text)
            }
            if (isAlbum && albumText == null) {
                albumText = text
            }
            if (!isAlbum) {
                nonAlbumTexts.add(text)
            }
        }
        val artist = if (artistRuns.isNotEmpty()) {
            artistRuns.distinct().joinToString(", ")
        } else {
            val joined = nonAlbumTexts.joinToString(" ")
            com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(joined, albumText)
        }
        return artist to albumText
    }

    private fun findVideoId(obj: JsonObject): String? {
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

    private val typedVideoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    private val typedYearRegex = Regex("^\\d{4}$")
    private val typedTrackCountRegex = Regex("(\\d[\\d\\s.,]*)\\s*(canci|songs?|tracks?|temas?|t[ií]tulos?|videos?|chansons?|titres?|brani|tracce|musik)", RegexOption.IGNORE_CASE)
    private val typedLabelRegex = Regex("^(álbum|album|single|sencillo|ep|lp|compilation|recopilatorio|playlist|lista de reproducci[oó]n|artista|artist)$", RegexOption.IGNORE_CASE)

    internal fun parseMusicRendererTyped(renderer: JsonObject, sectionTitle: String): MusicSearchResult? {
        return try {
            val navEndpoint = renderer["navigationEndpoint"]?.jsonObject
            val directVideoId = navEndpoint?.get("watchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.content
                ?.takeIf { typedVideoIdRegex.matches(it) }
            if (directVideoId != null) {
                val track = parseMusicRenderer(renderer, sectionTitle) ?: return null
                return MusicSearchResult.Song(track)
            }
            val browseId = navEndpoint?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.content
            if (browseId != null) {
                when {
                    browseId.startsWith("MPRE") -> return parseTypedAlbum(renderer, browseId)
                    browseId.startsWith("UC") || browseId.startsWith("MPLA") -> return parseTypedArtist(renderer, browseId)
                    browseId.startsWith("VL") || browseId.startsWith("PL") -> return parseTypedPlaylist(renderer, browseId.removePrefix("VL"))
                }
            }
            val playlistId = navEndpoint?.get("watchPlaylistEndpoint")?.jsonObject
                ?.get("playlistId")?.jsonPrimitive?.content
            if (playlistId != null) return parseTypedPlaylist(renderer, playlistId.removePrefix("VL"))

            extractPlaylistFromRenderer(renderer)?.let { pl ->
                return MusicSearchResult.Playlist(
                    MusicPlaylistItem(
                        playlistId = pl.id,
                        title = pl.title,
                        author = pl.subtitle.ifBlank { null },
                        trackCount = null,
                        thumbnails = listOfNotNull(pl.thumbnailUrl)
                    )
                )
            }

            val fallbackVideoId = findVideoId(renderer)
            if (fallbackVideoId != null) {
                val track = parseMusicRenderer(renderer, sectionTitle) ?: return null
                return MusicSearchResult.Song(track)
            }
            null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun typedRendererTitle(renderer: JsonObject): String? {
        return renderer["title"]?.jsonObject
            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
            ?: renderer["flexColumns"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
    }

    private fun typedRendererSubtitle(renderer: JsonObject): String {
        return renderer["subtitle"]?.jsonObject
            ?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
            ?: renderer["flexColumns"]?.jsonArray?.getOrNull(1)?.jsonObject
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
            ?: ""
    }

    private fun typedRendererThumbnails(renderer: JsonObject): List<String> {
        val thumbs = renderer["thumbnailRenderer"]?.jsonObject
            ?.get("musicThumbnailRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject
            ?.get("thumbnails")?.jsonArray
            ?: renderer["thumbnail"]?.jsonObject
                ?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
            ?: return emptyList()
        return thumbs.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.content }
    }

    private fun typedSubtitleBody(subtitle: String): List<String> {
        val parts = subtitle.split("•").map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.size > 1 && typedLabelRegex.matches(parts.first())) parts.drop(1) else parts
    }

    private fun typedTrackCount(body: List<String>): Int? {
        val part = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) } ?: return null
        return typedTrackCountRegex.find(part)?.groupValues?.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull()
    }

    private fun parseTypedAlbum(renderer: JsonObject, browseId: String): MusicSearchResult.Album? {
        val title = typedRendererTitle(renderer) ?: return null
        val body = typedSubtitleBody(typedRendererSubtitle(renderer))
        val year = body.lastOrNull()?.takeIf { typedYearRegex.matches(it) }
        val countPart = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) }
        val artist = body.filter { it != year && it != countPart }.joinToString(" • ")
        return MusicSearchResult.Album(
            MusicAlbumItem(
                browseId = browseId,
                title = title,
                artist = artist,
                year = year,
                thumbnails = typedRendererThumbnails(renderer),
                trackCount = countPart?.let { typedTrackCount(listOf(it)) }
            )
        )
    }

    private fun parseTypedArtist(renderer: JsonObject, browseId: String): MusicSearchResult.Artist? {
        val name = typedRendererTitle(renderer) ?: return null
        return MusicSearchResult.Artist(
            MusicArtistItem(
                browseId = browseId,
                name = name,
                subscribers = typedRendererSubtitle(renderer).trim().ifEmpty { null },
                thumbnails = typedRendererThumbnails(renderer)
            )
        )
    }

    private fun parseTypedPlaylist(renderer: JsonObject, playlistId: String): MusicSearchResult.Playlist? {
        val title = typedRendererTitle(renderer) ?: return null
        val body = typedSubtitleBody(typedRendererSubtitle(renderer))
        val countPart = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) }
        val author = body.filter { it != countPart }.joinToString(" • ").ifEmpty { null }
        return MusicSearchResult.Playlist(
            MusicPlaylistItem(
                playlistId = playlistId,
                title = title,
                author = author,
                trackCount = countPart?.let { typedTrackCount(listOf(it)) },
                thumbnails = typedRendererThumbnails(renderer)
            )
        )
    }

    private fun parseYouTubeHomeFeed(root: JsonElement): TSukiHomeFeed {
        val sections = mutableListOf<TSukiFeedSection>()
        try {
            val richGridContents = root.jsonObject["contents"]
                ?.jsonObject?.get("richGridRenderer")
                ?.jsonObject?.get("contents")
                ?.jsonArray
                ?: root.jsonObject["contents"]
                ?.jsonObject?.get("twoColumnBrowseResultsRenderer")
                ?.jsonObject?.get("tabs")
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("tabRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("richGridRenderer")
                ?.jsonObject?.get("contents")
                ?.jsonArray
                ?: root.jsonObject["contents"]
                ?.jsonObject?.get("twoColumnBrowseResultsRenderer")
                ?.jsonObject?.get("tabs")
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("tabRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("sectionListRenderer")
                ?.jsonObject?.get("contents")
                ?.jsonArray

            if (richGridContents != null) {
                val tracks = mutableListOf<MediaTrack>()
                for (item in richGridContents) {
                    val content = item.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject
                    val videoRenderer = content?.get("videoRenderer")?.jsonObject
                        ?: item.jsonObject["videoRenderer"]?.jsonObject
                        ?: item.jsonObject["itemSectionRenderer"]?.jsonObject
                            ?.get("contents")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("videoRenderer")?.jsonObject
                    val track = videoRenderer?.let { parseVideoRenderer(it) }

                        ?: content?.get("lockupViewModel")?.jsonObject?.let { parseLockupViewModel(it) }
                        ?: continue
                    tracks.add(track)
                }
                if (tracks.isNotEmpty()) {
                    sections.add(TSukiFeedSection("Para ti", tracks))
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseYouTubeHomeFeed error: ${e.message}")
        }
        return TSukiHomeFeed(sections)
    }

    private fun parseLockupViewModel(lockup: JsonObject): MediaTrack? {
        return try {
            val contentType = lockup["contentType"]?.jsonPrimitive?.contentOrNull
            if (contentType != null && contentType != "LOCKUP_CONTENT_TYPE_VIDEO") return null
            val videoId = lockup["contentId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.length == 11 } ?: return null
            val metadata = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
            val title = metadata?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.content ?: return null
            val metaTexts = metadata?.get("metadata")?.jsonObject
                ?.get("contentMetadataViewModel")?.jsonObject
                ?.get("metadataRows")?.jsonArray.orEmpty()
                .flatMap { row -> row.jsonObject["metadataParts"]?.jsonArray ?: emptyList() }
                .mapNotNull { part ->
                    part.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.content
                }
            val viewText = metaTexts.firstOrNull {
                it.contains("vistas", ignoreCase = true) ||
                    it.contains("visualizaciones", ignoreCase = true) ||
                    it.contains("views", ignoreCase = true) ||
                    it.contains("espectadores", ignoreCase = true) ||
                    it.contains("watching", ignoreCase = true)
            }
            val durationRegex = Regex("^\\d{1,2}(:\\d{2}){1,2}$")
            val overlayDurationText = lockup["contentImage"]?.jsonObject
                ?.get("thumbnailViewModel")?.jsonObject
                ?.get("overlays")?.jsonArray.orEmpty()
                .flatMap { overlay ->
                    overlay.jsonObject["thumbnailOverlayBadgeViewModel"]?.jsonObject
                        ?.get("thumbnailBadges")?.jsonArray.orEmpty()
                }
                .mapNotNull { badge ->
                    badge.jsonObject["thumbnailBadgeViewModel"]?.jsonObject
                        ?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
                }
                .firstOrNull { durationRegex.matches(it) }
            val durationText = metaTexts.firstOrNull { durationRegex.matches(it.trim()) } ?: overlayDurationText
            val artist = metaTexts.firstOrNull { text ->
                text != viewText &&
                    text != durationText &&
                    !text.startsWith("hace ", ignoreCase = true) &&
                    !text.contains(" ago", ignoreCase = true) &&
                    !text.contains("streamed", ignoreCase = true) &&
                    !text.contains("transmitido", ignoreCase = true) &&
                    !text.contains("estrenado", ignoreCase = true)
            } ?: "YouTube"
            val durationSec = durationText?.let { parseDuration(it.trim()) } ?: 0
            val published = metaTexts.firstOrNull {
                it != artist && it != viewText && it != durationText
            }
            val thumbnail = ImageUrlPolicy.normalizeImageUrl(
                lockup["contentImage"]?.jsonObject?.get("thumbnailViewModel")?.jsonObject
                    ?.get("image")?.jsonObject?.get("sources")?.jsonArray
                    ?.maxByOrNull { it.jsonObject["width"]?.jsonPrimitive?.intOrNull ?: 0 }
                    ?.jsonObject?.get("url")?.jsonPrimitive?.content
            ) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val imageObj = metadata?.get("image")?.jsonObject
            val channelAvatar = ImageUrlPolicy.normalizeImageUrl(
                imageObj?.get("decoratedAvatarViewModel")?.jsonObject
                    ?.get("avatar")?.jsonObject?.get("avatarViewModel")?.jsonObject
                    ?.get("image")?.jsonObject?.get("sources")?.jsonArray
                    ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                    ?: imageObj?.get("avatarViewModel")?.jsonObject
                        ?.get("image")?.jsonObject?.get("sources")?.jsonArray
                        ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
            )

            val lockupChannelId = imageObj
                ?.get("decoratedAvatarViewModel")?.jsonObject
                ?.get("rendererContext")?.jsonObject?.get("commandContext")?.jsonObject
                ?.get("onTap")?.jsonObject?.get("innertubeCommand")?.jsonObject
                ?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.content
                ?: metadata?.get("metadata")?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
                    ?.get("metadataRows")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("metadataParts")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonObject?.get("commandRuns")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("onTap")?.jsonObject?.get("innertubeCommand")?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.content
                ?: ""

            MediaTrack(
                id                = videoId,
                title             = title,
                artist            = artist,
                artworkUrl        = thumbnail,
                isLocal           = false,
                mediaType         = MediaType.STREAM_VIDEO,
                videoId           = videoId,
                publishedTimeText = published,
                viewCountText     = viewText,
                channelId         = lockupChannelId,
                channelThumbnailUrl = channelAvatar,
                isVideoItem       = true,
                durationMs        = durationSec * 1000L,
                durationSeconds   = durationSec
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parseVideoRenderer(renderer: JsonObject): MediaTrack? {
        return try {
            val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: return null
            val title   = renderer["title"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: renderer["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                ?: return null
            val artist  = renderer["ownerText"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: renderer["shortBylineText"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: "YouTube"
            val thumbnail = ImageUrlPolicy.normalizeImageUrl(
                renderer["thumbnail"]?.jsonObject
                    ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("url")?.jsonPrimitive?.content
            ) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val published = renderer["publishedTimeText"]?.jsonObject
                ?.get("simpleText")?.jsonPrimitive?.content
            val viewText = renderer["viewCountText"]?.jsonObject
                ?.get("simpleText")?.jsonPrimitive?.content
            val durationSec = renderer["lengthText"]?.jsonObject
                ?.get("simpleText")?.jsonPrimitive?.content?.let { parseDuration(it) } ?: 0
            val channelId = renderer["ownerText"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("navigationEndpoint")?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.content
                ?: renderer["shortBylineText"]?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("navigationEndpoint")?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("browseId")?.jsonPrimitive?.content
                ?: renderer["longBylineText"]?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("navigationEndpoint")?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("browseId")?.jsonPrimitive?.content
                ?: renderer["channelThumbnailSupportedRenderers"]?.jsonObject
                    ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                    ?.get("navigationEndpoint")?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("browseId")?.jsonPrimitive?.content
                ?: ""
            val isLive = renderer["badges"]?.jsonArray?.any { badge ->
                badge.jsonObject["metadataBadgeRenderer"]?.jsonObject
                    ?.get("label")?.jsonPrimitive?.content == "LIVE"
            } ?: false
            val channelAvatar = ImageUrlPolicy.normalizeImageUrl(
                renderer["channelThumbnailSupportedRenderers"]?.jsonObject
                    ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject
                    ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("url")?.jsonPrimitive?.content
                    ?: renderer["channelThumbnail"]?.jsonObject
                        ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                        ?.get("url")?.jsonPrimitive?.content
            )

            MediaTrack(
                id                = videoId,
                title             = title,
                artist            = artist,
                artworkUrl        = thumbnail,
                isLocal           = false,
                mediaType         = MediaType.STREAM_VIDEO,
                videoId           = videoId,
                publishedTimeText = published,
                viewCountText     = viewText,
                channelId         = channelId,
                channelThumbnailUrl = channelAvatar,
                isVideoItem       = true,
                durationMs        = durationSec * 1000L,
                durationSeconds   = durationSec,
                isLive            = isLive
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parseWatchNextQueue(root: JsonElement): Pair<List<MediaTrack>, String?> {
        val tracks = mutableListOf<MediaTrack>()
        var automixPlaylistId: String? = null
        try {
            val queueItems = root.jsonObject["contents"]?.jsonObject
                ?.get("singleColumnMusicWatchNextResultsRenderer")?.jsonObject
                ?.get("tabbedRenderer")?.jsonObject
                ?.get("watchNextTabbedResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("musicQueueRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("playlistPanelRenderer")?.jsonObject
                ?.get("contents")?.jsonArray ?: return tracks to automixPlaylistId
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
                val videoId  = renderer["videoId"]?.jsonPrimitive?.content ?: continue
                val title    = renderer["title"]?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content ?: continue
                val artist   = renderer["shortBylineText"]?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content ?: "YouTube Music"
                val thumb    = renderer["thumbnail"]?.jsonObject
                    ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                    ?.get("url")?.jsonPrimitive?.content
                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                tracks.add(MediaTrack(
                    id = videoId, title = title, artist = artist, artworkUrl = thumb,
                    isLocal = false, mediaType = MediaType.STREAM_AUDIO,
                    videoId = videoId, isVideoItem = false
                ))
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "parseWatchNextQueue error: ${e.message}")
        }
        return tracks to automixPlaylistId
    }

    private fun parseDuration(text: String): Int {
        val parts = text.split(":").map { it.trim().toIntOrNull() ?: 0 }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }
}
