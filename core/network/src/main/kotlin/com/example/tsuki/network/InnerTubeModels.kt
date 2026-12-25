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

internal const val INNERTUBE_TAG = "TSukiInnerTubeClient"

internal const val YTM_API_BASE  = "https://music.youtube.com/youtubei/v1/"
internal const val YT_API_BASE   = "https://www.youtube.com/youtubei/v1/"
internal const val YTM_ORIGIN    = "https://music.youtube.com"
internal const val YT_ORIGIN     = "https://www.youtube.com"
internal const val YTM_REFERER   = "https://music.youtube.com/"
internal const val YT_REFERER    = "https://www.youtube.com/"

internal const val WEB_REMIX_CLIENT_NAME    = "WEB_REMIX"
internal const val WEB_REMIX_CLIENT_VERSION = "1.20260213.01.00"
internal const val WEB_REMIX_CLIENT_ID      = "67"
internal const val WEB_CLIENT_NAME          = "WEB"
const val INNERTUBE_CLIENT_VERSION         = "2.20260710.06.00"
internal const val WEB_CLIENT_VERSION       = INNERTUBE_CLIENT_VERSION
internal const val WEB_CLIENT_ID            = "1"
internal const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

internal val AUTO_LIST_IDS = setOf("SE", "LM")

fun formatSubtitleRuns(texts: Iterable<String?>): String =
    texts.asSequence()
        .mapNotNull { it?.trim() }
        .filter { it.isNotEmpty() && it != "•" && it != "·" }
        .joinToString(" • ")

fun cleanCachedSubtitle(raw: String): String =
    formatSubtitleRuns(raw.split("•"))

internal fun JsonArray.joinCleanSubtitleRuns(): String =
    formatSubtitleRuns(map { it.jsonObject["text"]?.jsonPrimitive?.content })

internal object PlaylistFetchCache {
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
    val tracks: List<MediaTrack>,
    val isShorts: Boolean = false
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
    VIDEOS("Videos", "EgWKAQIQAWoKEAkQChAFEAMQBA=="),
    ALBUMS("Álbumes", "EgWKAQIYAWoQEAMQBBAJEAoQBRAREBAQFQ=="),
    ARTISTS("Artistas", "EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ=="),
    PLAYLISTS("Playlists", "EgWKAQIwAWoQEAMQBBAJEAoQBRAREBAQFQ=="),
    FEATURED_PLAYLISTS("Destacadas", "EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ="),
    PODCASTS("Podcasts", "EgWKAQJQAWoIEBAQERADEBU=")
}

@Immutable
@Serializable
data class MusicMoodGenreItem(
    val title: String,
    val params: String,
    val stripeColor: Long? = null,
    val isGenre: Boolean = false
)

@Immutable
data class RadioTracksBatch(
    val tracks: List<MediaTrack> = emptyList(),
    val continuation: String? = null
)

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

