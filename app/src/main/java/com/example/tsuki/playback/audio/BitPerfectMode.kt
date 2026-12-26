@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BitPerfectFormat(
    val sampleRateHz: Int,
    val encoding: Int,
    val channelMask: Int
) {
    val bitDepth: Int get() = pcmBits(encoding)
}

@Immutable
data class BitPerfectState(
    val enabled: Boolean = false,
    val usbDacName: String? = null,
    val isSupported: Boolean = false,
    val engagedFormat: BitPerfectFormat? = null
) {
    val isBypassingDsp: Boolean get() = enabled && isSupported
}

internal fun findBitPerfectMatch(supported: List<BitPerfectFormat>, output: BitPerfectFormat, isOffload: Boolean): Int =
    if (isOffload) -1 else supported.indexOf(output)

object BitPerfectMode {
    private const val TAG = "BitPerfectMode"

    private val _state = MutableStateFlow(BitPerfectState())
    val state: StateFlow<BitPerfectState> = _state.asStateFlow()

    private val mediaAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }
    private var device: AudioDeviceInfo? = null

    fun isPlatformSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun outputProvider(context: Context): AudioOutputProvider {
        val appContext = context.applicationContext
        return AudioTrackAudioOutputProvider.Builder(context)
            .setAudioTrackBuilderModifier { _, config ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    engage(
                        appContext,
                        BitPerfectFormat(config.sampleRate, config.encoding, config.channelMask),
                        config.isOffload
                    )
                }
            }
            .build()
    }

    @Synchronized
    fun update(context: Context, enabled: Boolean, output: AudioDeviceInfo?): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val usb = output?.takeIf {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        val audioManager = context.getSystemService(AudioManager::class.java)
        val supported = usb != null && bitPerfectAttributes(audioManager, usb).isNotEmpty()
        val previous = _state.value
        val previousDevice = device
        val changed = previous.enabled != enabled ||
            previous.isSupported != supported ||
            previousDevice?.id != usb?.id
        val next = BitPerfectState(
            enabled = enabled,
            usbDacName = usb?.productName?.toString()?.trim(),
            isSupported = supported,
            engagedFormat = if (changed) null else previous.engagedFormat
        )
        if (changed && previousDevice != null) clear(audioManager, previousDevice)
        device = usb
        _state.value = next
        return changed && (previous.isBypassingDsp || next.isBypassingDsp)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @Synchronized
    private fun engage(context: Context, output: BitPerfectFormat, isOffload: Boolean) {
        val target = device ?: return
        if (!_state.value.isBypassingDsp) return
        val audioManager = context.getSystemService(AudioManager::class.java)
        val available = bitPerfectAttributes(audioManager, target)
        val match = available.getOrNull(findBitPerfectMatch(available.map(::formatOf), output, isOffload))
        val applied = match != null && runCatching {
            audioManager.getPreferredMixerAttributes(mediaAttributes, target) == match ||
                audioManager.setPreferredMixerAttributes(mediaAttributes, target, match)
        }.onFailure { Log.w(TAG, "setPreferredMixerAttributes failed: ${it.message}") }.getOrDefault(false)
        if (!applied) clear(audioManager, target)
        _state.value = _state.value.copy(engagedFormat = output.takeIf { applied })
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun bitPerfectAttributes(audioManager: AudioManager, target: AudioDeviceInfo): List<AudioMixerAttributes> =
        runCatching { audioManager.getSupportedMixerAttributes(target) }.getOrNull().orEmpty()
            .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun formatOf(attributes: AudioMixerAttributes): BitPerfectFormat =
        attributes.format.let { BitPerfectFormat(it.sampleRate, it.encoding, it.channelMask) }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun clear(audioManager: AudioManager, target: AudioDeviceInfo) {
        runCatching { audioManager.clearPreferredMixerAttributes(mediaAttributes, target) }
            .onFailure { Log.w(TAG, "clearPreferredMixerAttributes failed: ${it.message}") }
    }
}
