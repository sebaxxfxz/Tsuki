package com.example.tsuki.lyrics

import android.content.Context
import android.util.LruCache
import com.example.tsuki.data.local.LyricsDatabase
import com.example.tsuki.lyrics.providers.BetterLyricsPortatoProvider
import com.example.tsuki.lyrics.providers.BetterLyricsProvider
import com.example.tsuki.lyrics.providers.KuGouLyricsProvider
import com.example.tsuki.lyrics.providers.LrcLibLyricsProvider
import com.example.tsuki.lyrics.providers.MegalobizLyricsProvider
import com.example.tsuki.lyrics.providers.NeteaseLyricsProvider
import com.example.tsuki.lyrics.providers.PaxsenixAppleMusicLyricsProvider
import com.example.tsuki.lyrics.providers.PaxsenixLyricsProvider
import com.example.tsuki.lyrics.providers.PaxsenixMusixmatchLyricsProvider
import com.example.tsuki.lyrics.providers.PaxsenixNeteaseLyricsProvider
import com.example.tsuki.lyrics.providers.PaxsenixSpotifyLyricsProvider
import com.example.tsuki.lyrics.providers.SimpMusicLyricsProvider
import com.example.tsuki.lyrics.providers.UnisonLyricsProvider
import com.example.tsuki.lyrics.providers.YouLyPlusLyricsProvider
import com.example.tsuki.lyrics.providers.YouTubeLyricsProvider
import com.example.tsuki.lyrics.providers.YouTubeSubtitleLyricsProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

