package com.example.tsuki.playback.automix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

object AutoMixPlanner {

    private const val MIN_CONFIDENCE = 0.35f
    private const val MAX_TEMPO_DIFFERENCE = 0.08f
    private const val NEURAL_MIN_MIX_MS = 8_000L
    private const val HANDOFF_MARGIN_MS = 1_800L
    private const val MAX_MIX_MS = 12_000L
    private const val MAX_ENTRY_MS = 12_000L
    private const val TAIL_MARGIN_MS = 800L
    private const val START_WINDOW_MS = 2_200L
    private const val MIN_SILENCE_MS = 1_000L
    private const val SWAP_HALF_WIDTH = 0.12f
    private const val LOOP_SHORTFALL_MS = 400L
    private const val PHASE_TOLERANCE_MS = 12f
    private const val MAX_PHASE_ERROR_MS = 65f
    private const val MAX_PHASE_CORRECTION = 0.015f

    data class DjFilterState(
        val outLowShelfDb: Float,
        val outHighPassHz: Float,
        val inLowShelfDb: Float,
        val inHighPassHz: Float
    )

    fun plan(
        outgoing: AutoMixTrackFeatures?,
        incoming: AutoMixTrackFeatures?,
        baseCrossfadeMs: Long
    ): AutoMixPlan = plan(outgoing, incoming, baseCrossfadeMs, outgoing?.audibleEndMs ?: 0L)

    fun plan(
        outgoing: AutoMixTrackFeatures?,
        incoming: AutoMixTrackFeatures?,
        baseCrossfadeMs: Long,
        outgoingDurationMs: Long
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
        val gainTrim = gainTrim(outgoing?.loudnessDb, incoming?.loudnessDb)
        val effectiveEndMs = effectiveEnd(outgoing, outgoingDurationMs)
        if (outBpm != null && alignedInBpm != null && incoming != null &&
            abs(outBpm - alignedInBpm) / outBpm <= MAX_TEMPO_DIFFERENCE
        ) {
            val latestEndMs = if (outgoingDurationMs > 0L) {
                min(effectiveEndMs - TAIL_MARGIN_MS, outgoingDurationMs - HANDOFF_MARGIN_MS)
            } else {
                effectiveEndMs - TAIL_MARGIN_MS
            }
            neuralPlan(outgoing, incoming, outBpm, alignedInBpm, latestEndMs, outgoingDurationMs - HANDOFF_MARGIN_MS, gainTrim)
                ?.let { return it }
            val mixDurationMs = baseCrossfadeMs.coerceIn(4_000L, 10_000L)
            return AutoMixPlan(
                mode = AutoMixMode.BEAT_MATCH,
                mixDurationMs = mixDurationMs,
                entrySeekMs = max(
                    incoming.introBeatMs.coerceIn(0L, 8_000L),
                    incoming.audibleStartMs.coerceIn(0L, MAX_ENTRY_MS)
                ),
                startSpeed = (outBpm / alignedInBpm).coerceIn(0.92f, 1.08f),
                effectiveBpmOut = outBpm,
                effectiveBpmIn = alignedInBpm,
                style = AutoMixStyle.VOCAL_SAFE_BLEND,
                mixStartOutMs = silenceTrimmedStart(effectiveEndMs, outgoingDurationMs, mixDurationMs),
                incomingGainTrim = gainTrim
            )
        }
        val mixDurationMs = baseCrossfadeMs.coerceIn(3_000L, 8_000L)
        return AutoMixPlan(
            mode = AutoMixMode.ENERGY_BLEND,
            mixDurationMs = mixDurationMs,
            entrySeekMs = max(
                incoming?.introBeatMs?.coerceIn(0L, 4_000L) ?: 0L,
                incoming?.audibleStartMs?.coerceIn(0L, MAX_ENTRY_MS) ?: 0L
            ),
            startSpeed = 1f,
            effectiveBpmOut = outBpm,
            effectiveBpmIn = alignedInBpm,
            style = AutoMixStyle.ENERGY_DROP,
            mixStartOutMs = silenceTrimmedStart(effectiveEndMs, outgoingDurationMs, mixDurationMs),
            incomingGainTrim = gainTrim
        )
    }

