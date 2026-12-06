package com.example.tsuki.lyrics

import com.example.tsuki.domain.model.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcEditorCoreTest {

    @Test
    fun roundTripLineSyncedLrc() {
        val input = "[00:10.00]First line\n[00:15.50]Second line\n[01:02.34]Third line"
        val lines = LrcEditorCore.parseRawText(input)
        assertEquals(3, lines.size)
        assertEquals(10000L, lines[0].timeMs)
        assertEquals(15500L, lines[1].timeMs)
        assertEquals(62340L, lines[2].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals("Second line", lines[1].text)
        assertEquals("Third line", lines[2].text)

        val rendered = LrcEditorCore.renderLinesToLrc(lines)
        val reparsed = LyricsUtils.parseLyrics(rendered)
        assertEquals(3, reparsed.size)
        assertEquals(listOf(10000L, 15500L, 62340L), reparsed.map { it.time })
        assertEquals(listOf("First line", "Second line", "Third line"), reparsed.map { it.text })
    }

    @Test
    fun roundTripWordSyncedEnhancedLrc() {
        val input = "[00:10.00]<00:10.00>Hold <00:10.50>me <00:11.00>close\n[00:20.00]<00:20.00>Next <00:20.80>line"
        val lines = LrcEditorCore.parseRawText(input)
        assertEquals(2, lines.size)
        assertTrue(lines[0].hasWords)
        assertTrue(lines[1].hasWords)

        val rendered = LrcEditorCore.renderLinesToLrc(lines)
        val reparsed = LyricsUtils.parseLyrics(rendered)
        assertEquals(2, reparsed.size)
        assertEquals("Hold me close", reparsed[0].text)
        assertEquals(3, reparsed[0].words?.size)
        assertEquals("Next line", reparsed[1].text)
        assertEquals(2, reparsed[1].words?.size)
    }

    @Test
    fun shiftSingleLineForwardAndBackwardWithClamping() {
        val line = EditableLrcLine(id = 1L, timeMs = 10000L, text = "Test")
        val shiftedForward = LrcEditorCore.shiftLine(line, 1500L)
        assertEquals(11500L, shiftedForward.timeMs)

        val shiftedBackward = LrcEditorCore.shiftLine(line, -4000L)
        assertEquals(6000L, shiftedBackward.timeMs)

        val clampedZero = LrcEditorCore.shiftLine(line, -20000L)
        assertEquals(0L, clampedZero.timeMs)
    }

    @Test
    fun shiftLineWithWordsUpdatesWordTimestamps() {
        val words = listOf(
            WordTimestamp(text = "Hold ", startTime = 10.0, endTime = 10.5),
            WordTimestamp(text = "me", startTime = 10.5, endTime = 11.0)
        )
        val line = EditableLrcLine(id = 1L, timeMs = 10000L, text = "Hold me", words = words)

        val shifted = LrcEditorCore.shiftLine(line, 2000L)
        assertEquals(12000L, shifted.timeMs)
        val shiftedWords = shifted.words!!
        assertEquals(12.0, shiftedWords[0].startTime, 0.001)
        assertEquals(12.5, shiftedWords[0].endTime, 0.001)
        assertEquals(12.5, shiftedWords[1].startTime, 0.001)
        assertEquals(13.0, shiftedWords[1].endTime, 0.001)
    }

    @Test
    fun shiftAllLinesUpdatesAllTimestamps() {
        val lines = listOf(
            EditableLrcLine(id = 1L, timeMs = 5000L, text = "Line 1"),
            EditableLrcLine(id = 2L, timeMs = 10000L, text = "Line 2"),
            EditableLrcLine(id = 3L, timeMs = 15000L, text = "Line 3")
        )
        val shifted = LrcEditorCore.shiftAllLines(lines, 500L)
        assertEquals(listOf(5500L, 10500L, 15500L), shifted.map { it.timeMs })
    }

    @Test
    fun invalidInputGracefullyHandled() {
        val emptyResult = LrcEditorCore.parseRawText("")
        assertTrue(emptyResult.isEmpty())

        val untimedInput = "Just some text\nWithout any timestamps\nAt all"
        val untimedLines = LrcEditorCore.parseRawText(untimedInput)
        assertEquals(3, untimedLines.size)
        assertTrue(untimedLines.all { it.timeMs == -1L })
        assertFalse(untimedLines.any { it.isTimed })

        val malformed = "[99999]Bad\n[ab:cd]Invalid\n[00:10.00]Valid"
        val parsedMalformed = LrcEditorCore.parseRawText(malformed)
        assertTrue(parsedMalformed.isNotEmpty())
        assertEquals(10000L, parsedMalformed.last().timeMs)
    }

    @Test
    fun setLineTimestampUpdatesLineAndWords() {
        val words = listOf(
            WordTimestamp(text = "Hello ", startTime = 5.0, endTime = 6.0)
        )
        val line = EditableLrcLine(id = 1L, timeMs = 5000L, text = "Hello", words = words)

        val updated = LrcEditorCore.setLineTimestamp(line, 15000L)
        assertEquals(15000L, updated.timeMs)
        assertEquals(15.0, updated.words!!.first().startTime, 0.001)
        assertEquals(16.0, updated.words!!.first().endTime, 0.001)
    }

    @Test
    fun updateLineTextDropsWordsIfChanged() {
        val words = listOf(WordTimestamp(text = "Original", startTime = 1.0, endTime = 2.0))
        val line = EditableLrcLine(id = 1L, timeMs = 1000L, text = "Original", words = words)

        val unchanged = LrcEditorCore.updateLineText(line, "Original")
        assertEquals(words, unchanged.words)

        val changed = LrcEditorCore.updateLineText(line, "Different lyrics")
        assertNull(changed.words)
        assertEquals("Different lyrics", changed.text)
    }

    @Test
    fun addAndRemoveLines() {
        val initial = listOf(
            EditableLrcLine(id = 1L, timeMs = 1000L, text = "First")
        )
        val added = LrcEditorCore.addLineAfter(initial, 0, 5000L)
        assertEquals(2, added.size)
        assertEquals(5000L, added[1].timeMs)

        val removed = LrcEditorCore.removeLine(added, 0)
        assertEquals(1, removed.size)
        assertEquals(5000L, removed[0].timeMs)
    }

    @Test
    fun formatTimestampHandlesVariousDecimals() {
        assertEquals(12340L, LrcEditorCore.parseTimestampMs("[00:12.34]"))
        assertEquals(12345L, LrcEditorCore.parseTimestampMs("[00:12.345]"))
        assertEquals(12300L, LrcEditorCore.parseTimestampMs("[00:12.3]"))
        assertEquals("[00:12.34]", LrcEditorCore.formatLrcTimestamp(12340L))
        assertEquals("<00:12.34>", LrcEditorCore.formatWordTimestamp(12.34))
    }
}
