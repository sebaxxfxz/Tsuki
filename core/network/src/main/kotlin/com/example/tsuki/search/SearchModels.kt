package com.example.tsuki.search

import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.MusicSearchResult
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

@Immutable
data class MusicSearchPage(
    val filter: MusicSearchFilter,
    val songs: List<MediaTrack> = emptyList(),
    val videos: List<MediaTrack> = emptyList(),
    val albums: List<MusicAlbumItem> = emptyList(),
    val artists: List<MusicArtistItem> = emptyList(),
    val playlists: List<MusicPlaylistItem> = emptyList(),
    val featuredPlaylists: List<MusicPlaylistItem> = emptyList(),
    val podcasts: List<MusicPlaylistItem> = emptyList(),
    val topResult: MusicSearchResult? = null,
    val continuation: String? = null,
    val isFallback: Boolean = false,
    val didYouMean: String? = null,
    val isGlobal: Boolean = false
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() &&
            videos.isEmpty() &&
            albums.isEmpty() &&
            artists.isEmpty() &&
            playlists.isEmpty() &&
            featuredPlaylists.isEmpty() &&
            podcasts.isEmpty() &&
            topResult == null
}

enum class SearchSuggestionItemType {
    QUERY,
    SONG,
    ARTIST,
    ALBUM,
    PLAYLIST,
    VIDEO
}

@Immutable
data class SearchSuggestion(
    val text: String,
    val isFromHistory: Boolean = false,
    val itemType: SearchSuggestionItemType = SearchSuggestionItemType.QUERY,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val videoId: String? = null,
    val browseId: String? = null,
    val playlistId: String? = null,
    val isLocalLibrary: Boolean = false
) {
    val isTypedItem: Boolean
        get() = itemType != SearchSuggestionItemType.QUERY
}
