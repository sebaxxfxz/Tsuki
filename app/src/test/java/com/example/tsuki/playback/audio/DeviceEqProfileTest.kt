package com.example.tsuki.playback.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceEqProfileTest {

    private val global = DeviceEqProfile("", "", "", true, "flat", listOf(0, 0, 0, 0, 0), 0, 0, 0)
    private val headset = DeviceEqProfile(
        "bluetooth:ugreen hitune max5c", "UGREEN HiTune Max5c", "BLUETOOTH",
        true, "bass", listOf(700, 500, 0, -100, -200), 400, 200, 600
    )
    private val profiles = mapOf(headset.deviceKey to headset)

    private fun key(kind: AudioOutputKind, name: String) = buildDeviceEqKey(AudioOutputDevice(kind, name, ""))

    @Test
    fun keyNormalizesCaseAndWhitespace() {
        assertEquals(headset.deviceKey, key(AudioOutputKind.BLUETOOTH, "  UGREEN   HiTune\tMax5c "))
    }

    @Test
    fun builtInOutputsShareLanguageIndependentKey() {
        assertEquals("speaker", key(AudioOutputKind.SPEAKER, "Altavoz"))
        assertEquals("speaker", key(AudioOutputKind.EARPIECE, "Earpiece"))
    }

    @Test
    fun jsonRoundTripPreservesProfiles() {
        assertEquals(profiles, decodeDeviceEqProfiles(encodeDeviceEqProfiles(profiles)))
    }

    @Test
    fun missingOrCorruptJsonYieldsNoProfiles() {
        assertTrue(decodeDeviceEqProfiles(null).isEmpty())
        assertTrue(decodeDeviceEqProfiles("{broken").isEmpty())
    }

    @Test
    fun resolvesDeviceProfileOrFallsBackToGlobal() {
        assertEquals(headset, resolveDeviceEqProfile(headset.deviceKey, true, profiles, global))
        assertEquals(global, resolveDeviceEqProfile("usb:dac", true, profiles, global))
        assertEquals(global, resolveDeviceEqProfile(headset.deviceKey, false, profiles, global))
    }
}
