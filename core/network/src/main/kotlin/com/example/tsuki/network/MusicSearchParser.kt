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
import kotlin.math.roundToLong

internal object MusicSearchParser {
fun parseMusicSearchResults(root: JsonElement): List<MediaTrack> {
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
        Log.w(INNERTUBE_TAG, "parseMusicSearchResults error: ${e.message}")
    }
    return tracks
}

fun parseMusicSearchPage(root: JsonElement, filter: MusicSearchFilter): MusicSearchPage {
    val rawTyped = mutableListOf<MusicSearchResult>()
    var topResult: MusicSearchResult? = null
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
                val cardShelf = obj["musicCardShelfRenderer"]?.jsonObject
                if (cardShelf != null && topResult == null) {
                    topResult = parseMusicCardShelfTopResult(cardShelf)
                }
                val shelf = obj["musicShelfRenderer"]?.jsonObject ?: cardShelf
                if (shelf != null) {
                    val shelfItems = shelf["contents"]?.jsonArray.orEmpty()
                    collectTypedMusicRenderers(shelfItems, rawTyped, includePodcasts = filter == MusicSearchFilter.PODCASTS)
                    if (nextContinuation == null) {
                        nextContinuation = InnerTubeJson.extractNextContinuationDataToken(shelf["continuations"]?.jsonArray)
                    }
                }
                if (nextContinuation == null) {
                    nextContinuation = InnerTubeJson.extractContinuationItemToken(obj)
                }
            }
            if (nextContinuation == null) {
                nextContinuation = InnerTubeJson.extractNextContinuationDataToken(sectionList?.get("continuations")?.jsonArray)
            }
        }

        val contContents = rootObj["continuationContents"]?.jsonObject
        if (contContents != null) {
            val shelfCont = contContents["musicShelfContinuation"]?.jsonObject
            if (shelfCont != null) {
                collectTypedMusicRenderers(shelfCont["contents"]?.jsonArray.orEmpty(), rawTyped, includePodcasts = filter == MusicSearchFilter.PODCASTS)
                nextContinuation = InnerTubeJson.extractNextContinuationDataToken(shelfCont["continuations"]?.jsonArray)
            }
            val secCont = contContents["sectionListContinuation"]?.jsonObject
            if (secCont != null) {
                for (section in secCont["contents"]?.jsonArray.orEmpty()) {
                    val obj = section.jsonObject
                    val shelf = obj["musicShelfRenderer"]?.jsonObject
                        ?: obj["musicCardShelfRenderer"]?.jsonObject
                    if (shelf != null) {
                        collectTypedMusicRenderers(shelf["contents"]?.jsonArray.orEmpty(), rawTyped, includePodcasts = filter == MusicSearchFilter.PODCASTS)
                        if (nextContinuation == null) {
                            nextContinuation = InnerTubeJson.extractNextContinuationDataToken(shelf["continuations"]?.jsonArray)
                        }
                    }
                }
                if (nextContinuation == null) {
                    nextContinuation = InnerTubeJson.extractNextContinuationDataToken(secCont["continuations"]?.jsonArray)
                }
            }
        }

        val commands = rootObj["onResponseReceivedCommands"]?.jsonArray
            ?: rootObj["onResponseReceivedActions"]?.jsonArray
        if (commands != null) {
            for (cmd in commands) {
                val append = cmd.jsonObject["appendContinuationItemsAction"]?.jsonObject ?: continue
                val items = append["continuationItems"]?.jsonArray.orEmpty()
                collectTypedMusicRenderers(items, rawTyped, includePodcasts = filter == MusicSearchFilter.PODCASTS)
                for (item in items) {
                    val tok = InnerTubeJson.extractContinuationItemToken(item.jsonObject)
                    if (tok != null) nextContinuation = tok
                }
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
    }

    val merged = SearchResultPolicy.mergeTypedResults(listOf(filter to rawTyped))
    return when (filter) {
        MusicSearchFilter.VIDEOS -> MusicSearchPage(
            filter = filter,
            videos = merged.songs.map { it.copy(isVideoItem = true) },
            topResult = topResult,
            continuation = nextContinuation
        )
        MusicSearchFilter.FEATURED_PLAYLISTS -> MusicSearchPage(
            filter = filter,
            featuredPlaylists = merged.playlists,
            topResult = topResult,
            continuation = nextContinuation
        )
        MusicSearchFilter.PODCASTS -> MusicSearchPage(
            filter = filter,
            songs = merged.songs,
            podcasts = merged.playlists,
            topResult = topResult,
            continuation = nextContinuation
        )
        else -> MusicSearchPage(
            filter = filter,
            songs = merged.songs,
            albums = merged.albums,
            artists = merged.artists,
            playlists = merged.playlists,
            topResult = topResult,
            continuation = nextContinuation
        )
    }
}

