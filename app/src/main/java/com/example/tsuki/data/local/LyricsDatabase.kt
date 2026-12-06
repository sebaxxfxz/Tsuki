package com.example.tsuki.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LyricsDatabase private constructor(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE lyrics (
                video_id TEXT PRIMARY KEY,
                track_title TEXT NOT NULL,
                artist TEXT NOT NULL,
                lyrics_raw TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'REMOTE',
                cached_timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS lyrics_sync_offset (
                video_id TEXT PRIMARY KEY,
                offset_ms INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS lyrics_translations")
        if (oldVersion < 4) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS lyrics_sync_offset (
                    video_id TEXT PRIMARY KEY,
                    offset_ms INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS lyrics_translations")
    }

    data class CachedLyrics(val raw: String, val source: String)

    data class StoredLyricsRecord(
        val videoId: String,
        val title: String,
        val artist: String,
        val lyricsRaw: String,
        val source: String,
        val offsetMs: Int
    )

    fun getAllCachedLyrics(): List<StoredLyricsRecord> {
        val db = readableDatabase
        val result = mutableListOf<StoredLyricsRecord>()
        val sql = "SELECT l.video_id, l.track_title, l.artist, l.lyrics_raw, l.source, COALESCE(o.offset_ms, 0) " +
            "FROM lyrics l LEFT JOIN lyrics_sync_offset o ON l.video_id = o.video_id " +
            "ORDER BY l.cached_timestamp DESC"
        db.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                val vid = cursor.getString(0).orEmpty()
                val raw = cursor.getString(3).orEmpty()
                if (vid.isBlank() || raw.isBlank() || raw == "LYRICS_NOT_FOUND") continue
                result.add(
                    StoredLyricsRecord(
                        videoId = vid,
                        title = cursor.getString(1).orEmpty(),
                        artist = cursor.getString(2).orEmpty(),
                        lyricsRaw = raw,
                        source = cursor.getString(4).orEmpty().ifBlank { "REMOTE" },
                        offsetMs = cursor.getLong(5).toInt()
                    )
                )
            }
        }
        return result
    }

    fun getCachedLyrics(videoId: String): CachedLyrics? {
        val db = readableDatabase
        return db.query(
            "lyrics",
            arrayOf("lyrics_raw", "source"),
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) CachedLyrics(cursor.getString(0), cursor.getString(1)) else null
        }
    }

    fun getLyrics(videoId: String): String? = getCachedLyrics(videoId)?.raw

    fun saveLyrics(videoId: String, title: String, artist: String, raw: String, source: String) {
        if (videoId.isBlank() || raw.isBlank() || raw == "LYRICS_NOT_FOUND") return
        val db = writableDatabase
        val values = ContentValues().apply {
            put("video_id", videoId)
            put("track_title", title)
            put("artist", artist)
            put("lyrics_raw", raw)
            put("source", source)
            put("cached_timestamp", System.currentTimeMillis())
        }
        db.insertWithOnConflict("lyrics", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        runCatching {
            db.delete(
                "lyrics",
                "video_id NOT IN (SELECT video_id FROM lyrics ORDER BY cached_timestamp DESC LIMIT 1500)",
                null
            )
        }
    }

    fun getSyncOffset(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        val db = readableDatabase
        return db.query(
            "lyrics_sync_offset",
            arrayOf("offset_ms"),
            "video_id = ?",
            arrayOf(videoId),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    fun saveSyncOffset(videoId: String, offsetMs: Long) {
        if (videoId.isBlank()) return
        val db = writableDatabase
        val values = ContentValues().apply {
            put("video_id", videoId)
            put("offset_ms", offsetMs.coerceIn(-5000L, 5000L))
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("lyrics_sync_offset", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteSyncOffset(videoId: String) {
        if (videoId.isBlank()) return
        val db = writableDatabase
        db.delete("lyrics_sync_offset", "video_id = ?", arrayOf(videoId))
    }

    companion object {
        private const val DATABASE_NAME = "lyrics.db"
        private const val DATABASE_VERSION = 4

        @Volatile
        private var instance: LyricsDatabase? = null

        fun getInstance(context: Context): LyricsDatabase {
            return instance ?: synchronized(this) {
                instance ?: LyricsDatabase(context.applicationContext).also { instance = it }
            }
        }
    }
}
