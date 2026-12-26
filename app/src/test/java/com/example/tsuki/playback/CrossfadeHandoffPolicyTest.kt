package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeHandoffPolicyTest {

    @Test
    fun correctiveSeek_isSkipped_whenDriftIsWithinTolerance() {
        assertFalse(
            needsCorrectiveCrossfadeSeek(
                primaryPositionMs = 10_040L,
                secondaryPositionMs = 10_000L,
                maximumDriftMs = 75L
            )
        )
        assertFalse(needsCorrectiveCrossfadeSeek(10_075L, 10_000L, maximumDriftMs = 75L))
    }

    @Test
    fun correctiveSeek_isRequired_whenDriftExceedsTolerance_inEitherDirection() {
        assertTrue(needsCorrectiveCrossfadeSeek(9_900L, 10_000L, maximumDriftMs = 75L))
        assertTrue(needsCorrectiveCrossfadeSeek(10_100L, 10_000L, maximumDriftMs = 75L))
    }

    @Test
    fun playbackPositionMustMoveForward_afterSeek() {
        assertFalse(
            hasPlaybackPositionAdvanced(positionAfterSeekMs = 10_000L, currentPositionMs = 10_000L)
        )
        assertFalse(
            hasPlaybackPositionAdvanced(positionAfterSeekMs = 10_000L, currentPositionMs = 9_999L)
        )
        assertTrue(
            hasPlaybackPositionAdvanced(positionAfterSeekMs = 10_000L, currentPositionMs = 10_001L)
        )
    }

    @Test
    fun equalPowerHandoff_preservesPowerAtEndpointsAndMidpoint() {
        val start = equalPowerGains(0f)
        val midpoint = equalPowerGains(0.5f)
        val end = equalPowerGains(1f)

        assertEquals(1f, start.outgoing, 0.0001f)
        assertEquals(0f, start.incoming, 0.0001f)
        assertEquals(1f, end.incoming, 0.0001f)
        assertEquals(0f, end.outgoing, 0.0001f)
        assertEquals(
            1f,
            midpoint.outgoing * midpoint.outgoing + midpoint.incoming * midpoint.incoming,
            0.0001f
        )
    }

    @Test
    fun smootherstep_handlesBoundariesAndMidpoint() {
        assertEquals(0f, smootherstep(-0.5f), 0.0001f)
        assertEquals(0f, smootherstep(0f), 0.0001f)
        assertEquals(0.5f, smootherstep(0.5f), 0.0001f)
        assertEquals(1f, smootherstep(1f), 0.0001f)
        assertEquals(1f, smootherstep(1.5f), 0.0001f)
        assertEquals(0f, smootherstep(Float.NaN), 0.0001f)
    }

    @Test
    fun smootherstep_hasZeroDerivativesAtEndpoints() {
        val nearZero = smootherstep(0.05f)
        assertTrue(nearZero < 0.01f)
        val nearOne = smootherstep(0.95f)
        assertTrue(nearOne > 0.99f)
    }

    @Test
    fun equalPowerGains_monotonicAndContinuous() {
        var previousOutgoing = 1f
        var previousIncoming = 0f
        for (i in 1..20) {
            val p = i / 20f
            val gains = equalPowerGains(p)
            assertTrue(gains.outgoing <= previousOutgoing)
            assertTrue(gains.incoming >= previousIncoming)
            assertEquals(1f, gains.outgoing * gains.outgoing + gains.incoming * gains.incoming, 0.0001f)
            previousOutgoing = gains.outgoing
            previousIncoming = gains.incoming
        }
    }

    @Test
    fun smootherstepAndEqualPowerGains_stayStrictlyWithinUnitIntervalNearBoundaries() {
        var nearOne = Math.nextDown(1f)
        repeat(500) {
            val s = smootherstep(nearOne)
            assertTrue("smootherstep($nearOne)=$s out of [0,1]", s in 0f..1f)
            val g = equalPowerGains(nearOne)
            assertTrue("outgoing($nearOne)=${g.outgoing} out of [0,1]", g.outgoing in 0f..1f)
            assertTrue("incoming($nearOne)=${g.incoming} out of [0,1]", g.incoming in 0f..1f)
            nearOne = Math.nextDown(nearOne)
        }
        var nearZero = 0f
        repeat(500) {
            val s = smootherstep(nearZero)
            assertTrue("smootherstep($nearZero)=$s out of [0,1]", s in 0f..1f)
            val g = equalPowerGains(nearZero)
            assertTrue("outgoing($nearZero)=${g.outgoing} out of [0,1]", g.outgoing in 0f..1f)
            assertTrue("incoming($nearZero)=${g.incoming} out of [0,1]", g.incoming in 0f..1f)
            nearZero = Math.nextUp(nearZero)
        }
    }

    @Test
    fun clampSeekTargetMs_leavesSafeTailMargin() {
        assertEquals(178_000L, clampSeekTargetMs(179_900L, 180_000L))
        assertEquals(90_000L, clampSeekTargetMs(90_000L, 180_000L))
        assertEquals(0L, clampSeekTargetMs(-500L, 180_000L))
        assertEquals(3_500L, clampSeekTargetMs(3_900L, 4_000L))
    }

    @Test
    fun computePrematureSeekEndRecoveryMs_recoversOnceRightAfterSeek() {
        assertEquals(175_000L, computePrematureSeekEndRecoveryMs(400L, false, 180_000L, 178_000L))
        assertEquals(null, computePrematureSeekEndRecoveryMs(400L, true, 180_000L, 178_000L))
        assertEquals(null, computePrematureSeekEndRecoveryMs(4_000L, false, 180_000L, 178_000L))
        assertEquals(null, computePrematureSeekEndRecoveryMs(400L, false, 5_000L, 4_500L))
    }

    @Test
    fun upcomingQueueIndex_prefersExpectedDuplicate() {
        val ids = listOf("a", "b", "a", "c")
        assertEquals(2, upcomingQueueIndex(ids, "a", 2))
        assertEquals(0, upcomingQueueIndex(ids, "a", 3))
        assertEquals(null, upcomingQueueIndex(ids, "z", 1))
    }
}
