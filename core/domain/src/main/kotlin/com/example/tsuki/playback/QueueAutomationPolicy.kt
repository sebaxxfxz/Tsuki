package com.example.tsuki.playback

import com.example.tsuki.domain.model.MediaTrack

enum class EndExtensionDecision {
    SKIP,
    WAIT_FOR_IN_FLIGHT,
    EXTEND
}

object QueueAutomationPolicy {

    fun trackIdentityKey(track: MediaTrack): String =
        track.videoId?.takeIf { it.isNotBlank() } ?: track.id

    fun filterUniqueTracksToAppend(
        existingQueue: List<MediaTrack>,
        incoming: List<MediaTrack>
    ): List<MediaTrack> {
        if (incoming.isEmpty()) return emptyList()
        val seen = HashSet<String>(existingQueue.size + incoming.size)
        for (track in existingQueue) {
            seen.add(trackIdentityKey(track))
        }
        val result = ArrayList<MediaTrack>(incoming.size)
        for (track in incoming) {
            if (seen.add(trackIdentityKey(track))) {
                result.add(track)
            }
        }
        return result
    }

    fun appendUniqueTracks(
        existingQueue: List<MediaTrack>,
        incoming: List<MediaTrack>
    ): List<MediaTrack> {
        val unique = filterUniqueTracksToAppend(existingQueue, incoming)
        return if (unique.isEmpty()) existingQueue else existingQueue + unique
    }

    fun insertRadioRefillTracks(
        queue: List<MediaTrack>,
        currentIndex: Int,
        incoming: List<MediaTrack>,
        maxInsert: Int = 4,
        isRadioQueue: Boolean = true
    ): RadioTrimPolicy.PrunedQueue<MediaTrack> {
        if (maxInsert <= 0 || incoming.isEmpty()) {
            return RadioTrimPolicy.pruneIfNeeded(queue, currentIndex, isRadioQueue)
        }
        val unique = filterUniqueTracksToAppend(queue, incoming).take(maxInsert)
        if (unique.isEmpty()) {
            return RadioTrimPolicy.pruneIfNeeded(queue, currentIndex, isRadioQueue)
        }
        val updated = queue.toMutableList()
        var pos = (currentIndex + 1).coerceIn(0, updated.size)
        for (track in unique) {
            updated.add(pos, track)
            pos++
        }
        return RadioTrimPolicy.pruneIfNeeded(updated, currentIndex, isRadioQueue)
    }

    fun shouldTriggerUpfrontAutoQueue(
        dataSaverAllowsAutoExtend: Boolean,
        autoQueueEnabled: Boolean,
        queueSize: Int,
        startIndex: Int,
        isLocalTrack: Boolean,
        seedId: String?,
        isExtendingQueue: Boolean
    ): Boolean {
        if (!dataSaverAllowsAutoExtend || !autoQueueEnabled) return false
        if (queueSize != 1 || startIndex != 0) return false
        if (isLocalTrack || isExtendingQueue) return false
        return seedId != null && seedId.length == 11
    }

    fun shouldTriggerRadioRefill(
        dataSaverAllowsAutoExtend: Boolean,
        autoQueueEnabled: Boolean,
        isRadioQueue: Boolean,
        isRepeatOne: Boolean,
        isCrossfadeActive: Boolean,
        isLocalTrack: Boolean,
        seedId: String?,
        queueSize: Int,
        currentIndex: Int,
        isExtendingQueue: Boolean,
        lastAttemptedIndex: Int,
        threshold: Int = 3
    ): Boolean {
        if (!dataSaverAllowsAutoExtend || !autoQueueEnabled || !isRadioQueue) return false
        if (isRepeatOne || isCrossfadeActive || isLocalTrack || isExtendingQueue) return false
        if (seedId == null || seedId.length != 11) return false
        if (queueSize - currentIndex - 1 > threshold) return false
        return lastAttemptedIndex != currentIndex
    }

