package com.example.tsuki.ui.player.lyrics

import androidx.compose.ui.Alignment
import com.example.tsuki.domain.model.LyricsEntry

internal fun agentAlignment(agent: String?): Alignment.Horizontal = when (agent?.lowercase()) {
    "v2" -> Alignment.End
    "v1000" -> Alignment.CenterHorizontally
    else -> Alignment.Start
}

fun findActiveLyricEntryIndex(lyrics: List<LyricsEntry>, positionMs: Long): Int {
    if (!lyrics.hasTimedLyrics()) return -1
    val firstTimed = lyrics.indexOfFirst { it.time >= 0L }
    if (firstTimed < 0) return -1
    var low = firstTimed
    var high = lyrics.lastIndex
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lyrics[mid].time <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}

fun findActiveSyncedLineIndex(startsMs: List<Int>, endsMs: List<Int>, positionMs: Int): Int {
    if (startsMs.isEmpty()) return -1
    for (i in startsMs.indices) {
        val end = endsMs.getOrElse(i) { startsMs[i] }
        if (positionMs in startsMs[i]..end) return i
    }
    var result = -1
    for (i in startsMs.indices) {
        if (startsMs[i] <= positionMs) {
            result = i
        } else {
            break
        }
    }
    return if (result >= 0) result else 0
}

fun computeKaraokeScrollOffsetPx(focusOffsetPx: Float, keepAliveZonePx: Float): Int =
    (-focusOffsetPx - keepAliveZonePx).toInt()
