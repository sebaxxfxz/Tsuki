package com.example.tsuki.network

import android.util.Log
import com.example.tsuki.artist.ArtistBrowseOutcome
import com.example.tsuki.artist.ArtistLoadResult
import com.example.tsuki.artist.ArtistLoader
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.artist.ArtistRelease
import com.example.tsuki.artist.SimilarArtist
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

internal object AlbumArtistParser {
fun responsiveAlbumHeaders(root: JsonElement): Sequence<JsonObject> = sequence {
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

fun extractResponsiveHeaderButtonPlaylistId(root: JsonElement): String? {
    for (h in responsiveAlbumHeaders(root)) {
        h["buttons"]?.jsonArray?.forEach { b ->
            val ep = b.jsonObject["musicPlayButtonRenderer"]?.jsonObject?.get("playNavigationEndpoint")?.jsonObject ?: return@forEach
            ep["watchEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.content?.let { return it }
            ep["watchPlaylistEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.content?.let { return it }
        }
    }
    return null
}

fun parseResponsiveAlbumHeader(root: JsonElement, browseId: String, trackCount: Int): MusicAlbumItem? {
    for (h in responsiveAlbumHeaders(root)) {
        val title = h["title"]?.jsonObject?.get("runs")?.jsonArray
            ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
            ?.takeIf { it.isNotBlank() } ?: continue
        val subtitle = h["subtitle"]?.jsonObject?.get("runs")?.jsonArray
            ?.joinToString(" ") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" } ?: ""
        val straplineArtist = h["straplineTextOne"]?.jsonObject?.get("runs")?.jsonArray
            ?.let { MusicSearchParser.extractArtistAndAlbumFromRuns(it).first }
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


fun parseAlbumBrowse(root: JsonElement): AlbumDetail? {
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
        val body = MusicSearchParser.typedSubtitleBody(subtitle)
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
                tracks.addAll(MusicSearchParser.parseMusicShelfItems(JsonArray(filtered), ""))
            }
        }
        val enriched = tracks.map { track ->
            track.copy(
                album = if (track.album.isBlank()) title else track.album,
                artist = if ((track.artist.isBlank() || track.artist == "YouTube Music") && artist.isNotBlank()) artist else track.artist,
                artworkUrl = if ((track.artworkUrl.isNullOrBlank() || track.artworkUrl?.contains("hqdefault.jpg") == true) && thumbnails.isNotEmpty()) thumbnails.last() else track.artworkUrl
            )
        }
        AlbumDetail(
            header = MusicAlbumItem(
                browseId = "",
                title = title,
                artist = artist,
                year = year,
                thumbnails = thumbnails,
                trackCount = countPart?.let { MusicSearchParser.typedTrackCount(listOf(it)) } ?: enriched.size
            ),
            tracks = enriched
        )
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseAlbumBrowse error: ${e.message}")
        null
    }
}


fun extractArtistText(node: JsonObject?): String? {
    if (node == null) return null
    node["simpleText"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    return node["runs"]?.jsonArray
        ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
        ?.joinToString("")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

fun extractHeaderStats(headerRenderer: JsonObject): Pair<String?, String?> {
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

fun extractHeaderChannelId(headerRenderer: JsonObject, fallbackBrowseId: String): String? {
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

fun extractHeaderRadioPlaylistId(headerRenderer: JsonObject): String? {
    val startRadio = headerRenderer["startRadioButton"]?.jsonObject ?: return null
    val nav = startRadio["buttonRenderer"]?.jsonObject?.get("navigationEndpoint")?.jsonObject
        ?: startRadio["navigationEndpoint"]?.jsonObject
        ?: return null
    return nav["watchPlaylistEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
        ?.takeIf { it.isNotBlank() }
        ?: nav["watchEndpoint"]?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
}

fun extractHeaderAvatarUrl(headerRenderer: JsonObject): String? {
    val foreground = headerRenderer["foregroundThumbnail"]?.jsonObject
        ?.get("musicThumbnailRenderer")?.jsonObject
        ?.get("thumbnail")?.jsonObject
        ?.get("thumbnails")?.jsonArray
        ?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }
        ?.lastOrNull()
    return MusicSearchParser.typedRendererThumbnails(headerRenderer).lastOrNull()
        ?: foreground
        ?: headerRenderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
            ?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }?.lastOrNull()
        ?: headerRenderer["thumbnails"]?.jsonArray
            ?.mapNotNull { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }?.lastOrNull()
}

fun parseArtistBrowse(root: JsonElement, browseId: String = ""): ArtistPage? {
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
        val similarArtists = LinkedHashMap<String, SimilarArtist>()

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
                        topSongs.addAll(MusicSearchParser.parseMusicShelfItems(JsonArray(filtered), ""))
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
                        val pageType = nav["browseEndpoint"]?.jsonObject
                            ?.get("browseEndpointContextSupportedConfigs")?.jsonObject
                            ?.get("browseEndpointContextMusicConfig")?.jsonObject
                            ?.get("pageType")?.jsonPrimitive?.contentOrNull
                        if (itemBrowseId.startsWith("UC") || pageType == "MUSIC_PAGE_TYPE_ARTIST") {
                            val similarName = MusicSearchParser.typedRendererTitle(renderer) ?: return@forEach
                            if (similarArtists.size < 15 && itemBrowseId !in similarArtists) {
                                similarArtists[itemBrowseId] = SimilarArtist(
                                    browseId = itemBrowseId,
                                    name = similarName,
                                    avatarUrl = MusicSearchParser.typedRendererThumbnails(renderer).lastOrNull(),
                                    subtitle = MusicSearchParser.typedRendererSubtitle(renderer)
                                )
                            }
                            return@forEach
                        }
                        if (!itemBrowseId.startsWith("MPRE")) return@forEach
                        val album = parseCarouselAlbumItem(itemObj, name) ?: return@forEach
                        val rawSubtitle = MusicSearchParser.typedRendererSubtitle(renderer)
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
            releases = ArtistReleaseClassifier.dedupeReleases(releases),
            description = extractArtistText(headerRenderer["description"]?.jsonObject)?.trim()?.takeIf { it.isNotBlank() },
            similarArtists = similarArtists.values.toList()
        )
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parseArtistBrowse error: ${e.message}")
        null
    }
}

fun parseCarouselAlbumItem(obj: JsonObject, fallbackArtist: String): MusicAlbumItem? {
    return try {
        val renderer = obj["musicTwoRowItemRenderer"]?.jsonObject ?: return null
        val browseId = renderer["navigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.content
            ?.takeIf { it.startsWith("MPRE") } ?: return null
        val title = MusicSearchParser.typedRendererTitle(renderer) ?: return null
        val body = MusicSearchParser.typedSubtitleBody(MusicSearchParser.typedRendererSubtitle(renderer))
        val year = body.lastOrNull()?.takeIf { typedYearRegex.matches(it) }
        val countPart = body.firstOrNull { typedTrackCountRegex.containsMatchIn(it) }
        val artist = body.filter { it != year && it != countPart }.joinToString(" • ").ifBlank { fallbackArtist }
        MusicAlbumItem(
            browseId = browseId,
            title = title,
            artist = artist,
            year = year,
            thumbnails = MusicSearchParser.typedRendererThumbnails(renderer),
            trackCount = countPart?.let { MusicSearchParser.typedTrackCount(listOf(it)) }
        )
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

fun extractPlaylistContinuation(response: JsonElement): String? {
    try {
        response.jsonObject["contents"]?.jsonObject?.get("twoColumnBrowseResultsRenderer")?.jsonObject?.let { two ->
            two["secondaryContents"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray?.forEach { sec ->
                val shelf = sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject
                    ?: sec.jsonObject["musicShelfRenderer"]?.jsonObject ?: return@forEach
                shelf["continuations"]?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                shelf["contents"]?.jsonArray?.let { contentsArr ->
                    ChannelInnerTubeParser.findLastContinuationToken(contentsArr)?.let { return it }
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
                item.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
                item.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        response.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
            cont["musicPlaylistShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["musicShelfContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["sectionListContinuation"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            cont["musicPlaylistShelfContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
            cont["musicShelfContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
            cont["sectionListContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { secArr ->
                secArr.forEach { sec ->
                    sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { ChannelInnerTubeParser.findLastContinuationToken(it)?.let { t -> return t } }
                    sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        response.jsonObject["onResponseReceivedActions"]?.jsonArray?.forEach { action ->
            val items = action.jsonObject["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray ?: return@forEach
            ChannelInnerTubeParser.findLastContinuationToken(items)?.let { return it }
            items.forEach { el ->
                el.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        response.jsonObject["contents"]?.jsonObject?.get("singleColumnBrowseResultsRenderer")?.jsonObject?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("continuations")?.jsonArray?.firstOrNull()?.jsonObject?.get("nextContinuationData")?.jsonObject?.get("continuation")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { return it }
    } catch (_: Exception) {}
    return null
}

fun parsePlaylistTracks(response: JsonElement): List<MediaTrack> {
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
                tracks.addAll(MusicSearchParser.parseMusicShelfItems(JsonArray(filtered), ""))
            }
            if (tracks.isNotEmpty()) return tracks.distinctBy { it.id }
        }
        response.jsonObject["continuationContents"]?.jsonObject?.let { cont ->
            val shelfCont = cont["musicPlaylistShelfContinuation"]?.jsonObject ?: cont["musicShelfContinuation"]?.jsonObject
            shelfCont?.get("contents")?.jsonArray?.let { arr ->
                val filtered = arr.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                tracks.addAll(MusicSearchParser.parseMusicShelfItems(JsonArray(filtered), ""))
                if (tracks.isNotEmpty()) return tracks.distinctBy { it.id }
            }
            cont["sectionListContinuation"]?.jsonObject?.get("contents")?.jsonArray?.let { secArr ->
                for (sec in secArr) {
                    val items = sec.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray
                        ?: sec.jsonObject["musicShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray ?: continue
                    val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                    tracks.addAll(MusicSearchParser.parseMusicShelfItems(JsonArray(filtered), ""))
                }
                if (tracks.isNotEmpty()) return tracks.distinctBy { it.id }
            }
        }
        response.jsonObject["onResponseReceivedActions"]?.jsonArray?.forEach { action ->
            val items = action.jsonObject["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray ?: return@forEach
            val filtered = items.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
            val parsed = MusicSearchParser.parseMusicShelfItems(JsonArray(filtered), "")
            if (parsed.isNotEmpty()) tracks.addAll(parsed)
            items.forEach { el ->
                el.jsonObject["musicPlaylistShelfRenderer"]?.jsonObject?.get("contents")?.jsonArray?.let { sub ->
                    val f = sub.filter { !it.jsonObject.containsKey("continuationItemRenderer") }
                    tracks.addAll(MusicSearchParser.parseMusicShelfItems(JsonArray(f), ""))
                }
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Log.w(INNERTUBE_TAG, "parsePlaylistTracks error: ${e.message}")
    }
    return tracks.distinctBy { it.id }
}


}
