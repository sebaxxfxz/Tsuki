package com.example.tsuki.playback.automix

data class AutoMixTrackFeatures(
    val bpm: Float?,
    val bpmConfidence: Float,
    val outroDropMs: Long,
    val introBeatMs: Long,
    val beatsMs: List<Long> = emptyList(),
    val downbeatsMs: List<Long> = emptyList(),
    val lastVocalEndMs: Long? = null,
    val firstVocalStartMs: Long? = null,
    val camelotKey: String? = null,
    val keyConfidence: Float = 0f,
    val loudnessDb: Float? = null,
    val audibleStartMs: Long = 0L,
    val audibleEndMs: Long = 0L,
    val neuralAnalyzed: Boolean = false,
    val outroStartMs: Long? = null,
    val firstDropMs: Long? = null,
    val vocalsAnalyzed: Boolean = false
)

enum class AutoMixMode { BEAT_MATCH, ENERGY_BLEND, FALLBACK }

enum class AutoMixStyle { HARMONIC_BASS_SWAP, VOCAL_SAFE_BLEND, FILTER_SWEEP_CUT, ENERGY_DROP, FALLBACK }

data class AutoMixPlan(
    val mode: AutoMixMode,
    val mixDurationMs: Long,
    val entrySeekMs: Long,
    val startSpeed: Float,
    val effectiveBpmOut: Float?,
    val effectiveBpmIn: Float?,
    val style: AutoMixStyle = AutoMixStyle.FALLBACK,
    val mixStartOutMs: Long? = null,
    val bassSwapPoint: Float = 0.5f,
    val incomingGainTrim: Float = 1f,
    val usedNeuralGrid: Boolean = false,
    val label: String? = null,
    val loopBarMs: Long? = null,
    val useSingleClock: Boolean = false,
    val outgoingEndMs: Long? = null
)
