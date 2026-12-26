package com.example.tsuki.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log

data class EqCapabilities(
    val bandCount: Int = 0,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val centerFreqMiliHz: List<Int> = emptyList(),
    val hasBassBoost: Boolean = false,
    val hasVirtualizer: Boolean = false,
    val hasLoudness: Boolean = false,
    val systemPresetNames: List<String> = emptyList()
)

fun computeLoudnessEnabled(eqEnabled: Boolean, outputGainMb: Int): Boolean =
    eqEnabled && outputGainMb > 0

fun isEffectAvailable(attached: Boolean, requestedLevel: Int): Boolean =
    attached || requestedLevel <= 0

fun clampBandLevel(levelMb: Int, minMb: Int, maxMb: Int): Int {
    val low = minOf(minMb, maxMb)
    val high = maxOf(minMb, maxMb)
    return levelMb.coerceIn(low, high)
}

fun interpolateEqBands(
    presetLevels: List<Int>,
    targetCount: Int,
    minMb: Int,
    maxMb: Int
): List<Int> {
    if (targetCount <= 0 || presetLevels.isEmpty()) return emptyList()
    if (targetCount == presetLevels.size) {
        return presetLevels.map { clampBandLevel(it, minMb, maxMb) }
    }
    return (0 until targetCount).map { i ->
        val raw = if (targetCount == 1) {
            presetLevels.first()
        } else {
            val fraction = i.toFloat() / (targetCount - 1).coerceAtLeast(1)
            val presetIdxFloat = fraction * (presetLevels.size - 1)
            val lowerIdx = presetIdxFloat.toInt().coerceIn(0, presetLevels.size - 1)
            val upperIdx = (lowerIdx + 1).coerceAtMost(presetLevels.size - 1)
            val t = presetIdxFloat - lowerIdx
            (presetLevels[lowerIdx] + t * (presetLevels[upperIdx] - presetLevels[lowerIdx])).toInt()
        }
        clampBandLevel(raw, minMb, maxMb)
    }
}

object AudioEqualizerHelper {

    private const val TAG = "AudioEq"

    @Volatile private var equalizer: Equalizer? = null
    @Volatile private var bassBoost: BassBoost? = null
    @Volatile private var virtualizer: Virtualizer? = null
    @Volatile private var loudness: LoudnessEnhancer? = null
    @Volatile private var currentSessionId: Int = 0
    @Volatile private var lastOutputGainMb: Int = 0
    @Volatile private var isEnabled: Boolean = false
    private var requestedEnabled: Boolean = false
    private var bypassed: Boolean = false
    @Volatile private var bassBoostStrength: Int = 0
    @Volatile private var virtualizerStrength: Int = 0
    private val bandLevelsMap = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    @Volatile private var secondaryEqualizer: Equalizer? = null
    @Volatile private var secondaryBassBoost: BassBoost? = null
    @Volatile private var secondaryVirtualizer: Virtualizer? = null
    @Volatile private var secondaryLoudness: LoudnessEnhancer? = null
    @Volatile private var secondarySessionId: Int = 0
    @Volatile private var cachedCapabilities: EqCapabilities? = null

    private val _sessionState = kotlinx.coroutines.flow.MutableStateFlow(0)
    val sessionState: kotlinx.coroutines.flow.StateFlow<Int> = _sessionState

    val capabilities: EqCapabilities
        get() = probeCapabilitiesIfNeeded()

    fun probeCapabilitiesIfNeeded(): EqCapabilities = synchronized(this) {
        equalizer?.let { eq ->
            val caps = readCapabilitiesFrom(
                eq,
                isEffectAvailable(bassBoost != null, bassBoostStrength),
                isEffectAvailable(virtualizer != null, virtualizerStrength),
                isEffectAvailable(loudness != null, lastOutputGainMb)
            )
            if (caps.bandCount > 0) {
                cachedCapabilities = caps
                return@synchronized caps
            }
        }
        cachedCapabilities?.let { return@synchronized it }
        val sid = currentSessionId
        if (sid == 0) return@synchronized EqCapabilities()
        val probeEq = try { Equalizer(0, sid) } catch (_: Exception) { null }
            ?: return@synchronized EqCapabilities()
        val hasBb = try { BassBoost(0, sid).also { it.release() }; true } catch (_: Exception) { false }
        val hasVz = try { Virtualizer(0, sid).also { it.release() }; true } catch (_: Exception) { false }
        val hasLd = try { LoudnessEnhancer(sid).also { it.release() }; true } catch (_: Exception) { false }
        val caps = readCapabilitiesFrom(probeEq, hasBb, hasVz, hasLd)
        try { probeEq.release() } catch (_: Exception) {}
        if (caps.bandCount > 0) cachedCapabilities = caps
        caps
    }

