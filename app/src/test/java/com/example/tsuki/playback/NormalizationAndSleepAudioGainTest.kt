package com.example.tsuki.playback

import com.example.tsuki.playback.audio.NormalizationAudioGain
import com.example.tsuki.playback.audio.SleepTimerAudioGain
import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizationAndSleepAudioGainTest {

    @Test
    fun normalizationCalculateFactor_handlesNullAndNonFinite() {
        assertEquals(1f, NormalizationAudioGain.calculateFactor(null), 0.0001f)
        assertEquals(1f, NormalizationAudioGain.calculateFactor(Double.NaN), 0.0001f)
        assertEquals(1f, NormalizationAudioGain.calculateFactor(Double.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1f, NormalizationAudioGain.calculateFactor(Double.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun normalizationCalculateFactor_handlesTypicalValues() {
        assertEquals(1f, NormalizationAudioGain.calculateFactor(0.0), 0.0001f)
        assertEquals(1.2589f, NormalizationAudioGain.calculateFactor(-2.0), 0.001f)
        assertEquals(0.5012f, NormalizationAudioGain.calculateFactor(6.0), 0.001f)
    }

    @Test
    fun normalizationCalculateFactor_clampsToMinAndMax() {
        assertEquals(NormalizationAudioGain.MIN_FACTOR, NormalizationAudioGain.calculateFactor(40.0), 0.0001f)
        assertEquals(NormalizationAudioGain.MAX_FACTOR, NormalizationAudioGain.calculateFactor(-40.0), 0.0001f)
    }

    @Test
    fun sleepTimerAudioGain_clampHandlesBoundariesAndNonFinite() {
        assertEquals(0.5f, SleepTimerAudioGain.clamp(0.5f), 0.0001f)
        assertEquals(0f, SleepTimerAudioGain.clamp(-0.25f), 0.0001f)
        assertEquals(1f, SleepTimerAudioGain.clamp(1.75f), 0.0001f)
        assertEquals(1f, SleepTimerAudioGain.clamp(Float.NaN), 0.0001f)
        assertEquals(1f, SleepTimerAudioGain.clamp(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1f, SleepTimerAudioGain.clamp(Float.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun sleepTimerAudioGain_setterClampsStoredGain() {
        SleepTimerAudioGain.gain = -1f
        assertEquals(0f, SleepTimerAudioGain.gain, 0.0001f)

        SleepTimerAudioGain.gain = 2.5f
        assertEquals(1f, SleepTimerAudioGain.gain, 0.0001f)

        SleepTimerAudioGain.gain = 0.65f
        assertEquals(0.65f, SleepTimerAudioGain.gain, 0.0001f)

        SleepTimerAudioGain.gain = 1f
        assertEquals(1f, SleepTimerAudioGain.gain, 0.0001f)
    }
}
