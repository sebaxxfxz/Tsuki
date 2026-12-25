package com.example.tsuki.data.local

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflinePlaylistSyncPolicyTest {

    private fun track(id: String, local: Boolean = false) =
        MediaTrack(id = id, title = id, artist = "a", artworkUrl = null, isLocal = local, videoId = id)

    @Test
    fun skipsDownloadedLocalAndDuplicates() {
        val tracks = listOf(track("a"), track("b"), track("b"), track("c", local = true), track(""))
        assertEquals(listOf("b"), computeMissingTracksForSync(tracks, setOf("a")).map { it.id })
    }
}
