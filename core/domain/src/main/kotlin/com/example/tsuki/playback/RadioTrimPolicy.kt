package com.example.tsuki.playback

object RadioTrimPolicy {
    const val KEEP_HISTORY = 100
    const val TRIM_ABOVE_HISTORY = 120

    data class PrunedQueue<T>(
        val queue: List<T>,
        val queueIndex: Int,
        val droppedCount: Int
    )

    fun countToDropFromFront(currentIndex: Int, queueSize: Int): Int {
        if (queueSize <= TRIM_ABOVE_HISTORY) return 0
        if (currentIndex < 0 || currentIndex >= queueSize) return 0
        return (currentIndex - KEEP_HISTORY).coerceAtLeast(0)
    }

    fun <T> afterFrontRemoved(
        queue: List<T>,
        removedIds: List<String>,
        idOf: (T) -> String
    ): List<T>? {
        if (removedIds.isEmpty()) return queue
        if (removedIds.size > queue.size) return null
        for (i in removedIds.indices) {
            if (idOf(queue[i]) != removedIds[i]) return null
        }
        return queue.drop(removedIds.size)
    }

    fun <T> pruneIfNeeded(
        queue: List<T>,
        currentIndex: Int,
        isRadioQueue: Boolean
    ): PrunedQueue<T> {
        if (!isRadioQueue) return PrunedQueue(queue, currentIndex, 0)
        val drop = countToDropFromFront(currentIndex, queue.size)
        if (drop <= 0) return PrunedQueue(queue, currentIndex, 0)
        return PrunedQueue(queue.drop(drop), currentIndex - drop, drop)
    }
}
