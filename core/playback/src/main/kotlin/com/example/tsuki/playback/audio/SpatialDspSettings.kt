package com.example.tsuki.playback.audio

data class SpatialDspConfig(
    val crossfeed: Float = 0f,
    val stereoWidth: Float = NEUTRAL_WIDTH,
    val reverb: Float = 0f,
    val eightD: Boolean = false,
    val vocalReduce: Float = 0f
) {
    val isActive: Boolean
        get() = crossfeed > 0f || stereoWidth != NEUTRAL_WIDTH || reverb > 0f || eightD || vocalReduce > 0f

    fun sanitized(): SpatialDspConfig = SpatialDspConfig(
        crossfeed = unit(crossfeed),
        stereoWidth = if (stereoWidth.isFinite()) stereoWidth.coerceIn(MIN_WIDTH, MAX_WIDTH) else NEUTRAL_WIDTH,
        reverb = unit(reverb),
        eightD = eightD,
        vocalReduce = unit(vocalReduce)
    )

    private fun unit(value: Float): Float = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f

    companion object {
        const val MIN_WIDTH = 0.5f
        const val MAX_WIDTH = 1.8f
        const val NEUTRAL_WIDTH = 1f
    }
}

object SpatialDspSettings {
    @Volatile
    var config: SpatialDspConfig = SpatialDspConfig()
        set(value) {
            field = value.sanitized()
        }
}