fun parseMusicGlobalSearchPage(root: JsonElement): MusicSearchPage {
    val songs = mutableListOf<MediaTrack>()
    val videos = mutableListOf<MediaTrack>()
    val albums = mutableListOf<MusicAlbumItem>()
    val artists = mutableListOf<MusicArtistItem>()
    val playlists = mutableListOf<MusicPlaylistItem>()
    var topResult: MusicSearchResult? = null
    var didYouMean: String? = null

    fun collect(items: List<JsonElement>, cardArtist: String? = null) {
        for (item in items) {
            val renderer = item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject ?: continue
            if (isUserChannelRenderer(renderer) || musicVideoType(renderer).endsWith("_PODCAST_EPISODE")) continue
            when (val parsed = parseMusicRendererTyped(renderer, "Search")) {
                is MusicSearchResult.Song -> {
                    val track = if (cardArtist != null && parsed.track.artist == UNKNOWN_ARTIST) {
                        parsed.track.copy(artist = cardArtist)
                    } else {
                        parsed.track
                    }
                    if (isVideoRenderer(renderer)) videos.add(track.copy(isVideoItem = true)) else songs.add(track)
                }
                is MusicSearchResult.Album -> albums.add(parsed.item)
                is MusicSearchResult.Artist -> artists.add(parsed.item)
                is MusicSearchResult.Playlist -> playlists.add(parsed.item)
                null -> Unit
            }
        }
    }

    try {
        val contents = root.jsonObject["contents"]?.jsonObject
        val tabs = contents?.get("tabbedSearchResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray
            ?: contents?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray
        val sections = tabs?.firstOrNull()?.jsonObject
            ?.get("tabRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("sectionListRenderer")?.jsonObject
            ?.get("contents")?.jsonArray.orEmpty()
        for (section in sections) {
            val obj = section.jsonObject
            obj["musicCardShelfRenderer"]?.jsonObject?.let { card ->
                if (topResult == null) topResult = parseMusicCardShelfTopResult(card)
                collect(
                    items = card["contents"]?.jsonArray.orEmpty(),
                    cardArtist = (topResult as? MusicSearchResult.Artist)?.item?.name
                )
            }
            collect(obj["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray.orEmpty())
            val sectionItems = obj["itemSectionRenderer"]?.jsonObject?.get("contents")?.jsonArray.orEmpty()
            collect(sectionItems)
            for (item in sectionItems) {
                val correction = item.jsonObject["didYouMeanRenderer"]?.jsonObject
                    ?: item.jsonObject["showingResultsForRenderer"]?.jsonObject
                    ?: continue
                didYouMean = correction["correctedQuery"]?.jsonObject
                    ?.get("runs")?.jsonArray
                    ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    ?.joinToString("")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseMusicGlobalSearchPage error: ${e.message}")
    }

    when (val top = topResult) {
        is MusicSearchResult.Song -> songs.add(0, top.track)
        is MusicSearchResult.Album -> albums.add(0, top.item)
        is MusicSearchResult.Artist -> artists.add(0, top.item)
        is MusicSearchResult.Playlist -> playlists.add(0, top.item)
        null -> Unit
    }

    return MusicSearchPage(
        filter = MusicSearchFilter.SONGS,
        songs = SearchResultPolicy.deduplicateById(songs) { it.videoId ?: it.id },
        videos = SearchResultPolicy.deduplicateById(videos) { it.videoId ?: it.id },
        albums = SearchResultPolicy.deduplicateById(albums) { it.browseId },
        artists = SearchResultPolicy.deduplicateById(artists) { it.browseId },
        playlists = SearchResultPolicy.deduplicateById(playlists) { it.playlistId },
        topResult = topResult,
        didYouMean = didYouMean,
        isGlobal = true
    )
}

private fun isVideoRenderer(renderer: JsonObject): Boolean {
    val type = musicVideoType(renderer)
    return type.endsWith("_OMV") || type.endsWith("_UGC")
}

private fun musicVideoType(renderer: JsonObject): String =
    renderer["overlay"]?.jsonObject
        ?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
        ?.get("content")?.jsonObject
        ?.get("musicPlayButtonRenderer")?.jsonObject
        ?.get("playNavigationEndpoint")?.jsonObject
        ?.get("watchEndpoint")?.jsonObject
        ?.get("watchEndpointMusicSupportedConfigs")?.jsonObject
        ?.get("watchEndpointMusicConfig")?.jsonObject
        ?.get("musicVideoType")?.jsonPrimitive?.contentOrNull
        .orEmpty()

private const val UNKNOWN_ARTIST = "YouTube Music"

private fun isUserChannelRenderer(renderer: JsonObject): Boolean =
    renderer["navigationEndpoint"]?.jsonObject
        ?.get("browseEndpoint")?.jsonObject
        ?.get("browseEndpointContextSupportedConfigs")?.jsonObject
        ?.get("browseEndpointContextMusicConfig")?.jsonObject
        ?.get("pageType")?.jsonPrimitive?.contentOrNull == "MUSIC_PAGE_TYPE_USER_CHANNEL"

fun parseMusicCardShelfTopResult(cardShelf: JsonObject): MusicSearchResult? {
    return try {
        val titleObj = cardShelf["title"]?.jsonObject
        val titleRun = titleObj?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
        val title = titleRun?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return null
        val subtitleRuns = cardShelf["subtitle"]?.jsonObject?.get("runs")?.jsonArray
        val subtitle = subtitleRuns
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()
            .orEmpty()
        val thumbnails = typedRendererThumbnails(cardShelf)
        val nav = cardShelf["onTap"]?.jsonObject
            ?: titleRun["navigationEndpoint"]?.jsonObject
            ?: cardShelf["navigationEndpoint"]?.jsonObject
        val watchVideoId = nav?.get("watchEndpoint")?.jsonObject
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { typedVideoIdRegex.matches(it) }
        if (watchVideoId != null) {
            val (artist, album) = extractArtistAndAlbumFromRuns(subtitleRuns)
            val thumb = thumbnails.lastOrNull() ?: "https://i.ytimg.com/vi/$watchVideoId/hqdefault.jpg"
            return MusicSearchResult.Song(
                MediaTrack(
                    id = watchVideoId,
                    title = title,
                    artist = artist.ifBlank { "YouTube Music" },
                    album = album ?: "",
                    artworkUrl = thumb,
                    isLocal = false,
                    mediaType = MediaType.STREAM_AUDIO,
                    videoId = watchVideoId,
                    isVideoItem = false
                )
            )
        }
        val browseId = nav?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
        if (!browseId.isNullOrBlank()) {
            when {
                browseId.startsWith("MPRE") -> {
                    val body = typedSubtitleBody(subtitle)
                    val year = body.lastOrNull()?.takeIf { typedYearRegex.matches(it) }
                    val artist = body.filter { it != year }.joinToString(" • ")
                    return MusicSearchResult.Album(
                        MusicAlbumItem(
                            browseId = browseId,
                            title = title,
                            artist = artist,
                            year = year,
                            thumbnails = thumbnails,
                            trackCount = null
                        )
                    )
                }
                browseId.startsWith("UC") || browseId.startsWith("MPLA") -> {
                    return MusicSearchResult.Artist(
                        MusicArtistItem(
                            browseId = browseId,
                            name = title,
                            subscribers = subtitle.ifEmpty { null },
                            thumbnails = thumbnails
                        )
                    )
                }
                browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("MPSP") -> {
                    return MusicSearchResult.Playlist(
                        MusicPlaylistItem(
                            playlistId = browseId.removePrefix("VL"),
                            title = title,
                            author = subtitle.ifEmpty { null },
                            trackCount = null,
                            thumbnails = thumbnails
                        )
                    )
                }
            }
        }
        val playlistId = nav?.get("watchPlaylistEndpoint")?.jsonObject
            ?.get("playlistId")?.jsonPrimitive?.contentOrNull
        if (!playlistId.isNullOrBlank()) {
            return MusicSearchResult.Playlist(
                MusicPlaylistItem(
                    playlistId = playlistId.removePrefix("VL"),
                    title = title,
                    author = subtitle.ifEmpty { null },
                    trackCount = null,
                    thumbnails = thumbnails
                )
            )
        }
        null
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

fun parseMoodsAndGenres(root: JsonElement): List<MusicMoodGenreItem> {
    val out = mutableListOf<MusicMoodGenreItem>()
    try {
        val tabs = root.jsonObject["contents"]?.jsonObject
            ?.get("singleColumnBrowseResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray
            ?: root.jsonObject["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
            ?: return emptyList()
        val sections = tabs.firstOrNull()?.jsonObject
            ?.get("tabRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("sectionListRenderer")?.jsonObject
            ?.get("contents")?.jsonArray
            ?: return emptyList()
        val seenParams = LinkedHashSet<String>()
        for (section in sections) {
            val grid = section.jsonObject["gridRenderer"]?.jsonObject ?: continue
            val headerTitle = grid["header"]?.jsonObject
                ?.get("gridHeaderRenderer")?.jsonObject
                ?.get("title")?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?.lowercase(Locale.ROOT)
                .orEmpty()
            val isGenre = headerTitle.contains("genre") || headerTitle.contains("género")
            val items = grid["items"]?.jsonArray ?: continue
            for (item in items) {
                val btn = item.jsonObject["musicNavigationButtonRenderer"]?.jsonObject ?: continue
                val title = btn["buttonText"]?.jsonObject
                    ?.get("runs")?.jsonArray
                    ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    ?.joinToString("")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: continue
                val params = btn["clickCommand"]?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("params")?.jsonPrimitive?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: continue
                if (!seenParams.add(params)) continue
                val stripe = btn["solid"]?.jsonObject
                    ?.get("leftStripeColor")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                out.add(
                    MusicMoodGenreItem(
                        title = title,
                        params = params,
                        stripeColor = stripe,
                        isGenre = isGenre
                    )
                )
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
    }
    return out
}

fun parseFirstCategoryArtwork(root: JsonElement): String? {
    return try {
        val tabs = root.jsonObject["contents"]?.jsonObject
            ?.get("singleColumnBrowseResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray
            ?: root.jsonObject["contents"]?.jsonObject
                ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
            ?: return null
        val sections = tabs.firstOrNull()?.jsonObject
            ?.get("tabRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("sectionListRenderer")?.jsonObject
            ?.get("contents")?.jsonArray
            ?: return null
        for (section in sections) {
            val obj = section.jsonObject
            val carousel = obj["musicCarouselShelfRenderer"]?.jsonObject
            val grid = obj["gridRenderer"]?.jsonObject
            val items = carousel?.get("contents")?.jsonArray
                ?: grid?.get("items")?.jsonArray
                ?: continue
            for (item in items) {
                val renderer = item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                    ?: item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                    ?: continue
                val thumb = typedRendererThumbnails(renderer).lastOrNull()
                if (!thumb.isNullOrBlank()) return thumb
            }
        }
        null
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

fun collectTypedMusicRenderers(
    items: List<JsonElement>,
    out: MutableList<MusicSearchResult>,
    includePodcasts: Boolean = false
) {
    for (item in items) {
        val obj = item.jsonObject
        val renderer = obj["musicResponsiveListItemRenderer"]?.jsonObject
            ?: obj["musicTwoRowItemRenderer"]?.jsonObject
            ?: continue
        val parsed = parseMusicRendererTyped(renderer, "Search", includePodcasts = includePodcasts)
        if (parsed != null) out.add(parsed)
    }
}


fun parseTypedSearchResults(root: JsonElement): List<MusicSearchResult> {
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
        Log.w(INNERTUBE_TAG, "parseTypedSearchResults error: ${e.message}")
    }
    return results
}

fun extractPlaylistFromRenderer(renderer: JsonObject): TSukiPlaylist? {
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


fun parseMusicShelfItems(items: JsonArray, sectionTitle: String): List<MediaTrack> {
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

fun parseMusicRenderer(renderer: JsonObject, sectionTitle: String): MediaTrack? {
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

        val videoId = InnerTubeJson.findVideoId(renderer) ?: return null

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
            durationMs        = durationMsFromRuns(subtitleRuns),
            artworkUrl        = thumbnail,
            isLocal           = false,
            mediaType         = MediaType.STREAM_AUDIO,
            videoId           = videoId,
            viewCount         = playCountFromColumns(renderer["flexColumns"]?.jsonArray),
            isVideoItem       = false
        )
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

private fun playCountFromColumns(columns: JsonArray?): Long {
    val texts = columns?.drop(1).orEmpty().map { column ->
        column.jsonObject["musicResponsiveListItemFlexColumnRenderer"]?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            .orEmpty()
    }
    val dedicated = texts.getOrNull(1)?.let(::parsePlayCount) ?: 0L
    if (dedicated > 0L) return dedicated
    return texts.firstOrNull().orEmpty().split("•")
        .firstOrNull { playWordRegex.containsMatchIn(it) }
        ?.let(::parsePlayCount) ?: 0L
}

internal fun parsePlayCount(text: String): Long {
    val match = playCountRegex.find(text.trim()) ?: return 0L
    val number = match.groupValues[1]
    val multiplier = when (match.groupValues[2].lowercase(Locale.ROOT).replace(blankRegex, " ")) {
        "" -> return number.filter { it.isDigit() }.toLongOrNull() ?: 0L
        "k", "mil" -> 1_000.0
        "m", "mi" -> 1_000_000.0
        else -> 1_000_000_000.0
    }
    return ((number.replace(',', '.').toDoubleOrNull() ?: return 0L) * multiplier).roundToLong()
}

private val blankRegex = Regex("[\\s\\u00A0\\u202F]+")
private val playWordRegex = Regex("view|play|visualiza|reproduc|vistas", RegexOption.IGNORE_CASE)
private val playCountRegex = Regex(
    "^(\\d[\\d.,]*)[\\s\\u00A0\\u202F]*(mil[\\s\\u00A0\\u202F]+m|mil|mi|bi|k|m|b)?(?![\\p{L}\\d])[\\s\\u00A0\\u202F]*(?:de[\\s\\u00A0\\u202F]+)?\\p{L}+",
    RegexOption.IGNORE_CASE
)

private fun durationMsFromRuns(runs: JsonArray?): Long {
    val text = runs?.lastOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
    if (text == null || !durationRegex.matches(text)) return 0L
    return text.split(":").fold(0L) { total, part -> total * 60 + part.toLong() } * 1000
}

private val durationRegex = Regex("(\\d{1,2}:)?\\d{1,2}:\\d{2}")

fun extractArtistAndAlbumFromRuns(runs: JsonArray?): Pair<String, String?> {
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


fun parseMusicRendererTyped(
    renderer: JsonObject,
    sectionTitle: String,
    includePodcasts: Boolean = false
): MusicSearchResult? {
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
                includePodcasts && browseId.startsWith("MPSP") -> return parseTypedPlaylist(renderer, browseId)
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

        val fallbackVideoId = InnerTubeJson.findVideoId(renderer)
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

fun typedRendererTitle(renderer: JsonObject): String? {
    return renderer["title"]?.jsonObject
        ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
        ?.get("text")?.jsonPrimitive?.content
        ?: renderer["flexColumns"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
}

fun typedRendererSubtitle(renderer: JsonObject): String {
    return renderer["subtitle"]?.jsonObject
        ?.get("runs")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
        ?: renderer["flexColumns"]?.jsonArray?.getOrNull(1)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
        ?: ""
}

fun typedRendererThumbnails(renderer: JsonObject): List<String> {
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

fun typedSubtitleBody(subtitle: String): List<String> {
    val parts = subtitle.split("•").map { it.trim() }.filter { it.isNotEmpty() }
    return if (parts.size > 1 && typedLabelRegex.matches(parts.first())) parts.drop(1) else parts
}

fun typedTrackCount(body: List<String>): Int? {
    val part = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) } ?: return null
    return typedTrackCountRegex.find(part)?.groupValues?.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull()
}

fun parseTypedAlbum(renderer: JsonObject, browseId: String): MusicSearchResult.Album? {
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

fun parseTypedArtist(renderer: JsonObject, browseId: String): MusicSearchResult.Artist? {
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

fun parseTypedPlaylist(renderer: JsonObject, playlistId: String): MusicSearchResult.Playlist? {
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


}
