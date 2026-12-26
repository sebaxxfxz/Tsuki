package com.example.tsuki.playback.audio

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import java.nio.ByteBuffer

@UnstableApi
class SafeSonicAudioProcessor(
    private val delegate: SonicAudioProcessor = SonicAudioProcessor()
) : AudioProcessor {

    private var endOfStreamQueued = false
    private var forcedEnded = false

    fun setSpeed(speed: Float) {
        delegate.setSpeed(speed)
    }

    fun setPitch(pitch: Float) {
        delegate.setPitch(pitch)
    }

    fun getMediaDuration(playoutDuration: Long): Long = delegate.getMediaDuration(playoutDuration)

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return delegate.configure(inputAudioFormat)
    }

    override fun isActive(): Boolean = delegate.isActive()

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (endOfStreamQueued || forcedEnded) return
        try {
            delegate.queueInput(inputBuffer)
        } catch (_: ArrayIndexOutOfBoundsException) {
            delegate.flush(AudioProcessor.StreamMetadata.DEFAULT)
        }
    }

    override fun queueEndOfStream() {
        if (endOfStreamQueued) return
        endOfStreamQueued = true
        try {
            delegate.queueEndOfStream()
        } catch (_: ArrayIndexOutOfBoundsException) {
            delegate.flush(AudioProcessor.StreamMetadata.DEFAULT)
            forcedEnded = true
        }
    }

    override fun getOutput(): ByteBuffer {
        if (forcedEnded) return AudioProcessor.EMPTY_BUFFER
        val out = try {
            delegate.getOutput()
        } catch (_: ArrayIndexOutOfBoundsException) {
            delegate.flush(AudioProcessor.StreamMetadata.DEFAULT)
            forcedEnded = true
            return AudioProcessor.EMPTY_BUFFER
        }
        if (endOfStreamQueued && !out.hasRemaining()) {
            forcedEnded = true
        }
        return out
    }

    override fun isEnded(): Boolean = forcedEnded || delegate.isEnded()

    @Deprecated("Deprecated in Java")
    override fun flush() = flush(AudioProcessor.StreamMetadata.DEFAULT)

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
        endOfStreamQueued = false
        forcedEnded = false
        delegate.flush(streamMetadata)
    }

    override fun reset() {
        endOfStreamQueued = false
        forcedEnded = false
        delegate.reset()
    }
}

@UnstableApi
class SafeAudioProcessorChain(
    customProcessors: Array<AudioProcessor>
) : AudioProcessorChain {

    private val silenceSkipping = SilenceSkippingAudioProcessor()
    private val sonic = SafeSonicAudioProcessor()
    private val processors: Array<AudioProcessor> = arrayOf(*customProcessors, silenceSkipping, sonic)

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        sonic.setSpeed(playbackParameters.speed)
        sonic.setPitch(playbackParameters.pitch)
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        silenceSkipping.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long {
        return if (sonic.isActive()) sonic.getMediaDuration(playoutDuration) else playoutDuration
    }

    override fun getSkippedOutputFrameCount(): Long = silenceSkipping.skippedFrames
}
