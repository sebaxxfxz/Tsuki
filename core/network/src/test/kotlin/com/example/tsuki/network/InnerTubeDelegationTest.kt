package com.example.tsuki.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeDelegationTest {

    @Test
    fun innerTubeClient_implementsContractsAndSanitizesDataSyncId() {
        val client = TSukiInnerTubeClient()
        assertTrue(client is InnerTubeSearchApi)
        assertTrue(client is InnerTubeBrowseApi)
        assertTrue(client is InnerTubePlayerApi)
        assertTrue(client is InnerTubeChannelApi)
        assertTrue(client is InnerTubeMutationsApi)
        assertEquals("12345", client.sanitizeDataSyncId("12345||0"))
        assertNull(client.sanitizeDataSyncId("||0"))
    }

    @Test
    fun audioQualityPolicy_usesModuleConstants() {
        assertEquals("AUTO", AudioQualityPolicy.QUALITY_AUTO)
        assertEquals("HIGH", AudioQualityPolicy.QUALITY_HIGH)
        assertEquals("MEDIUM", AudioQualityPolicy.QUALITY_MEDIUM)
        assertEquals("LOW", AudioQualityPolicy.QUALITY_LOW)
        assertEquals(AudioQualityPolicy.QUALITY_LOW, AudioQualityPolicy.computeEffective("HIGH", dataSaver = true, metered = false))
        assertEquals(AudioQualityPolicy.QUALITY_MEDIUM, AudioQualityPolicy.computeEffective("AUTO", dataSaver = false, metered = true))
        assertEquals(AudioQualityPolicy.QUALITY_HIGH, AudioQualityPolicy.computeEffective("AUTO", dataSaver = false, metered = false))
    }

    @Test
    fun subtitleFormatting_cleansSeparators() {
        assertEquals("Artist • Album", formatSubtitleRuns(listOf("Artist", "•", " ", "Album")))
        assertEquals("One • Two", cleanCachedSubtitle("One • • Two"))
    }
}
