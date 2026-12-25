package com.example.tsuki.domain.repository

import com.example.tsuki.domain.model.MediaTrack

interface PlaybackQueueRepository {
    suspend fun saveQueue(tracks: List<MediaTrack>, currentIndex: Int, positionMs: Long)
    suspend fun loadQueue(): Pair<List<MediaTrack>, Int>?
    suspend fun clearQueue()
}
