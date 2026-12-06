package com.example.tsuki.network.video

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class VideoItemLite(
    val id: String,
    val title: String,
    val author: String,
    val durationText: String? = null,
    val durationSeconds: Int? = null,
    val viewCountText: String? = null,
    val publishedTimeText: String? = null,
    val thumbnailUrl: String? = null
)

@Serializable
data class VideoRelatedPage(
    val videos: List<VideoItemLite>,
    val continuation: String?
)

suspend fun fetchRelatedPage(
    videoId: String,
    continuation: String? = null,
    cookie: String? = null,
    visitorData: String? = null
): VideoRelatedPage {
    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData))
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            } else {
                put("videoId", videoId)
            }
        }
        val response = VideoNetworkClient.postInnerTube("next", body, cookie, visitorData)
        if (!continuation.isNullOrBlank()) {
            parseRelatedPageFromContinuation(response)
        } else {
            parseRelatedPageFromWatchNext(response)
        }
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
    val id = lockup["contentId"].asString()?.takeIf { it.isNotBlank() }
        ?: lockup["rendererContext"]?.asObject()
            ?.get("commandContext")?.asObject()
            ?.get("onTap")?.asObject()
            ?.get("innertubeCommand")?.asObject()
            ?.get("watchEndpoint")?.asObject()
            ?.get("videoId")?.asString()
        ?: return null

    val meta = lockup["metadata"]?.asObject()?.get("lockupMetadataViewModel")?.asObject()
    val title = meta?.get("title").extractText().orEmpty()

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

    val thumb = lockup["contentImage"]?.asObject()
        ?.get("thumbnailViewModel")?.asObject()
        ?.get("image").extractBestThumbnail()

    var durationText: String? = null
    val overlays = lockup["contentImage"]?.asObject()
        ?.get("thumbnailViewModel")?.asObject()
        ?.get("overlays")?.asArray()
    if (overlays != null) {
        for (overlay in overlays) {
            val badges = overlay.asObject()
                ?.get("thumbnailBottomOverlayViewModel")?.asObject()
                ?.get("badges")?.asArray()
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
        thumbnailUrl = thumb
    )
}

private fun parseCompactVideoRenderer(compact: JsonObject): VideoItemLite? {
    val id = compact["videoId"].asString()?.takeIf { it.isNotBlank() } ?: return null
    val title = compact["title"].extractText().orEmpty()
    val author = compact["shortBylineText"].extractText()
        ?: compact["longBylineText"].extractText()
        ?: ""
    val thumb = compact["thumbnail"].extractBestThumbnail()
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
        thumbnailUrl = thumb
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
