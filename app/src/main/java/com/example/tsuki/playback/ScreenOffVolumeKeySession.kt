package com.example.tsuki.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import androidx.media3.common.Player

private const val VOLUME_STEPS = 100
private const val VOLUME_MIDPOINT = 50
private const val RELEASE_WATCHDOG_MS = 5_000L
private const val HAPTIC_MS = 40L

internal class ScreenOffVolumeKeySession(
    private val context: Context,
    private val player: () -> Player?,
    private val isCarConnected: () -> Boolean
) {
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var session: MediaSession? = null
    private var active = false
    private var pendingDirection = 0
    private var longPressFired = false

    var enabled = false
        set(value) {
            field = value
            update()
        }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) = update()
    }

    private val longPress = Runnable {
        val action = ScreenOffVolumeKeyPolicy.resolve(
            enabled,
            powerManager.isInteractive,
            player()?.isPlaying == true,
            isExternalRoute(),
            pendingDirection,
            ScreenOffVolumeKeyPolicy.LONG_PRESS_MS
        )
        if (action != VolumeAction.PASS_THROUGH) {
            longPressFired = true
            vibrate()
            if (action == VolumeAction.SKIP_NEXT) player()?.seekToNext() else player()?.seekToPrevious()
        }
    }

    private val watchdog = Runnable { resetPress() }

    private val volumeProvider = object : VolumeProvider(VOLUME_CONTROL_RELATIVE, VOLUME_STEPS, VOLUME_MIDPOINT) {
        override fun onAdjustVolume(direction: Int) {
            handler.post { handleAdjust(direction) }
        }
    }

    init {
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(context, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun update() {
        val shouldBeActive = ScreenOffVolumeKeyPolicy.shouldIntercept(
            enabled,
            powerManager.isInteractive,
            player()?.isPlaying == true,
            isExternalRoute()
        )
        if (shouldBeActive == active) return
        active = shouldBeActive
        if (shouldBeActive) activate() else deactivate()
    }

    fun release() {
        runCatching { context.unregisterReceiver(screenReceiver) }
        resetPress()
        session?.release()
        session = null
        active = false
    }

    private fun activate() {
        val target = session ?: createSession().also { session = it }
        target.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
                )
                .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
        target.setPlaybackToRemote(volumeProvider)
        target.isActive = true
    }

    private fun deactivate() {
        resetPress()
        session?.run {
            setPlaybackToLocal(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            isActive = false
        }
    }

    private fun createSession(): MediaSession = MediaSession(context, "TSukiVolumeKeys").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() { player()?.play() }
            override fun onPause() { player()?.pause() }
            override fun onSkipToNext() { player()?.seekToNext() }
            override fun onSkipToPrevious() { player()?.seekToPrevious() }
        }, handler)
    }

    private fun handleAdjust(direction: Int) {
        if (direction == 0) {
            if (pendingDirection != 0 && !longPressFired) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, pendingDirection, 0)
            }
            resetPress()
            return
        }
        if (pendingDirection == 0) {
            pendingDirection = direction
            handler.postDelayed(longPress, ScreenOffVolumeKeyPolicy.LONG_PRESS_MS)
        }
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, RELEASE_WATCHDOG_MS)
    }

    private fun resetPress() {
        handler.removeCallbacks(longPress)
        handler.removeCallbacks(watchdog)
        pendingDirection = 0
        longPressFired = false
    }

    private fun isExternalRoute(): Boolean = isCarConnected() ||
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BUS ||
                (Build.VERSION.SDK_INT >= 28 && it.type == AudioDeviceInfo.TYPE_HEARING_AID) ||
                (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }

    private fun vibrate() {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(HAPTIC_MS, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(HAPTIC_MS)
            }
        }
    }
}
