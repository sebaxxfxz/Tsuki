package com.example.tsuki.playback.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothCodecStatus
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.tsuki.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class AudioOutputKind {
    SPEAKER,
    EARPIECE,
    BLUETOOTH,
    WIRED_HEADPHONES,
    USB,
    HDMI,
    LINE_OUT
}

data class AudioOutputDevice(
    val kind: AudioOutputKind,
    val name: String,
    val typeLabel: String
)

data class BluetoothCodecInfo(
    val codecName: String,
    val sampleRateHz: Int = 0,
    val bitsPerSample: Int = 0,
    val channelMode: String? = null
)

data class AudioOutputPreference(
    val deviceType: Int,
    val productName: String = "",
    val address: String = ""
)

data class AudioOutputOption(
    val id: String,
    val kind: AudioOutputKind,
    val deviceType: Int,
    val name: String,
    val typeLabel: String,
    val rawProductName: String,
    val address: String,
    val isCurrent: Boolean,
    val isSelectable: Boolean = true
) {
    fun toPreference(): AudioOutputPreference = AudioOutputPreference(
        deviceType = deviceType,
        productName = rawProductName,
        address = address
    )
}

internal data class AudioOutputCandidate(
    val deviceType: Int,
    val kind: AudioOutputKind,
    val name: String,
    val typeLabel: String,
    val rawProductName: String,
    val address: String,
    val priority: Int
)

fun AudioOutputKind.icon(): ImageVector = when (this) {
    AudioOutputKind.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    AudioOutputKind.WIRED_HEADPHONES -> Icons.Rounded.Headphones
    AudioOutputKind.USB -> Icons.Rounded.Usb
    AudioOutputKind.HDMI -> Icons.Rounded.Tv
    AudioOutputKind.LINE_OUT -> Icons.Rounded.SettingsInputComponent
    AudioOutputKind.EARPIECE -> Icons.Rounded.PhoneInTalk
    AudioOutputKind.SPEAKER -> Icons.Rounded.VolumeUp
}

internal fun deduplicateAndSortAudioOutputs(candidates: List<AudioOutputCandidate>): List<AudioOutputCandidate> {
    val seen = LinkedHashMap<String, AudioOutputCandidate>()
    for (candidate in candidates) {
        val key = "${candidate.deviceType}|${candidate.rawProductName.trim().lowercase()}"
        val existing = seen[key]
        if (existing == null || (existing.address.isBlank() && candidate.address.isNotBlank())) {
            seen[key] = candidate
        }
    }
    val mediaNames = seen.values
        .filter { it.kind == AudioOutputKind.BLUETOOTH && it.deviceType != AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        .map { it.rawProductName.trim().lowercase() }
        .toSet()
    val unique = seen.values.filterNot {
        it.deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO && it.rawProductName.trim().lowercase() in mediaNames
    }
    return unique.sortedWith(
        compareByDescending<AudioOutputCandidate> { it.priority }
            .thenBy { it.name.lowercase() }
    )
}

internal fun findMatchingAudioOutputIndex(
    candidates: List<AudioOutputCandidate>,
    preference: AudioOutputPreference
): Int {
    if (preference.address.isNotBlank()) {
        val byAddress = candidates.indexOfFirst {
            it.deviceType == preference.deviceType &&
                it.address.equals(preference.address, ignoreCase = true)
        }
        if (byAddress >= 0) return byAddress
    }
    if (preference.productName.isNotBlank()) {
        val byName = candidates.indexOfFirst {
            it.deviceType == preference.deviceType &&
                it.rawProductName.equals(preference.productName, ignoreCase = true)
        }
        if (byName >= 0) return byName
    }
    return candidates.indexOfFirst { it.deviceType == preference.deviceType }
}

private fun deviceKindPriority(device: AudioDeviceInfo): Int = when (device.type) {
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    AudioDeviceInfo.TYPE_HEARING_AID,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 5
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 4
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY -> 3
    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC -> 2
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    AudioDeviceInfo.TYPE_AUX_LINE -> 1
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 0
    else -> -1
}

private fun selectablePriority(device: AudioDeviceInfo): Int {
    val autoPriority = deviceKindPriority(device)
    if (autoPriority >= 0) return autoPriority + 1
    return if (device.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) 0 else -1
}

private fun extractDeviceAddress(device: AudioDeviceInfo): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching { device.address?.trim().orEmpty() }.getOrDefault("")
    } else {
        ""
    }
}

