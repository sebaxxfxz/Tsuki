package com.example.tsuki.domain.repository

import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.LyricsResult
import com.example.tsuki.domain.model.MediaTrack

interface LyricsRepository {
    suspend fun getCachedLyrics(trackId: String): LyricsResult?
    suspend fun saveLyrics(trackId: String, result: LyricsResult)
    suspend fun fetchLyrics(track: MediaTrack): List<LyricsEntry>
}