    private fun neuralPlan(
        outgoing: AutoMixTrackFeatures,
        incoming: AutoMixTrackFeatures,
        outBpm: Float,
        inBpm: Float,
        latestEndMs: Long,
        fileEndMs: Long,
        gainTrim: Float
    ): AutoMixPlan? {
        if (outgoing.downbeatsMs.isEmpty() || incoming.downbeatsMs.isEmpty()) return null
        val barMs = (4f * 60_000f / outBpm).toLong().coerceIn(1_200L, 4_500L)
        val harmonicOk = outgoing.camelotKey == null || incoming.camelotKey == null ||
            HarmonicKeyDetector.camelotDistance(outgoing.camelotKey, incoming.camelotKey) <= 1
        val bars = ((NEURAL_MIN_MIX_MS + barMs - 1) / barMs).let { it + it % 2 }
        val mixDurationMs = barMs * bars
        val latestStartMs = latestEndMs - mixDurationMs
        val candidates = outgoing.downbeatsMs.filter { it in 0L..latestStartMs }
        val earliestStartMs = max(latestStartMs - max(barMs, START_WINDOW_MS), outgoing.lastVocalEndMs ?: 0L)
        val outroStart = outgoing.outroStartMs?.let { outroStartMs ->
            val fromMs = max(outroStartMs, outgoing.lastVocalEndMs ?: 0L)
            candidates.firstOrNull { it >= fromMs } ?: outgoing.downbeatsMs.firstOrNull {
                it >= fromMs && it + 2 * barMs <= latestEndMs && it + mixDurationMs <= fileEndMs
            }
        }
        val mixStartOutMs = outroStart
            ?: candidates.firstOrNull { it >= earliestStartMs }
            ?: candidates.lastOrNull()
            ?: return null
        val vocalStartMs = incoming.firstVocalStartMs
        val entries = incoming.downbeatsMs.filter { it >= incoming.audibleStartMs }
        val fitting = entries.filter {
            it in 0L..MAX_ENTRY_MS && (vocalStartMs == null || it + mixDurationMs <= vocalStartMs + 1_200L)
        }
        val dropEntry = incoming.firstDropMs?.let { dropMs ->
            fitting.filter { abs(it + mixDurationMs - dropMs) <= barMs }.minByOrNull { abs(it + mixDurationMs - dropMs) }
        }
        val entrySeekMs = dropEntry ?: fitting.firstOrNull() ?: entries.firstOrNull { it <= 10_000L } ?: return null
        val keys = "${outgoing.camelotKey ?: "?"}→${incoming.camelotKey ?: "?"}"
        return AutoMixPlan(
            mode = AutoMixMode.BEAT_MATCH,
            mixDurationMs = mixDurationMs,
            entrySeekMs = entrySeekMs,
            startSpeed = (outBpm / inBpm).coerceIn(0.92f, 1.08f),
            effectiveBpmOut = outBpm,
            effectiveBpmIn = inBpm,
            style = if (harmonicOk) AutoMixStyle.HARMONIC_BASS_SWAP else AutoMixStyle.FILTER_SWEEP_CUT,
            mixStartOutMs = mixStartOutMs,
            bassSwapPoint = 0.5f,
            incomingGainTrim = gainTrim,
            usedNeuralGrid = true,
            label = "${outBpm.toInt()} BPM · $keys · ${if (harmonicOk) "Bass Swap" else "Filter Cut"}",
            loopBarMs = barMs.takeIf { latestEndMs - mixStartOutMs < mixDurationMs - LOOP_SHORTFALL_MS },
            useSingleClock = true
        )
    }

    private fun effectiveEnd(outgoing: AutoMixTrackFeatures?, durationMs: Long): Long {
        val audibleEndMs = outgoing?.audibleEndMs?.takeIf { it > 0L } ?: return durationMs
        return if (durationMs > 0L) min(durationMs, audibleEndMs) else audibleEndMs
    }

    private fun silenceTrimmedStart(effectiveEndMs: Long, durationMs: Long, mixDurationMs: Long): Long? =
        (effectiveEndMs - mixDurationMs).takeIf { it > 0L && durationMs - effectiveEndMs >= MIN_SILENCE_MS }

    private fun gainTrim(outDb: Float?, inDb: Float?): Float =
        if (outDb == null || inDb == null) 1f else 10f.pow((outDb - inDb).coerceIn(-4f, 4f) / 20f)

    fun computeDjFilterState(style: AutoMixStyle, progress: Float, bassSwapPoint: Float = 0.5f): DjFilterState {
        val p = progress.coerceIn(0f, 1f)
        return when (style) {
            AutoMixStyle.HARMONIC_BASS_SWAP -> {
                val swap = smoothstep((p - bassSwapPoint + SWAP_HALF_WIDTH) / (2f * SWAP_HALF_WIDTH))
                DjFilterState(
                    outLowShelfDb = -18f * swap,
                    outHighPassHz = if (p > 0.72f) sweep(30f, 380f, (p - 0.72f) / 0.28f) else 20f,
                    inLowShelfDb = -18f * (1f - swap),
                    inHighPassHz = 20f
                )
            }
            AutoMixStyle.FILTER_SWEEP_CUT ->
                DjFilterState(0f, sweep(35f, 400f, p), -14f * (1f - (p / 0.45f).coerceAtMost(1f)), 20f)
            AutoMixStyle.VOCAL_SAFE_BLEND, AutoMixStyle.ENERGY_DROP ->
                DjFilterState(-8f * p, 20f, -8f * (1f - p), 20f)
            AutoMixStyle.FALLBACK -> DjFilterState(0f, 20f, 0f, 20f)
        }
    }

    private fun sweep(from: Float, to: Float, t: Float): Float = from * (to / from).pow(t.coerceIn(0f, 1f))

    private fun smoothstep(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun AutoMixTrackFeatures.reliableBpm(): Float? =
        bpm?.takeIf { it > 0f && bpmConfidence >= MIN_CONFIDENCE }

    fun computeEqualPowerGains(progress: Float): Pair<Float, Float> {
        val angle = progress.coerceIn(0f, 1f) * PI / 2
        return cos(angle).toFloat().coerceIn(0f, 1f) to sin(angle).toFloat().coerceIn(0f, 1f)
    }

    fun computePhaseTrim(errorMs: Float): Float = when {
        abs(errorMs) !in PHASE_TOLERANCE_MS..MAX_PHASE_ERROR_MS -> 1f
        errorMs > 0f -> 1f + MAX_PHASE_CORRECTION
        else -> 1f - MAX_PHASE_CORRECTION
    }

    fun computeSpeedRamp(startSpeed: Float, progress: Float): Float {
        val eased = smoothstep(progress)
        return if (eased >= 1f) 1f else startSpeed + (1f - startSpeed) * eased
    }
}
