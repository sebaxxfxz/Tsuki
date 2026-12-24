package com.example.tsuki.playback.automix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object AutoMixPlanner {

    private const val MIN_CONFIDENCE = 0.35f
    private const val MAX_TEMPO_DIFFERENCE = 0.08f

    fun plan(
        outgoing: AutoMixTrackFeatures?,
        incoming: AutoMixTrackFeatures?,
        baseCrossfadeMs: Long
    ): AutoMixPlan {
        if (outgoing == null && incoming == null) {
            return AutoMixPlan(AutoMixMode.FALLBACK, baseCrossfadeMs, 0L, 1f, null, null)
        }
        val outBpm = outgoing?.reliableBpm()
        val inBpm = incoming?.reliableBpm()
        val alignedInBpm = if (outBpm != null && inBpm != null) {
            listOf(inBpm, inBpm * 2f, inBpm / 2f).minBy { abs(outBpm - it) }
        } else {
            inBpm
        }
        if (outBpm != null && alignedInBpm != null && incoming != null &&
            abs(outBpm - alignedInBpm) / outBpm <= MAX_TEMPO_DIFFERENCE
        ) {
            return AutoMixPlan(
                mode = AutoMixMode.BEAT_MATCH,
                mixDurationMs = baseCrossfadeMs.coerceIn(4_000L, 10_000L),
                entrySeekMs = incoming.introBeatMs.coerceIn(0L, 8_000L),
                startSpeed = (outBpm / alignedInBpm).coerceIn(0.92f, 1.08f),
                effectiveBpmOut = outBpm,
                effectiveBpmIn = alignedInBpm
            )
        }
        return AutoMixPlan(
            mode = AutoMixMode.ENERGY_BLEND,
            mixDurationMs = baseCrossfadeMs.coerceIn(3_000L, 8_000L),
            entrySeekMs = incoming?.introBeatMs?.coerceIn(0L, 4_000L) ?: 0L,
            startSpeed = 1f,
            effectiveBpmOut = outBpm,
            effectiveBpmIn = alignedInBpm
        )
    }

    private fun AutoMixTrackFeatures.reliableBpm(): Float? =
        bpm?.takeIf { it > 0f && bpmConfidence >= MIN_CONFIDENCE }

    fun computeEqualPowerGains(progress: Float): Pair<Float, Float> {
        val angle = progress.coerceIn(0f, 1f) * PI / 2
        return cos(angle).toFloat().coerceIn(0f, 1f) to sin(angle).toFloat().coerceIn(0f, 1f)
    }

    fun computeSpeedRamp(startSpeed: Float, progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        return if (eased >= 1f) 1f else startSpeed + (1f - startSpeed) * eased
    }
}
