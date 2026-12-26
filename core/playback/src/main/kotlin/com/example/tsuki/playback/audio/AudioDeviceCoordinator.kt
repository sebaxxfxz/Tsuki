package com.example.tsuki.playback.audio

enum class PlaybackDeviceAction {
    NONE,
    PAUSE_DUE_TO_MUTE,
    PAUSE_DUE_TO_DISCONNECT,
    RESUME_DUE_TO_UNMUTE,
    RESUME_DUE_TO_RECONNECT
}

class AudioDeviceCoordinator(
    initialEnabled: Boolean = false
) {
    var isEnabled: Boolean = initialEnabled
        private set
    var wasMuted: Boolean? = null
        private set
    var pausedByMute: Boolean = false
        private set
    var pausedByDeviceDisconnect: Boolean = false
        private set

    val ownPause: Boolean
        get() = pausedByMute || pausedByDeviceDisconnect

    fun reset(initialMuted: Boolean? = null) {
        wasMuted = initialMuted
        pausedByMute = false
        pausedByDeviceDisconnect = false
    }

    fun updateEnabled(enabled: Boolean) {
        isEnabled = enabled
        if (!enabled) {
            pausedByMute = false
            pausedByDeviceDisconnect = false
        }
    }

    fun onVolumeStateChanged(
        isMutedOrZero: Boolean,
        isPlaying: Boolean,
        onPause: () -> Unit = {},
        onResume: () -> Unit = {}
    ): PlaybackDeviceAction {
        val previousMuted = wasMuted
        wasMuted = isMutedOrZero

        if (!isEnabled) {
            return PlaybackDeviceAction.NONE
        }

        if (previousMuted == null) {
            return PlaybackDeviceAction.NONE
        }

        if (isMutedOrZero && !previousMuted) {
            return if (isPlaying) {
                pausedByMute = true
                onPause()
                PlaybackDeviceAction.PAUSE_DUE_TO_MUTE
            } else {
                pausedByMute = false
                PlaybackDeviceAction.NONE
            }
        }

        if (!isMutedOrZero && previousMuted) {
            return if (pausedByMute) {
                pausedByMute = false
                if (!isPlaying) {
                    onResume()
                    PlaybackDeviceAction.RESUME_DUE_TO_UNMUTE
                } else {
                    PlaybackDeviceAction.NONE
                }
            } else {
                PlaybackDeviceAction.NONE
            }
        }

        return PlaybackDeviceAction.NONE
    }

    fun onAudioBecomingNoisy(
        isPlaying: Boolean,
        onPause: () -> Unit = {}
    ): PlaybackDeviceAction {
        if (!isEnabled) {
            return PlaybackDeviceAction.NONE
        }

        return if (isPlaying) {
            pausedByDeviceDisconnect = true
            onPause()
            PlaybackDeviceAction.PAUSE_DUE_TO_DISCONNECT
        } else {
            pausedByDeviceDisconnect = false
            PlaybackDeviceAction.NONE
        }
    }

    fun onAudioDeviceConnected(
        isAudioOutput: Boolean,
        isPlaying: Boolean,
        onResume: () -> Unit = {}
    ): PlaybackDeviceAction {
        if (!isEnabled || !isAudioOutput) {
            return PlaybackDeviceAction.NONE
        }

        return if (pausedByDeviceDisconnect) {
            pausedByDeviceDisconnect = false
            if (!isPlaying) {
                onResume()
                PlaybackDeviceAction.RESUME_DUE_TO_RECONNECT
            } else {
                PlaybackDeviceAction.NONE
            }
        } else {
            PlaybackDeviceAction.NONE
        }
    }

    fun onUserManualPause() {
        pausedByMute = false
        pausedByDeviceDisconnect = false
    }

    fun onUserManualPlay() {
        pausedByMute = false
        pausedByDeviceDisconnect = false
    }
}