    private fun readCapabilitiesFrom(
        eq: Equalizer,
        hasBb: Boolean,
        hasVz: Boolean,
        hasLd: Boolean
    ): EqCapabilities {
        return try {
            val range = eq.bandLevelRange
            EqCapabilities(
                bandCount = eq.numberOfBands.toInt(),
                minLevelMb = range?.get(0)?.toInt() ?: -1500,
                maxLevelMb = range?.get(1)?.toInt() ?: 1500,
                centerFreqMiliHz = (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) },
                hasBassBoost = hasBb,
                hasVirtualizer = hasVz,
                hasLoudness = hasLd,
                systemPresetNames = try {
                    (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
                } catch (_: Exception) { emptyList() }
            )
        } catch (e: Exception) {
            Log.w(TAG, "capabilities error: ${e.message}")
            EqCapabilities()
        }
    }

    fun initAudioEffects(audioSessionId: Int) {
        synchronized(this) {
            if (audioSessionId == 0) return
            if (currentSessionId == audioSessionId && (!isEnabled || equalizer != null)) {
                _sessionState.value = audioSessionId
                return
            }
            releaseEffectsOnly()
            currentSessionId = audioSessionId
            _sessionState.value = audioSessionId
            if (!isEnabled) {
                return
            }
            attachPrimaryEffectsLocked(audioSessionId)
        }
    }

    private fun attachPrimaryEffectsLocked(audioSessionId: Int) {
        try {
            val eq = try { Equalizer(0, audioSessionId) } catch (e: Exception) {
                Log.w(TAG, "Equalizer init failed: ${e.message}")
                null
            }
            equalizer = eq
            val bb = if (bassBoostStrength > 0) {
                try { BassBoost(0, audioSessionId) } catch (_: Exception) { null }
            } else null
            bassBoost = bb
            val vz = if (virtualizerStrength > 0) {
                try { Virtualizer(0, audioSessionId) } catch (_: Exception) { null }
            } else null
            virtualizer = vz
            val ld = if (computeLoudnessEnabled(isEnabled, lastOutputGainMb)) {
                try { LoudnessEnhancer(audioSessionId) } catch (_: Exception) { null }
            } else null
            loudness = ld

            if (eq != null) {
                val range = try { eq.bandLevelRange } catch (_: Exception) { null }
                val minMb = range?.getOrNull(0)?.toInt() ?: -1500
                val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
                bandLevelsMap.forEach { (band, level) ->
                    val clamped = clampBandLevel(level, minMb, maxMb)
                    try { eq.setBandLevel(band.toShort(), clamped.toShort()) } catch (_: Exception) {}
                }
                try { eq.enabled = isEnabled } catch (_: Exception) {}
                cachedCapabilities = readCapabilitiesFrom(
                    eq,
                    isEffectAvailable(bb != null, bassBoostStrength),
                    isEffectAvailable(vz != null, virtualizerStrength),
                    isEffectAvailable(ld != null, lastOutputGainMb)
                )
            }
            if (bb != null && bassBoostStrength > 0) {
                try { bb.setStrength(bassBoostStrength.toShort()) } catch (_: Exception) {}
                try { bb.enabled = isEnabled } catch (_: Exception) {}
            }
            if (vz != null && virtualizerStrength > 0) {
                try { vz.setStrength(virtualizerStrength.toShort()) } catch (_: Exception) {}
                try { vz.enabled = isEnabled } catch (_: Exception) {}
            }
            if (ld != null && lastOutputGainMb > 0) {
                try { ld.setTargetGain(lastOutputGainMb.coerceIn(0, 1500)) } catch (_: Exception) {}
                try { ld.enabled = computeLoudnessEnabled(isEnabled, lastOutputGainMb) } catch (_: Exception) {}
            }

            Log.d(TAG, "Audio effects attached to session $audioSessionId bands=${equalizer?.numberOfBands} loudness=${loudness != null}")
        } catch (e: Exception) {
            Log.e(TAG, "initAudioEffects failed", e)
        }
    }

