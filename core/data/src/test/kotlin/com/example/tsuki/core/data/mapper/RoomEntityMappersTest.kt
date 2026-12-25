package com.example.tsuki.core.data.mapper

import com.example.tsuki.core.data.db.dao.AudioEventAggregateRow
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toAudioMediaTrack
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toFavoriteEntity
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toLyricsResult
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toMediaTrack
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomEntityMappersTest {

    @Test
    fun favoriteEntityRoundTripsAudioAndVideoMediaTracks() {
        val audioTrack = MediaTrack(
            id = "track-1",
            videoId = "yt-12345678",
            title = "Night Drive",
            artist = "Synth",
            artworkUrl = "https://img/a.jpg",
            isVideoItem = false
        )
        val audioEntity = audioTrack.toFavoriteEntity(addedTimestamp = 5000L)
        assertEquals("yt-12345678", audioEntity.videoId)
        assertEquals(0, audioEntity.isVideo)
        assertEquals(5000L, audioEntity.addedTimestamp)

        val mappedAudio = audioEntity.toMediaTrack()
        assertEquals("yt-12345678", mappedAudio.id)
        assertEquals(MediaType.STREAM_AUDIO, mappedAudio.mediaType)
        assertFalse(mappedAudio.isVideoItem)

        val videoEntity = FavoriteEntity(
            videoId = "vid-99",
            title = "Live Set",
            artist = "DJ",
            artworkUrl = null,
            isVideo = 1,
            addedTimestamp = 6000L
        )
        val mappedVideo = videoEntity.toMediaTrack()
        assertEquals(MediaType.STREAM_VIDEO, mappedVideo.mediaType)
        assertTrue(mappedVideo.isVideoItem)
    }

    @Test
    fun watchHistoryAndAudioAggregateMapToMediaTrack() {
        val history = WatchHistoryEntity(
            videoId = "h1",
            title = "Track",
            artist = "Singer",
            artworkUrl = "https://img/h.jpg",
            isVideo = 1,
            playCount = 3,
            lastPlayed = 1000L,
            watchDuration = 5000L
        )
        val mappedHistory = history.toMediaTrack()
        assertEquals("h1", mappedHistory.videoId)
        assertEquals(MediaType.STREAM_VIDEO, mappedHistory.mediaType)
        assertTrue(mappedHistory.isVideoItem)

        val agg = AudioEventAggregateRow("a1", "Audio", "Band", null, 240000L).toAudioMediaTrack()
        assertEquals("a1", agg.id)
        assertEquals(MediaType.STREAM_AUDIO, agg.mediaType)
        assertFalse(agg.isVideoItem)
    }

    @Test
    fun lyricsEntityDefaultsBlankSourceToRemote() {
        val entity = LyricsEntity("v1", "T", "A", "[00:00.00]Line", "   ", 10L)
        val result = entity.toLyricsResult()
        assertEquals("REMOTE", result.providerName)
        assertEquals("[00:00.00]Line", result.lyrics)
    }
}
