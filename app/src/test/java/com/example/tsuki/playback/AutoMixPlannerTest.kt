package com.example.tsuki.playback

import com.example.tsuki.playback.automix.AutoMixAnalyzer
import com.example.tsuki.playback.automix.AutoMixMode
import com.example.tsuki.playback.automix.AutoMixPlanner
import com.example.tsuki.playback.automix.AutoMixStyle
import com.example.tsuki.playback.automix.AutoMixTrackFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoMixPlannerTest {

    private fun features(bpm: Float) = AutoMixTrackFeatures(bpm, 0.9f, 0L, 0L)

    private fun grid(bpm: Float) = (4 * 60_000f / bpm).let { bar ->
        features(bpm).copy(downbeatsMs = List(100) { (it * bar).toLong() }, audibleEndMs = 200_000L)
    }

    private fun plan(outBpm: Float, inBpm: Float) =
        AutoMixPlanner.plan(grid(outBpm), grid(inBpm), 6_000L, 200_000L)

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
        assertEquals(0.95f, AutoMixPlanner.computeSpeedRamp(0.95f, 0.74f), 0f)
        assertTrue(AutoMixPlanner.computeSpeedRamp(0.95f, 0.9f) > 0.95f)
        assertEquals(1f, AutoMixPlanner.computeSpeedRamp(0.95f, 1f), 0f)
    }

    private val outgoing = features(120f).copy(
        downbeatsMs = (172_000L..200_000L step 2_000L).toList(),
        lastVocalEndMs = 187_000L,
        camelotKey = "8A",
        keyConfidence = 0.2f,
        audibleEndMs = 200_000L,
        loudnessDb = -10f,
        neuralAnalyzed = true
    )

    private val incoming = features(120f).copy(
        downbeatsMs = (500L..26_500L step 2_000L).toList(),
        firstVocalStartMs = 12_000L,
        camelotKey = "8A",
        keyConfidence = 0.2f,
        audibleStartMs = 1_000L,
        audibleEndMs = 28_000L,
        loudnessDb = -10f,
        neuralAnalyzed = true
    )

    @Test
    fun outroOnlyMovesStartEarlierAndMixFits() {
        val plan = AutoMixPlanner.plan(
            outgoing.copy(outroStartMs = 182_000L), incoming.copy(firstDropMs = 10_500L), 6_000L, 200_000L
        )

        assertTrue(plan.useSingleClock)
        assertEquals(190_000L, plan.mixStartOutMs)
        assertEquals(2_500L, plan.entrySeekMs)

        val late = AutoMixPlanner.plan(outgoing.copy(outroStartMs = 196_000L), incoming, 6_000L, 200_000L)

        assertTrue(late.mixStartOutMs!! + late.mixDurationMs <= 198_200L)
    }

    @Test
    fun matchingKeysBassSwapOnDownbeats() {
        val plan = AutoMixPlanner.plan(outgoing, incoming, 6_000L, 200_000L)

        assertEquals(AutoMixStyle.HARMONIC_BASS_SWAP, plan.style)
        assertTrue(plan.usedNeuralGrid)
        assertEquals(8_000L, plan.mixDurationMs)
        assertEquals(188_000L, plan.mixStartOutMs)
        assertEquals(2_500L, plan.entrySeekMs)
        assertEquals("120 BPM · 8A→8A · Bass Swap", plan.label)
    }

    @Test
    fun clashingKeysCutWithFilterSweep() {
        val plan = AutoMixPlanner.plan(outgoing, incoming.copy(camelotKey = "3B"), 6_000L, 200_000L)

        assertEquals(AutoMixStyle.FILTER_SWEEP_CUT, plan.style)
        assertEquals(8_000L, plan.mixDurationMs)
    }

    @Test
    fun quieterIncomingTrackIsRaised() {
        val plan = AutoMixPlanner.plan(outgoing, incoming.copy(loudnessDb = -14f), 6_000L, 200_000L)
        val extreme = AutoMixPlanner.plan(outgoing, incoming.copy(loudnessDb = -30f), 6_000L, 200_000L)

        assertTrue("trim=${plan.incomingGainTrim}", plan.incomingGainTrim > 1.3f)
        assertTrue("trim=${extreme.incomingGainTrim}", extreme.incomingGainTrim <= 1.6f)
    }

    @Test
    fun bassSwapsAroundMidpoint() {
        val before = AutoMixPlanner.computeDjFilterState(AutoMixStyle.HARMONIC_BASS_SWAP, 0.3f)
        val middle = AutoMixPlanner.computeDjFilterState(AutoMixStyle.HARMONIC_BASS_SWAP, 0.5f)
        val after = AutoMixPlanner.computeDjFilterState(AutoMixStyle.HARMONIC_BASS_SWAP, 0.7f)

        assertEquals(0f, before.outLowShelfDb, 0.01f)
        assertEquals(-18f, before.inLowShelfDb, 0.01f)
        assertEquals(middle.outLowShelfDb, middle.inLowShelfDb, 0.01f)
        assertEquals(-18f, after.outLowShelfDb, 0.01f)
        assertEquals(0f, after.inLowShelfDb, 0.01f)
    }

    @Test
    fun missingDownbeatsBlendByEnergy() {
        val plan = AutoMixPlanner.plan(outgoing.copy(downbeatsMs = emptyList()), incoming, 6_000L, 200_000L)

        assertEquals(AutoMixMode.ENERGY_BLEND, plan.mode)
        assertEquals(1f, plan.startSpeed, 0f)
        assertFalse(plan.usedNeuralGrid)
        assertNull(plan.mixStartOutMs)
        assertEquals(6_000L, plan.mixDurationMs)
        assertEquals(1_000L, plan.entrySeekMs)
    }

    @Test
    fun slowTemposFitTheStretcher() {
        for (bpm in 60..71) {
            val plan = plan(bpm.toFloat(), bpm.toFloat())

            assertTrue("bpm=$bpm", plan.useSingleClock)
            assertTrue("bpm=$bpm mix=${plan.mixDurationMs}", plan.mixDurationMs <= 13_500L)
        }
    }

    @Test
    fun bassesNeverOverlap() {
        for (style in listOf(AutoMixStyle.HARMONIC_BASS_SWAP, AutoMixStyle.FILTER_SWEEP_CUT)) {
            for (step in 0..100) {
                val state = AutoMixPlanner.computeDjFilterState(style, step / 100f)
                assertTrue("$style $step", minOf(state.outLowShelfDb, state.inLowShelfDb) <= -8f)
            }
        }
    }

    @Test
    fun unreliableKeyDoesNotForceFilterCut() {
        val plan = AutoMixPlanner.plan(
            outgoing, incoming.copy(camelotKey = "3B", keyConfidence = 0.02f), 6_000L, 200_000L
        )

        assertEquals(AutoMixStyle.HARMONIC_BASS_SWAP, plan.style)
    }

    @Test
    fun incomingTrimFadesToUnity() {
        assertEquals(1.4f, AutoMixPlanner.computeIncomingTrim(1.4f, 0f), 0.001f)
        assertEquals(1f, AutoMixPlanner.computeIncomingTrim(1.4f, 1f), 0.001f)
    }

    @Test
    fun lateStartMovesByBarsInsideUsableEnd() {
        val plan = AutoMixPlanner.plan(outgoing.copy(lastVocalEndMs = null, outroStartMs = 176_000L), incoming, 6_000L, 200_000L)
        assertEquals(176_000L, plan.mixStartOutMs)

        assertEquals(plan, AutoMixPlanner.reschedule(plan, 170_000L))

        val moved = AutoMixPlanner.reschedule(plan, 181_000L)
        assertEquals(182_000L, moved.mixStartOutMs)
        assertEquals(8_000L, moved.mixDurationMs)

        val shorter = AutoMixPlanner.reschedule(plan, 191_000L)
        assertEquals(192_000L, shorter.mixStartOutMs)
        assertEquals(4_000L, shorter.mixDurationMs)

        val simple = AutoMixPlanner.reschedule(plan, 196_500L)
        assertEquals(AutoMixMode.ENERGY_BLEND, simple.mode)
        assertFalse(simple.useSingleClock)
        assertEquals(1f, simple.startSpeed, 0f)
        assertTrue(simple.mixStartOutMs!! + simple.mixDurationMs <= 198_200L)
    }

    @Test
    fun trailingSilenceMovesMixEarlier() {
        val quiet = outgoing.copy(downbeatsMs = emptyList(), audibleEndMs = 192_000L)

        assertEquals(186_000L, AutoMixPlanner.plan(quiet, incoming, 6_000L, 200_000L).mixStartOutMs)
    }

    @Test
    fun shortOutroLoopsLastBar() {
        val short = outgoing.copy(outroStartMs = 187_500L, audibleEndMs = 194_000L)
        val plan = AutoMixPlanner.plan(short, incoming.copy(firstDropMs = 10_500L), 6_000L, 200_000L)

        assertTrue(plan.useSingleClock)
        assertEquals(188_000L, plan.mixStartOutMs)
        assertEquals(2_000L, plan.loopBarMs)
    }

    @Test
    fun phaseTrimIgnoresLargeErrors() {
        assertEquals(1f, AutoMixPlanner.computePhaseTrim(8f), 0f)
        assertEquals(1.015f, AutoMixPlanner.computePhaseTrim(40f), 0.0001f)
        assertEquals(0.985f, AutoMixPlanner.computePhaseTrim(-40f), 0.0001f)
        assertEquals(1f, AutoMixPlanner.computePhaseTrim(240f), 0f)
        assertEquals(1f, AutoMixPlanner.computePhaseTrim(-240f), 0f)
    }

    @Test
    fun clashingVocalsShortenTheMix() {
        val singing = outgoing.copy(lastVocalEndMs = 200_000L)
        val clash = AutoMixPlanner.plan(singing, incoming.copy(firstVocalStartMs = 600L), 6_000L, 200_000L)
        val gap = AutoMixPlanner.plan(singing, incoming, 6_000L, 200_000L)

        assertEquals(4_000L, clash.mixDurationMs)
        assertTrue(clash.mixStartOutMs!! + clash.mixDurationMs <= 198_200L)
        assertEquals(8_000L, gap.mixDurationMs)
    }

    @Test
    fun mixLastsTwoFourOrEightBars() {
        for (bpm in 60..180) {
            val plan = plan(bpm.toFloat(), bpm.toFloat())
            val bars = plan.mixDurationMs / (240_000f / bpm)

            assertTrue("bpm=$bpm bars=$bars", listOf(2f, 4f, 8f).any { kotlin.math.abs(bars - it) < 0.02f })
            assertTrue("bpm=$bpm", plan.mixDurationMs <= 13_500L)
        }
    }

    @Test
    fun startsPreferPhraseBoundaries() {
        val late = AutoMixPlanner.plan(
            outgoing.copy(lastVocalEndMs = 177_000L, outroStartMs = 176_100L), incoming, 6_000L, 200_000L
        )
        val entry = AutoMixPlanner.plan(
            outgoing, incoming.copy(firstVocalStartMs = null, firstDropMs = 24_500L), 6_000L, 200_000L
        )

        assertEquals(184_000L, late.mixStartOutMs)
        assertEquals(8_500L, entry.entrySeekMs)
    }
}
