package com.example.tsuki.playback

import com.example.tsuki.playback.audio.AudioOutputCandidate
import com.example.tsuki.playback.audio.AudioOutputKind
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.deduplicateAndSortAudioOutputs
import com.example.tsuki.playback.audio.findMatchingAudioOutputIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioOutputRoutePolicyTest {

    @Test
    fun `deduplicateAndSortAudioOutputs merges same type and productName and sorts by priority`() {
        val candidates = listOf(
            AudioOutputCandidate(
                deviceType = 2,
                kind = AudioOutputKind.SPEAKER,
                name = "Speaker",
                typeLabel = "Speaker",
                rawProductName = "Pixel",
                address = "",
                priority = 1
            ),
            AudioOutputCandidate(
                deviceType = 8,
                kind = AudioOutputKind.BLUETOOTH,
                name = "Sony WH-1000XM5",
                typeLabel = "Bluetooth",
                rawProductName = "Sony WH-1000XM5",
                address = "",
                priority = 6
            ),
            AudioOutputCandidate(
                deviceType = 8,
                kind = AudioOutputKind.BLUETOOTH,
                name = "Sony WH-1000XM5",
                typeLabel = "Bluetooth",
                rawProductName = "sony wh-1000xm5",
                address = "AA:BB:CC:DD:EE:FF",
                priority = 6
            ),
            AudioOutputCandidate(
                deviceType = 3,
                kind = AudioOutputKind.WIRED_HEADPHONES,
                name = "Wired headphones",
                typeLabel = "Wired headphones",
                rawProductName = "",
                address = "",
                priority = 5
            )
        )

        val result = deduplicateAndSortAudioOutputs(candidates)

        assertEquals(3, result.size)
        assertEquals(AudioOutputKind.BLUETOOTH, result[0].kind)
        assertEquals("AA:BB:CC:DD:EE:FF", result[0].address)
        assertEquals(AudioOutputKind.WIRED_HEADPHONES, result[1].kind)
        assertEquals(AudioOutputKind.SPEAKER, result[2].kind)
    }

    @Test
    fun `findMatchingAudioOutputIndex prefers address then productName then type and returns -1 if absent`() {
        val candidates = listOf(
            AudioOutputCandidate(
                deviceType = 8,
                kind = AudioOutputKind.BLUETOOTH,
                name = "Buds A",
                typeLabel = "Bluetooth",
                rawProductName = "Buds A",
                address = "11:22:33:44:55:66",
                priority = 6
            ),
            AudioOutputCandidate(
                deviceType = 8,
                kind = AudioOutputKind.BLUETOOTH,
                name = "Buds B",
                typeLabel = "Bluetooth",
                rawProductName = "Buds B",
                address = "AA:BB:CC:DD:EE:FF",
                priority = 6
            ),
            AudioOutputCandidate(
                deviceType = 2,
                kind = AudioOutputKind.SPEAKER,
                name = "Speaker",
                typeLabel = "Speaker",
                rawProductName = "Phone",
                address = "",
                priority = 1
            )
        )

        assertEquals(
            1,
            findMatchingAudioOutputIndex(
                candidates,
                AudioOutputPreference(deviceType = 8, productName = "Buds A", address = "AA:BB:CC:DD:EE:FF")
            )
        )
        assertEquals(
            1,
            findMatchingAudioOutputIndex(
                candidates,
                AudioOutputPreference(deviceType = 8, productName = "buds b", address = "")
            )
        )
        assertEquals(
            2,
            findMatchingAudioOutputIndex(
                candidates,
                AudioOutputPreference(deviceType = 2, productName = "Different", address = "")
            )
        )
        assertEquals(
            -1,
            findMatchingAudioOutputIndex(
                candidates,
                AudioOutputPreference(deviceType = 22, productName = "USB DAC", address = "")
            )
        )
    }

    @Test
    fun `deduplicateAndSortAudioOutputs drops SCO entry when same headset has a media entry`() {
        fun bluetooth(type: Int) = AudioOutputCandidate(
            deviceType = type,
            kind = AudioOutputKind.BLUETOOTH,
            name = "Buds",
            typeLabel = "Bluetooth",
            rawProductName = "Buds",
            address = "",
            priority = 6
        )

        assertEquals(listOf(8), deduplicateAndSortAudioOutputs(listOf(bluetooth(7), bluetooth(8))).map { it.deviceType })
        assertEquals(listOf(7), deduplicateAndSortAudioOutputs(listOf(bluetooth(7))).map { it.deviceType })
    }
}
