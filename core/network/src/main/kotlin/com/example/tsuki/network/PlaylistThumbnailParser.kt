package com.example.tsuki.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

private fun JsonElement?.path(vararg keys: String): JsonElement? =
    keys.fold(this) { node, key -> (node as? JsonObject)?.get(key) }

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonElement?.items(): List<JsonElement> = (this as? JsonArray).orEmpty()

private fun largestImageUrl(images: JsonElement?): String? =
    images.items()
        .filter { it.path("url").text() != null }
        .asReversed()
        .maxByOrNull { (it.path("width") as? JsonPrimitive)?.intOrNull ?: 0 }
        .path("url").text()

private fun videoThumbnailUrl(videoId: JsonElement?): String? =
    videoId.text()?.takeIf { it.length == 11 }?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

private fun lockupThumbnailModels(lockup: JsonObject): List<JsonElement?> {
    val image = lockup["contentImage"]
    return listOf(
        image.path("collectionThumbnailViewModel", "primaryThumbnail", "thumbnailViewModel"),
        image.path("thumbnailViewModel"),
        image.path("decoratedThumbnailViewModel", "thumbnail", "thumbnailViewModel")
    )
}

internal fun extractLockupPlaylistThumbnail(lockup: JsonObject): String? =
    ImageUrlPolicy.normalizeImageUrl(
        lockupThumbnailModels(lockup).firstNotNullOfOrNull { largestImageUrl(it.path("image", "sources")) }
            ?: videoThumbnailUrl(
                lockup.path("rendererContext", "commandContext", "onTap", "innertubeCommand", "watchEndpoint", "videoId")
            )
    )

internal fun extractLockupPlaylistBadgeCount(lockup: JsonObject): String? =
    lockupThumbnailModels(lockup).firstNotNullOfOrNull { model ->
        model.path("overlays").items()
            .flatMap { it.path("thumbnailOverlayBadgeViewModel", "thumbnailBadges").items() }
            .firstNotNullOfOrNull { it.path("thumbnailBadgeViewModel", "text").text() }
    }

internal fun extractPlaylistRendererThumbnail(renderer: JsonObject): String? {
    val custom = renderer["thumbnailRenderer"]
    return ImageUrlPolicy.normalizeImageUrl(
        sequenceOf(
            renderer["thumbnails"].items().firstOrNull().path("thumbnails"),
            custom.path("playlistVideoThumbnailRenderer", "thumbnail", "thumbnails"),
            custom.path("playlistCustomThumbnailRenderer", "thumbnail", "thumbnails"),
            renderer.path("thumbnail", "thumbnails"),
            renderer["sidebarThumbnails"].items().firstOrNull().path("thumbnails")
        ).firstNotNullOfOrNull(::largestImageUrl)
            ?: videoThumbnailUrl(renderer.path("navigationEndpoint", "watchEndpoint", "videoId"))
    )
}
