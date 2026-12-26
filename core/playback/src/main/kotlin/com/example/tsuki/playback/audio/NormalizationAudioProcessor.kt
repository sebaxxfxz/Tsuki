package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

@UnstableApi
class NormalizationAudioProcessor(
    private val gain: () -> Float = { if (DspBypass.active) 1f else NormalizationAudioGain.gain }
) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val output = replaceOutputBuffer(remaining)
        val currentGain = gain()

        if (currentGain == 1f) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        while (inputBuffer.remaining() >= 2) {
            val sample = inputBuffer.short
            val processed = if (currentGain < 1f) {
                (sample * currentGain).toInt().toShort()
            } else {
                normalizationBoostPcm16(sample, currentGain)
            }
            output.putShort(processed)
        }
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }
        output.flip()
    }

    private fun normalizationBoostPcm16(sample: Short, gain: Float): Short {
        if (gain <= 1f) return sample
        val boosted = sample / 32768.0 * gain
        val magnitude = abs(boosted)
        val limited = if (magnitude <= 0.9) boosted else sign(boosted) * (0.9 + 0.1 * tanh((magnitude - 0.9) / 0.1))
        return (limited * 32768.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}
