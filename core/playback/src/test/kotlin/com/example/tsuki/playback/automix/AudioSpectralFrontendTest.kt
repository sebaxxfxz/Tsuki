package com.example.tsuki.playback.automix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AudioSpectralFrontendTest {

    private fun tone(sampleRate: Int, seconds: Float, vararg hz: Double) =
        FloatArray((sampleRate * seconds).toInt()) { i ->
            (hz.sumOf { sin(2.0 * PI * it * i / sampleRate) } / hz.size * 0.5).toFloat()
        }

    private fun pulses(frames: Int, every: Int) = FloatArray(frames) { if (it % every == 0) 6f else -6f }

    @Test
    fun fftPeaksAtToneBin() {
        val real = tone(22_050, 1f, 440.0).copyOf(1024)
        val imag = FloatArray(1024)

        AudioSpectralFrontend.fftInPlace(real, imag)

        assertEquals(20, (1 until 512).maxByOrNull { real[it] * real[it] + imag[it] * imag[it] })
    }

    @Test
    fun beatLogMelHasModelShape() {
        val mel = AudioSpectralFrontend.computeBeatLogMel(tone(44_100, 4f, 440.0), 44_100)!!

        assertEquals(128, mel.bins)
        assertTrue("frames=${mel.frames}", mel.frames in 195..205)
        assertEquals(mel.frames * mel.bins, mel.data.size)
        assertTrue(mel.data.all { it.isFinite() })
    }

    @Test
    fun vocalStftSeparatesChannels() {
        val left = tone(44_100, 2f, 1_000.0)
        val stft = AudioSpectralFrontend.computeVocalMagnitudeStft(left, FloatArray(left.size), 44_100)!!
        val leftEnergy = stft.data.take(stft.bins * stft.frames).sum()
        val rightEnergy = stft.data.drop(stft.bins * stft.frames).sum()

        assertEquals(2, stft.channels)
        assertEquals(2049, stft.bins)
        assertTrue(stft.data.all { it.isFinite() })
        assertTrue("left=$leftEnergy right=$rightEnergy", rightEnergy < leftEnergy * 0.01f)
    }

    @Test
    fun detectsCamelotKeys() {
        val aMinor = tone(44_100, 4f, 220.0, 261.63, 329.63)
        val cMajor = tone(44_100, 4f, 261.63, 329.63, 392.0)

        assertEquals("8A", HarmonicKeyDetector.detectKey(aMinor, 44_100)?.camelot)
        assertEquals("8B", HarmonicKeyDetector.detectKey(cMajor, 44_100)?.camelot)
        assertNull(HarmonicKeyDetector.detectKey(FloatArray(44_100), 44_100))
    }

    @Test
    fun camelotDistanceFollowsWheel() {
        assertEquals(0, HarmonicKeyDetector.camelotDistance("8A", "8A"))
        assertEquals(1, HarmonicKeyDetector.camelotDistance("8A", "8B"))
        assertEquals(1, HarmonicKeyDetector.camelotDistance("12A", "1A"))
        assertTrue(HarmonicKeyDetector.camelotDistance("8A", "3B") >= 3)
        assertEquals(Int.MAX_VALUE, HarmonicKeyDetector.camelotDistance(null, "8A"))
    }

    @Test
    fun beatGridFindsTempoAndDownbeats() {
        val grid = NeuralPostProcessor.extractBeatGrid(pulses(500, 25), pulses(500, 100), 50f, 10_000L)

        assertEquals(120f, grid.bpm!!, 0.5f)
        assertTrue(grid.confidence > 0.9f)
        assertEquals(listOf(10_000L, 12_000L, 14_000L, 16_000L, 18_000L), grid.downbeatsMs)
    }

    @Test
    fun vocalBoundariesForOutroAndIntro() {
        val frames = 200
        val bins = 2049
        val mix = FloatArray(frames * bins) { 1f }
        val vocal = FloatArray(frames * bins) { if (it % frames in 50 until 100) 0.9f else 0f }

        val outro = NeuralPostProcessor.extractVocalBoundaries(vocal, mix, frames, bins, 50f, 0L, true)
        val intro = NeuralPostProcessor.extractVocalBoundaries(vocal, mix, frames, bins, 50f, 0L, false)

        assertEquals(2_000f, outro.lastVocalEndMs!!.toFloat(), 200f)
        assertEquals(1_000f, intro.firstVocalStartMs!!.toFloat(), 200f)
        assertNull(outro.firstVocalStartMs)
    }

    @Test
    fun audibleStatsTrimSilence() {
        val rate = 44_100
        val silence = FloatArray(rate * 3 / 2)
        val stats = NeuralPostProcessor.computeAudibleStats(silence + tone(rate, 4f, 440.0) + silence, rate, 1_000L)

        assertEquals(2_500f, stats.audibleStartMs.toFloat(), 60f)
        assertEquals(6_500f, stats.audibleEndMs.toFloat(), 60f)
        assertEquals(-9f, stats.loudnessDb!!, 0.5f)
    }

    @Test
    fun vocalWindowMatchesFixedModelFrames() {
        listOf(44_100, 48_000).forEach { rate ->
            val size = AudioSpectralFrontend.vocalSamplesFor(960, rate)
            val audio = AudioSpectralFrontend.fit(FloatArray(rate * 28), size, fromEnd = true)
            assertEquals(960, AudioSpectralFrontend.computeVocalMagnitudeStft(audio, audio, rate)!!.frames)
        }
        assertEquals(listOf(2f, 3f), AudioSpectralFrontend.fit(floatArrayOf(1f, 2f, 3f), 2, true).toList())
        assertEquals(listOf(1f, 0f), AudioSpectralFrontend.fit(floatArrayOf(1f), 2, true).toList())
    }
}
