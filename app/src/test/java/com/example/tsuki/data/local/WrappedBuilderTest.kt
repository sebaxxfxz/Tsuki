package com.example.tsuki.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WrappedBuilderTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMs(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        val cal = Calendar.getInstance(utc)
        cal.set(year, month, day, hour, minute, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test
    fun `closed week returns previous monday to current monday and current week marks in progress`() {
        val wednesday = utcMs(2026, Calendar.MARCH, 11, 14, 0)
        val (closedStart, closedEnd) = StatsAggregator.closedWeekBounds(wednesday, utc)
        val (currStart, currEnd) = StatsAggregator.currentWeekBounds(wednesday, utc)

        assertEquals(utcMs(2026, Calendar.MARCH, 2, 0, 0), closedStart)
        assertEquals(utcMs(2026, Calendar.MARCH, 9, 0, 0), closedEnd)
        assertEquals(utcMs(2026, Calendar.MARCH, 9, 0, 0), currStart)
        assertEquals(wednesday, currEnd)
    }

    @Test
    fun `closed month handles january to december rollover`() {
        val jan1 = utcMs(2026, Calendar.JANUARY, 1, 9, 0)
        val (start, end) = StatsAggregator.closedMonthBounds(jan1, utc)

        assertEquals(utcMs(2025, Calendar.DECEMBER, 1, 0, 0), start)
        assertEquals(utcMs(2026, Calendar.JANUARY, 1, 0, 0), end)
    }

    @Test
    fun `empty events returns null wrapped report`() {
        val now = utcMs(2026, Calendar.MARCH, 11, 14, 0)
        val (start, end) = StatsAggregator.closedWeekBounds(now, utc)
        val report = StatsAggregator.buildWrappedReport(
            granularity = WrappedGranularity.WEEKLY,
            periodStartMs = start,
            periodEndMs = end,
            isInProgress = false,
            periodEvents = emptyList(),
            priorArtistKeys = emptySet(),
            previousTotalTimeMs = 0L,
            nowMs = now,
            timeZone = utc
        )
        assertNull(report)
    }

    @Test
    fun `slide list omits album when empty and omits personality under 10 plays`() {
        val now = utcMs(2026, Calendar.MARCH, 11, 14, 0)
        val (start, end) = StatsAggregator.closedWeekBounds(now, utc)
        val eventsNoAlbum = listOf(
            RawPlayEvent("v1", "Track 1", "Artist 1", "", null, start + 3_600_000L, 120_000L, "s1"),
            RawPlayEvent("v2", "Track 2", "Artist 2", "", null, start + 7_200_000L, 90_000L, "s2")
        )

        val report = StatsAggregator.buildWrappedReport(
            granularity = WrappedGranularity.WEEKLY,
            periodStartMs = start,
            periodEndMs = end,
            isInProgress = false,
            periodEvents = eventsNoAlbum,
            priorArtistKeys = emptySet(),
            previousTotalTimeMs = 100_000L,
            nowMs = now,
            timeZone = utc
        )

        assertNotNull(report)
        assertFalse(report!!.isInProgress)
        assertFalse(WrappedSlideType.TOP_ALBUM in report.slides)
        assertFalse(WrappedSlideType.PERSONALITY in report.slides)
        assertTrue(WrappedSlideType.INTRO in report.slides)
        assertTrue(WrappedSlideType.SUMMARY in report.slides)
    }

    @Test
    fun `slide list includes album and personality when data qualifies`() {
        val now = utcMs(2026, Calendar.MARCH, 11, 14, 0)
        val (start, end) = StatsAggregator.currentWeekBounds(now, utc)
        val events = (0 until 12).map { i ->
            RawPlayEvent(
                videoId = "v${i % 4}",
                title = "Track ${i % 4}",
                artist = "Artist ${i % 3}",
                album = "Album A",
                artworkUrl = null,
                timestampMs = start + i * 3_600_000L,
                playTimeMs = 180_000L,
                sessionId = "s$i"
            )
        }

        val report = StatsAggregator.buildWrappedReport(
            granularity = WrappedGranularity.WEEKLY,
            periodStartMs = start,
            periodEndMs = end,
            isInProgress = true,
            periodEvents = events,
            priorArtistKeys = emptySet(),
            previousTotalTimeMs = 500_000L,
            nowMs = now,
            timeZone = utc
        )

        assertNotNull(report)
        assertTrue(report!!.isInProgress)
        assertTrue(WrappedSlideType.TOP_ALBUM in report.slides)
        assertTrue(WrappedSlideType.PERSONALITY in report.slides)
        assertEquals(WrappedSlideType.INTRO, report.slides.first())
        assertEquals(WrappedSlideType.SUMMARY, report.slides.last())
    }

    @Test
    fun `yearly wrapped builder produces yearly report using rollups`() {
        val (start, end) = StatsAggregator.yearBounds(2025, utc)
        val rollup = MonthlyRollup(
            monthStartMs = utcMs(2025, Calendar.MAY, 1, 0, 0),
            totalTimeMs = 3_600_000L,
            totalPlays = 15,
            uniqueSongs = 8,
            uniqueArtists = 4,
            topSongs = listOf(RollupTopItem("v1", "Hit", "Star", null, 8, 1_800_000L)),
            topArtists = listOf(RollupTopItem("star", "Star", "3", null, 10, 2_200_000L)),
            updatedAtMs = utcMs(2025, Calendar.JUNE, 1, 0, 0)
        )

        val report = StatsAggregator.buildWrappedReport(
            granularity = WrappedGranularity.YEARLY,
            periodStartMs = start,
            periodEndMs = end,
            isInProgress = false,
            periodEvents = emptyList(),
            priorArtistKeys = emptySet(),
            previousTotalTimeMs = 0L,
            nowMs = utcMs(2026, Calendar.JANUARY, 15, 0, 0),
            rollups = listOf(rollup),
            timeZone = utc
        )

        assertNotNull(report)
        assertEquals(WrappedGranularity.YEARLY, report!!.granularity)
        assertEquals(15, report.plays)
        assertEquals(3_600_000L, report.totalTimeMs)
        assertEquals("Hit", report.topSongs.first().title)
    }
}
