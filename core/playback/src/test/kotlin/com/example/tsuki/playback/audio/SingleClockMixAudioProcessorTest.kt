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
    fun barLoopStaysInPhase() {
        val bar = 22_050
        val frames = rate * 6
        val pattern = ShortArray(bar) { if (it in 10_000 until 10_400) 12_000 else 300 }
        val audible = ShortArray(frames * 2) { pattern[(it / 2) % bar] }
        val processor = processor()
        processor.armAndStart(
            SingleClockMixAudioProcessor.ArmedMix(
                ShortArray(frames * 2), 2, frames.toLong(), AutoMixStyle.FALLBACK, 0.5f, 1f, bar
            )
        )

        val output = processor.run(audible.copyOf(64 * 1_100 * 2).copyOf(frames * 2))

        for (lap in 4..7) {
            val start = lap * bar
            val onset = (start until start + bar).first { output[it * 2] > 1_200 }
            assertEquals("lap=$lap", 10_000, onset - start)
        }
    }

    private fun armedAt(frame: Long) = SingleClockMixAudioProcessor.ArmedMix(
        ShortArray(rate * 2) { if (it / 2 == 10_000) 30_000 else 0 }, 2, rate.toLong(), AutoMixStyle.FALLBACK, 0.5f, 1f, 0, startFrame = frame
    )

    @Test
    fun mixStartsOnRequestedFrame() {
        val processor = processor()
        processor.flush(AudioProcessor.StreamMetadata(10_000_000L))
        val origin = 10L * rate
        val requested = 5_003
        processor.armAndStart(armedAt(origin + requested))
        val result = ArrayList<Short>()
        var size = 7
        while (result.size < 20_000 * 2) {
            val buffer = ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder())
            repeat(size * 2) { buffer.putShort(1_000) }
            buffer.flip()
            processor.queueInput(buffer)
            val output = processor.output.order(ByteOrder.nativeOrder()).asShortBuffer()
            while (output.hasRemaining()) result.add(output.get())
            assertEquals(result.size / 2 > requested, processor.hasStarted())
            size = size * 31 % 1_021 + 1
        }

        assertEquals(requested + 10_000, result.indexOf(result.max()) / 2)
        assertEquals(origin + result.size / 2, processor.streamPositionMs() * rate / 1_000, 50)
    }

    @Test
    fun armIsDroppedWhenTargetIsFarBehind() {
        val processor = processor()
        processor.flush(AudioProcessor.StreamMetadata(10_000_000L))
        processor.armAndStart(armedAt(5L * rate))
        val input = stereo(4_000, 300)

        assertArrayEquals(input, processor.run(input))
        assertTrue(!processor.isMixing())
    }

    private fun assertEquals(expected: Long, actual: Long, tolerance: Long) =
        assertTrue("expected=$expected actual=$actual", abs(expected - actual) <= tolerance)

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
