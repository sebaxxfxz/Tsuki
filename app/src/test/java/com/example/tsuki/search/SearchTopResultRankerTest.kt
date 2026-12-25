package com.example.tsuki.search

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicSearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTopResultRankerTest {

    private val beele = MusicArtistItem("UC1", "Beéle", null, emptyList())

    private fun song(title: String) = MediaTrack(id = title, title = title, artist = "Beéle")

    private fun resolve(
        query: String,
        serverTop: MusicSearchResult?,
        artists: List<MusicArtistItem>,
        songs: List<MediaTrack>
    ) = SearchTopResultRanker.resolveTopResult(query, serverTop, artists, songs, emptyList(), emptyList())

    @Test
    fun exactArtistBeatsUnrelatedSong() {
        val other = song("una vez al mes")
        val expected = MusicSearchResult.Artist(beele)
        assertEquals(expected, resolve("beele", null, listOf(beele), listOf(other)))
        assertEquals(expected, resolve("beele", MusicSearchResult.Song(other), listOf(beele), listOf(other)))
    }

    @Test
    fun exactSongWins() {
        val track = song("Ojitos Lindos")
        assertEquals(MusicSearchResult.Song(track), resolve("ojitos lindos", null, listOf(beele), listOf(track)))
    }

    @Test
    fun matchingServerTopIsKept() {
        val top = MusicSearchResult.Song(song("Beele Mix"))
        assertEquals(top, resolve("beele", top, listOf(beele), emptyList()))
    }

    @Test
    fun namedSongReplacesUnrelatedServerTop() {
        val wanted = MediaTrack(id = "512", title = "512", artist = "Mora, Jhayco")
        val unrelated = MusicSearchResult.Song(MediaTrack(id = "x", title = "No Me Conoce", artist = "JHAYCO"))
        assertEquals(MusicSearchResult.Song(wanted), resolve("512 jhay cortez", unrelated, emptyList(), listOf(wanted)))
    }

    @Test
    fun namedServerTopIsKeptOverOtherSongs() {
        val top = MusicSearchResult.Song(MediaTrack(id = "a", title = "Perfect", artist = "Ed Sheeran"))
        val cover = MediaTrack(id = "b", title = "Perfect Ed Sheeran", artist = "Boyce Avenue")
        assertEquals(top, resolve("perfect ed sheeran", top, emptyList(), listOf(cover)))
    }
}
