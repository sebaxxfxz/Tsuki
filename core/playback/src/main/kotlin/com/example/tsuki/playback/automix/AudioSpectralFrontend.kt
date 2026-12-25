package com.example.tsuki.playback.automix

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object AudioSpectralFrontend {

    const val BEAT_SAMPLE_RATE = 22_050
    const val BEAT_FFT = 1024
    const val BEAT_HOP = 441
    const val BEAT_FPS = 50f
    const val BEAT_BANDS = 128
    const val VOCAL_SAMPLE_RATE = 44_100
    const val VOCAL_FFT = 4096
    const val VOCAL_HOP = 1024
    const val VOCAL_BINS = VOCAL_FFT / 2 + 1

    private const val MEL_MIN_HZ = 30f
    private const val MEL_MAX_HZ = 11_000f
    private const val MEL_LINEAR_STEP = 200.0 / 3.0
    private const val MEL_BREAK_HZ = 1_000.0
    private const val MEL_BREAK = 15.0
    private val MEL_LOG_STEP = ln(6.4) / 27.0

    data class SpectrogramTensor(val data: FloatArray, val frames: Int, val bins: Int, val channels: Int)

    private class Twiddles(val cos: FloatArray, val sin: FloatArray)

    private class MelBand(val firstBin: Int, val weights: FloatArray)

    private val twiddles = ConcurrentHashMap<Int, Twiddles>()
    private val melBands: Array<MelBand> by lazy { buildMelBands() }

    fun fftInPlace(real: FloatArray, imag: FloatArray) {
        val n = real.size
        require(n > 1 && n and (n - 1) == 0 && imag.size == n)
        val table = twiddles.getOrPut(n) {
            Twiddles(
                FloatArray(n / 2) { cos(2.0 * PI * it / n).toFloat() },
                FloatArray(n / 2) { -sin(2.0 * PI * it / n).toFloat() }
            )
        }
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val re = real[i]
                real[i] = real[j]
                real[j] = re
                val im = imag[i]
                imag[i] = imag[j]
                imag[j] = im
            }
        }
        var half = 1
        while (half < n) {
            val stride = n / (half * 2)
            var start = 0
            while (start < n) {
                for (k in 0 until half) {
                    val wr = table.cos[k * stride]
                    val wi = table.sin[k * stride]
                    val a = start + k
                    val b = a + half
                    val tr = real[b] * wr - imag[b] * wi
                    val ti = real[b] * wi + imag[b] * wr
                    real[b] = real[a] - tr
                    imag[b] = imag[a] - ti
                    real[a] += tr
                    imag[a] += ti
                }
                start += half * 2
            }
            half *= 2
        }
    }

    fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        require(srcRate > 0 && dstRate > 0)
        if (srcRate == dstRate || input.isEmpty()) return input
        val source = smooth(input, (srcRate.toFloat() / dstRate).roundToInt())
        val size = (input.size.toLong() * dstRate / srcRate).toInt()
        val step = srcRate.toDouble() / dstRate
        return FloatArray(size) { i ->
            val position = i * step
            val index = position.toInt().coerceAtMost(source.size - 1)
            val next = min(index + 1, source.size - 1)
            source[index] + (source[next] - source[index]) * (position - index).toFloat()
        }
    }

    private fun smooth(input: FloatArray, width: Int): FloatArray {
        if (width < 2) return input
        val before = (width - 1) / 2
        return FloatArray(input.size) { i ->
            var sum = 0f
            for (k in 0 until width) sum += input[(i - before + k).coerceIn(0, input.size - 1)]
            sum / width
        }
    }

    internal fun hann(size: Int) = FloatArray(size) { (0.5 - 0.5 * cos(2.0 * PI * it / size)).toFloat() }

    private fun reflected(input: FloatArray, index: Int): Float = when {
        index < 0 -> input[-index]
        index >= input.size -> input[2 * (input.size - 1) - index]
        else -> input[index]
    }

    fun computeBeatLogMel(mono: FloatArray, sampleRate: Int): SpectrogramTensor? {
        if (sampleRate <= 0) return null
        val audio = resampleLinear(mono, sampleRate, BEAT_SAMPLE_RATE)
        if (audio.size <= BEAT_FFT) return null
        val frames = 1 + audio.size / BEAT_HOP
        val window = hann(BEAT_FFT)
        val normalization = 1f / sqrt(BEAT_FFT.toFloat())
        val real = FloatArray(BEAT_FFT)
        val imag = FloatArray(BEAT_FFT)
        val magnitude = FloatArray(BEAT_FFT / 2 + 1)
        val data = FloatArray(frames * BEAT_BANDS)
        for (frame in 0 until frames) {
            val start = frame * BEAT_HOP - BEAT_FFT / 2
            for (i in 0 until BEAT_FFT) {
                real[i] = reflected(audio, start + i) * window[i]
                imag[i] = 0f
            }
            fftInPlace(real, imag)
            for (bin in magnitude.indices) {
                magnitude[bin] = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]) * normalization
            }
            for (band in 0 until BEAT_BANDS) {
                val mel = melBands[band]
                var sum = 0f
                for (i in mel.weights.indices) sum += mel.weights[i] * magnitude[mel.firstBin + i]
                data[frame * BEAT_BANDS + band] = ln(1f + 1000f * sum)
            }
        }
        return SpectrogramTensor(data, frames, BEAT_BANDS, 1)
    }

    fun computeVocalMagnitudeStft(left: FloatArray, right: FloatArray, sampleRate: Int): SpectrogramTensor? {
        if (sampleRate <= 0 || left.size != right.size) return null
        val first = resampleLinear(left, sampleRate, VOCAL_SAMPLE_RATE)
        val second = if (right === left) first else resampleLinear(right, sampleRate, VOCAL_SAMPLE_RATE)
        if (first.size <= VOCAL_FFT) return null
        val frames = 1 + first.size / VOCAL_HOP
        val window = hann(VOCAL_FFT)
        val real = FloatArray(VOCAL_FFT)
        val imag = FloatArray(VOCAL_FFT)
        val data = FloatArray(2 * VOCAL_BINS * frames)
        for (frame in 0 until frames) {
            val start = frame * VOCAL_HOP - VOCAL_FFT / 2
            for (i in 0 until VOCAL_FFT) {
                real[i] = reflected(first, start + i) * window[i]
                imag[i] = reflected(second, start + i) * window[i]
            }
            fftInPlace(real, imag)
            for (bin in 0 until VOCAL_BINS) {
                val mirror = (VOCAL_FFT - bin) and (VOCAL_FFT - 1)
                val leftRe = (real[bin] + real[mirror]) * 0.5f
                val leftIm = (imag[bin] - imag[mirror]) * 0.5f
                val rightRe = (imag[bin] + imag[mirror]) * 0.5f
                val rightIm = (real[mirror] - real[bin]) * 0.5f
                data[bin * frames + frame] = sqrt(leftRe * leftRe + leftIm * leftIm)
                data[(VOCAL_BINS + bin) * frames + frame] = sqrt(rightRe * rightRe + rightIm * rightIm)
            }
        }
        return SpectrogramTensor(data, frames, VOCAL_BINS, 2)
    }

    fun vocalSamplesFor(frames: Int, sampleRate: Int): Int =
        ceil((frames - 0.5) * VOCAL_HOP * sampleRate / VOCAL_SAMPLE_RATE).toInt()

    fun fit(input: FloatArray, size: Int, fromEnd: Boolean): FloatArray = when {
        input.size == size -> input
        fromEnd && input.size > size -> input.copyOfRange(input.size - size, input.size)
        else -> input.copyOf(size)
    }

    private fun hzToMel(hz: Double) =
        if (hz < MEL_BREAK_HZ) hz / MEL_LINEAR_STEP else MEL_BREAK + ln(hz / MEL_BREAK_HZ) / MEL_LOG_STEP

    private fun melToHz(mel: Double) =
        if (mel < MEL_BREAK) mel * MEL_LINEAR_STEP else MEL_BREAK_HZ * exp((mel - MEL_BREAK) * MEL_LOG_STEP)

    private fun buildMelBands(): Array<MelBand> {
        val low = hzToMel(MEL_MIN_HZ.toDouble())
        val high = hzToMel(MEL_MAX_HZ.toDouble())
        val edges = DoubleArray(BEAT_BANDS + 2) { melToHz(low + (high - low) * it / (BEAT_BANDS + 1)) }
        val binHz = BEAT_SAMPLE_RATE.toDouble() / BEAT_FFT
        val bins = BEAT_FFT / 2 + 1
        return Array(BEAT_BANDS) { band ->
            val weights = FloatArray(bins) { bin ->
                val hz = bin * binHz
                val rising = (hz - edges[band]) / (edges[band + 1] - edges[band])
                val falling = (edges[band + 2] - hz) / (edges[band + 2] - edges[band + 1])
                max(0.0, min(rising, falling)).toFloat()
            }
            val first = weights.indexOfFirst { it > 0f }
            if (first < 0) {
                MelBand(0, FloatArray(0))
            } else {
                MelBand(first, weights.copyOfRange(first, weights.indexOfLast { it > 0f } + 1))
            }
        }
    }
}
