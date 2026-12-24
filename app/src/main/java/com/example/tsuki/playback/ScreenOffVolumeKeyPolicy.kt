package com.example.tsuki.playback

enum class VolumeAction { PASS_THROUGH, SKIP_NEXT, SKIP_PREVIOUS }

object ScreenOffVolumeKeyPolicy {
    const val LONG_PRESS_MS = 500L

    fun shouldIntercept(
        isEnabled: Boolean,
        isScreenInteractive: Boolean,
        isPlaying: Boolean,
        isBluetoothOrCarRoute: Boolean
    ): Boolean = isEnabled && !isScreenInteractive && isPlaying && !isBluetoothOrCarRoute

    fun resolve(
        isEnabled: Boolean,
        isScreenInteractive: Boolean,
        isPlaying: Boolean,
        isBluetoothOrCarRoute: Boolean,
        direction: Int,
        pressDurationMs: Long
    ): VolumeAction = when {
        !shouldIntercept(isEnabled, isScreenInteractive, isPlaying, isBluetoothOrCarRoute) -> VolumeAction.PASS_THROUGH
        pressDurationMs < LONG_PRESS_MS || direction == 0 -> VolumeAction.PASS_THROUGH
        direction > 0 -> VolumeAction.SKIP_NEXT
        else -> VolumeAction.SKIP_PREVIOUS
    }
}
