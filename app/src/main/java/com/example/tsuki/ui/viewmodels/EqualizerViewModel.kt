package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.playback.AudioEqualizerHelper
import com.example.tsuki.playback.EqCapabilities
import com.example.tsuki.playback.audio.AudioOutputDevice
import com.example.tsuki.playback.audio.DeviceEqProfile
import com.example.tsuki.playback.audio.SpatialDspConfig
import com.example.tsuki.playback.audio.SpatialDspSettings
import com.example.tsuki.playback.audio.buildDeviceEqKey
import com.example.tsuki.playback.audio.resolveDeviceEqProfile
import com.example.tsuki.playback.clampBandLevel
import com.example.tsuki.playback.interpolateEqBands
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object EqualizerPresets {
    val PRESETS: Map<String, List<Int>> = mapOf(
        "flat" to listOf(0, 0, 0, 0, 0),
        "rock" to listOf(500, 300, -200, 300, 600),
        "pop" to listOf(-150, 300, 450, 300, -150),
        "jazz" to listOf(400, 250, -150, 200, 350),
        "classical" to listOf(450, 350, -100, 350, 400),
        "bass" to listOf(700, 500, 0, -100, -200),
        "vocal" to listOf(-250, -100, 400, 450, 100),
        "electronic" to listOf(550, 300, 0, 300, 500),
        "acoustic" to listOf(350, 150, 250, 300, 200),
        "hiphop" to listOf(600, 400, -100, 200, 350),
        "late_night" to listOf(300, 150, 200, -150, -300)
    )

    private val LEGACY: Map<String, String> = mapOf(
        "Plano" to "flat",
        "Rock" to "rock",
        "Pop" to "pop",
        "Jazz" to "jazz",
        "Clásica" to "classical",
        "Bass" to "bass",
        "Vocal" to "vocal",
        "Electrónica" to "electronic"
    )

    fun normalizePresetKey(saved: String): String = LEGACY[saved] ?: saved

    fun visiblePresetKeys(selectedPreset: String): List<String> =
        if (selectedPreset == "custom") listOf("custom") + PRESETS.keys else PRESETS.keys.toList()
}

@Immutable
data class EqualizerUiState(
    val eqEnabled: Boolean = false,
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val outputGain: Int = 0,
    val selectedPreset: String = "custom",
    val bandLevels: List<Int> = emptyList(),
    val capabilities: EqCapabilities = AudioEqualizerHelper.capabilities,
    val currentDevice: AudioOutputDevice? = null,
    val hasSavedDeviceProfile: Boolean = false,
    val autoEqPerDeviceEnabled: Boolean = true,
    val savedProfiles: List<DeviceEqProfile> = emptyList(),
    val dsp: SpatialDspConfig = SpatialDspConfig()
)

