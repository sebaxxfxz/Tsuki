package com.example.tsuki.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class DownloadsDbHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DOWNLOADS (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artwork_url TEXT,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                file_path TEXT NOT NULL,
                media_type TEXT NOT NULL,
                is_video INTEGER NOT NULL DEFAULT 0,
                file_size INTEGER NOT NULL DEFAULT 0,
                downloaded_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    companion object {
        const val DATABASE_NAME = "tsuki_downloads.db"
        const val DATABASE_VERSION = 1
        const val TABLE_DOWNLOADS = "downloaded_tracks"
    }
}

class DownloadsDatabase private constructor(context: Context) {

    private val dbHelper = DownloadsDbHelper(context.applicationContext)

    suspend fun saveDownload(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        filePath: String,
        durationMs: Long = 0L,
        isVideo: Boolean = false,
        fileSize: Long = 0L
    ) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("video_id", videoId)
            put("title", title)
            put("artist", artist)
            put("artwork_url", artworkUrl)
            put("duration_ms", durationMs)
            put("file_path", filePath)
            put("media_type", if (isVideo) MediaType.STREAM_VIDEO.name else MediaType.LOCAL_AUDIO.name)
            put("is_video", if (isVideo) 1 else 0)
            put("file_size", fileSize)
            put("downloaded_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            DownloadsDbHelper.TABLE_DOWNLOADS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun saveDownloadIfAbsent(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        filePath: String,
        durationMs: Long = 0L,
        isVideo: Boolean = false,
        fileSize: Long = 0L
    ) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("video_id", videoId)
            put("title", title)
            put("artist", artist)
            put("artwork_url", artworkUrl)
            put("duration_ms", durationMs)
            put("file_path", filePath)
            put("media_type", if (isVideo) MediaType.STREAM_VIDEO.name else MediaType.LOCAL_AUDIO.name)
            put("is_video", if (isVideo) 1 else 0)
            put("file_size", fileSize)
            put("downloaded_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            DownloadsDbHelper.TABLE_DOWNLOADS,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    suspend fun removeDownload(videoId: String, onlyVideo: Boolean? = null) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        when (onlyVideo) {
            true -> db.delete(DownloadsDbHelper.TABLE_DOWNLOADS, "video_id = ? AND is_video = 1", arrayOf(videoId))
            false -> db.delete(DownloadsDbHelper.TABLE_DOWNLOADS, "video_id = ? AND is_video = 0", arrayOf(videoId))
            null -> db.delete(DownloadsDbHelper.TABLE_DOWNLOADS, "video_id = ?", arrayOf(videoId))
        }
    }

    suspend fun getAllDownloadedTracks(): List<MediaTrack> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val tracks = mutableListOf<MediaTrack>()
        val staleVideoIds = mutableListOf<String>()

        db.query(
            DownloadsDbHelper.TABLE_DOWNLOADS,
            null,
            null,
            null,
            null,
            null,
            "downloaded_at DESC"
        ).use { cursor ->
            val vidCol = cursor.getColumnIndexOrThrow("video_id")
            val titleCol = cursor.getColumnIndexOrThrow("title")
            val artistCol = cursor.getColumnIndexOrThrow("artist")
            val artCol = cursor.getColumnIndexOrThrow("artwork_url")
            val durCol = cursor.getColumnIndexOrThrow("duration_ms")
            val pathCol = cursor.getColumnIndexOrThrow("file_path")
            val isVidCol = cursor.getColumnIndexOrThrow("is_video")

            while (cursor.moveToNext()) {
                val filePath = cursor.getString(pathCol)
                val file = File(filePath)
                val videoId = cursor.getString(vidCol)
                if (!file.exists() || file.length() == 0L) {
                    staleVideoIds.add(videoId)
                    continue
                }
                val isVideo = cursor.getInt(isVidCol) == 1
                val fileUri = android.net.Uri.fromFile(file).toString()
                tracks.add(
                    MediaTrack(
                        id = videoId,
                        title = cursor.getString(titleCol),
                        artist = cursor.getString(artistCol),
                        artworkUrl = cursor.getString(artCol) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        durationMs = cursor.getLong(durCol),
                        isLocal = true,
                        streamUrl = fileUri,
                        mediaType = if (isVideo) MediaType.STREAM_VIDEO else MediaType.LOCAL_AUDIO,
                        videoId = videoId,
                        isVideoItem = isVideo
                    )
                )
            }
        }

        if (staleVideoIds.isNotEmpty()) {
            val writable = dbHelper.writableDatabase
            staleVideoIds.forEach { vid ->
                writable.delete(DownloadsDbHelper.TABLE_DOWNLOADS, "video_id = ?", arrayOf(vid))
            }
        }
        tracks
    }

    suspend fun isTrackDownloaded(videoId: String): Boolean = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext false
        val db = dbHelper.readableDatabase
        db.query(
            DownloadsDbHelper.TABLE_DOWNLOADS,
            arrayOf("file_path"),
            "video_id = ?",
            arrayOf(videoId),
            null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val path = cursor.getString(0)
                if (File(path).let { it.exists() && it.length() > 0 }) return@withContext true
            }
            false
        }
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
        private var instance: DownloadsDatabase? = null

        fun getInstance(context: Context): DownloadsDatabase =
            instance ?: synchronized(this) {
                instance ?: DownloadsDatabase(context.applicationContext).also { instance = it }
            }
    }
}
