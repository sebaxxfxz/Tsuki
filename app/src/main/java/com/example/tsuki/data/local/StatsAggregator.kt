package com.example.tsuki.data.local

import java.util.Calendar
import java.util.TimeZone

object StatsAggregator {

    private const val DAY_MS = 24L * 3600L * 1000L
    private const val HEATMAP_WEEKS = 53
    private const val MARATHON_SESSION_MS = 45L * 60L * 1000L

    data class AggregatedEvents(
        val totals: WatchHistoryManager.ListeningTotals,
        val topSongs: List<WatchHistoryManager.TopEntry>,
        val topArtists: List<WatchHistoryManager.TopEntry>,
        val topAlbums: List<WatchHistoryManager.TopEntry>,
        val rollupSongs: List<RollupTopItem>,
        val rollupArtists: List<RollupTopItem>,
        val hourDistribution: List<Long>,
        val weekdayDistribution: List<Long>,
        val firstAlbumEventMs: Long?,
        val approximate: Boolean,
        val latestLegacyMs: Long?,
        val avgSessionMs: Long
    )

    private class SongAcc(
        val id: String,
        var title: String,
        var artist: String,
        var artworkUrl: String?
    ) {
        var ms: Long = 0L
        var plays: Int = 0
        val chunks = mutableListOf<PlayChunk>()
    }

    private class ArtistAcc(
        val key: String,
        var displayName: String,
        var artworkUrl: String?
    ) {
        var ms: Long = 0L
        var plays: Int = 0
        val videos = HashMap<String, MutableList<PlayChunk>>()
    }

    private class AlbumAcc(
        var albumTitle: String,
        var artist: String,
        var artworkUrl: String?
    ) {
        var ms: Long = 0L
        var plays: Int = 0
        val videos = HashMap<String, MutableList<PlayChunk>>()
    }

    private class DiscoveryAcc(
        val artist: String,
        var artworkUrl: String?,
        var firstPlayMs: Long
    ) {
        var ms: Long = 0L
        val videos = HashMap<String, MutableList<PlayChunk>>()
    }

