package com.example.tsuki.data.scrobble

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ScrobbleDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    companion object {
        const val DATABASE_NAME = "tsuki_scrobbles.db"
        const val DATABASE_VERSION = 1
        const val TABLE_PENDING = "pending_scrobbles"

        const val COL_ID = "id"
        const val COL_SERVICE = "service"
        const val COL_TITLE = "title"
        const val COL_ARTIST = "artist"
        const val COL_ALBUM = "album"
        const val COL_DURATION_SEC = "duration_seconds"
        const val COL_TIMESTAMP_SEC = "timestamp_seconds"
        const val COL_RETRY_COUNT = "retry_count"
        const val COL_CREATED_AT_MS = "created_at_ms"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PENDING (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SERVICE TEXT NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_ARTIST TEXT NOT NULL,
                $COL_ALBUM TEXT,
                $COL_DURATION_SEC INTEGER NOT NULL,
                $COL_TIMESTAMP_SEC INTEGER NOT NULL,
                $COL_RETRY_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_CREATED_AT_MS INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun enqueue(service: ScrobbleService, track: ScrobbleTrack): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_SERVICE, service.name)
            put(COL_TITLE, track.title)
            put(COL_ARTIST, track.artist)
            put(COL_ALBUM, track.album)
            put(COL_DURATION_SEC, track.durationSeconds)
            put(COL_TIMESTAMP_SEC, track.timestampSeconds)
            put(COL_RETRY_COUNT, 0)
            put(COL_CREATED_AT_MS, System.currentTimeMillis())
        }
        return db.insert(TABLE_PENDING, null, values)
    }

    fun fetchPending(limit: Int = 50): List<PendingScrobble> {
        val db = readableDatabase
        val list = mutableListOf<PendingScrobble>()
        db.query(
            TABLE_PENDING,
            null,
            null,
            null,
            null,
            null,
            "$COL_ID ASC",
            limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val serviceStr = cursor.getString(cursor.getColumnIndexOrThrow(COL_SERVICE))
                val service = try {
                    ScrobbleService.valueOf(serviceStr)
                } catch (_: Exception) {
                    ScrobbleService.LASTFM
                }
                list.add(
                    PendingScrobble(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
                        service = service,
                        title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
                        artist = cursor.getString(cursor.getColumnIndexOrThrow(COL_ARTIST)),
                        album = cursor.getString(cursor.getColumnIndexOrThrow(COL_ALBUM)),
                        durationSeconds = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DURATION_SEC)),
                        timestampSeconds = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TIMESTAMP_SEC)),
                        retryCount = cursor.getInt(cursor.getColumnIndexOrThrow(COL_RETRY_COUNT)),
                        createdAtMs = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT_MS))
                    )
                )
            }
        }
        return list
    }

    fun delete(id: Long): Boolean {
        val db = writableDatabase
        return db.delete(TABLE_PENDING, "$COL_ID = ?", arrayOf(id.toString())) > 0
    }

    fun incrementRetry(id: Long): Boolean {
        val db = writableDatabase
        val cv = ContentValues().apply {
            db.execSQL("UPDATE $TABLE_PENDING SET $COL_RETRY_COUNT = $COL_RETRY_COUNT + 1 WHERE $COL_ID = ?", arrayOf(id.toString()))
        }
        return true
    }

    fun count(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_PENDING", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun clear(): Unit {
        val db = writableDatabase
        db.delete(TABLE_PENDING, null, null)
    }
}
