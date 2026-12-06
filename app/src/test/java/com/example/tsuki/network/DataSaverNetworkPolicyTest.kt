package com.example.tsuki.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataSaverNetworkPolicyTest {

    @Test
    fun autoNetworkSkipsWhenSaverAndCachePresentButAllowsManualRefresh() {
        assertTrue(DataSaverNetworkPolicy.shouldSkipAutoNetwork(isDataSaver = true, isManualRefresh = false, hasValidCache = true))
        assertFalse(DataSaverNetworkPolicy.shouldSkipAutoNetwork(isDataSaver = true, isManualRefresh = true, hasValidCache = true))
        assertFalse(DataSaverNetworkPolicy.shouldSkipAutoNetwork(isDataSaver = true, isManualRefresh = false, hasValidCache = false))
        assertFalse(DataSaverNetworkPolicy.shouldSkipAutoNetwork(isDataSaver = false, isManualRefresh = false, hasValidCache = true))
    }

    @Test
    fun saverDisablesBackgroundDiscoveryPrefetchAutoQueueAndLyricsUpgrade() {
        assertFalse(DataSaverNetworkPolicy.shouldRunAutoDiscovery(isDataSaver = true))
        assertFalse(DataSaverNetworkPolicy.shouldPrefetchSearchTabs(isDataSaver = true))
        assertFalse(DataSaverNetworkPolicy.shouldAutoLoadLyricsOnPlay(isDataSaver = true, forceRefresh = false))
        assertTrue(DataSaverNetworkPolicy.shouldAutoLoadLyricsOnPlay(isDataSaver = true, forceRefresh = true))
        assertFalse(DataSaverNetworkPolicy.shouldRunWordSyncedUpgrade(isDataSaver = true))
        assertFalse(DataSaverNetworkPolicy.shouldAutoExtendQueue(isDataSaver = true))
        assertFalse(DataSaverNetworkPolicy.shouldAutoLoadMoreShorts(isDataSaver = true))

        assertTrue(DataSaverNetworkPolicy.shouldRunAutoDiscovery(isDataSaver = false))
        assertTrue(DataSaverNetworkPolicy.shouldPrefetchSearchTabs(isDataSaver = false))
        assertTrue(DataSaverNetworkPolicy.shouldAutoLoadLyricsOnPlay(isDataSaver = false, forceRefresh = false))
        assertTrue(DataSaverNetworkPolicy.shouldRunWordSyncedUpgrade(isDataSaver = false))
        assertTrue(DataSaverNetworkPolicy.shouldAutoExtendQueue(isDataSaver = false))
        assertTrue(DataSaverNetworkPolicy.shouldAutoLoadMoreShorts(isDataSaver = false))
    }

    @Test
    fun rssLimitsCapOnlyWhenSaverActive() {
        assertEquals(8, DataSaverNetworkPolicy.effectiveRssChannelLimit(true, 30, 8))
        assertEquals(30, DataSaverNetworkPolicy.effectiveRssChannelLimit(false, 30, 8))
        assertEquals(2, DataSaverNetworkPolicy.effectiveRssItemsPerChannel(true, 4, 2))
        assertEquals(4, DataSaverNetworkPolicy.effectiveRssItemsPerChannel(false, 4, 2))
        assertEquals(2, DataSaverNetworkPolicy.effectiveRssParallelism(true, 8, 2))
        assertEquals(8, DataSaverNetworkPolicy.effectiveRssParallelism(false, 8, 2))
    }

    @Test
    fun downloadAudioUrlNeverFallsBackToProgressiveVideoInSaver() {
        assertEquals(
            "https://audio.opus.64k",
            DataSaverNetworkPolicy.selectDownloadAudioUrl(
                policyAudioUrl = "https://audio.opus.64k",
                aacAudioUrl = "https://audio.aac.256k",
                aacBitrateBps = 256_000,
                progressiveVideoUrl = "https://video.720p",
                isDataSaver = true
            )
        )
        assertNull(
            DataSaverNetworkPolicy.selectDownloadAudioUrl(
                policyAudioUrl = null,
                aacAudioUrl = "https://audio.aac.128k",
                aacBitrateBps = 128_000,
                progressiveVideoUrl = "https://video.720p",
                isDataSaver = true
            )
        )
        assertEquals(
            "https://audio.aac.64k",
            DataSaverNetworkPolicy.selectDownloadAudioUrl(
                policyAudioUrl = null,
                aacAudioUrl = "https://audio.aac.64k",
                aacBitrateBps = 64_000,
                progressiveVideoUrl = "https://video.720p",
                isDataSaver = true
            )
        )
        assertEquals(
            "https://video.720p",
            DataSaverNetworkPolicy.selectDownloadAudioUrl(
                policyAudioUrl = null,
                aacAudioUrl = null,
                aacBitrateBps = 0,
                progressiveVideoUrl = "https://video.720p",
                isDataSaver = false
            )
        )
    }
}
