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

internal object ChannelInnerTubeParser {
fun findPlaylistsTabEndpoint(root: JsonElement?): Pair<String, String?>? {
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

private val PLAYLIST_LOCKUP_TYPES = setOf(
    "LOCKUP_CONTENT_TYPE_PLAYLIST",
    "LOCKUP_CONTENT_TYPE_PODCAST",
    "LOCKUP_CONTENT_TYPE_MIX",
    "LOCKUP_CONTENT_TYPE_ALBUM"
)

fun parseChannelPlaylists(root: JsonElement): List<TSukiInnerTubeClient.ChannelPlaylist> {
    val playlists = mutableListOf<TSukiInnerTubeClient.ChannelPlaylist>()
    try {
        InnerTubeJson.collectRenderersByName(root, "lockupViewModel").forEach { lockup ->
            val contentType = lockup["contentType"]?.jsonPrimitive?.contentOrNull
            if (contentType != null && contentType !in PLAYLIST_LOCKUP_TYPES) return@forEach
            val playlistId = lockup["contentId"]?.jsonPrimitive?.content ?: return@forEach
            val metadata = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
            val title = metadata?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.content ?: return@forEach
            val parts = metadata?.get("metadata")?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
                ?.get("metadataRows")?.jsonArray.orEmpty()
                .flatMap { row -> row.jsonObject["metadataParts"]?.jsonArray.orEmpty() }
                .mapNotNull { it.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.content }
            val videos = extractLockupPlaylistBadgeCount(lockup)
                ?: parts.firstOrNull { !it.contains("completa", ignoreCase = true) && !it.contains("full playlist", ignoreCase = true) }
                ?: parts.lastOrNull()
            playlists.add(
                TSukiInnerTubeClient.ChannelPlaylist(
                    playlistId.removePrefix("VL"), title, extractLockupPlaylistThumbnail(lockup), videos
                )
            )
        }
        listOf("gridPlaylistRenderer", "playlistRenderer", "compactPlaylistRenderer")
            .flatMap { InnerTubeJson.collectRenderersByName(root, it) }
            .forEach { renderer ->
                val playlistId = renderer["playlistId"]?.jsonPrimitive?.content ?: return@forEach
                val title = InnerTubeJson.extractRunsOrSimpleText(renderer["title"]?.jsonObject) ?: return@forEach
                val videos = InnerTubeJson.extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
                    ?: InnerTubeJson.extractRunsOrSimpleText(renderer["videoCountShortText"]?.jsonObject)
                    ?: renderer["videoCount"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val countText = videos?.let { if (it.all(Char::isDigit)) "$it videos" else it }
                playlists.add(
                    TSukiInnerTubeClient.ChannelPlaylist(
                        playlistId.removePrefix("VL"), title, extractPlaylistRendererThumbnail(renderer), countText
                    )
                )
            }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseChannelPlaylists error: ${e.message}")
    }
    return playlists.groupBy { it.id }.values.map { same -> same.firstOrNull { it.thumbnailUrl != null } ?: same.first() }
}


fun parseYouTubePlaylistVideos(root: JsonElement): List<MediaTrack> {
    val tracks = mutableListOf<MediaTrack>()
    try {
        InnerTubeJson.collectRenderersByName(root, "playlistVideoRenderer").forEach { renderer ->
            val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: return@forEach
            val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content ?: return@forEach
            val thumb = renderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val durationSec = renderer["lengthText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                ?.let { InnerTubeJson.parseDuration(it) } ?: 0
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
            InnerTubeJson.collectRenderersByName(root, "lockupViewModel").forEach { lockup ->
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
                    ?.let { InnerTubeJson.parseDuration(it.trim()) } ?: 0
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
        Log.w(INNERTUBE_TAG, "parseYouTubePlaylistVideos error: ${e.message}")
    }
    return tracks.distinctBy { it.id }.filter { it.videoId?.length == 11 }
}


fun parseChannelMetadata(response: JsonElement, fallbackName: String): TSukiInnerTubeClient.ChannelMetadata {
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
    var links: List<TSukiInnerTubeClient.ChannelLink> = emptyList()
    var aboutContinuationToken: String? = null
    val availableTabs = mutableListOf<TSukiInnerTubeClient.ChannelTabEndpoint>()
    val homeShelves = mutableListOf<TSukiInnerTubeClient.ChannelHomeShelf>()
    try {
        InnerTubeJson.findFirstRenderer(response, "c4TabbedHeaderRenderer")?.let { header ->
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
        InnerTubeJson.findFirstRenderer(response, "pageHeaderViewModel")?.let { header ->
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
        val seenTabKinds = mutableSetOf<TSukiInnerTubeClient.ChannelTabKind>()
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
                    tabTitle.equals("Principal", ignoreCase = true) -> TSukiInnerTubeClient.ChannelTabKind.HOME
                webUrl.endsWith("/videos", ignoreCase = true) ||
                    tabTitle.equals("Videos", ignoreCase = true) ||
                    tabTitle.equals("Vídeos", ignoreCase = true) -> TSukiInnerTubeClient.ChannelTabKind.VIDEOS
                webUrl.endsWith("/shorts", ignoreCase = true) ||
                    tabTitle.equals("Shorts", ignoreCase = true) -> TSukiInnerTubeClient.ChannelTabKind.SHORTS
                webUrl.endsWith("/streams", ignoreCase = true) ||
                    tabTitle.equals("Live", ignoreCase = true) ||
                    tabTitle.equals("En directo", ignoreCase = true) ||
                    tabTitle.equals("Directos", ignoreCase = true) ||
                    tabTitle.equals("En vivo", ignoreCase = true) -> TSukiInnerTubeClient.ChannelTabKind.LIVE
                webUrl.endsWith("/playlists", ignoreCase = true) ||
                    tabTitle.contains("playlist", ignoreCase = true) ||
                    tabTitle.startsWith("Lista", ignoreCase = true) -> TSukiInnerTubeClient.ChannelTabKind.PLAYLISTS
                else -> null
            }
            if (kind != null && bid.isNotBlank() && seenTabKinds.add(kind)) {
                availableTabs.add(TSukiInnerTubeClient.ChannelTabEndpoint(kind, tabTitle, bid, params))
            }
            if (homeTabObj == null && (tabRenderer["selected"]?.jsonPrimitive?.booleanOrNull == true || kind == TSukiInnerTubeClient.ChannelTabKind.HOME)) {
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
    return TSukiInnerTubeClient.ChannelMetadata(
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

fun findAboutContinuationToken(root: JsonElement?, depth: Int = 0): String? {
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

fun findContinuationCommandToken(root: JsonElement?, depth: Int = 0): String? {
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

fun parseAboutFields(root: JsonElement): TSukiInnerTubeClient.ChannelMetadata {
    var subscriberText: String? = null
    var videoCountText: String? = null
    var description: String? = null
    var viewCountText: String? = null
    var joinedDateText: String? = null
    var country: String? = null
    val links = mutableListOf<TSukiInnerTubeClient.ChannelLink>()

    InnerTubeJson.findFirstRenderer(root, "aboutChannelViewModel")?.let { about ->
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
            links.add(TSukiInnerTubeClient.ChannelLink(linkTitle.ifBlank { rawUrl }, normalized))
        }
    }
    InnerTubeJson.findFirstRenderer(root, "channelAboutFullMetadataRenderer")?.let { about ->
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
                links.add(TSukiInnerTubeClient.ChannelLink(linkTitle.ifBlank { rawUrl }, normalized))
            }
        }
    }
    return TSukiInnerTubeClient.ChannelMetadata(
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

fun parseChannelAboutResponse(root: JsonObject): TSukiInnerTubeClient.ChannelMetadata = parseAboutFields(root)


fun parseChannelHomeShelves(tabRenderer: JsonObject, out: MutableList<TSukiInnerTubeClient.ChannelHomeShelf>) {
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
                        TSukiInnerTubeClient.ChannelHomeShelf(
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
                    .mapNotNull { it.jsonObject["videoRenderer"]?.jsonObject?.let { vr -> VideoSearchParser.parseVideoRenderer(vr) } }
                if (tracks.isNotEmpty()) out.add(TSukiInnerTubeClient.ChannelHomeShelf(shelfTitle, tracks))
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
                        ?: eObj["videoRenderer"]?.jsonObject?.let { VideoSearchParser.parseVideoRenderer(it) }
                        ?: eObj["lockupViewModel"]?.jsonObject?.let { VideoSearchParser.parseLockupViewModel(it) }
                    tr?.copy(isVideoItem = true)
                }
                if (tracks.isNotEmpty()) out.add(TSukiInnerTubeClient.ChannelHomeShelf(shelfTitle, tracks))
            }
            obj["reelShelfRenderer"]?.jsonObject?.let { reel ->
                val shelfTitle = reel["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                    ?: reel["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    ?: "Shorts"
                val shorts = reel["items"]?.jsonArray.orEmpty().mapNotNull { entry ->
                    val eObj = entry.jsonObject
                    eObj["shortsLockupViewModel"]?.jsonObject?.let { BrowseFeedParser.parseShortsLockupViewModel(it) }
                        ?: eObj["reelItemRenderer"]?.jsonObject?.let { BrowseFeedParser.parseReelItemRenderer(it) }
                }
                if (shorts.isNotEmpty()) out.add(TSukiInnerTubeClient.ChannelHomeShelf(shelfTitle, shorts, isShortsShelf = true))
            }
            obj["richShelfRenderer"]?.jsonObject?.let { rich ->
                val shelfTitle = rich["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                    ?: rich["title"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                    ?: "Shorts"
                val shorts = rich["contents"]?.jsonArray.orEmpty().mapNotNull { entry ->
                    val content = entry.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject
                        ?: entry.jsonObject
                    content["shortsLockupViewModel"]?.jsonObject?.let { BrowseFeedParser.parseShortsLockupViewModel(it) }
                        ?: content["reelItemRenderer"]?.jsonObject?.let { BrowseFeedParser.parseReelItemRenderer(it) }
                }
                if (shorts.isNotEmpty()) out.add(TSukiInnerTubeClient.ChannelHomeShelf(shelfTitle, shorts, isShortsShelf = true))
            }
        }
    }
}


fun parseChannelTabResponse(
    root: JsonObject,
    tab: TSukiInnerTubeClient.ChannelTabKind,
    isContinuation: Boolean
): TSukiInnerTubeClient.ChannelVideosPage {
    val sortChips = mutableListOf<TSukiInnerTubeClient.ChannelSortChip>()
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
            sortChips.add(TSukiInnerTubeClient.ChannelSortChip(cleanTitle, token, isSelected))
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
            content["videoRenderer"]?.jsonObject != null -> VideoSearchParser.parseVideoRenderer(content["videoRenderer"]!!.jsonObject)
            content["lockupViewModel"]?.jsonObject != null -> VideoSearchParser.parseLockupViewModel(content["lockupViewModel"]!!.jsonObject)
            content["gridVideoRenderer"]?.jsonObject != null -> parseGridVideoRenderer(content["gridVideoRenderer"]!!.jsonObject)
            content["shortsLockupViewModel"]?.jsonObject != null -> BrowseFeedParser.parseShortsLockupViewModel(content["shortsLockupViewModel"]!!.jsonObject)
            content["reelItemRenderer"]?.jsonObject != null -> BrowseFeedParser.parseReelItemRenderer(content["reelItemRenderer"]!!.jsonObject)
            else -> null
        }
        if (track != null) {
            tracks.add(
                if (tab == TSukiInnerTubeClient.ChannelTabKind.SHORTS) track.copy(isVideoItem = true, isShort = true)
                else track.copy(isVideoItem = true)
            )
        }
    }

    val nextToken = findLastContinuationToken(items)
        ?: root["continuationContents"]?.jsonObject
            ?.get("richGridContinuation")?.jsonObject
            ?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull

    return TSukiInnerTubeClient.ChannelVideosPage(
        tracks = tracks.distinctBy { it.id },
        continuation = nextToken,
        sortChips = sortChips
    )
}


fun findChannelTabContents(root: JsonElement?): JsonArray? {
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

fun findLastContinuationToken(items: JsonArray?): String? {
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

fun parseGridVideoRenderer(renderer: JsonObject): MediaTrack? {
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
        val durationSec = renderer["lengthText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content?.let { InnerTubeJson.parseDuration(it) } ?: 0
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


}
