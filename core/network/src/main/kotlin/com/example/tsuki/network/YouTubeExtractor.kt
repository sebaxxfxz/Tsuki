package com.example.tsuki.network

import android.content.Context
import android.util.Log
import com.example.tsuki.core.network.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.search.VideoSearchItem
import com.example.tsuki.search.VideoSearchType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskExtractor
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

data class AudioStreamChoice(
    val url: String,
    val codec: String?,
    val bitrate: Int
)

data class StreamResult(
    val audioUrl: String?,
    val videoUrl: String?,
    val progressiveVideoUrl: String? = null,
    val aacAudioUrl: String? = null,
    val aacAudioBitrate: Int = 0,
    val audioBitrate: Int = 0,
    val audioCodecLabel: String? = null,
    val videoQuality: String? = null,
    val availableQualities: List<QualityOption> = emptyList(),
    val availableAudioTracks: List<AudioTrackOption> = emptyList(),
    val availableAudioStreams: List<AudioStreamChoice> = emptyList(),
    val selectedAudioTrack: String? = null,
    val channelAvatarUrl: String? = null,
    val channelId: String? = null,
    val uploaderName: String? = null,
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0L
) {
    fun resolveAudioChoiceForPolicy(): AudioStreamChoice? {
        if (availableAudioStreams.isEmpty()) return null
        return AudioQualityPolicy.selectStream(
            streams = availableAudioStreams,
            bitrateOf = { it.bitrate },
            isOpus = { it.codec.equals("Opus", ignoreCase = true) }
        ) ?: availableAudioStreams.firstOrNull()
    }
}

