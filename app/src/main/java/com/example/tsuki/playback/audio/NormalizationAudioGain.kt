package com.example.tsuki.playback.audio

import kotlin.math.pow

object NormalizationAudioGain {
    const val MIN_FACTOR = 0.25f
    const val MAX_FACTOR = 1.414f

    @Volatile
    var gain: Float = 1f

    fun calculateFactor(loudnessDb: Double?): Float {
        if (loudnessDb == null || !loudnessDb.isFinite()) return 1f
        val raw = 10.0.pow(-loudnessDb / 20.0).toFloat()
        return if (raw.isFinite()) raw.coerceIn(MIN_FACTOR, MAX_FACTOR) else 1f
    }
}
