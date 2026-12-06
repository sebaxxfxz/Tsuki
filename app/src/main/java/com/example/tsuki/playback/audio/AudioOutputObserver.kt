package com.example.tsuki.playback.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat

class AudioOutputObserver(
    private val context: Context,
    val coordinator: AudioDeviceCoordinator = AudioDeviceCoordinator(),
    private val isPlaying: () -> Boolean,
    private val onPausePlayback: () -> Unit,
    private val onResumePlayback: () -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var isStarted = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!isStarted || intent == null) return
            when (intent.action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                    coordinator.onAudioBecomingNoisy(
                        isPlaying = isPlaying(),
                        onPause = onPausePlayback
                    )
                }
                "android.media.VOLUME_CHANGED_ACTION" -> {
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                        checkVolumeMuteTransition()
                    }
                }
                Intent.ACTION_HEADSET_PLUG -> {
                    val state = intent.getIntExtra("state", -1)
                    if (state == 1) {
                        coordinator.onAudioDeviceConnected(
                            isAudioOutput = true,
                            isPlaying = isPlaying(),
                            onResume = onResumePlayback
                        )
                    }
                }
            }
        }
    }

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (isStarted) {
                checkVolumeMuteTransition()
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (!isStarted) return
            val hasOutput = addedDevices?.any { isRelevantOutputDevice(it) } == true
            if (hasOutput) {
                coordinator.onAudioDeviceConnected(
                    isAudioOutput = true,
                    isPlaying = isPlaying(),
                    onResume = onResumePlayback
                )
            }
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true

        coordinator.reset(isStreamMuted())

        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction("android.media.VOLUME_CHANGED_ACTION")
            addAction(Intent.ACTION_HEADSET_PLUG)
        }

        try {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {
            try {
                context.registerReceiver(receiver, filter)
            } catch (_: Exception) {}
        }

        try {
            val volUri = Settings.System.getUriFor("volume_music_speaker") ?: Settings.System.CONTENT_URI
            context.contentResolver.registerContentObserver(
                volUri,
                false,
                contentObserver
            )
        } catch (_: Exception) {}

        try {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {}
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false

        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) {}

        try {
            context.contentResolver.unregisterContentObserver(contentObserver)
        } catch (_: Exception) {}

        try {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
        } catch (_: Exception) {}

        coordinator.reset()
    }

    fun setEnabled(enabled: Boolean) {
        coordinator.updateEnabled(enabled)
    }

    private fun checkVolumeMuteTransition() {
        coordinator.onVolumeStateChanged(
            isMutedOrZero = isStreamMuted(),
            isPlaying = isPlaying(),
            onPause = onPausePlayback,
            onResume = onResumePlayback
        )
    }

    private fun isStreamMuted(): Boolean {
        val am = audioManager ?: return false
        val volume = try {
            am.getStreamVolume(AudioManager.STREAM_MUSIC)
        } catch (_: Exception) {
            -1
        }
        val isMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                am.isStreamMute(AudioManager.STREAM_MUSIC)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
        return volume == 0 || isMuted
    }

    private fun isRelevantOutputDevice(device: AudioDeviceInfo): Boolean {
        if (!device.isSink) return false
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> true
            26, 27, 28 -> true
            else -> false
        }
    }
}
