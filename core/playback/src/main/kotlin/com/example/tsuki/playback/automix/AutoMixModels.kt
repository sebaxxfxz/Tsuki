package com.example.tsuki.playback.automix

data class AutoMixTrackFeatures(
    val bpm: Float?,
    val bpmConfidence: Float,
    val outroDropMs: Long,
    val introBeatMs: Long
)

enum class AutoMixMode { BEAT_MATCH, ENERGY_BLEND, FALLBACK }

data class AutoMixPlan(
    val mode: AutoMixMode,
    val mixDurationMs: Long,
    val entrySeekMs: Long,
    val startSpeed: Float,
    val effectiveBpmOut: Float?,
    val effectiveBpmIn: Float?
)
