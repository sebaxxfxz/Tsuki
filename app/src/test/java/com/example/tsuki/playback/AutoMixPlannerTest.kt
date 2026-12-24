package com.example.tsuki.playback

import com.example.tsuki.playback.automix.AutoMixAnalyzer
import com.example.tsuki.playback.automix.AutoMixMode
import com.example.tsuki.playback.automix.AutoMixPlanner
import com.example.tsuki.playback.automix.AutoMixTrackFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoMixPlannerTest {

    private fun features(bpm: Float) = AutoMixTrackFeatures(bpm, 0.9f, 0L, 0L)

    private fun plan(outBpm: Float, inBpm: Float) =
        AutoMixPlanner.plan(features(outBpm), features(inBpm), 6_000L)

    @Test
    fun detectsTempoOfPeriodicPulses() {
        val sampleRate = 44_100
        val samples = ShortArray(sampleRate * 8) { if (it % (sampleRate / 2) < 1_000) 20_000 else 0 }

        val result = AutoMixAnalyzer.analyzePcmMono(samples, sampleRate, 0L, isOutro = false)

        assertTrue("bpm=${result.bpm}", result.bpm!! in 117f..123f)
        assertTrue("confidence=${result.bpmConfidence}", result.bpmConfidence >= 0.35f)
    }

    @Test
    fun closeTemposBeatMatch() {
        val plan = plan(120f, 124f)

        assertEquals(AutoMixMode.BEAT_MATCH, plan.mode)
        assertTrue(plan.startSpeed in 0.95f..0.98f)
    }

    @Test
    fun halfTimeBeatMatches() {
        val plan = plan(70f, 140f)

        assertEquals(AutoMixMode.BEAT_MATCH, plan.mode)
        assertEquals(1f, plan.startSpeed, 0.001f)
    }

    @Test
    fun distantTemposBlendByEnergy() {
        val plan = plan(90f, 130f)

        assertEquals(AutoMixMode.ENERGY_BLEND, plan.mode)
        assertEquals(1f, plan.startSpeed, 0f)
    }

    @Test
    fun gainsKeepConstantPower() {
        val (out, into) = AutoMixPlanner.computeEqualPowerGains(0.5f)

        assertEquals(1f, out * out + into * into, 0.001f)
        assertEquals(0.707f, out, 0.001f)
        assertEquals(0.707f, into, 0.001f)
    }

    @Test
    fun speedRampStartsAtPlanSpeedAndEndsAtNormal() {
        assertEquals(0.95f, AutoMixPlanner.computeSpeedRamp(0.95f, 0f), 0f)
        assertEquals(1f, AutoMixPlanner.computeSpeedRamp(0.95f, 1f), 0f)
    }
}
