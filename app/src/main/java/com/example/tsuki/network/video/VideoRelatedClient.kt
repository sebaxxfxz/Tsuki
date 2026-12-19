package com.example.tsuki.network.video

import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class VideoItemLite(
    val id: String,
    val title: String,
    val author: String,
    val durationText: String? = null,
    val durationSeconds: Int? = null,
    val viewCountText: String? = null,
    val publishedTimeText: String? = null,
    val thumbnailUrl: String? = null,
    val channelId: String? = null,
    val channelAvatarUrl: String? = null
)

@Serializable
data class VideoRelatedPage(
    val videos: List<VideoItemLite>,
    val continuation: String?
)

private const val RELATED_CACHE_MAX_SIZE = 40
private val relatedCacheLock = Any()
private val relatedPageCache = LinkedHashMap<String, VideoRelatedPage>(64, 0.75f, true)
private val relatedInFlight = ConcurrentHashMap<String, CompletableDeferred<VideoRelatedPage>>()

private fun relatedCacheKey(videoId: String, cookie: String?, dataSyncId: String?): String {
    return "$videoId|${cookie.orEmpty().hashCode()}|${dataSyncId.orEmpty()}"
}

fun getCachedRelatedPage(
    videoId: String,
    cookie: String? = null,
    dataSyncId: String? = null
): VideoRelatedPage? {
    val key = relatedCacheKey(videoId, cookie, dataSyncId)
    return synchronized(relatedCacheLock) { relatedPageCache[key] }
}

private fun putCachedRelatedPage(key: String, page: VideoRelatedPage) {
    if (page.videos.isEmpty()) return
    synchronized(relatedCacheLock) {
        if (relatedPageCache.size >= RELATED_CACHE_MAX_SIZE && !relatedPageCache.containsKey(key)) {
            val eldestKey = relatedPageCache.entries.firstOrNull()?.key
            if (eldestKey != null) relatedPageCache.remove(eldestKey)
        }
        relatedPageCache[key] = page
    }
}

fun VideoItemLite.toMediaTrack(): MediaTrack {
    val durMs = (this.durationSeconds ?: 0) * 1000L
    return MediaTrack(
        id = this.id,
        title = this.title,
        artist = this.author,
        artworkUrl = this.thumbnailUrl,
        durationMs = durMs,
        videoId = this.id,
        channelId = this.channelId.orEmpty(),
        channelThumbnailUrl = this.channelAvatarUrl,
        viewCountText = this.viewCountText,
        publishedTimeText = this.publishedTimeText,
        isVideoItem = true
    )
}

suspend fun fetchRelatedPage(
    videoId: String,
    continuation: String? = null,
    cookie: String? = null,
    visitorData: String? = null,
    dataSyncId: String? = null
): VideoRelatedPage {
    val isFirstPage = continuation.isNullOrBlank()
    if (isFirstPage) {
        val key = relatedCacheKey(videoId, cookie, dataSyncId)
        synchronized(relatedCacheLock) { relatedPageCache[key] }?.let { return it }
        val newDeferred = CompletableDeferred<VideoRelatedPage>()
        val existing = relatedInFlight.putIfAbsent(key, newDeferred)
        if (existing != null) {
            return existing.await()
        }
        return try {
            val body = buildJsonObject {
                put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
                put("videoId", videoId)
            }
            val response = VideoNetworkClient.postInnerTube("next", body, cookie, visitorData)
            val parsed = parseRelatedPageFromWatchNext(response)
            val filtered = parsed.copy(videos = parsed.videos.filter { it.id != videoId })
            if (filtered.videos.isNotEmpty()) {
                putCachedRelatedPage(key, filtered)
            }
            newDeferred.complete(filtered)
            filtered
        } catch (e: Exception) {
            if (e is CancellationException) {
                newDeferred.cancel(e)
                throw e
            }
            val empty = VideoRelatedPage(emptyList(), null)
            newDeferred.complete(empty)
            empty
        } finally {
            relatedInFlight.remove(key, newDeferred)
        }
    }

    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
            put("continuation", continuation)
        }
        val response = VideoNetworkClient.postInnerTube("next", body, cookie, visitorData)
        val parsed = parseRelatedPageFromContinuation(response)
        parsed.copy(videos = parsed.videos.filter { it.id != videoId })
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        VideoRelatedPage(emptyList(), null)
    }
}

fun parseRelatedPageFromWatchNext(watchNextJson: JsonElement): VideoRelatedPage {
    return try {
        val rootObj = watchNextJson.asObject() ?: return VideoRelatedPage(emptyList(), null)
        val contents = rootObj["contents"]?.asObject()
        val twoCol = contents?.get("twoColumnWatchNextResults")?.asObject()
        val secondary = twoCol?.get("secondaryResults")?.asObject()
        val nestedSecondary = secondary?.get("secondaryResults")?.asObject() ?: secondary
        val results = nestedSecondary?.get("results")?.asArray()
            ?: nestedSecondary?.get("sectionListRenderer")?.asObject()?.get("contents")?.asArray()
            ?: emptyList<JsonElement>()

        parseRelatedItems(results)
    } catch (e: Exception) {
        VideoRelatedPage(emptyList(), null)
    }
}