private fun extractCleanProductName(device: AudioDeviceInfo): String? {
    val raw = device.productName?.toString()?.trim().orEmpty()
    if (raw.isBlank()) return null
    val model = Build.MODEL?.trim().orEmpty()
    if (raw.equals(model, ignoreCase = true) ||
        raw.equals("Android", ignoreCase = true) ||
        raw.equals("Phone", ignoreCase = true)
    ) {
        return null
    }
    return raw
}

private fun mapDeviceInfo(context: Context, device: AudioDeviceInfo): AudioOutputDevice {
    val cleanName = extractCleanProductName(device)
    return when (device.type) {
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> {
            val label = context.getString(R.string.audio_output_bluetooth)
            AudioOutputDevice(AudioOutputKind.BLUETOOTH, cleanName ?: label, label)
        }
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> {
            val label = context.getString(R.string.audio_output_wired)
            AudioOutputDevice(AudioOutputKind.WIRED_HEADPHONES, label, label)
        }
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> {
            val label = context.getString(R.string.audio_output_usb)
            AudioOutputDevice(AudioOutputKind.USB, cleanName ?: label, label)
        }
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_HDMI_EARC -> {
            val label = context.getString(R.string.audio_output_hdmi)
            AudioOutputDevice(AudioOutputKind.HDMI, cleanName ?: label, label)
        }
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_AUX_LINE -> {
            val label = context.getString(R.string.audio_output_aux)
            AudioOutputDevice(AudioOutputKind.LINE_OUT, label, label)
        }
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> {
            val label = context.getString(R.string.audio_output_earpiece)
            AudioOutputDevice(AudioOutputKind.EARPIECE, label, label)
        }
        else -> {
            val label = context.getString(R.string.audio_output_speaker)
            AudioOutputDevice(AudioOutputKind.SPEAKER, label, label)
        }
    }
}

private fun toCandidate(context: Context, device: AudioDeviceInfo): AudioOutputCandidate {
    val mapped = mapDeviceInfo(context, device)
    return AudioOutputCandidate(
        deviceType = device.type,
        kind = mapped.kind,
        name = mapped.name,
        typeLabel = mapped.typeLabel,
        rawProductName = device.productName?.toString()?.trim().orEmpty(),
        address = extractDeviceAddress(device),
        priority = selectablePriority(device)
    )
}

fun resolveAudioDeviceInfo(
    context: Context,
    preference: AudioOutputPreference
): AudioDeviceInfo? {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
    val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        .orEmpty()
        .filter { it.isSink && selectablePriority(it) >= 0 }
    if (outputs.isEmpty()) return null
    val candidates = outputs.map { toCandidate(context, it) }
    val idx = findMatchingAudioOutputIndex(candidates, preference)
    return outputs.getOrNull(idx)
}

internal fun resolveSystemRoutedDeviceInfo(context: Context, am: AudioManager): AudioDeviceInfo? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val attr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val routed = runCatching { am.getAudioDevicesForAttributes(attr) }.getOrNull().orEmpty()
            .filter { it.isSink && deviceKindPriority(it) >= 0 }
        val preferred = routed.maxByOrNull { deviceKindPriority(it) }
        if (preferred != null) {
            return preferred
        }
    }
    val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        .orEmpty()
        .filter { it.isSink && deviceKindPriority(it) >= 0 }
    return outputs.maxByOrNull { deviceKindPriority(it) }
}

fun listAvailableAudioOutputs(
    context: Context,
    preferred: AudioOutputPreference? = null
): List<AudioOutputOption> {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
    val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        .orEmpty()
        .filter { it.isSink && selectablePriority(it) >= 0 }
    if (outputs.isEmpty()) return emptyList()

    val sorted = deduplicateAndSortAudioOutputs(outputs.map { toCandidate(context, it) })
    val activeIdx = if (preferred != null) {
        findMatchingAudioOutputIndex(sorted, preferred)
    } else {
        val systemDevice = resolveSystemRoutedDeviceInfo(context, am)
        if (systemDevice != null) {
            findMatchingAudioOutputIndex(
                sorted,
                AudioOutputPreference(
                    deviceType = systemDevice.type,
                    productName = systemDevice.productName?.toString()?.trim().orEmpty(),
                    address = extractDeviceAddress(systemDevice)
                )
            )
        } else {
            -1
        }
    }

    return sorted.mapIndexed { index, item ->
        AudioOutputOption(
            id = "${item.deviceType}|${item.rawProductName.trim().lowercase()}",
            kind = item.kind,
            deviceType = item.deviceType,
            name = item.name,
            typeLabel = item.typeLabel,
            rawProductName = item.rawProductName,
            address = item.address,
            isCurrent = index == activeIdx,
            isSelectable = true
        )
    }
}

