package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.LyricsSyncOffsetEntity

class LyricsDatabase(db: TsukiDatabase) {

    private val dao = db.lyricsDao()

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
        return dao.getAllStoredBlocking().mapNotNull { row ->
            if (row.videoId.isBlank() || row.lyricsRaw.isBlank() || row.lyricsRaw == "LYRICS_NOT_FOUND") {
                null
            } else {
                StoredLyricsRecord(
                    videoId = row.videoId,
                    title = row.trackTitle,
                    artist = row.artist,
                    lyricsRaw = row.lyricsRaw,
                    source = row.source.ifBlank { "REMOTE" },
                    offsetMs = row.offsetMs.toInt()
                )
            }
        }
    }

    fun getCachedLyrics(videoId: String): CachedLyrics? {
        val entity = dao.getByIdBlocking(videoId) ?: return null
        return CachedLyrics(entity.lyricsRaw, entity.source)
    }

    fun getLyrics(videoId: String): String? = getCachedLyrics(videoId)?.raw

    fun saveLyrics(videoId: String, title: String, artist: String, raw: String, source: String) {
        if (videoId.isBlank() || raw.isBlank() || raw == "LYRICS_NOT_FOUND") return
        dao.upsertBlocking(
            LyricsEntity(
                videoId = videoId,
                trackTitle = title,
                artist = artist,
                lyricsRaw = raw,
                source = source,
                cachedTimestamp = System.currentTimeMillis()
            )
        )
        runCatching { dao.pruneBlocking(1500) }
    }

    fun getSyncOffset(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        return dao.getSyncOffsetBlocking(videoId) ?: 0L
    }

    fun saveSyncOffset(videoId: String, offsetMs: Long) {
        if (videoId.isBlank()) return
        dao.upsertSyncOffsetBlocking(
            LyricsSyncOffsetEntity(
                videoId = videoId,
                offsetMs = offsetMs.coerceIn(-5000L, 5000L),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun deleteSyncOffset(videoId: String) {
        if (videoId.isBlank()) return
        dao.deleteSyncOffsetBlocking(videoId)
    }

}
