package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class SafeSonicAudioProcessorTest {

    private val stereo48k = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    private fun pcmBuffer(frames: Int, freqHz: Double = 220.0): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freqHz * i / 48_000.0) * 16_000.0).toInt().toShort()
            buffer.putShort(sample)
            buffer.putShort(sample)
        }
        buffer.flip()
        return buffer
    }

    private fun drainPipeline(pipeline: AudioProcessingPipeline, maxIterations: Int = 200) {
        var iterations = 0
        while (!pipeline.isEnded && iterations < maxIterations) {
            pipeline.queueEndOfStream()
            val out = pipeline.output
            if (out.hasRemaining()) {
                out.position(out.limit())
            }
            iterations++
        }
        assertTrue("Pipeline failed to end within $maxIterations iterations", pipeline.isEnded)
    }

    @Test
    fun nightcoreToSlowedPipelineDrainsCleanly() {
        val sonic = SafeSonicAudioProcessor()
        val pipeline = AudioProcessingPipeline(ImmutableList.of(sonic))

        sonic.setSpeed(1.25f)
        sonic.setPitch(2.0.pow(2.0 / 12.0).toFloat())
        pipeline.configure(stereo48k)
        pipeline.flush()
        listOf(1024, 513, 2048, 257).forEach { frames ->
            pipeline.queueInput(pcmBuffer(frames, 330.0))
            val out = pipeline.output
            if (out.hasRemaining()) out.position(out.limit())
        }
        drainPipeline(pipeline)

        sonic.setSpeed(0.85f)
        sonic.setPitch(2.0.pow(-2.0 / 12.0).toFloat())
        pipeline.configure(stereo48k)
        pipeline.flush()
        listOf(1536, 777, 1024, 333).forEach { frames ->
            pipeline.queueInput(pcmBuffer(frames, 140.0))
            val out = pipeline.output
            if (out.hasRemaining()) out.position(out.limit())
        }
        drainPipeline(pipeline)
    }

    @Test
    fun repeatedQueueEndOfStreamOnSlowedTerminatesSafely() {
        val sonic = SafeSonicAudioProcessor()
        sonic.setSpeed(0.85f)
        sonic.setPitch(2.0.pow(-2.0 / 12.0).toFloat())
        sonic.configure(stereo48k)
        sonic.flush()

        sonic.queueInput(pcmBuffer(2048, 110.0))
        sonic.queueInput(pcmBuffer(913, 180.0))
        repeat(10) {
            sonic.queueEndOfStream()
            val out = sonic.output
            if (out.hasRemaining()) out.position(out.limit())
        }
        var loops = 0
        while (!sonic.isEnded && loops < 200) {
            sonic.queueEndOfStream()
            val out = sonic.output
            if (out.hasRemaining()) out.position(out.limit())
            loops++
        }
        assertTrue(sonic.isEnded)
    }

    @Test
    fun twentyRapidPresetSwitchesTerminateWithoutException() {
        val sonic = SafeSonicAudioProcessor()
        val pipeline = AudioProcessingPipeline(ImmutableList.of(sonic))
        val presets = listOf(
            1.25f to 2.0.pow(2.0 / 12.0).toFloat(),
            0.85f to 2.0.pow(-2.0 / 12.0).toFloat(),
            1.0f to 1.0f,
            0.5f to 2.0.pow(-6.0 / 12.0).toFloat(),
            2.0f to 2.0.pow(6.0 / 12.0).toFloat()
        )
        for (i in 0 until 20) {
            val (speed, pitch) = presets[i % presets.size]
            sonic.setSpeed(speed)
            sonic.setPitch(pitch)
            pipeline.configure(stereo48k)
            pipeline.flush()
            if (speed == 1.0f && pitch == 1.0f) {
                assertFalse(pipeline.isOperational)
            } else {
                assertTrue(pipeline.isOperational)
                pipeline.queueInput(pcmBuffer(1024 + (i * 97) % 1024, 120.0 + (i % 5) * 90.0))
                val out = pipeline.output
                if (out.hasRemaining()) out.position(out.limit())
                drainPipeline(pipeline)
            }
        }
    }

    @Test
    fun chainDelegatesParamsSkipSilenceAndPreservesOrder() {
        val custom = object : BaseAudioProcessor() {
            override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat) = inputAudioFormat
            override fun queueInput(inputBuffer: ByteBuffer) {}
        }
        val chain = SafeAudioProcessorChain(arrayOf(custom))
        val processors = chain.audioProcessors
        assertEquals(3, processors.size)
        assertSame(custom, processors[0])
        assertTrue(processors[1] is SilenceSkippingAudioProcessor)
        assertTrue(processors[2] is SafeSonicAudioProcessor)

        val params = PlaybackParameters(0.85f, 0.8908987f)
        assertEquals(params, chain.applyPlaybackParameters(params))
        assertTrue(chain.applySkipSilenceEnabled(true))
    }
}
