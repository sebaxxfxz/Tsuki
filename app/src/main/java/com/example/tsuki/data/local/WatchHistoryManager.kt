package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.db.entities.PlayEventEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toAudioMediaTrack
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toMediaTrack
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class WatchHistoryEntry(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val isVideoItem: Boolean,
    val playCount: Int,
    val lastPlayedTimestamp: Long,
    val watchDurationMs: Long
)

class WatchHistoryManager(
    context: Context,
    private val db: TsukiDatabase,
    private val scrobbleCoordinator: com.example.tsuki.data.scrobble.ScrobbleCoordinator
) {

    private val appContext = context.applicationContext
    internal val dao: WatchHistoryDao = db.watchHistoryDao()
    private val _historyVersion = MutableStateFlow(System.currentTimeMillis())
    val historyVersion: StateFlow<Long> = _historyVersion.asStateFlow()
    private val snapshotCache = ConcurrentHashMap<StatsPeriod, Pair<Long, StatsSnapshot>>()

    @Volatile
    var privateMode: Boolean = false
        private set

    private val privacyScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        val prefs = PlayerPreferences(appContext)
        privacyScope.launch {
            prefs.privateMode.collect { privateMode = it }
        }
    }

    fun setPrivateMode(enabled: Boolean) {
        privateMode = enabled
    }

    fun recentTracksFlow(limit: Int = 20, audioOnly: Boolean = false): Flow<List<MediaTrack>> {
        return historyVersion.map {
            val tracks = getRecentTracks(limit)
            if (audioOnly) tracks.filter { !it.isVideoItem } else tracks
        }
    }

    suspend fun getRecentTracks(limit: Int = 20): List<MediaTrack> = withContext(Dispatchers.IO) {
        getRecentHistory(limit).map { entry ->
            MediaTrack(
                id = entry.videoId,
                title = entry.title,
                artist = entry.artist,
                artworkUrl = entry.artworkUrl,
                isLocal = false,
                mediaType = if (entry.isVideoItem) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO,
                videoId = entry.videoId,
                isVideoItem = entry.isVideoItem
            )
        }
    }

    suspend fun getSustainedAudioTracks(limit: Int = 25): List<MediaTrack> = withContext(Dispatchers.IO) {
        val list = mutableListOf<MediaTrack>()
        val windowStart = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L
        try {
            list.addAll(dao.getSustainedAudioFromEvents(windowStart, 120000L, limit).map { it.toAudioMediaTrack() })
            list.addAll(dao.getTopPlayedAudio(limit).map { it.toMediaTrack() })
        } catch (_: Exception) {}
        list.distinctBy { it.videoId ?: it.id }.take(limit)
    }

    suspend fun getAllHistory(): List<WatchHistoryEntry> = getRecentHistory(Int.MAX_VALUE)

    suspend fun insertEntry(entry: WatchHistoryEntry) = withContext(Dispatchers.IO) {
        try {
            dao.insertOrMergeHistory(
                WatchHistoryEntity(
                    videoId = entry.videoId,
                    title = entry.title,
                    artist = entry.artist,
                    artworkUrl = entry.artworkUrl,
                    isVideo = if (entry.isVideoItem) 1 else 0,
                    playCount = entry.playCount,
                    lastPlayed = entry.lastPlayedTimestamp,
                    watchDuration = entry.watchDurationMs
                )
            )
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun recordPlayback(track: MediaTrack, watchDurationMs: Long = 0L) = withContext(Dispatchers.IO) {
        if (privateMode) return@withContext
        try {
            val videoId = track.videoId ?: track.id
            val now = System.currentTimeMillis()
            dao.recordPlayback(
                videoId = videoId,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                isVideo = track.isVideoItem,
                nowMs = now,
                watchDurationMs = watchDurationMs
            )
            _historyVersion.value = now
            try {
                if (watchDurationMs > 0 && !privateMode) {
                    scrobbleCoordinator
                        .onPlaybackProgress(
                            title = track.title,
                            artist = track.artist,
                            album = null,
                            listenedMs = watchDurationMs,
                            durationMs = track.durationMs
                        )
                }
            } catch (_: Exception) {}
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getRecentHistory(limit: Int = 30): List<WatchHistoryEntry> = withContext(Dispatchers.IO) {
        try {
            dao.getRecentHistory(limit).map { it.toEntry() }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun getMostPlayedTracks(limit: Int = 15, days: Int = 14): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            val cutoff = System.currentTimeMillis() - days * 24L * 3600L * 1000L
            dao.getMostPlayedSince(cutoff, limit).map { it.toMediaTrack() }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun getForgottenFavorites(limit: Int = 20): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            val cutoff = System.currentTimeMillis() - 14L * 24L * 3600L * 1000L
            dao.getForgottenFavorites(cutoff, limit * 3).shuffled().take(limit).map { it.toMediaTrack() }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        try {
            dao.clearHistoryAndStats()
            snapshotCache.clear()
            checkpointAndVacuum()
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun clearStats() = withContext(Dispatchers.IO) {
        try {
            dao.clearStatsOnly()
            snapshotCache.clear()
            checkpointAndVacuum()
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun recordPlayEvent(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        playTimeMs: Long,
        timestamp: Long = System.currentTimeMillis(),
        sessionId: String? = null,
        album: String = ""
    ) = withContext(Dispatchers.IO) {
        if (playTimeMs <= 0) return@withContext
        if (privateMode) return@withContext
        try {
            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(artist, album).ifBlank { artist.trim() }
            dao.insertPlayEvent(
                PlayEventEntity(
                    videoId = videoId,
                    title = title,
                    artist = cleanArtist,
                    artworkUrl = artworkUrl,
                    timestamp = timestamp,
                    playTimeMs = playTimeMs,
                    sessionId = sessionId,
                    album = album.trim()
                )
            )
            if (playEventInsertCount.incrementAndGet() % 50 == 0) {
                runCatching {
                    MonthlyRollupStore.backfillClosedMonths(dao, System.currentTimeMillis())
                }
                runCatching {
                    dao.prunePlayEvents(MAX_PLAY_EVENTS)
                }
            }
            snapshotCache.clear()
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getAllPlayEvents(limit: Int = 5000): List<com.example.tsuki.data.backup.BackupPlayEvent> = withContext(Dispatchers.IO) {
        try {
            dao.getAllPlayEvents(limit.coerceAtLeast(1)).mapNotNull { entity ->
                if (entity.videoId.isBlank() || entity.playTimeMs <= 0L) {
                    null
                } else {
                    com.example.tsuki.data.backup.BackupPlayEvent(
                        videoId = entity.videoId,
                        title = entity.title.ifBlank { entity.videoId },
                        artist = entity.artist,
                        artworkUrl = entity.artworkUrl?.takeIf { it.isNotBlank() },
                        timestamp = entity.timestamp,
                        playTimeMs = entity.playTimeMs
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun importPlayEventIfAbsent(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        playTimeMs: Long,
        timestamp: Long
    ): Boolean = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || playTimeMs <= 0L) return@withContext false
        try {
            if (dao.existsPlayEvent(videoId, timestamp, playTimeMs)) return@withContext false
            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(artist).ifBlank { artist.trim() }
            dao.insertPlayEvent(
                PlayEventEntity(
                    videoId = videoId,
                    title = title,
                    artist = cleanArtist,
                    artworkUrl = artworkUrl,
                    timestamp = timestamp,
                    playTimeMs = playTimeMs,
                    sessionId = null,
                    album = ""
                )
            )
            snapshotCache.clear()
            _historyVersion.value = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    data class ListeningTotals(
        val totalPlays: Int,
        val totalTimeListenedMs: Long,
        val uniqueSongs: Int,
        val uniqueArtists: Int
    )

    suspend fun getListeningTotals(fromTimestamp: Long): ListeningTotals = withContext(Dispatchers.IO) {
        var totals = ListeningTotals(0, 0L, 0, 0)
        try {
            val chunksByVideo = HashMap<String, MutableList<PlayChunk>>()
            val artists = HashSet<String>()
            var totalMs = 0L
            for (entity in dao.getPlayEventsFrom(fromTimestamp)) {
                val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(entity.artist)
                if (cleanArtist.isNotBlank()) {
                    artists.add(ArtistNameNormalizer.canonicalKey(cleanArtist))
                }
                totalMs += entity.playTimeMs
                chunksByVideo.getOrPut(entity.videoId) { mutableListOf() }
                    .add(PlayChunk(entity.timestamp, entity.playTimeMs, entity.sessionId))
            }
            var plays = 0
            for (chunks in chunksByVideo.values) plays += PlaySessionCounter.playCountBySession(chunks)
            totals = ListeningTotals(plays, totalMs, chunksByVideo.size, artists.size)
        } catch (_: Exception) {}
        totals
    }

    data class TopEntry(val title: String, val subtitle: String, val artworkUrl: String?, val plays: Int, val timeListenedMs: Long)

    suspend fun getTopSongs(limit: Int, fromTimestamp: Long): List<TopEntry> = withContext(Dispatchers.IO) {
        val list = mutableListOf<TopEntry>()
        try {
            val agg = HashMap<String, WeekAgg>()
            for (entity in dao.getPlayEventsFrom(fromTimestamp)) {
                val displayArtist = ArtistNameNormalizer.extractPrimaryArtist(entity.artist).ifBlank { entity.artist }
                val entry = agg.getOrPut(entity.videoId) { WeekAgg(entity.title, displayArtist, entity.artworkUrl) }
                entry.ms += entity.playTimeMs
                entry.chunks.add(PlayChunk(entity.timestamp, entity.playTimeMs, entity.sessionId))
            }
            for (entry in agg.values) entry.plays = PlaySessionCounter.playCountBySession(entry.chunks)
            agg.values
                .sortedWith(compareByDescending<WeekAgg> { it.ms }.thenByDescending { it.plays })
                .take(limit)
                .mapTo(list) { TopEntry(it.title, it.artist, it.artworkUrl, it.plays, it.ms) }
        } catch (_: Exception) {}
        list
    }

    suspend fun getTopArtists(limit: Int, fromTimestamp: Long): List<TopEntry> = withContext(Dispatchers.IO) {
        val list = mutableListOf<TopEntry>()
        try {
            val artistVideos = HashMap<String, HashMap<String, MutableList<PlayChunk>>>()
            val artistDisplay = HashMap<String, String>()
            val artistArtwork = HashMap<String, String?>()
            val artistMs = HashMap<String, Long>()
            for (entity in dao.getPlayEventsFrom(fromTimestamp)) {
                val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(entity.artist)
                if (cleanArtist.isBlank()) continue
                val key = ArtistNameNormalizer.canonicalKey(cleanArtist)
                artistDisplay.putIfAbsent(key, cleanArtist)
                if (artistArtwork[key].isNullOrBlank() && !entity.artworkUrl.isNullOrBlank()) {
                    artistArtwork[key] = entity.artworkUrl
                }
                artistMs[key] = (artistMs[key] ?: 0L) + entity.playTimeMs
                artistVideos
                    .getOrPut(key) { HashMap() }
                    .getOrPut(entity.videoId) { mutableListOf() }
                    .add(PlayChunk(entity.timestamp, entity.playTimeMs, entity.sessionId))
            }
            artistVideos.entries
                .map { (key, videos) ->
                    var totalPlays = 0
                    for (chunks in videos.values) {
                        totalPlays += PlaySessionCounter.playCountBySession(chunks)
                    }
                    TopEntry(
                        title = artistDisplay[key].orEmpty(),
                        subtitle = "${videos.size} canciones",
                        artworkUrl = artistArtwork[key],
                        plays = totalPlays,
                        timeListenedMs = artistMs[key] ?: 0L
                    )
                }
                .sortedWith(compareByDescending<TopEntry> { it.timeListenedMs }.thenByDescending { it.plays })
                .take(limit)
                .toCollection(list)
        } catch (_: Exception) {}
        list
    }

    suspend fun getHourDistribution(fromTimestamp: Long): List<Long> = withContext(Dispatchers.IO) {
        val buckets = MutableList(24) { 0L }
        try {
            for (row in dao.getHourDistribution(fromTimestamp)) {
                buckets[row.bucket.coerceIn(0, 23)] = row.totalMs
            }
        } catch (_: Exception) {}
        buckets
    }

    suspend fun getWeekdayDistribution(fromTimestamp: Long): List<Long> = withContext(Dispatchers.IO) {
        val buckets = MutableList(7) { 0L }
        try {
            for (row in dao.getWeekdayDistribution(fromTimestamp)) {
                buckets[row.bucket.coerceIn(0, 6)] = row.totalMs
            }
        } catch (_: Exception) {}
        buckets
    }

    data class DailyListen(val dayStartMs: Long, val timeListenedMs: Long, val plays: Int)

    suspend fun getDailyListenTime(days: Int = 365): List<DailyListen> = withContext(Dispatchers.IO) {
        val fromTs = System.currentTimeMillis() - days * 24L * 3600L * 1000L
        val events = queryRawEvents(fromMs = fromTs, toMs = null)
        StatsAggregator.computeDailyActivity(events)
    }

    suspend fun getStatsSnapshot(
        period: StatsPeriod,
        nowMs: Long = System.currentTimeMillis()
    ): StatsSnapshot = withContext(Dispatchers.IO) {
        val version = _historyVersion.value
        val cached = snapshotCache[period]
        if (cached != null && cached.first == version) {
            return@withContext cached.second
        }

        runCatching {
            MonthlyRollupStore.backfillClosedMonths(dao, nowMs)
        }

        val earliestMs = queryEarliestEventMs()
        val (periodStart, periodEnd) = StatsAggregator.periodBounds(period, nowMs, earliestMs)
        val prevBounds = StatsAggregator.previousPeriodBounds(period, periodStart, periodEnd)
        val activityFromMs = StatsAggregator.heatmapStart(nowMs)

        val snapshot = coroutineScope {
            val periodEventsDeferred = async {
                queryRawEvents(
                    fromMs = if (period == StatsPeriod.ALL_TIME) 0L else periodStart,
                    toMs = periodEnd + 1L
                )
            }
            val prevEventsDeferred = async {
                if (prevBounds != null) {
                    queryRawEvents(fromMs = prevBounds.first, toMs = prevBounds.second)
                } else {
                    emptyList()
                }
            }
            val priorArtistsDeferred = async {
                if (period == StatsPeriod.ALL_TIME) emptySet()
                else queryPriorArtistKeys(beforeMs = periodStart)
            }
            val dailyEventsDeferred = async {
                queryRawEvents(fromMs = activityFromMs, toMs = nowMs + 1L)
            }
            val rollupsDeferred = async {
                when (period) {
                    StatsPeriod.ALL_TIME -> MonthlyRollupStore.getAllRollups(dao)
                    StatsPeriod.THIS_YEAR -> MonthlyRollupStore.getRollupsInRange(
                        dao,
                        periodStart,
                        StatsAggregator.startOfMonth(nowMs)
                    )
                    else -> emptyList()
                }
            }

            val periodEvents = periodEventsDeferred.await()
            val prevEvents = prevEventsDeferred.await()
            val priorArtists = priorArtistsDeferred.await()
            val dailyEvents = dailyEventsDeferred.await()
            val rollups = rollupsDeferred.await()

            val aggregated = if (rollups.isNotEmpty()) {
                StatsAggregator.mergeRollupsAndEvents(rollups, periodEvents, topLimit = 50)
            } else {
                StatsAggregator.aggregateEvents(periodEvents, topLimit = 50)
            }

            val prevTotals = if (prevBounds != null && prevEvents.isNotEmpty()) {
                val prevAgg = StatsAggregator.aggregateEvents(prevEvents, topLimit = 1)
                if (prevAgg.totals.totalTimeListenedMs > 0L || prevAgg.totals.totalPlays > 0) {
                    prevAgg.totals
                } else null
            } else null

            val dailyActivity = StatsAggregator.computeDailyActivity(dailyEvents)
            val streaks = StatsAggregator.computeStreaks(dailyActivity, nowMs)
            val discoveries = StatsAggregator.computeDiscoveries(periodEvents, priorArtists, limit = Int.MAX_VALUE)
            val personality = StatsAggregator.computePersonality(
                totals = aggregated.totals,
                hourDistribution = aggregated.hourDistribution,
                weekdayDistribution = aggregated.weekdayDistribution,
                topSongs = aggregated.topSongs,
                topArtists = aggregated.topArtists,
                discoveriesCount = discoveries.size,
                avgSessionMs = aggregated.avgSessionMs,
                longestStreakDays = streaks.longestStreakDays
            )
            val firstDataMs = listOfNotNull(
                earliestMs,
                rollups.minOfOrNull { it.monthStartMs }
            ).minOrNull() ?: periodStart
            val effectiveStart = if (period == StatsPeriod.ALL_TIME) firstDataMs else periodStart
            val dailyAvg = StatsAggregator.dailyAverageMs(
                totalTimeMs = aggregated.totals.totalTimeListenedMs,
                startMs = maxOf(effectiveStart, firstDataMs),
                endMs = periodEnd
            )

            StatsSnapshot(
                period = period,
                periodStartMs = effectiveStart,
                periodEndMs = periodEnd,
                totals = aggregated.totals,
                previousTotals = prevTotals,
                dailyAverageMs = dailyAvg,
                topSongs = aggregated.topSongs.take(10),
                topArtists = aggregated.topArtists.take(10),
                topAlbums = aggregated.topAlbums.take(10),
                firstAlbumEventMs = aggregated.firstAlbumEventMs,
                hourDistribution = aggregated.hourDistribution,
                weekdayDistribution = aggregated.weekdayDistribution,
                dailyActivity = dailyActivity,
                streaks = streaks,
                discoveries = discoveries,
                personality = personality,
                approximate = aggregated.approximate,
                latestLegacyMs = aggregated.latestLegacyMs
            )
        }

        snapshotCache[period] = version to snapshot
        snapshot
    }

    suspend fun getWeeklyWrappedReport(
        inProgress: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): WrappedPeriodReport? = withContext(Dispatchers.IO) {
        val (startMs, endMs) = if (inProgress) {
            StatsAggregator.currentWeekBounds(nowMs)
        } else {
            StatsAggregator.closedWeekBounds(nowMs)
        }
        val prevSpan = 7L * 24L * 3600L * 1000L
        val prevStart = (startMs - prevSpan).coerceAtLeast(0L)
        coroutineScope {
            val eventsDef = async { queryRawEvents(startMs, endMs) }
            val prevEventsDef = async { queryRawEvents(prevStart, startMs) }
            val priorArtistsDef = async { queryPriorArtistKeys(startMs) }
            val events = eventsDef.await()
            val prevTime = prevEventsDef.await().sumOf { it.playTimeMs }
            val priorArtists = priorArtistsDef.await()
            StatsAggregator.buildWrappedReport(
                granularity = WrappedGranularity.WEEKLY,
                periodStartMs = startMs,
                periodEndMs = endMs,
                isInProgress = inProgress,
                periodEvents = events,
                priorArtistKeys = priorArtists,
                previousTotalTimeMs = prevTime,
                nowMs = nowMs
            )
        }
    }

    suspend fun getMonthlyWrappedReport(
        inProgress: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): WrappedPeriodReport? = withContext(Dispatchers.IO) {
        runCatching {
            MonthlyRollupStore.backfillClosedMonths(dao, nowMs)
        }
        val (startMs, endMs) = if (inProgress) {
            StatsAggregator.currentMonthBounds(nowMs)
        } else {
            StatsAggregator.closedMonthBounds(nowMs)
        }
        val (prevStart, prevEnd) = StatsAggregator.closedMonthBounds(startMs)
        coroutineScope {
            val eventsDef = async { queryRawEvents(startMs, endMs) }
            val prevEventsDef = async { queryRawEvents(prevStart, prevEnd) }
            val priorArtistsDef = async { queryPriorArtistKeys(startMs) }
            val rollupsDef = async {
                if (!inProgress) {
                    MonthlyRollupStore.getRollupsInRange(dao, startMs, endMs)
                } else emptyList()
            }
            val events = eventsDef.await()
            val prevTime = prevEventsDef.await().sumOf { it.playTimeMs }
            val priorArtists = priorArtistsDef.await()
            val rollups = rollupsDef.await()
            StatsAggregator.buildWrappedReport(
                granularity = WrappedGranularity.MONTHLY,
                periodStartMs = startMs,
                periodEndMs = endMs,
                isInProgress = inProgress,
                periodEvents = events,
                priorArtistKeys = priorArtists,
                previousTotalTimeMs = prevTime,
                nowMs = nowMs,
                rollups = rollups
            )
        }
    }

    internal suspend fun getYearlyWrappedReport(
        year: Int,
        nowMs: Long = System.currentTimeMillis()
    ): WrappedPeriodReport? = withContext(Dispatchers.IO) {
        runCatching {
            MonthlyRollupStore.backfillClosedMonths(dao, nowMs)
        }
        val (startMs, endMs) = StatsAggregator.yearBounds(year)
        val (prevStart, prevEnd) = StatsAggregator.yearBounds(year - 1)
        val isInProgress = nowMs < endMs
        val effectiveEnd = if (isInProgress) nowMs else endMs
        coroutineScope {
            val eventsDef = async { queryRawEvents(startMs, effectiveEnd) }
            val rollupsDef = async {
                MonthlyRollupStore.getRollupsInRange(dao, startMs, effectiveEnd)
            }
            val prevRollupsDef = async {
                MonthlyRollupStore.getRollupsInRange(dao, prevStart, prevEnd)
            }
            val priorArtistsDef = async { queryPriorArtistKeys(startMs) }
            val events = eventsDef.await()
            val rollups = rollupsDef.await()
            val prevTime = prevRollupsDef.await().sumOf { it.totalTimeMs }
            val priorArtists = priorArtistsDef.await()
            StatsAggregator.buildWrappedReport(
                granularity = WrappedGranularity.YEARLY,
                periodStartMs = startMs,
                periodEndMs = effectiveEnd,
                isInProgress = isInProgress,
                periodEvents = events,
                priorArtistKeys = priorArtists,
                previousTotalTimeMs = prevTime,
                nowMs = nowMs,
                rollups = rollups
            )
        }
    }

    private suspend fun queryRawEvents(fromMs: Long, toMs: Long?): List<RawPlayEvent> {
        return try {
            val rows = if (toMs != null) dao.getPlayEventsInRange(fromMs, toMs) else dao.getPlayEventsFrom(fromMs)
            rows.mapNotNull { entity ->
                if (entity.playTimeMs <= 0L) {
                    null
                } else {
                    RawPlayEvent(
                        videoId = entity.videoId,
                        title = entity.title,
                        artist = entity.artist,
                        album = entity.album,
                        artworkUrl = entity.artworkUrl,
                        timestampMs = entity.timestamp,
                        playTimeMs = entity.playTimeMs,
                        sessionId = entity.sessionId
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun queryPriorArtistKeys(beforeMs: Long): Set<String> {
        val keys = HashSet<String>()
        try {
            for (row in dao.getDistinctArtistAlbumsBefore(beforeMs)) {
                val clean = ArtistNameNormalizer.extractPrimaryArtist(row.artist, row.album)
                if (clean.isNotBlank()) {
                    keys.add(ArtistNameNormalizer.canonicalKey(clean))
                }
            }
            val priorRollups = MonthlyRollupStore.getRollupsInRange(dao, 0L, beforeMs)
            for (rollup in priorRollups) {
                for (artist in rollup.topArtists) {
                    val key = artist.id.ifBlank { ArtistNameNormalizer.canonicalKey(artist.title) }
                    if (key.isNotBlank()) keys.add(key)
                }
            }
        } catch (_: Exception) {}
        return keys
    }

    private suspend fun queryEarliestEventMs(): Long? {
        return try {
            dao.getEarliestEventTimestamp()
        } catch (_: Exception) {
            null
        }
    }

    data class WeeklyWrapped(
        val weekStartMs: Long,
        val totalTimeMs: Long,
        val plays: Int,
        val topSongs: List<TopEntry>,
        val topArtists: List<TopEntry>
    )

    private class WeekAgg(val title: String, val artist: String, val artworkUrl: String?) {
        var plays: Int = 0
        var ms: Long = 0L
        val chunks = mutableListOf<PlayChunk>()
    }

    suspend fun getWeeklyWrapped(weeksCount: Int = 12, topLimit: Int = 5): List<WeeklyWrapped> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val currentWeekStart = startOfWeekLocal(now)
        val fromTs = weekStartWeeksAgo(currentWeekStart, weeksCount - 1)
        val videoAgg = HashMap<Long, HashMap<String, WeekAgg>>()
        try {
            for (entity in dao.getPlayEventsFrom(fromTs)) {
                val artist = ArtistNameNormalizer.extractPrimaryArtist(entity.artist).ifBlank { entity.artist }
                val ws = startOfWeekLocal(entity.timestamp)
                videoAgg.getOrPut(ws) { HashMap() }
                    .getOrPut(entity.videoId) { WeekAgg(entity.title, artist, entity.artworkUrl) }
                    .let {
                        it.ms += entity.playTimeMs
                        it.chunks.add(PlayChunk(entity.timestamp, entity.playTimeMs, entity.sessionId))
                    }
            }
        } catch (_: Exception) {}
        val result = mutableListOf<WeeklyWrapped>()
        for (w in 0 until weeksCount) {
            val ws = weekStartWeeksAgo(currentWeekStart, w)
            val songAgg = HashMap<String, WeekAgg>()
            val artistAgg = HashMap<String, WeekAgg>()
            var weekMs = 0L
            var weekPlays = 0
            for (v in videoAgg[ws].orEmpty().values) {
                val plays = PlaySessionCounter.playCountBySession(v.chunks)
                weekMs += v.ms
                weekPlays += plays
                songAgg.getOrPut("${v.title}|${v.artist}") { WeekAgg(v.title, v.artist, v.artworkUrl) }.let {
                    it.plays += plays
                    it.ms += v.ms
                }
                val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(v.artist)
                if (cleanArtist.isNotBlank()) {
                    val artistKey = ArtistNameNormalizer.canonicalKey(cleanArtist)
                    artistAgg.getOrPut(artistKey) { WeekAgg(cleanArtist, "", v.artworkUrl) }.let {
                        it.plays += plays
                        it.ms += v.ms
                    }
                }
            }
            val songs = songAgg.values
                .sortedWith(compareByDescending<WeekAgg> { it.plays }.thenByDescending { it.ms })
                .take(topLimit)
                .map { TopEntry(it.title, it.artist, it.artworkUrl, it.plays, it.ms) }
            val artists = artistAgg.values
                .sortedWith(compareByDescending<WeekAgg> { it.ms }.thenByDescending { it.plays })
                .take(topLimit)
                .map { TopEntry(it.title, "", it.artworkUrl, it.plays, it.ms) }
            result.add(WeeklyWrapped(ws, weekMs, weekPlays, songs, artists))
        }
        result.sortedByDescending { it.weekStartMs }
    }

    suspend fun getMonthlyWrapped(topLimit: Int = 5): WeeklyWrapped? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStart = cal.timeInMillis
        val videoAgg = HashMap<String, WeekAgg>()
        try {
            for (entity in dao.getPlayEventsFrom(monthStart)) {
                val artist = ArtistNameNormalizer.extractPrimaryArtist(entity.artist).ifBlank { entity.artist }
                videoAgg.getOrPut(entity.videoId) { WeekAgg(entity.title, artist, entity.artworkUrl) }.let {
                    it.ms += entity.playTimeMs
                    it.chunks.add(PlayChunk(entity.timestamp, entity.playTimeMs, entity.sessionId))
                }
            }
        } catch (_: Exception) {}
        var totalMs = 0L
        var plays = 0
        val songAgg = HashMap<String, WeekAgg>()
        val artistAgg = HashMap<String, WeekAgg>()
        for (v in videoAgg.values) {
            val vPlays = PlaySessionCounter.playCountBySession(v.chunks)
            totalMs += v.ms
            plays += vPlays
            songAgg.getOrPut("${v.title}|${v.artist}") { WeekAgg(v.title, v.artist, v.artworkUrl) }.let {
                it.plays += vPlays
                it.ms += v.ms
            }
            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(v.artist)
            if (cleanArtist.isNotBlank()) {
                val artistKey = ArtistNameNormalizer.canonicalKey(cleanArtist)
                artistAgg.getOrPut(artistKey) { WeekAgg(cleanArtist, "", v.artworkUrl) }.let {
                    it.plays += vPlays
                    it.ms += v.ms
                }
            }
        }
        if (plays == 0 && totalMs == 0L) return@withContext null
        val songs = songAgg.values
            .sortedWith(compareByDescending<WeekAgg> { it.plays }.thenByDescending { it.ms })
            .take(topLimit)
            .map { TopEntry(it.title, it.artist, it.artworkUrl, it.plays, it.ms) }
        val artists = artistAgg.values
            .sortedWith(compareByDescending<WeekAgg> { it.ms }.thenByDescending { it.plays })
            .take(topLimit)
            .map { TopEntry(it.title, "", it.artworkUrl, it.plays, it.ms) }
        WeeklyWrapped(monthStart, totalMs, plays, songs, artists)
    }

    private fun startOfDayLocal(timestamp: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestamp
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun startOfWeekLocal(timestamp: Long): Long {
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.timeInMillis = startOfDayLocal(timestamp)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val diff = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        cal.add(Calendar.DAY_OF_YEAR, -diff)
        return cal.timeInMillis
    }

    private fun WatchHistoryEntity.toEntry(): WatchHistoryEntry = WatchHistoryEntry(
        videoId = videoId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        isVideoItem = isVideo == 1,
        playCount = playCount,
        lastPlayedTimestamp = lastPlayed,
        watchDurationMs = watchDuration
    )

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        db.checkpointAndVacuum()
    }

    companion object {
        private const val MAX_PLAY_EVENTS = 100_000
        private val playEventInsertCount = AtomicInteger(0)

        fun weekStartWeeksAgo(
            currentWeekStartMs: Long,
            weeksAgo: Int,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val cal = Calendar.getInstance(timeZone)
            cal.firstDayOfWeek = Calendar.MONDAY
            cal.timeInMillis = currentWeekStartMs
            cal.add(Calendar.WEEK_OF_YEAR, -weeksAgo)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }
    }
}
