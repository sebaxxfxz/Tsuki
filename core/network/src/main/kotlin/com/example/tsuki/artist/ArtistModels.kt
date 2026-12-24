package com.example.tsuki.artist

import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem

@Immutable
data class ArtistPage(
    val browseId: String,
    val name: String,
    val avatarUrl: String?,
    val subscriberText: String?,
    val monthlyListenersText: String?,
    val channelId: String?,
    val topSongsPlaylistId: String?,
    val radioPlaylistId: String?,
    val topSongsSectionTitle: String? = null,
    val topSongs: List<MediaTrack>,
    val releases: List<ArtistRelease>,
    val description: String? = null,
    val similarArtists: List<SimilarArtist> = emptyList()
)

@Immutable
data class SimilarArtist(
    val browseId: String,
    val name: String,
    val avatarUrl: String?,
    val subtitle: String? = null
)

@Immutable
data class ArtistRelease(
    val album: MusicAlbumItem,
    val kind: ArtistReleaseKind,
    val sectionTitle: String
)

enum class ArtistReleaseKind {
    ALBUM,
    SINGLE,
    EP,
    COMPILATION,
    OTHER
}

enum class ArtistError {
    NETWORK,
    PARSE,
    EMPTY
}

sealed interface ArtistLoadResult {
    data class Success(val page: ArtistPage, val fromCache: Boolean) : ArtistLoadResult
    data class Failure(val error: ArtistError) : ArtistLoadResult
}
