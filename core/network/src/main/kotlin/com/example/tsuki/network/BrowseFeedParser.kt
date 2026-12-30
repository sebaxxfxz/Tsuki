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

internal object BrowseFeedParser {
fun parseLikedContinuationFeed(root: JsonElement): TSukiHomeFeed {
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
                    shelf?.get("contents")?.jsonArray?.let { tracks.addAll(MusicSearchParser.parseMusicShelfItems(it, "")) }
                } else {
                    val r = el.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                        ?: el.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                    if (r != null) MusicSearchParser.parseMusicRenderer(r, "")?.let { tracks.add(it) }
                }
            }
            if (tracks.isNotEmpty()) sections.add(TSukiFeedSection("Tus Me Gusta", tracks))
        }
        if (sections.isEmpty()) {
            val fallback = parseMusicHomeFeed(root)
            if (fallback.sections.isNotEmpty()) return fallback
            val fallback2 = AlbumArtistParser.parsePlaylistTracks(root)
            if (fallback2.isNotEmpty()) sections.add(TSukiFeedSection("Tus Me Gusta", fallback2))
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseLikedContinuationFeed error: ${e.message}")
    }
    return TSukiHomeFeed(sections)
}

fun extractLikedContinuation(root: JsonElement): String? {
    try {
        root.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
            cont["musicShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["sectionListContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["musicPlaylistShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["musicShelfContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
            cont["sectionListContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { arr ->
                arr.forEach { sec ->
                    sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                    sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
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
                item.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
                item.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                item.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
            }
        }
    } catch (_: Exception) {}
    return null
}

fun parseLikedContinuationTokenFallback(root: JsonElement): String? {
    return AlbumArtistParser.extractPlaylistContinuation(root) ?: InnerTubeJson.findFirstContinuationToken(root, 0)
}


fun extractPlaylistsContinuation(response: JsonElement): String? {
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
                    sec.jsonObject["gridRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
                    sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        response.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
            cont["gridContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["sectionListContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["gridContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
        }
        response.jsonObject["onResponseReceivedActions"]?.jsonArray?.firstOrNull()?.jsonObject?.get("appendContinuationItemsAction")?.jsonObject?.get("continuationItems")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
    } catch (_: Exception) {}
    return null
}

fun parseUserPlaylistsFromContinuation(response: JsonElement): List<TSukiPlaylist> {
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
                    val thumb = extractPlaylistRendererThumbnail(r)
                    out.add(TSukiPlaylist(id, title, "", thumb))
                }
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { e.printStackTrace() }
    return out.distinctBy { it.id }
}

fun parseUserPlaylists(response: JsonElement): List<TSukiPlaylist> {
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
            playlists.add(TSukiPlaylist(id, title, subtitle, ImageUrlPolicy.normalizeImageUrl(thumb)))
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseUserPlaylists error: ${e.message}")
    }
    return playlists.distinctBy { it.id }
}

fun extractTwoRowThumbnail(renderer: JsonObject): String? =
    ImageUrlPolicy.normalizeImageUrl(
        renderer["thumbnailRenderer"]?.jsonObject?.get("musicThumbnailRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
            ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
            ?: renderer["thumbnail"]?.jsonObject?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
    )


fun parseWebGridFeedResponse(root: JsonObject, isContinuation: Boolean): ForYouPage {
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

fun parseFeedFilterChips(chipArray: JsonArray?): List<YouTubeFeedChip> {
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

fun parseRichSectionShorts(items: JsonArray): List<MediaTrack> {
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

fun parseShortsLockupViewModel(lockup: JsonObject): MediaTrack? {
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

fun parseReelItemRenderer(renderer: JsonObject): MediaTrack? {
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

fun parseRichGridItems(items: JsonArray): List<MediaTrack> {
    val tracks = mutableListOf<MediaTrack>()
    for (item in items) {
        val content = item.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject
        val videoRenderer = content?.get("videoRenderer")?.jsonObject
            ?: item.jsonObject["videoRenderer"]?.jsonObject
            ?: item.jsonObject["itemSectionRenderer"]?.jsonObject
                ?.get("contents")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("videoRenderer")?.jsonObject
        val track = videoRenderer?.let { VideoSearchParser.parseVideoRenderer(it) }

            ?: content?.get("lockupViewModel")?.jsonObject?.let { VideoSearchParser.parseLockupViewModel(it) }
        if (track != null) tracks.add(track)
    }
    return tracks
}

fun extractGridContinuation(gridObj: JsonObject?, items: JsonArray?): String? {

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


fun parseAccountChannels(response: JsonElement): List<TSukiAccountChannel> {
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
        Log.w(INNERTUBE_TAG, "parseAccountChannels error: ${e.message}")
    }
    return channels.distinctBy { it.channelId }
}

fun parseGuideEntryChannel(renderer: JsonObject): TSukiAccountChannel? {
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

fun parseFEChannelsResponse(root: JsonObject): Pair<List<TSukiAccountChannel>, String?> {
    val channels = mutableListOf<TSukiAccountChannel>()
    var continuation: String? = null

    fun parseChannelItem(renderer: JsonObject) {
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
            obj["channelRenderer"]?.jsonObject?.let { parseChannelItem(it) }
            obj["gridChannelRenderer"]?.jsonObject?.let { parseChannelItem(it) }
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


fun parseMusicPersonalizedFeed(root: JsonElement): MusicPersonalizedFeed {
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
                val tracks = MusicSearchParser.parseMusicShelfItems(items, title)
                if (tracks.isNotEmpty()) sections.add(TSukiFeedSection(title, tracks))

                val isCommunityShelf = title.contains("comunidad", ignoreCase = true) ||
                    title.contains("community", ignoreCase = true)
                for (entry in items) {
                    val renderer = entry.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                        ?: entry.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                        ?: continue
                    when (val typed = MusicSearchParser.parseMusicRendererTyped(renderer, title)) {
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
                    val pl = MusicSearchParser.extractPlaylistFromRenderer(renderer) ?: continue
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
        Log.w(INNERTUBE_TAG, "parseMusicPersonalizedFeed error: ${e.message}")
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

fun parseMusicContinuationFeed(root: JsonElement): MusicPersonalizedFeed {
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
                val tracks = MusicSearchParser.parseMusicShelfItems(items, title)
                if (tracks.isNotEmpty()) sections.add(TSukiFeedSection(title, tracks))

                val isCommunityShelf = title.contains("comunidad", ignoreCase = true) ||
                    title.contains("community", ignoreCase = true)
                for (entry in items) {
                    val renderer = entry.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                        ?: entry.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                        ?: continue
                    when (val typed = MusicSearchParser.parseMusicRendererTyped(renderer, title)) {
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
                    val pl = MusicSearchParser.extractPlaylistFromRenderer(renderer) ?: continue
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
        Log.w(INNERTUBE_TAG, "parseMusicContinuationFeed error: ${e.message}")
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

fun extractMusicChips(sectionListRenderer: JsonObject?): List<MusicChip> {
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

fun extractMusicContinuation(sectionListRenderer: JsonObject?, contentsArr: JsonArray?, rootObj: JsonObject): String? {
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

fun parseMusicHomeFeed(root: JsonElement): TSukiHomeFeed {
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
                val tracks = MusicSearchParser.parseMusicShelfItems(items, title)
                if (tracks.isNotEmpty()) sections.add(TSukiFeedSection(title, tracks))
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseMusicHomeFeed error: ${e.message}")
    }
    return TSukiHomeFeed(sections)
}


fun parseYouTubeHomeFeed(root: JsonElement): TSukiHomeFeed {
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
                val track = videoRenderer?.let { VideoSearchParser.parseVideoRenderer(it) }

                    ?: content?.get("lockupViewModel")?.jsonObject?.let { VideoSearchParser.parseLockupViewModel(it) }
                    ?: continue
                tracks.add(track)
            }
            if (tracks.isNotEmpty()) {
                sections.add(TSukiFeedSection("Para ti", tracks))
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseYouTubeHomeFeed error: ${e.message}")
    }
    return TSukiHomeFeed(sections)
}


}
