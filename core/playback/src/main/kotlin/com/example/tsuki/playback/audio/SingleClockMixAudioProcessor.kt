package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import com.example.tsuki.playback.automix.AutoMixPlanner
import com.example.tsuki.playback.automix.AutoMixStyle
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class SingleClockMixAudioProcessor : BaseAudioProcessor() {

    data class ArmedMix(
        val incomingPcm: ShortArray,
        val incomingChannels: Int,
        val mixDurationFrames: Long,
        val style: AutoMixStyle,
        val bassSwapPoint: Float,
        val incomingGainTrim: Float,
        val loopBarFrames: Int,
        val startFrame: Long? = null,
        val onProgress: ((Float) -> Unit)? = null,
        val onCompleted: (() -> Unit)? = null
    )

    private class Deck(format: AudioProcessor.AudioFormat) {
        val input: ByteBuffer = ByteBuffer.allocateDirect(BLOCK_FRAMES * format.channelCount * 2)
            .order(ByteOrder.nativeOrder())
        val filter = DjTransitionFilterAudioProcessor()
        private val format = format

        fun prepare(lowShelfDb: Float, highPassHz: Float) {
            filter.configure(format)
            filter.setTransitionState(lowShelfDb, highPassHz)
            filter.flush()
        }

        fun filtered(): ByteBuffer {
            input.flip()
            filter.queueInput(input)
            return filter.output
        }
    }

    private class Mix(val config: ArmedMix, val format: AudioProcessor.AudioFormat) {
        val outgoing = Deck(format)
        val incoming = Deck(format)
        val barFrames = config.loopBarFrames.coerceAtLeast(0)
        val seam = min(format.sampleRate * SEAM_MS / 1000, barFrames / 2)
        val ring = ShortArray((barFrames + seam) * format.channelCount)
        var ringFilled = 0
        var ringPosition = 0
        var silentFrames = 0
        var looping = false
        var loopPosition = 0
        var loopFadeFrames = 0
        var framesMixed = 0L
        var framesSinceProgress = 0
        var completed = false
        @Volatile var started = false
        var gainOut = 1f
        var gainIn = 0f
    }

    @Volatile private var active: Mix? = null
    @Volatile var sinkLatencyMs: Long = 0L
    @Volatile private var positionFrames = 0L
    @Volatile var inputFrames = 0L
        private set

    fun armAndStart(config: ArmedMix) {
        val format = inputAudioFormat
        if (format.sampleRate <= 0 || config.mixDurationFrames <= 0L || config.incomingChannels <= 0) return
        val mix = Mix(config, format)
        val entry = AutoMixPlanner.computeDjFilterState(config.style, 0f, config.bassSwapPoint)
        mix.outgoing.prepare(entry.outLowShelfDb, entry.outHighPassHz)
        mix.incoming.prepare(entry.inLowShelfDb, entry.inHighPassHz)
        active = mix
    }

    fun cancelAndClear() {
        active = null
    }

    fun isMixing(): Boolean = active != null

    fun hasStarted(): Boolean = active?.started == true

    fun streamPositionMs(): Long = positionFrames * 1_000L / currentSampleRate().coerceAtLeast(1)

    fun startFrameFor(startMs: Long, playerPositionMs: Long): Long? {
        val leadMs = streamPositionMs() - playerPositionMs
        if (leadMs !in -MAX_LATE_MS..sinkLatencyMs + MAX_LEAD_MS) return null
        return (startMs * currentSampleRate() / 1_000L).takeIf { it >= positionFrames }
    }

    fun currentSampleRate(): Int = inputAudioFormat.sampleRate.coerceAtLeast(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        positionFrames = streamMetadata.positionOffsetUs * inputAudioFormat.sampleRate / C.MICROS_PER_SECOND
    }

    override fun onReset() {
        active = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        val mix = active
        val totalFrames = remaining / inputAudioFormat.bytesPerFrame
        val startFrame = positionFrames
        positionFrames += totalFrames
        inputFrames += totalFrames
        if (mix == null || mix.format != inputAudioFormat || !reachesStart(mix, startFrame, totalFrames)) {
            output.put(inputBuffer)
            output.flip()
            return
        }
        inputBuffer.order(ByteOrder.nativeOrder())
        val channels = mix.format.channelCount
        var frames = totalFrames
        if (!mix.started) {
            val leadFrames = ((mix.config.startFrame ?: startFrame) - startFrame).coerceAtLeast(0L).toInt()
            repeat(leadFrames * channels) { output.putShort(inputBuffer.short) }
            frames -= leadFrames
            mix.started = true
        }
        while (frames > 0) {
            val block = min(frames, BLOCK_FRAMES)
            process(mix, inputBuffer, output, block)
            frames -= block
        }
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    private fun reachesStart(mix: Mix, position: Long, frames: Int): Boolean {
        val target = mix.config.startFrame ?: return true
        if (mix.started) return true
        if (position - target > MAX_LATE_MS * mix.format.sampleRate / 1_000L) {
            active = null
            return false
        }
        return target < position + frames
    }

    private fun process(mix: Mix, source: ByteBuffer, output: ByteBuffer, frames: Int) {
        val config = mix.config
        val channels = mix.format.channelCount
        val rate = mix.format.sampleRate
        val progress = (mix.framesMixed.toFloat() / config.mixDurationFrames).coerceIn(0f, 1f)

        readOutgoing(mix, source, frames, progress)

        val incoming = mix.incoming.input
        incoming.clear()
        val available = config.incomingPcm.size / config.incomingChannels
        for (frame in 0 until frames) {
            val position = mix.framesMixed + frame
            for (channel in 0 until channels) {
                val sample = if (position < available) {
                    config.incomingPcm[position.toInt() * config.incomingChannels + min(channel, config.incomingChannels - 1)]
                } else {
                    0
                }
                incoming.putShort(sample)
            }
        }

        val state = AutoMixPlanner.computeDjFilterState(config.style, progress, config.bassSwapPoint)
        mix.outgoing.filter.setTransitionState(state.outLowShelfDb, state.outHighPassHz)
        mix.incoming.filter.setTransitionState(state.inLowShelfDb, state.inHighPassHz)
        val (targetOut, equalPowerIn) = AutoMixPlanner.computeEqualPowerGains(progress)
        val targetIn = equalPowerIn * AutoMixPlanner.computeIncomingTrim(config.incomingGainTrim, progress)
        val outFiltered = mix.outgoing.filtered()
        val inFiltered = mix.incoming.filtered()
        for (frame in 0 until frames) {
            val step = (frame + 1f) / frames
            val gainOut = mix.gainOut + (targetOut - mix.gainOut) * step
            val gainIn = mix.gainIn + (targetIn - mix.gainIn) * step
            for (channel in 0 until channels) {
                val value = outFiltered.short * gainOut + inFiltered.short * gainIn
                output.putShort(value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
        }
        mix.gainOut = targetOut
        mix.gainIn = targetIn
        mix.framesMixed += frames

        mix.framesSinceProgress += frames
        if (mix.framesSinceProgress >= rate / 25 && !mix.completed) {
            mix.framesSinceProgress = 0
            config.onProgress?.invoke(progress)
        }
        if (!mix.completed && mix.framesMixed >= config.mixDurationFrames) {
            mix.completed = true
            config.onCompleted?.invoke()
        }
    }

    private fun readOutgoing(mix: Mix, source: ByteBuffer, frames: Int, progress: Float) {
        val channels = mix.format.channelCount
        val target = mix.outgoing.input
        target.clear()
        val start = source.position()
        var energy = 0.0
        for (i in 0 until frames * channels) {
            val sample = source.getShort(start + i * 2) / 32768.0
            energy += sample * sample
        }
        val silent = sqrt(energy / (frames * channels)) < SILENCE_RMS
        val ringFrames = mix.ring.size / channels
        if (ringFrames > 0 && !mix.looping) {
            if (silent) {
                mix.silentFrames += frames
                if (mix.silentFrames >= mix.format.sampleRate * SILENCE_MS / 1000 &&
                    mix.ringFilled >= ringFrames && progress < 0.92f
                ) {
                    mix.looping = true
                    mix.loopPosition = mix.silentFrames - frames + mix.seam
                }
            } else {
                repeat(min(mix.silentFrames, ringFrames)) {
                    mix.ring.fill(0, mix.ringPosition * channels, (mix.ringPosition + 1) * channels)
                    mix.ringPosition = (mix.ringPosition + 1) % ringFrames
                }
                mix.silentFrames = 0
                for (frame in 0 until frames) {
                    for (channel in 0 until channels) {
                        mix.ring[mix.ringPosition * channels + channel] =
                            source.getShort(start + (frame * channels + channel) * 2)
                    }
                    mix.ringPosition = (mix.ringPosition + 1) % ringFrames
                }
                mix.ringFilled = min(ringFrames, mix.ringFilled + frames)
            }
        }
        if (mix.looping) {
            val seam = mix.seam
            val length = mix.barFrames
            for (frame in 0 until frames) {
                val at = mix.loopPosition % length
                val fade = if (mix.loopFadeFrames < seam) mix.loopFadeFrames++.toDouble() / seam else 1.0
                for (channel in 0 until channels) {
                    var value = ringSample(mix, at, channel).toDouble()
                    if (at < seam) {
                        val angle = at.toDouble() / seam * PI / 2
                        value = value * sin(angle) + ringSample(mix, length + at, channel) * cos(angle)
                    }
                    target.putShort(
                        (value * fade).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    )
                }
                mix.loopPosition = at + 1
            }
        } else {
            for (i in 0 until frames * channels) target.putShort(source.getShort(start + i * 2))
        }
        source.position(start + frames * channels * 2)
    }

    private fun ringSample(mix: Mix, frame: Int, channel: Int): Short {
        val channels = mix.format.channelCount
        val ringFrames = mix.ring.size / channels
        return mix.ring[(mix.ringPosition + frame) % ringFrames * channels + channel]
    }

    private companion object {
        const val BLOCK_FRAMES = 64
        const val SILENCE_RMS = 0.002
        const val SILENCE_MS = 80
        const val SEAM_MS = 12
        const val MAX_LATE_MS = 200L
        const val MAX_LEAD_MS = 2_000L
    }
}

@UnstableApi
fun ExoPlayer.trackSinkLatency(processor: SingleClockMixAudioProcessor) {
    addAnalyticsListener(object : AnalyticsListener {
        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig
        ) {
            if (!Util.isEncodingLinearPcm(audioTrackConfig.encoding)) return
            val frameSize = Util.getPcmFrameSize(
                audioTrackConfig.encoding,
                Integer.bitCount(audioTrackConfig.channelConfig)
            )
            val bytesPerSecond = frameSize.toLong() * audioTrackConfig.sampleRate
            if (bytesPerSecond > 0L) processor.sinkLatencyMs = audioTrackConfig.bufferSize * 1000L / bytesPerSecond
        }
    })
}
