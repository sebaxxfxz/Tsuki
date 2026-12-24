package com.example.tsuki.core.data.repository

import com.example.tsuki.core.data.db.dao.LyricsDao
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toLyricsResult
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.LyricsResult
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.repository.LyricsRepository

class RoomLyricsRepository(
    private val lyricsDao: LyricsDao,
    private val remoteFetcher: suspend (MediaTrack) -> List<LyricsEntry> = { emptyList() },
    private val clockMs: () -> Long = System::currentTimeMillis
) : LyricsRepository {

    override suspend fun getCachedLyrics(trackId: String): LyricsResult? {
        if (trackId.isBlank()) return null
        val entity = lyricsDao.getById(trackId) ?: return null
        if (entity.lyricsRaw.isBlank() || entity.lyricsRaw == NOT_FOUND_MARKER) return null
        return entity.toLyricsResult()
    }

    override suspend fun saveLyrics(trackId: String, result: LyricsResult) {
        if (trackId.isBlank() || result.lyrics.isBlank() || result.lyrics == NOT_FOUND_MARKER) return
        lyricsDao.upsert(
            LyricsEntity(
                videoId = trackId,
                trackTitle = "",
                artist = "",
                lyricsRaw = result.lyrics,
                source = result.providerName.ifBlank { "REMOTE" },
                cachedTimestamp = clockMs()
            )
        )
        runCatching { lyricsDao.prune(MAX_CACHED_ENTRIES) }
    }

    override suspend fun fetchLyrics(track: MediaTrack): List<LyricsEntry> = remoteFetcher(track)

    companion object {
        private const val NOT_FOUND_MARKER = "LYRICS_NOT_FOUND"
        private const val MAX_CACHED_ENTRIES = 1500
    }
}
