package com.example.tsuki.data.subscriptions

import android.content.Context
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.auth.hasValidAuthCookie
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.TSukiChannelSubscription
import com.example.tsuki.data.local.TSukiSubscriptionRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.ChannelRssClient
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class SubscriptionFeedPage(
    val tracks: List<MediaTrack>,
    val continuation: String? = null,
    val isFromAccount: Boolean = false
)

class TSukiSubscriptionFeedRepository(private val context: Context) {

    companion object {
        private const val CACHE_TTL_MS = 5 * 60_000L
        private const val DATA_SAVER_CACHE_TTL_MS = 60 * 60_000L

        private fun effectiveCacheTtlMs(): Long =
            if (com.example.tsuki.network.AudioQualityPolicy.isActive()) DATA_SAVER_CACHE_TTL_MS else CACHE_TTL_MS

        private val cacheLock = Any()
        @Volatile private var cachedVideos: List<MediaTrack> = emptyList()
        @Volatile private var cachedContinuation: String? = null
        @Volatile private var cachedAccountId: String = ""
        @Volatile private var cachedAt = 0L
        @Volatile private var cachedIsFromAccount = false

        fun invalidateCache() {
            synchronized(cacheLock) {
                cachedVideos = emptyList()
                cachedContinuation = null
                cachedAccountId = ""
                cachedAt = 0L
                cachedIsFromAccount = false
            }
        }
    }

    private val subRepo = com.example.tsuki.di.koinGet<TSukiSubscriptionRepository>()
    private val authManager = com.example.tsuki.di.koinGet<YouTubeAuthManager>()
    private val innerTubeClient = com.example.tsuki.di.koinGet<TSukiInnerTubeClient>()
    private val rssClient = ChannelRssClient()
    private val extractor = YouTubeExtractor()

    suspend fun syncAccountChannels(): List<TSukiChannelSubscription> = withContext(Dispatchers.IO) {
        val account = authManager.getActiveAccount() ?: return@withContext emptyList()
        if (!hasValidAuthCookie(account.cookie)) return@withContext emptyList()
        val remote = innerTubeClient.fetchAccountSubscriptions(
            cookie = account.cookie,
            visitorData = account.visitorData,
            dataSyncId = account.dataSyncId
        )
        if (remote.isEmpty()) return@withContext emptyList()
        val existingById = try {
            subRepo.getAllSubscriptions().first().associateBy { it.channelId }
        } catch (_: Exception) {
            emptyMap()
        }
        val mapped = remote.map {
            val existingThumb = existingById[it.channelId]?.channelThumbnail.orEmpty()
            val normalizedRemote = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(it.avatarUrl).orEmpty()
            TSukiChannelSubscription(
                channelId = it.channelId,
                channelName = it.channelName,
                channelThumbnail = normalizedRemote.ifBlank { existingThumb }
            )
        }
        subRepo.subscribeAll(mapped)
        mapped
    }

    suspend fun loadFeedPage(
        continuation: String? = null,
        forceRefresh: Boolean = false
    ): SubscriptionFeedPage = withContext(Dispatchers.IO) {
        val account = authManager.getActiveAccount()
        val isSignedIn = account != null && hasValidAuthCookie(account.cookie)

        if (isSignedIn && account != null) {
            if (continuation == null && !forceRefresh) {
                synchronized(cacheLock) {
                    if (cachedVideos.isNotEmpty() &&
                        cachedAccountId == account.id &&
                        cachedIsFromAccount &&
                        System.currentTimeMillis() - cachedAt < effectiveCacheTtlMs()
                    ) {
                        return@withContext SubscriptionFeedPage(
                            tracks = cachedVideos,
                            continuation = cachedContinuation,
                            isFromAccount = true
                        )
                    }
                }
            }

            try {
                val isSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
                val shouldSyncChannels = continuation == null && (subRepo.getAllIds().isEmpty() || (forceRefresh && !isSaver))
                val (page, _) = supervisorScope {
                    val feedDeferred = async {
                        innerTubeClient.fetchSubscriptionsFeed(
                            cookie = account.cookie,
                            visitorData = account.visitorData,
                            continuation = continuation,
                            dataSyncId = account.dataSyncId
                        )
                    }
                    val syncDeferred = async {
                        if (shouldSyncChannels) {
                            try { syncAccountChannels() } catch (_: Exception) { emptyList() }
                        } else emptyList()
                    }
                    feedDeferred.await() to syncDeferred.await()
                }

                val blocked = try { HomePreferences(context).blockedChannels.first() } catch (_: Exception) { emptySet() }
                val combined = (page.tracks + page.shorts)
                    .distinctBy { it.id }
                    .filter { it.channelId.isNullOrBlank() || it.channelId !in blocked }

                if (continuation == null && combined.isNotEmpty()) {
                    synchronized(cacheLock) {
                        cachedVideos = combined
                        cachedContinuation = page.continuation
                        cachedAccountId = account.id
                        cachedAt = System.currentTimeMillis()
                        cachedIsFromAccount = true
                    }
                    return@withContext SubscriptionFeedPage(
                        tracks = combined,
                        continuation = page.continuation,
                        isFromAccount = true
                    )
                }

                if (continuation != null) {
                    return@withContext SubscriptionFeedPage(
                        tracks = combined,
                        continuation = page.continuation,
                        isFromAccount = true
                    )
                }
            } catch (_: Exception) {}
        }

        val fallback = getRecentVideos(forceRefresh = forceRefresh)
        SubscriptionFeedPage(tracks = fallback, continuation = null, isFromAccount = false)
    }