    fun initSecondaryAudioEffects(audioSessionId: Int) {
        synchronized(this) {
            if (audioSessionId == 0 || audioSessionId == currentSessionId) return
            releaseSecondaryInternal()
            if (!isEnabled) return
            try {
                secondarySessionId = audioSessionId
                val eq = Equalizer(0, audioSessionId)
                secondaryEqualizer = eq
                val bb = if (bassBoostStrength > 0) try { BassBoost(0, audioSessionId) } catch (_: Exception) { null } else null
                secondaryBassBoost = bb
                val vz = if (virtualizerStrength > 0) try { Virtualizer(0, audioSessionId) } catch (_: Exception) { null } else null
                secondaryVirtualizer = vz
                val ld = if (computeLoudnessEnabled(true, lastOutputGainMb)) try { LoudnessEnhancer(audioSessionId) } catch (_: Exception) { null } else null
                secondaryLoudness = ld

                val range = try { eq.bandLevelRange } catch (_: Exception) { null }
                val minMb = range?.getOrNull(0)?.toInt() ?: -1500
                val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
                bandLevelsMap.forEach { (band, level) ->
                    val clamped = clampBandLevel(level, minMb, maxMb)
                    try { eq.setBandLevel(band.toShort(), clamped.toShort()) } catch (_: Exception) {}
                }
                if (bb != null && bassBoostStrength > 0) {
                    try { bb.setStrength(bassBoostStrength.toShort()) } catch (_: Exception) {}
                    try { bb.enabled = true } catch (_: Exception) {}
                }
                if (vz != null && virtualizerStrength > 0) {
                    try { vz.setStrength(virtualizerStrength.toShort()) } catch (_: Exception) {}
                    try { vz.enabled = true } catch (_: Exception) {}
                }
                if (ld != null && lastOutputGainMb > 0) {
                    try { ld.setTargetGain(lastOutputGainMb.coerceIn(0, 1500)) } catch (_: Exception) {}
                    try { ld.enabled = true } catch (_: Exception) {}
                }
                eq.enabled = true
            } catch (e: Exception) {
                Log.e(TAG, "initSecondaryAudioEffects failed", e)
            }
        }
    }

    fun promoteSecondaryAudioEffects(audioSessionId: Int) {
        synchronized(this) {
            if (secondarySessionId != audioSessionId || secondaryEqualizer == null) {
                releaseSecondaryInternal()
                initAudioEffects(audioSessionId)
                return
            }
            releaseEffectsOnly()
            equalizer = secondaryEqualizer
            bassBoost = secondaryBassBoost
            virtualizer = secondaryVirtualizer
            loudness = secondaryLoudness
            secondaryEqualizer = null
            secondaryBassBoost = null
            secondaryVirtualizer = null
            secondaryLoudness = null
            secondarySessionId = 0
            currentSessionId = audioSessionId
            _sessionState.value = audioSessionId
        }
    }

    fun releaseSecondaryAudioEffects() {
        synchronized(this) {
            releaseSecondaryInternal()
        }
    }

    private fun releaseSecondaryInternal() {
        try { secondaryEqualizer?.release() } catch (_: Exception) {}
        try { secondaryBassBoost?.release() } catch (_: Exception) {}
        try { secondaryVirtualizer?.release() } catch (_: Exception) {}
        try { secondaryLoudness?.release() } catch (_: Exception) {}
        secondaryEqualizer = null
        secondaryBassBoost = null
        secondaryVirtualizer = null
        secondaryLoudness = null
        secondarySessionId = 0
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(this) {
            requestedEnabled = enabled
            applyEnabled(enabled && !bypassed)
        }
    }

    fun setBypassed(value: Boolean) {
        synchronized(this) {
            bypassed = value
            applyEnabled(requestedEnabled && !value)
        }
    }

    private fun applyEnabled(enabled: Boolean) {
        synchronized(this) {
            isEnabled = enabled
            try {
                if (!enabled) {
                    releaseEffectsOnly()
                    releaseSecondaryInternal()
                    return
                }
                if (equalizer == null && currentSessionId != 0) {
                    attachPrimaryEffectsLocked(currentSessionId)
                }
                equalizer?.enabled = true
                bassBoost?.enabled = bassBoostStrength > 0
                virtualizer?.enabled = virtualizerStrength > 0
                secondaryEqualizer?.enabled = true
                secondaryBassBoost?.enabled = bassBoostStrength > 0
                secondaryVirtualizer?.enabled = virtualizerStrength > 0
                val targetGain = lastOutputGainMb.coerceIn(0, 1500)
                val ldEnabled = computeLoudnessEnabled(true, lastOutputGainMb)
                loudness?.let {
                    it.setTargetGain(targetGain)
                    it.enabled = ldEnabled
                }
                secondaryLoudness?.let {
                    it.setTargetGain(targetGain)
                    it.enabled = ldEnabled
                }
            } catch (e: Exception) {
                Log.w(TAG, "setEnabled failed: ${e.message}")
            }
        }
    }

