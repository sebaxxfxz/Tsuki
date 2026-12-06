package com.example.tsuki.search

import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.network.YouTubeExtractor

@Immutable
sealed interface VideoSearchItem {
    val stableKey: String

    @Immutable
    data class Video(val track: MediaTrack) : VideoSearchItem {
        override val stableKey: String
            get() = "v:${track.videoId ?: track.id}"
    }

    @Immutable
    data class Channel(val channel: YouTubeExtractor.ChannelResult) : VideoSearchItem {
        override val stableKey: String
            get() = "c:${channel.channelId}"
    }

    @Immutable
    data class Playlist(val playlist: TSukiPlaylist) : VideoSearchItem {
        override val stableKey: String
            get() = "p:${playlist.id}"
    }
}

@Immutable
data class VideoSearchPage(
    val items: List<VideoSearchItem>,
    val continuation: String?,
    val didYouMean: String? = null,
    val isNewPipeFallback: Boolean = false
)

enum class VideoSearchType {
    ALL,
    VIDEOS,
    CHANNELS,
    PLAYLISTS
}

enum class VideoDateFilter {
    TODAY,
    THIS_WEEK,
    THIS_MONTH,
    THIS_YEAR
}

enum class VideoDurationFilter {
    SHORT,
    MEDIUM,
    LONG
}

enum class VideoOrder {
    RELEVANCE,
    UPLOAD_DATE,
    VIEW_COUNT,
    RATING
}

@Immutable
data class VideoSearchFilters(
    val type: VideoSearchType = VideoSearchType.ALL,
    val date: VideoDateFilter? = null,
    val duration: VideoDurationFilter? = null,
    val order: VideoOrder = VideoOrder.RELEVANCE
) {
    val hasSecondaryFilters: Boolean
        get() = date != null || duration != null || order != VideoOrder.RELEVANCE

    val activeSecondaryFilterCount: Int
        get() = (if (date != null) 1 else 0) +
            (if (duration != null) 1 else 0) +
            (if (order != VideoOrder.RELEVANCE) 1 else 0)
}

@Immutable
data class MusicSearchPage(
    val filter: MusicSearchFilter,
    val songs: List<MediaTrack> = emptyList(),
    val albums: List<MusicAlbumItem> = emptyList(),
    val artists: List<MusicArtistItem> = emptyList(),
    val playlists: List<MusicPlaylistItem> = emptyList(),
    val continuation: String? = null,
    val isFallback: Boolean = false
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

@Immutable
data class SearchSuggestion(
    val text: String,
    val isFromHistory: Boolean = false
)