    fun shouldExtendQueueAtEnd(
        dataSaverAllowsAutoExtend: Boolean,
        autoQueueEnabled: Boolean,
        isExtendingQueue: Boolean,
        lastAttemptedIndex: Int,
        currentIndex: Int,
        hasNonLocalTrack: Boolean
    ): EndExtensionDecision {
        if (!dataSaverAllowsAutoExtend || !autoQueueEnabled) return EndExtensionDecision.SKIP
        if (isExtendingQueue) return EndExtensionDecision.WAIT_FOR_IN_FLIGHT
        if (lastAttemptedIndex == currentIndex) return EndExtensionDecision.SKIP
        if (!hasNonLocalTrack) return EndExtensionDecision.SKIP
        return EndExtensionDecision.EXTEND
    }

    fun shouldConvertFiniteQueueToEndlessRadio(
        autoQueueEnabled: Boolean,
        isRadioQueue: Boolean,
        hasNextTrack: Boolean,
        hasContinuation: Boolean
    ): Boolean {
        if (!autoQueueEnabled || isRadioQueue) return false
        return !hasNextTrack || !hasContinuation
    }

    fun resolveIsRadioQueue(
        explicitIsRadio: Boolean?,
        isSameQueue: Boolean,
        previousIsRadio: Boolean,
        incomingSize: Int
    ): Boolean = explicitIsRadio ?: if (isSameQueue) previousIsRadio else incomingSize == 1

    data class RadioBatchAppendResult(
        val queue: List<MediaTrack>,
        val queueIndex: Int,
        val appended: List<MediaTrack>,
        val nextContinuation: String?,
        val droppedCount: Int
    )

    fun shouldAllowRadioTrim(
        isRadioQueue: Boolean,
        shuffleEnabled: Boolean,
        isCrossfadeActive: Boolean
    ): Boolean = isRadioQueue && !shuffleEnabled && !isCrossfadeActive

    fun shouldRescheduleRadioTrim(
        isRadioQueue: Boolean,
        shuffleEnabled: Boolean,
        isCrossfadeActive: Boolean,
        queueSize: Int,
        currentIndex: Int
    ): Boolean = isRadioQueue &&
        !shuffleEnabled &&
        isCrossfadeActive &&
        RadioTrimPolicy.countToDropFromFront(currentIndex, queueSize) > 0

    fun appendRadioBatch(
        queue: List<MediaTrack>,
        currentIndex: Int,
        seedId: String?,
        incoming: List<MediaTrack>,
        nextContinuation: String?,
        isRadioQueue: Boolean = true,
        shuffleEnabled: Boolean = false,
        isCrossfadeActive: Boolean = false
    ): RadioBatchAppendResult {
        val allowTrim = shouldAllowRadioTrim(isRadioQueue, shuffleEnabled, isCrossfadeActive)
        if (incoming.isEmpty()) {
            val pruned = if (allowTrim) RadioTrimPolicy.pruneIfNeeded(queue, currentIndex, isRadioQueue)
            else RadioTrimPolicy.PrunedQueue(queue, currentIndex, 0)
            return RadioBatchAppendResult(
                queue = pruned.queue,
                queueIndex = pruned.queueIndex,
                appended = emptyList(),
                nextContinuation = null,
                droppedCount = pruned.droppedCount
            )
        }
        val cleanSeed = seedId?.trim()?.takeIf { it.isNotEmpty() }
        val filteredIncoming = if (cleanSeed != null) {
            incoming.filter { trackIdentityKey(it) != cleanSeed }
        } else {
            incoming
        }
        val unique = filterUniqueTracksToAppend(queue, filteredIncoming)
        val combined = if (unique.isEmpty()) queue else queue + unique
        val pruned = if (allowTrim) RadioTrimPolicy.pruneIfNeeded(combined, currentIndex, isRadioQueue)
        else RadioTrimPolicy.PrunedQueue(combined, currentIndex, 0)
        return RadioBatchAppendResult(
            queue = pruned.queue,
            queueIndex = pruned.queueIndex,
            appended = unique,
            nextContinuation = nextContinuation?.takeIf { it.isNotBlank() },
            droppedCount = pruned.droppedCount
        )
    }
}
