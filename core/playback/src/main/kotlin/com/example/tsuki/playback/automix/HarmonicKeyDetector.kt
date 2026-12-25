package com.example.tsuki.playback.automix

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object HarmonicKeyDetector {

    private const val FFT = 4096
    private const val HOP = 2048
    private const val ANALYSIS_RATE = 11_025
    private const val MIN_HZ = 65f
    private const val MAX_HZ = 2_000f

    private val MAJOR = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
    private val MINOR = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)

    data class KeyResult(val camelot: String, val confidence: Float)

    fun detectKey(mono: FloatArray, sampleRate: Int): KeyResult? {
        if (sampleRate <= 0) return null
        val rate = min(sampleRate, ANALYSIS_RATE)
        val audio = AudioSpectralFrontend.resampleLinear(mono, sampleRate, rate)
        if (audio.size < FFT) return null
        val chroma = chroma(audio, rate)
        if (chroma.sum() <= 1e-3f) return null
        val scores = (0 until 24).map { index ->
            val tonic = index % 12
            val profile = if (index < 12) MAJOR else MINOR
            index to correlation(chroma, profile, tonic)
        }.sortedByDescending { it.second }
        val (index, best) = scores[0]
        if (!best.isFinite() || best <= 0f) return null
        return KeyResult(camelot(index % 12, index < 12), (best - scores[1].second).coerceIn(0f, 1f))
    }

    private fun chroma(audio: FloatArray, rate: Int): FloatArray {
        val binHz = rate.toFloat() / FFT
        val firstBin = (MIN_HZ / binHz).toInt().coerceAtLeast(1)
        val lastBin = (MAX_HZ / binHz).toInt().coerceAtMost(FFT / 2 - 1)
        val pitchClass = IntArray(lastBin + 1) { bin ->
            if (bin < firstBin) 0 else (69 + 12 * log2(bin * binHz / 440f)).roundToInt().mod(12)
        }
        val window = AudioSpectralFrontend.hann(FFT)
        val real = FloatArray(FFT)
        val imag = FloatArray(FFT)
        val magnitude = FloatArray(lastBin + 2)
        val chroma = FloatArray(12)
        for (start in 0..audio.size - FFT step HOP) {
            for (i in 0 until FFT) {
                real[i] = audio[start + i] * window[i]
                imag[i] = 0f
            }
            AudioSpectralFrontend.fftInPlace(real, imag)
            for (bin in firstBin - 1..lastBin + 1) {
                magnitude[bin] = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
            }
            for (bin in firstBin..lastBin) {
                if (magnitude[bin] >= magnitude[bin - 1] && magnitude[bin] > magnitude[bin + 1]) {
                    chroma[pitchClass[bin]] += magnitude[bin]
                }
            }
        }
        return chroma
    }

    private fun correlation(chroma: FloatArray, profile: FloatArray, tonic: Int): Float {
        val chromaMean = chroma.average()
        val profileMean = profile.average()
        var product = 0.0
        var chromaEnergy = 0.0
        var profileEnergy = 0.0
        for (i in 0 until 12) {
            val x = chroma[(tonic + i) % 12] - chromaMean
            val y = profile[i] - profileMean
            product += x * y
            chromaEnergy += x * x
            profileEnergy += y * y
        }
        val scale = sqrt(chromaEnergy * profileEnergy)
        return if (scale > 0.0) (product / scale).toFloat() else 0f
    }

    private fun camelot(tonic: Int, major: Boolean): String {
        val relativeMajor = if (major) tonic else (tonic + 3) % 12
        return "${(relativeMajor * 7 + 7) % 12 + 1}${if (major) 'B' else 'A'}"
    }

    fun camelotDistance(a: String?, b: String?): Int {
        val (firstHour, firstMode) = parse(a) ?: return Int.MAX_VALUE
        val (secondHour, secondMode) = parse(b) ?: return Int.MAX_VALUE
        val direct = abs(firstHour - secondHour)
        val hours = min(direct, 12 - direct)
        return if (firstMode == secondMode) hours else hours + 1
    }

    private fun parse(key: String?): Pair<Int, Char>? {
        val mode = key?.lastOrNull()?.takeIf { it == 'A' || it == 'B' } ?: return null
        val hour = key.dropLast(1).toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        return hour to mode
    }
}
