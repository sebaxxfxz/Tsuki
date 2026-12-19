package com.example.tsuki.data.local

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TsukiQuickPicksProviderTest {

    private fun createTrack(
        id: String,
        artist: String,
        title: String = "Title $id",
        isVideo: Boolean = false
    ): MediaTrack = MediaTrack(
        id = id,
        title = title,
        artist = artist,
        artworkUrl = null,
        isLocal = false,
        mediaType = if (isVideo) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO,
        videoId = id,
        isVideoItem = isVideo
    )

    @Test
    fun `audio only filter drops video items`() {
        val tracks = listOf(
            createTrack("a1", "Artist A", isVideo = false),
            createTrack("v1", "Artist V", isVideo = true),
            createTrack("a2", "Artist B", isVideo = false)
        )
        val curated = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            targetCount = 10,
            seed = 12345L
        )
        assertEquals(2, curated.size)
        assertTrue(curated.none { it.isVideoItem })
        assertTrue(curated.any { it.id == "a1" })
        assertTrue(curated.any { it.id == "a2" })
    }

    @Test
    fun `artist variety caps at maxPerArtist when enough artists exist`() {
        val tracks = mutableListOf<MediaTrack>()
        for (i in 1..5) {
            tracks.add(createTrack("star_$i", "Dominant Artist"))
        }
        for (artistIdx in 1..15) {
            tracks.add(createTrack("art_${artistIdx}_1", "Artist $artistIdx"))
            tracks.add(createTrack("art_${artistIdx}_2", "Artist $artistIdx"))
        }

        val curated = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            targetCount = 20,
            maxPerArtist = 2,
            seed = 9999L
        )

        assertEquals(20, curated.size)
        val dominantArtistCount = curated.count { it.artist.equals("Dominant Artist", ignoreCase = true) }
        assertTrue(dominantArtistCount <= 2)

        val byArtist = curated.groupBy { it.artist.lowercase() }
        for ((_, artistTracks) in byArtist) {
            assertTrue(artistTracks.size <= 2)
        }
    }

    @Test
    fun `overflow backfills when total candidates with variety cap are under targetCount`() {
        val tracks = listOf(
            createTrack("d1", "Solo Artist"),
            createTrack("d2", "Solo Artist"),
            createTrack("d3", "Solo Artist"),
            createTrack("d4", "Solo Artist"),
            createTrack("other1", "Other Artist")
        )

        val curated = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            targetCount = 5,
            maxPerArtist = 2,
            seed = 42L
        )

        assertEquals(5, curated.size)
        assertEquals(4, curated.count { it.artist == "Solo Artist" })
        assertEquals(1, curated.count { it.artist == "Other Artist" })
    }

    @Test
    fun `liked tracks excluded when unliked candidates reach targetCount`() {
        val tracks = (1..30).map { i ->
            createTrack("id_$i", "Artist ${i % 10}")
        }
        val likedIds = (1..10).map { "id_$it" }.toSet()

        val curated = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            likedIds = likedIds,
            targetCount = 20,
            seed = 100L
        )

        assertEquals(20, curated.size)
        for (track in curated) {
            assertFalse(likedIds.contains(track.id))
        }
    }

    @Test
    fun `liked tracks backfill when unliked pool is below targetCount`() {
        val unliked = (1..5).map { createTrack("unliked_$it", "Artist $it") }
        val liked = (1..15).map { createTrack("liked_$it", "Liked Artist $it") }
        val tracks = unliked + liked
        val likedIds = liked.map { it.id }.toSet()

        val curated = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            likedIds = likedIds,
            targetCount = 15,
            seed = 777L
        )

        assertEquals(15, curated.size)
        val unlikedInCurated = curated.filter { it.id.startsWith("unliked_") }
        val likedInCurated = curated.filter { it.id.startsWith("liked_") }

        assertEquals(5, unlikedInCurated.size)
        assertEquals(10, likedInCurated.size)
    }

    @Test
    fun `deterministic daily rotation yields identical order for same seed and varies with next seed`() {
        val tracks = (1..25).map { createTrack("track_$it", "Artist ${it % 8}") }

        val dayOneA = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            targetCount = 20,
            seed = 19500L
        )
        val dayOneB = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            targetCount = 20,
            seed = 19500L
        )
        val dayTwo = TsukiQuickPicksProvider.curateQuickPicks(
            candidates = tracks,
            targetCount = 20,
            seed = 19501L
        )

        val idsA = dayOneA.map { it.id }
        val idsB = dayOneB.map { it.id }
        val idsDayTwo = dayTwo.map { it.id }

        assertEquals(idsA, idsB)
        assertNotEquals(idsA, idsDayTwo)
    }

    @Test
    fun `currentDailySeed partitions timestamps into 24 hour windows`() {
        val baseMs = 1_700_000_000_000L
        val seed1 = TsukiQuickPicksProvider.currentDailySeed(baseMs)
        val seedWithinSameDay = TsukiQuickPicksProvider.currentDailySeed(baseMs + 10_000_000L)
        val seedNextDay = TsukiQuickPicksProvider.currentDailySeed(baseMs + 86_400_000L)

        assertEquals(seed1, seedWithinSameDay)
        assertEquals(seed1 + 1L, seedNextDay)
    }

    @Test
    fun `selectQuickPickSeeds blends sustained local and youtube pools without video items`() {
        val local = (1..10).map { createTrack("loc_$it", "Local $it") }
        val yt = listOf(createTrack("yt_vid", "Vid", isVideo = true)) +
            (1..10).map { createTrack("yt_$it", "YT $it") }

        val seeds = TsukiQuickPicksProvider.selectQuickPickSeeds(
            sustainedLocal = local,
            youtubeCandidates = yt,
            rng = java.util.Random(42L),
            maxSeeds = 3
        )

        assertEquals(3, seeds.size)
        assertEquals(3, seeds.map { it.id }.distinct().size)
        assertTrue(seeds.none { it.isVideoItem })
        assertTrue(seeds.any { it.id.startsWith("loc_") })
        assertTrue(seeds.any { it.id.startsWith("yt_") })
    }

    @Test
    fun `selectQuickPickSeeds does not pin index 0 and falls back to youtube when local empty`() {
        val local = (1..15).map { createTrack("loc_$it", "Local $it") }
        val yt = (1..10).map { createTrack("yt_$it", "YT $it") }

        val firstSeeds = (1L..10L).map { s ->
            TsukiQuickPicksProvider.selectQuickPickSeeds(local, yt, java.util.Random(s)).first().id
        }.toSet()
        assertTrue(firstSeeds.size > 1)

        val fallback = TsukiQuickPicksProvider.selectQuickPickSeeds(
            sustainedLocal = emptyList(),
            youtubeCandidates = yt,
            rng = java.util.Random(7L),
            maxSeeds = 3
        )
        assertEquals(3, fallback.size)
        assertTrue(fallback.all { it.id.startsWith("yt_") })
    }
}