fun parseRelatedPageFromContinuation(continuationJson: JsonElement): VideoRelatedPage {
    return try {
        val rootObj = continuationJson.asObject() ?: return VideoRelatedPage(emptyList(), null)
        val endpoints = rootObj["onResponseReceivedEndpoints"]?.asArray() ?: emptyList<JsonElement>()
        val collectedItems = mutableListOf<JsonElement>()

        for (ep in endpoints) {
            val epObj = ep.asObject() ?: continue
            val action = epObj["appendContinuationItemsAction"]?.asObject()
                ?: epObj["reloadContinuationItemsCommand"]?.asObject()
            val continuationItems = action?.get("continuationItems")?.asArray()
            if (continuationItems != null) {
                collectedItems.addAll(continuationItems)
            }
        }

        parseRelatedItems(collectedItems)
    } catch (e: Exception) {
        VideoRelatedPage(emptyList(), null)
    }
}

private fun parseRelatedItems(items: List<JsonElement>): VideoRelatedPage {
    val videos = mutableListOf<VideoItemLite>()
    val seenIds = mutableSetOf<String>()
    var nextContinuation: String? = null

    fun processItem(element: JsonElement) {
        val item = element.asObject() ?: return

        val itemSec = item["itemSectionRenderer"]?.asObject()
        if (itemSec != null) {
            val secContents = itemSec["contents"]?.asArray()
            if (secContents != null) {
                for (si in secContents) {
                    processItem(si)
                }
            }
            return
        }

        val lockup = item["lockupViewModel"]?.asObject()
        if (lockup != null) {
            val parsed = parseLockupViewModel(lockup)
            if (parsed != null && seenIds.add(parsed.id)) {
                videos.add(parsed)
            }
            return
        }

        val compact = item["compactVideoRenderer"]?.asObject()
        if (compact != null) {
            val parsed = parseCompactVideoRenderer(compact)
            if (parsed != null && seenIds.add(parsed.id)) {
                videos.add(parsed)
            }
            return
        }

        val autoplay = item["compactAutoplayRenderer"]?.asObject()
        if (autoplay != null) {
            val autoplayContents = autoplay["contents"]?.asArray()
            if (autoplayContents != null) {
                for (ac in autoplayContents) {
                    processItem(ac)
                }
            }
            return
        }

        val continuationItem = item["continuationItemRenderer"]?.asObject()
        if (continuationItem != null && nextContinuation == null) {
            nextContinuation = extractContinuationToken(continuationItem)
        }
    }

    for (element in items) {
        processItem(element)
    }

    return VideoRelatedPage(videos = videos, continuation = nextContinuation)
}

