package com.example.tsuki.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.tsuki.core.data.db.dao.DownloadDao
import com.example.tsuki.core.data.db.dao.FavoriteDao
import com.example.tsuki.core.data.db.dao.LocalPlaylistDao
import com.example.tsuki.core.data.db.dao.LyricsDao
import com.example.tsuki.core.data.db.dao.RecognitionHistoryDao
import com.example.tsuki.core.data.db.dao.TrackTagDao
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.db.entities.DownloadedTrackEntity
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistSongEntity
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.LyricsSyncOffsetEntity
import com.example.tsuki.core.data.db.entities.MonthlyRollupEntity
import com.example.tsuki.core.data.db.entities.PlayEventEntity
import com.example.tsuki.core.data.db.entities.RecognitionHistoryEntity
import com.example.tsuki.core.data.db.entities.TrackTagEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity

@Database(
    entities = [
        FavoriteEntity::class,
        LocalPlaylistEntity::class,
        LocalPlaylistSongEntity::class,
        TrackTagEntity::class,
        LyricsEntity::class,
        LyricsSyncOffsetEntity::class,
        RecognitionHistoryEntity::class,
        DownloadedTrackEntity::class,
        WatchHistoryEntity::class,
        PlayEventEntity::class,
        MonthlyRollupEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class TsukiDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun localPlaylistDao(): LocalPlaylistDao
    abstract fun trackTagDao(): TrackTagDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun recognitionHistoryDao(): RecognitionHistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun watchHistoryDao(): WatchHistoryDao

    fun checkpointAndVacuum() {
        runCatching {
            val db = openHelper.writableDatabase
            db.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            db.execSQL("VACUUM")
        }
    }

    companion object {
        const val DATABASE_NAME = "tsuki.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS pending_scrobbles")
            }
        }
    }
}