    fun startOfDay(tsMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = tsMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun startOfWeek(tsMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.timeInMillis = startOfDay(tsMs, timeZone)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val diff = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        cal.add(Calendar.DAY_OF_YEAR, -diff)
        return cal.timeInMillis
    }

    fun heatmapStart(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long =
        WatchHistoryManager.weekStartWeeksAgo(startOfWeek(nowMs, timeZone), HEATMAP_WEEKS - 1, timeZone)

    fun heatmapWeeks(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): List<List<Long>> {
        val today = startOfDay(nowMs, timeZone)
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = heatmapStart(nowMs, timeZone)
        val days = ArrayList<Long>(HEATMAP_WEEKS * 7)
        while (cal.timeInMillis <= today) {
            days.add(startOfDay(cal.timeInMillis, timeZone))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return days.chunked(7)
    }

    fun startOfMonth(tsMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = tsMs
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun nextMonthStart(monthStartMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = startOfMonth(monthStartMs, timeZone)
        cal.add(Calendar.MONTH, 1)
        return cal.timeInMillis
    }

    fun closedWeekBounds(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        val currentWeekStart = startOfWeek(nowMs, timeZone)
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = currentWeekStart
        cal.add(Calendar.DAY_OF_YEAR, -7)
        return cal.timeInMillis to currentWeekStart
    }

    fun currentWeekBounds(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        return startOfWeek(nowMs, timeZone) to nowMs
    }

    fun closedMonthBounds(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        val currentMonthStart = startOfMonth(nowMs, timeZone)
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = currentMonthStart
        cal.add(Calendar.MONTH, -1)
        return cal.timeInMillis to currentMonthStart
    }

    fun currentMonthBounds(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        return startOfMonth(nowMs, timeZone) to nowMs
    }

    fun yearBounds(year: Int, timeZone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone)
        cal.set(year, Calendar.JANUARY, 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return start to cal.timeInMillis
    }

    fun periodBounds(
        period: StatsPeriod,
        nowMs: Long,
        earliestEventMs: Long?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        return when (period) {
            StatsPeriod.DAYS_7 -> (nowMs - 7L * DAY_MS).coerceAtLeast(0L) to nowMs
            StatsPeriod.DAYS_30 -> (nowMs - 30L * DAY_MS).coerceAtLeast(0L) to nowMs
            StatsPeriod.DAYS_90 -> (nowMs - 90L * DAY_MS).coerceAtLeast(0L) to nowMs
            StatsPeriod.THIS_YEAR -> {
                val cal = Calendar.getInstance(timeZone)
                cal.timeInMillis = nowMs
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis to nowMs
            }
            StatsPeriod.ALL_TIME -> (earliestEventMs ?: 0L) to nowMs
        }
    }

    fun previousPeriodBounds(period: StatsPeriod, startMs: Long, endMs: Long): Pair<Long, Long>? {
        if (period == StatsPeriod.ALL_TIME) return null
        val span = (endMs - startMs).coerceAtLeast(1L)
        return (startMs - span).coerceAtLeast(0L) to startMs
    }

    fun dailyAverageMs(totalTimeMs: Long, startMs: Long, endMs: Long): Long {
        if (totalTimeMs <= 0L) return 0L
        val days = (((endMs - startMs).coerceAtLeast(DAY_MS) + DAY_MS - 1L) / DAY_MS).coerceAtLeast(1L)
        return totalTimeMs / days
    }

    fun aggregateEvents(
        events: List<RawPlayEvent>,
        topLimit: Int = 50,
        timeZone: TimeZone = TimeZone.getDefault()
    ): AggregatedEvents {
        val songsById = HashMap<String, SongAcc>()
        val artistsByKey = HashMap<String, ArtistAcc>()
        val albumsByKey = HashMap<String, AlbumAcc>()
        val hourBuckets = MutableList(24) { 0L }
        val weekdayBuckets = MutableList(7) { 0L }
        val allChunks = ArrayList<PlayChunk>(events.size)
        val cal = Calendar.getInstance(timeZone)

        val albumByVideo = HashMap<String, String>()
        for (event in events) {
            if (event.album.isNotBlank()) albumByVideo.putIfAbsent(event.videoId, event.album.trim())
        }

        var totalMs = 0L
        var firstAlbumMs: Long? = null
        var approximate = false
        var latestLegacyMs: Long? = null

        for (event in events) {
            if (event.playTimeMs <= 0L) continue
            totalMs += event.playTimeMs
            val chunk = PlayChunk(event.timestampMs, event.playTimeMs, event.sessionId)
            allChunks.add(chunk)

            if (event.sessionId.isNullOrBlank()) {
                approximate = true
                val prev = latestLegacyMs
                if (prev == null || event.timestampMs > prev) {
                    latestLegacyMs = event.timestampMs
                }
            }

            cal.timeInMillis = event.timestampMs
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            val weekday = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
            hourBuckets[hour] += event.playTimeMs
            weekdayBuckets[weekday] += event.playTimeMs

            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(event.artist, event.album)
                .ifBlank { event.artist.trim() }

            val song = songsById.getOrPut(event.videoId) {
                SongAcc(event.videoId, event.title, cleanArtist, event.artworkUrl)
            }
            if (song.title.isBlank() && event.title.isNotBlank()) song.title = event.title
            if (song.artist.isBlank() && cleanArtist.isNotBlank()) song.artist = cleanArtist
            if (song.artworkUrl.isNullOrBlank() && !event.artworkUrl.isNullOrBlank()) {
                song.artworkUrl = event.artworkUrl
            }
            song.ms += event.playTimeMs
            song.chunks.add(chunk)

            val artistNormalized = ArtistNameNormalizer.extractPrimaryArtist(event.artist, event.album)
            if (artistNormalized.isNotBlank()) {
                val artistKey = ArtistNameNormalizer.canonicalKey(artistNormalized)
                val artistAcc = artistsByKey.getOrPut(artistKey) {
                    ArtistAcc(artistKey, artistNormalized, event.artworkUrl)
                }
                if (artistAcc.artworkUrl.isNullOrBlank() && !event.artworkUrl.isNullOrBlank()) {
                    artistAcc.artworkUrl = event.artworkUrl
                }
                artistAcc.ms += event.playTimeMs
                artistAcc.videos.getOrPut(event.videoId) { mutableListOf() }.add(chunk)
            }

            val cleanAlbum = event.album.trim().ifBlank { albumByVideo[event.videoId].orEmpty() }
            if (cleanAlbum.isNotBlank()) {
                val prevFirst = firstAlbumMs
                if (prevFirst == null || event.timestampMs < prevFirst) {
                    firstAlbumMs = event.timestampMs
                }
                val albumKey = cleanAlbum.lowercase()
                val albumAcc = albumsByKey.getOrPut(albumKey) {
                    AlbumAcc(cleanAlbum, cleanArtist, event.artworkUrl)
                }
                if (albumAcc.artist.isBlank() && cleanArtist.isNotBlank()) albumAcc.artist = cleanArtist
                if (albumAcc.artworkUrl.isNullOrBlank() && !event.artworkUrl.isNullOrBlank()) {
                    albumAcc.artworkUrl = event.artworkUrl
                }
                albumAcc.ms += event.playTimeMs
                albumAcc.videos.getOrPut(event.videoId) { mutableListOf() }.add(chunk)
            }
        }

        var totalPlays = 0
        for (song in songsById.values) {
            song.plays = PlaySessionCounter.playCountBySession(song.chunks)
            totalPlays += song.plays
        }

        val sortedSongs = songsById.values
            .sortedWith(compareByDescending<SongAcc> { it.ms }.thenByDescending { it.plays })
            .take(topLimit)

        val topSongs = sortedSongs.map {
            WatchHistoryManager.TopEntry(
                title = it.title,
                subtitle = it.artist,
                artworkUrl = it.artworkUrl,
                plays = it.plays,
                timeListenedMs = it.ms
            )
        }
        val rollupSongs = sortedSongs.map {
            RollupTopItem(
                id = it.id,
                title = it.title,
                subtitle = it.artist,
                artworkUrl = it.artworkUrl,
                plays = it.plays,
                timeListenedMs = it.ms
            )
        }

        for (artist in artistsByKey.values) {
            var artistPlays = 0
            for (chunks in artist.videos.values) {
                artistPlays += PlaySessionCounter.playCountBySession(chunks)
            }
            artist.plays = artistPlays
        }

        val sortedArtists = artistsByKey.values
            .sortedWith(compareByDescending<ArtistAcc> { it.ms }.thenByDescending { it.plays })
            .take(topLimit)

        val topArtists = sortedArtists.map {
            WatchHistoryManager.TopEntry(
                title = it.displayName,
                subtitle = "${it.videos.size}",
                artworkUrl = it.artworkUrl,
                plays = it.plays,
                timeListenedMs = it.ms
            )
        }
        val rollupArtists = sortedArtists.map {
            RollupTopItem(
                id = it.key,
                title = it.displayName,
                subtitle = "${it.videos.size}",
                artworkUrl = it.artworkUrl,
                plays = it.plays,
                timeListenedMs = it.ms
            )
        }

        for (album in albumsByKey.values) {
            var albumPlays = 0
            for (chunks in album.videos.values) {
                albumPlays += PlaySessionCounter.playCountBySession(chunks)
            }
            album.plays = albumPlays
        }

        val topAlbums = albumsByKey.values
            .sortedWith(compareByDescending<AlbumAcc> { it.ms }.thenByDescending { it.plays })
            .take(topLimit)
            .map {
                WatchHistoryManager.TopEntry(
                    title = it.albumTitle,
                    subtitle = it.artist,
                    artworkUrl = it.artworkUrl,
                    plays = it.plays,
                    timeListenedMs = it.ms
                )
            }

        val listeningSessions = PlaySessionCounter.sessions(allChunks)
            .filter { it >= PlaySessionCounter.MIN_PLAY_MS }
        val avgSessionMs = if (listeningSessions.isEmpty()) 0L else listeningSessions.sum() / listeningSessions.size

        return AggregatedEvents(
            totals = WatchHistoryManager.ListeningTotals(
                totalPlays = totalPlays,
                totalTimeListenedMs = totalMs,
                uniqueSongs = songsById.values.count { it.plays > 0 },
                uniqueArtists = artistsByKey.values.count { it.plays > 0 }
            ),
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            rollupSongs = rollupSongs,
            rollupArtists = rollupArtists,
            hourDistribution = hourBuckets,
            weekdayDistribution = weekdayBuckets,
            firstAlbumEventMs = firstAlbumMs,
            approximate = approximate,
            latestLegacyMs = latestLegacyMs,
            avgSessionMs = avgSessionMs
        )
    }

    fun computeDailyActivity(
        events: List<RawPlayEvent>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<WatchHistoryManager.DailyListen> {
        val byDayVideo = HashMap<Long, HashMap<String, MutableList<PlayChunk>>>()
        val timeByDay = HashMap<Long, Long>()

        for (event in events) {
            if (event.playTimeMs <= 0L) continue
            val dayStart = startOfDay(event.timestampMs, timeZone)
            timeByDay[dayStart] = (timeByDay[dayStart] ?: 0L) + event.playTimeMs
            byDayVideo
                .getOrPut(dayStart) { HashMap() }
                .getOrPut(event.videoId) { mutableListOf() }
                .add(PlayChunk(event.timestampMs, event.playTimeMs, event.sessionId))
        }

        return byDayVideo.entries
            .map { (dayStart, videos) ->
                var plays = 0
                for (chunks in videos.values) {
                    plays += PlaySessionCounter.playCountBySession(chunks)
                }
                WatchHistoryManager.DailyListen(
                    dayStartMs = dayStart,
                    timeListenedMs = timeByDay[dayStart] ?: 0L,
                    plays = plays
                )
            }
            .sortedBy { it.dayStartMs }
    }

    fun computeStreaks(
        dailyActivity: List<WatchHistoryManager.DailyListen>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): StreakInfo {
        val activeDays = dailyActivity
            .filter { it.plays >= 1 }
            .map { startOfDay(it.dayStartMs, timeZone) }
            .distinct()
            .sorted()

        if (activeDays.isEmpty()) return StreakInfo(0, 0)

        var longest = 1
        var run = 1
        for (i in 1 until activeDays.size) {
            if (isNextCalendarDay(activeDays[i - 1], activeDays[i], timeZone)) {
                run += 1
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }

        val todayStart = startOfDay(nowMs, timeZone)
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = todayStart
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStart = cal.timeInMillis

        val lastActive = activeDays.last()
        val current = if (lastActive == todayStart || lastActive == yesterdayStart) run else 0

        return StreakInfo(currentStreakDays = current, longestStreakDays = longest)
    }

    private fun isNextCalendarDay(prevDayStart: Long, nextDayStart: Long, timeZone: TimeZone): Boolean {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = prevDayStart
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return startOfDay(cal.timeInMillis, timeZone) == nextDayStart
    }

    fun computeDiscoveries(
        periodEvents: List<RawPlayEvent>,
        priorArtistKeys: Set<String>,
        limit: Int = 10
    ): List<DiscoveredArtist> {
        val accMap = HashMap<String, DiscoveryAcc>()
        for (event in periodEvents) {
            if (event.playTimeMs <= 0L) continue
            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(event.artist, event.album)
            if (cleanArtist.isBlank()) continue
            val key = ArtistNameNormalizer.canonicalKey(cleanArtist)
            if (key in priorArtistKeys) continue
            val acc = accMap.getOrPut(key) {
                DiscoveryAcc(cleanArtist, event.artworkUrl, event.timestampMs)
            }
            if (acc.artworkUrl.isNullOrBlank() && !event.artworkUrl.isNullOrBlank()) {
                acc.artworkUrl = event.artworkUrl
            }
            if (event.timestampMs < acc.firstPlayMs) {
                acc.firstPlayMs = event.timestampMs
            }
            acc.ms += event.playTimeMs
            acc.videos.getOrPut(event.videoId) { mutableListOf() }
                .add(PlayChunk(event.timestampMs, event.playTimeMs, event.sessionId))
        }

        return accMap.values
            .map { acc ->
                var plays = 0
                for (chunks in acc.videos.values) {
                    plays += PlaySessionCounter.playCountBySession(chunks)
                }
                DiscoveredArtist(
                    artist = acc.artist,
                    artworkUrl = acc.artworkUrl,
                    firstPlayMs = acc.firstPlayMs,
                    plays = plays,
                    timeListenedMs = acc.ms
                )
            }
            .filter { it.plays > 0 || it.timeListenedMs > 0L }
            .sortedWith(compareByDescending<DiscoveredArtist> { it.timeListenedMs }.thenByDescending { it.plays })
            .take(limit)
    }

    fun computePersonality(
        totals: WatchHistoryManager.ListeningTotals,
        hourDistribution: List<Long>,
        weekdayDistribution: List<Long>,
        topSongs: List<WatchHistoryManager.TopEntry>,
        topArtists: List<WatchHistoryManager.TopEntry>,
        discoveriesCount: Int,
        avgSessionMs: Long,
        longestStreakDays: Int
    ): ListeningPersonality? {
        if (totals.totalPlays < 10 || totals.totalTimeListenedMs <= 0L) return null

        val totalMs = totals.totalTimeListenedMs.toFloat()
        val hourTotal = hourDistribution.sum().takeIf { it > 0L }?.toFloat() ?: totalMs
        val weekdayTotal = weekdayDistribution.sum().takeIf { it > 0L }?.toFloat() ?: totalMs

        val nightMs = if (hourDistribution.size == 24) {
            hourDistribution[22] + hourDistribution[23] + hourDistribution[0] +
                hourDistribution[1] + hourDistribution[2] + hourDistribution[3]
        } else 0L
        val nightRatio = (nightMs / hourTotal).coerceIn(0f, 1f)

        val morningMs = if (hourDistribution.size == 24) {
            hourDistribution[6] + hourDistribution[7] + hourDistribution[8] + hourDistribution[9]
        } else 0L
        val morningRatio = (morningMs / hourTotal).coerceIn(0f, 1f)

        val weekendMs = if (weekdayDistribution.size == 7) {
            weekdayDistribution[0] + weekdayDistribution[6]
        } else 0L
        val weekendRatio = (weekendMs / weekdayTotal).coerceIn(0f, 1f)

        val loyalRatio = ((topArtists.firstOrNull()?.timeListenedMs ?: 0L) / totalMs).coerceIn(0f, 1f)

        val playsPerSong = totals.totalPlays.toFloat() / totals.uniqueSongs.coerceAtLeast(1)
        val top3SongRatio = (topSongs.take(3).sumOf { it.timeListenedMs } / totalMs).coerceIn(0f, 1f)
        val repeaterRatio = maxOf(
            ((playsPerSong - 1f) / 4f).coerceIn(0f, 1f),
            top3SongRatio
        )

        val explorerRatio = if (totals.uniqueArtists >= 5) {
            (discoveriesCount.toFloat() / totals.uniqueArtists.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val marathonRatio = (avgSessionMs.toFloat() / (MARATHON_SESSION_MS * 1.5f)).coerceIn(0f, 1f)

        val candidates = mutableListOf<Triple<ListeningArchetype, PersonalityTrait, Float>>()
        if (nightRatio >= 0.38f) {
            candidates.add(Triple(ListeningArchetype.NOCTURNAL, PersonalityTrait.LATE_NIGHT_PEAK, nightRatio))
        }
        if (morningRatio >= 0.35f) {
            candidates.add(Triple(ListeningArchetype.EARLY_BIRD, PersonalityTrait.MORNING_PEAK, morningRatio))
        }
        if (weekendRatio >= 0.50f) {
            candidates.add(Triple(ListeningArchetype.WEEKENDER, PersonalityTrait.WEEKEND_HEAVY, weekendRatio))
        }
        if (loyalRatio >= 0.35f) {
            candidates.add(Triple(ListeningArchetype.LOYAL, PersonalityTrait.TOP_ARTIST_LOYAL, loyalRatio))
        }
        if (playsPerSong >= 3.0f || top3SongRatio >= 0.45f) {
            candidates.add(Triple(ListeningArchetype.REPEATER, PersonalityTrait.HIGH_REPLAY, repeaterRatio))
        }
        if (explorerRatio >= 0.45f) {
            candidates.add(Triple(ListeningArchetype.EXPLORER, PersonalityTrait.NEW_ARTISTS, explorerRatio))
        }
        if (avgSessionMs >= MARATHON_SESSION_MS) {
            candidates.add(Triple(ListeningArchetype.MARATHONER, PersonalityTrait.LONG_SESSIONS, marathonRatio.coerceAtLeast(0.66f)))
        }

        val winner = candidates.maxByOrNull { it.third }
        val archetype = winner?.first ?: ListeningArchetype.BALANCED
        val dominantRatio = winner?.third ?: 0.5f

        val traitSignals = listOf(
            PersonalityTrait.LATE_NIGHT_PEAK to nightRatio,
            PersonalityTrait.MORNING_PEAK to morningRatio,
            PersonalityTrait.WEEKEND_HEAVY to weekendRatio,
            PersonalityTrait.TOP_ARTIST_LOYAL to loyalRatio,
            PersonalityTrait.HIGH_REPLAY to repeaterRatio,
            PersonalityTrait.NEW_ARTISTS to explorerRatio,
            PersonalityTrait.LONG_SESSIONS to marathonRatio,
            PersonalityTrait.STEADY_STREAK to (longestStreakDays / 14f).coerceIn(0f, 1f),
            PersonalityTrait.VARIED_TASTE to (1f - loyalRatio).coerceIn(0f, 1f)
        ).sortedByDescending { it.second }

        val traits = LinkedHashSet<PersonalityTrait>()
        if (winner != null) {
            traits.add(winner.second)
        }
        for ((trait, score) in traitSignals) {
            if (traits.size >= 3) break
            if (score > 0.25f) {
                traits.add(trait)
            }
        }
        if (traits.size < 2) {
            traits.add(PersonalityTrait.VARIED_TASTE)
        }
        if (traits.size < 2) {
            traits.add(PersonalityTrait.STEADY_STREAK)
        }

        return ListeningPersonality(
            archetype = archetype,
            traits = traits.take(3),
            dominantRatio = dominantRatio
        )
    }

    fun mergeRollupsAndEvents(
        rollups: List<MonthlyRollup>,
        recentEvents: List<RawPlayEvent>,
        topLimit: Int = 50,
        timeZone: TimeZone = TimeZone.getDefault()
    ): AggregatedEvents {
        if (rollups.isEmpty()) {
            return aggregateEvents(recentEvents, topLimit = topLimit, timeZone = timeZone)
        }

        val rollupMonths = rollups.mapTo(HashSet()) { startOfMonth(it.monthStartMs, timeZone) }
        val uncoveredEvents = recentEvents.filter { startOfMonth(it.timestampMs, timeZone) !in rollupMonths }

        val uncoveredAgg = aggregateEvents(uncoveredEvents, topLimit = Int.MAX_VALUE, timeZone = timeZone)
        val rawMetadataAgg = aggregateEvents(recentEvents, topLimit = topLimit, timeZone = timeZone)

        val mergedSongs = HashMap<String, RollupTopItem>()
        for (rollup in rollups) {
            for (song in rollup.topSongs) {
                val existing = mergedSongs[song.id]
                mergedSongs[song.id] = if (existing == null) song else existing.copy(
                    title = existing.title.ifBlank { song.title },
                    subtitle = existing.subtitle.ifBlank { song.subtitle },
                    artworkUrl = existing.artworkUrl?.takeIf { it.isNotBlank() } ?: song.artworkUrl,
                    plays = existing.plays + song.plays,
                    timeListenedMs = existing.timeListenedMs + song.timeListenedMs
                )
            }
        }
        for (song in uncoveredAgg.rollupSongs) {
            val existing = mergedSongs[song.id]
            mergedSongs[song.id] = if (existing == null) song else existing.copy(
                title = existing.title.ifBlank { song.title },
                subtitle = existing.subtitle.ifBlank { song.subtitle },
                artworkUrl = existing.artworkUrl?.takeIf { it.isNotBlank() } ?: song.artworkUrl,
                plays = existing.plays + song.plays,
                timeListenedMs = existing.timeListenedMs + song.timeListenedMs
            )
        }

        val mergedArtists = HashMap<String, RollupTopItem>()
        for (rollup in rollups) {
            for (artist in rollup.topArtists) {
                val key = artist.id.ifBlank { ArtistNameNormalizer.canonicalKey(artist.title) }
                val existing = mergedArtists[key]
                mergedArtists[key] = if (existing == null) artist.copy(id = key) else existing.copy(
                    title = existing.title.ifBlank { artist.title },
                    artworkUrl = existing.artworkUrl?.takeIf { it.isNotBlank() } ?: artist.artworkUrl,
                    plays = existing.plays + artist.plays,
                    timeListenedMs = existing.timeListenedMs + artist.timeListenedMs
                )
            }
        }
        for (artist in uncoveredAgg.rollupArtists) {
            val key = artist.id.ifBlank { ArtistNameNormalizer.canonicalKey(artist.title) }
            val existing = mergedArtists[key]
            mergedArtists[key] = if (existing == null) artist.copy(id = key) else existing.copy(
                title = existing.title.ifBlank { artist.title },
                artworkUrl = existing.artworkUrl?.takeIf { it.isNotBlank() } ?: artist.artworkUrl,
                plays = existing.plays + artist.plays,
                timeListenedMs = existing.timeListenedMs + artist.timeListenedMs
            )
        }

        val sortedRollupSongs = mergedSongs.values
            .sortedWith(compareByDescending<RollupTopItem> { it.timeListenedMs }.thenByDescending { it.plays })
            .take(topLimit)

        val sortedRollupArtists = mergedArtists.values
            .sortedWith(compareByDescending<RollupTopItem> { it.timeListenedMs }.thenByDescending { it.plays })
            .take(topLimit)

        val totalPlays = rollups.sumOf { it.totalPlays } + uncoveredAgg.totals.totalPlays
        val totalTimeMs = rollups.sumOf { it.totalTimeMs } + uncoveredAgg.totals.totalTimeListenedMs
        val extraSongs = rollups.sumOf { (it.uniqueSongs - it.topSongs.size).coerceAtLeast(0) }
        val extraArtists = rollups.sumOf { (it.uniqueArtists - it.topArtists.size).coerceAtLeast(0) }

        return AggregatedEvents(
            totals = WatchHistoryManager.ListeningTotals(
                totalPlays = totalPlays,
                totalTimeListenedMs = totalTimeMs,
                uniqueSongs = (mergedSongs.values.count { it.plays > 0 } + extraSongs).coerceAtMost(totalPlays),
                uniqueArtists = (mergedArtists.values.count { it.plays > 0 } + extraArtists).coerceAtMost(totalPlays)
            ),
            topSongs = sortedRollupSongs.map {
                WatchHistoryManager.TopEntry(it.title, it.subtitle, it.artworkUrl, it.plays, it.timeListenedMs)
            },
            topArtists = sortedRollupArtists.map {
                WatchHistoryManager.TopEntry(it.title, it.subtitle, it.artworkUrl, it.plays, it.timeListenedMs)
            },
            topAlbums = rawMetadataAgg.topAlbums,
            rollupSongs = sortedRollupSongs,
            rollupArtists = sortedRollupArtists,
            hourDistribution = rawMetadataAgg.hourDistribution,
            weekdayDistribution = rawMetadataAgg.weekdayDistribution,
            firstAlbumEventMs = rawMetadataAgg.firstAlbumEventMs,
            approximate = rawMetadataAgg.approximate,
            latestLegacyMs = rawMetadataAgg.latestLegacyMs,
            avgSessionMs = rawMetadataAgg.avgSessionMs
        )
    }

    fun buildWrappedReport(
        granularity: WrappedGranularity,
        periodStartMs: Long,
        periodEndMs: Long,
        isInProgress: Boolean,
        periodEvents: List<RawPlayEvent>,
        priorArtistKeys: Set<String>,
        previousTotalTimeMs: Long,
        nowMs: Long,
        rollups: List<MonthlyRollup> = emptyList(),
        topLimit: Int = 10,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WrappedPeriodReport? {
        val agg = if (rollups.isNotEmpty()) {
            mergeRollupsAndEvents(rollups, periodEvents, topLimit = topLimit, timeZone = timeZone)
        } else {
            aggregateEvents(periodEvents, topLimit = topLimit, timeZone = timeZone)
        }

        if (agg.totals.totalPlays == 0 && agg.totals.totalTimeListenedMs == 0L) {
            return null
        }

        val daily = computeDailyActivity(periodEvents, timeZone = timeZone)
        val streaks = computeStreaks(daily, nowMs = nowMs.coerceAtMost(periodEndMs), timeZone = timeZone)
        val discoveries = computeDiscoveries(periodEvents, priorArtistKeys, limit = Int.MAX_VALUE)
        val personality = computePersonality(
            totals = agg.totals,
            hourDistribution = agg.hourDistribution,
            weekdayDistribution = agg.weekdayDistribution,
            topSongs = agg.topSongs,
            topArtists = agg.topArtists,
            discoveriesCount = discoveries.size,
            avgSessionMs = agg.avgSessionMs,
            longestStreakDays = streaks.longestStreakDays
        )

        val slides = mutableListOf<WrappedSlideType>()
        slides.add(WrappedSlideType.INTRO)
        slides.add(WrappedSlideType.TOTAL_TIME)
        if (agg.topSongs.isNotEmpty()) slides.add(WrappedSlideType.TOP_SONG)
        if (agg.topArtists.isNotEmpty()) slides.add(WrappedSlideType.TOP_ARTIST)
        if (agg.topAlbums.isNotEmpty()) slides.add(WrappedSlideType.TOP_ALBUM)
        slides.add(WrappedSlideType.LISTENING_CLOCK)
        if (streaks.longestStreakDays > 0 || discoveries.isNotEmpty()) {
            slides.add(WrappedSlideType.STREAK_AND_DISCOVERY)
        }
        if (personality != null) {
            slides.add(WrappedSlideType.PERSONALITY)
        }
        slides.add(WrappedSlideType.SUMMARY)

        return WrappedPeriodReport(
            granularity = granularity,
            periodStartMs = periodStartMs,
            periodEndMs = periodEndMs,
            isInProgress = isInProgress,
            totalTimeMs = agg.totals.totalTimeListenedMs,
            previousTotalTimeMs = previousTotalTimeMs,
            plays = agg.totals.totalPlays,
            uniqueSongs = agg.totals.uniqueSongs,
            uniqueArtists = agg.totals.uniqueArtists,
            topSongs = agg.topSongs,
            topArtists = agg.topArtists,
            topAlbums = agg.topAlbums,
            hourDistribution = agg.hourDistribution,
            weekdayDistribution = agg.weekdayDistribution,
            streaks = streaks,
            discoveries = discoveries,
            personality = personality,
            approximate = agg.approximate,
            slides = slides
        )
    }
}
