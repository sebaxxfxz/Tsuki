package com.example.tsuki.search

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicSearchFilter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SongResultRankerTest {

    private fun song(id: String, title: String, artist: String, plays: Long = 0L, seconds: Int = 0) =
        MediaTrack(id = id, title = title, artist = artist, videoId = id, viewCount = plays, durationMs = seconds * 1000L)

    private fun ids(query: String, vararg songs: MediaTrack) = SongResultRanker.rank(query, songs.toList()).map { it.id }

    @Test
    fun originalBeatsSameTitleWithFewPlays() {
        assertEquals(
            listOf("hit", "copy"),
            ids("despacito", song("copy", "Despacito", "Seraphina Mist", 43), song("hit", "Despacito", "Luis Fonsi", 11_000_000_000))
        )
    }

    @Test
    fun repeatedRecordingIsCollapsedKeepingMostPlayed() {
        assertEquals(
            listOf("a"),
            ids(
                "perfect",
                song("b", "Perfect", "Ed Sheeran", 900, 263),
                song("a", "Perfect", "Ed Sheeran, Otro", 6_000_000, 264),
                song("c", "Perfect (feat. Alguien)", "Ed Sheeran", 500)
            )
        )
    }

    @Test
    fun liveRemixAndDifferentLengthStaySeparate() {
        val result = ids(
            "perfect",
            song("a", "Perfect", "Ed Sheeran", 6_000_000, 264),
            song("live", "Perfect (Live)", "Ed Sheeran", 5_000_000, 264),
            song("long", "Perfect", "Ed Sheeran", 4_000, 400)
        )
        assertEquals(setOf("a", "live", "long"), result.toSet())
        assertEquals("a", result.first())
    }

    @Test
    fun alternateVersionWinsOnlyWhenRequested() {
        val original = song("a", "Believer", "Imagine Dragons", 1_000_000)
        val karaoke = song("k", "Believer (Karaoke Version)", "Karaoke All Keys", 2_000_000)
        assertEquals(listOf("a", "k"), ids("believer", karaoke, original))
        assertEquals(listOf("k", "a"), ids("believer karaoke", original, karaoke))
    }

    @Test
    fun artistInQueryGoesBeforeMorePopularHomonym() {
        assertEquals(
            listOf("small", "big"),
            ids("aleluya de paola miranda", song("big", "Aleluya", "Otro", 300_000_000), song("small", "Aleluya", "Paola Miranda", 4_000))
        )
    }

    @Test
    fun songIsFoundWhenArtistChangedName() {
        val wanted = song("512", "512", "Mora, Jhayco", 200_000_000)
        val others = arrayOf(
            song("conoce", "No Me Conoce", "JHAYCO", 900_000_000),
            song("hans", "La Chica del Apartamento 512", "Hans el Oso", 50_000_000),
            song("kevvo", "5:12", "KEVVO", 90_000_000),
            song("tarot", "Tarot", "Bad Bunny, Jhay Cortez", 1_500_000_000)
        )
        listOf("512 jhay cortez", "512 jayco con mora", "512 jayco").forEach { query ->
            assertEquals(query, "512", ids(query, *others, wanted).first())
        }
    }

    @Test
    fun serverOrderIsKeptWhenNothingMatches() {
        assertEquals(listOf("x", "y"), ids("pasito a pasito", song("x", "Uno", "A", 1), song("y", "Dos", "B", 999)))
    }

    @Test
    fun globalSearchAddsCatalogSongsAndSurvivesTheirFailure() = runBlocking {
        val copy = song("copy", "Despacito", "Seraphina Mist", 43)
        val hit = song("hit", "Despacito", "Luis Fonsi", 11_000_000_000)
        fun engine(catalog: () -> List<MediaTrack>) = MusicSearchEngine(object : MusicSearchDataSource {
            override suspend fun searchMusicInnerTube(query: String, filter: MusicSearchFilter, continuation: String?) =
                MusicSearchPage(filter = filter, songs = catalog())

            override suspend fun searchMusicFallback(query: String) = emptyList<MediaTrack>()

            override suspend fun searchMusicGlobal(query: String) =
                MusicSearchPage(filter = MusicSearchFilter.SONGS, songs = listOf(copy), isGlobal = true)
        })
        assertEquals(listOf("hit", "copy"), engine { listOf(hit) }.searchGlobal("despacito").songs.map { it.id })
        assertEquals(listOf("copy"), engine { error("sin red") }.searchGlobal("despacito").songs.map { it.id })
    }
}
