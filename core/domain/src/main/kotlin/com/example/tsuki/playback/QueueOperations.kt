package com.example.tsuki.playback

import com.example.tsuki.domain.model.MediaTrack

data class DeduplicateQueueResult(
    val queue: List<MediaTrack>,
    val queueIndex: Int,
    val removedCount: Int
)

data class FilteredQueueEntry(
    val originalIndex: Int,
    val track: MediaTrack
)

private fun trackIdentityKey(track: MediaTrack): String =
    track.videoId?.takeIf { it.isNotBlank() } ?: track.id

fun deduplicateQueuePreservingCurrent(
    queue: List<MediaTrack>,
    currentIndex: Int
): DeduplicateQueueResult {
    if (queue.isEmpty()) return DeduplicateQueueResult(queue, 0, 0)
    val safeCurrentIndex = currentIndex.takeIf { it in queue.indices } ?: -1
    val currentKey = if (safeCurrentIndex >= 0) trackIdentityKey(queue[safeCurrentIndex]) else null

    val seen = HashSet<String>(queue.size)
    val deduplicated = ArrayList<MediaTrack>(queue.size)
    var nextCurrentIndex = safeCurrentIndex.coerceAtLeast(0)

    queue.forEachIndexed { index, track ->
        val key = trackIdentityKey(track)
        if (currentKey != null && key == currentKey) {
            if (index == safeCurrentIndex) {
                nextCurrentIndex = deduplicated.size
                deduplicated.add(track)
                seen.add(key)
            }
        } else if (seen.add(key)) {
            deduplicated.add(track)
        }
    }

    val removedCount = queue.size - deduplicated.size
    return DeduplicateQueueResult(
        queue = deduplicated,
        queueIndex = nextCurrentIndex.coerceIn(0, (deduplicated.size - 1).coerceAtLeast(0)),
        removedCount = removedCount
    )
}

fun filterQueueEntries(
    queue: List<MediaTrack>,
    query: String
): List<FilteredQueueEntry> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
        return queue.mapIndexed { index, track -> FilteredQueueEntry(index, track) }
    }
    return queue.mapIndexedNotNull { index, track ->
        val matches = track.title.contains(trimmed, ignoreCase = true) ||
            track.artist.contains(trimmed, ignoreCase = true) ||
            track.album.contains(trimmed, ignoreCase = true)
        if (matches) FilteredQueueEntry(index, track) else null
    }
}

fun formatQueueMixLabel(
    sourceTitle: String?,
    seedTitle: String?,
    firstTrackTitle: String?,
    mixPrefix: String,
    fallbackLabel: String
): String {
    val candidate = sourceTitle?.trim()?.takeIf { it.isNotEmpty() }
        ?: seedTitle?.trim()?.takeIf { it.isNotEmpty() }
        ?: firstTrackTitle?.trim()?.takeIf { it.isNotEmpty() }
        ?: return fallbackLabel
    if (candidate.startsWith("mix", ignoreCase = true)) return candidate
    return "$mixPrefix $candidate"
}

enum class AddToQueueBlock {
    RADIO,
    ENDLESS_QUEUE
}

fun isRadioPlaylistId(playlistId: String?): Boolean {
    val trimmed = playlistId?.trim().orEmpty()
    return trimmed.startsWith("RD") && !trimmed.startsWith("RDCLAK")
}

fun addToQueueBlock(
    queueIsEmpty: Boolean,
    playlistId: String?,
    endlessQueue: Boolean
): AddToQueueBlock? {
    if (queueIsEmpty) return null
    if (isRadioPlaylistId(playlistId)) return AddToQueueBlock.RADIO
    if (endlessQueue) return AddToQueueBlock.ENDLESS_QUEUE
    return null
}

fun addToQueueBlockForState(
    queueIsEmpty: Boolean,
    isRadioQueue: Boolean,
    playlistId: String?,
    endlessQueue: Boolean
): AddToQueueBlock? {
    if (queueIsEmpty) return null
    if (isRadioQueue || isRadioPlaylistId(playlistId)) return AddToQueueBlock.RADIO
    if (endlessQueue) return AddToQueueBlock.ENDLESS_QUEUE
    return null
}
