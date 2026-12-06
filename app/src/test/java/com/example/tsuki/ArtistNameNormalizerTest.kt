package com.example.tsuki

import com.example.tsuki.data.local.ArtistNameNormalizer
import com.example.tsuki.data.local.PlayChunk
import com.example.tsuki.data.local.PlaySessionCounter
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistNameNormalizerTest {

    @Test
    fun extractsPrimaryArtistFromTypeAndAlbum() {
        assertEquals(
            "Bad Bunny",
            ArtistNameNormalizer.extractPrimaryArtist("Canción • Bad Bunny • Un Verano Sin Ti")
        )
    }

    @Test
    fun extractsPrimaryArtistIgnoringAlbumAndYear() {
        assertEquals(
            "Bad Bunny",
            ArtistNameNormalizer.extractPrimaryArtist("Bad Bunny • Un Verano Sin Ti • 2022")
        )
    }

    @Test
    fun extractsPrimaryArtistIgnoringSongAndDuration() {
        assertEquals(
            "The Weeknd",
            ArtistNameNormalizer.extractPrimaryArtist("Song • The Weeknd • After Hours • 3:20")
        )
    }

    @Test
    fun stripsTopicSuffix() {
        assertEquals(
            "Daft Punk",
            ArtistNameNormalizer.extractPrimaryArtist("Daft Punk - Topic")
        )
    }

    @Test
    fun discardsPureTypeAndYear() {
        assertEquals("", ArtistNameNormalizer.extractPrimaryArtist("Álbum • 2024"))
    }

    @Test
    fun discardsGenericYoutubeMusicLabel() {
        assertEquals("", ArtistNameNormalizer.extractPrimaryArtist("YouTube Music"))
    }

    @Test
    fun stripsViewCounts() {
        assertEquals(
            "Bad Bunny",
            ArtistNameNormalizer.extractPrimaryArtist("Bad Bunny • 12M vistas")
        )
    }

    @Test
    fun excludesMatchingAlbumBeforeArtist() {
        assertEquals(
            "Bad Bunny",
            ArtistNameNormalizer.extractPrimaryArtist("Un Verano Sin Ti • Bad Bunny", album = "Un Verano Sin Ti")
        )
    }

    @Test
    fun preservesSingleArtistWithAmpersand() {
        assertEquals(
            "Simon & Garfunkel",
            ArtistNameNormalizer.extractPrimaryArtist("Simon & Garfunkel")
        )
    }

    @Test
    fun countsDistinctSessionsEvenBackToBack() {
        val chunks = listOf(
            PlayChunk(1_000L, 10_000L, sessionId = "s1"),
            PlayChunk(11_000L, 8_000L, sessionId = "s1"),
            PlayChunk(25_000L, 16_000L, sessionId = "s2"),
            PlayChunk(45_000L, 15_000L, sessionId = "s3")
        )
        assertEquals(3, PlaySessionCounter.playCountBySession(chunks))
    }
}
