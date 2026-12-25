package com.example.tsuki.playback.automix

import kotlin.math.sqrt

object TrackStructureAnalyzer {

    private const val BLOCK_MS = 500L
    private const val SILENCE_RMS = 0.005f

    data class StructureResult(val outroStartMs: Long?, val firstDropMs: Long?)

    fun analyzeStructure(mono: FloatArray, sampleRate: Int, offsetMs: Long, isOutro: Boolean): StructureResult {
        val empty = StructureResult(null, null)
        val blockSize = (sampleRate * BLOCK_MS / 1000L).toInt()
        if (blockSize <= 0 || mono.size < blockSize * 5) return empty
        val rms = FloatArray(mono.size / blockSize) { block ->
            var sum = 0.0
            for (i in block * blockSize until (block + 1) * blockSize) sum += mono[i] * mono[i].toDouble()
            sqrt(sum / blockSize).toFloat()
        }
        val audible = rms.filter { it > SILENCE_RMS }.sorted()
        if (audible.isEmpty()) return empty
        return if (isOutro) {
            StructureResult(outroStart(rms, offsetMs, mono.size * 1000L / sampleRate), null)
        } else {
            StructureResult(null, firstDrop(rms, offsetMs, audible[audible.size / 2]))
        }
    }

    private fun firstDrop(rms: FloatArray, offsetMs: Long, median: Float): Long? {
        var quietBlocks = 0
        for (i in 0..rms.size - 3) {
            val timeMs = offsetMs + i * BLOCK_MS
            if (quietBlocks >= 2 && timeMs in 2_000L..45_000L && (i until i + 3).all { rms[it] > 0.78f * median }) {
                return timeMs
            }
            if (rms[i] < 0.48f * median) quietBlocks++
        }
        return null
    }

    private fun outroStart(rms: FloatArray, offsetMs: Long, durationMs: Long): Long? {
        val peak = rms.max()
        val lastLoud = rms.indexOfLast { it > 0.80f * peak }
        val range = offsetMs + 1_000L..offsetMs + durationMs - 4_000L
        for (i in lastLoud + 1..rms.size - 4) {
            val timeMs = offsetMs + i * BLOCK_MS
            if (timeMs in range && (i until i + 4).all { rms[it] < 0.65f * peak }) return timeMs
        }
        return null
    }
}
