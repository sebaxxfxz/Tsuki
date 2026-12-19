package com.example.tsuki.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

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

class WatchHistoryDbHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HISTORY (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artwork_url TEXT,
                is_video INTEGER NOT NULL DEFAULT 0,
                play_count INTEGER NOT NULL DEFAULT 1,
                last_played INTEGER NOT NULL,
                watch_duration INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(SQL_CREATE_PLAY_EVENTS)
        createIndexes(db)
        db.execSQL(SQL_CREATE_MONTHLY_ROLLUPS)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(SQL_CREATE_PLAY_EVENTS)
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_PLAY_EVENTS ADD COLUMN session_id TEXT")
            }
        }
        if (oldVersion < 4) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_PLAY_EVENTS ADD COLUMN album TEXT NOT NULL DEFAULT ''")
            }
            createIndexes(db)
            runCatching {
                db.execSQL(SQL_CREATE_MONTHLY_ROLLUPS)
            }
        }
    }

    private fun createIndexes(db: SQLiteDatabase) {
        runCatching {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_play_events_timestamp ON $TABLE_PLAY_EVENTS(timestamp)")
        }
        runCatching {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_play_events_video_id ON $TABLE_PLAY_EVENTS(video_id)")
        }
        runCatching {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_play_events_session_id ON $TABLE_PLAY_EVENTS(session_id)")
        }
    }

    companion object {
        const val DATABASE_NAME = "tsuki_history.db"
        const val DATABASE_VERSION = 4
        const val TABLE_HISTORY = "watch_history"
        const val TABLE_PLAY_EVENTS = "play_events"
        const val TABLE_MONTHLY_ROLLUPS = "monthly_rollups"
        private val SQL_CREATE_PLAY_EVENTS = """
            CREATE TABLE IF NOT EXISTS play_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_id TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artwork_url TEXT,
                timestamp INTEGER NOT NULL,
                play_time_ms INTEGER NOT NULL DEFAULT 0,
                session_id TEXT,
                album TEXT NOT NULL DEFAULT ''
            )
        """.trimIndent()
        private val SQL_CREATE_MONTHLY_ROLLUPS = """
            CREATE TABLE IF NOT EXISTS monthly_rollups (
                month_start_ms INTEGER PRIMARY KEY,
                total_time_ms INTEGER NOT NULL DEFAULT 0,
                total_plays INTEGER NOT NULL DEFAULT 0,
                unique_songs INTEGER NOT NULL DEFAULT 0,
                unique_artists INTEGER NOT NULL DEFAULT 0,
                top_songs_json TEXT NOT NULL DEFAULT '[]',
                top_artists_json TEXT NOT NULL DEFAULT '[]',
                updated_at_ms INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent()
    }
}

class WatchHistoryManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    internal val dbHelper = WatchHistoryDbHelper(appContext)
    private val _historyVersion = MutableStateFlow(System.currentTimeMillis())
    val historyVersion: StateFlow<Long> = _historyVersion.asStateFlow()
    private val snapshotCache = ConcurrentHashMap<StatsPeriod, Pair<Long, StatsSnapshot>>()

    @Volatile
    var privateMode: Boolean = false
        private set

    private val privacyScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

    init {
        val prefs = PlayerPreferences(context.applicationContext)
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
            val db = dbHelper.readableDatabase
            val eventsQuery = """
                SELECT pe.video_id, pe.title, pe.artist, pe.artwork_url, SUM(pe.play_time_ms) as total_time
                FROM ${WatchHistoryDbHelper.TABLE_PLAY_EVENTS} pe
                LEFT JOIN ${WatchHistoryDbHelper.TABLE_HISTORY} h ON pe.video_id = h.video_id
                WHERE pe.timestamp >= ? AND (h.is_video IS NULL OR h.is_video = 0)
                GROUP BY pe.video_id
                HAVING total_time >= 120000
                ORDER BY total_time DESC
                LIMIT ?
            """.trimIndent()
            db.rawQuery(eventsQuery, arrayOf(windowStart.toString(), limit.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    val videoId = cursor.getString(0) ?: continue
                    list.add(
                        MediaTrack(
                            id = videoId,
                            title = cursor.getString(1) ?: "",
                            artist = cursor.getString(2) ?: "",
                            artworkUrl = cursor.getString(3),
                            isLocal = false,
                            mediaType = MediaType.STREAM_AUDIO,
                            videoId = videoId,
                            isVideoItem = false
                        )
                    )
                }
            }
            db.query(
                WatchHistoryDbHelper.TABLE_HISTORY,
                arrayOf("video_id", "title", "artist", "artwork_url"),
                "is_video = 0 AND (play_count >= 2 OR watch_duration >= 120000)",
                null,
                null,
                null,
                "play_count DESC, watch_duration DESC",
                limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val videoId = cursor.getString(0) ?: continue
                    list.add(
                        MediaTrack(
                            id = videoId,
                            title = cursor.getString(1) ?: "",
                            artist = cursor.getString(2) ?: "",
                            artworkUrl = cursor.getString(3),
                            isLocal = false,
                            mediaType = MediaType.STREAM_AUDIO,
                            videoId = videoId,
                            isVideoItem = false
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        list.distinctBy { it.videoId ?: it.id }.take(limit)
    }

    suspend fun getAllHistory(): List<WatchHistoryEntry> = getRecentHistory(Int.MAX_VALUE)

    suspend fun insertEntry(entry: WatchHistoryEntry) = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val exists = db.query(
                    WatchHistoryDbHelper.TABLE_HISTORY,
                    arrayOf("video_id"),
                    "video_id = ?",
                    arrayOf(entry.videoId),
                    null, null, null
                ).use { it.moveToFirst() }
                if (exists) {
                    db.execSQL(
                        "UPDATE ${WatchHistoryDbHelper.TABLE_HISTORY} SET play_count = MAX(play_count, ?), " +
                            "last_played = MAX(last_played, ?), watch_duration = MAX(watch_duration, ?) WHERE video_id = ?",
                        arrayOf<Any>(entry.playCount, entry.lastPlayedTimestamp, entry.watchDurationMs, entry.videoId)
                    )
                } else {
                    val values = ContentValues().apply {
                        put("video_id", entry.videoId)
                        put("title", entry.title)
                        put("artist", entry.artist)
                        put("artwork_url", entry.artworkUrl)
                        put("is_video", if (entry.isVideoItem) 1 else 0)
                        put("play_count", entry.playCount)
                        put("last_played", entry.lastPlayedTimestamp)
                        put("watch_duration", entry.watchDurationMs)
                    }
                    db.insert(WatchHistoryDbHelper.TABLE_HISTORY, null, values)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun recordPlayback(track: MediaTrack, watchDurationMs: Long = 0L) = withContext(Dispatchers.IO) {
        if (privateMode) return@withContext
        try {
            val db = dbHelper.writableDatabase
            val videoId = track.videoId ?: track.id
            val now = System.currentTimeMillis()

            db.beginTransaction()
            try {
                var playCount = 1
                var existingDuration = 0L
                db.query(
                    WatchHistoryDbHelper.TABLE_HISTORY,
                    arrayOf("play_count", "watch_duration"),
                    "video_id = ?",
                    arrayOf(videoId),
                    null, null, null
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        playCount = cursor.getInt(0) + 1
                        existingDuration = cursor.getLong(1)
                    }
                }

                val values = ContentValues().apply {
                    put("video_id", videoId)
                    put("title", track.title)
                    put("artist", track.artist)
                    put("artwork_url", track.artworkUrl)
                    put("is_video", if (track.isVideoItem) 1 else 0)
                    put("play_count", playCount)
                    put("last_played", now)
                    put("watch_duration", existingDuration + watchDurationMs)
                }

                db.insertWithOnConflict(
                    WatchHistoryDbHelper.TABLE_HISTORY,
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _historyVersion.value = now
            try {
                if (watchDurationMs > 0 && !privateMode) {
                    com.example.tsuki.data.scrobble.ScrobbleCoordinator.getInstance(appContext)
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
        val list = mutableListOf<WatchHistoryEntry>()
        try {
            val db = dbHelper.readableDatabase
            db.query(
                WatchHistoryDbHelper.TABLE_HISTORY,
                null, null, null, null, null,
                "last_played DESC",
                limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(
                        WatchHistoryEntry(
                            videoId = cursor.getString(cursor.getColumnIndexOrThrow("video_id")),
                            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            artist = cursor.getString(cursor.getColumnIndexOrThrow("artist")),
                            artworkUrl = cursor.getString(cursor.getColumnIndexOrThrow("artwork_url")),
                            isVideoItem = cursor.getInt(cursor.getColumnIndexOrThrow("is_video")) == 1,
                            playCount = cursor.getInt(cursor.getColumnIndexOrThrow("play_count")),
                            lastPlayedTimestamp = cursor.getLong(cursor.getColumnIndexOrThrow("last_played")),
                            watchDurationMs = cursor.getLong(cursor.getColumnIndexOrThrow("watch_duration"))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list
    }

    suspend fun getMostPlayedTracks(limit: Int = 15, days: Int = 14): List<MediaTrack> = withContext(Dispatchers.IO) {
        val list = mutableListOf<WatchHistoryEntry>()
        try {
            val db = dbHelper.readableDatabase
            val cutoff = System.currentTimeMillis() - days * 24L * 3600L * 1000L
            db.query(
                WatchHistoryDbHelper.TABLE_HISTORY,
                null,
                "last_played > ?",
                arrayOf(cutoff.toString()),
                null, null,
                "play_count DESC, last_played DESC",
                limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(
                        WatchHistoryEntry(
                            videoId = cursor.getString(cursor.getColumnIndexOrThrow("video_id")),
                            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            artist = cursor.getString(cursor.getColumnIndexOrThrow("artist")),
                            artworkUrl = cursor.getString(cursor.getColumnIndexOrThrow("artwork_url")),
                            isVideoItem = cursor.getInt(cursor.getColumnIndexOrThrow("is_video")) == 1,
                            playCount = cursor.getInt(cursor.getColumnIndexOrThrow("play_count")),
                            lastPlayedTimestamp = cursor.getLong(cursor.getColumnIndexOrThrow("last_played")),
                            watchDurationMs = cursor.getLong(cursor.getColumnIndexOrThrow("watch_duration"))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list.map { entry ->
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

    suspend fun getForgottenFavorites(limit: Int = 20): List<MediaTrack> = withContext(Dispatchers.IO) {
        val list = mutableListOf<WatchHistoryEntry>()
        try {
            val db = dbHelper.readableDatabase
            val cutoff = System.currentTimeMillis() - 14L * 24L * 3600L * 1000L
            db.query(
                WatchHistoryDbHelper.TABLE_HISTORY,
                null,
                "last_played < ? AND play_count >= 2",
                arrayOf(cutoff.toString()),
                null, null,
                "play_count DESC",
                (limit * 3).toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(
                        WatchHistoryEntry(
                            videoId = cursor.getString(cursor.getColumnIndexOrThrow("video_id")),
                            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            artist = cursor.getString(cursor.getColumnIndexOrThrow("artist")),
                            artworkUrl = cursor.getString(cursor.getColumnIndexOrThrow("artwork_url")),
                            isVideoItem = cursor.getInt(cursor.getColumnIndexOrThrow("is_video")) == 1,
                            playCount = cursor.getInt(cursor.getColumnIndexOrThrow("play_count")),
                            lastPlayedTimestamp = cursor.getLong(cursor.getColumnIndexOrThrow("last_played")),
                            watchDurationMs = cursor.getLong(cursor.getColumnIndexOrThrow("watch_duration"))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list.shuffled().take(limit).map { entry ->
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

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.delete(WatchHistoryDbHelper.TABLE_HISTORY, null, null)
                db.delete(WatchHistoryDbHelper.TABLE_PLAY_EVENTS, null, null)
                MonthlyRollupStore.clearRollups(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            snapshotCache.clear()
            checkpointAndVacuum()
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun clearStats() = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.delete(WatchHistoryDbHelper.TABLE_PLAY_EVENTS, null, null)
                MonthlyRollupStore.clearRollups(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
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
            val db = dbHelper.writableDatabase
            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(artist, album).ifBlank { artist.trim() }
            val values = ContentValues().apply {
                put("video_id", videoId)
                put("title", title)
                put("artist", cleanArtist)
                put("artwork_url", artworkUrl)
                put("timestamp", timestamp)
                put("play_time_ms", playTimeMs)
                put("session_id", sessionId)
                put("album", album.trim())
            }
            db.insert(WatchHistoryDbHelper.TABLE_PLAY_EVENTS, null, values)
            if (playEventInsertCount.incrementAndGet() % 50 == 0) {
                runCatching {
                    MonthlyRollupStore.backfillClosedMonths(db, System.currentTimeMillis())
                }
                try {
                    db.delete(
                        WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                        "id NOT IN (SELECT id FROM play_events WHERE id IS NOT NULL ORDER BY id DESC LIMIT 20000)",
                        null
                    )
                } catch (_: Exception) {}
            }
            snapshotCache.clear()
            _historyVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getAllPlayEvents(limit: Int = 5000): List<com.example.tsuki.data.backup.BackupPlayEvent> = withContext(Dispatchers.IO) {
        val result = mutableListOf<com.example.tsuki.data.backup.BackupPlayEvent>()
        try {
            val db = dbHelper.readableDatabase
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("video_id", "title", "artist", "artwork_url", "timestamp", "play_time_ms"),
                null,
                null,
                null,
                null,
                "timestamp DESC",
                limit.coerceAtLeast(1).toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val vid = cursor.getString(0).orEmpty()
                    val playMs = cursor.getLong(5)
                    if (vid.isBlank() || playMs <= 0L) continue
                    result.add(
                        com.example.tsuki.data.backup.BackupPlayEvent(
                            videoId = vid,
                            title = cursor.getString(1).orEmpty().ifBlank { vid },
                            artist = cursor.getString(2).orEmpty(),
                            artworkUrl = cursor.getString(3)?.takeIf { it.isNotBlank() },
                            timestamp = cursor.getLong(4),
                            playTimeMs = playMs
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        result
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
            val db = dbHelper.writableDatabase
            val exists = db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("id"),
                "video_id = ? AND timestamp = ? AND play_time_ms = ?",
                arrayOf(videoId, timestamp.toString(), playTimeMs.toString()),
                null,
                null,
                null,
                "1"
            ).use { it.moveToFirst() }
            if (exists) return@withContext false
            val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(artist).ifBlank { artist.trim() }
            val values = ContentValues().apply {
                put("video_id", videoId)
                put("title", title)
                put("artist", cleanArtist)
                put("artwork_url", artworkUrl)
                put("timestamp", timestamp)
                put("play_time_ms", playTimeMs)
            }
            db.insert(WatchHistoryDbHelper.TABLE_PLAY_EVENTS, null, values)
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
            val db = dbHelper.readableDatabase
            val chunksByVideo = HashMap<String, MutableList<PlayChunk>>()
            val artists = HashSet<String>()
            var totalMs = 0L
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("video_id", "artist", "timestamp", "play_time_ms", "session_id"),
                "timestamp >= ?",
                arrayOf(fromTimestamp.toString()),
                null, null, null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val videoId = cursor.getString(0) ?: ""
                    val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(cursor.getString(1))
                    if (cleanArtist.isNotBlank()) {
                        artists.add(ArtistNameNormalizer.canonicalKey(cleanArtist))
                    }
                    val ts = cursor.getLong(2)
                    val ms = cursor.getLong(3)
                    val sessionId = cursor.getString(4)
                    totalMs += ms
                    chunksByVideo.getOrPut(videoId) { mutableListOf() }.add(PlayChunk(ts, ms, sessionId))
                }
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
            val db = dbHelper.readableDatabase
            val agg = HashMap<String, WeekAgg>()
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("video_id", "title", "artist", "artwork_url", "timestamp", "play_time_ms", "session_id"),
                "timestamp >= ?",
                arrayOf(fromTimestamp.toString()),
                null, null, null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val videoId = cursor.getString(0) ?: ""
                    val ts = cursor.getLong(4)
                    val ms = cursor.getLong(5)
                    val sessionId = cursor.getString(6)
                    val rawArtist = cursor.getString(2) ?: ""
                    val displayArtist = ArtistNameNormalizer.extractPrimaryArtist(rawArtist).ifBlank { rawArtist }
                    val entry = agg.getOrPut(videoId) { WeekAgg(cursor.getString(1) ?: "", displayArtist, cursor.getString(3)) }
                    entry.ms += ms
                    entry.chunks.add(PlayChunk(ts, ms, sessionId))
                }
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
            val db = dbHelper.readableDatabase
            val artistVideos = HashMap<String, HashMap<String, MutableList<PlayChunk>>>()
            val artistDisplay = HashMap<String, String>()
            val artistArtwork = HashMap<String, String?>()
            val artistMs = HashMap<String, Long>()
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("video_id", "artist", "artwork_url", "timestamp", "play_time_ms", "session_id"),
                "timestamp >= ?",
                arrayOf(fromTimestamp.toString()),
                null, null, null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val videoId = cursor.getString(0) ?: ""
                    val cleanArtist = ArtistNameNormalizer.extractPrimaryArtist(cursor.getString(1))
                    if (cleanArtist.isBlank()) continue
                    val key = ArtistNameNormalizer.canonicalKey(cleanArtist)
                    val artwork = cursor.getString(2)
                    val ts = cursor.getLong(3)
                    val ms = cursor.getLong(4)
                    val sessionId = cursor.getString(5)
                    artistDisplay.putIfAbsent(key, cleanArtist)
                    if (artistArtwork[key].isNullOrBlank() && !artwork.isNullOrBlank()) {
                        artistArtwork[key] = artwork
                    }
                    artistMs[key] = (artistMs[key] ?: 0L) + ms
                    artistVideos
                        .getOrPut(key) { HashMap() }
                        .getOrPut(videoId) { mutableListOf() }
                        .add(PlayChunk(ts, ms, sessionId))
                }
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
            val db = dbHelper.readableDatabase
            db.rawQuery(
                """
                SELECT CAST(strftime('%H', datetime(timestamp/1000,'unixepoch','localtime')) AS INTEGER), SUM(play_time_ms)
                FROM play_events WHERE timestamp >= ? GROUP BY 1
                """.trimIndent(),
                arrayOf(fromTimestamp.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val hour = cursor.getInt(0).coerceIn(0, 23)
                    buckets[hour] = cursor.getLong(1)
                }
            }
        } catch (_: Exception) {}
        buckets
    }

    suspend fun getWeekdayDistribution(fromTimestamp: Long): List<Long> = withContext(Dispatchers.IO) {
        val buckets = MutableList(7) { 0L }
        try {
            val db = dbHelper.readableDatabase
            db.rawQuery(
                """
                SELECT CAST(strftime('%w', datetime(timestamp/1000,'unixepoch','localtime')) AS INTEGER), SUM(play_time_ms)
                FROM play_events WHERE timestamp >= ? GROUP BY 1
                """.trimIndent(),
                arrayOf(fromTimestamp.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val day = cursor.getInt(0).coerceIn(0, 6)
                    buckets[day] = cursor.getLong(1)
                }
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
            MonthlyRollupStore.backfillClosedMonths(dbHelper.writableDatabase, nowMs)
        }

        val earliestMs = queryEarliestEventMs()
        val (periodStart, periodEnd) = StatsAggregator.periodBounds(period, nowMs, earliestMs)
        val prevBounds = StatsAggregator.previousPeriodBounds(period, periodStart, periodEnd)
        val activityFromMs = nowMs - 365L * 24L * 3600L * 1000L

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
                    StatsPeriod.ALL_TIME -> MonthlyRollupStore.getAllRollups(dbHelper.readableDatabase)
                    StatsPeriod.THIS_YEAR -> MonthlyRollupStore.getRollupsInRange(
                        dbHelper.readableDatabase,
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
            val discoveries = StatsAggregator.computeDiscoveries(periodEvents, priorArtists, limit = 10)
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
            val effectiveStart = if (period == StatsPeriod.ALL_TIME) {
                listOfNotNull(
                    earliestMs,
                    rollups.minOfOrNull { it.monthStartMs }
                ).minOrNull() ?: periodStart
            } else {
                periodStart
            }
            val dailyAvg = StatsAggregator.dailyAverageMs(
                totalTimeMs = aggregated.totals.totalTimeListenedMs,
                startMs = effectiveStart,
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
            MonthlyRollupStore.backfillClosedMonths(dbHelper.writableDatabase, nowMs)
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
                    MonthlyRollupStore.getRollupsInRange(dbHelper.readableDatabase, startMs, endMs)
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
            MonthlyRollupStore.backfillClosedMonths(dbHelper.writableDatabase, nowMs)
        }
        val (startMs, endMs) = StatsAggregator.yearBounds(year)
        val (prevStart, prevEnd) = StatsAggregator.yearBounds(year - 1)
        val isInProgress = nowMs < endMs
        val effectiveEnd = if (isInProgress) nowMs else endMs
        coroutineScope {
            val eventsDef = async { queryRawEvents(startMs, effectiveEnd) }
            val rollupsDef = async {
                MonthlyRollupStore.getRollupsInRange(dbHelper.readableDatabase, startMs, effectiveEnd)
            }
            val prevRollupsDef = async {
                MonthlyRollupStore.getRollupsInRange(dbHelper.readableDatabase, prevStart, prevEnd)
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

    private fun queryRawEvents(fromMs: Long, toMs: Long?): List<RawPlayEvent> {
        val list = mutableListOf<RawPlayEvent>()
        try {
            val db = dbHelper.readableDatabase
            val selection = if (toMs != null) "timestamp >= ? AND timestamp < ?" else "timestamp >= ?"
            val args = if (toMs != null) arrayOf(fromMs.toString(), toMs.toString()) else arrayOf(fromMs.toString())
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("video_id", "title", "artist", "album", "artwork_url", "timestamp", "play_time_ms", "session_id"),
                selection,
                args,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val ms = cursor.getLong(6)
                    if (ms <= 0L) continue
                    list.add(
                        RawPlayEvent(
                            videoId = cursor.getString(0).orEmpty(),
                            title = cursor.getString(1).orEmpty(),
                            artist = cursor.getString(2).orEmpty(),
                            album = cursor.getString(3).orEmpty(),
                            artworkUrl = cursor.getString(4),
                            timestampMs = cursor.getLong(5),
                            playTimeMs = ms,
                            sessionId = cursor.getString(7)
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun queryPriorArtistKeys(beforeMs: Long): Set<String> {
        val keys = HashSet<String>()
        try {
            val db = dbHelper.readableDatabase
            db.rawQuery(
                "SELECT DISTINCT artist, album FROM ${WatchHistoryDbHelper.TABLE_PLAY_EVENTS} WHERE timestamp < ?",
                arrayOf(beforeMs.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val clean = ArtistNameNormalizer.extractPrimaryArtist(cursor.getString(0), cursor.getString(1))
                    if (clean.isNotBlank()) {
                        keys.add(ArtistNameNormalizer.canonicalKey(clean))
                    }
                }
            }
            val priorRollups = MonthlyRollupStore.getRollupsInRange(db, 0L, beforeMs)
            for (rollup in priorRollups) {
                for (artist in rollup.topArtists) {
                    val key = artist.id.ifBlank { ArtistNameNormalizer.canonicalKey(artist.title) }
                    if (key.isNotBlank()) keys.add(key)
                }
            }
        } catch (_: Exception) {}
        return keys
    }

    private fun queryEarliestEventMs(): Long? {
        return try {
            val db = dbHelper.readableDatabase
            db.rawQuery("SELECT MIN(timestamp) FROM ${WatchHistoryDbHelper.TABLE_PLAY_EVENTS}", null).use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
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
            val db = dbHelper.readableDatabase
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("timestamp", "play_time_ms", "title", "artist", "artwork_url", "video_id", "session_id"),
                "timestamp >= ?",
                arrayOf(fromTs.toString()),
                null, null, null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val ts = cursor.getLong(0)
                    val ms = cursor.getLong(1)
                    val title = cursor.getString(2) ?: ""
                    val rawArtist = cursor.getString(3) ?: ""
                    val artist = ArtistNameNormalizer.extractPrimaryArtist(rawArtist).ifBlank { rawArtist }
                    val artwork = cursor.getString(4)
                    val videoId = cursor.getString(5) ?: ""
                    val sessionId = cursor.getString(6)
                    val ws = startOfWeekLocal(ts)
                    videoAgg.getOrPut(ws) { HashMap() }.getOrPut(videoId) { WeekAgg(title, artist, artwork) }.let {
                        it.ms += ms
                        it.chunks.add(PlayChunk(ts, ms, sessionId))
                    }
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
            val db = dbHelper.readableDatabase
            db.query(
                WatchHistoryDbHelper.TABLE_PLAY_EVENTS,
                arrayOf("timestamp", "play_time_ms", "title", "artist", "artwork_url", "video_id", "session_id"),
                "timestamp >= ?",
                arrayOf(monthStart.toString()),
                null, null, null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val ts = cursor.getLong(0)
                    val ms = cursor.getLong(1)
                    val title = cursor.getString(2) ?: ""
                    val rawArtist = cursor.getString(3) ?: ""
                    val artist = ArtistNameNormalizer.extractPrimaryArtist(rawArtist).ifBlank { rawArtist }
                    val artwork = cursor.getString(4)
                    val videoId = cursor.getString(5) ?: ""
                    val sessionId = cursor.getString(6)
                    videoAgg.getOrPut(videoId) { WeekAgg(title, artist, artwork) }.let {
                        it.ms += ms
                        it.chunks.add(PlayChunk(ts, ms, sessionId))
                    }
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

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        runCatching {
            val db = dbHelper.writableDatabase
            db.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
            db.execSQL("VACUUM")
        }
    }

    companion object {
        @Volatile
        private var instance: WatchHistoryManager? = null
        private val playEventInsertCount = java.util.concurrent.atomic.AtomicInteger(0)

        fun weekStartWeeksAgo(
            currentWeekStartMs: Long,
            weeksAgo: Int,
            timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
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

        fun getInstance(context: Context): WatchHistoryManager {
            return instance ?: synchronized(this) {
                instance ?: WatchHistoryManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