class YouTubeExtractor(
    private val appContext: Context? = null,
    private val visitorDataProvider: (() -> String?)? = null,
    private val loudnessCacheCallback: ((String, Double) -> Unit)? = null
) {

    private val service = ServiceList.YouTube

    private fun ensureNewPipeInit() {
        try {
            if (NewPipe.getDownloader() == null) {
                Log.w("YouTubeExtractor", "NewPipe downloader null, initializing fallback")
            }
        } catch (e: Exception) {
            Log.w("YouTubeExtractor", "ensure init failed: ${e.message}")
        }
    }

    enum class TrendingCategory(val kioskId: String, val displayName: String) {
        ALL("Trending", "All"),
        TRENDING("Trending", "Trending"),
        GAMING("trending_gaming", "Gaming"),
        MUSIC("trending_music", "Music"),
        MOVIES("trending_movies_and_shows", "Movies"),
        LIVE("live", "Live")
    }

    suspend fun getTrendingVideos(
        region: String = TSukiContentLocale.gl(),
        nextPage: Page? = null
    ): Pair<List<MediaTrack>, Page?> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val country = ContentCountry(region)
            val kioskList = service.kioskList
            kioskList.forceContentCountry(country)
            val extractor = kioskList.getExtractorById("Trending", null) as KioskExtractor<*>
            if (nextPage == null) extractor.fetchPage()
            val page = if (nextPage != null) extractor.getPage(nextPage) else extractor.initialPage
            val videos = page.items.filterIsInstance<StreamInfoItem>().mapNotNull { it.toMediaTrack(true) }
            Pair(videos.distinctBy { it.id }, page.nextPage)
        } catch (e: Exception) {
            Log.w("YouTubeExtractor", "getTrending failed: ${e.message}")
            Pair(emptyList(), null)
        }
    }

    suspend fun getChannelVideos(channelId: String): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val cleanId = channelId.trim().substringBefore("|").trim()
            if (cleanId.isBlank()) return@withContext emptyList()
            val uploadsId = if (cleanId.startsWith("UC")) "UU" + cleanId.substring(2) else null
            if (uploadsId != null) {
                val playlistUrl = "https://www.youtube.com/playlist?list=$uploadsId"
                val extractor = ServiceList.YouTube.getPlaylistExtractor(playlistUrl)
                extractor.fetchPage()
                val items = extractor.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { it.toMediaTrack(true) }
                if (items.isNotEmpty()) return@withContext items.take(6)
            }
            searchInternal(cleanId, isVideoSearch = true).take(4)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchVideosPaged(query: String, nextPage: Page? = null): Pair<List<MediaTrack>, Page?> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val extractor = service.getSearchExtractor(query)
            extractor.fetchPage()
            val page = if (nextPage != null) extractor.getPage(nextPage) else extractor.initialPage
            val videos = page.items.filterIsInstance<StreamInfoItem>().mapNotNull { it.toMediaTrack(true) }.distinctBy { it.id }
            Pair(videos, page.nextPage)
        } catch (e: Exception) {
            Log.e("YouTubeExtractor", "search paged failed: ${e.message}", e)
            Pair(emptyList(), null)
        }
    }

    suspend fun getHomeVideos(): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val kioskList = service.kioskList
            val trendingExtractor = kioskList.getExtractorById("Trending", null) as KioskExtractor<*>
            trendingExtractor.fetchPage()
            val videos = trendingExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { it.toMediaTrack(isVideoSearch = true) }
            if (videos.isNotEmpty()) {
                Log.d("YouTubeExtractor", "getHomeVideos trending kiosk: ${videos.size}")
                return@withContext videos.distinctBy { it.id }
            }
        } catch (e: Exception) {
            Log.w("YouTubeExtractor", "trending kiosk failed: ${e.message}")
        }
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        searchInternal(localizedFallbackQuery("tendencias música $currentYear", "trending music videos $currentYear"), isVideoSearch = true)
    }

    suspend fun getHomeMusic(): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val kioskList = service.kioskList
            val musicExtractor = try {
                kioskList.getExtractorById("trending_music", null) as KioskExtractor<*>
            } catch (e: Exception) {
                null
            }
            if (musicExtractor != null) {
                musicExtractor.fetchPage()
                val videos = musicExtractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { it.toMediaTrack(isVideoSearch = false) }
                if (videos.isNotEmpty()) {
                    Log.d("YouTubeExtractor", "getHomeMusic trending_music kiosk: ${videos.size}")
                    return@withContext videos.distinctBy { it.id }
                }
            }
        } catch (e: Exception) {
            Log.w("YouTubeExtractor", "trending_music kiosk failed: ${e.message}")
        }
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        searchInternal(localizedFallbackQuery("éxitos musicales $currentYear", "top hits $currentYear official music"), isVideoSearch = false)
    }

    suspend fun searchMusic(query: String): List<MediaTrack> = withContext(Dispatchers.IO) {
        searchInternal(query, isVideoSearch = false)
    }

    data class ChannelResult(
        val channelId: String,
        val name: String,
        val avatarUrl: String?,
        val subscriberText: String?,
        val videoCountText: String?,
        val description: String?
    )

    data class NewPipeSearchPage(
        val items: List<VideoSearchItem>,
        val nextPage: Page?,
        val didYouMean: String? = null
    )

    suspend fun searchAll(
        query: String,
        typeFilter: VideoSearchType = VideoSearchType.ALL,
        nextPage: Page? = null
    ): NewPipeSearchPage = withContext(Dispatchers.IO) {
        ensureNewPipeInit()
        val contentFilter = when (typeFilter) {
            VideoSearchType.ALL -> "all"
            VideoSearchType.VIDEOS -> "videos"
            VideoSearchType.CHANNELS -> "channels"
            VideoSearchType.PLAYLISTS -> "playlists"
        }
        val extractor = service.getSearchExtractor(query, listOf(contentFilter), "")
        extractor.fetchPage()
        val page = if (nextPage != null) extractor.getPage(nextPage) else extractor.initialPage
        val items = mutableListOf<VideoSearchItem>()
        for (raw in page.items) {
            when (raw) {
                is StreamInfoItem -> {
                    val track = raw.toMediaTrack(true)
                    if (track != null && !track.isShort) {
                        items.add(VideoSearchItem.Video(track))
                    }
                }
                is ChannelInfoItem -> {
                    val cid = raw.url?.let { u ->
                        Regex("channel/(UC[A-Za-z0-9_-]{20,})").find(u)?.groupValues?.get(1)
                    } ?: continue
                    val name = raw.name ?: continue
                    items.add(
                        VideoSearchItem.Channel(
                            ChannelResult(
                                channelId = cid,
                                name = name,
                                avatarUrl = ImageUrlPolicy.normalizeImageUrl(raw.thumbnails?.sortedByDescending { it.height }?.firstOrNull()?.url),
                                subscriberText = formatSubscriberCount(raw.subscriberCount),
                                videoCountText = raw.streamCount?.let { formatVideoCount(it) },
                                description = raw.description
                            )
                        )
                    )
                }
                is PlaylistInfoItem -> {
                    val pid = raw.url?.let { u ->
                        Regex("[?&]list=([A-Za-z0-9_-]+)").find(u)?.groupValues?.get(1)
                    } ?: continue
                    val title = raw.name?.takeIf { it.isNotBlank() } ?: continue
                    val countText = raw.streamCount.takeIf { it > 0 }?.let { "$it videos" }
                    val subtitle = listOfNotNull(
                        raw.uploaderName?.takeIf { it.isNotBlank() },
                        countText
                    ).joinToString(" • ")
                    items.add(
                        VideoSearchItem.Playlist(
                            TSukiPlaylist(
                                id = pid,
                                title = title,
                                subtitle = subtitle,
                                thumbnailUrl = ImageUrlPolicy.normalizeImageUrl(raw.thumbnails?.sortedByDescending { it.height }?.firstOrNull()?.url)
                            )
                        )
                    )
                }
            }
        }
        val suggestion = if (nextPage == null) {
            runCatching { extractor.searchSuggestion }
                .getOrNull()
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
        } else {
            null
        }
        NewPipeSearchPage(
            items = SearchResultPolicy.deduplicateById(items) { it.stableKey },
            nextPage = page.nextPage,
            didYouMean = suggestion
        )
    }

    private fun formatSubscriberCount(count: Long): String? {
        if (count <= 0L) return null
        val ctx = appContext
        return when {
            count >= 1_000_000L -> {
                val v = String.format(java.util.Locale.US, "%.1f", count / 1_000_000f)
                if (ctx != null) ctx.getString(R.string.xtr_subs_m, v) else "$v M subscribers"
            }
            count >= 1_000L -> {
                val v = String.format(java.util.Locale.US, "%.1f", count / 1_000f)
                if (ctx != null) ctx.getString(R.string.xtr_subs_k, v) else "$v K subscribers"
            }
            else -> if (ctx != null) ctx.getString(R.string.xtr_subs_exact, count) else "$count subscribers"
        }
    }

    private fun formatVideoCount(count: Long): String? {
        if (count < 0L) return null
        val ctx = appContext
        return when {
            count >= 1_000_000L -> {
                val v = String.format(java.util.Locale.US, "%.1f", count / 1_000_000f)
                if (ctx != null) ctx.getString(R.string.xtr_videos_m, v) else "$v M videos"
            }
            count >= 1_000L -> {
                val v = String.format(java.util.Locale.US, "%.1f", count / 1_000f)
                if (ctx != null) ctx.getString(R.string.xtr_videos_k, v) else "$v K videos"
            }
            else -> if (ctx != null) ctx.getString(R.string.xtr_videos_exact, count) else "$count videos"
        }
    }

    suspend fun searchChannels(query: String): List<ChannelResult> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val extractor = service.getSearchExtractor(query)
            extractor.fetchPage()
            extractor.initialPage.items
                .filterIsInstance<org.schabi.newpipe.extractor.channel.ChannelInfoItem>()
                .mapNotNull { channel ->
                    val cid = channel.url?.let { u ->
                        Regex("channel/(UC[A-Za-z0-9_-]{20,})").find(u)?.groupValues?.get(1)
                    } ?: return@mapNotNull null
                    ChannelResult(
                        channelId = cid,
                        name = channel.name ?: return@mapNotNull null,
                        avatarUrl = ImageUrlPolicy.normalizeImageUrl(channel.thumbnails?.sortedByDescending { it.height }?.firstOrNull()?.url),
                        channel.subscriberCount.takeIf { it > 0 }?.let { c ->
                            val ctx = appContext
                            when {
                                c >= 1_000_000 -> {
                                    val v = String.format(java.util.Locale.US, "%.1f", c / 1_000_000f)
                                    if (ctx != null) ctx.getString(R.string.xtr_subs_m, v) else "$v M subscribers"
                                }
                                c >= 1000 -> {
                                    val v = String.format(java.util.Locale.US, "%.1f", c / 1000f)
                                    if (ctx != null) ctx.getString(R.string.xtr_subs_k, v) else "$v K subscribers"
                                }
                                else -> if (ctx != null) ctx.getString(R.string.xtr_subs_exact, c) else "$c subscribers"
                            }
                        },
                        channel.streamCount?.let { c ->
                            val ctx = appContext
                            when {
                                c >= 1_000_000 -> {
                                    val v = String.format(java.util.Locale.US, "%.1f", c / 1_000_000f)
                                    if (ctx != null) ctx.getString(R.string.xtr_videos_m, v) else "$v M videos"
                                }
                                c >= 1000 -> {
                                    val v = String.format(java.util.Locale.US, "%.1f", c / 1000f)
                                    if (ctx != null) ctx.getString(R.string.xtr_videos_k, v) else "$v K videos"
                                }
                                else -> if (ctx != null) ctx.getString(R.string.xtr_videos_exact, c) else "$c videos"
                            }
                        },
                        channel.description
                    )
                }
                .distinctBy { it.channelId }
        } catch (e: Exception) {
            Log.e("YouTubeExtractor", "searchChannels failed for '$query': ${e.message}", e)
            emptyList()
        }
    }

    suspend fun searchVideos(query: String): List<MediaTrack> = withContext(Dispatchers.IO) {
        searchInternal(query, isVideoSearch = true)
    }

    private suspend fun searchInternal(query: String, isVideoSearch: Boolean): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            ensureNewPipeInit()
            val extractor = service.getSearchExtractor(query)
            extractor.fetchPage()
            val items = extractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { it.toMediaTrack(isVideoSearch) }
                .distinctBy { it.id }

            if (items.isNotEmpty()) {
                Log.d("YouTubeExtractor", "search '$query' found ${items.size}")
                return@withContext items
            }
            Log.w("YouTubeExtractor", "search '$query' empty")
        } catch (e: Exception) {
            Log.e("YouTubeExtractor", "NewPipe search failed for '$query': ${e.message}", e)
        }
        return@withContext emptyList()
    }

    companion object {
        private val streamMemoryCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, StreamResult>>()
        private val inFlightDetailed = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<StreamResult>>()
        private const val STREAM_CACHE_TTL_MS = 90 * 60 * 1000L
        private const val STREAM_CACHE_MAX_ENTRIES = 120
        private const val FAST_EXTRACT_BACKOFF_MS = 5 * 60 * 1000L
        private const val FORBIDDEN_BACKOFF_MAX_MS = 6 * 60 * 60 * 1000L
        @Volatile private var fastExtractBackoffUntilMs: Long = 0L
        @Volatile private var visionOsForbiddenUntilMs: Long = 0L
        private var nextForbiddenBackoffMs = FAST_EXTRACT_BACKOFF_MS
        private const val MAX_VISITOR_ROTATIONS = 2
        @Volatile private var androidVrBackoffUntilMs: Long = 0L
        @Volatile private var rotatedVisitorData: String? = null
        private val streamProbeClient: okhttp3.OkHttpClient by lazy {
            fastHttpClient.newBuilder()
                .callTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .build()
        }

        internal fun isStreamUrlReachable(url: String, userAgent: String): Boolean = try {
            val request = okhttp3.Request.Builder().url(url).head().header("User-Agent", userAgent).build()
            streamProbeClient.newCall(request).execute().use { it.code != 403 && it.code != 410 }
        } catch (_: java.io.IOException) {
            true
        }

        internal fun isAndroidVrBackedOff(nowMs: Long = System.currentTimeMillis()): Boolean =
            nowMs < androidVrBackoffUntilMs
        private val RESOLUTION_HEIGHT_REGEX = Regex("""(\d+)p""")
        private val CODECS_PARAM_REGEX = Regex("""codecs="([^"]+)"""")
        private val fastHttpClient: okhttp3.OkHttpClient by lazy {
            com.example.tsuki.network.SharedHttpClient.newBuilder()
                .connectionPool(okhttp3.ConnectionPool(8, 2, java.util.concurrent.TimeUnit.MINUTES))
                .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                .build()
        }

        fun isStreamResultStale(result: StreamResult, nowSec: Long = System.currentTimeMillis() / 1000L): Boolean =
            (nowSec * 1000L < visionOsForbiddenUntilMs && (isVisionOsUrl(result.audioUrl) || isVisionOsUrl(result.videoUrl))) ||
                com.example.tsuki.playback.YouTubeStreamRequestPolicy.isStreamUrlNearExpiry(result.videoUrl, nowSec) ||
                com.example.tsuki.playback.YouTubeStreamRequestPolicy.isStreamUrlNearExpiry(result.audioUrl, nowSec)

        fun evictStreamCache(videoId: String) {
            streamMemoryCache.remove(videoId)
        }

        @Synchronized
        fun notifyStreamForbidden(url: String?, videoId: String? = null, nowMs: Long = System.currentTimeMillis()) {
            videoId?.let { evictStreamCache(it) }
            if (url != null && url.contains("c=ANDROID_VR")) {
                androidVrBackoffUntilMs = nowMs + FAST_EXTRACT_BACKOFF_MS
                return
            }
            if (url != null && !isVisionOsUrl(url)) return
            if (com.example.tsuki.playback.YouTubeStreamRequestPolicy.isStreamUrlNearExpiry(url, nowMs / 1000L, 0L)) return
            if (nowMs < visionOsForbiddenUntilMs) return
            val backoffMs = nextForbiddenBackoffMs
            visionOsForbiddenUntilMs = nowMs + backoffMs
            nextForbiddenBackoffMs = (backoffMs * 4).coerceAtMost(FORBIDDEN_BACKOFF_MAX_MS)
            Log.w("YouTubeExtractor", "Stream 403, fast extract paused ${backoffMs / 1000}s")
        }

        private fun isVisionOsUrl(url: String?): Boolean = url?.contains("c=VISIONOS") == true

        internal fun isFastExtractBackedOff(nowMs: Long = System.currentTimeMillis()): Boolean =
            nowMs < maxOf(fastExtractBackoffUntilMs, visionOsForbiddenUntilMs)

        fun evictAllStreamCache() {
            streamMemoryCache.clear()
        }

        @Synchronized
        private fun putStreamCache(videoId: String, result: StreamResult) {
            val now = System.currentTimeMillis()
            streamMemoryCache.entries.removeIf { now - it.value.first > STREAM_CACHE_TTL_MS }
            while (streamMemoryCache.size >= STREAM_CACHE_MAX_ENTRIES) {
                val oldest = streamMemoryCache.entries.minByOrNull { it.value.first } ?: break
                streamMemoryCache.remove(oldest.key)
            }
            streamMemoryCache[videoId] = Pair(now, result)
        }
    }

    suspend fun getStreamUrlsDetailed(videoId: String): StreamResult = withContext(Dispatchers.IO) {
        val cached = streamMemoryCache[videoId]
        if (cached != null && System.currentTimeMillis() - cached.first < STREAM_CACHE_TTL_MS && !isStreamResultStale(cached.second)) {
            return@withContext cached.second
        }

        val existing = inFlightDetailed[videoId]
        if (existing != null) {
            return@withContext try {
                existing.await()
            } catch (_: Exception) {
                StreamResult(null, null)
            }
        }

        val deferred = kotlinx.coroutines.CompletableDeferred<StreamResult>()
        val prev = inFlightDetailed.putIfAbsent(videoId, deferred)
        if (prev != null) {
            return@withContext try {
                prev.await()
            } catch (_: Exception) {
                StreamResult(null, null)
            }
        }

        try {
            val fastResult = tryFastInnerTubeExtract(videoId) ?: tryAndroidVrExtract(videoId)
            if (fastResult != null) {
                putStreamCache(videoId, fastResult)
                deferred.complete(fastResult)
                return@withContext fastResult
            }
            val result = extractViaNewPipe(videoId)
            deferred.complete(result)
            return@withContext result
        } catch (e: kotlinx.coroutines.CancellationException) {
            deferred.cancel(e)
            throw e
        } catch (e: Exception) {
            deferred.completeExceptionally(e)
            return@withContext StreamResult(null, null)
        } finally {
            inFlightDetailed.remove(videoId, deferred)
        }
    }

    private fun tryFastInnerTubeExtract(videoId: String): StreamResult? {
        if (isFastExtractBackedOff()) return null
        var visitorData: String = rotatedVisitorData
            ?: visitorDataProvider?.invoke()?.takeIf { it.isNotBlank() }
            ?: return null
        val userAgent = runCatching {
            org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getVisionOsUserAgent(null)
        }.getOrDefault("com.google.visionos.youtube/1.02(RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X; US)")
        val client = PlayerClient(
            name = "VISIONOS",
            id = "101",
            version = "1.02",
            userAgent = userAgent,
            fields = mapOf(
                "clientScreen" to "WATCH",
                "platform" to "MOBILE",
                "deviceMake" to "Apple",
                "deviceModel" to "RealityDevice14,1",
                "osName" to "visionOS",
                "osVersion" to "25.6.0.23O471"
            )
        )
        repeat(MAX_VISITOR_ROTATIONS + 1) { attempt ->
            val result = extractFromClient(videoId, client, visitorData) {
                fastExtractBackoffUntilMs = System.currentTimeMillis() + FAST_EXTRACT_BACKOFF_MS
            } ?: return null
            val audioUrl = result.audioUrl ?: return null
            if (isStreamUrlReachable(audioUrl, userAgent)) return result
            if (attempt == MAX_VISITOR_ROTATIONS) {
                notifyStreamForbidden(audioUrl, videoId)
                return null
            }
            Log.w("YouTubeExtractor", "Stream 403 on probe for $videoId, rotating visitor data")
            visitorData = fetchVisitorData(client) ?: run {
                notifyStreamForbidden(audioUrl, videoId)
                return null
            }
            rotatedVisitorData = visitorData
        }
        return null
    }

    private fun tryAndroidVrExtract(videoId: String): StreamResult? {
        if (isAndroidVrBackedOff()) return null
        val userAgent = com.example.tsuki.playback.YouTubeStreamRequestPolicy.resolveUserAgentForClient(
            clientParam = "ANDROID_VR",
            fallbackUserAgent = "",
            androidUa = { "" },
            iosUa = { "" },
            visionOsUa = { "" }
        )
        val client = PlayerClient(
            name = "ANDROID_VR",
            id = "28",
            version = "1.61.48",
            userAgent = userAgent,
            fields = mapOf(
                "deviceMake" to "Oculus",
                "deviceModel" to "Quest 3",
                "osName" to "Android",
                "osVersion" to "12",
                "androidSdkVersion" to 32
            )
        )
        val result = extractFromClient(videoId, client, null) {
            androidVrBackoffUntilMs = System.currentTimeMillis() + FAST_EXTRACT_BACKOFF_MS
        } ?: return null
        val audioUrl = result.audioUrl ?: return null
        if (isStreamUrlReachable(audioUrl, userAgent)) return result
        notifyStreamForbidden(audioUrl, videoId)
        return null
    }

    private class PlayerClient(
        val name: String,
        val id: String,
        val version: String,
        val userAgent: String,
        val fields: Map<String, Any>
    )

    private fun innerTubeRequest(
        endpoint: String,
        client: PlayerClient,
        visitorData: String?,
        params: Map<String, Any> = emptyMap()
    ): okhttp3.Request {
        val payload = org.json.JSONObject().apply {
            put("context", org.json.JSONObject().apply {
                put("client", org.json.JSONObject(client.fields).apply {
                    put("clientName", client.name)
                    put("clientVersion", client.version)
                    putOpt("visitorData", visitorData)
                    put("hl", TSukiContentLocale.hl())
                    put("gl", TSukiContentLocale.gl())
                })
            })
            params.forEach { (key, value) -> put(key, value) }
        }
        return okhttp3.Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .apply { visitorData?.let { header("X-Goog-Visitor-Id", it) } }
            .build()
    }

    private fun fetchVisitorData(client: PlayerClient): String? = try {
        fastHttpClient.newCall(innerTubeRequest("visitor_id", client, null)).execute().use { resp ->
            if (!resp.isSuccessful) return null
            org.json.JSONObject(resp.body.string())
                .optJSONObject("responseContext")
                ?.optString("visitorData")
                ?.takeIf { it.isNotBlank() }
        }
    } catch (e: Exception) {
        Log.d("YouTubeExtractor", "Visitor data refresh failed: ${e.message}")
        null
    }

    private fun extractFromClient(
        videoId: String,
        client: PlayerClient,
        visitorData: String?,
        onBlocked: () -> Unit
    ): StreamResult? {
        return try {
            val req = innerTubeRequest(
                "player",
                client,
                visitorData,
                mapOf("videoId" to videoId, "contentCheckOk" to true, "racyCheckOk" to true)
            )
            val jsonStr = fastHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    onBlocked()
                    return null
                }
                resp.body.string()
            }

            val root = org.json.JSONObject(jsonStr)
            val status = root.optJSONObject("playabilityStatus")?.optString("status")
            if (status != "OK") {
                Log.i("YouTubeExtractor", "${client.name} status $status for $videoId")
                if (status == "LOGIN_REQUIRED") {
                    onBlocked()
                }
                return null
            }

            val streamingData = root.optJSONObject("streamingData") ?: return null
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: return null

            data class RawFastAudio(
                val url: String,
                val bitrate: Int,
                val codec: String?,
                val isOpus: Boolean,
                val isOriginal: Boolean,
                val isAutoDubbed: Boolean,
                val langCode: String,
                val label: String,
                val trackKey: String
            )

            val rawAudios = mutableListOf<RawFastAudio>()
            val rawQualities = mutableListOf<QualityOption>()
            val videoOnlyLabels = mutableSetOf<String>()

            for (i in 0 until adaptiveFormats.length()) {
                val fmt = adaptiveFormats.optJSONObject(i) ?: continue
                val streamUrl = fmt.optString("url").takeIf { it.isNotBlank() } ?: continue
                val mime = fmt.optString("mimeType").lowercase()
                val br = fmt.optInt("averageBitrate", 0).takeIf { it > 0 } ?: fmt.optInt("bitrate", 0)
                if (mime.startsWith("audio/")) {
                    val isOpus = mime.contains("opus") || mime.contains("webm")
                    val codec = when {
                        isOpus -> "Opus"
                        mime.contains("mp4a") || mime.contains("mp4") || mime.contains("aac") -> "AAC"
                        else -> null
                    }
                    val audioTrack = fmt.optJSONObject("audioTrack")
                    val trackName = audioTrack?.optString("displayName")?.takeIf { it.isNotBlank() }
                    val trackId = audioTrack?.optString("id")?.takeIf { it.isNotBlank() }
                    val audioIsDefault = audioTrack?.optBoolean("audioIsDefault", false) ?: false
                    val isAutoDubbed = VideoStreamSelector.isAutoDubbedTrack(trackName, trackId)
                    val isOriginal = audioIsDefault || (!isAutoDubbed && (trackName == null || trackName.contains("original", ignoreCase = true)))
                    val langCode = VideoStreamSelector.normalizeAudioLanguageTag(null, trackId)
                    val label = VideoStreamSelector.formatAudioTrackLabel(
                        trackName = trackName,
                        trackId = trackId,
                        localeTag = null,
                        isOriginal = isOriginal,
                        isAutoDubbed = isAutoDubbed,
                        index = rawAudios.size
                    )
                    val trackKey = VideoStreamSelector.buildTrackKey(langCode, isOriginal, isAutoDubbed, label)
                    rawAudios.add(
                        RawFastAudio(
                            url = streamUrl,
                            bitrate = br,
                            codec = codec,
                            isOpus = isOpus,
                            isOriginal = isOriginal,
                            isAutoDubbed = isAutoDubbed,
                            langCode = langCode,
                            label = label,
                            trackKey = trackKey
                        )
                    )
                } else if (mime.startsWith("video/")) {
                    val h = fmt.optInt("height", 0)
                    val fps = fmt.optInt("fps", 0)
                    val qLabelRaw = fmt.optString("qualityLabel").takeIf { it.isNotBlank() }
                    val isHdr = qLabelRaw?.contains("HDR", ignoreCase = true) == true ||
                        mime.contains("vp9.2") || mime.contains("av01.0.09")
                    val label = VideoStreamSelector.formatQualityLabel(h, fps, isHdr, qLabelRaw)
                    val videoCodec = CODECS_PARAM_REGEX.find(mime)?.groupValues?.get(1)
                    if (h > 0 && label.isNotBlank()) {
                        videoOnlyLabels.add(label)
                        rawQualities.add(QualityOption(label, streamUrl, br, h, isVideoOnly = true, fps = fps, isHdr = isHdr, codec = videoCodec))
                    }
                }
            }

            if (rawAudios.isEmpty()) {
                return null
            }

            var bestProgressiveUrl: String? = null
            var maxProgBr = 0
            val progFormats = streamingData.optJSONArray("formats")
            if (progFormats != null) {
                for (i in 0 until progFormats.length()) {
                    val fmt = progFormats.optJSONObject(i) ?: continue
                    val streamUrl = fmt.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val br = fmt.optInt("bitrate", 0)
                    if (br > maxProgBr) {
                        maxProgBr = br
                        bestProgressiveUrl = streamUrl
                    }
                    val h = fmt.optInt("height", 0)
                    val fps = fmt.optInt("fps", 0)
                    val qLabelRaw = fmt.optString("qualityLabel").takeIf { it.isNotBlank() }
                    val label = VideoStreamSelector.formatQualityLabel(h, fps, false, qLabelRaw)
                    if (h > 0 && label !in videoOnlyLabels) {
                        rawQualities.add(QualityOption(label, streamUrl, br, h, isVideoOnly = false, fps = fps, isHdr = false))
                    }
                }
            }

            val distinctAudioTracks = rawAudios
                .map {
                    AudioTrackOption(
                        label = it.label,
                        url = it.url,
                        bitrate = it.bitrate,
                        isOriginal = it.isOriginal,
                        languageCode = it.langCode,
                        trackKey = it.trackKey,
                        isAutoDubbed = it.isAutoDubbed
                    )
                }
                .groupBy { it.trackKey.ifBlank { it.label } }
                .map { (_, list) -> list.maxByOrNull { it.bitrate } ?: list.first() }
                .sortedWith(
                    compareByDescending<AudioTrackOption> { it.isOriginal }
                        .thenBy { it.isAutoDubbed }
                        .thenBy { it.label }
                )

            val originalAudios = rawAudios.filter { it.isOriginal }.ifEmpty { rawAudios }
            val sortedOriginal = originalAudios.sortedWith(
                compareByDescending<RawFastAudio> { it.bitrate }
                    .thenByDescending { if (it.isOpus) 3 else if (it.codec == "AAC") 2 else 1 }
            )
            val bestAudio = AudioQualityPolicy.selectStream(
                streams = sortedOriginal,
                bitrateOf = { it.bitrate },
                isOpus = { it.isOpus }
            ) ?: sortedOriginal.firstOrNull() ?: return null

            val aacCandidates = originalAudios.filter { it.codec == "AAC" }
                .ifEmpty { rawAudios.filter { it.codec == "AAC" } }
            val pickedAac = if (AudioQualityPolicy.isActive()) {
                AudioQualityPolicy.selectStream(
                    streams = aacCandidates,
                    bitrateOf = { it.bitrate },
                    isOpus = { false }
                )
            } else {
                aacCandidates.maxByOrNull { it.bitrate }
            }
            val aacUrl = pickedAac?.url
            val aacBitrate = pickedAac?.bitrate ?: 0
            val audioChoices = sortedOriginal.map {
                AudioStreamChoice(it.url, it.codec, it.bitrate)
            }.distinctBy { it.codec to it.bitrate }

            val distinctQualities = rawQualities
                .groupBy { it.label }
                .mapNotNull { (_, list) -> VideoStreamSelector.pickPreferredStreamForLabel(list) }
                .sortedWith(
                    compareByDescending<QualityOption> { it.height }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.bitrate }
                )
            val bestVideo = distinctQualities.firstOrNull()

            val videoDetails = root.optJSONObject("videoDetails")
            val title = videoDetails?.optString("title")?.takeIf { it.isNotBlank() }
            val author = videoDetails?.optString("author")?.takeIf { it.isNotBlank() }
            val channelId = videoDetails?.optString("channelId")?.takeIf { it.isNotBlank() }
            val durationMs = (videoDetails?.optString("lengthSeconds")?.toLongOrNull() ?: 0L) * 1000L
            val thumbs = videoDetails?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            var bestThumb: String? = null
            var bestThumbH = 0
            if (thumbs != null) {
                for (i in 0 until thumbs.length()) {
                    val t = thumbs.optJSONObject(i) ?: continue
                    val u = t.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val h = t.optInt("height", 0)
                    if (bestThumb == null || h > bestThumbH) {
                        bestThumb = u
                        bestThumbH = h
                    }
                }
            }

            val loudnessDb = root.optJSONObject("playerConfig")
                ?.optJSONObject("audioConfig")
                ?.optDouble("loudnessDb", Double.NaN)
                ?.takeIf { !it.isNaN() }
            if (loudnessDb != null) {
                (loudnessCacheCallback ?: { id, db -> TSukiInnerTubeClient.getInstance().cacheLoudnessDb(id, db) })
                    .invoke(videoId, loudnessDb)
            }

            Log.i("YouTubeExtractor", "${client.name} stream success for $videoId: br=${bestAudio.bitrate} codec=${bestAudio.codec} qualities=${distinctQualities.size}")
            StreamResult(
                audioUrl = bestAudio.url,
                videoUrl = bestVideo?.url,
                progressiveVideoUrl = bestProgressiveUrl,
                aacAudioUrl = aacUrl,
                aacAudioBitrate = aacBitrate,
                audioBitrate = bestAudio.bitrate,
                audioCodecLabel = bestAudio.codec,
                videoQuality = bestVideo?.label,
                availableQualities = distinctQualities,
                availableAudioTracks = distinctAudioTracks,
                availableAudioStreams = audioChoices,
                selectedAudioTrack = distinctAudioTracks.firstOrNull { it.isOriginal }?.label
                    ?: appContext?.getString(R.string.xtr_audio_original)
                    ?: "Original audio",
                channelId = channelId,
                uploaderName = author,
                title = title,
                thumbnailUrl = bestThumb,
                durationMs = durationMs
            )
        } catch (e: Exception) {
            Log.d("YouTubeExtractor", "${client.name} extract failed for $videoId: ${e.message}")
            null
        }
    }

    private fun extractViaNewPipe(videoId: String): StreamResult {
        try {
            ensureNewPipeInit()
            val url = "https://www.youtube.com/watch?v=$videoId"
            val info = try {
                StreamInfo.getInfo(service, url)
            } catch (e: Exception) {
                val msg = e.message?.lowercase() ?: ""
                if (msg.contains("reloaded") || msg.contains("needs to be reloaded")) {
                    Log.w("YouTubeExtractor", "page reload error, retry with youtu.be for $videoId")
                    try {
                        synchronized(NewPipe::class.java) {
                            val hlTag = TSukiContentLocale.hl()
                            val languagePart = hlTag.substringBefore('-')
                            val regionPart = hlTag.substringAfter('-', "").takeIf { it.isNotEmpty() }
                            NewPipe.init(
                                NewPipe.getDownloader(),
                                if (regionPart != null)
                                    org.schabi.newpipe.extractor.localization.Localization(languagePart, regionPart)
                                else
                                    org.schabi.newpipe.extractor.localization.Localization(languagePart),
                                org.schabi.newpipe.extractor.localization.ContentCountry(TSukiContentLocale.gl())
                            )
                        }
                    } catch (ignore: Exception) {}
                    StreamInfo.getInfo(service, "https://youtu.be/$videoId")
                } else throw e
            }

            val rawAudioStreams = info.audioStreams ?: emptyList()
            val hasExplicitOriginal = rawAudioStreams.any { isAudioStreamExplicitlyOriginal(it) }
            val hasExplicitDubbed = rawAudioStreams.any { isAudioStreamExplicitlyDubbed(it) }

            val allAudioTracks = mutableListOf<AudioTrackOption>()
            rawAudioStreams.forEachIndexed { index, s ->
                val urlStr = s.getUrl() ?: return@forEachIndexed
                val isOriginal = determineStreamIsOriginal(s, hasExplicitOriginal, hasExplicitDubbed)
                val isAutoDubbed = !isOriginal && VideoStreamSelector.isAutoDubbedTrack(s.audioTrackName, s.audioTrackId)
                val langCode = VideoStreamSelector.normalizeAudioLanguageTag(s.audioLocale?.toLanguageTag(), s.audioTrackId)
                val label = VideoStreamSelector.formatAudioTrackLabel(
                    trackName = s.audioTrackName,
                    trackId = s.audioTrackId,
                    localeTag = s.audioLocale?.toLanguageTag(),
                    isOriginal = isOriginal,
                    isAutoDubbed = isAutoDubbed,
                    index = index
                )
                val trackKey = VideoStreamSelector.buildTrackKey(langCode, isOriginal, isAutoDubbed, label)
                val avg = s.getAverageBitrate()
                val bitrate = if (avg > 0) avg else s.getBitrate()

                allAudioTracks.add(
                    AudioTrackOption(
                        label = label,
                        url = urlStr,
                        bitrate = bitrate,
                        isOriginal = isOriginal,
                        languageCode = langCode,
                        trackKey = trackKey,
                        isAutoDubbed = isAutoDubbed
                    )
                )
            }

            val distinctAudioTracks = allAudioTracks
                .groupBy { it.trackKey.ifBlank { it.label } }
                .map { (_, list) -> list.maxByOrNull { it.bitrate } ?: list.first() }
                .sortedWith(
                    compareByDescending<AudioTrackOption> { it.isOriginal }
                        .thenBy { it.isAutoDubbed }
                        .thenBy { it.label }
                )

            val originalTrack = distinctAudioTracks.firstOrNull { it.isOriginal } ?: distinctAudioTracks.firstOrNull()

            val originalStreams = rawAudioStreams.filter { s ->
                determineStreamIsOriginal(s, hasExplicitOriginal, hasExplicitDubbed)
            }.ifEmpty { rawAudioStreams }

            val sortedOriginalAudioStreams = originalStreams.sortedWith(
                compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> { s ->
                    if (s.getAverageBitrate() > 0) s.getAverageBitrate() else s.getBitrate()
                }.thenByDescending { s ->
                    val fmt = s.getFormat()?.name?.lowercase() ?: ""
                    when {
                        fmt.contains("opus") || fmt.contains("webm") -> 3
                        fmt.contains("m4a") || fmt.contains("mp4") || fmt.contains("aac") -> 2
                        else -> 1
                    }
                }
            )

            val aacCandidates = originalStreams
                .filter { s ->
                    val fmt = s.getFormat()?.name?.lowercase() ?: ""
                    fmt.contains("m4a") || fmt.contains("mp4") || fmt.contains("aac")
                }
                .ifEmpty {
                    rawAudioStreams.filter { s ->
                        val fmt = s.getFormat()?.name?.lowercase() ?: ""
                        fmt.contains("m4a") || fmt.contains("mp4") || fmt.contains("aac")
                    }
                }
            val aacStream = if (AudioQualityPolicy.isActive()) {
                AudioQualityPolicy.selectStream(
                    streams = aacCandidates,
                    bitrateOf = { if (it.getAverageBitrate() > 0) it.getAverageBitrate() else it.getBitrate() },
                    isOpus = { false }
                )
            } else {
                aacCandidates.maxByOrNull { if (it.getAverageBitrate() > 0) it.getAverageBitrate() else it.getBitrate() }
            }
            val aacAudioUrl = aacStream?.getUrl()
            val aacAudioBitrate = aacStream?.let {
                if (it.getAverageBitrate() > 0) it.getAverageBitrate() else it.getBitrate()
            } ?: 0

            val bestAudioStream = AudioQualityPolicy.selectStream(
                streams = sortedOriginalAudioStreams.filter { !it.getUrl().isNullOrEmpty() },
                bitrateOf = { s -> if (s.getAverageBitrate() > 0) s.getAverageBitrate() else s.getBitrate() },
                isOpus = { s ->
                    val fmt = s.getFormat()?.name?.lowercase() ?: ""
                    fmt.contains("opus") || fmt.contains("webm")
                }
            ) ?: sortedOriginalAudioStreams.firstOrNull { !it.getUrl().isNullOrEmpty() }
            var bestAudioUrl: String? = bestAudioStream?.getUrl() ?: originalTrack?.url
            var maxAudioBitrate = (if ((bestAudioStream?.getAverageBitrate() ?: 0) > 0) bestAudioStream?.getAverageBitrate() else bestAudioStream?.getBitrate()) ?: (originalTrack?.bitrate ?: 0)
            val audioCodecLabel = bestAudioStream?.getFormat()?.name?.lowercase()?.let { fmt ->
                when {
                    fmt.contains("opus") || fmt.contains("webm") -> "Opus"
                    fmt.contains("m4a") || fmt.contains("mp4") || fmt.contains("aac") -> "AAC"
                    else -> null
                }
            }
            val selectedAudioTrackName = originalTrack?.label ?: appContext?.getString(R.string.xtr_audio_original) ?: "Original audio"
            val audioStreamChoices = sortedOriginalAudioStreams.mapNotNull { s ->
                val u = s.getUrl() ?: return@mapNotNull null
                val avgBr = s.getAverageBitrate()
                val br = if (avgBr > 0) avgBr else s.getBitrate()
                val fmt = s.getFormat()?.name?.lowercase() ?: ""
                val codec = when {
                    fmt.contains("opus") || fmt.contains("webm") -> "Opus"
                    fmt.contains("m4a") || fmt.contains("mp4") || fmt.contains("aac") -> "AAC"
                    else -> null
                }
                AudioStreamChoice(u, codec, br)
            }.distinctBy { it.codec to it.bitrate }

            var bestProgressiveVideoUrl: String? = null
            var maxProgressiveBitrate = 0
            val progressiveStreams = info.videoStreams ?: emptyList()
            for (pvs in progressiveStreams) {
                val u = pvs.getUrl() ?: continue
                val br = pvs.getBitrate()
                if (br > maxProgressiveBitrate) {
                    maxProgressiveBitrate = br
                    bestProgressiveVideoUrl = u
                }
            }

            var bestVideoUrl: String? = null
            var bestVideoQuality: String? = null
            var maxVideoBitrate = 0
            var bestVideoHeight = 0
            val videoOnlyStreams = info.videoOnlyStreams ?: emptyList()
            for (vs in videoOnlyStreams) {
                val u = vs.getUrl() ?: continue
                val br = vs.getBitrate()
                val q = vs.getResolution()
                val height = q?.let { RESOLUTION_HEIGHT_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
                val isBetter = bestVideoUrl == null ||
                    height > bestVideoHeight ||
                    (height == bestVideoHeight && br > maxVideoBitrate)
                if (isBetter) {
                    maxVideoBitrate = br
                    bestVideoUrl = u
                    bestVideoQuality = q
                    bestVideoHeight = height
                }
            }
            if (bestVideoUrl == null) {
                progressiveStreams.forEach { vs ->
                    val u = vs.getUrl() ?: return@forEach
                    val br = vs.getBitrate()
                    val q = vs.getResolution()
                    if (br > maxVideoBitrate) {
                        maxVideoBitrate = br
                        bestVideoUrl = u
                        bestVideoQuality = q
                    }
                }
            }

            val allQualities = mutableListOf<QualityOption>()
            (info.videoOnlyStreams ?: emptyList()).forEach { vs ->
                val u = vs.getUrl() ?: return@forEach
                val h = vs.getHeight().takeIf { it > 0 } ?: vs.getResolution()?.filter { it.isDigit() }?.toIntOrNull() ?: 0
                val fps = vs.fps.takeIf { it > 0 } ?: 0
                val isHdr = vs.getResolution()?.contains("HDR", ignoreCase = true) == true ||
                    vs.codec?.contains("vp9.2", ignoreCase = true) == true ||
                    vs.codec?.contains("av01.0.09", ignoreCase = true) == true
                val label = VideoStreamSelector.formatQualityLabel(h, fps, isHdr, vs.getResolution())
                allQualities.add(QualityOption(label, u, vs.getBitrate(), h, isVideoOnly = true, fps = fps, isHdr = isHdr, codec = vs.codec))
            }

            val videoOnlyLabels = allQualities.map { it.label }.toSet()
            (info.videoStreams ?: emptyList()).forEach { vs ->
                val u = vs.getUrl() ?: return@forEach
                val h = vs.getHeight().takeIf { it > 0 } ?: vs.getResolution()?.filter { it.isDigit() }?.toIntOrNull() ?: 0
                val fps = vs.fps.takeIf { it > 0 } ?: 0
                val isHdr = vs.getResolution()?.contains("HDR", ignoreCase = true) == true ||
                    vs.codec?.contains("vp9.2", ignoreCase = true) == true ||
                    vs.codec?.contains("av01.0.09", ignoreCase = true) == true
                val label = VideoStreamSelector.formatQualityLabel(h, fps, isHdr, vs.getResolution())
                if (label !in videoOnlyLabels) {
                    allQualities.add(QualityOption(label, u, vs.getBitrate(), h, isVideoOnly = false, fps = fps, isHdr = isHdr, codec = vs.codec))
                }
            }
            val distinctQualities = allQualities
                .filter { it.url.isNotBlank() }
                .groupBy { it.label }
                .mapNotNull { (_, list) -> VideoStreamSelector.pickPreferredStreamForLabel(list) }
                .sortedWith(
                    compareByDescending<QualityOption> { it.height }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.bitrate }
                )

            val channelAvatar = ImageUrlPolicy.normalizeImageUrl(info.uploaderAvatars?.maxByOrNull { it.height }?.url)
            val channelId = info.uploaderUrl?.substringAfterLast("/")?.substringBefore("?")
            val uploader = info.uploaderName
            val pageTitle = info.name
            val pageThumbnail = ImageUrlPolicy.normalizeImageUrl(info.thumbnails?.maxByOrNull { it.height }?.url)
            val pageDurationMs = (info.duration.takeIf { it > 0 } ?: 0L) * 1000L

            if (bestAudioUrl != null || bestVideoUrl != null) {
                if (bestAudioUrl == null && bestVideoUrl != null) bestAudioUrl = bestVideoUrl
                Log.i("YouTubeExtractor", "NewPipe stream success for $videoId: audio=${bestAudioUrl?.take(30)} video=${bestVideoUrl?.take(30)} progressive=${bestProgressiveVideoUrl?.take(30)} qualities=${distinctQualities.map { it.label }} audioTracks=${distinctAudioTracks.map { it.label }}")
                val streamRes = StreamResult(
                    audioUrl = bestAudioUrl,
                    videoUrl = bestVideoUrl,
                    progressiveVideoUrl = bestProgressiveVideoUrl,
                    aacAudioUrl = aacAudioUrl,
                    aacAudioBitrate = aacAudioBitrate,
                    audioBitrate = maxAudioBitrate,
                    audioCodecLabel = audioCodecLabel,
                    videoQuality = bestVideoQuality,
                    availableQualities = distinctQualities,
                    availableAudioTracks = distinctAudioTracks,
                    availableAudioStreams = audioStreamChoices,
                    selectedAudioTrack = selectedAudioTrackName,
                    channelAvatarUrl = channelAvatar,
                    channelId = channelId,
                    uploaderName = uploader,
                    title = pageTitle,
                    thumbnailUrl = pageThumbnail,
                    durationMs = pageDurationMs
                )
                putStreamCache(videoId, streamRes)
                return streamRes
            }
            Log.w("YouTubeExtractor", "NewPipe returned no urls for $videoId, trying legacy")
        } catch (e: Exception) {
            Log.e("YouTubeExtractor", "NewPipe stream extraction failed for $videoId: ${e.message}", e)
        }

        Log.w("YouTubeExtractor", "No se pudo resolver stream para $videoId")
        return StreamResult(null, null)
    }

    private fun StreamInfoItem.toMediaTrack(isVideoSearch: Boolean): MediaTrack? {
        return try {
            val rawUrl = url ?: return null
            val videoIdRegex = Regex("(?:[?&]v=|youtu\\.be/|/shorts/|/embed/|/live/|/v/)([A-Za-z0-9_-]{11})")
            val videoId = videoIdRegex.find(rawUrl)?.groupValues?.get(1)
                ?: when {
                    rawUrl.contains("watch?v=") -> rawUrl.substringAfter("watch?v=").substringBefore("&")
                    rawUrl.contains("youtu.be/") -> rawUrl.substringAfter("youtu.be/").substringBefore("?")
                    rawUrl.contains("/shorts/") -> rawUrl.substringAfter("/shorts/").substringBefore("?")
                    else -> rawUrl.substringAfterLast("/").substringBefore("?").substringBefore("&")
                }.take(11)
            if (videoId.length != 11) return null
            val title = name ?: "Unknown"
            val artist = uploaderName ?: "YouTube"
            val artwork = ImageUrlPolicy.normalizeImageUrl(thumbnails.maxByOrNull { it.height }?.url) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val isLive = streamType == StreamType.LIVE_STREAM
            val isUpcoming = streamType == StreamType.NONE
            var durationSec = if (duration > 0) duration.toInt() else 0
            if (isLive) durationSec = 0
            val durationMs = durationSec * 1000L
            val viewCountText = if (viewCount > 0) formatViewCount(viewCount) else null
            val published = textualUploadDate ?: ""
            val avatar = ImageUrlPolicy.normalizeImageUrl(uploaderAvatars.maxByOrNull { it.height }?.url)
            val channelId = uploaderUrl?.substringAfterLast("/")?.substringBefore("?") ?: ""
            MediaTrack(
                id = videoId,
                title = title,
                artist = artist,
                artworkUrl = artwork,
                isLocal = false,
                mediaType = if (isVideoSearch) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO,
                videoId = videoId,
                viewCountText = viewCountText,
                publishedTimeText = published,
                isVideoItem = isVideoSearch,
                durationMs = durationMs,
                viewCount = viewCount,
                isLive = isLive,
                isUpcoming = isUpcoming,
                channelId = channelId,
                channelThumbnailUrl = avatar,
                channelThumbnailUrls = uploaderAvatars.mapNotNull { it.url },
                durationSeconds = durationSec
            )
        } catch (e: Exception) {
            Log.w("YouTubeExtractor", "toMediaTrack failed: ${e.message}")
            null
        }
    }

    private fun localizedFallbackQuery(esQuery: String, defaultQuery: String): String =
        if (TSukiContentLocale.hl().startsWith("es")) esQuery else defaultQuery

    private fun formatViewCount(count: Long): String {
        val es = TSukiContentLocale.hl().startsWith("es")
        val (factor, esSuffix, enSuffix) = when {
            count >= 1_000_000_000 -> Triple(1_000_000_000.0, " mil M", "B")
            count >= 1_000_000 -> Triple(1_000_000.0, " M", "M")
            count >= 1_000 -> Triple(1_000.0, " mil", "K")
            else -> return count.toString()
        }
        val value = count / factor
        val formatted = if (value >= 100) String.format(java.util.Locale.US, "%.0f", value)
        else String.format(java.util.Locale.US, "%.1f", value)
        return formatted + if (es) esSuffix else enSuffix
    }

    private fun isAudioStreamExplicitlyOriginal(stream: org.schabi.newpipe.extractor.stream.AudioStream): Boolean {
        if (stream.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL) return true
        val name = stream.audioTrackName?.lowercase() ?: ""
        val id = stream.audioTrackId?.lowercase() ?: ""
        return name.contains("original") || id.contains("original") || id.endsWith(".4")
    }

    private fun isAudioStreamExplicitlyDubbed(stream: org.schabi.newpipe.extractor.stream.AudioStream): Boolean {
        if (stream.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.DUBBED) return true
        val name = stream.audioTrackName?.lowercase() ?: ""
        val id = stream.audioTrackId?.lowercase() ?: ""
        return name.contains("dobl") || name.contains("dub") || id.contains("dub")
    }

    private fun determineStreamIsOriginal(
        stream: org.schabi.newpipe.extractor.stream.AudioStream,
        hasExplicitOriginal: Boolean,
        hasExplicitDubbed: Boolean
    ): Boolean {
        return when {
            hasExplicitOriginal -> isAudioStreamExplicitlyOriginal(stream)
            hasExplicitDubbed -> !isAudioStreamExplicitlyDubbed(stream)
            else -> true
        }
    }
}