fun resolveCurrentAudioOutput(
    context: Context,
    preferred: AudioOutputPreference? = null
): AudioOutputDevice {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val speakerLabel = context.getString(R.string.audio_output_speaker)
    if (am == null) return AudioOutputDevice(AudioOutputKind.SPEAKER, speakerLabel, speakerLabel)

    if (preferred != null) {
        val resolvedPreferred = resolveAudioDeviceInfo(context, preferred)
        if (resolvedPreferred != null) {
            return mapDeviceInfo(context, resolvedPreferred)
        }
    }

    val best = resolveSystemRoutedDeviceInfo(context, am)
    return if (best != null) {
        mapDeviceInfo(context, best)
    } else {
        AudioOutputDevice(AudioOutputKind.SPEAKER, speakerLabel, speakerLabel)
    }
}

object BluetoothCodecMonitor {
    private const val PROXY_TIMEOUT_MS = 3_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _info = MutableStateFlow<BluetoothCodecInfo?>(null)
    private var refreshJob: Job? = null

    val info: StateFlow<BluetoothCodecInfo?> = _info.asStateFlow()

    fun isReadSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun refresh(context: Context, preferred: AudioOutputPreference?) {
        refreshJob?.cancel()
        refreshJob = scope.launch { _info.value = read(context.applicationContext, preferred) }
    }

    suspend fun refreshNow(context: Context, preferred: AudioOutputPreference?): BluetoothCodecInfo? {
        synchronized(this) { refreshJob?.cancel() }
        return withContext(Dispatchers.IO) { read(context.applicationContext, preferred) }.also { _info.value = it }
    }

    @SuppressLint("MissingPermission")
    suspend fun activeA2dpAddress(context: Context, preferred: AudioOutputPreference?): String? =
        withContext(Dispatchers.IO) {
            val route = activeRoute(context, preferred) ?: return@withContext null
            withA2dpDevice(context.applicationContext, route) { _, device -> device.address }
        }

    private fun activeRoute(context: Context, preferred: AudioOutputPreference?): AudioDeviceInfo? =
        preferred?.let { resolveAudioDeviceInfo(context, it) }
            ?: (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                ?.let { resolveSystemRoutedDeviceInfo(context, it) }

    private suspend fun read(context: Context, preferred: AudioOutputPreference?): BluetoothCodecInfo? {
        val route = activeRoute(context, preferred) ?: return null
        return when (route.type) {
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST -> BluetoothCodecInfo(
                codecName = "LC3",
                sampleRateHz = route.sampleRates.maxOrNull() ?: 0,
                bitsPerSample = route.encodings.maxOfOrNull(::pcmBits) ?: 0
            )
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> readA2dp(context, route)
            else -> null
        }
    }

    private suspend fun readA2dp(context: Context, route: AudioDeviceInfo): BluetoothCodecInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return withA2dpDevice(context, route) { proxy, device ->
            val status = BluetoothA2dp::class.java
                .getMethod("getCodecStatus", BluetoothDevice::class.java)
                .invoke(proxy, device) as? BluetoothCodecStatus
            val config = status?.codecConfig ?: return@withA2dpDevice null
            val name = codecName(config) ?: return@withA2dpDevice null
            BluetoothCodecInfo(
                codecName = name,
                sampleRateHz = codecSampleRateHz(config.sampleRate),
                bitsPerSample = codecBits(config.bitsPerSample),
                channelMode = codecChannelMode(config.channelMode)
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun <T> withA2dpDevice(
        context: Context,
        route: AudioDeviceInfo,
        block: (BluetoothA2dp, BluetoothDevice) -> T?
    ): T? {
        if (!hasPermission(context)) return null
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return null
        return try {
            val proxy = withTimeoutOrNull(PROXY_TIMEOUT_MS) { awaitA2dp(context, adapter) } ?: return null
            try {
                val devices = proxy.connectedDevices
                val address = extractDeviceAddress(route)
                val name = route.productName?.toString()
                val device = devices.firstOrNull { it.address.equals(address, ignoreCase = true) }
                    ?: devices.firstOrNull { it.name == name }
                    ?: devices.singleOrNull()
                device?.let { block(proxy, it) }
            } finally {
                adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("BluetoothCodecMonitor", "A2DP codec unavailable: ${(e.cause ?: e).javaClass.simpleName}")
            null
        }
    }

    private suspend fun awaitA2dp(context: Context, adapter: BluetoothAdapter): BluetoothA2dp? =
        suspendCancellableCoroutine { continuation ->
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (continuation.isActive) {
                        continuation.resume(proxy as? BluetoothA2dp)
                    } else {
                        adapter.closeProfileProxy(profile, proxy)
                    }
                }

                override fun onServiceDisconnected(profile: Int) = Unit
            }
            if (!adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP) && continuation.isActive) {
                continuation.resume(null)
            }
        }

    private fun codecName(config: BluetoothCodecConfig): String? {
        if (Build.VERSION.SDK_INT >= 35) {
            config.extendedCodecType?.codecName?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return codecNameForType(config.codecType)
    }
}

internal fun codecNameForType(type: Int): String? = when (type) {
    0 -> "SBC"
    1 -> "AAC"
    2 -> "aptX"
    3 -> "aptX HD"
    4 -> "LDAC"
    5 -> "LC3"
    6 -> "Opus"
    else -> null
}

internal fun codecSampleRateHz(flag: Int): Int = when (flag) {
    0x01 -> 44_100
    0x02 -> 48_000
    0x04 -> 88_200
    0x08 -> 96_000
    0x10 -> 176_400
    0x20 -> 192_000
    else -> 0
}

internal fun codecBits(flag: Int): Int = when (flag) {
    0x01 -> 16
    0x02 -> 24
    0x04 -> 32
    else -> 0
}

private fun codecChannelMode(flag: Int): String? = when (flag) {
    0x01 -> "Mono"
    0x02 -> "Stereo"
    else -> null
}

internal fun pcmBits(encoding: Int): Int = when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> 16
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
    AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
    else -> 0
}

private fun observeAudioRoute(context: Context, onChange: () -> Unit): () -> Unit {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            onChange()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            onChange()
        }
    }
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            onChange()
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_HEADSET_PLUG)
        addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        addAction("android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED")
        addAction("android.bluetooth.a2dp.profile.action.CODEC_CONFIG_CHANGED")
        addAction("android.bluetooth.action.LE_AUDIO_ACTIVE_DEVICE_CHANGED")
    }

    runCatching { audioManager?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
    runCatching {
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }.onFailure {
        runCatching { context.registerReceiver(receiver, filter) }
    }
    return {
        runCatching { audioManager?.unregisterAudioDeviceCallback(callback) }
        runCatching { context.unregisterReceiver(receiver) }
    }
}

