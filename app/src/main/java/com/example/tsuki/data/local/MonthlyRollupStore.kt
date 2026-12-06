package com.example.tsuki.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.TimeZone

internal object MonthlyRollupStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getAllRollups(db: SQLiteDatabase): List<MonthlyRollup> {
        return queryRollups(db, null, null)
    }

    fun getRollupsInRange(db: SQLiteDatabase, fromMs: Long, toMs: Long): List<MonthlyRollup> {
        return queryRollups(
            db,
            "month_start_ms >= ? AND month_start_ms < ?",
            arrayOf(fromMs.toString(), toMs.toString())
        )
    }

    fun upsertRollup(db: SQLiteDatabase, rollup: MonthlyRollup) {
        val values = ContentValues().apply {
            put("month_start_ms", rollup.monthStartMs)
            put("total_time_ms", rollup.totalTimeMs)
            put("total_plays", rollup.totalPlays)
            put("unique_songs", rollup.uniqueSongs)
            put("unique_artists", rollup.uniqueArtists)
            put("top_songs_json", json.encodeToString(rollup.topSongs))
            put("top_artists_json", json.encodeToString(rollup.topArtists))
            put("updated_at_ms", rollup.updatedAtMs)
        }
        db.insertWithOnConflict(
            WatchHistoryDbHelper.TABLE_MONTHLY_ROLLUPS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearRollups(db: SQLiteDatabase) {
        db.delete(WatchHistoryDbHelper.TABLE_MONTHLY_ROLLUPS, null, null)
    }

    fun backfillClosedMonths(
        db: SQLiteDatabase,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        val currentMonthStart = StatsAggregator.startOfMonth(nowMs, timeZone)
        var minTs: Long? = null
        db.rawQuery(
            "SELECT MIN(timestamp) FROM ${WatchHistoryDbHelper.TABLE_PLAY_EVENTS} WHERE timestamp < ?",
            arrayOf(currentMonthStart.toString())
        ).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) {
                minTs = cursor.getLong(0)
            }
        }
        val earliest = minTs ?: return

        val existingUpdated = HashMap<Long, Long>()
        db.query(
            WatchHistoryDbHelper.TABLE_MONTHLY_ROLLUPS,
            arrayOf("month_start_ms", "updated_at_ms"),
            null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                existingUpdated[cursor.getLong(0)] = cursor.getLong(1)
            }
        }

        var monthStart = StatsAggregator.startOfMonth(earliest, timeZone)
        while (monthStart < currentMonthStart) {
            val monthEnd = StatsAggregator.nextMonthStart(monthStart, timeZone)
            val prevUpdated = existingUpdated[monthStart]
            if (prevUpdated == null || prevUpdated < monthEnd) {
                val events = loadMonthEvents(db, monthStart, monthEnd)
                if (events.isNotEmpty()) {
                    val agg = StatsAggregator.aggregateEvents(events, topLimit = 50, timeZone = timeZone)
                    if (agg.totals.totalTimeListenedMs > 0L || agg.totals.totalPlays > 0) {
                        upsertRollup(
                            db,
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

    private fun loadMonthEvents(db: SQLiteDatabase, startMs: Long, endMs: Long): List<RawPlayEvent> {
        val list = mutableListOf<RawPlayEvent>()
        db.query(
            WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
            arrayOf("video_id", "title", "artist", "album", "artwork_url", "timestamp", "play_time_ms", "session_id"),
            "timestamp >= ? AND timestamp < ?",
            arrayOf(startMs.toString(), endMs.toString()),
            null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    RawPlayEvent(
                        videoId = cursor.getString(0).orEmpty(),
                        title = cursor.getString(1).orEmpty(),
                        artist = cursor.getString(2).orEmpty(),
                        album = cursor.getString(3).orEmpty(),
                        artworkUrl = cursor.getString(4),
                        timestampMs = cursor.getLong(5),
                        playTimeMs = cursor.getLong(6),
                        sessionId = cursor.getString(7)
                    )
                )
            }
        }
        return list
    }

    private fun queryRollups(
        db: SQLiteDatabase,
        selection: String?,
        selectionArgs: Array<String>?
    ): List<MonthlyRollup> {
        val list = mutableListOf<MonthlyRollup>()
        runCatching {
            db.query(
                WatchHistoryDbHelper.TABLE_MONTHLY_ROLLUPS,
                arrayOf(
                    "month_start_ms",
                    "total_time_ms",
                    "total_plays",
                    "unique_songs",
                    "unique_artists",
                    "top_songs_json",
                    "top_artists_json",
                    "updated_at_ms"
                ),
                selection,
                selectionArgs,
                null,
                null,
                "month_start_ms ASC"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val topSongs = runCatching {
                        json.decodeFromString<List<RollupTopItem>>(cursor.getString(5).orEmpty())
                    }.getOrDefault(emptyList())
                    val topArtists = runCatching {
                        json.decodeFromString<List<RollupTopItem>>(cursor.getString(6).orEmpty())
                    }.getOrDefault(emptyList())
                    list.add(
                        MonthlyRollup(
                            monthStartMs = cursor.getLong(0),
                            totalTimeMs = cursor.getLong(1),
                            totalPlays = cursor.getInt(2),
                            uniqueSongs = cursor.getInt(3),
                            uniqueArtists = cursor.getInt(4),
                            topSongs = topSongs,
                            topArtists = topArtists,
                            updatedAtMs = cursor.getLong(7)
                        )
                    )
                }
            }
        }
        return list
    }
}
