package com.example.tsuki.data.scrobble

import com.example.tsuki.data.local.PlaySessionCounter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class ScrobbleTest {

    @Test
    fun testLastFmSignatureGeneration() {
        val params = mapOf(
            "method" to "track.scrobble",
            "api_key" to "test_api_key_123",
            "artist" to "The Beatles",
            "track" to "Yesterday",
            "timestamp" to "1700000000",
            "sk" to "session_key_abc",
            "format" to "json",
            "callback" to "handleResp",
            "api_sig" to "should_be_ignored"
        )
        val secret = "my_secret_987"

        val generatedSig = LastFmSignatureHelper.generateSignature(params, secret)

        val expectedString = "api_keytest_api_key_123artistThe Beatlesmethodtrack.scrobblesksession_key_abctimestamp1700000000trackYesterday$secret"
        val md5 = MessageDigest.getInstance("MD5")
        val expectedBytes = md5.digest(expectedString.toByteArray(Charsets.UTF_8))
        val expectedHex = expectedBytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

        assertEquals(expectedHex, generatedSig)
    }

    @Test
    fun testScrobbleRuleEvaluatorUnder30SecondsIgnored() {
        assertFalse(ScrobbleRuleEvaluator.shouldScrobble(10_000L, 20_000L))
        assertFalse(ScrobbleRuleEvaluator.shouldScrobble(29_000L, 29_999L))
        assertFalse(ScrobbleRuleEvaluator.shouldScrobble(30_000L, 25_000L))
    }

    @Test
    fun testScrobbleRuleEvaluatorFiftyPercentRule() {
        val durationMs = 200_000L
        assertFalse(ScrobbleRuleEvaluator.shouldScrobble(99_999L, durationMs))
        assertTrue(ScrobbleRuleEvaluator.shouldScrobble(100_000L, durationMs))
        assertTrue(ScrobbleRuleEvaluator.shouldScrobble(150_000L, durationMs))
    }

    @Test
    fun testScrobbleRuleEvaluatorOneHundredEightySecondsCap() {
        val longDurationMs = 600_000L
        assertFalse(ScrobbleRuleEvaluator.shouldScrobble(179_999L, longDurationMs))
        assertTrue(ScrobbleRuleEvaluator.shouldScrobble(180_000L, longDurationMs))
        assertTrue(ScrobbleRuleEvaluator.shouldScrobble(250_000L, longDurationMs))
    }

    @Test
    fun testPlaySessionCounterDelegation() {
        assertTrue(PlaySessionCounter.shouldScrobble(180_000L, 500_000L))
        assertFalse(PlaySessionCounter.shouldScrobble(10_000L, 15_000L))
    }

    @Test
    fun testAntiDuplicateWithinWindow() {
        val nowSec = 1700000000L
        val track1 = ScrobbleTrack(
            title = "Bohemian Rhapsody",
            artist = "Queen",
            timestampSeconds = nowSec
        )

        val history = listOf(track1)

        val duplicateTrack = ScrobbleTrack(
            title = "bohemian rhapsody",
            artist = "queen ",
            timestampSeconds = nowSec + 20L
        )
        assertTrue(ScrobbleRuleEvaluator.isDuplicate(duplicateTrack, history, windowSeconds = 60L))

        val outsideWindowTrack = ScrobbleTrack(
            title = "Bohemian Rhapsody",
            artist = "Queen",
            timestampSeconds = nowSec + 90L
        )
        assertFalse(ScrobbleRuleEvaluator.isDuplicate(outsideWindowTrack, history, windowSeconds = 60L))

        val differentTrack = ScrobbleTrack(
            title = "Radio Ga Ga",
            artist = "Queen",
            timestampSeconds = nowSec + 20L
        )
        assertFalse(ScrobbleRuleEvaluator.isDuplicate(differentTrack, history, windowSeconds = 60L))
    }

    @Test
    fun testPendingScrobbleModelAttributes() {
        val pending = PendingScrobble(
            id = 42L,
            service = ScrobbleService.LISTENBRAINZ,
            title = "Song A",
            artist = "Artist B",
            album = "Album C",
            durationSeconds = 240L,
            timestampSeconds = 1700000100L,
            retryCount = 1,
            createdAtMs = 1700000200000L
        )
        assertEquals(42L, pending.id)
        assertEquals(ScrobbleService.LISTENBRAINZ, pending.service)
        assertEquals("Song A", pending.title)
        assertEquals(1, pending.retryCount)
    }
}
