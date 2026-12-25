package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.tsuki.playback.automix.AutoMixStyle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

class SingleClockMixAudioProcessorTest {

    private val rate = 44_100

    private fun processor() = SingleClockMixAudioProcessor().apply {
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush()
    }

    private fun stereo(frames: Int, hz: Int, amplitude: Int = 12_000) = ShortArray(frames * 2) {
        (amplitude * sin(2 * PI * hz * (it / 2) / rate)).toInt().toShort()
    }

    private fun SingleClockMixAudioProcessor.run(input: ShortArray): ShortArray {
        val result = ShortArray(input.size)
        var offset = 0
        while (offset < input.size) {
            val count = minOf(4_096, input.size - offset)
            val buffer = ByteBuffer.allocateDirect(count * 2).order(ByteOrder.nativeOrder())
            buffer.asShortBuffer().put(input, offset, count)
            queueInput(buffer)
            output.order(ByteOrder.nativeOrder()).asShortBuffer().get(result, offset, count)
            offset += count
        }
        return result
    }

    private fun amplitude(pcm: ShortArray, fromFrame: Int, hz: Int): Double {
        var real = 0.0
        var imaginary = 0.0
        for (i in 0 until rate / 10) {
            val angle = 2 * PI * hz * i / rate
            real += pcm[(fromFrame + i) * 2] * cos(angle)
            imaginary += pcm[(fromFrame + i) * 2] * sin(angle)
        }
        return 2 * hypot(real, imaginary) / (rate / 10)
    }

    @Test
    fun bassSwapsAndCompletesOnce() {
        val frames = rate * 4
        var completions = 0
        val processor = processor()
        processor.armAndStart(
            SingleClockMixAudioProcessor.ArmedMix(
                stereo(frames + rate, 1_000), 2, frames.toLong(), AutoMixStyle.HARMONIC_BASS_SWAP,
                0.5f, 1f, 0, onCompleted = { completions++ }
            )
        )

        val output = processor.run(stereo(frames + rate / 2, 100))

        assertEquals(1, completions)
        assertTrue(output.all { abs(it.toInt()) < Short.MAX_VALUE })
        val late = amplitude(output, (frames * 0.7).toInt(), 100)
        assertTrue("bass=$late", late < 12_000 * cos(0.7 * PI / 2) * 0.5)
        assertTrue(amplitude(output, (frames * 0.7).toInt(), 1_000) > 8_000)
    }

    @Test
    fun barLoopFillsSilentOutro() {
        val frames = rate * 4
        val processor = processor()
        processor.armAndStart(
            SingleClockMixAudioProcessor.ArmedMix(
                ShortArray(frames * 2), 2, frames.toLong(), AutoMixStyle.VOCAL_SAFE_BLEND, 0.5f, 1f, rate
            )
        )

        val output = processor.run(stereo(rate * 2, 440).copyOf(frames * 2))

        val half = output.copyOfRange(rate * 2 * 2, rate * 3 * 2)
        val rms = sqrt(half.sumOf { it.toDouble() * it } / half.size)
        assertTrue("rms=$rms", rms > 1_000)
    }

    @Test
    fun idleIsBitExact() {
        val processor = processor()
        processor.armAndStart(
            SingleClockMixAudioProcessor.ArmedMix(
                ShortArray(2_000), 2, 1_000L, AutoMixStyle.FALLBACK, 0.5f, 1f, 0
            )
        )
        processor.cancelAndClear()
        val input = stereo(4_000, 300)

        assertArrayEquals(input, processor.run(input))
    }
}
