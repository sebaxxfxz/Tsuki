package com.example.tsuki.playback

data class ResolvedDownloadMetadata(
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val durationMs: Long
)

fun isPlaceholderDownloadMetadata(title: String, artist: String, videoId: String): Boolean {
    val trimmedTitle = title.trim()
    val trimmedArtist = artist.trim()
    val trimmedId = videoId.trim()
    return trimmedArtist.equals("TSuki Offline", ignoreCase = true) ||
        trimmedTitle.startsWith("Descargado • ") ||
        trimmedTitle.isBlank() ||
        (trimmedId.isNotEmpty() && trimmedTitle.equals(trimmedId, ignoreCase = true))
}

fun resolveDownloadMetadata(
    trackTitle: String,
    trackArtist: String,
    trackArtworkUrl: String?,
    trackDurationMs: Long,
    fallbackTitle: String?,
    fallbackArtist: String?,
    fallbackArtworkUrl: String?,
    fallbackDurationMs: Long,
    videoId: String
): ResolvedDownloadMetadata {
    val trimmedTitle = trackTitle.trim()
    val trimmedId = videoId.trim()
    val validTitle = when {
        trimmedTitle.isNotEmpty() &&
            !trimmedTitle.startsWith("Descargado • ") &&
            (trimmedId.isEmpty() || !trimmedTitle.equals(trimmedId, ignoreCase = true)) -> trimmedTitle
        !fallbackTitle.isNullOrBlank() -> fallbackTitle.trim()
        else -> "Descargado • $videoId"
    }

    val trimmedArtist = trackArtist.trim()
    val validArtist = when {
        trimmedArtist.isNotEmpty() &&
            !trimmedArtist.equals("TSuki Offline", ignoreCase = true) &&
            !trimmedArtist.equals("Unknown Artist", ignoreCase = true) -> trimmedArtist
        !fallbackArtist.isNullOrBlank() -> fallbackArtist.trim()
        else -> "TSuki Offline"
    }

    val validArt = trackArtworkUrl?.takeIf { it.isNotBlank() }
        ?: fallbackArtworkUrl?.takeIf { it.isNotBlank() }
        ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

    val validDuration = if (trackDurationMs > 0L) trackDurationMs else fallbackDurationMs.coerceAtLeast(0L)

    return ResolvedDownloadMetadata(
        title = validTitle,
        artist = validArtist,
        artworkUrl = validArt,
        durationMs = validDuration
    )
}
