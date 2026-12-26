package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class SpatialDspAudioProcessorTest {

    private val rate = 48_000
    private var config = SpatialDspConfig()

    private fun processor() = SpatialDspAudioProcessor { config }.apply {
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush(AudioProcessor.StreamMetadata.DEFAULT)
    }

    private fun tone(hz: Double, amplitude: Double = 12_000.0, rightSign: Int = 1) = ShortArray(rate * 2) {
        val sample = sin(2.0 * PI * hz * (it / 2) / rate) * amplitude
        (if (it % 2 == 0) sample else sample * rightSign).toInt().toShort()
    }

    private fun SpatialDspAudioProcessor.process(input: ShortArray): ShortArray {
        val buffer = ByteBuffer.allocateDirect(input.size * 2).order(ByteOrder.nativeOrder())
        input.forEach { buffer.putShort(it) }
        buffer.flip()
        queueInput(buffer)
        val output = getOutput().order(ByteOrder.nativeOrder()).asShortBuffer()
        return ShortArray(output.remaining()).also { output.get(it) }
    }

    private fun changeDb(input: ShortArray, output: ShortArray): Double {
        fun rms(data: ShortArray) = sqrt(data.drop(data.size / 2).sumOf { it.toDouble() * it } / (data.size / 2))
        return 20 * log10(rms(output) / rms(input))
    }

    @Test
    fun neutralConfigIsBitExact() {
        val input = tone(440.0, 32_767.0)
        assertArrayEquals(input, processor().process(input))
    }

    @Test
    fun returnsToBitExactAfterDisabling() {
        config = SpatialDspConfig(1f, 1.8f, 1f, true, 1f)
        val processor = processor()
        val input = tone(440.0)
        processor.process(input)
        config = SpatialDspConfig()
        processor.process(input)
        assertArrayEquals(input, processor.process(input))
    }

    @Test
    fun vocalReduceCutsCenteredVoiceAndKeepsBassAndSides() {
        config = SpatialDspConfig(vocalReduce = 1f)
        val voice = tone(1_000.0)
        val bass = tone(80.0)
        val side = tone(1_000.0, rightSign = -1)

        assertTrue(changeDb(voice, processor().process(voice)) < -12.0)
        assertEquals(0.0, changeDb(bass, processor().process(bass)), 1.0)
        assertEquals(0.0, changeDb(side, processor().process(side)), 0.1)
    }

    @Test
    fun limiterNeverWrapsAroundAtFullScale() {
        config = SpatialDspConfig(stereoWidth = 1.8f)
        val input = tone(200.0, 32_767.0, rightSign = -1)
        val output = processor().process(input)
        for (i in input.indices) {
            assertTrue(input[i] * output[i] >= 0)
        }
        assertTrue(output.maxOf { abs(it.toInt()) } > 32_000)
    }

    @Test
    fun allEffectsTogetherStayContinuous() {
        config = SpatialDspConfig(1f, 1.8f, 1f, true, 1f)
        val output = processor().process(tone(100.0, 32_767.0))
        for (i in 2 until output.size) {
            assertTrue(abs(output[i] - output[i - 2]) < 20_000)
        }
    }

    @Test
    fun crossfeedLeaksIntoOppositeChannel() {
        config = SpatialDspConfig(crossfeed = 1f)
        val input = tone(200.0).also { for (i in 1 until it.size step 2) it[i] = 0 }
        val output = processor().process(input)
        assertTrue(output.filterIndexed { i, _ -> i % 2 == 1 }.maxOf { abs(it.toInt()) } > 1_000)
    }

    @Test
    fun reverbLeavesTailAfterInputStops() {
        config = SpatialDspConfig(reverb = 1f)
        val processor = processor()
        processor.process(tone(440.0))
        assertTrue(processor.process(ShortArray(9_600)).any { abs(it.toInt()) > 50 })
    }

    @Test
    fun configReportsActivityAndSanitizesInput() {
        assertFalse(SpatialDspConfig().isActive)
        assertTrue(SpatialDspConfig(eightD = true).isActive)
        assertTrue(SpatialDspConfig(stereoWidth = 0.8f).isActive)
        assertEquals(SpatialDspConfig(), SpatialDspConfig(Float.NaN, Float.NaN, Float.NaN, false, -3f).sanitized())
    }
}
