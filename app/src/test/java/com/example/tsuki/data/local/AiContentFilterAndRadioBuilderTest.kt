package com.example.tsuki.data.local

import com.example.tsuki.data.backup.ScheduledBackup
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.RadioMixer
import com.example.tsuki.playback.SmartDownloadsPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiContentFilterAndRadioBuilderTest {

    private fun track(title: String, artist: String = "Artist", channelId: String? = null) =
        MediaTrack(id = title, title = title, artist = artist, channelId = channelId)

    private fun ids(prefix: String, count: Int) = (1..count).map { track(prefix + it.toString().padStart(11 - prefix.length, '0')) }

    private fun keys(tracks: List<MediaTrack>) = tracks.map { it.id }

    @Test
    fun detectsExplicitAiLabels() {
        listOf("Hello (AI Cover)", "Song - Suno AI", "Night Drive (Udio)", "Track [Suno v4.5]", "AI Generated Jazz", "Tema generado por IA")
            .forEach { assertTrue(it, AiContentFilter.isLikelyAiTrack(track(it))) }
        assertTrue(AiContentFilter.isLikelyAiTrack(track("Song", "Udio")))
        assertTrue(AiContentFilter.isLikelyAiTrack(track("Dust on the Wind", "The Velvet Sundown - Topic")))
    }

    @Test
    fun keepsLegitimateArtistsAndTitles() {
        listOf("Aimer", "Weird Al", "\"Weird Al\" Yankovic", "Maid", "Pain", "AI", "Ai Otsuka", "IA").forEach {
            assertFalse(it, AiContentFilter.isLikelyAiTrack(track("Song", it)))
            assertFalse(it, AiContentFilter.isLikelyAiTrack(track(it)))
        }
        listOf("Suno Na", "Suno Suno (Live)", "Said I Loved You", "Covered in Rain").forEach {
            assertFalse(it, AiContentFilter.isLikelyAiTrack(track(it)))
        }
    }

    @Test
    fun hiddenArtistsMatchByChannelOrNameEvenWithDetectionOff() {
        val entry = AiContentFilter.hiddenEntry(track("Song", "Fake Band, Guest", "UC1"))!!
        val config = AiFilterConfig(detectAi = false, hiddenArtists = setOf(entry))
        assertTrue(AiContentFilter.isLikelyAiTrack(track("Other", "Renamed", "UC1"), config))
        assertTrue(AiContentFilter.isLikelyAiTrack(track("Other", "fake band - Topic"), config))
        assertFalse(AiContentFilter.isLikelyAiTrack(track("Other", "Fake Bandits"), config))
        assertFalse(AiContentFilter.isLikelyAiTrack(track("Hello (AI Cover)"), config))
    }

    @Test
    fun smartDownloadsRespectLimitAndNeverPruneManualDownloads() {
        val songs = ids("s", 8)
        val manual = songs[0].id
        val stale = "stale000001"
        val inUse = "inuse000001"
        val plan = SmartDownloadsPolicy.plan(
            candidates = songs,
            downloaded = setOf(manual, songs[1].id),
            smartSizes = mapOf(songs[1].id to 10L, stale to 10L, inUse to 10L),
            protectedIds = setOf(inUse, manual),
            maxTracks = 4,
            maxBytes = 0L
        )
        assertEquals(setOf(stale), plan.prune)
        assertEquals(listOf(songs[2].id, songs[3].id), keys(plan.download))
    }

    @Test
    fun smartDownloadsTrimToSpaceAndKeepEverythingWithoutCandidates() {
        val songs = ids("s", 3)
        val sizes = songs.associate { it.id to 10L }
        val plan = SmartDownloadsPolicy.plan(songs, sizes.keys, sizes, emptySet(), 50, 20L)
        assertEquals(setOf(songs[2].id), plan.prune)
        assertTrue(SmartDownloadsPolicy.plan(emptyList(), sizes.keys, sizes, emptySet(), 50, 20L).prune.isEmpty())
    }

    @Test
    fun radioMixInterleavesSeedsWithoutDuplicatesAndKeepsProportion() {
        val a = ids("a", 20)
        val b = ids("b", 20)
        val fresh = ids("n", 40)
        val mix = RadioMixer.mix(listOf(a, b), listOf(fresh, a), 75, 20)
        assertEquals(20, mix.size)
        assertEquals(20, mix.distinctBy { it.id }.size)
        assertEquals(listOf(a[0].id, b[0].id), keys(mix.take(2)))
        val discovery = RadioMixer.mix(listOf(a, b), listOf(fresh), 15, 20)
        assertEquals(3, discovery.count { it.id.startsWith("a") || it.id.startsWith("b") })
        assertEquals(15, RadioMixer.mix(listOf(a, b), listOf(fresh), 75, 20).count { !it.id.startsWith("n") })
    }

    @Test
    fun backupRotationOnlyTouchesOwnFiles() {
        val own = (1..7).map { "tsuki_auto_2026010${it}_120000.zip" }
        assertEquals(own.take(2).toSet(), ScheduledBackup.expired(own + "tsuki_backup.zip" + "fotos.zip").toSet())
    }
}