    fun setBandLevel(band: Int, levelMb: Int) {
        synchronized(this) {
            val eq = equalizer
            val clamped = if (eq != null) {
                val range = try { eq.bandLevelRange } catch (_: Exception) { null }
                val minMb = range?.getOrNull(0)?.toInt() ?: -1500
                val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
                clampBandLevel(levelMb, minMb, maxMb)
            } else {
                levelMb
            }
            bandLevelsMap[band] = clamped
            try {
                eq?.setBandLevel(band.toShort(), clamped.toShort())
                secondaryEqualizer?.setBandLevel(band.toShort(), clamped.toShort())
            } catch (e: Exception) {
                Log.w(TAG, "setBandLevel failed: ${e.message}")
            }
        }
    }

    fun setBassBoostStrength(strength: Int) {
        synchronized(this) {
            val clamped = strength.coerceIn(0, 1000)
            bassBoostStrength = clamped
            try {
                if (isEnabled && clamped > 0 && bassBoost == null && currentSessionId != 0) {
                    bassBoost = try { BassBoost(0, currentSessionId) } catch (_: Exception) { null }
                }
                bassBoost?.setStrength(clamped.toShort())
                bassBoost?.enabled = isEnabled && clamped > 0
                secondaryBassBoost?.setStrength(clamped.toShort())
                secondaryBassBoost?.enabled = isEnabled && clamped > 0
            } catch (e: Exception) {
                Log.w(TAG, "setBassBoost failed: ${e.message}")
            }
        }
    }

    fun setVirtualizerStrength(strength: Int) {
        synchronized(this) {
            val clamped = strength.coerceIn(0, 1000)
            virtualizerStrength = clamped
            try {
                if (isEnabled && clamped > 0 && virtualizer == null && currentSessionId != 0) {
                    virtualizer = try { Virtualizer(0, currentSessionId) } catch (_: Exception) { null }
                }
                virtualizer?.setStrength(clamped.toShort())
                virtualizer?.enabled = isEnabled && clamped > 0
                secondaryVirtualizer?.setStrength(clamped.toShort())
                secondaryVirtualizer?.enabled = isEnabled && clamped > 0
            } catch (e: Exception) {
                Log.w(TAG, "setVirtualizer failed: ${e.message}")
            }
        }
    }

    fun setOutputGainMb(gainMb: Int) {
        synchronized(this) {
            val clamped = gainMb.coerceIn(0, 1500)
            lastOutputGainMb = clamped
            val ldEnabled = computeLoudnessEnabled(isEnabled, clamped)
            val targetGain = if (isEnabled) clamped else 0
            try {
                if (ldEnabled && loudness == null && currentSessionId != 0) {
                    loudness = try { LoudnessEnhancer(currentSessionId) } catch (_: Exception) { null }
                }
                loudness?.setTargetGain(targetGain)
                loudness?.enabled = ldEnabled
                secondaryLoudness?.setTargetGain(targetGain)
                secondaryLoudness?.enabled = ldEnabled
            } catch (e: Exception) {
                Log.w(TAG, "setOutputGain failed: ${e.message}")
            }
        }
    }

    fun setOutputGainDb(gainDb: Float) {
        setOutputGainMb((gainDb * 100).toInt())
    }

    fun disableLegacyLoudness() {
        setOutputGainMb(lastOutputGainMb)
    }

    fun useSystemPreset(presetIndex: Int) {
        synchronized(this) {
            try {
                equalizer?.usePreset(presetIndex.toShort())
                secondaryEqualizer?.usePreset(presetIndex.toShort())
            } catch (e: Exception) {
                Log.w(TAG, "useSystemPreset failed: ${e.message}")
            }
        }
    }

    fun getCurrentPreset(): Int = synchronized(this) {
        try {
            equalizer?.currentPreset?.toInt() ?: -1
        } catch (_: Exception) { -1 }
    }

    private fun releaseEffectsOnly() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        try { loudness?.release() } catch (_: Exception) {}
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
    }

    private fun releaseInternal() {
        releaseEffectsOnly()
        currentSessionId = 0
        _sessionState.value = 0
    }

    fun release() {
        synchronized(this) {
            releaseInternal()
            releaseSecondaryInternal()
        }
    }
}
