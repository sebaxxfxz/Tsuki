package com.example.tsuki.playback

import android.media.AudioFormat
import com.example.tsuki.playback.audio.BitPerfectFormat
import com.example.tsuki.playback.audio.BitPerfectState
import com.example.tsuki.playback.audio.findBitPerfectMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BitPerfectModeTest {

    private fun format(rate: Int, encoding: Int = AudioFormat.ENCODING_PCM_16BIT) =
        BitPerfectFormat(rate, encoding, AudioFormat.CHANNEL_OUT_STEREO)

    @Test
    fun matchesOnlyTheExactFormat() {
        val supported = listOf(format(44_100), format(48_000, AudioFormat.ENCODING_PCM_24BIT_PACKED), format(48_000))
        assertEquals(2, findBitPerfectMatch(supported, format(48_000), isOffload = false))
    }

    @Test
    fun rejectsIntegerMultipleOtherDepthOffloadAndEmptyList() {
        assertEquals(-1, findBitPerfectMatch(listOf(format(88_200)), format(44_100), isOffload = false))
        assertEquals(
            -1,
            findBitPerfectMatch(listOf(format(48_000, AudioFormat.ENCODING_PCM_32BIT)), format(48_000), isOffload = false)
        )
        assertEquals(-1, findBitPerfectMatch(listOf(format(48_000)), format(48_000), isOffload = true))
        assertEquals(-1, findBitPerfectMatch(emptyList(), format(48_000), isOffload = false))
    }

    @Test
    fun bypassesDspOnlyWhenEnabledAndSupported() {
        assertTrue(BitPerfectState(enabled = true, isSupported = true).isBypassingDsp)
        assertFalse(BitPerfectState(enabled = true, isSupported = false).isBypassingDsp)
        assertFalse(BitPerfectState(enabled = false, isSupported = true).isBypassingDsp)
    }

    @Test
    fun reportsOutputBitDepth() {
        assertEquals(16, format(48_000).bitDepth)
        assertEquals(24, format(48_000, AudioFormat.ENCODING_PCM_24BIT_PACKED).bitDepth)
    }
}
