package com.example.tsuki.lyrics

import com.example.tsuki.ui.player.lyrics.toSyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsUtilsTest {

    @Test
    fun keepsUntimedLinesAsContinuationOfPreviousTimedLine() {
        val entries = LyricsUtils.parseLyrics(
            "[00:10.00]First line\n" +
                "Second line without timestamp\n" +
                "Third line without timestamp"
        )
        assertEquals(listOf(10000L, 10000L, 10000L), entries.map { it.time })
        assertEquals(
            listOf("First line", "Second line without timestamp", "Third line without timestamp"),
            entries.map { it.text }
        )
    }

    @Test
    fun keepsTextlessWordTimedLineAsInstrumental() {
        val entries = LyricsUtils.parseLyrics(
            "[00:10.00]<00:10.00>Hold <00:10.50>me <00:11.00>close\n" +
                "[00:30.00]<00:30.00> <00:31.00>\n" +
                "[00:50.00]<00:50.00>Next <00:51.00>line"
        )
        assertEquals(listOf(10000L, 30000L, 50000L), entries.map { it.time })
        assertTrue(entries[1].isInstrumental)
        assertTrue(entries[1].text.isBlank())
    }

    @Test
    fun keepsTextlessTtmlParagraphAsInstrumental() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>" +
            "<p begin=\"00:00:10.000\" end=\"00:00:14.000\">Hold me close</p>" +
            "<p begin=\"00:00:30.000\" end=\"00:00:34.000\">" +
            "<span begin=\"00:00:30.000\" end=\"00:00:32.000\"></span></p>" +
            "<p begin=\"00:00:50.000\" end=\"00:00:54.000\">Next line</p>" +
            "</div></body></tt>"
        val entries = LyricsUtils.parseLyrics(ttml)
        assertEquals(listOf(10000L, 30000L, 50000L), entries.map { it.time })
        assertTrue(entries[1].isInstrumental)
    }

    @Test
    fun plainTextOnlyDocumentDropsMetadataTags() {
        val entries = LyricsUtils.parseLyrics("Line one\nLine two\n\n[Verse 1]\nLine three")
        assertEquals(listOf("Line one", "Line two", "Line three"), entries.map { it.text })
        assertTrue(entries.all { it.time == -1L })
    }

    @Test
    fun ttmlWithAgentsExtractsAgentsCorrectly() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>" +
            "<p begin=\"00:00:10.000\" end=\"00:00:14.000\" ttm:agent=\"v1\">Singer One</p>" +
            "<p begin=\"00:00:15.000\" end=\"00:00:19.000\" ttm:agent=\"v2\">Singer Two</p>" +
            "<p begin=\"00:00:20.000\" end=\"00:00:24.000\" ttm:agent=\"v1000\">Together</p>" +
            "</div></body></tt>"
        val entries = LyricsUtils.parseLyrics(ttml)
        assertEquals(3, entries.size)
        assertEquals(listOf("v1", "v2", "v1000"), entries.map { it.agent })
        assertEquals(listOf("Singer One", "Singer Two", "Together"), entries.map { it.text })
    }

    @Test
    fun ttmlWithHeaderAgentDeclarationsNormalizesAliases() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><head><metadata>" +
            "<ttm:agent xml:id=\"singerA\" type=\"person\"/>" +
            "<ttm:agent xml:id=\"singerB\" type=\"person\"/>" +
            "<ttm:agent xml:id=\"chorusGroup\" type=\"group\"/>" +
            "</metadata></head><body><div>" +
            "<p begin=\"00:00:10.000\" end=\"00:00:14.000\" ttm:agent=\"singerA\">Line A</p>" +
            "<p begin=\"00:00:15.000\" end=\"00:00:19.000\" ttm:agent=\"singerB\">Line B</p>" +
            "<p begin=\"00:00:20.000\" end=\"00:00:24.000\" ttm:agent=\"chorusGroup\">All together</p>" +
            "</div></body></tt>"
        val entries = LyricsUtils.parseLyrics(ttml)
        assertEquals(3, entries.size)
        assertEquals(listOf("v1", "v2", "v1000"), entries.map { it.agent })
    }

    @Test
    fun lrcWithVoicePrefixesExtractsAgentAndCleansText() {
        val lrc = "[00:10.00]v1: First line\n" +
            "[00:15.00][v2] Second line\n" +
            "[00:20.00]Third line without agent"
        val entries = LyricsUtils.parseLyrics(lrc)
        assertEquals(3, entries.size)
        assertEquals(listOf("v1", "v2", null), entries.map { it.agent })
        assertEquals(listOf("First line", "Second line", "Third line without agent"), entries.map { it.text })
    }

    @Test
    fun toSyncedLyricsWithoutAgentMapsToStart() {
        val lrc = "[00:10.00]<00:10.00>Hold <00:10.50>me <00:11.00>close\n" +
            "[00:20.00]<00:20.00>Next <00:20.50>line"
        val entries = LyricsUtils.parseLyrics(lrc)
        val synced = entries.toSyncedLyrics()
        assertEquals(2, synced.lines.size)
        assertTrue(synced.lines.all { (it as? KaraokeLine.MainKaraokeLine)?.alignment == KaraokeAlignment.Start })
    }

    @Test
    fun toSyncedLyricsWithDuetMapsToStart() {
        val lrc = "[00:10.00]v1: <00:10.00>Singer <00:10.50>A\n" +
            "[00:20.00]v2: <00:20.00>Singer <00:20.50>B\n" +
            "[00:30.00]<00:30.00>Together"
        val entries = LyricsUtils.parseLyrics(lrc)
        val synced = entries.toSyncedLyrics()
        assertEquals(3, synced.lines.size)
        assertTrue(synced.lines.all { (it as? KaraokeLine.MainKaraokeLine)?.alignment == KaraokeAlignment.Start })
    }

    @Test
    fun toSyncedLyricsLineWithoutWordsMaintainsKaraokeLineAndStartAlignment() {
        val lrc = "[00:10.00]v1: <00:10.00>Singer <00:10.50>A\n" +
            "[00:20.00]v2: Plain line without words"
        val entries = LyricsUtils.parseLyrics(lrc)
        val synced = entries.toSyncedLyrics()
        assertEquals(2, synced.lines.size)
        val lineWithoutWords = synced.lines[1]
        assertTrue(lineWithoutWords is KaraokeLine.MainKaraokeLine)
        assertEquals(KaraokeAlignment.Start, (lineWithoutWords as KaraokeLine.MainKaraokeLine).alignment)
    }

    @Test
    fun ttmlWithSpanOnlyTimingExtractsParagraphTimesAndWords() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>" +
            "<p><span begin=\"00:00:10.000\" end=\"00:00:12.000\">Hold</span> " +
            "<span begin=\"00:00:12.000\" end=\"00:00:14.000\">me</span></p>" +
            "<p><span begin=\"00:00:20.000\" end=\"00:00:25.000\">Next</span></p>" +
            "</div></body></tt>"
        val entries = LyricsUtils.parseLyrics(ttml)
        assertEquals(2, entries.size)
        assertEquals(10000L, entries[0].time)
        assertEquals(4000L, entries[0].durationMs)
        assertEquals("Hold me", entries[0].text)
        assertTrue(entries[0].hasWordSync)
        assertEquals(2, entries[0].words?.size)
        assertEquals(20000L, entries[1].time)
        assertEquals(5000L, entries[1].durationMs)
        assertEquals("Next", entries[1].text)
    }

    @Test
    fun ttmlWithNamespacedTagsParsesCorrectly() {
        val ttml = "<tt:tt xmlns:tt=\"http://www.w3.org/ns/ttml\"><tt:body><tt:div>" +
            "<tt:p begin=\"00:00:05.000\" end=\"00:00:09.000\">" +
            "<tt:span begin=\"00:00:05.000\" end=\"00:00:08.000\">Namespaced</tt:span>" +
            "</tt:p>" +
            "</tt:div></tt:body></tt:tt>"
        val entries = LyricsUtils.parseLyrics(ttml)
        assertEquals(1, entries.size)
        assertEquals(5000L, entries[0].time)
        assertEquals("Namespaced", entries[0].text)
        assertTrue(entries[0].hasWordSync)
    }

    @Test
    fun ttmlUntimedDocumentParsesAsPlainTextEntries() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>" +
            "<p>First plain line</p>" +
            "<p>Second plain line</p>" +
            "</div></body></tt>"
        val entries = LyricsUtils.parseLyrics(ttml)
        assertEquals(2, entries.size)
        assertEquals(-1L, entries[0].time)
        assertEquals("First plain line", entries[0].text)
        assertEquals(-1L, entries[1].time)
        assertEquals("Second plain line", entries[1].text)
    }

    @Test
    fun hasMeaningfulLyricsContentRejectsEmptyTtml() {
        val emptyTtml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div></div></body></tt>"
        assertFalse(LyricsUtils.hasMeaningfulLyricsContent(emptyTtml))
    }

    @Test
    fun hasMeaningfulLyricsContentRejectsMetadataOnlyLrc() {
        val metadataLrc = "[ti:Song Title]\n[ar:Artist]\n[al:Album]"
        assertFalse(LyricsUtils.hasMeaningfulLyricsContent(metadataLrc))
    }

    @Test
    fun hasMeaningfulLyricsContentAcceptsSpanTimedTtml() {
        val ttml = "<tt><body><div><p><span begin=\"00:00:05.000\">Valid line</span></p></div></body></tt>"
        assertTrue(LyricsUtils.hasMeaningfulLyricsContent(ttml))
    }

    @Test
    fun hasMeaningfulLyricsContentAcceptsPlainText() {
        val text = "Line one\nLine two"
        assertTrue(LyricsUtils.hasMeaningfulLyricsContent(text))
    }

    @Test
    fun hasWordSyncedLyricsRequiresTimedSpansInTtml() {
        val lineOnlyTtml = "<tt><body><div><p begin=\"00:00:10.000\">Line</p></div></body></tt>"
        assertFalse(LyricsUtils.hasWordSyncedLyrics(lineOnlyTtml))

        val untimedSpanTtml = "<tt><body><div><p begin=\"00:00:10.000\"><span>Untimed span</span></p></div></body></tt>"
        assertFalse(LyricsUtils.hasWordSyncedLyrics(untimedSpanTtml))

        val timedSpanTtml = "<tt><body><div><p><span begin=\"00:00:10.000\">Timed span</span></p></div></body></tt>"
        assertTrue(LyricsUtils.hasWordSyncedLyrics(timedSpanTtml))
    }

    @Test
    fun agentAliasesNumberPeopleAndMapGroupsToV1000() {
        val aliases = LyricsUtils.agentAliases(listOf("v1" to "person", "v2" to "group", "v3" to "person"))

        assertEquals(mapOf("v1" to "v1", "v2" to "v1000", "v3" to "v2"), aliases)
    }

    @Test
    fun groupLabelSurvivesLrcAndEditorRoundTrip() {
        val lrc = "[00:10.00]v1000: <00:10.00>All <00:10.50>together\n[00:20.00]v2: Alone"

        val saved = LrcEditorCore.renderLinesToLrc(LrcEditorCore.parseRawText(lrc))
        val entries = LyricsUtils.parseLyrics(saved)

        assertEquals(listOf("v1000", "v2"), entries.map { it.agent })
        assertEquals(listOf("All together", "Alone"), entries.map { it.text })
    }
}
