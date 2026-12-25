package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class DjTransitionFilterAudioProcessor : BaseAudioProcessor() {

    private data class Target(val lowShelfDb: Float, val highPassHz: Float, val gain: Float) {
        val bypass: Boolean get() = lowShelfDb == 0f && highPassHz <= BYPASS_HZ && gain == 1f
    }

    private class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private val z1 = DoubleArray(MAX_CHANNELS)
        private val z2 = DoubleArray(MAX_CHANNELS)

        fun set(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
            this.b0 = b0 / a0
            this.b1 = b1 / a0
            this.b2 = b2 / a0
            this.a1 = a1 / a0
            this.a2 = a2 / a0
        }

        fun process(channel: Int, input: Double): Double {
            val output = b0 * input + z1[channel]
            if (!output.isFinite()) {
                clear()
                return input
            }
            z1[channel] = b1 * input - a1 * output + z2[channel]
            z2[channel] = b2 * input - a2 * output
            return output
        }

        fun clear() {
            z1.fill(0.0)
            z2.fill(0.0)
        }
    }

    @Volatile private var target = BYPASS
    private var currentLowShelfDb = 0f
    private var currentHighPassHz = MIN_HIGH_PASS_HZ
    private var currentGain = 1f
    private var wet = 0f
    private var appliedLowShelfDb = Float.NaN
    private var appliedHighPassHz = Float.NaN
    private val lowShelf = Biquad()
    private val highPass = Biquad()

    fun setTransitionState(lowShelfDb: Float, highPassHz: Float, gainLinear: Float = 1f) {
        if (!lowShelfDb.isFinite() || !highPassHz.isFinite() || !gainLinear.isFinite()) return
        target = Target(
            lowShelfDb.coerceIn(-24f, 0f),
            highPassHz.coerceIn(MIN_HIGH_PASS_HZ, 1_400f),
            gainLinear.coerceIn(0.5f, 1.6f)
        )
    }

    fun resetBypass() {
        target = BYPASS
    }

    fun isBypassed(): Boolean = target.bypass && wet == 0f && currentGain == 1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..MAX_CHANNELS) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        val snapshot = target
        currentLowShelfDb = snapshot.lowShelfDb
        currentHighPassHz = snapshot.highPassHz
        currentGain = snapshot.gain
        wet = if (snapshot.bypass) 0f else 1f
        appliedLowShelfDb = Float.NaN
        appliedHighPassHz = Float.NaN
        lowShelf.clear()
        highPass.clear()
    }

    override fun onReset() {
        target = BYPASS
        onFlush()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        if (isBypassed()) {
            output.put(inputBuffer)
            output.flip()
            return
        }
        inputBuffer.order(ByteOrder.nativeOrder())
        val channels = inputAudioFormat.channelCount
        var frames = remaining / (2 * channels)
        while (frames > 0) {
            val block = min(frames, BLOCK_FRAMES)
            advance()
            repeat(block) {
                for (channel in 0 until channels) {
                    val dry = inputBuffer.short.toDouble()
                    val filtered = highPass.process(channel, lowShelf.process(channel, dry))
                    val mixed = (dry + wet * (filtered - dry)) * currentGain
                    val sample = mixed.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    output.putShort(sample.toShort())
                }
            }
            frames -= block
        }
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    private fun advance() {
        val goal = target
        val wasDry = wet == 0f
        wet = approach(wet, if (goal.bypass) 0f else 1f, FILTER_RATE, 0.001f)
        currentLowShelfDb = approach(currentLowShelfDb, goal.lowShelfDb, FILTER_RATE, 0.01f)
        currentHighPassHz = approach(currentHighPassHz, goal.highPassHz, FILTER_RATE, 0.05f)
        currentGain = approach(currentGain, goal.gain, GAIN_RATE, 0.0005f)
        if (wasDry) {
            lowShelf.clear()
            highPass.clear()
        }
        if (!(abs(currentLowShelfDb - appliedLowShelfDb) <= COEFFICIENT_DELTA)) {
            appliedLowShelfDb = currentLowShelfDb
            updateLowShelf()
        }
        if (!(abs(currentHighPassHz - appliedHighPassHz) <= COEFFICIENT_DELTA)) {
            appliedHighPassHz = currentHighPassHz
            updateHighPass()
        }
    }

    private fun approach(current: Float, goal: Float, rate: Float, snap: Float): Float {
        val next = current + (goal - current) * rate
        return if (abs(goal - next) <= snap) goal else next
    }

    private fun updateLowShelf() {
        val a = 10.0.pow(appliedLowShelfDb / 40.0)
        val omega = 2.0 * PI * LOW_SHELF_HZ / inputAudioFormat.sampleRate
        val cosine = cos(omega)
        val slope = 2.0 * sqrt(a) * sin(omega) / 2.0 * sqrt(2.0)
        lowShelf.set(
            b0 = a * ((a + 1) - (a - 1) * cosine + slope),
            b1 = 2 * a * ((a - 1) - (a + 1) * cosine),
            b2 = a * ((a + 1) - (a - 1) * cosine - slope),
            a0 = (a + 1) + (a - 1) * cosine + slope,
            a1 = -2 * ((a - 1) + (a + 1) * cosine),
            a2 = (a + 1) + (a - 1) * cosine - slope
        )
    }

    private fun updateHighPass() {
        val frequency = min(appliedHighPassHz.toDouble(), inputAudioFormat.sampleRate * 0.45)
        val omega = 2.0 * PI * frequency / inputAudioFormat.sampleRate
        val cosine = cos(omega)
        val alpha = sin(omega) / (2.0 * HIGH_PASS_Q)
        highPass.set(
            b0 = (1 + cosine) / 2,
            b1 = -(1 + cosine),
            b2 = (1 + cosine) / 2,
            a0 = 1 + alpha,
            a1 = -2 * cosine,
            a2 = 1 - alpha
        )
    }

    private companion object {
        const val MAX_CHANNELS = 2
        const val BLOCK_FRAMES = 8
        const val LOW_SHELF_HZ = 220.0
        const val HIGH_PASS_Q = 0.707
        const val MIN_HIGH_PASS_HZ = 20f
        const val BYPASS_HZ = 25f
        const val COEFFICIENT_DELTA = 0.05f
        const val FILTER_RATE = 0.00625f
        const val GAIN_RATE = 0.0005f
        val BYPASS = Target(0f, MIN_HIGH_PASS_HZ, 1f)
    }
}
