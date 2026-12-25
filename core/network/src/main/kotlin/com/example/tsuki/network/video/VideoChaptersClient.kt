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
data class VideoChapter(
    val title: String,
    val startTimeSeconds: Int,
    val thumbnailUrl: String? = null
)

suspend fun fetchVideoChapters(
    videoId: String,
    cookie: String? = null,
    visitorData: String? = null
): List<VideoChapter>? {
    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData))
            put("videoId", videoId)
        }
        val response = VideoNetworkClient.postInnerTube("next", body, cookie, visitorData)
        if ((response as? JsonObject)?.containsKey("error") == true) null else parseChaptersFromWatchNext(response)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
    }
}

fun parseChaptersFromWatchNext(watchNextJson: JsonElement): List<VideoChapter> {
    return try {
        val rootObj = watchNextJson.asObject() ?: return emptyList()
        val panels = rootObj["engagementPanels"]?.asArray() ?: return emptyList()

        val chapterPanelIds = listOf(
            "engagement-panel-macro-markers-description-chapters",
            "engagement-panel-macro-markers-auto-chapters"
        )

        for (panelId in chapterPanelIds) {
            val chapters = extractChaptersFromPanel(panels, panelId)
            if (chapters.isNotEmpty()) {
                return chapters.sortedBy { it.startTimeSeconds }
            }
        }

        emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}

private fun extractChaptersFromPanel(panels: JsonArray, targetPanelId: String): List<VideoChapter> {
    val results = mutableListOf<VideoChapter>()

    for (panel in panels) {
        val renderer = panel.asObject()?.get("engagementPanelSectionListRenderer")?.asObject() ?: continue
        val panelIdentifier = renderer["panelIdentifier"].asString().orEmpty()
        if (panelIdentifier != targetPanelId) continue

        val content = renderer["content"]?.asObject() ?: continue
        val macroMarkers = content["macroMarkersListRenderer"]?.asObject() ?: continue
        val contents = macroMarkers["contents"]?.asArray() ?: continue

        for (item in contents) {
            val listItem = item.asObject()?.get("macroMarkersListItemRenderer")?.asObject() ?: continue
            val title = listItem["title"].extractText()?.takeIf { it.isNotBlank() } ?: continue

            val watchEndpoint = listItem["onTap"]?.asObject()?.get("watchEndpoint")?.asObject()
            val rawStart = (watchEndpoint?.get("startTimeSeconds") as? JsonPrimitive)?.content
            val startTimeSec = rawStart?.toDoubleOrNull()?.toInt()
                ?: parseTimestampToSeconds(listItem["timeDescription"].extractText())
                ?: continue

            val thumbnail = listItem["thumbnail"].extractBestThumbnail()

            results.add(
                VideoChapter(
                    title = title,
                    startTimeSeconds = startTimeSec,
                    thumbnailUrl = thumbnail
                )
            )
        }
    }

    return results
}
