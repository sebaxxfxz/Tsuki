package com.example.tsuki.ui.player.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.repeatOnLifecycle
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.WordTimestamp
import com.example.tsuki.lyrics.LyricsPlaybackClock
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable

private const val MIN_SYLLABLE_DURATION_MS = 1
private const val LINE_SYNC_MAX_GAP_MS = 3000L
private const val LINE_SYNC_FALLBACK_DURATION_MS = 4000L

const val SMOOTH_POSITION_MAX_FORWARD_DRIFT_MS = 80L
const val SMOOTH_POSITION_MAX_BACKWARD_DRIFT_MS = 180L
const val SMOOTH_POSITION_DRIFT_CORRECTION = 0.55f

fun List<LyricsEntry>.hasWordSyncedLine(): Boolean =
    any { it.hasWordSync && it.time >= 0 }

fun List<LyricsEntry>.hasTimedLyrics(): Boolean {
    val timed = filter { it.time >= 0L }
    if (timed.isEmpty()) return false
    if (timed.size == 1) return true
    return timed.any { it.time > 0L }
}

fun List<LyricsEntry>.toSyncedLyrics(): SyncedLyrics {
    if (!hasTimedLyrics()) {
        return SyncedLyrics(lines = emptyList())
    }

    val filtered = filter { !(it.text.isBlank() && it.words.isNullOrEmpty()) }
    val firstTimedIdx = filtered.indexOfFirst { it.time >= 0L }
    if (firstTimedIdx < 0) {
        return SyncedLyrics(lines = emptyList())
    }

    val effectiveStarts = LongArray(filtered.size)
    val firstTimedTime = filtered[firstTimedIdx].time
    for (i in filtered.indices) {
        val entry = filtered[i]
        effectiveStarts[i] = when {
            entry.time >= 0L -> entry.time
            i < firstTimedIdx -> {
                val remaining = firstTimedIdx - i
                var candidate = (firstTimedTime - 2000L * remaining).coerceAtLeast(0L)
                if (i > 0 && candidate <= effectiveStarts[i - 1]) {
                    candidate = effectiveStarts[i - 1] + 1L
                }
                candidate
            }
            else -> {
                val prevStart = effectiveStarts[i - 1]
                val prevWordsEnd = filtered[i - 1].words?.maxOfOrNull { (it.endTime * 1000.0).toLong() }
                if (prevWordsEnd != null && prevWordsEnd > prevStart) prevWordsEnd else prevStart + 1L
            }
        }
    }

    val lines = mutableListOf<ISyncedLine>()
    filtered.forEachIndexed { index, entry ->
        val words = entry.words
        val alignment = KaraokeAlignment.Start

        if (!words.isNullOrEmpty()) {
            val mainWords = words.filter { !it.isBackground }
            val backgroundWords = words.filter { it.isBackground }

            val mainSyllables = mainWords.ifEmpty { words }.toKaraokeSyllables()
            if (mainSyllables.isEmpty()) return@forEachIndexed

            val lineStart = mainSyllables.first().start
            val lineEnd = mainSyllables.last().end
            if (lineEnd <= lineStart) return@forEachIndexed

            lines.add(
                KaraokeLine.MainKaraokeLine(
                    syllables = mainSyllables,
                    translation = entry.translatedText,
                    alignment = alignment,
                    start = lineStart,
                    end = lineEnd,
                    phonetic = entry.romanizedText,
                    accompanimentLines = backgroundWords.toAccompanimentLines(alignment),
                ),
            )
        } else {
            val startMs = effectiveStarts[index]
            val nextStartMs = effectiveStarts.getOrNull(index + 1)
            val lineEnd =
                if (nextStartMs != null && nextStartMs > startMs) {
                    val gap = nextStartMs - startMs
                    if (gap > LINE_SYNC_MAX_GAP_MS) {
                        minOf(nextStartMs - 1L, startMs + LINE_SYNC_FALLBACK_DURATION_MS)
                            .coerceAtLeast(startMs + 1L)
                    } else {
                        (nextStartMs - 1L).coerceAtLeast(startMs + 1L)
                    }
                } else {
                    startMs + LINE_SYNC_FALLBACK_DURATION_MS
                }

            val singleSyllable = listOf(
                KaraokeSyllable(
                    content = entry.text,
                    start = startMs.toInt(),
                    end = lineEnd.toInt(),
                    phonetic = null,
                )
            )
            lines.add(
                KaraokeLine.MainKaraokeLine(
                    syllables = singleSyllable,
                    translation = entry.translatedText,
                    alignment = alignment,
                    start = startMs.toInt(),
                    end = lineEnd.toInt(),
                    phonetic = entry.romanizedText,
                    accompanimentLines = emptyList(),
                ),
            )
        }
    }

    return SyncedLyrics(lines = lines)
}

private fun List<WordTimestamp>.toKaraokeSyllables(): List<KaraokeSyllable> =
    mapIndexed { index, word ->
        val start = word.startTime.toMilliseconds()
        val nextStart = getOrNull(index + 1)?.startTime?.toMilliseconds()
        val rawEnd = word.endTime.toMilliseconds()
        val end = nextStart?.let { minOf(rawEnd, it) } ?: rawEnd
        KaraokeSyllable(
            content = word.text,
            start = start,
            end = end.coerceAtLeast(start + MIN_SYLLABLE_DURATION_MS),
            phonetic = null,
        )
    }

private fun List<WordTimestamp>.toAccompanimentLines(alignment: KaraokeAlignment): List<KaraokeLine.AccompanimentKaraokeLine> {
    if (isEmpty()) return emptyList()
    val syllables = toKaraokeSyllables()
    if (syllables.isEmpty()) return emptyList()
    val start = syllables.first().start
    val end = syllables.last().end
    if (end <= start) return emptyList()
    return listOf(
        KaraokeLine.AccompanimentKaraokeLine(
            syllables = syllables,
            translation = null,
            alignment = alignment,
            start = start,
            end = end,
        ),
    )
}

private fun Double.toMilliseconds(): Int =
    (this * 1000.0).let { value ->
        if (value.isNaN() || value < 0.0) 0 else value.toLong().toInt()
    }

@Composable
fun rememberSmoothPositionState(
    basePositionMsProvider: () -> Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    tickIntervalMs: Long = 0L,
): androidx.compose.runtime.State<Long> {
    val positionState = remember { androidx.compose.runtime.mutableStateOf(basePositionMsProvider().coerceAtLeast(0L)) }
    val latestProvider = androidx.compose.runtime.rememberUpdatedState(basePositionMsProvider)
    val clock = remember { LyricsPlaybackClock() }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, isPlaying, playbackSpeed) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            val initial = latestProvider.value().coerceAtLeast(0L)
            clock.reset(initial)
            positionState.value = initial

            while (true) {
                val rawPositionMs = latestProvider.value().coerceAtLeast(0L)
                if (!isPlaying) {
                    clock.reset(rawPositionMs)
                    positionState.value = rawPositionMs
                    kotlinx.coroutines.delay(250)
                    continue
                }
                val sample = { sampleNanos: Long ->
                    positionState.value = clock.update(
                        sourcePositionMs = rawPositionMs,
                        sampleTimeNanos = sampleNanos,
                        speed = playbackSpeed,
                        isAdvancing = isPlaying
                    )
                }
                if (tickIntervalMs > 0L) {
                    sample(System.nanoTime())
                    kotlinx.coroutines.delay(tickIntervalMs)
                } else {
                    withFrameNanos(sample)
                }
            }
        }
    }

    return positionState
}
