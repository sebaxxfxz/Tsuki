package com.example.tsuki.core.data.mapper

import com.example.tsuki.core.data.db.dao.AudioEventAggregateRow
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import com.example.tsuki.domain.model.LyricsResult
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType

object RoomEntityMappers {
    fun FavoriteEntity.toMediaTrack(): MediaTrack {
        val video = isVideo == 1
        return MediaTrack(
            id = videoId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            isLocal = false,
            mediaType = if (video) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO,
            videoId = videoId,
            isVideoItem = video
        )
    }

    fun MediaTrack.toFavoriteEntity(addedTimestamp: Long): FavoriteEntity {
        val key = videoId ?: id
        return FavoriteEntity(
            videoId = key,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            isVideo = if (isVideoItem) 1 else 0,
            addedTimestamp = addedTimestamp
        )
    }

    fun WatchHistoryEntity.toMediaTrack(): MediaTrack {
        val video = isVideo == 1
        return MediaTrack(
            id = videoId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            isLocal = false,
            mediaType = if (video) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO,
            videoId = videoId,
            isVideoItem = video
        )
    }

    fun AudioEventAggregateRow.toAudioMediaTrack(): MediaTrack {
        return MediaTrack(
            id = videoId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            isLocal = false,
            mediaType = MediaType.STREAM_AUDIO,
            videoId = videoId,
            isVideoItem = false
        )
    }

    fun LyricsEntity.toLyricsResult(): LyricsResult {
        return LyricsResult(
            providerName = source.ifBlank { "REMOTE" },
            lyrics = lyricsRaw
        )
    }
}