private const val ROUTE_SETTLE_MS = 600L

@OptIn(ExperimentalCoroutinesApi::class)
fun activeAudioOutputFlow(
    context: Context,
    preferred: Flow<AudioOutputPreference?>
): Flow<AudioOutputDevice> {
    val routeChanges = callbackFlow {
        val stopObserving = observeAudioRoute(context) { trySend(Unit) }
        trySend(Unit)
        awaitClose { stopObserving() }
    }.conflate()
    return combine(preferred.distinctUntilChanged(), routeChanges) { preference, _ -> preference }
        .transformLatest { preference ->
            emit(resolveCurrentAudioOutput(context, preference))
            delay(ROUTE_SETTLE_MS)
            emit(resolveCurrentAudioOutput(context, preference))
        }
        .distinctUntilChanged()
}

@Composable
fun rememberAudioOutputDevice(
    preferred: AudioOutputPreference? = null
): AudioOutputDevice {
    val (current, _) = rememberAudioOutputState(preferred = preferred)
    return current
}

@Composable
fun rememberAudioOutputState(
    preferred: AudioOutputPreference? = null
): Pair<AudioOutputDevice, List<AudioOutputOption>> {
    val context = LocalContext.current
    var current by remember(preferred) { mutableStateOf(resolveCurrentAudioOutput(context, preferred)) }
    var available by remember(preferred) { mutableStateOf(listAvailableAudioOutputs(context, preferred)) }

    DisposableEffect(context, preferred) {
        val mainHandler = Handler(Looper.getMainLooper())
        val refresh = {
            mainHandler.post {
                current = resolveCurrentAudioOutput(context, preferred)
                available = listAvailableAudioOutputs(context, preferred)
            }
        }
        val stopObserving = observeAudioRoute(context) {
            refresh()
            BluetoothCodecMonitor.refresh(context, preferred)
        }
        BluetoothCodecMonitor.refresh(context, preferred)

        current = resolveCurrentAudioOutput(context, preferred)
        available = listAvailableAudioOutputs(context, preferred)

        onDispose {
            stopObserving()
        }
    }

    return current to available
}
