package com.example.tsuki.ui.components.artist

import com.example.tsuki.artist.ArtistRelease
import com.example.tsuki.artist.ArtistReleaseKind
import com.example.tsuki.network.MusicAlbumItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistSectionLogicTest {

    private fun release(id: String, kind: ArtistReleaseKind) = ArtistRelease(
        album = MusicAlbumItem(browseId = id, title = id, artist = "A", year = null, thumbnails = emptyList(), trackCount = null),
        kind = kind,
        sectionTitle = ""
    )

    @Test
    fun releasesAreGroupedByKindMergingSinglesAndEps() {
        val groups = buildArtistDiscographyGroups(
            listOf(
                release("comp", ArtistReleaseKind.COMPILATION),
                release("single", ArtistReleaseKind.SINGLE),
                release("album", ArtistReleaseKind.ALBUM),
                release("ep", ArtistReleaseKind.EP)
            )
        )
        assertEquals(
            listOf("discography_albums", "discography_singles", "discography_compilations"),
            groups.map { it.key }
        )
        assertEquals(listOf("single", "ep"), groups[1].albums.map { it.browseId })
    }

    @Test
    fun latestReleaseIsTheNewestYearIgnoringUnknown() {
        fun dated(id: String, year: String?) = release(id, ArtistReleaseKind.ALBUM).let {
            it.copy(album = it.album.copy(year = year))
        }
        val latest = latestArtistRelease(listOf(dated("old", "2020"), dated("none", null), dated("new", "2026")))
        assertEquals("new", latest?.browseId)
    }
}
