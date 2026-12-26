package com.example.tsuki.playback

import androidx.media3.common.Player
import kotlin.math.cos
import kotlin.math.sin

data class EqualPowerGains(
    val outgoing: Float,
    val incoming: Float
)

const val PREPARE_AHEAD_MS = 8_000L
const val END_GUARD_MS = 300L
const val FRAME_MS = 50L
const val MAX_ALLOWED_DRIFT_MS = 75L
const val CROSSFADE_HANDOFF_GRACE_MS = 3_000L

fun isRecentCrossfadeHandoff(
    transitionTrackId: String?,
    handoffTrackId: String?,
    handoffAtMs: Long,
    nowMs: Long,
    graceMs: Long = CROSSFADE_HANDOFF_GRACE_MS
): Boolean {
    if (transitionTrackId.isNullOrBlank() || handoffTrackId.isNullOrBlank()) return false
    if (transitionTrackId != handoffTrackId) return false
    if (handoffAtMs <= 0L || nowMs < handoffAtMs) return false
    return (nowMs - handoffAtMs) <= graceMs
}

fun upcomingQueueIndex(ids: List<String>, trackId: String, expectedIndex: Int): Int? =
    expectedIndex.takeIf { ids.getOrNull(it) == trackId } ?: ids.indexOf(trackId).takeIf { it >= 0 }

fun shouldResetPositionOnTransition(
    reason: Int,
    isRecentCrossfadeHandoff: Boolean
): Boolean {
    if (isRecentCrossfadeHandoff) return false
    return reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
        reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
}

fun shouldPreAppendNextTrack(
    crossfadeEnabled: Boolean,
    crossfadeActive: Boolean,
    gaplessSameAlbum: Boolean
): Boolean {
    if (crossfadeActive) return false
    return !crossfadeEnabled || gaplessSameAlbum
}

fun needsCorrectiveCrossfadeSeek(
    primaryPositionMs: Long,
    secondaryPositionMs: Long,
    maximumDriftMs: Long = MAX_ALLOWED_DRIFT_MS
): Boolean {
    require(maximumDriftMs >= 0)
    val delta = primaryPositionMs - secondaryPositionMs
    val drift = if (delta >= 0) delta else -delta
    return drift > maximumDriftMs
}

fun hasPlaybackPositionAdvanced(
    positionAfterSeekMs: Long,
    currentPositionMs: Long
): Boolean = currentPositionMs > positionAfterSeekMs

fun smootherstep(progress: Float): Float {
    if (!progress.isFinite() || progress <= 0f) return 0f
    if (progress >= 1f) return 1f
    val value = progress * progress * progress * (progress * (progress * 6f - 15f) + 10f)
    return value.coerceIn(0f, 1f)
}

fun equalPowerGains(progress: Float): EqualPowerGains {
    val shaped = smootherstep(progress)
    val angle = shaped * 1.5707963267948966
    return EqualPowerGains(
        outgoing = cos(angle).toFloat().coerceIn(0f, 1f),
        incoming = sin(angle).toFloat().coerceIn(0f, 1f)
    )
}

fun clampSeekTargetMs(positionMs: Long, knownDurationMs: Long?): Long {
    val nonNegative = positionMs.coerceAtLeast(0L)
    val dur = knownDurationMs?.takeIf { it > 0L } ?: return nonNegative
    val tailMarginMs = if (dur > 6_000L) 2_000L else 500L
    val maxSeek = (dur - tailMarginMs).coerceAtLeast(0L)
    return nonNegative.coerceIn(0L, maxSeek)
}

fun computePrematureSeekEndRecoveryMs(
    msSinceUserSeek: Long,
    alreadyRecovered: Boolean,
    knownDurationMs: Long,
    pendingSeekMs: Long
): Long? {
    if (alreadyRecovered) return null
    if (msSinceUserSeek !in 0L..2_500L) return null
    if (knownDurationMs <= 8_000L) return null
    val fallbackTail = (knownDurationMs - 5_000L).coerceAtLeast(0L)
    return if (pendingSeekMs in 1L..fallbackTail) pendingSeekMs else fallbackTail
}
