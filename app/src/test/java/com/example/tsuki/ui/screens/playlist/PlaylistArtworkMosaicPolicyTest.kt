package com.example.tsuki.ui.screens.playlist

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistArtworkMosaicPolicyTest {
    private val four = listOf("a", "b", "c", "d")

    @Test
    fun customCoverYieldsSingleImage() {
        assertEquals(listOf("cover"), resolvePlaylistMosaicUrls(true, "cover", four))
        assertEquals(emptyList<String>(), resolvePlaylistMosaicUrls(true, null, four))
    }

    @Test
    fun officialCoverYieldsSingleImage() {
        assertEquals(listOf("cover"), resolvePlaylistMosaicUrls(false, "cover", four))
    }

    @Test
    fun fourDistinctArtworksYieldMosaic() {
        assertEquals(four, resolvePlaylistMosaicUrls(false, " ", listOf("a", "a", null, "", "b", "c", "d", "e")))
    }

    @Test
    fun fewerThanFourFallsBackToFirstOrEmpty() {
        assertEquals(listOf("a"), resolvePlaylistMosaicUrls(false, null, listOf(null, "a", "b", "a")))
        assertEquals(emptyList<String>(), resolvePlaylistMosaicUrls(false, null, listOf(null, "")))
    }
}
