package com.example.tsuki.playback.automix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object AutoMixPlanner {

    private const val MIN_CONFIDENCE = 0.35f
    private const val MAX_TEMPO_DIFFERENCE = 0.08f
    private const val NEURAL_MIN_MIX_MS = 8_000L
    private const val HANDOFF_MARGIN_MS = 1_800L
    private const val VOCAL_OVERLAP_MS = 1_200L
    private const val PHRASE_BARS = 4
    private const val MIN_KEY_CONFIDENCE = 0.05f
    private const val MAX_ENTRY_MS = 12_000L
    private const val TAIL_MARGIN_MS = 800L
    private const val START_WINDOW_MS = 2_200L
    private const val MIN_SILENCE_MS = 1_000L
    private const val SWAP_HALF_WIDTH = 0.12f
    private const val LOOP_SHORTFALL_MS = 400L
    private const val PHASE_TOLERANCE_MS = 12f
    private const val MAX_PHASE_ERROR_MS = 65f
    private const val MAX_PHASE_CORRECTION = 0.015f
    const val TEMPO_RAMP_START = 0.75f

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
        gainTrim: Float,
        maxBars: Int = 8
    ): AutoMixPlan? {
        if (outgoing.downbeatsMs.isEmpty() || incoming.downbeatsMs.isEmpty()) return null
        val barMs = (4f * 60_000f / outBpm).toLong().coerceIn(1_200L, 4_500L)
        val harmonicOk = outgoing.reliableKey() == null || incoming.reliableKey() == null ||
            HarmonicKeyDetector.camelotDistance(outgoing.camelotKey, incoming.camelotKey) <= 1
        val allowedBars = listOf(2, 4, 8).filter { it <= maxBars && barMs * it <= OfflineTempoStretcher.MAX_MIX_MS }
        val bars = allowedBars.firstOrNull { barMs * it >= NEURAL_MIN_MIX_MS } ?: allowedBars.last()
        val mixDurationMs = barMs * bars
        val latestStartMs = latestEndMs - mixDurationMs
        val candidates = outgoing.downbeatsMs.filter { it in 0L..latestStartMs }
        val earliestStartMs = max(latestStartMs - max(barMs, START_WINDOW_MS), outgoing.lastVocalEndMs ?: 0L)
        val outroStart = outgoing.outroStartMs?.let { outroStartMs ->
            val fromMs = max(outroStartMs, outgoing.lastVocalEndMs ?: 0L)
            val onPhrase = phraseMatcher(outgoing.downbeatsMs, outroStartMs, barMs)
            candidates.firstOrNull { it >= fromMs && onPhrase(it) } ?: candidates.firstOrNull { it >= fromMs } ?: outgoing.downbeatsMs.firstOrNull {
                it >= fromMs && it + 2 * barMs <= latestEndMs && it + mixDurationMs <= fileEndMs
            } ?: candidates.lastOrNull {
                it >= max(latestStartMs - PHRASE_BARS * barMs, outgoing.lastVocalEndMs ?: 0L) && onPhrase(it)
            }
        }
        val mixStartOutMs = outroStart
            ?: candidates.firstOrNull { it >= earliestStartMs }
            ?: candidates.lastOrNull()
            ?: return null
        val vocalStartMs = incoming.firstVocalStartMs
        val entries = incoming.downbeatsMs.filter { it >= incoming.audibleStartMs }
        val fitting = entries.filter {
            it in 0L..MAX_ENTRY_MS && (vocalStartMs == null || it + mixDurationMs <= vocalStartMs + VOCAL_OVERLAP_MS)
        }
        val dropEntry = incoming.firstDropMs?.let { dropMs ->
            fitting.filter { abs(it + mixDurationMs - dropMs) <= barMs }.minByOrNull { abs(it + mixDurationMs - dropMs) }
        }
        val phraseEntry = incoming.firstDropMs?.let { dropMs ->
            fitting.firstOrNull(phraseMatcher(incoming.downbeatsMs, dropMs, barMs))
        }
        val outgoingSings = (outgoing.lastVocalEndMs ?: 0L) > mixStartOutMs + VOCAL_OVERLAP_MS
        if (bars > 2 && outgoingSings && vocalStartMs != null && fitting.isEmpty()) {
            return neuralPlan(outgoing, incoming, outBpm, inBpm, latestEndMs, fileEndMs, gainTrim, maxBars = 2)
        }
        val entrySeekMs = dropEntry ?: phraseEntry ?: fitting.firstOrNull() ?: entries.firstOrNull { it <= 10_000L } ?: return null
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
            useSingleClock = true,
            outgoingEndMs = latestEndMs
        )
    }

    private fun phraseMatcher(downbeatsMs: List<Long>, boundaryMs: Long, barMs: Long): (Long) -> Boolean {
        val anchorMs = downbeatsMs.minBy { abs(it - boundaryMs) }
        return { ((it - anchorMs).toFloat() / barMs).roundToInt() % PHRASE_BARS == 0 }
    }

    fun reschedule(plan: AutoMixPlan, earliestStartMs: Long): AutoMixPlan {
        val startMs = plan.mixStartOutMs ?: return plan
        val endMs = plan.outgoingEndMs ?: return plan
        val bpm = plan.effectiveBpmOut ?: return plan
        if (startMs >= earliestStartMs) return plan
        val barMs = 240_000.0 / bpm
        val movedMs = startMs + (ceil((earliestStartMs - startMs) / barMs) * barMs).toLong()
        val durationMs = listOf(plan.mixDurationMs, (4 * barMs).toLong(), (2 * barMs).toLong())
            .firstOrNull { it <= plan.mixDurationMs && movedMs + it <= endMs }
        if (durationMs != null) {
            return plan.copy(mixStartOutMs = movedMs, mixDurationMs = durationMs, loopBarMs = null)
        }
        val blendMs = plan.mixDurationMs.coerceAtMost(8_000L)
        return plan.copy(
            mode = AutoMixMode.ENERGY_BLEND,
            mixDurationMs = blendMs,
            startSpeed = 1f,
            style = AutoMixStyle.ENERGY_DROP,
            mixStartOutMs = (endMs - blendMs).coerceAtLeast(0L),
            usedNeuralGrid = false,
            label = null,
            loopBarMs = null,
            useSingleClock = false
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
        val swap = smoothstep((p - bassSwapPoint + SWAP_HALF_WIDTH) / (2f * SWAP_HALF_WIDTH))
        return when (style) {
            AutoMixStyle.HARMONIC_BASS_SWAP -> DjFilterState(
                outLowShelfDb = -18f * swap,
                outHighPassHz = if (p > 0.72f) sweep(30f, 380f, (p - 0.72f) / 0.28f) else 20f,
                inLowShelfDb = -18f * (1f - swap),
                inHighPassHz = 20f
            )
            AutoMixStyle.FILTER_SWEEP_CUT ->
                DjFilterState(-18f * swap, sweep(35f, 400f, p), -18f * (1f - swap), 20f)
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

    private fun AutoMixTrackFeatures.reliableKey(): String? =
        camelotKey?.takeIf { keyConfidence >= MIN_KEY_CONFIDENCE }

    fun computeIncomingTrim(trim: Float, progress: Float): Float = trim.pow(1f - progress.coerceIn(0f, 1f))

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
        val eased = smoothstep((progress - TEMPO_RAMP_START) / (1f - TEMPO_RAMP_START))
        return if (eased >= 1f) 1f else startSpeed + (1f - startSpeed) * eased
    }
}
