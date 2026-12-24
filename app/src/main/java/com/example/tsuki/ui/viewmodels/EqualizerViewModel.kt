package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.playback.AudioEqualizerHelper
import com.example.tsuki.playback.EqCapabilities
import com.example.tsuki.playback.clampBandLevel
import com.example.tsuki.playback.interpolateEqBands
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    val capabilities: EqCapabilities = AudioEqualizerHelper.capabilities
)

class EqualizerViewModel(
    private val prefs: PlayerPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(EqualizerUiState())
    val uiState: StateFlow<EqualizerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val enabled = prefs.eqEnabled.first()
            val bass = prefs.eqBassBoost.first()
            val virt = prefs.eqVirtualizer.first()
            val gain = prefs.eqOutputGainMb.first()
            val preset = EqualizerPresets.normalizePresetKey(prefs.eqPreset.first())
            _uiState.update {
                it.copy(
                    eqEnabled = enabled,
                    bassBoost = bass,
                    virtualizer = virt,
                    outputGain = gain,
                    selectedPreset = preset
                )
            }
        }
        viewModelScope.launch {
            AudioEqualizerHelper.sessionState.collect {
                val caps = AudioEqualizerHelper.capabilities
                val count = if (caps.bandCount > 0) caps.bandCount else 5
                val currentLevels = _uiState.value.bandLevels
                val levels = if (currentLevels.size != count) {
                    val saved = prefs.eqBandLevels.first()
                    List(count) { index ->
                        clampBandLevel(saved.getOrNull(index) ?: 0, caps.minLevelMb, caps.maxLevelMb)
                    }
                } else currentLevels
                _uiState.update { it.copy(capabilities = caps, bandLevels = levels) }
            }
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
        viewModelScope.launch { prefs.setEqEnabled(enabled) }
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
        val snap = _uiState.value
        viewModelScope.launch {
            prefs.setEqBandLevels(snap.bandLevels)
            prefs.setEqPreset(snap.selectedPreset)
        }
    }

    fun setBassBoost(value: Int) {
        _uiState.update { it.copy(bassBoost = value) }
        AudioEqualizerHelper.setBassBoostStrength(value)
    }

    fun persistBassBoost() {
        val v = _uiState.value.bassBoost
        viewModelScope.launch { prefs.setEqBassBoost(v) }
    }

    fun setVirtualizer(value: Int) {
        _uiState.update { it.copy(virtualizer = value) }
        AudioEqualizerHelper.setVirtualizerStrength(value)
    }

    fun persistVirtualizer() {
        val v = _uiState.value.virtualizer
        viewModelScope.launch { prefs.setEqVirtualizer(v) }
    }

    fun setOutputGain(value: Int) {
        val clamped = value.coerceIn(0, 1500)
        _uiState.update { it.copy(outputGain = clamped) }
        AudioEqualizerHelper.setOutputGainMb(clamped)
    }

    fun persistOutputGain() {
        val v = _uiState.value.outputGain
        viewModelScope.launch { prefs.setEqOutputGainMb(v) }
    }

    fun resetAll() {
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
        viewModelScope.launch {
            prefs.setEqBandLevels(zeroed)
            prefs.setEqPreset("flat")
            prefs.setEqBassBoost(0)
            prefs.setEqVirtualizer(0)
            prefs.setEqOutputGainMb(0)
        }
    }
}