class EqualizerViewModel(
    private val prefs: PlayerPreferences,
    audioOutput: Flow<AudioOutputDevice>
) : ViewModel() {

    private val _uiState = MutableStateFlow(EqualizerUiState())
    val uiState: StateFlow<EqualizerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                audioOutput,
                prefs.autoEqPerDeviceEnabled,
                prefs.deviceEqProfiles,
                prefs.globalEqProfile,
                AudioEqualizerHelper.sessionState
            ) { device, autoEnabled, profiles, global, _ ->
                syncState(device, autoEnabled, profiles, global)
            }.collect {}
        }
        viewModelScope.launch {
            prefs.spatialDsp.collect { dsp -> _uiState.update { it.copy(dsp = dsp) } }
        }
    }

    private fun syncState(
        device: AudioOutputDevice,
        autoEnabled: Boolean,
        profiles: Map<String, DeviceEqProfile>,
        global: DeviceEqProfile
    ) {
        val key = buildDeviceEqKey(device)
        val source = resolveDeviceEqProfile(key, autoEnabled, profiles, global)
        val caps = AudioEqualizerHelper.capabilities
        val count = if (caps.bandCount > 0) caps.bandCount else source.bandLevels.size.takeIf { it > 0 } ?: 5
        _uiState.update { state ->
            val reload = state.currentDevice?.let(::buildDeviceEqKey) != key ||
                state.autoEqPerDeviceEnabled != autoEnabled ||
                (state.hasSavedDeviceProfile && key !in profiles)
            val levels = if (reload || state.bandLevels.size != count) {
                List(count) { clampBandLevel(source.bandLevels.getOrNull(it) ?: 0, caps.minLevelMb, caps.maxLevelMb) }
            } else state.bandLevels
            val synced = state.copy(
                capabilities = caps,
                bandLevels = levels,
                currentDevice = device,
                hasSavedDeviceProfile = key in profiles,
                autoEqPerDeviceEnabled = autoEnabled,
                savedProfiles = profiles.values.toList()
            )
            if (reload) {
                synced.copy(
                    eqEnabled = source.eqEnabled,
                    bassBoost = source.bassBoost,
                    virtualizer = source.virtualizer,
                    outputGain = source.outputGainMb,
                    selectedPreset = EqualizerPresets.normalizePresetKey(source.preset)
                )
            } else synced
        }
    }

    fun toggleAutoEqPerDevice(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoEqPerDeviceEnabled(enabled) }
    }

    fun saveCurrentForDevice() {
        val snap = _uiState.value
        val device = snap.currentDevice ?: return
        val profile = DeviceEqProfile(
            deviceKey = buildDeviceEqKey(device),
            displayName = device.name,
            kind = device.kind.name,
            eqEnabled = snap.eqEnabled,
            preset = snap.selectedPreset,
            bandLevels = snap.bandLevels,
            bassBoost = snap.bassBoost,
            virtualizer = snap.virtualizer,
            outputGainMb = snap.outputGain
        )
        viewModelScope.launch { prefs.saveDeviceEqProfile(profile) }
    }

    fun clearDeviceProfile(deviceKey: String) {
        viewModelScope.launch { prefs.removeDeviceEqProfile(deviceKey) }
    }

    private fun persist(saveGlobal: suspend (EqualizerUiState) -> Unit) {
        val snap = _uiState.value
        if (snap.currentDevice != null && snap.autoEqPerDeviceEnabled) {
            saveCurrentForDevice()
        } else {
            viewModelScope.launch { saveGlobal(snap) }
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        val state = _uiState.value
        _uiState.update { it.copy(eqEnabled = enabled) }
        state.bandLevels.forEachIndexed { idx, level -> AudioEqualizerHelper.setBandLevel(idx, level) }
        AudioEqualizerHelper.setBassBoostStrength(state.bassBoost)
        AudioEqualizerHelper.setVirtualizerStrength(state.virtualizer)
        AudioEqualizerHelper.setOutputGainMb(state.outputGain)
        AudioEqualizerHelper.setEnabled(enabled)
        persist { prefs.setEqEnabled(enabled) }
    }

    fun selectPreset(name: String) {
        val state = _uiState.value
        if (name == "custom") {
            _uiState.update { it.copy(selectedPreset = "custom") }
            persistBandsAndPreset()
            return
        }
        val presetLevels = EqualizerPresets.PRESETS[name] ?: return
        val count = if (state.bandLevels.isEmpty()) 5 else state.bandLevels.size
        val minLevel = state.capabilities.minLevelMb.coerceAtMost(-500)
        val maxLevel = state.capabilities.maxLevelMb.coerceAtLeast(500)
        val interpolated = interpolateEqBands(presetLevels, count, minLevel, maxLevel)
        interpolated.forEachIndexed { idx, value -> AudioEqualizerHelper.setBandLevel(idx, value) }
        _uiState.update { it.copy(selectedPreset = name, bandLevels = interpolated) }
        persistBandsAndPreset()
    }

    fun updateBandLevel(index: Int, value: Int, persistImmediately: Boolean = false) {
        val current = _uiState.value.bandLevels
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { this[index] = value }
        AudioEqualizerHelper.setBandLevel(index, value)
        _uiState.update { it.copy(bandLevels = updated, selectedPreset = "custom") }
        if (persistImmediately) persistBandsAndPreset()
    }

    fun persistBandsAndPreset() {
        persist { snap ->
            prefs.setEqBandLevels(snap.bandLevels)
            prefs.setEqPreset(snap.selectedPreset)
        }
    }

    fun setBassBoost(value: Int) {
        _uiState.update { it.copy(bassBoost = value) }
        AudioEqualizerHelper.setBassBoostStrength(value)
    }

    fun persistBassBoost() {
        persist { prefs.setEqBassBoost(it.bassBoost) }
    }

    fun setVirtualizer(value: Int) {
        _uiState.update { it.copy(virtualizer = value) }
        AudioEqualizerHelper.setVirtualizerStrength(value)
    }

    fun persistVirtualizer() {
        persist { prefs.setEqVirtualizer(it.virtualizer) }
    }

    fun setOutputGain(value: Int) {
        val clamped = value.coerceIn(0, 1500)
        _uiState.update { it.copy(outputGain = clamped) }
        AudioEqualizerHelper.setOutputGainMb(clamped)
    }

    fun persistOutputGain() {
        persist { prefs.setEqOutputGainMb(it.outputGain) }
    }

    fun setDsp(config: SpatialDspConfig) {
        SpatialDspSettings.config = config
        _uiState.update { it.copy(dsp = config) }
    }

    fun persistDsp() {
        val config = _uiState.value.dsp
        viewModelScope.launch { prefs.setSpatialDsp(config) }
    }

    fun resetAll() {
        setDsp(SpatialDspConfig())
        persistDsp()
        val zeroed = List(_uiState.value.bandLevels.size) { 0 }
        zeroed.indices.forEach { AudioEqualizerHelper.setBandLevel(it, 0) }
        AudioEqualizerHelper.setBassBoostStrength(0)
        AudioEqualizerHelper.setVirtualizerStrength(0)
        AudioEqualizerHelper.setOutputGainMb(0)
        _uiState.update {
            it.copy(
                bandLevels = zeroed,
                bassBoost = 0,
                virtualizer = 0,
                outputGain = 0,
                selectedPreset = "flat"
            )
        }
        persist {
            prefs.setEqBandLevels(zeroed)
            prefs.setEqPreset("flat")
            prefs.setEqBassBoost(0)
            prefs.setEqVirtualizer(0)
            prefs.setEqOutputGainMb(0)
        }
    }
}
