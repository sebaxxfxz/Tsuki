package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEqualizerHelperTest {

    @Test
    fun computeLoudnessEnabled_requiresBothEqEnabledAndPositiveGain() {
        assertFalse(computeLoudnessEnabled(eqEnabled = false, outputGainMb = 0))
        assertFalse(computeLoudnessEnabled(eqEnabled = false, outputGainMb = 600))
        assertFalse(computeLoudnessEnabled(eqEnabled = true, outputGainMb = 0))
        assertFalse(computeLoudnessEnabled(eqEnabled = true, outputGainMb = -100))
        assertTrue(computeLoudnessEnabled(eqEnabled = true, outputGainMb = 1))
        assertTrue(computeLoudnessEnabled(eqEnabled = true, outputGainMb = 900))
    }

    @Test
    fun clampBandLevel_clampsWithinRangeAndHandlesInvertedBounds() {
        assertEquals(0, clampBandLevel(0, -1500, 1500))
        assertEquals(-1500, clampBandLevel(-2500, -1500, 1500))
        assertEquals(1500, clampBandLevel(2500, -1500, 1500))
        assertEquals(500, clampBandLevel(500, 1500, -1500))
    }

    @Test
    fun interpolateEqBands_handlesExactMatchUpsamplingAndEdgeCases() {
        val preset = listOf(500, 300, -200, 300, 600)
        assertEquals(preset, interpolateEqBands(preset, 5, -1500, 1500))

        val clamped = interpolateEqBands(preset, 5, -100, 400)
        assertEquals(listOf(400, 300, -100, 300, 400), clamped)

        val upsampled = interpolateEqBands(listOf(0, 1000), 5, -1500, 1500)
        assertEquals(listOf(0, 250, 500, 750, 1000), upsampled)

        assertEquals(emptyList<Int>(), interpolateEqBands(emptyList(), 5, -1500, 1500))
        assertEquals(emptyList<Int>(), interpolateEqBands(preset, 0, -1500, 1500))
    }

    @Test
    fun effectStaysAvailableUntilARequestedLevelFailsToAttach() {
        assertTrue(isEffectAvailable(attached = false, requestedLevel = 0))
        assertTrue(isEffectAvailable(attached = true, requestedLevel = 500))
        assertFalse(isEffectAvailable(attached = false, requestedLevel = 500))
    }
}
