package com.example.tsuki.playback.automix

import kotlin.math.max
import kotlin.math.sqrt

object AutoMixAnalyzer {

    private const val FRAMES_PER_SECOND = 50
    private const val FRAME_DURATION_MS = 20L

    fun analyzePcmMono(
        samples: ShortArray,
        sampleRate: Int,
        segmentOffsetMs: Long,
        isOutro: Boolean
    ): AutoMixTrackFeatures {
        val hop = sampleRate / FRAMES_PER_SECOND
        val frames = if (hop > 0) samples.size / hop else 0
        if (frames == 0) return AutoMixTrackFeatures(null, 0f, 0L, 0L)
        val rms = FloatArray(frames) { frame ->
            var sum = 0.0
            for (i in frame * hop until (frame + 1) * hop) {
                val value = samples[i] / 32768.0
                sum += value * value
            }
            sqrt(sum / hop).toFloat()
        }
        val onset = FloatArray(frames) { max(0f, rms[it] - if (it > 0) rms[it - 1] else 0f) }
        val (bpm, confidence) = estimateTempo(onset)
        return AutoMixTrackFeatures(
            bpm = bpm,
            bpmConfidence = confidence,
            outroDropMs = if (isOutro) findOutroDrop(rms, segmentOffsetMs) else 0L,
            introBeatMs = if (isOutro) 0L else findIntroBeat(onset, segmentOffsetMs)
        )
    }

    private fun estimateTempo(onset: FloatArray): Pair<Float?, Float> {
        val lagMin = FRAMES_PER_SECOND * 60 / 180
        val lagMax = FRAMES_PER_SECOND * 60 / 60
        val size = onset.size
        if (size < lagMax * 2) return null to 0f
        val mean = onset.average().toFloat()
        val signal = FloatArray(size) { i ->
            val previous = if (i > 0) onset[i - 1] else 0f
            val next = if (i < size - 1) onset[i + 1] else 0f
            0.25f * previous + 0.5f * onset[i] + 0.25f * next - mean
        }
        val energy = signal.fold(0.0) { acc, v -> acc + v * v } / size
        if (energy <= 1e-10) return null to 0f
        val first = lagMin - 1
        val correlation = DoubleArray(lagMax - first + 2) { index ->
            val lag = first + index
            var sum = 0.0
            for (i in 0 until size - lag) sum += signal[i] * signal[i + lag]
            sum / (size - lag) / energy
        }
        val inner = 1..correlation.size - 2
        val peaks = inner.filter {
            correlation[it] >= correlation[it - 1] && correlation[it] >= correlation[it + 1]
        }
        val highest = peaks.maxOfOrNull { correlation[it] } ?: return null to 0f
        if (highest <= 0.0) return null to 0f
        val best = peaks.first { correlation[it] >= highest * 0.9 }
        val left = correlation[best - 1]
        val center = correlation[best]
        val right = correlation[best + 1]
        val curvature = left - 2 * center + right
        val shift = if (curvature < 0.0) (0.5 * (left - right) / curvature).coerceIn(-0.5, 0.5) else 0.0
        val bpm = (FRAMES_PER_SECOND * 60 / (first + best + shift)).toFloat().coerceIn(60f, 180f)
        val average = inner.sumOf { correlation[it] } / (correlation.size - 2)
        return bpm to (center - average).toFloat().coerceIn(0f, 1f)
    }

    private fun findOutroDrop(rms: FloatArray, segmentOffsetMs: Long): Long {
        val threshold = rms.sorted()[rms.size / 2] * 0.35f
        val sustain = FRAMES_PER_SECOND / 2
        var drop = -1
        var quietRun = 0
        var loudBefore = false
        for (i in rms.indices) {
            if (rms[i] < threshold) {
                quietRun++
                if (quietRun == sustain && loudBefore) drop = i - sustain + 1
            } else {
                quietRun = 0
                loudBefore = true
            }
        }
        if (drop < 0) return 0L
        val end = segmentOffsetMs + rms.size * FRAME_DURATION_MS
        val earliest = (end - 16_000L).coerceAtLeast(0L)
        val latest = (end - 4_000L).coerceAtLeast(earliest)
        return (segmentOffsetMs + drop * FRAME_DURATION_MS).coerceIn(earliest, latest)
    }

    private fun findIntroBeat(onset: FloatArray, segmentOffsetMs: Long): Long {
        val window = minOf(onset.size, FRAMES_PER_SECOND * 10)
        var peak = 0f
        for (i in 0 until window) peak = max(peak, onset[i])
        if (peak <= 0f) return 0L
        val index = (0 until window).first { onset[it] >= peak * 0.4f }
        return (segmentOffsetMs + index * FRAME_DURATION_MS).coerceIn(0L, 10_000L)
    }
}
