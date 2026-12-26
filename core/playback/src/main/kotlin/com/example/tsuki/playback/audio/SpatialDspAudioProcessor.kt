package com.example.tsuki.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

@UnstableApi
class SpatialDspAudioProcessor(
    private val config: () -> SpatialDspConfig = { if (DspBypass.active) DspBypass.neutralSpatial else SpatialDspSettings.config }
) : BaseAudioProcessor() {

    private class Comb(size: Int) {
        private val buffer = FloatArray(size)
        private var index = 0
        private var damped = 0f

        fun process(input: Float): Float {
            val output = buffer[index]
            damped = output * (1f - COMB_DAMP) + damped * COMB_DAMP
            buffer[index] = input + damped * COMB_FEEDBACK
            if (++index == buffer.size) index = 0
            return output
        }

        fun clear() {
            buffer.fill(0f)
            damped = 0f
        }
    }

    private class AllPass(size: Int) {
        private val buffer = FloatArray(size)
        private var index = 0

        fun process(input: Float): Float {
            val delayed = buffer[index]
            buffer[index] = input + delayed * 0.5f
            if (++index == buffer.size) index = 0
            return delayed - input
        }

        fun clear() = buffer.fill(0f)
    }

    private class Reverb(rate: Int, spread: Int) {
        private val combs = Array(COMB_SIZES.size) { Comb(scaled(COMB_SIZES[it] + spread, rate)) }
        private val allPasses = Array(ALL_PASS_SIZES.size) { AllPass(scaled(ALL_PASS_SIZES[it] + spread, rate)) }

        fun process(input: Float): Float {
            var sum = 0f
            for (comb in combs) sum += comb.process(input)
            for (allPass in allPasses) sum = allPass.process(sum)
            return sum
        }

        fun clear() {
            for (comb in combs) comb.clear()
            for (allPass in allPasses) allPass.clear()
        }

        private fun scaled(size: Int, rate: Int): Int = (size.toLong() * rate / 44_100L).toInt().coerceAtLeast(1)
    }

    private var preparedRate = 0
    private var smoothing = 1f
    private var crossfeedCoef = 0f
    private var vocalHighPassCoef = 0f
    private var vocalLowPassCoef = 0f
    private var lfoStep = 0.0
    private var delayLeft = FloatArray(1)
    private var delayRight = FloatArray(1)
    private var reverbLeft: Reverb? = null
    private var reverbRight: Reverb? = null

    private var crossfeed = 0f
    private var width = SpatialDspConfig.NEUTRAL_WIDTH
    private var reverb = 0f
    private var eightD = 0f
    private var vocalReduce = 0f

    private var delayIndex = 0
    private var crossfeedLowLeft = 0f
    private var crossfeedLowRight = 0f
    private var vocalLow = 0f
    private var vocalBand = 0f
    private var lfoPhase = 0.0
    private var stateDirty = false
    private var reverbDirty = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val rate = inputAudioFormat.sampleRate
        if (rate > 0 && rate != preparedRate) prepare(rate)
        clearState()
        clearReverb()
        snapTo(config())
    }

    override fun onReset() {
        preparedRate = 0
        delayLeft = FloatArray(1)
        delayRight = FloatArray(1)
        reverbLeft = null
        reverbRight = null
        lfoPhase = 0.0
        clearState()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        val target = config()
        if (!target.isActive && isSettledNeutral()) {
            if (stateDirty) clearState()
            if (reverbDirty) clearReverb()
            snapTo(target)
            output.put(inputBuffer)
            output.flip()
            return
        }
        stateDirty = true
        inputBuffer.order(ByteOrder.nativeOrder())
        while (inputBuffer.remaining() >= FRAME_BYTES) {
            processFrame(inputBuffer.short / 32768f, inputBuffer.short / 32768f, target, output)
        }
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    private fun processFrame(inputLeft: Float, inputRight: Float, target: SpatialDspConfig, output: ByteBuffer) {
        crossfeed += (target.crossfeed - crossfeed) * smoothing
        width += (target.stereoWidth - width) * smoothing
        reverb += (target.reverb - reverb) * smoothing
        eightD += ((if (target.eightD) 1f else 0f) - eightD) * smoothing
        vocalReduce += (target.vocalReduce - vocalReduce) * smoothing

        val center = (inputLeft + inputRight) * 0.5f
        vocalLow += (center - vocalLow) * vocalHighPassCoef
        vocalBand += (center - vocalLow - vocalBand) * vocalLowPassCoef

        val mid = center - vocalBand * vocalReduce
        val side = (inputLeft - inputRight) * 0.5f * width
        var left = mid + side
        var right = mid - side

        val delayedLeft = delayLeft[delayIndex]
        val delayedRight = delayRight[delayIndex]
        delayLeft[delayIndex] = left
        delayRight[delayIndex] = right
        if (++delayIndex == delayLeft.size) delayIndex = 0
        crossfeedLowLeft += (delayedLeft - crossfeedLowLeft) * crossfeedCoef
        crossfeedLowRight += (delayedRight - crossfeedLowRight) * crossfeedCoef
        val bleed = crossfeed * MAX_BLEED
        val normalize = 1f / (1f + bleed)
        left = (left + crossfeedLowRight * bleed) * normalize
        right = (right + crossfeedLowLeft * bleed) * normalize

        if (eightD > SETTLED) {
            lfoPhase += lfoStep
            if (lfoPhase >= TWO_PI) lfoPhase -= TWO_PI
            val pan = sin(lfoPhase).toFloat() * EIGHT_D_DEPTH * eightD
            val average = (left + right) * 0.5f
            val blend = 0.5f * eightD
            left = (left + (average - left) * blend) * sqrt(1f - pan)
            right = (right + (average - right) * blend) * sqrt(1f + pan)
        }

        val wet = reverb * REVERB_WET + eightD * EIGHT_D_WET
        if (wet > SETTLED) {
            reverbDirty = true
            val feed = (left + right) * REVERB_INPUT + ANTI_DENORMAL
            left += (reverbLeft?.process(feed) ?: 0f) * wet
            right += (reverbRight?.process(feed) ?: 0f) * wet
        }

        output.putShort(toPcm16(left))
        output.putShort(toPcm16(right))
    }

    private fun toPcm16(value: Float): Short {
        val magnitude = abs(value)
        val limited = if (magnitude <= LIMIT_KNEE) {
            value
        } else {
            sign(value) * (LIMIT_KNEE + (1f - LIMIT_KNEE) * tanh((magnitude - LIMIT_KNEE) / (1f - LIMIT_KNEE)))
        }
        return (limited * 32768f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun prepare(rate: Int) {
        preparedRate = rate
        smoothing = onePole(SMOOTHING_HZ, rate)
        crossfeedCoef = onePole(700.0, rate)
        vocalHighPassCoef = onePole(300.0, rate)
        vocalLowPassCoef = onePole(3_500.0, rate)
        lfoStep = TWO_PI * EIGHT_D_HZ / rate
        val delayFrames = (rate * CROSSFEED_DELAY_SECONDS).roundToInt().coerceAtLeast(1)
        delayLeft = FloatArray(delayFrames)
        delayRight = FloatArray(delayFrames)
        reverbLeft = Reverb(rate, 0)
        reverbRight = Reverb(rate, STEREO_SPREAD)
    }

    private fun onePole(hz: Double, rate: Int): Float = (1.0 - exp(-TWO_PI * hz / rate)).toFloat()

    private fun isSettledNeutral(): Boolean =
        crossfeed < SETTLED && abs(width - SpatialDspConfig.NEUTRAL_WIDTH) < SETTLED && reverb < SETTLED &&
            eightD < SETTLED && vocalReduce < SETTLED

    private fun snapTo(target: SpatialDspConfig) {
        crossfeed = target.crossfeed
        width = target.stereoWidth
        reverb = target.reverb
        eightD = if (target.eightD) 1f else 0f
        vocalReduce = target.vocalReduce
    }

    private fun clearState() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        crossfeedLowLeft = 0f
        crossfeedLowRight = 0f
        vocalLow = 0f
        vocalBand = 0f
        stateDirty = false
    }

    private fun clearReverb() {
        reverbLeft?.clear()
        reverbRight?.clear()
        reverbDirty = false
    }

    private companion object {
        const val FRAME_BYTES = 4
        const val TWO_PI = 2.0 * PI
        const val SETTLED = 0.0005f
        const val SMOOTHING_HZ = 8.0
        const val MAX_BLEED = 0.5f
        const val CROSSFEED_DELAY_SECONDS = 0.00025
        const val EIGHT_D_HZ = 0.1
        const val EIGHT_D_DEPTH = 0.9f
        const val EIGHT_D_WET = 0.35f
        const val REVERB_WET = 1.2f
        const val REVERB_INPUT = 0.03f
        const val ANTI_DENORMAL = 1e-20f
        const val COMB_FEEDBACK = 0.84f
        const val COMB_DAMP = 0.2f
        const val STEREO_SPREAD = 23
        const val LIMIT_KNEE = 0.9f
        val COMB_SIZES = intArrayOf(1_116, 1_188, 1_277, 1_356)
        val ALL_PASS_SIZES = intArrayOf(556, 441)
    }
}
