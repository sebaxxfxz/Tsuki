package com.example.tsuki.network

object DataSaverNetworkPolicy {

    private const val LOW_TARGET_BITRATE_BPS = 72_000

    private fun normalizeBitrateBps(raw: Int): Int = if (raw in 1..2_000) raw * 1_000 else raw

    fun shouldSkipAutoNetwork(
        isDataSaver: Boolean,
        isManualRefresh: Boolean,
        hasValidCache: Boolean
    ): Boolean = isDataSaver && !isManualRefresh && hasValidCache

    fun shouldRunAutoDiscovery(isDataSaver: Boolean): Boolean = !isDataSaver

    fun shouldPrefetchSearchTabs(isDataSaver: Boolean): Boolean = !isDataSaver

    fun shouldAutoLoadLyricsOnPlay(
        isDataSaver: Boolean,
        forceRefresh: Boolean
    ): Boolean = forceRefresh || !isDataSaver

    fun shouldRunWordSyncedUpgrade(isDataSaver: Boolean): Boolean = !isDataSaver

    fun shouldAutoExtendQueue(isDataSaver: Boolean): Boolean = !isDataSaver

    fun shouldAutoLoadMoreShorts(isDataSaver: Boolean): Boolean = !isDataSaver

    fun effectiveRssChannelLimit(
        isDataSaver: Boolean,
        defaultLimit: Int,
        saverLimit: Int
    ): Int = if (isDataSaver) saverLimit else defaultLimit

    fun effectiveRssItemsPerChannel(
        isDataSaver: Boolean,
        defaultLimit: Int,
        saverLimit: Int
    ): Int = if (isDataSaver) saverLimit else defaultLimit

    fun effectiveRssParallelism(
        isDataSaver: Boolean,
        defaultParallelism: Int,
        saverParallelism: Int
    ): Int = if (isDataSaver) saverParallelism else defaultParallelism

    fun selectDownloadAudioUrl(
        policyAudioUrl: String?,
        aacAudioUrl: String?,
        aacBitrateBps: Int,
        progressiveVideoUrl: String?,
        isDataSaver: Boolean
    ): String? {
        if (!isDataSaver) {
            return policyAudioUrl ?: aacAudioUrl ?: progressiveVideoUrl
        }
        if (!policyAudioUrl.isNullOrBlank()) return policyAudioUrl
        if (!aacAudioUrl.isNullOrBlank() &&
            aacBitrateBps > 0 &&
            normalizeBitrateBps(aacBitrateBps) <= LOW_TARGET_BITRATE_BPS
        ) {
            return aacAudioUrl
        }
        return null
    }
}
