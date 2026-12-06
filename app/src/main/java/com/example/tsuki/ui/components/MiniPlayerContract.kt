package com.example.tsuki.ui.components

import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.player.MiniPlayerStyle

@Immutable
data class MiniPlayerUiState(
    val track: MediaTrack?,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val isVideoMode: Boolean,
    val showVideoToggle: Boolean = true,
    val style: MiniPlayerStyle = MiniPlayerStyle.FLOATING_PILL,
    val artworkTransitionEnabled: Boolean = true
)

@Immutable
data class MiniPlayerActions(
    val onPlayPause: () -> Unit,
    val onVideoToggle: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onExpand: () -> Unit,
    val onDismiss: () -> Unit = {},
    val onMinimize: (() -> Unit)? = null
)

enum class MiniPlayerDragOutcome {
    NONE,
    NEXT,
    PREVIOUS,
    EXPAND,
    MINIMIZE,
    DISMISS
}

fun resolveMiniPlayerDrag(
    isHorizontal: Boolean?,
    totalX: Float,
    totalY: Float,
    canMinimize: Boolean,
    horizontalThresholdPx: Float,
    expandThresholdPx: Float,
    minimizeThresholdPx: Float,
    dismissWithMinimizeThresholdPx: Float,
    dismissWithoutMinimizeThresholdPx: Float
): MiniPlayerDragOutcome = when (isHorizontal) {
    true -> when {
        totalX < -horizontalThresholdPx -> MiniPlayerDragOutcome.NEXT
        totalX > horizontalThresholdPx -> MiniPlayerDragOutcome.PREVIOUS
        else -> MiniPlayerDragOutcome.NONE
    }
    false -> when {
        totalY < -expandThresholdPx -> MiniPlayerDragOutcome.EXPAND
        canMinimize && totalY > dismissWithMinimizeThresholdPx -> MiniPlayerDragOutcome.DISMISS
        canMinimize && totalY > minimizeThresholdPx -> MiniPlayerDragOutcome.MINIMIZE
        !canMinimize && totalY > dismissWithoutMinimizeThresholdPx -> MiniPlayerDragOutcome.DISMISS
        else -> MiniPlayerDragOutcome.NONE
    }
    null -> MiniPlayerDragOutcome.NONE
}

fun MiniPlayerStyle.widthFraction(): Float =
    if (this == MiniPlayerStyle.COMPACT_DOCK) 0.94f else 0.78f
