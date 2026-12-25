package com.example.tsuki.lyrics

import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.WordTimestamp

@Immutable
data class EditableLrcLine(
    val id: Long,
    val timeMs: Long,
    val text: String,
    val words: List<WordTimestamp>? = null,
    val agent: String? = null
) {
    val isTimed: Boolean get() = timeMs >= 0L
    val hasWords: Boolean get() = !words.isNullOrEmpty()
}

object LrcEditorCore {

    fun formatLrcTimestamp(timeMs: Long): String {
        val totalMs = timeMs.coerceAtLeast(0L)
        val totalHundredths = totalMs / 10L
        val hundredths = totalHundredths % 100L
        val totalSeconds = totalMs / 1000L
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        val minStr = if (minutes < 10) "0$minutes" else minutes.toString()
        val secStr = if (seconds < 10) "0$seconds" else seconds.toString()
        val hunStr = if (hundredths < 10) "0$hundredths" else hundredths.toString()
        return "[$minStr:$secStr.$hunStr]"
    }

    fun formatWordTimestamp(seconds: Double): String {
        val timeMs = (seconds * 1000.0).toLong().coerceAtLeast(0L)
        val totalHundredths = timeMs / 10L
        val hundredths = totalHundredths % 100L
        val totalSeconds = timeMs / 1000L
        val secondsPart = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        val minStr = if (minutes < 10) "0$minutes" else minutes.toString()
        val secStr = if (secondsPart < 10) "0$secondsPart" else secondsPart.toString()
        val hunStr = if (hundredths < 10) "0$hundredths" else hundredths.toString()
        return "<$minStr:$secStr.$hunStr>"
    }

    fun parseTimestampMs(tag: String): Long? {
        val trimmed = tag.trim().removePrefix("[").removeSuffix("]").removePrefix("<").removeSuffix(">")
        val parts = trimmed.split(':')
        if (parts.size != 2) return null
        val min = parts[0].toLongOrNull() ?: return null
        val secAndMil = parts[1].split('.', ':')
        val sec = secAndMil[0].toLongOrNull() ?: return null
        val milStr = if (secAndMil.size > 1) secAndMil[1] else "0"
        val mil = when (milStr.length) {
            0 -> 0L
            1 -> milStr.toLong() * 100L
            2 -> milStr.toLong() * 10L
            3 -> milStr.toLong()
            else -> milStr.take(3).padEnd(3, '0').toLongOrNull() ?: 0L
        }
        return min * 60000L + sec * 1000L + mil
    }

    fun renderLineToLrc(line: EditableLrcLine): String {
        val singer = line.agent?.let { "$it: " }?.takeIf { LyricsUtils.VOICE_LABEL_REGEX.containsMatchIn(it) }.orEmpty()
        val prefix = if (line.timeMs >= 0L) formatLrcTimestamp(line.timeMs) + singer else ""
        val words = line.words
        return if (!words.isNullOrEmpty()) {
            val wordParts = words.joinToString("") { word ->
                "${formatWordTimestamp(word.startTime)}${word.text}"
            }
            "$prefix$wordParts"
        } else {
            "$prefix${line.text}"
        }
    }

    fun renderLinesToLrc(lines: List<EditableLrcLine>): String =
        lines.joinToString("\n") { renderLineToLrc(it) }

    fun fromLyricsEntries(entries: List<LyricsEntry>): List<EditableLrcLine> =
        entries.mapIndexed { index, entry ->
            EditableLrcLine(
                id = index.toLong() + 1L,
                timeMs = entry.time,
                text = entry.text,
                words = entry.words,
                agent = entry.agent
            )
        }

    fun parseRawText(raw: String): List<EditableLrcLine> {
        val parsedEntries = LyricsUtils.parseLyrics(raw)
        if (parsedEntries.isNotEmpty() && parsedEntries.any { it.time >= 0L }) {
            return fromLyricsEntries(parsedEntries)
        }
        return raw.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { index, text ->
                EditableLrcLine(
                    id = index.toLong() + 1L,
                    timeMs = -1L,
                    text = text,
                    words = null
                )
            }
    }

    fun shiftLine(line: EditableLrcLine, deltaMs: Long): EditableLrcLine {
        if (line.timeMs < 0L) return line
        val newTime = (line.timeMs + deltaMs).coerceAtLeast(0L)
        val actualDeltaMs = newTime - line.timeMs
        val deltaSec = actualDeltaMs / 1000.0
        val shiftedWords = line.words?.map { word ->
            val newStart = (word.startTime + deltaSec).coerceAtLeast(0.0)
            val newEnd = (word.endTime + deltaSec).coerceAtLeast(newStart)
            word.copy(startTime = newStart, endTime = newEnd)
        }
        return line.copy(timeMs = newTime, words = shiftedWords)
    }

    fun shiftAllLines(lines: List<EditableLrcLine>, deltaMs: Long): List<EditableLrcLine> =
        lines.map { shiftLine(it, deltaMs) }

    fun setLineTimestamp(line: EditableLrcLine, targetTimeMs: Long): EditableLrcLine {
        val clampedTime = targetTimeMs.coerceAtLeast(0L)
        if (line.timeMs < 0L) {
            return line.copy(timeMs = clampedTime)
        }
        val deltaMs = clampedTime - line.timeMs
        val deltaSec = deltaMs / 1000.0
        val updatedWords = line.words?.map { word ->
            val newStart = (word.startTime + deltaSec).coerceAtLeast(0.0)
            val newEnd = (word.endTime + deltaSec).coerceAtLeast(newStart)
            word.copy(startTime = newStart, endTime = newEnd)
        }
        return line.copy(timeMs = clampedTime, words = updatedWords)
    }

    fun updateLineText(line: EditableLrcLine, newText: String): EditableLrcLine {
        val trimmed = newText.trim()
        if (line.words != null && trimmed != line.text.trim()) {
            return line.copy(text = newText, words = null)
        }
        return line.copy(text = newText)
    }

    fun addLineAfter(lines: List<EditableLrcLine>, targetIndex: Int, currentTimeMs: Long): List<EditableLrcLine> {
        val maxId = lines.maxOfOrNull { it.id } ?: 0L
        val newLine = EditableLrcLine(
            id = maxId + 1L,
            timeMs = currentTimeMs.coerceAtLeast(0L),
            text = ""
        )
        val mutable = lines.toMutableList()
        val insertIndex = if (targetIndex in 0..lines.size) targetIndex + 1 else lines.size
        mutable.add(insertIndex.coerceIn(0, mutable.size), newLine)
        return mutable
    }

    fun removeLine(lines: List<EditableLrcLine>, index: Int): List<EditableLrcLine> {
        if (index !in lines.indices) return lines
        val mutable = lines.toMutableList()
        mutable.removeAt(index)
        return mutable
    }
}
