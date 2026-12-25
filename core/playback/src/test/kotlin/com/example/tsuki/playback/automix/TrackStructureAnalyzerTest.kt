package com.example.tsuki.playback.automix

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class TrackStructureAnalyzerTest {

    private val rate = 8_000

    private fun tone(seconds: Int, rms: Float) = FloatArray(seconds * rate) {
        (rms * sqrt(2.0) * sin(2 * PI * 200 * it / rate)).toFloat()
    }

    @Test
    fun findsDropAfterSoftIntro() {
        val result = TrackStructureAnalyzer.analyzeStructure(tone(6, 0.15f) + tone(10, 0.85f), rate, 0L, false)

        assertNotNull(result.firstDropMs)
        assertTrue("drop=${result.firstDropMs}", result.firstDropMs!! in 5_000L..7_500L)
    }

    @Test
    fun findsSoftOutroAfterChorus() {
        val result = TrackStructureAnalyzer.analyzeStructure(tone(12, 0.85f) + tone(12, 0.30f), rate, 0L, true)

        assertNotNull(result.outroStartMs)
        assertTrue("outro=${result.outroStartMs}", result.outroStartMs!! in 11_000L..14_000L)
    }
}
