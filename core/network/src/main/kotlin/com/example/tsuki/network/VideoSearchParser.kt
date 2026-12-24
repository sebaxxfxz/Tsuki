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

internal object VideoSearchParser {
fun parseVideoSearchPage(root: JsonElement): VideoSearchPage {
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
                val contTok = InnerTubeJson.extractContinuationItemToken(secObj)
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
                    val contTok = InnerTubeJson.extractContinuationItemToken(entryObj)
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

fun parseVideoSearchItemArray(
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

fun parseSingleVideoSearchEntry(
    obj: JsonObject,
    out: MutableList<VideoSearchItem>
): String? {
    obj["didYouMeanRenderer"]?.jsonObject?.let { dym ->
        val corrected = InnerTubeJson.extractRunsOrSimpleText(dym["correctedQuery"]?.jsonObject)
        if (!corrected.isNullOrBlank()) return corrected
    }
    obj["showingResultsForRenderer"]?.jsonObject?.let { srf ->
        val corrected = InnerTubeJson.extractRunsOrSimpleText(srf["correctedQuery"]?.jsonObject)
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


fun parseChannelRenderer(renderer: JsonObject): YouTubeExtractor.ChannelResult? {
    return try {
        val channelId = renderer["channelId"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: return null
        val name = InnerTubeJson.extractRunsOrSimpleText(renderer["title"]?.jsonObject) ?: return null
        val rawAvatar = renderer["thumbnail"]?.jsonObject
            ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull
        val avatar = when {
            rawAvatar == null -> null
            rawAvatar.startsWith("//") -> "https:$rawAvatar"
            else -> rawAvatar
        }
        val subText = InnerTubeJson.extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
            ?.takeIf { it.contains("@") || it.contains("sub", ignoreCase = true) || it.contains("susc", ignoreCase = true) }
            ?: InnerTubeJson.extractRunsOrSimpleText(renderer["subscriberCountText"]?.jsonObject)
        val videoText = InnerTubeJson.extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
            ?.takeIf { it != subText }
        val description = InnerTubeJson.extractRunsOrSimpleText(renderer["descriptionSnippet"]?.jsonObject)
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

fun parsePlaylistRenderer(renderer: JsonObject): TSukiPlaylist? {
    return try {
        val playlistId = renderer["playlistId"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: return null
        val title = InnerTubeJson.extractRunsOrSimpleText(renderer["title"]?.jsonObject) ?: return null
        val author = InnerTubeJson.extractRunsOrSimpleText(renderer["shortBylineText"]?.jsonObject)
            ?: InnerTubeJson.extractRunsOrSimpleText(renderer["longBylineText"]?.jsonObject)
        val videoCount = renderer["videoCount"]?.jsonPrimitive?.contentOrNull
            ?: InnerTubeJson.extractRunsOrSimpleText(renderer["videoCountText"]?.jsonObject)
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

fun parseLockupPlaylist(lockup: JsonObject): TSukiPlaylist? {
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


fun parseLockupViewModel(lockup: JsonObject): MediaTrack? {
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
        val durationSec = durationText?.let { InnerTubeJson.parseDuration(it.trim()) } ?: 0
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

fun parseVideoRenderer(renderer: JsonObject): MediaTrack? {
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
            ?.get("simpleText")?.jsonPrimitive?.content?.let { InnerTubeJson.parseDuration(it) } ?: 0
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


}
