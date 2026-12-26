package com.example.tsuki.playback.automix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoMixCacheStoreTest {

    @Test
    fun v3DecodesWithoutVocals() {
        val features = AutoMixCacheStore.decode("v3|120.0;0.9;0;0;1;;;8A;0.2;-10.0;0;28000;500,2500;;9000")!!

        assertTrue(features.neuralAnalyzed)
        assertFalse(features.vocalsAnalyzed)
        assertEquals(listOf(500L, 2_500L), features.downbeatsMs)
        assertEquals(9_000L, features.firstDropMs)
    }

    @Test
    fun v4RoundTrips() {
        val features = AutoMixTrackFeatures(
            bpm = 120f, bpmConfidence = 0.9f, outroDropMs = 0L, introBeatMs = 0L, downbeatsMs = listOf(500L),
            lastVocalEndMs = 1_000L, camelotKey = "8A", keyConfidence = 0.2f, loudnessDb = -10f,
            audibleEndMs = 28_000L, neuralAnalyzed = true, vocalsAnalyzed = true
        )

        assertEquals(features, AutoMixCacheStore.decode(AutoMixCacheStore.encode(features)))
    }
}
