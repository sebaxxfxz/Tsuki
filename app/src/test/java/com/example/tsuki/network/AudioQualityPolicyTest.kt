package com.example.tsuki.network

import com.example.tsuki.data.local.PlayerPreferences
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Test

class AudioQualityPolicyTest {

    private data class FakeStream(val bitrate: Int)

    private val streams = listOf(FakeStream(256_000), FakeStream(128_000), FakeStream(64_000), FakeStream(48_000))

    @After
    fun reset() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_HIGH
        AudioQualityPolicy.setDataSaverActive(false)
    }

    @Test
    fun `low picks lowest available under 64k`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_LOW
        assertEquals(64_000, AudioQualityPolicy.selectStream(streams) { it.bitrate }?.bitrate)
    }

    @Test
    fun `low falls back to lowest stream when nothing under target`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_LOW
        val high = listOf(FakeStream(256_000), FakeStream(128_000))
        assertEquals(128_000, AudioQualityPolicy.selectStream(high) { it.bitrate }?.bitrate)
    }

    @Test
    fun `medium picks 128k`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_MEDIUM
        assertEquals(128_000, AudioQualityPolicy.selectStream(streams) { it.bitrate }?.bitrate)
    }

    @Test
    fun `high picks first stream`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_HIGH
        assertEquals(256_000, AudioQualityPolicy.selectStream(streams) { it.bitrate }?.bitrate)
    }

    @Test
    fun `low and medium differ on the same stream list`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_LOW
        val low = AudioQualityPolicy.selectStream(streams) { it.bitrate }
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_MEDIUM
        val medium = AudioQualityPolicy.selectStream(streams) { it.bitrate }
        assertEquals(true, low?.bitrate != medium?.bitrate)
    }

    @Test
    fun `data saver on metered network forces low`() {
        assertEquals(
            PlayerPreferences.AUDIO_QUALITY_LOW,
            AudioQualityPolicy.computeEffective(PlayerPreferences.AUDIO_QUALITY_HIGH, dataSaver = true, metered = true)
        )
    }

    @Test
    fun `auto resolves to medium on metered and high otherwise`() {
        assertEquals(
            PlayerPreferences.AUDIO_QUALITY_MEDIUM,
            AudioQualityPolicy.computeEffective(PlayerPreferences.AUDIO_QUALITY_AUTO, dataSaver = false, metered = true)
        )
        assertEquals(
            PlayerPreferences.AUDIO_QUALITY_HIGH,
            AudioQualityPolicy.computeEffective(PlayerPreferences.AUDIO_QUALITY_AUTO, dataSaver = false, metered = false)
        )
    }

    @Test
    fun `user choice is respected when no override applies`() {
        assertEquals(
            PlayerPreferences.AUDIO_QUALITY_MEDIUM,
            AudioQualityPolicy.computeEffective(PlayerPreferences.AUDIO_QUALITY_MEDIUM, dataSaver = false, metered = true)
        )
    }

    @Test
    fun `empty stream list returns null`() {
        assertEquals(null, AudioQualityPolicy.selectStream(emptyList<FakeStream>()) { it.bitrate })
    }

    private data class FakeCodecStream(val bitrate: Int, val isOpus: Boolean)

    @Test
    fun `kbps bitrates normalize to bps so low does not pick highest stream`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_LOW
        val kbpsStreams = listOf(
            FakeCodecStream(160, isOpus = true),
            FakeCodecStream(128, isOpus = false),
            FakeCodecStream(70, isOpus = true),
            FakeCodecStream(50, isOpus = true),
            FakeCodecStream(48, isOpus = false)
        )
        val picked = AudioQualityPolicy.selectStream(
            streams = kbpsStreams,
            bitrateOf = { it.bitrate },
            isOpus = { it.isOpus }
        )
        assertEquals(70, picked?.bitrate)
        assertEquals(true, picked?.isOpus)
    }

    @Test
    fun `data saver forces low even on unmetered network and builds quality cache key`() {
        assertEquals(
            PlayerPreferences.AUDIO_QUALITY_LOW,
            AudioQualityPolicy.computeEffective(PlayerPreferences.AUDIO_QUALITY_HIGH, dataSaver = true, metered = false)
        )
        assertEquals("abc12345678_audio_low", AudioQualityPolicy.audioCacheKey("abc12345678", PlayerPreferences.AUDIO_QUALITY_LOW))
    }

    @Test
    fun `saver forces low on unmetered and prefers 50k opus under saver ceiling`() {
        AudioQualityPolicy.setDataSaverActive(true)
        AudioQualityPolicy.effectiveQuality = AudioQualityPolicy.computeEffective(
            userQuality = PlayerPreferences.AUDIO_QUALITY_HIGH,
            dataSaver = true,
            metered = false
        )
        val candidatesWith50k = listOf(
            FakeCodecStream(256_000, isOpus = true),
            FakeCodecStream(128_000, isOpus = false),
            FakeCodecStream(70_000, isOpus = true),
            FakeCodecStream(50_000, isOpus = true),
            FakeCodecStream(48_000, isOpus = false)
        )
        val picked50k = AudioQualityPolicy.selectStream(candidatesWith50k, { it.bitrate }, { it.isOpus })
        assertEquals(50_000, picked50k?.bitrate)
        assertEquals(true, picked50k?.isOpus)
        assertEquals(true, AudioQualityPolicy.isActive())

        val candidatesWithOpus249 = listOf(
            FakeCodecStream(256_000, isOpus = true),
            FakeCodecStream(128_000, isOpus = false),
            FakeCodecStream(70_000, isOpus = true),
            FakeCodecStream(57_000, isOpus = true),
            FakeCodecStream(48_000, isOpus = false)
        )
        val pickedOpus249 = AudioQualityPolicy.selectStream(candidatesWithOpus249, { it.bitrate }, { it.isOpus })
        assertEquals(57_000, pickedOpus249?.bitrate)
        assertEquals(true, pickedOpus249?.isOpus)

        val candidatesNo50k = listOf(
            FakeCodecStream(256_000, isOpus = true),
            FakeCodecStream(128_000, isOpus = false),
            FakeCodecStream(70_000, isOpus = true)
        )
        val pickedFallback = AudioQualityPolicy.selectStream(candidatesNo50k, { it.bitrate }, { it.isOpus })
        assertEquals(70_000, pickedFallback?.bitrate)
        assertEquals(true, pickedFallback?.isOpus)
    }

    @Test
    fun `low never exceeds ceiling when a stream under it exists`() {
        AudioQualityPolicy.effectiveQuality = PlayerPreferences.AUDIO_QUALITY_LOW
        val candidates = listOf(
            FakeCodecStream(160_000, isOpus = true),
            FakeCodecStream(96_000, isOpus = true),
            FakeCodecStream(72_000, isOpus = false),
            FakeCodecStream(64_000, isOpus = true)
        )
        val picked = AudioQualityPolicy.selectStream(candidates, { it.bitrate }, { it.isOpus })
        assertEquals(64_000, picked?.bitrate)
        assertEquals(true, (picked?.bitrate ?: Int.MAX_VALUE) <= AudioQualityPolicy.LOW_TARGET_BITRATE)
    }
}
