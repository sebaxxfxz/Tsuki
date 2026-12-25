package com.example.tsuki.playback

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueOperationsTest {

    private fun track(id: String, title: String = id, artist: String = "Artist", album: String = "Album", videoId: String? = null) =
        MediaTrack(
            id = id,
            title = title,
            artist = artist,
            album = album,
            videoId = videoId
        )

    @Test
    fun deduplicateQueue_preservesCurrentTrackAndRecalculatesIndex() {
        val a1 = track("A", title = "First A")
        val b1 = track("B", title = "First B")
        val aCurrent = track("A", title = "Current A")
        val c1 = track("C")
        val bDup = track("B", title = "Dup B")

        val result = deduplicateQueuePreservingCurrent(
            queue = listOf(a1, b1, aCurrent, c1, bDup),
            currentIndex = 2
        )

        assertEquals(3, result.queue.size)
        assertEquals(listOf("B", "A", "C"), result.queue.map { it.id })
        assertEquals("Current A", result.queue[1].title)
        assertEquals(1, result.queueIndex)
        assertEquals(2, result.removedCount)
    }

    @Test
    fun deduplicateQueue_noDuplicates_returnsUnchanged() {
        val queue = listOf(track("A"), track("B"), track("C"))
        val result = deduplicateQueuePreservingCurrent(queue, currentIndex = 1)

        assertEquals(queue, result.queue)
        assertEquals(1, result.queueIndex)
        assertEquals(0, result.removedCount)
    }

    @Test
    fun filterQueueEntries_matchesTitleArtistAlbumAndPreservesOriginalIndex() {
        val queue = listOf(
            track("1", title = "Starboy", artist = "The Weeknd", album = "Starboy"),
            track("2", title = "Levitating", artist = "Dua Lipa", album = "Future Nostalgia"),
            track("3", title = "Die For You", artist = "The Weeknd", album = "Starboy")
        )

        val byArtist = filterQueueEntries(queue, "weeknd")
        assertEquals(listOf(0, 2), byArtist.map { it.originalIndex })
        assertEquals(listOf("1", "3"), byArtist.map { it.track.id })

        val byAlbum = filterQueueEntries(queue, "nostalgia")
        assertEquals(listOf(1), byAlbum.map { it.originalIndex })
        assertEquals("2", byAlbum.single().track.id)
    }

    @Test
    fun formatQueueMixLabel_prefersSourceThenSeedThenFirstTrack() {
        assertEquals(
            "Mix de Reggaetón 2026",
            formatQueueMixLabel(
                sourceTitle = "Reggaetón 2026",
                seedTitle = "QUEVASHACERHOY?",
                firstTrackTitle = "Otra",
                mixPrefix = "Mix de",
                fallbackLabel = "Cola"
            )
        )
        assertEquals(
            "Mix de favoritos",
            formatQueueMixLabel(
                sourceTitle = "Mix de favoritos",
                seedTitle = "QUEVASHACERHOY?",
                firstTrackTitle = "Otra",
                mixPrefix = "Mix de",
                fallbackLabel = "Cola"
            )
        )
        assertEquals(
            "Mix de QUEVASHACERHOY?",
            formatQueueMixLabel(
                sourceTitle = null,
                seedTitle = "QUEVASHACERHOY?",
                firstTrackTitle = "Otra",
                mixPrefix = "Mix de",
                fallbackLabel = "Cola"
            )
        )
        assertEquals(
            "Mix de Primera",
            formatQueueMixLabel(
                sourceTitle = "  ",
                seedTitle = null,
                firstTrackTitle = "Primera",
                mixPrefix = "Mix de",
                fallbackLabel = "Cola"
            )
        )
        assertEquals(
            "Cola",
            formatQueueMixLabel(
                sourceTitle = null,
                seedTitle = null,
                firstTrackTitle = null,
                mixPrefix = "Mix de",
                fallbackLabel = "Cola"
            )
        )
    }

    @Test
    fun addToQueueBlock_coversRadioCuratedEndlessAndPriority() {
        assertEquals(null, addToQueueBlock(queueIsEmpty = true, playlistId = "RDAMVMabc123", endlessQueue = true))
        assertEquals(AddToQueueBlock.RADIO, addToQueueBlock(queueIsEmpty = false, playlistId = "RDAMVMabc123", endlessQueue = false))
        assertEquals(AddToQueueBlock.RADIO, addToQueueBlock(queueIsEmpty = false, playlistId = "RD12345", endlessQueue = false))
        assertEquals(AddToQueueBlock.RADIO, addToQueueBlock(queueIsEmpty = false, playlistId = "RDAMVMabc123", endlessQueue = true))
        assertEquals(null, addToQueueBlock(queueIsEmpty = false, playlistId = "RDCLAK5uy_abc", endlessQueue = false))
        assertEquals(AddToQueueBlock.ENDLESS_QUEUE, addToQueueBlock(queueIsEmpty = false, playlistId = "RDCLAK5uy_abc", endlessQueue = true))
        assertEquals(AddToQueueBlock.ENDLESS_QUEUE, addToQueueBlock(queueIsEmpty = false, playlistId = null, endlessQueue = true))
        assertEquals(null, addToQueueBlock(queueIsEmpty = false, playlistId = "   ", endlessQueue = false))
        assertEquals(
            AddToQueueBlock.RADIO,
            addToQueueBlockForState(queueIsEmpty = false, isRadioQueue = true, playlistId = null, endlessQueue = true)
        )
        assertEquals(
            null,
            addToQueueBlockForState(queueIsEmpty = true, isRadioQueue = true, playlistId = "RDAMVM1", endlessQueue = true)
        )
    }
}