private fun parseLockupViewModel(lockup: JsonObject): VideoItemLite? {
    val contentType = lockup["contentType"].asString()
    if (contentType != null && contentType != "LOCKUP_CONTENT_TYPE_VIDEO") return null

    val watchVideoId = lockup["rendererContext"]?.asObject()
        ?.get("commandContext")?.asObject()
        ?.get("onTap")?.asObject()
        ?.get("innertubeCommand")?.asObject()
        ?.get("watchEndpoint")?.asObject()
        ?.get("videoId").asString()
    val rawContentId = lockup["contentId"].asString()?.takeIf { it.isNotBlank() }
    val isNonVideoPrefix = rawContentId != null && (
        rawContentId.startsWith("PL") ||
            rawContentId.startsWith("RD") ||
            rawContentId.startsWith("OLAK") ||
            rawContentId.startsWith("VL") ||
            rawContentId.startsWith("UC")
        )
    val id = when {
        rawContentId != null && !isNonVideoPrefix -> rawContentId
        !watchVideoId.isNullOrBlank() -> watchVideoId
        else -> null
    } ?: return null

    val meta = lockup["metadata"]?.asObject()?.get("lockupMetadataViewModel")?.asObject()
    val title = meta?.get("title").extractText().orEmpty()
    if (title.isBlank()) return null

    val contentMeta = meta?.get("metadata")?.asObject()?.get("contentMetadataViewModel")?.asObject()
    val rows = contentMeta?.get("metadataRows")?.asArray()
    var author = ""
    var views: String? = null
    var published: String? = null

    if (rows != null && rows.isNotEmpty()) {
        val row0Parts = rows.getOrNull(0)?.asObject()?.get("metadataParts")?.asArray()
        author = row0Parts?.getOrNull(0)?.asObject()?.get("text").extractText()
            ?: row0Parts?.getOrNull(0).extractText().orEmpty()

        val row1Parts = rows.getOrNull(1)?.asObject()?.get("metadataParts")?.asArray()
        if (row1Parts != null && row1Parts.isNotEmpty()) {
            views = row1Parts.getOrNull(0)?.asObject()?.get("text").extractText()
                ?: row1Parts.getOrNull(0).extractText()
            published = row1Parts.getOrNull(1)?.asObject()?.get("text").extractText()
                ?: row1Parts.getOrNull(1).extractText()
        } else if (row0Parts != null && row0Parts.size > 1) {
            views = row0Parts.getOrNull(1)?.asObject()?.get("text").extractText()
                ?: row0Parts.getOrNull(1).extractText()
            published = row0Parts.getOrNull(2)?.asObject()?.get("text").extractText()
                ?: row0Parts.getOrNull(2).extractText()
        }
    }

    val thumb = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(
        lockup["contentImage"]?.asObject()
            ?.get("thumbnailViewModel")?.asObject()
            ?.get("image").extractBestThumbnail()
    )

    val metaImage = meta?.get("image")?.asObject()
    val decoratedAvatar = metaImage?.get("decoratedAvatarViewModel")?.asObject()
    val channelAvatar = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(
        decoratedAvatar?.get("avatar")?.asObject()
            ?.get("avatarViewModel")?.asObject()
            ?.get("image").extractBestThumbnail()
            ?: metaImage?.get("avatarViewModel")?.asObject()
                ?.get("image").extractBestThumbnail()
    )
    val channelId = decoratedAvatar?.get("rendererContext")?.asObject()
        ?.get("commandContext")?.asObject()
        ?.get("onTap")?.asObject()
        ?.get("innertubeCommand")?.asObject()
        ?.get("browseEndpoint")?.asObject()
        ?.get("browseId").asString()
        ?: rows?.getOrNull(0)?.asObject()
            ?.get("metadataParts")?.asArray()?.getOrNull(0)?.asObject()
            ?.get("text")?.asObject()
            ?.get("commandRuns")?.asArray()?.getOrNull(0)?.asObject()
            ?.get("onTap")?.asObject()
            ?.get("innertubeCommand")?.asObject()
            ?.get("browseEndpoint")?.asObject()
            ?.get("browseId").asString()

    var durationText: String? = null
    val overlays = lockup["contentImage"]?.asObject()
        ?.get("thumbnailViewModel")?.asObject()
        ?.get("overlays")?.asArray()
    if (overlays != null) {
        for (overlay in overlays) {
            val ovObj = overlay.asObject() ?: continue
            val badges = ovObj["thumbnailBottomOverlayViewModel"]?.asObject()
                ?.get("badges")?.asArray()
                ?: ovObj["thumbnailOverlayBadgeViewModel"]?.asObject()
                    ?.get("thumbnailBadges")?.asArray()
            if (badges != null) {
                for (badge in badges) {
                    val text = badge.asObject()
                        ?.get("thumbnailBadgeViewModel")?.asObject()
                        ?.get("text").asString()
                    if (!text.isNullOrBlank() && text.contains(":")) {
                        durationText = text
                        break
                    }
                }
            }
            if (durationText != null) break
        }
    }

    val durationSec = parseTimestampToSeconds(durationText)

    return VideoItemLite(
        id = id,
        title = title,
        author = author,
        durationText = durationText,
        durationSeconds = durationSec,
        viewCountText = views,
        publishedTimeText = published,
        thumbnailUrl = thumb,
        channelId = channelId,
        channelAvatarUrl = channelAvatar
    )
}

private fun parseCompactVideoRenderer(compact: JsonObject): VideoItemLite? {
    val id = compact["videoId"].asString()?.takeIf { it.isNotBlank() } ?: return null
    val title = compact["title"].extractText().orEmpty()
    val author = compact["shortBylineText"].extractText()
        ?: compact["longBylineText"].extractText()
        ?: ""
    val thumb = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(
        compact["thumbnail"].extractBestThumbnail()
    )
    val channelAvatar = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(
        compact["channelThumbnail"].extractBestThumbnail()
    )
    val channelId = compact["shortBylineText"]?.asObject()
        ?.get("runs")?.asArray()?.getOrNull(0)?.asObject()
        ?.get("navigationEndpoint")?.asObject()
        ?.get("browseEndpoint")?.asObject()
        ?.get("browseId").asString()
        ?: compact["longBylineText"]?.asObject()
            ?.get("runs")?.asArray()?.getOrNull(0)?.asObject()
            ?.get("navigationEndpoint")?.asObject()
            ?.get("browseEndpoint")?.asObject()
            ?.get("browseId").asString()
    val durationText = compact["lengthText"].extractText()
    val durationSec = parseTimestampToSeconds(durationText)
    val views = compact["viewCountText"].extractText()
        ?: compact["shortViewCountText"].extractText()
    val published = compact["publishedTimeText"].extractText()

    return VideoItemLite(
        id = id,
        title = title,
        author = author,
        durationText = durationText,
        durationSeconds = durationSec,
        viewCountText = views,
        publishedTimeText = published,
        thumbnailUrl = thumb,
        channelId = channelId,
        channelAvatarUrl = channelAvatar
    )
}

private fun extractContinuationToken(cir: JsonObject): String? {
    return cir["continuationEndpoint"]?.asObject()
        ?.get("continuationCommand")?.asObject()
        ?.get("token").asString()
        ?: cir["button"]?.asObject()
            ?.get("buttonRenderer")?.asObject()
            ?.get("command")?.asObject()
            ?.get("continuationCommand")?.asObject()
            ?.get("token").asString()
}
