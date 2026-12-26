package com.example.tsuki.playback.audio

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DeviceEqProfile(
    val deviceKey: String,
    val displayName: String,
    val kind: String,
    val eqEnabled: Boolean,
    val preset: String,
    val bandLevels: List<Int>,
    val bassBoost: Int,
    val virtualizer: Int,
    val outputGainMb: Int
)

private val whitespace = Regex("\\s+")
private val profilesJson = Json { ignoreUnknownKeys = true }

fun buildDeviceEqKey(device: AudioOutputDevice): String = when (device.kind) {
    AudioOutputKind.SPEAKER, AudioOutputKind.EARPIECE -> "speaker"
    else -> "${device.kind.name.lowercase()}:${device.name.trim().lowercase().replace(whitespace, " ")}"
}

fun encodeDeviceEqProfiles(profiles: Map<String, DeviceEqProfile>): String =
    profilesJson.encodeToString(profiles)

fun decodeDeviceEqProfiles(json: String?): Map<String, DeviceEqProfile> =
    json?.let { runCatching { profilesJson.decodeFromString<Map<String, DeviceEqProfile>>(it) }.getOrNull() }.orEmpty()

fun resolveDeviceEqProfile(
    deviceKey: String,
    autoEnabled: Boolean,
    profiles: Map<String, DeviceEqProfile>,
    global: DeviceEqProfile
): DeviceEqProfile = if (autoEnabled) profiles[deviceKey] ?: global else global
