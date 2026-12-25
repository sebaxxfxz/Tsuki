package com.example.tsuki.data.local

import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.db.entities.MonthlyRollupEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.TimeZone

internal object MonthlyRollupStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun getAllRollups(dao: WatchHistoryDao): List<MonthlyRollup> =
        runCatching { dao.getAllRollups().map { it.toModel() } }.getOrDefault(emptyList())

    suspend fun getRollupsInRange(dao: WatchHistoryDao, fromMs: Long, toMs: Long): List<MonthlyRollup> =
        runCatching { dao.getRollupsInRange(fromMs, toMs).map { it.toModel() } }.getOrDefault(emptyList())

    suspend fun upsertRollup(dao: WatchHistoryDao, rollup: MonthlyRollup) {
        dao.upsertRollup(
            MonthlyRollupEntity(
                monthStartMs = rollup.monthStartMs,
                totalTimeMs = rollup.totalTimeMs,
                totalPlays = rollup.totalPlays,
                uniqueSongs = rollup.uniqueSongs,
                uniqueArtists = rollup.uniqueArtists,
                topSongsJson = json.encodeToString(rollup.topSongs),
                topArtistsJson = json.encodeToString(rollup.topArtists),
                updatedAtMs = rollup.updatedAtMs
            )
        )
    }

    suspend fun clearRollups(dao: WatchHistoryDao) {
        dao.deleteAllRollups()
    }

    suspend fun backfillClosedMonths(
        dao: WatchHistoryDao,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        val currentMonthStart = StatsAggregator.startOfMonth(nowMs, timeZone)
        val earliest = dao.getEarliestEventTimestampBefore(currentMonthStart) ?: return
        val existingUpdated = dao.getRollupUpdatedRows().associate { it.monthStartMs to it.updatedAtMs }

        var monthStart = StatsAggregator.startOfMonth(earliest, timeZone)
        while (monthStart < currentMonthStart) {
            val monthEnd = StatsAggregator.nextMonthStart(monthStart, timeZone)
            val prevUpdated = existingUpdated[monthStart]
            if (prevUpdated == null || prevUpdated < monthEnd) {
                val events = loadMonthEvents(dao, monthStart, monthEnd)
                if (events.isNotEmpty()) {
                    val agg = StatsAggregator.aggregateEvents(events, topLimit = 50, timeZone = timeZone)
                    if (agg.totals.totalTimeListenedMs > 0L || agg.totals.totalPlays > 0) {
                        upsertRollup(
                            dao,
                            MonthlyRollup(
                                monthStartMs = monthStart,
                                totalTimeMs = agg.totals.totalTimeListenedMs,
                                totalPlays = agg.totals.totalPlays,
                                uniqueSongs = agg.totals.uniqueSongs,
                                uniqueArtists = agg.totals.uniqueArtists,
                                topSongs = agg.rollupSongs,
                                topArtists = agg.rollupArtists,
                                updatedAtMs = nowMs
                            )
                        )
                    }
                }
            }
            monthStart = monthEnd
        }
    }

    private suspend fun loadMonthEvents(dao: WatchHistoryDao, startMs: Long, endMs: Long): List<RawPlayEvent> {
        return dao.getPlayEventsInRange(startMs, endMs).map { entity ->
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

    private fun MonthlyRollupEntity.toModel(): MonthlyRollup {
        val topSongs = runCatching {
            json.decodeFromString<List<RollupTopItem>>(topSongsJson)
        }.getOrDefault(emptyList())
        val topArtists = runCatching {
            json.decodeFromString<List<RollupTopItem>>(topArtistsJson)
        }.getOrDefault(emptyList())
        return MonthlyRollup(
            monthStartMs = monthStartMs,
            totalTimeMs = totalTimeMs,
            totalPlays = totalPlays,
            uniqueSongs = uniqueSongs,
            uniqueArtists = uniqueArtists,
            topSongs = topSongs,
            topArtists = topArtists,
            updatedAtMs = updatedAtMs
        )
    }
}