class LyricsHelper(
    private val context: Context,
    private val db: LyricsDatabase
) {

    private val cache = LruCache<String, String>(24)
    private val negativeCache = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val inFlight = mutableMapOf<String, CompletableDeferred<String>>()
    private val inFlightLock = Any()
    private val providerPermits = Semaphore(MAX_CONCURRENT_PROVIDERS)
    private val upgradeAttempts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val upgradeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val baseProviders: List<LyricsProvider> = listOf(
        PaxsenixAppleMusicLyricsProvider,
        PaxsenixSpotifyLyricsProvider,
        PaxsenixMusixmatchLyricsProvider,
        UnisonLyricsProvider,
        SimpMusicLyricsProvider,
        YouLyPlusLyricsProvider,
        PaxsenixLyricsProvider,
        BetterLyricsProvider,
        BetterLyricsPortatoProvider,
        PaxsenixNeteaseLyricsProvider,
        LrcLibLyricsProvider,
        KuGouLyricsProvider,
        NeteaseLyricsProvider,
        MegalobizLyricsProvider,
        YouTubeSubtitleLyricsProvider,
        YouTubeLyricsProvider
    )

    val availableProviderNames: List<String> = baseProviders.map { it.name }

    fun providerChain(preferredProvider: String? = null): List<LyricsProvider> {
        if (preferredProvider.isNullOrBlank() || preferredProvider == "Auto") {
            return baseProviders
        }
        val preferred = baseProviders.firstOrNull { it.name.equals(preferredProvider, ignoreCase = true) } ?: return baseProviders
        return listOf(preferred) + baseProviders.filter { it !== preferred }
    }

    suspend fun getLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        forceRefresh: Boolean = false,
        preferredProvider: String? = null,
        localUri: String? = null
    ): String = withContext(Dispatchers.IO) {
        val cacheKey = cacheKeyFor(videoId, artist, title, preferredProvider)

        if (!forceRefresh) {
            val cached = cache.get(cacheKey)
            if (cached != null && LyricsUtils.hasMeaningfulLyricsContent(cached)) {
                if (LyricsUtils.hasWordSyncedLyrics(cached)) return@withContext cached
                scheduleWordSyncedUpgrade(videoId, title, artist, durationSeconds, preferredProvider)
                return@withContext cached
            }
            val negativeTime = negativeCache[cacheKey]
            if (negativeTime != null) {
                if (System.currentTimeMillis() - negativeTime < NEGATIVE_CACHE_TTL_MS) {
                    return@withContext LyricsUtils.LYRICS_NOT_FOUND
                } else {
                    negativeCache.remove(cacheKey)
                }
            }
        } else {
            negativeCache.remove(cacheKey)
        }

        while (true) {
            currentCoroutineContext().ensureActive()
            val candidate = CompletableDeferred<String>()
            val shared: CompletableDeferred<String>
            synchronized(inFlightLock) {
                if (!forceRefresh) {
                    cache.get(cacheKey)?.let { return@withContext it }
                }
                shared = inFlight.getOrPut(cacheKey) { candidate }
            }

            if (shared !== candidate) {
                try {
                    return@withContext shared.await()
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    continue
                }
            }

            try {
                val fetched = fetchInternal(videoId, title, artist, durationSeconds, forceRefresh, preferredProvider, cacheKey, localUri)
                if (LyricsUtils.hasMeaningfulLyricsContent(fetched)) {
                    synchronized(inFlightLock) {
                        cache.put(cacheKey, fetched)
                    }
                    negativeCache.remove(cacheKey)
                } else {
                    if (negativeCache.size >= 200) negativeCache.clear()
                    negativeCache[cacheKey] = System.currentTimeMillis()
                }
                shared.complete(fetched)
                return@withContext fetched
            } catch (e: Throwable) {
                shared.completeExceptionally(e)
                throw e
            } finally {
                synchronized(inFlightLock) {
                    if (inFlight[cacheKey] === shared) {
                        inFlight.remove(cacheKey)
                    }
                }
            }
        }
        error("unreachable")
    }

    private suspend fun fetchInternal(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        forceRefresh: Boolean,
        preferredProvider: String?,
        cacheKey: String,
        localUri: String?
    ): String {
        val cachedDb = if (!forceRefresh) db.getCachedLyrics(videoId) else null
        if (cachedDb != null && LyricsUtils.hasMeaningfulLyricsContent(cachedDb.raw)) {
            val isUserEdited = isPinnedSource(cachedDb.source)
            val isPreferredMatch = isUserEdited ||
                preferredProvider.isNullOrBlank() ||
                preferredProvider.equals("Auto", ignoreCase = true) ||
                cachedDb.source.equals(preferredProvider, ignoreCase = true)
            if (isPreferredMatch) {
                if (!isUserEdited && !LyricsUtils.hasWordSyncedLyrics(cachedDb.raw)) {
                    scheduleWordSyncedUpgrade(videoId, title, artist, durationSeconds, preferredProvider)
                }
                return cachedDb.raw
            }
        }

        if (!forceRefresh && LocalLyricsReader.isLocalUri(localUri)) {
            val local = LocalLyricsReader.read(context, localUri!!)
            if (local != null && LyricsUtils.hasMeaningfulLyricsContent(local)) {
                db.saveLyrics(videoId, title, artist, local, SOURCE_LOCAL)
                return local
            }
        }

        val providers = providerChain(preferredProvider)
        val result = fetchBest(videoId, title, artist, durationSeconds, providers)
        if (result != null && LyricsUtils.hasMeaningfulLyricsContent(result.lyrics)) {
            db.saveLyrics(videoId, title, artist, result.lyrics, providers.getOrNull(result.index)?.name ?: "Cached")
            return result.lyrics
        }

        if (cachedDb != null && LyricsUtils.hasMeaningfulLyricsContent(cachedDb.raw)) {
            return cachedDb.raw
        }

        android.util.Log.w("LyricsHelper", "All providers exhausted, no lyrics found")
        return LyricsUtils.LYRICS_NOT_FOUND
    }

    private fun isPinnedSource(source: String): Boolean =
        source.equals("USER", ignoreCase = true) || source == SOURCE_LOCAL

    private data class FetchResult(val index: Int, val lyrics: String)

    private fun cacheKeyFor(videoId: String, artist: String, title: String, preferredProvider: String?): String =
        "${videoId}_${LyricsSanitizer.cleanArtist(artist)}_${LyricsSanitizer.cleanTitle(title)}_${preferredProvider ?: "auto"}".replace(" ", "")

    private fun lyricsQuality(lyrics: String): Int = when {
        LyricsUtils.hasWordSyncedLyrics(lyrics) -> QUALITY_WORD_SYNCED
        LyricsUtils.isLineSyncedLyrics(lyrics) -> QUALITY_LINE_SYNCED
        LyricsUtils.hasMeaningfulLyricsContent(lyrics) -> QUALITY_PLAIN
        else -> 0
    }

    private suspend fun fetchBest(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        providers: List<LyricsProvider>
    ): FetchResult? = coroutineScope {
        if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
            val capped = providers.take(DATA_SAVER_MAX_PROVIDERS)
            for ((index, provider) in capped.withIndex()) {
                val result = try {
                    withTimeoutOrNull(DATA_SAVER_PROVIDER_TIMEOUT_MS) {
                        provider.getLyrics(videoId, title, artist, durationSeconds)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("LyricsHelper", "Provider ${provider.name} threw exception", e)
                    null
                }
                val lyrics = result?.getOrNull()?.takeIf { LyricsUtils.hasMeaningfulLyricsContent(it) }
                if (lyrics != null) {
                    return@coroutineScope FetchResult(index, lyrics)
                }
            }
            return@coroutineScope null
        }
        val results = Channel<FetchResult>(Channel.UNLIMITED)
        val finished = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
        val jobs: List<Job> = providers.mapIndexed { index, provider ->
            launch {
                try {
                    val result = try {
                        providerPermits.withPermit {
                            withTimeout(PROVIDER_TIMEOUT_MS) {
                                provider.getLyrics(videoId, title, artist, durationSeconds)
                            }
                        }
                    } catch (e: TimeoutCancellationException) {
                        android.util.Log.w("LyricsHelper", "Provider ${provider.name} timed out")
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.e("LyricsHelper", "Provider ${provider.name} threw exception", e)
                        null
                    }
                    result?.getOrNull()?.takeIf { LyricsUtils.hasMeaningfulLyricsContent(it) }
                        ?.let { results.send(FetchResult(index, it)) }
                } finally {
                    finished.add(index)
                }
            }
        }
        val closer = launch {
            jobs.joinAll()
            results.close()
        }

        var best: FetchResult? = null
        var bestQuality = 0
        var deadline = System.currentTimeMillis() + TOTAL_TIMEOUT_MS

        try {
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                val result = withTimeoutOrNull(remaining) { results.receiveCatching().getOrNull() } ?: break
                val quality = lyricsQuality(result.lyrics)
                if (quality > 0) {
                    if (quality > bestQuality || (quality == bestQuality && (best == null || result.index < best.index))) {
                        best = result
                        bestQuality = quality
                    }
                    val grace = if (bestQuality == QUALITY_WORD_SYNCED) PRIORITY_GRACE_MS else QUALITY_GRACE_MS
                    deadline = minOf(deadline, System.currentTimeMillis() + grace)
                }
                if (bestQuality == QUALITY_WORD_SYNCED && best != null && (0 until best.index).all { it in finished }) {
                    break
                }
            }
        } finally {
            closer.cancel()
            jobs.forEach { it.cancel() }
        }
        best
    }

    private fun scheduleWordSyncedUpgrade(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        preferredProvider: String?
    ) {
        if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldRunWordSyncedUpgrade(
                com.example.tsuki.network.AudioQualityPolicy.isActive()
            )
        ) return
        val key = "${videoId}_${preferredProvider ?: "auto"}"
        if (!upgradeAttempts.add(key)) return
        upgradeScope.launch {
            runCatching {
                if (db.getCachedLyrics(videoId)?.let { isPinnedSource(it.source) } == true) return@launch
                val providers = providerChain(preferredProvider)
                val result = fetchBest(videoId, title, artist, durationSeconds, providers) ?: return@launch
                if (!LyricsUtils.hasMeaningfulLyricsContent(result.lyrics)) return@launch
                if (!LyricsUtils.hasWordSyncedLyrics(result.lyrics)) return@launch
                cache.put(cacheKeyFor(videoId, artist, title, preferredProvider), result.lyrics)
                db.saveLyrics(videoId, title, artist, result.lyrics, providers.getOrNull(result.index)?.name ?: "Cached")
            }
        }
    }

    companion object {
        private const val SOURCE_LOCAL = "LOCAL"
        private const val MAX_CONCURRENT_PROVIDERS = 6
        private const val QUALITY_GRACE_MS = 1_500L
        private const val PRIORITY_GRACE_MS = 350L
        private const val PROVIDER_TIMEOUT_MS = 8_000L
        private const val DATA_SAVER_PROVIDER_TIMEOUT_MS = 4_000L
        private const val DATA_SAVER_MAX_PROVIDERS = 4
        private const val TOTAL_TIMEOUT_MS = 12_000L
        private const val NEGATIVE_CACHE_TTL_MS = 30_000L

        private const val QUALITY_PLAIN = 1
        private const val QUALITY_LINE_SYNCED = 2
        private const val QUALITY_WORD_SYNCED = 3
    }
}
