package com.example.tsuki.data.local

internal data class PlayChunk(val timestampMs: Long, val listenedMs: Long, val sessionId: String? = null)

internal object PlaySessionCounter {

    const val SESSION_GAP_MS = 5L * 60L * 1000L
    const val MIN_PLAY_MS = 15_000L

    fun playCount(chunks: List<PlayChunk>): Int = sessions(chunks).count { it >= MIN_PLAY_MS }

    fun playCountBySession(chunks: List<PlayChunk>): Int {
        val withSession = chunks.filter { !it.sessionId.isNullOrBlank() }
        val legacy = chunks.filter { it.sessionId.isNullOrBlank() }
        val sessionPlays = withSession
            .groupBy { it.sessionId }
            .values
            .count { list -> list.sumOf { it.listenedMs } >= MIN_PLAY_MS }
        val legacyPlays = playCount(legacy)
        return sessionPlays + legacyPlays
    }

    fun shouldScrobble(listenedMs: Long, durationMs: Long): Boolean =
        com.example.tsuki.data.scrobble.ScrobbleRuleEvaluator.shouldScrobble(listenedMs, durationMs)

    fun sessions(chunks: List<PlayChunk>): List<Long> {
        if (chunks.isEmpty()) return emptyList()
        val sorted = chunks.sortedBy { it.timestampMs }
        val result = mutableListOf<Long>()
        var sessionMs = 0L
        var previousEnd = Long.MIN_VALUE
        for (chunk in sorted) {
            if (previousEnd != Long.MIN_VALUE && chunk.timestampMs - previousEnd > SESSION_GAP_MS) {
                result.add(sessionMs)
                sessionMs = 0L
            }
            sessionMs += chunk.listenedMs
            previousEnd = chunk.timestampMs + chunk.listenedMs
        }
        result.add(sessionMs)
        return result
    }
}
