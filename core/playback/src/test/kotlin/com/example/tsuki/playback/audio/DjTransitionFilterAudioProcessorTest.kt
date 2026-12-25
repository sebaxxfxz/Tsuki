package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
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

class DjTransitionFilterAudioProcessorTest {

    private val rate = 44_100

    private fun processor() = DjTransitionFilterAudioProcessor().apply {
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush()
    }

    private fun tone(hz: Double, amplitude: Double = 12_000.0) =
        ShortArray(rate * 2) { (sin(2.0 * PI * hz * (it / 2) / rate) * amplitude).toInt().toShort() }

    private fun DjTransitionFilterAudioProcessor.process(input: ShortArray): ShortArray {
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
    fun lowShelfCutsBassOnly() {
        val bass = tone(80.0)
        val treble = tone(4_000.0)

        val bassDb = changeDb(bass, processor().apply { setTransitionState(-18f, 20f) }.process(bass))
        val trebleDb = changeDb(treble, processor().apply { setTransitionState(-18f, 20f) }.process(treble))

        assertTrue("bass=$bassDb", bassDb <= -12.0)
        assertTrue("treble=$trebleDb", abs(trebleDb) < 1.5)
    }

    @Test
    fun highPassRemovesBass() {
        val bass = tone(80.0)

        val change = changeDb(bass, processor().apply { setTransitionState(0f, 600f) }.process(bass))

        assertTrue("change=$change", change <= -18.0)
    }

    @Test
    fun bypassIsBitExactAfterTransition() {
        val processor = processor()
        val input = tone(440.0)
        processor.setTransitionState(-18f, 600f, 1.5f)
        processor.process(input)
        assertFalse(processor.isBypassed())

        processor.resetBypass()
        repeat(4) { processor.process(input) }

        assertTrue(processor.isBypassed())
        assertArrayEquals(input, processor.process(input))
    }

    @Test
    fun loudInputClampsWithoutWrapping() {
        val input = tone(440.0, 32_767.0)
        val output = processor().apply { setTransitionState(0f, 20f, 1.6f) }.process(input)

        assertTrue(input.indices.drop(rate).filter { abs(input[it].toInt()) > 25_000 }.all { input[it] * output[it] > 0 })
    }

    @Test
    fun enteringTransitionHasNoClicks() {
        val processor = processor()
        val input = tone(80.0)
        processor.process(input)
        processor.setTransitionState(-18f, 380f)

        val left = processor.process(input).filterIndexed { index, _ -> index % 2 == 0 }

        assertTrue(left.zipWithNext { a, b -> abs(b - a) }.max() < 200)
    }
}
