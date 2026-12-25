package com.example.tsuki.search

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchResult

object SearchTopResultRanker {

    fun resolveTopResult(
        query: String,
        serverTop: MusicSearchResult?,
        artists: List<MusicArtistItem>,
        songs: List<MediaTrack>,
        albums: List<MusicAlbumItem>,
        playlists: List<MusicPlaylistItem>
    ): MusicSearchResult? {
        val folded = fold(query)
        if (folded.isEmpty()) return serverTop
        if (serverTop != null && fold(titleOf(serverTop)).contains(folded)) return serverTop

        val exactArtist = artists.firstOrNull { fold(it.name) == folded }?.let { MusicSearchResult.Artist(it) }
        val exactAlbum = albums.firstOrNull { fold(it.title) == folded }?.let { MusicSearchResult.Album(it) }
        if (serverTop != null) {
            val serverTopIsNamed = serverTop is MusicSearchResult.Song &&
                SongResultRanker.isNamedInQuery(query, serverTop.track)
            val namedSong = songs.firstOrNull()
                ?.takeIf { !serverTopIsNamed && SongResultRanker.isNamedInQuery(query, it) }
                ?.let { MusicSearchResult.Song(it) }
            return exactArtist ?: exactAlbum ?: namedSong ?: serverTop
        }

        val exactSong = songs.firstOrNull { fold(it.title) == folded }?.let { MusicSearchResult.Song(it) }
        val prefixArtist = if (folded.split(" ").size <= 2) {
            artists.firstOrNull { fold(it.name).startsWith(folded) }?.let { MusicSearchResult.Artist(it) }
        } else {
            null
        }
        return exactArtist ?: exactSong ?: exactAlbum ?: prefixArtist
            ?: songs.firstOrNull()?.let { MusicSearchResult.Song(it) }
    }

    private fun titleOf(result: MusicSearchResult): String = when (result) {
        is MusicSearchResult.Song -> result.track.title
        is MusicSearchResult.Album -> result.item.title
        is MusicSearchResult.Artist -> result.item.name
        is MusicSearchResult.Playlist -> result.item.title
    }

    private fun fold(text: String): String =
        SearchQueryPolicy.foldForMatch(SearchQueryPolicy.normalize(text))
}
