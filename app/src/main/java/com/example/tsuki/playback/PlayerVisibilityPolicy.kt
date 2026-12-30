package com.example.tsuki.playback

import com.example.tsuki.VideoDisplayMode

internal fun expandedVideoDisplayMode(isVideoMode: Boolean): VideoDisplayMode =
    if (isVideoMode) VideoDisplayMode.EXPANDED else VideoDisplayMode.HIDDEN

internal fun resolveVideoDisplayOnPlayback(
    currentMode: VideoDisplayMode,
    hasTrack: Boolean,
    isVideoMode: Boolean,
    isPlaying: Boolean,
    isOverlayOpen: Boolean
): VideoDisplayMode = when {
    currentMode != VideoDisplayMode.HIDDEN || !hasTrack || !isVideoMode || !isPlaying -> currentMode
    isOverlayOpen -> VideoDisplayMode.CORNER_PIP
    else -> VideoDisplayMode.EXPANDED
}

internal fun shouldRestoreMiniPlayer(isMusicPlaying: Boolean, hasTrack: Boolean, isSheetDismissed: Boolean): Boolean =
    isMusicPlaying && hasTrack && isSheetDismissed
