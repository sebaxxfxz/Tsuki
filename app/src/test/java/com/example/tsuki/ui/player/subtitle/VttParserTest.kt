package com.example.tsuki.ui.player.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VttParserTest {

    @Test
    fun parseBasicVttWithHourTimestamps() {
        val vtt = """
            WEBVTT

            00:01:10.500 --> 00:01:14.200
            Hello world

            00:01:15.000 --> 00:01:18.000
            Welcome to TSuki
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(2, cues.size)

        assertEquals(70500L, cues[0].startMs)
        assertEquals(74200L, cues[0].endMs)
        assertEquals("Hello world", cues[0].text)

        assertEquals(75000L, cues[1].startMs)
        assertEquals(78000L, cues[1].endMs)
        assertEquals("Welcome to TSuki", cues[1].text)
    }

    @Test
    fun parseShortTimestampsWithoutHours() {
        val vtt = """
            WEBVTT

            01:23.456 --> 01:27.890
            Short timestamp format
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals(83456L, cues[0].startMs)
        assertEquals(87890L, cues[0].endMs)
        assertEquals("Short timestamp format", cues[0].text)
    }

    @Test
    fun parseTimestampsWithSingleDigitMinutes() {
        val vtt = """
            WEBVTT

            1:05.120 --> 1:08.450
            Single digit minute cue
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals(65120L, cues[0].startMs)
        assertEquals(68450L, cues[0].endMs)
        assertEquals("Single digit minute cue", cues[0].text)
    }

    @Test
    fun parseTimestampsWithCommaSeparator() {
        val vtt = """
            WEBVTT

            00:00:01,234 --> 00:00:04,567
            Comma separated millis
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals(1234L, cues[0].startMs)
        assertEquals(4567L, cues[0].endMs)
        assertEquals("Comma separated millis", cues[0].text)
    }

    @Test
    fun parseRealYouTubeVttWithHeadersAndSettings() {
        val vtt = """
            WEBVTT
            Kind: captions
            Language: es

            00:00:00.000 --> 00:00:02.160 align:start position:0%
            Hola a todos

            00:00:02.160 --> 00:00:05.400 line:84% position:50% align:middle
            bienvenidos a este video
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(2, cues.size)
        assertEquals(0L, cues[0].startMs)
        assertEquals(2160L, cues[0].endMs)
        assertEquals("Hola a todos", cues[0].text)

        assertEquals(2160L, cues[1].startMs)
        assertEquals(5400L, cues[1].endMs)
        assertEquals("bienvenidos a este video", cues[1].text)
    }

    @Test
    fun parseYouTubeAsrInlineWordTimestampsAndTags() {
        val vtt = """
            WEBVTT
            Kind: captions
            Language: en

            00:00:01.000 --> 00:00:04.000
            welcome <00:00:01.500><c> to</c> <00:00:02.000><c> TSuki</c><00:00:02.800><c> player</c>
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals("welcome to TSuki player", cues[0].text)
    }

    @Test
    fun decodeNumericAndHexHtmlEntities() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:04.000
            It&#39;s &lt;TSuki&gt; &amp; friends&#x2014;enjoy&#160;music!
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals("It's <TSuki> & friends—enjoy\u00A0music!", cues[0].text)
    }

    @Test
    fun parseWithCueIdentifiers() {
        val vtt = """
            WEBVTT

            1
            00:00:02.000 --> 00:00:05.000
            Numbered cue one

            cue-intro-header
            00:00:06.000 --> 00:00:09.000
            Identified cue two
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(2, cues.size)
        assertEquals("Numbered cue one", cues[0].text)
        assertEquals("Identified cue two", cues[1].text)
    }

    @Test
    fun parseMultilineCues() {
        val vtt = """
            WEBVTT

            00:00:10.000 --> 00:00:15.000
            Line one of subtitle
            Line two of subtitle
            Line three of subtitle
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals("Line one of subtitle\nLine two of subtitle\nLine three of subtitle", cues[0].text)
    }

    @Test
    fun stripHtmlAndFormattingTags() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:04.000
            <b>Bold</b> <i>Italic</i> <c.colorE5E5E5>Colored</c> <00:00:02.500>Timed <v Speaker>Voice</v>
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals("Bold Italic Colored Timed Voice", cues[0].text)
    }

    @Test
    fun parseOverlappingCuesSortedByStart() {
        val vtt = """
            WEBVTT

            00:00:05.000 --> 00:00:10.000
            Second chronologically

            00:00:01.000 --> 00:00:06.000
            First chronologically
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(2, cues.size)
        assertEquals("First chronologically", cues[0].text)
        assertEquals(1000L, cues[0].startMs)
        assertEquals("Second chronologically", cues[1].text)
        assertEquals(5000L, cues[1].startMs)
    }

    @Test
    fun ignoreNotesStyleAndRegionHeaders() {
        val vtt = """
            WEBVTT - Video Title

            NOTE This is a note comment
            spanning multiple lines

            STYLE
            ::cue { color: white; }

            REGION
            id:custom-region

            00:00:01.000 --> 00:00:03.000
            Real cue text
        """.trimIndent()

        val cues = parseVttToCues(vtt)
        assertEquals(1, cues.size)
        assertEquals("Real cue text", cues[0].text)
    }

    @Test
    fun emptyOrBlankVttReturnsEmptyList() {
        assertTrue(parseVttToCues("").isEmpty())
        assertTrue(parseVttToCues("   ").isEmpty())
        assertTrue(parseVttToCues("WEBVTT\n\n").isEmpty())
        assertTrue(parseVttToCues("Some random corrupted content without timestamp arrows").isEmpty())
    }
}
