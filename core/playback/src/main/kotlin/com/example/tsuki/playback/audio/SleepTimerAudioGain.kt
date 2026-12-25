package com.example.tsuki.playback.audio

object SleepTimerAudioGain {
    const val MIN_GAIN = 0f
    const val MAX_GAIN = 1f

    @Volatile
    var gain: Float = 1f
        set(value) {
            field = clamp(value)
        }

    fun clamp(raw: Float): Float {
        if (!raw.isFinite()) return 1f
        return raw.coerceIn(MIN_GAIN, MAX_GAIN)
    }
}
