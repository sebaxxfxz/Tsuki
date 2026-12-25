package com.example.tsuki.playback.automix

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

object NeuralPostProcessor {

    private const val BEAT_THRESHOLD = 0.5f
    private const val DOWNBEAT_THRESHOLD = 0.45f
    private const val BEAT_GAP_MS = 70f
    private const val DOWNBEAT_GAP_MS = 250f
    private const val SNAP_MS = 40L
    private const val VOCAL_LOW_HZ = 180f
    private const val VOCAL_HIGH_HZ = 4_500f
    private const val VOCAL_ENTER = 0.28f
    private const val VOCAL_EXIT = 0.18f
    private const val VOCAL_SMOOTH_SECONDS = 0.35f
    private const val AUDIBLE_BLOCK_MS = 50
    private const val AUDIBLE_RMS = 0.004f

    data class BeatGridResult(
        val bpm: Float?,
        val confidence: Float,
        val beatsMs: List<Long>,
        val downbeatsMs: List<Long>
    )

    data class VocalBoundaryResult(val lastVocalEndMs: Long?, val firstVocalStartMs: Long?)

    data class AudibleStats(val audibleStartMs: Long, val audibleEndMs: Long, val loudnessDb: Float?)

    private class Peak(val frame: Float, val score: Float)

    fun extractBeatGrid(
        beatLogits: FloatArray,
        downbeatLogits: FloatArray,
        fps: Float = 50f,
        offsetMs: Long = 0L
    ): BeatGridResult {
        val frameMs = 1000f / fps
        val beatPeaks = pickPeaks(beatLogits, BEAT_THRESHOLD, BEAT_GAP_MS / frameMs)
        val beats = beatPeaks.map { offsetMs + (it.frame * frameMs).roundToLong() }
        val downbeats = pickPeaks(downbeatLogits, DOWNBEAT_THRESHOLD, DOWNBEAT_GAP_MS / frameMs)
            .map { offsetMs + (it.frame * frameMs).roundToLong() }
            .map { time -> beats.minByOrNull { abs(it - time) }?.takeIf { abs(it - time) <= SNAP_MS } ?: time }
            .distinct()
        val intervals = beats.zipWithNext { a, b -> (b - a).toFloat() }
        if (intervals.size < 3) return BeatGridResult(null, 0f, beats, downbeats)
        val median = intervals.sorted()[intervals.size / 2]
        val steady = intervals.filter { abs(it - median) <= median * 0.12f }
        var bpm = 60_000f / steady.average().toFloat()
        while (bpm < 60f) bpm *= 2f
        while (bpm > 180f) bpm /= 2f
        val probability = beatPeaks.map { it.score }.average().toFloat()
        val confidence = (steady.size.toFloat() / intervals.size * probability).coerceIn(0f, 1f)
        return BeatGridResult(bpm, confidence, beats, downbeats)
    }

    private fun pickPeaks(logits: FloatArray, threshold: Float, minGap: Float): List<Peak> {
        val probabilities = FloatArray(logits.size) { 1f / (1f + exp(-logits[it])) }
        val kept = mutableListOf<Int>()
        probabilities.indices.filter { i ->
            probabilities[i] >= threshold &&
                (i == 0 || logits[i] > logits[i - 1]) &&
                (i == logits.size - 1 || logits[i] >= logits[i + 1])
        }.sortedByDescending { logits[it] }.forEach { candidate ->
            if (kept.none { abs(it - candidate) < minGap }) kept += candidate
        }
        return kept.sorted().map { i ->
            if (i == 0 || i == probabilities.size - 1) return@map Peak(i.toFloat(), probabilities[i])
            val left = probabilities[i - 1]
            val right = probabilities[i + 1]
            val curvature = left - 2f * probabilities[i] + right
            val shift = if (curvature < 0f) (0.5f * (left - right) / curvature).coerceIn(-0.5f, 0.5f) else 0f
            Peak(i + shift, probabilities[i])
        }
    }

    fun extractVocalBoundaries(
        vocalMag: FloatArray,
        mixMag: FloatArray,
        frames: Int,
        bins: Int,
        fps: Float,
        offsetMs: Long,
        isOutro: Boolean
    ): VocalBoundaryResult {
        val none = VocalBoundaryResult(null, null)
        if (frames <= 0 || bins <= 1 || fps <= 0f || vocalMag.size != mixMag.size) return none
        val channels = mixMag.size / (frames * bins)
        if (channels == 0) return none
        val binHz = AudioSpectralFrontend.VOCAL_SAMPLE_RATE / 2f / (bins - 1)
        val firstBin = (VOCAL_LOW_HZ / binHz).roundToInt().coerceIn(0, bins - 1)
        val lastBin = (VOCAL_HIGH_HZ / binHz).roundToInt().coerceIn(firstBin, bins - 1)
        val vocal = FloatArray(frames)
        val mix = FloatArray(frames)
        for (channel in 0 until channels) {
            for (bin in firstBin..lastBin) {
                val row = (channel * bins + bin) * frames
                for (frame in 0 until frames) {
                    vocal[frame] += vocalMag[row + frame] * vocalMag[row + frame]
                    mix[frame] += mixMag[row + frame] * mixMag[row + frame]
                }
            }
        }
        val radius = max(0, (VOCAL_SMOOTH_SECONDS * fps / 2f).roundToInt())
        val floor = mix.average().toFloat() * 1e-3f + 1e-9f
        val ratio = FloatArray(frames) { if (mix[it] > floor) vocal[it] / mix[it] else 0f }
        var active = false
        var first = -1
        var lastEnd = -1
        for (frame in 0 until frames) {
            val from = max(0, frame - radius)
            val to = min(frames - 1, frame + radius)
            var sum = 0f
            for (i in from..to) sum += ratio[i]
            val level = sum / (to - from + 1)
            if (!active && level >= VOCAL_ENTER) {
                active = true
                if (first < 0) first = frame
            } else if (active && level < VOCAL_EXIT) {
                active = false
            }
            if (active) lastEnd = frame + 1
        }
        if (first < 0) return none
        fun time(frame: Int) = offsetMs + (frame * 1000f / fps).roundToLong()
        return if (isOutro) VocalBoundaryResult(time(lastEnd), null) else VocalBoundaryResult(null, time(first))
    }

    fun computeAudibleStats(mono: FloatArray, sampleRate: Int, offsetMs: Long): AudibleStats {
        val block = sampleRate * AUDIBLE_BLOCK_MS / 1000
        val endMs = offsetMs + if (sampleRate > 0) mono.size * 1000L / sampleRate else 0L
        if (block <= 0) return AudibleStats(offsetMs, endMs, null)
        var first = -1
        var last = -1
        var energy = 0.0
        var count = 0
        for (index in 0 until mono.size / block) {
            var sum = 0.0
            for (i in index * block until (index + 1) * block) sum += mono[i].toDouble() * mono[i]
            val mean = sum / block
            if (sqrt(mean) > AUDIBLE_RMS) {
                if (first < 0) first = index
                last = index
                energy += mean
                count++
            }
        }
        if (first < 0) return AudibleStats(offsetMs, endMs, null)
        return AudibleStats(
            audibleStartMs = offsetMs + first * block * 1000L / sampleRate,
            audibleEndMs = min(endMs, offsetMs + (last + 1) * block * 1000L / sampleRate),
            loudnessDb = (10.0 * log10(energy / count)).toFloat()
        )
    }
}
