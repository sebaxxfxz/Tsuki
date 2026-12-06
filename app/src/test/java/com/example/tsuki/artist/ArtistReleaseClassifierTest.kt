package com.example.tsuki.artist

import com.example.tsuki.network.MusicAlbumItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistReleaseClassifierTest {

    @Test
    fun classifiesEnglishAndSpanishSectionTitles() {
        assertEquals(ArtistReleaseKind.ALBUM, ArtistReleaseClassifier.classify("Albums", "2023"))
        assertEquals(ArtistReleaseKind.ALBUM, ArtistReleaseClassifier.classify("Álbumes", "2021"))
        assertEquals(ArtistReleaseKind.SINGLE, ArtistReleaseClassifier.classify("Singles & EPs", "Single • 2024"))
        assertEquals(ArtistReleaseKind.EP, ArtistReleaseClassifier.classify("Singles y EPs", "EP • 2022"))
        assertEquals(ArtistReleaseKind.SINGLE, ArtistReleaseClassifier.classify("Sencillos", "2020"))
        assertEquals(ArtistReleaseKind.EP, ArtistReleaseClassifier.classify("EPs", "2019"))
        assertEquals(ArtistReleaseKind.COMPILATION, ArtistReleaseClassifier.classify("Compilations", "2018"))
        assertEquals(ArtistReleaseKind.COMPILATION, ArtistReleaseClassifier.classify("Recopilatorios", "2017"))
    }

    @Test
    fun fallsBackToSubtitleWhenSectionTitleIsAmbiguous() {
        assertEquals(ArtistReleaseKind.SINGLE, ArtistReleaseClassifier.classify("Releases", "Single • 2024"))
        assertEquals(ArtistReleaseKind.SINGLE, ArtistReleaseClassifier.classify("Lanzamientos", "Sencillo • 2024"))
        assertEquals(ArtistReleaseKind.EP, ArtistReleaseClassifier.classify("Discography", "EP • 2023"))
        assertEquals(ArtistReleaseKind.ALBUM, ArtistReleaseClassifier.classify("Discography", "Álbum • 2020"))
        assertEquals(ArtistReleaseKind.COMPILATION, ArtistReleaseClassifier.classify("More", "Recopilatorio • 2015"))
    }

    @Test
    fun returnsOtherWhenTitleAndSubtitleAreAmbiguous() {
        assertEquals(ArtistReleaseKind.OTHER, ArtistReleaseClassifier.classify("Discography", "2022"))
        assertEquals(ArtistReleaseKind.OTHER, ArtistReleaseClassifier.classify("", null))
    }

    @Test
    fun dedupesReleasesByBrowseIdPreservingOrder() {
        val a1 = ArtistRelease(MusicAlbumItem("MPRE1", "First", "Art", "2020", emptyList(), null), ArtistReleaseKind.ALBUM, "Albums")
        val a1Dup = ArtistRelease(MusicAlbumItem("MPRE1", "First Dup", "Art", "2020", emptyList(), null), ArtistReleaseKind.SINGLE, "Singles")
        val a2 = ArtistRelease(MusicAlbumItem("MPRE2", "Second", "Art", "2021", emptyList(), null), ArtistReleaseKind.SINGLE, "Singles")

        val result = ArtistReleaseClassifier.dedupeReleases(listOf(a1, a1Dup, a2))
        assertEquals(listOf("MPRE1", "MPRE2"), result.map { it.album.browseId })
        assertEquals(ArtistReleaseKind.ALBUM, result[0].kind)
    }
}
