package com.example.tsuki.playback.automix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

@UnstableApi
object OfflineTempoStretcher {

    private const val CHANNELS = 2
    private const val BLOCK_MS = 250L
    private const val TAIL_MS = 1_500L
    private const val MAX_OUTPUT_MS = 15_000L
    private const val SEAM_MS = 10
    private const val PADDING_MS = 100
    private const val SPEED_STEP = 0.005f

    class StretchedMixDeck(
        val interleavedPcm: ShortArray,
        val sampleRate: Int,
        val channels: Int,
        val sourceDurationMs: Long
    )

    fun renderTempoRamp(
        interleavedStereo: ShortArray,
        srcSampleRate: Int,
        dstSampleRate: Int,
        startSpeed: Float,
        targetMixMs: Long,
        rampStart: Float = 0f
    ): StretchedMixDeck? {
        if (interleavedStereo.isEmpty() || srcSampleRate <= 0 || dstSampleRate <= 0) return null
        if (targetMixMs <= 0L || targetMixMs + TAIL_MS > MAX_OUTPUT_MS || startSpeed <= 0f) return null
        val srcFrames = interleavedStereo.size / CHANNELS
        val outMs = targetMixMs + TAIL_MS
        if (abs(startSpeed - 1f) < 0.004f && srcSampleRate == dstSampleRate) {
            if (srcFrames < targetMixMs * srcSampleRate / 1000L) return null
            val frames = min(srcFrames.toLong(), outMs * srcSampleRate / 1000L).toInt()
            return StretchedMixDeck(
                interleavedStereo.copyOf(frames * CHANNELS), dstSampleRate, CHANNELS, targetMixMs
            )
        }
        return runCatching {
            render(interleavedStereo, srcSampleRate, dstSampleRate, startSpeed, targetMixMs, rampStart)
        }.getOrNull()
    }

    private fun render(
        source: ShortArray,
        srcRate: Int,
        dstRate: Int,
        startSpeed: Float,
        targetMixMs: Long,
        rampStart: Float
    ): StretchedMixDeck? {
        val srcFrames = source.size / CHANNELS
        val outMs = targetMixMs + TAIL_MS
        val output = ShortArray((outMs * dstRate / 1000L).toInt() * CHANNELS)
        val seam = dstRate * SEAM_MS / 1000
        val processor = SonicAudioProcessor()
        var written = 0
        var srcPosition = 0.0
        var consumedAtMix = 0.0
        var runStartMs = 0L
        try {
            while (runStartMs < outMs) {
                val speed = speedAt(startSpeed, runStartMs, targetMixMs, rampStart)
                var runEndMs = runStartMs + BLOCK_MS
                while (runEndMs < outMs && speedAt(startSpeed, runEndMs, targetMixMs, rampStart) == speed) {
                    runEndMs += BLOCK_MS
                }
                runEndMs = min(runEndMs, outMs)
                val runFrames = (runEndMs * dstRate / 1000L - runStartMs * dstRate / 1000L).toInt()
                val runSource = runFrames.toDouble() / dstRate * speed * srcRate
                if (targetMixMs > runStartMs) {
                    val share = min(1.0, (targetMixMs - runStartMs).toDouble() / (runEndMs - runStartMs))
                    consumedAtMix += runSource * share
                }
                val start = srcPosition.roundToInt().coerceAtMost(srcFrames)
                val length = min(srcFrames - start, runSource.toInt() + srcRate * (PADDING_MS + SEAM_MS) / 1000)
                if (length <= 0) break
                val rendered = stretch(processor, source, start, length, srcRate, dstRate, speed)
                val frames = min(rendered.size / CHANNELS, min(runFrames + seam, output.size / CHANNELS - written))
                for (frame in 0 until frames) {
                    val blend = if (written > 0 && frame < seam) frame.toFloat() / seam else 1f
                    for (channel in 0 until CHANNELS) {
                        val at = (written + frame) * CHANNELS + channel
                        val value = output[at] * (1f - blend) + rendered[frame * CHANNELS + channel] * blend
                        output[at] = value.roundToInt().toShort()
                    }
                }
                written += min(frames, runFrames)
                srcPosition += runSource
                if (frames < runFrames) break
                runStartMs = runEndMs
            }
        } finally {
            processor.reset()
        }
        if (written < targetMixMs * dstRate / 1000L) return null
        return StretchedMixDeck(
            output.copyOf(written * CHANNELS), dstRate, CHANNELS, (consumedAtMix * 1000.0 / srcRate).toLong()
        )
    }

    private fun speedAt(startSpeed: Float, timeMs: Long, targetMixMs: Long, rampStart: Float): Float {
        val progress = timeMs.toFloat() / targetMixMs
        val ramp = (progress - rampStart) / (1f - rampStart).coerceAtLeast(0.01f)
        val speed = AutoMixPlanner.computeSpeedRamp(startSpeed, ramp)
        return 1f + ((speed - 1f) / SPEED_STEP).roundToInt() * SPEED_STEP
    }

    private fun stretch(
        processor: SonicAudioProcessor,
        source: ShortArray,
        startFrame: Int,
        frames: Int,
        srcRate: Int,
        dstRate: Int,
        speed: Float
    ): ShortArray {
        processor.setSpeed(speed)
        processor.setOutputSampleRateHz(dstRate)
        processor.configure(AudioProcessor.AudioFormat(srcRate, CHANNELS, C.ENCODING_PCM_16BIT))
        processor.flush()
        var result = ShortArray((frames / speed * dstRate / srcRate).toInt() * CHANNELS + 4_096)
        var size = 0
        fun drain() {
            while (true) {
                val buffer = processor.output
                if (!buffer.hasRemaining()) return
                val shorts = buffer.asShortBuffer()
                val count = shorts.remaining()
                if (size + count > result.size) result = result.copyOf((size + count) * 2)
                shorts.get(result, size, count)
                size += count
                buffer.position(buffer.limit())
            }
        }
        if (!processor.isActive) {
            return source.copyOfRange(startFrame * CHANNELS, (startFrame + frames) * CHANNELS)
        }
        val blockFrames = (srcRate * BLOCK_MS / 1000L).toInt()
        val input = ByteBuffer.allocateDirect(blockFrames * CHANNELS * 2).order(ByteOrder.nativeOrder())
        var offset = 0
        while (offset < frames) {
            val count = min(blockFrames, frames - offset)
            input.clear()
            input.asShortBuffer().put(source, (startFrame + offset) * CHANNELS, count * CHANNELS)
            input.limit(count * CHANNELS * 2)
            processor.queueInput(input)
            drain()
            offset += count
        }
        processor.queueEndOfStream()
        drain()
        return result.copyOf(size)
    }
}