    suspend fun getRecentVideos(limit: Int = 80, forceRefresh: Boolean = false): List<MediaTrack> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            synchronized(cacheLock) {
                if (cachedVideos.isNotEmpty() && !cachedIsFromAccount && System.currentTimeMillis() - cachedAt < effectiveCacheTtlMs()) {
                    return@withContext cachedVideos.take(limit)
                }
            }
        }
        val ids = try { subRepo.getAllIds() } catch (_: Exception) { emptySet() }
        if (ids.isEmpty()) return@withContext emptyList()
        val isSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
        val maxChannels = com.example.tsuki.network.DataSaverNetworkPolicy.effectiveRssChannelLimit(isSaver, 30, 8)
        val maxItemsPerChannel = com.example.tsuki.network.DataSaverNetworkPolicy.effectiveRssItemsPerChannel(isSaver, 4, 2)
        val semaphore = if (isSaver) kotlinx.coroutines.sync.Semaphore(
            com.example.tsuki.network.DataSaverNetworkPolicy.effectiveRssParallelism(true, 8, 2)
        ) else null
        val subThumbById = try {
            subRepo.getAllSubscriptions().first().associate { it.channelId to it.channelThumbnail }
        } catch (_: Exception) {
            emptyMap()
        }
        supervisorScope {
            val deferred = ids.take(maxChannels).map { id ->
                async {
                    val savedAvatar = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(subThumbById[id])
                    val fetch: suspend () -> List<MediaTrack> = {
                        try {
                            val rawList = withTimeoutOrNull(8000L) {
                                val rss = rssClient.fetchChannelVideos(id)
                                if (rss.isNotEmpty()) rss.take(maxItemsPerChannel)
                                else if (!isSaver) extractor.getChannelVideos(id).take(maxItemsPerChannel)
                                else emptyList()
                            } ?: emptyList()
                            if (savedAvatar != null) {
                                rawList.map { t ->
                                    if (t.channelThumbnailUrl.isNullOrBlank()) t.copy(channelThumbnailUrl = savedAvatar)
                                    else t
                                }
                            } else rawList
                        } catch (_: Exception) { emptyList() }
                    }
                    if (semaphore != null) {
                        semaphore.acquire()
                        try { fetch() } finally { semaphore.release() }
                    } else {
                        fetch()
                    }
                }
            }
            val lists = deferred.awaitAll().flatten()
            val blocked = try { HomePreferences(context).blockedChannels.first() } catch (_: Exception) { emptySet() }
            val result = lists
                .filter { it.channelId.isNullOrBlank() || it.channelId !in blocked }
                .sortedWith(compareByDescending<MediaTrack> { it.publishedAt }.thenByDescending { it.viewCount })
                .distinctBy { it.id }
                .take(limit)
            if (result.isNotEmpty()) {
                synchronized(cacheLock) {
                    cachedVideos = result
                    cachedContinuation = null
                    cachedAccountId = ""
                    cachedAt = System.currentTimeMillis()
                    cachedIsFromAccount = false
                }
            }
            result
        }
    }

    suspend fun refreshForIds(ids: Set<String>): List<MediaTrack> {
        if (ids.isEmpty()) return emptyList()
        return getRecentVideos(forceRefresh = true)
    }
}
