package com.example.tsuki.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class StatsAggregatorTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMs(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        val cal = Calendar.getInstance(utc)
        cal.set(year, month, day, hour, minute, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test
    fun `plays stay consistent across totals top songs top artists top albums and daily activity`() {
        val base = utcMs(2026, Calendar.MARCH, 10, 14, 0)
        val events = listOf(
            RawPlayEvent("v1", "Song A", "Artist 1", "Album X", null, base, 60_000L, "s1"),
            RawPlayEvent("v1", "Song A", "Artist 1", "Album X", null, base + 60_000L, 60_000L, "s1"),
            RawPlayEvent("v1", "Song A", "Artist 1", "Album X", null, base + 120_000L, 60_000L, "s1"),
            RawPlayEvent("v1", "Song A", "Artist 1", "Album X", null, base + 600_000L, 120_000L, "s2"),
            RawPlayEvent("v2", "Song B", "Artist 2", "Album Y", null, base + 900_000L, 10_000L, "s3")
        )

        val agg = StatsAggregator.aggregateEvents(events, timeZone = utc)
        val daily = StatsAggregator.computeDailyActivity(events, timeZone = utc)

        assertEquals(2, agg.totals.totalPlays)
        assertEquals(310_000L, agg.totals.totalTimeListenedMs)
        assertEquals(2, agg.topSongs.sumOf { it.plays })
        assertEquals(2, agg.topArtists.sumOf { it.plays })
        assertEquals(2, agg.topAlbums.sumOf { it.plays })
        assertEquals(1, daily.size)
        assertEquals(2, daily.first().plays)
        assertEquals(310_000L, daily.first().timeListenedMs)
    }

    @Test
    fun `songs artists and albums rank uniformly by listened time then plays`() {
        val base = utcMs(2026, Calendar.MARCH, 11, 15, 0)
        val events = listOf(
            RawPlayEvent("v1", "Long Song", "Artist Long", "Long Album", null, base, 300_000L, "s1"),
            RawPlayEvent("v2", "Short Song", "Artist Short", "Short Album", null, base + 400_000L, 30_000L, "s2"),
            RawPlayEvent("v2", "Short Song", "Artist Short", "Short Album", null, base + 500_000L, 30_000L, "s3"),
            RawPlayEvent("v2", "Short Song", "Artist Short", "Short Album", null, base + 600_000L, 30_000L, "s4")
        )

        val agg = StatsAggregator.aggregateEvents(events, timeZone = utc)

        assertEquals("Long Song", agg.topSongs.first().title)
        assertEquals("Artist Long", agg.topArtists.first().title)
        assertEquals("Long Album", agg.topAlbums.first().title)
    }

    @Test
    fun `legacy events set approximate flag and latest legacy timestamp`() {
        val t1 = utcMs(2026, Calendar.JANUARY, 5, 10, 0)
        val t2 = utcMs(2026, Calendar.FEBRUARY, 5, 10, 0)
        val withLegacy = listOf(
            RawPlayEvent("v1", "Old", "A", "", null, t1, 60_000L, null),
            RawPlayEvent("v2", "New", "B", "", null, t2, 60_000L, "s2")
        )
        val onlyModern = listOf(
            RawPlayEvent("v2", "New", "B", "", null, t2, 60_000L, "s2")
        )

        val legacyAgg = StatsAggregator.aggregateEvents(withLegacy, timeZone = utc)
        val modernAgg = StatsAggregator.aggregateEvents(onlyModern, timeZone = utc)

        assertTrue(legacyAgg.approximate)
        assertEquals(t1, legacyAgg.latestLegacyMs)
        assertFalse(modernAgg.approximate)
        assertNull(modernAgg.latestLegacyMs)
    }

    @Test
    fun `album tracking captures earliest album event and skips blank albums`() {
        val t1 = utcMs(2026, Calendar.MARCH, 1, 10, 0)
        val t2 = utcMs(2026, Calendar.MARCH, 2, 10, 0)
        val t3 = utcMs(2026, Calendar.MARCH, 3, 10, 0)
        val events = listOf(
            RawPlayEvent("v1", "No Album", "A", "", null, t1, 60_000L, "s1"),
            RawPlayEvent("v2", "With Album", "A", "First LP", null, t2, 60_000L, "s2"),
            RawPlayEvent("v3", "Later Album", "A", "First LP", null, t3, 60_000L, "s3")
        )

        val agg = StatsAggregator.aggregateEvents(events, timeZone = utc)

        assertEquals(t2, agg.firstAlbumEventMs)
        assertEquals(1, agg.topAlbums.size)
        assertEquals("First LP", agg.topAlbums.first().title)
    }

    @Test
    fun `streaks require valid play ignore sub-15s days and keep yesterday streak alive`() {
        val d1 = utcMs(2026, Calendar.MARCH, 1, 10, 0)
        val d2 = utcMs(2026, Calendar.MARCH, 2, 10, 0)
        val d3 = utcMs(2026, Calendar.MARCH, 3, 10, 0)
        val d5 = utcMs(2026, Calendar.MARCH, 5, 10, 0)
        val d6 = utcMs(2026, Calendar.MARCH, 6, 10, 0)
        val events = listOf(
            RawPlayEvent("v1", "S", "A", "", null, d1, 30_000L, "s1"),
            RawPlayEvent("v1", "S", "A", "", null, d2, 30_000L, "s2"),
            RawPlayEvent("v1", "S", "A", "", null, d3, 30_000L, "s3"),
            RawPlayEvent("v1", "S", "A", "", null, utcMs(2026, Calendar.MARCH, 4, 10, 0), 10_000L, "s4"),
            RawPlayEvent("v1", "S", "A", "", null, d5, 30_000L, "s5"),
            RawPlayEvent("v1", "S", "A", "", null, d6, 30_000L, "s6")
        )
        val daily = StatsAggregator.computeDailyActivity(events, timeZone = utc)

        val alive = StatsAggregator.computeStreaks(daily, nowMs = utcMs(2026, Calendar.MARCH, 7, 18, 0), timeZone = utc)
        val expired = StatsAggregator.computeStreaks(daily, nowMs = utcMs(2026, Calendar.MARCH, 9, 18, 0), timeZone = utc)

        assertEquals(3, alive.longestStreakDays)
        assertEquals(2, alive.currentStreakDays)
        assertEquals(3, expired.longestStreakDays)
        assertEquals(0, expired.currentStreakDays)
    }

    @Test
    fun `discoveries exclude prior artists and rank new artists by time`() {
        val base = utcMs(2026, Calendar.MARCH, 10, 12, 0)
        val events = listOf(
            RawPlayEvent("v1", "S1", "Old Artist", "", null, base, 200_000L, "s1"),
            RawPlayEvent("v2", "S2", "New Artist Small", "", null, base + 10_000L, 40_000L, "s2"),
            RawPlayEvent("v3", "S3", "New Artist Big", "", null, base + 20_000L, 120_000L, "s3")
        )

        val discoveries = StatsAggregator.computeDiscoveries(
            periodEvents = events,
            priorArtistKeys = setOf("old artist")
        )

        assertEquals(2, discoveries.size)
        assertEquals("New Artist Big", discoveries[0].artist)
        assertEquals("New Artist Small", discoveries[1].artist)
    }

    @Test
    fun `personality returns null under 10 plays and classifies all archetypes`() {
        val lowTotals = WatchHistoryManager.ListeningTotals(9, 900_000L, 5, 3)
        assertNull(
            StatsAggregator.computePersonality(
                totals = lowTotals,
                hourDistribution = List(24) { 10_000L },
                weekdayDistribution = List(7) { 10_000L },
                topSongs = emptyList(),
                topArtists = emptyList(),
                discoveriesCount = 0,
                avgSessionMs = 100_000L,
                longestStreakDays = 1
            )
        )

        val baseTotals = WatchHistoryManager.ListeningTotals(20, 2_000_000L, 15, 10)
        val flatHours = List(24) { 10_000L }
        val flatDays = List(7) { 10_000L }
        val evenSongs = (1..10).map { WatchHistoryManager.TopEntry("S$it", "A$it", null, 2, 200_000L) }
        val evenArtists = (1..10).map { WatchHistoryManager.TopEntry("A$it", "1", null, 2, 200_000L) }

        val nightHours = MutableList(24) { 0L }.apply { this[23] = 1_500_000L; this[14] = 500_000L }
        val nocturnal = StatsAggregator.computePersonality(baseTotals, nightHours, flatDays, evenSongs, evenArtists, 1, 180_000L, 2)
        assertEquals(ListeningArchetype.NOCTURNAL, nocturnal?.archetype)
        assertTrue((nocturnal?.traits?.size ?: 0) in 2..3)

        val morningHours = MutableList(24) { 0L }.apply { this[7] = 1_500_000L; this[15] = 500_000L }
        val earlyBird = StatsAggregator.computePersonality(baseTotals, morningHours, flatDays, evenSongs, evenArtists, 1, 180_000L, 2)
        assertEquals(ListeningArchetype.EARLY_BIRD, earlyBird?.archetype)

        val weekendDays = MutableList(7) { 10_000L }.apply { this[0] = 800_000L; this[6] = 800_000L }
        val weekender = StatsAggregator.computePersonality(baseTotals, flatHours, weekendDays, evenSongs, evenArtists, 1, 180_000L, 2)
        assertEquals(ListeningArchetype.WEEKENDER, weekender?.archetype)

        val loyalArtists = listOf(WatchHistoryManager.TopEntry("Fav", "5", null, 14, 1_500_000L)) + evenArtists.drop(1)
        val loyal = StatsAggregator.computePersonality(baseTotals, flatHours, flatDays, evenSongs, loyalArtists, 0, 180_000L, 2)
        assertEquals(ListeningArchetype.LOYAL, loyal?.archetype)

        val repeatTotals = WatchHistoryManager.ListeningTotals(30, 2_000_000L, 3, 3)
        val repeatSongs = listOf(WatchHistoryManager.TopEntry("Loop", "A", null, 15, 1_200_000L))
        val repeater = StatsAggregator.computePersonality(repeatTotals, flatHours, flatDays, repeatSongs, evenArtists, 0, 180_000L, 2)
        assertEquals(ListeningArchetype.REPEATER, repeater?.archetype)

        val explorer = StatsAggregator.computePersonality(baseTotals, flatHours, flatDays, evenSongs, evenArtists, 9, 180_000L, 2)
        assertEquals(ListeningArchetype.EXPLORER, explorer?.archetype)

        val marathoner = StatsAggregator.computePersonality(baseTotals, flatHours, flatDays, evenSongs, evenArtists, 1, 60L * 60_000L, 2)
        assertEquals(ListeningArchetype.MARATHONER, marathoner?.archetype)

        val balanced = StatsAggregator.computePersonality(baseTotals, flatHours, flatDays, evenSongs, evenArtists, 1, 180_000L, 2)
        assertNotNull(balanced)
        assertEquals(ListeningArchetype.BALANCED, balanced?.archetype)
    }

    @Test
    fun `mergeRollupsAndEvents combines closed rollups and uncovered events without double counting`() {
        val janStart = utcMs(2026, Calendar.JANUARY, 1, 0, 0)
        val janEventTs = utcMs(2026, Calendar.JANUARY, 15, 12, 0)
        val febEventTs = utcMs(2026, Calendar.FEBRUARY, 10, 12, 0)

        val janRollup = MonthlyRollup(
            monthStartMs = janStart,
            totalTimeMs = 600_000L,
            totalPlays = 4,
            uniqueSongs = 2,
            uniqueArtists = 1,
            topSongs = listOf(
                RollupTopItem("v1", "Song 1", "Artist 1", null, 3, 450_000L),
                RollupTopItem("v2", "Song 2", "Artist 1", null, 1, 150_000L)
            ),
            topArtists = listOf(
                RollupTopItem("artist 1", "Artist 1", "2", null, 4, 600_000L)
            ),
            updatedAtMs = utcMs(2026, Calendar.FEBRUARY, 1, 0, 0)
        )

        val events = listOf(
            RawPlayEvent("v1", "Song 1", "Artist 1", "Album 1", null, janEventTs, 450_000L, "s_jan"),
            RawPlayEvent("v1", "Song 1", "Artist 1", "Album 1", null, febEventTs, 200_000L, "s_feb")
        )

        val merged = StatsAggregator.mergeRollupsAndEvents(listOf(janRollup), events, timeZone = utc)

        assertEquals(5, merged.totals.totalPlays)
        assertEquals(800_000L, merged.totals.totalTimeListenedMs)
        assertEquals("Song 1", merged.topSongs.first().title)
        assertEquals(4, merged.topSongs.first().plays)
        assertEquals(650_000L, merged.topSongs.first().timeListenedMs)
    }

    @Test
    fun `uniqueSongs and uniqueArtists exclude sub-threshold zero-play entries so totals stay consistent`() {
        val base = utcMs(2026, Calendar.MARCH, 15, 14, 0)
        val events = listOf(
            RawPlayEvent("v1", "Played A", "Artist A", "Alb A", null, base, 60_000L, "s1"),
            RawPlayEvent("v2", "Played B", "Artist B", "Alb B", null, base + 120_000L, 60_000L, "s2"),
            RawPlayEvent("v3", "Skip C", "Artist C", "Alb C", null, base + 240_000L, 5_000L, "s3"),
            RawPlayEvent("v4", "Skip D", "Artist D", "Alb D", null, base + 360_000L, 3_000L, "s4"),
            RawPlayEvent("v5", "Skip E", "Artist E", "Alb E", null, base + 480_000L, 4_000L, "s5")
        )

        val agg = StatsAggregator.aggregateEvents(events, timeZone = utc)

        assertEquals(2, agg.totals.totalPlays)
        assertEquals(2, agg.totals.uniqueSongs)
        assertEquals(2, agg.totals.uniqueArtists)
        assertTrue(agg.totals.uniqueSongs <= agg.totals.totalPlays)
    }

    @Test
    fun `heatmap weeks start on monday end today and survive dst`() {
        val madrid = TimeZone.getTimeZone("Europe/Madrid")
        val now = utcMs(2026, Calendar.DECEMBER, 25)
        val weeks = StatsAggregator.heatmapWeeks(now, madrid)

        assertEquals(53, weeks.size)
        assertEquals(StatsAggregator.startOfDay(now, madrid), weeks.last().last())
        assertTrue(weeks.dropLast(1).all { it.size == 7 })
        assertEquals(weeks.flatten().size, weeks.flatten().distinct().size)
        weeks.forEach { week ->
            val cal = Calendar.getInstance(madrid)
            cal.timeInMillis = week.first()
            assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
            assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
        }
    }

    @Test
    fun `album missing in some events is filled from the same video`() {
        val base = utcMs(2026, Calendar.MARCH, 10)
        val events = listOf(
            RawPlayEvent("v1", "Song A", "Artist 1", "", null, base, 60_000L, "s1"),
            RawPlayEvent("v1", "Song A", "Artist 1", "Album X", null, base + 600_000L, 60_000L, "s2")
        )
        val album = StatsAggregator.aggregateEvents(events, timeZone = utc).topAlbums.single()
        assertEquals(120_000L, album.timeListenedMs)
        assertEquals(2, album.plays)
    }
}
