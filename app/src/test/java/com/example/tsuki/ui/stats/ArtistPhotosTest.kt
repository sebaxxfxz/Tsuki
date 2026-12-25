package com.example.tsuki.ui.stats

import com.example.tsuki.network.MusicArtistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtistPhotosTest {
    private fun artist(name: String, vararg urls: String) = MusicArtistItem("id", name, null, urls.toList())

    @Test
    fun `matches the exact artist ignoring case and accents and takes the largest photo`() {
        val results = listOf(artist("Rosalia Tribute", "x"), artist("ROSALÍA", "small", "large"))
        assertEquals("large", pickArtistPhoto("Rosalia", results))
    }

    @Test
    fun `never borrows the photo of another artist`() {
        assertNull(pickArtistPhoto("Ado", listOf(artist("Adele", "x"), artist("Ado"))))
    }
}
