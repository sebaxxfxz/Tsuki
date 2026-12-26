package com.example.tsuki.playback

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import com.example.tsuki.data.local.DownloadsDatabase
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.network.YouTubeExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

class DownloadEngine(
    private val context: Context,
    private val downloadsDb: DownloadsDatabase,
    private val lyricsHelper: com.example.tsuki.lyrics.LyricsHelper,
    private val youtubeExtractor: YouTubeExtractor
) {

    companion object {
        private const val TAG = "DownloadEngine"
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())
    private val _offlineTracks = kotlinx.coroutines.flow.MutableStateFlow<List<MediaTrack>>(emptyList())
    val offlineTracks: kotlinx.coroutines.flow.StateFlow<List<MediaTrack>> = _offlineTracks
    private val downloadedIds = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val activeDownloads = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    private val pendingStore = PendingDownloadsStore(File(context.filesDir, "pending_downloads.json"))
    private val downloadProgress = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Int>>(emptyMap())
    private val audioJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val drainMutex = Mutex()
    val downloadQueue: StateFlow<List<DownloadQueueItem>> =
        combine(pendingStore.items, downloadProgress, DownloadQueuePolicy::buildQueue)
            .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val isBusy: Boolean get() = audioJobs.isNotEmpty()

    init {
        if (DownloadQueuePolicy.recoverable(pendingStore.items.value).isNotEmpty()) {
            DownloadRecoveryWorker.enqueue(context)
        }
        scope.launch {
            migrateLegacyMetaFiles()
            refreshSync()
            repairPlaceholderDownloads()
        }
    }

    fun refresh() {
        scope.launch {
            refreshSync()
        }
    }

    private suspend fun refreshSync() = withContext(Dispatchers.IO) {
        val tracks = downloadsDb.getAllDownloadedTracks().ifEmpty { getDownloadedTracks() }
        downloadedIds.clear()
        tracks.forEach { downloadedIds[it.videoId ?: it.id] = true }
        _offlineTracks.value = tracks
    }

    private val httpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 8; maxRequestsPerHost = 6 })
        .build()

    private suspend fun downloadUrlFast(url: String, targetFile: File, onProgress: (Int) -> Unit = {}): Boolean {
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        if (tryParallelSegments(url, partFile, onProgress)) return true
        currentCoroutineContext().ensureActive()
        return downloadToFile(url, targetFile, currentCoroutineContext()[Job], onProgress)
    }

    private suspend fun tryParallelSegments(url: String, partFile: File, onProgress: (Int) -> Unit): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        try {
            val total = probeContentLength(url) ?: return@withContext false
            if (total < 2L * 1024L * 1024L) return@withContext false
            val segments = 4
            val segFiles = (0 until segments).map { File(partFile.parentFile, "${partFile.name}.seg$it") }
            segFiles.forEach { runCatching { it.delete() } }
            val totalRead = java.util.concurrent.atomic.AtomicLong(0L)
            val lastPercent = java.util.concurrent.atomic.AtomicInteger(-1)
            val sizePer = total / segments
            try {
                kotlinx.coroutines.coroutineScope {
                    (0 until segments).map { i ->
                        async(Dispatchers.IO) {
                            val start = i * sizePer
                            val end = if (i == segments - 1) total - 1 else (i + 1) * sizePer - 1
                            val req = buildYouTubeDownloadRequest(url, rangeHeader = "bytes=$start-$end")
                            httpClient.newCall(req).execute().use { resp ->
                                if (resp.code != 206) throw java.io.IOException("range unsupported:${resp.code}")
                                val b = resp.body ?: throw java.io.IOException("empty segment")
                                b.byteStream().use { input ->
                                    java.io.BufferedOutputStream(java.io.FileOutputStream(segFiles[i])).use { out ->
                                        val buf = ByteArray(128 * 1024)
                                        var n: Int
                                        while (input.read(buf).also { n = it } != -1) {
                                            ensureActive()
                                            out.write(buf, 0, n)
                                            val read = totalRead.addAndGet(n.toLong())
                                            val pct = ((read * 100) / total).toInt().coerceIn(0, 100)
                                            val prev = lastPercent.getAndSet(pct)
                                            if (prev < pct) onProgress(pct)
                                        }
                                        out.flush()
                                    }
                                }
                            }
                        }
                    }.forEach { it.await() }
                }
            } catch (_: Exception) {
                segFiles.forEach { runCatching { it.delete() } }
                return@withContext false
            }
            try {
                java.io.BufferedOutputStream(java.io.FileOutputStream(partFile)).use { out ->
                    val buf = ByteArray(128 * 1024)
                    segFiles.forEach { seg ->
                        seg.inputStream().use { input ->
                            var n: Int
                            while (input.read(buf).also { n = it } != -1) out.write(buf, 0, n)
                        }
                    }
                    out.flush()
                }
            } finally {
                segFiles.forEach { runCatching { it.delete() } }
            }
            if (!partFile.exists() || partFile.length() < total) {
                runCatching { partFile.delete() }
                return@withContext false
            }
            onProgress(100)
            true
        } catch (_: Exception) { false }
    }

    private fun buildYouTubeDownloadRequest(url: String, rangeHeader: String? = null): Request {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull()
        val clientParam = uri?.getQueryParameter("c")
        val ua = YouTubeStreamRequestPolicy.resolveUserAgentForClient(
            clientParam = clientParam,
            fallbackUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            androidUa = {
                runCatching { org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getAndroidUserAgent(null) }
                    .getOrDefault("com.google.android.youtube/21.03.36 (Linux; U; Android 15; US) gzip")
            },
            iosUa = {
                runCatching { org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getIosUserAgent(null) }
                    .getOrDefault("com.google.ios.youtube/21.03.2(iPhone16,2; U; CPU iOS 18_7_2 like Mac OS X; US)")
            },
            visionOsUa = {
                runCatching { org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getVisionOsUserAgent(null) }
                    .getOrDefault("com.google.visionos.youtube/1.02(RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X; US)")
            }
        )
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
        for ((k, v) in YouTubeStreamRequestPolicy.headersForClient(clientParam)) {
            builder.header(k, v)
        }
        if (rangeHeader != null) {
            builder.header("Range", rangeHeader)
        }
        return builder.build()
    }

    private fun probeContentLength(url: String): Long? {
        return try {
            val req = buildYouTubeDownloadRequest(url, rangeHeader = "bytes=0-0")
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code != 206) return null
                val cr = resp.header("Content-Range") ?: return null
                cr.substringAfter("/").toLongOrNull()
            }
        } catch (_: Exception) { null }
    }

    @kotlinx.serialization.Serializable
    private data class DownloadMeta(
        val title: String,
        val artist: String,
        val artworkUrl: String? = null
    )

    private val metaJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private val downloadDir: File
        get() = File(context.filesDir, "tsuki_offline_downloads").also {
            if (!it.exists()) it.mkdirs()
        }

    private val legacyDownloadDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "tsuki_offline_downloads")

    private fun metaFile(videoId: String) = File(downloadDir, "$videoId.meta.json")

    private fun legacyMetaFile(videoId: String) = File(legacyDownloadDir, "$videoId.meta.json")

    private suspend fun writeMeta(
        track: MediaTrack,
        videoId: String,
        targetFile: File,
        isVideo: Boolean = false,
        fallbackTitle: String? = null,
        fallbackArtist: String? = null,
        fallbackArtworkUrl: String? = null,
        fallbackDurationMs: Long = 0L
    ): ResolvedDownloadMetadata {
        val resolved = resolveDownloadMetadata(
            trackTitle = track.title,
            trackArtist = track.artist,
            trackArtworkUrl = track.artworkUrl,
            trackDurationMs = track.durationMs,
            fallbackTitle = fallbackTitle,
            fallbackArtist = fallbackArtist,
            fallbackArtworkUrl = fallbackArtworkUrl,
            fallbackDurationMs = fallbackDurationMs,
            videoId = videoId
        )
        downloadsDb.saveDownload(
            videoId = videoId,
            title = resolved.title,
            artist = resolved.artist,
            artworkUrl = resolved.artworkUrl,
            filePath = targetFile.absolutePath,
            durationMs = resolved.durationMs,
            isVideo = isVideo,
            fileSize = targetFile.length()
        )
        refreshSync()
        return resolved
    }

    private suspend fun repairPlaceholderDownloads() = withContext(Dispatchers.IO) {
        val current = runCatching { downloadsDb.getAllDownloadedTracks() }.getOrElse { return@withContext }
        val placeholders = current.filter { t ->
            val vid = t.videoId ?: t.id
            isPlaceholderDownloadMetadata(t.title, t.artist, vid)
        }
        if (placeholders.isEmpty()) return@withContext
        var repaired = false
        for (t in placeholders) {
            val vid = t.videoId ?: t.id
            if (vid.isBlank() || activeDownloads.containsKey(vid)) continue
            val detailed = runCatching {
                kotlinx.coroutines.withTimeoutOrNull(15_000L) { youtubeExtractor.getStreamUrlsDetailed(vid) }
            }.getOrNull() ?: continue
            val resolved = resolveDownloadMetadata(
                trackTitle = t.title,
                trackArtist = t.artist,
                trackArtworkUrl = t.artworkUrl,
                trackDurationMs = t.durationMs,
                fallbackTitle = detailed.title,
                fallbackArtist = detailed.uploaderName,
                fallbackArtworkUrl = detailed.thumbnailUrl,
                fallbackDurationMs = detailed.durationMs,
                videoId = vid
            )
            if (isPlaceholderDownloadMetadata(resolved.title, resolved.artist, vid)) continue
            val filePath = t.streamUrl?.let { raw ->
                runCatching { android.net.Uri.parse(raw).path }.getOrNull()
            }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                ?: listOf("m4a", "webm", "mp4").firstNotNullOfOrNull { ext ->
                    File(downloadDir, "$vid.$ext").takeIf { it.exists() && it.length() > 0L }
                }
                ?: continue
            downloadsDb.saveDownload(
                videoId = vid,
                title = resolved.title,
                artist = resolved.artist,
                artworkUrl = resolved.artworkUrl,
                filePath = filePath.absolutePath,
                durationMs = resolved.durationMs,
                isVideo = t.isVideoItem,
                fileSize = filePath.length()
            )
            repaired = true
        }
        if (repaired) refreshSync()
    }

    private suspend fun migrateLegacyMetaFiles() = withContext(Dispatchers.IO) {
        val dirs = listOf(downloadDir, legacyDownloadDir).distinctBy { it.absolutePath }
        dirs.forEach { dir ->
            val metaFiles = dir.listFiles { _, name -> name.endsWith(".meta.json") } ?: return@forEach
            for (metaFile in metaFiles) {
                val videoId = metaFile.name.removeSuffix(".meta.json")
                val targetAudio = File(dir, "$videoId.m4a").takeIf { it.exists() && it.length() > 0 }
                    ?: File(dir, "$videoId.webm").takeIf { it.exists() && it.length() > 0 }
                val targetVideo = File(dir, "$videoId.mp4").takeIf { it.exists() && it.length() > 0 }
                val meta = runCatching {
                    metaJson.decodeFromString<DownloadMeta>(metaFile.readText())
                }.getOrNull()
                if (meta != null) {
                    if (targetAudio != null) {
                        downloadsDb.saveDownload(
                            videoId = videoId,
                            title = meta.title,
                            artist = meta.artist,
                            artworkUrl = meta.artworkUrl,
                            filePath = targetAudio.absolutePath,
                            isVideo = false,
                            fileSize = targetAudio.length()
                        )
                    }
                    if (targetVideo != null) {
                        downloadsDb.saveDownload(
                            videoId = videoId,
                            title = meta.title,
                            artist = meta.artist,
                            artworkUrl = meta.artworkUrl,
                            filePath = targetVideo.absolutePath,
                            isVideo = true,
                            fileSize = targetVideo.length()
                        )
                    }
                }
                runCatching { metaFile.delete() }
            }
        }
    }

    suspend fun downloadTrack(
        track: MediaTrack,
        persistPending: Boolean = true,
        onProgress: (Int) -> Unit = {}
    ): MediaTrack? = withContext(Dispatchers.IO) {
        val videoId = track.videoId ?: track.id
        if (videoId.isBlank()) return@withContext null
        reuseDownloadedAudio(track, videoId)?.let {
            pendingStore.update { list -> DownloadQueuePolicy.remove(list, videoId) }
            return@withContext it
        }
        coroutineScope {
            val work = async(start = CoroutineStart.LAZY) {
                fetchAudioTrack(track, videoId) { percent ->
                    downloadProgress.update { it + (videoId to percent) }
                    onProgress(percent)
                }
            }
            val owner = audioJobs.putIfAbsent(videoId, work)
            if (owner != null) {
                work.cancel()
                owner.join()
                return@coroutineScope reuseDownloadedAudio(track, videoId)
            }
            try {
                if (!track.isLocal && persistPending) {
                    pendingStore.update { DownloadQueuePolicy.enqueue(it, track.toPending(videoId)) }
                    DownloadRecoveryWorker.enqueue(context)
                }
                downloadProgress.update { it + (videoId to 0) }
                val result = work.await()
                pendingStore.update {
                    if (result != null) DownloadQueuePolicy.remove(it, videoId) else DownloadQueuePolicy.recordFailure(it, videoId)
                }
                if (result == null) {
                    if (!track.isLocal && persistPending) DownloadRecoveryWorker.enqueue(context)
                } else {
                    prefetchLyrics(result, videoId)
                }
                result
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                null
            } finally {
                audioJobs.remove(videoId, work)
                downloadProgress.update { it - videoId }
            }
        }
    }

    private suspend fun reuseDownloadedAudio(track: MediaTrack, videoId: String): MediaTrack? {
        val file = downloadedAudioFile(videoId) ?: return null
        if (!isPlaceholderDownloadMetadata(track.title, track.artist, videoId)) {
            writeMeta(track, videoId, file, isVideo = false)
        }
        downloadedIds[videoId] = true
        return track.copy(isLocal = true, streamUrl = android.net.Uri.fromFile(file).toString(), mediaType = MediaType.LOCAL_AUDIO, isVideoItem = false)
    }

    private suspend fun fetchAudioTrack(
        track: MediaTrack,
        videoId: String,
        onProgress: (Int) -> Unit
    ): MediaTrack? = withContext(Dispatchers.IO) {
        try {
            val detailed = try {
                kotlinx.coroutines.withTimeoutOrNull(30_000L) { youtubeExtractor.getStreamUrlsDetailed(videoId) }
            } catch (_: Exception) { null } ?: return@withContext null


            val policyAudioUrl = detailed.resolveAudioChoiceForPolicy()?.url ?: detailed.audioUrl
            val downloadUrl = com.example.tsuki.network.DataSaverNetworkPolicy.selectDownloadAudioUrl(
                policyAudioUrl = policyAudioUrl,
                aacAudioUrl = detailed.aacAudioUrl,
                aacBitrateBps = detailed.aacAudioBitrate,
                progressiveVideoUrl = detailed.videoUrl,
                isDataSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
            ) ?: return@withContext null
            val ext = if (
                downloadUrl.contains("audio%2Fwebm") || downloadUrl.contains("audio/webm") ||
                downloadUrl.contains("codec%3Dopus") || downloadUrl.contains("codec=opus")
            ) "webm" else "m4a"
            val targetFile = File(downloadDir, "$videoId.$ext")
            val partFile = File(downloadDir, "$videoId.$ext.part")

            if (!downloadUrlFast(downloadUrl, targetFile, onProgress)) return@withContext null

            if (partFile.exists() && !partFile.renameTo(targetFile)) {
                Log.e(TAG, "Could not finalize audio download for $videoId")
                partFile.delete()
                return@withContext null
            }

            val resolved = writeMeta(
                track = track,
                videoId = videoId,
                targetFile = targetFile,
                isVideo = false,
                fallbackTitle = detailed.title,
                fallbackArtist = detailed.uploaderName,
                fallbackArtworkUrl = detailed.thumbnailUrl,
                fallbackDurationMs = detailed.durationMs
            )
            downloadedIds[videoId] = true

            return@withContext track.copy(
                title = resolved.title,
                artist = resolved.artist,
                artworkUrl = resolved.artworkUrl,
                durationMs = resolved.durationMs,
                isLocal = true,
                streamUrl = android.net.Uri.fromFile(targetFile).toString(),
                mediaType = MediaType.LOCAL_AUDIO,
                isVideoItem = false
            )
        } catch (e: CancellationException) {
            deletePartialAudio(videoId)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "downloadTrack failed for $videoId", e)
            deletePartialAudio(videoId)
            return@withContext null
        }
    }

    private fun deletePartialAudio(videoId: String) {
        File(downloadDir, "$videoId.m4a.part").delete()
        File(downloadDir, "$videoId.webm.part").delete()
        File(downloadDir, "$videoId.tmp").delete()
    }

    private fun prefetchLyrics(track: MediaTrack, videoId: String) {
        if (com.example.tsuki.network.AudioQualityPolicy.isActive()) return
        scope.launch {
            runCatching {
                lyricsHelper.getLyrics(videoId, track.title, track.artist, (track.durationMs / 1000).toInt())
            }.onFailure { Log.w(TAG, "Lyrics prefetch failed for $videoId", it) }
        }
    }

    private fun MediaTrack.toPending(videoId: String) = PendingDownload(videoId, title, artist, artworkUrl)

    fun cancelDownload(videoId: String) = cancelDownloads(setOf(videoId))

    fun cancelDownloads(videoIds: Set<String>) {
        pendingStore.update { list -> list.filterNot { it.videoId in videoIds } }
        videoIds.forEach { audioJobs[it]?.cancel() }
    }

    fun retryDownload(videoId: String) {
        pendingStore.update { DownloadQueuePolicy.retry(it, videoId) }
        resumePending()
    }

    fun pauseAll() {
        pendingStore.update { DownloadQueuePolicy.setPaused(it, true) }
        audioJobs.values.forEach { it.cancel() }
    }

    fun resumeAll() {
        pendingStore.update { DownloadQueuePolicy.setPaused(it, false) }
        resumePending()
    }

    fun clearFailed() {
        pendingStore.update(DownloadQueuePolicy::removeFailed)
    }

    private fun resumePending() {
        DownloadRecoveryWorker.enqueue(context)
        scope.launch { drainPending() }
    }

    suspend fun drainPending(): Boolean = drainMutex.withLock {
        DownloadQueuePolicy.recoverable(pendingStore.items.value).forEach { item ->
            if (DownloadQueuePolicy.recoverable(pendingStore.items.value).any { it.videoId == item.videoId }) {
                downloadTrack(
                    MediaTrack(id = item.videoId, videoId = item.videoId, title = item.title, artist = item.artist, artworkUrl = item.artworkUrl)
                )
            }
        }
        DownloadQueuePolicy.recoverable(pendingStore.items.value).isEmpty()
    }

    private suspend fun finalizeVideoDownload(
        track: MediaTrack,
        videoId: String,
        targetFile: File,
        streams: com.example.tsuki.network.StreamResult
    ): MediaTrack {
        val resolved = writeMeta(
            track = track,
            videoId = videoId,
            targetFile = targetFile,
            isVideo = true,
            fallbackTitle = streams.title,
            fallbackArtist = streams.uploaderName,
            fallbackArtworkUrl = streams.thumbnailUrl,
            fallbackDurationMs = streams.durationMs
        )
        downloadedIds[videoId] = true
        return track.copy(
            title = resolved.title,
            artist = resolved.artist,
            artworkUrl = resolved.artworkUrl,
            durationMs = resolved.durationMs,
            isLocal = true,
            streamUrl = android.net.Uri.fromFile(targetFile).toString(),
            mediaType = MediaType.STREAM_VIDEO,
            isVideoItem = true
        )
    }

    suspend fun downloadVideo(
        track: MediaTrack,
        quality: String = "720p",
        onProgress: (Int) -> Unit = {}
    ): MediaTrack? = withContext(Dispatchers.IO) {
        val videoId = track.videoId ?: track.id
        if (videoId.isBlank()) return@withContext null
        File(downloadDir, "$videoId.mp4").takeIf { it.exists() && it.length() > 0 }?.let {
            if (!isPlaceholderDownloadMetadata(track.title, track.artist, videoId)) {
                writeMeta(track, videoId, it, isVideo = true)
            }
            downloadedIds[videoId] = true
            return@withContext track.copy(isLocal = true, streamUrl = android.net.Uri.fromFile(it).toString(), mediaType = MediaType.STREAM_VIDEO, isVideoItem = true)
        }
        val downloadKey = "$videoId:video"
        val currentJob = coroutineContext[kotlinx.coroutines.Job]
        if (currentJob != null) {
            val busy = activeDownloads.putIfAbsent(downloadKey, currentJob)
            if (busy != null) {
                try {
                    kotlinx.coroutines.withTimeoutOrNull(90_000L) { busy.join() }
                } catch (_: Exception) {}
                File(downloadDir, "$videoId.mp4").takeIf { it.exists() && it.length() > 0 }?.let {
                    downloadedIds[videoId] = true
                    return@withContext track.copy(isLocal = true, streamUrl = android.net.Uri.fromFile(it).toString(), mediaType = MediaType.STREAM_VIDEO, isVideoItem = true)
                }
                return@withContext null
            }
        }
        try {
            val streams = try {
                kotlinx.coroutines.withTimeoutOrNull(30_000L) { youtubeExtractor.getStreamUrlsDetailed(videoId) }
            } catch (_: Exception) { null } ?: return@withContext null
            val targetFile = File(downloadDir, "$videoId.mp4")

            val isSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
            val saverOption = if (isSaver) {
                com.example.tsuki.network.VideoStreamSelector.selectQualityOption(
                    qualities = streams.availableQualities,
                    preferredLabel = quality,
                    isDataSaver = true,
                    isMetered = false
                )
            } else null
            val matchedOption = if (isSaver) {
                saverOption
            } else {
                streams.availableQualities.firstOrNull { it.label.contains(quality, ignoreCase = true) }
            }
            val directProgressiveUrl = if (isSaver) {
                saverOption?.takeIf { !it.isVideoOnly && it.height in 1..480 }?.url
            } else {
                matchedOption?.takeIf { !it.isVideoOnly }?.url
            }
            val fallbackProgressiveUrl = if (isSaver) null else streams.progressiveVideoUrl
            val videoUrl = matchedOption?.url ?: if (isSaver) null else streams.videoUrl
            val audioUrl = if (isSaver) {
                streams.resolveAudioChoiceForPolicy()?.url ?: streams.audioUrl ?: streams.aacAudioUrl
            } else {
                streams.aacAudioUrl ?: streams.audioUrl
            }

            if (directProgressiveUrl != null) {
                val downloaded = downloadToFile(directProgressiveUrl, targetFile, onProgress = onProgress)
                if (downloaded) {
                    return@withContext finalizeVideoDownload(track, videoId, targetFile, streams)
                }
            }

            if (videoUrl != null && audioUrl != null && videoUrl != audioUrl) {
                val tempVideo = File(downloadDir, "$videoId.video.tmp")
                val tempAudio = File(downloadDir, "$videoId.audio.tmp")

                val videoOk = downloadToFile(videoUrl, tempVideo) { percent ->
                    onProgress((percent * 0.7f).toInt())
                }
                val audioOk = downloadToFile(audioUrl, tempAudio) { percent ->
                    onProgress(70 + (percent * 0.2f).toInt())
                }

                if (videoOk && audioOk) {
                    onProgress(92)
                    val muxSuccess = muxAudioVideo(tempVideo, tempAudio, targetFile)
                    tempVideo.delete()
                    tempAudio.delete()
                    if (muxSuccess) {
                        onProgress(100)
                        return@withContext finalizeVideoDownload(track, videoId, targetFile, streams)
                    } else {
                        targetFile.delete()
                    }
                } else {
                    tempVideo.delete()
                    tempAudio.delete()
                }
            }

            if (fallbackProgressiveUrl != null) {
                val downloaded = downloadToFile(fallbackProgressiveUrl, targetFile, onProgress = onProgress)
                if (downloaded) {
                    return@withContext finalizeVideoDownload(track, videoId, targetFile, streams)
                }
            }

            targetFile.delete()
            File(downloadDir, "$videoId.video.tmp").delete()
            File(downloadDir, "$videoId.audio.tmp").delete()
            File(downloadDir, "$videoId.mp4.part").delete()
            return@withContext null
        } catch (e: kotlinx.coroutines.CancellationException) {
            val cancelId = track.videoId ?: track.id
            File(downloadDir, "$cancelId.mp4.part").delete()
            File(downloadDir, "$cancelId.video.tmp").delete()
            File(downloadDir, "$cancelId.audio.tmp").delete()
            if (currentJob != null) activeDownloads.remove(downloadKey, currentJob)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "downloadVideo failed for ${track.videoId ?: track.id}", e)
            val failId = track.videoId ?: track.id
            File(downloadDir, "$failId.mp4.part").delete()
            File(downloadDir, "$failId.video.tmp").delete()
            File(downloadDir, "$failId.audio.tmp").delete()
            if (currentJob != null) activeDownloads.remove(downloadKey, currentJob)
            return@withContext null
        } finally {
            if (currentJob != null) activeDownloads.remove(downloadKey, currentJob)
        }
    }

    private fun downloadToFile(url: String, file: File, job: Job? = null, onProgress: (Int) -> Unit = {}): Boolean {
        try {
            val request = buildYouTubeDownloadRequest(url)

            return httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val body = response.body ?: return@use false
                val contentLength = body.contentLength()
                val partFile = File(file.parentFile, "${file.name}.part")
                body.byteStream().use { input ->
                    java.io.BufferedOutputStream(FileOutputStream(partFile)).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var bytesRead: Int
                        var totalRead = 0L
                        var lastPercent = -1
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            job?.ensureActive()
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead
                            if (contentLength > 0) {
                                val percent = ((totalRead * 100) / contentLength).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        output.flush()
                        if (contentLength > 0 && totalRead < contentLength) {
                            partFile.delete()
                            return@use false
                        }
                        if (contentLength <= 0 && totalRead <= 0) {
                            partFile.delete()
                            return@use false
                        }
                    }
                }
                if (!partFile.renameTo(file)) {
                    Log.e(TAG, "Could not finalize download to ${file.name}")
                    partFile.delete()
                    return@use false
                }
                return@use true
            }
        } catch (e: CancellationException) {
            File(file.parentFile, "${file.name}.part").delete()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "downloadToFile failed for $url", e)
            File(file.parentFile, "${file.name}.part").delete()
            return false
        }
    }

    @SuppressLint("WrongConstant")
    private fun muxAudioVideo(videoFile: File, audioFile: File, outputFile: File): Boolean {
        val muxOutput = File(outputFile.parentFile, "${outputFile.name}.mux.tmp")
        var muxer: MediaMuxer? = null
        var videoExtractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        try {
            videoExtractor = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
            audioExtractor = MediaExtractor().apply { setDataSource(audioFile.absolutePath) }

            var videoTrackIndex = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val format = videoExtractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    videoFormat = format
                    break
                }
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val format = audioExtractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (videoTrackIndex == -1 || videoFormat == null) return false

            val videoMime = videoFormat.getString(MediaFormat.KEY_MIME) ?: ""
            val audioMime = if (audioTrackIndex != -1 && audioFormat != null) audioFormat.getString(MediaFormat.KEY_MIME) ?: "" else ""

            if (videoMime.contains("webm", true) || videoMime.contains("vp9", true) || videoMime.contains("vp8", true) ||
                audioMime.contains("opus", true) || audioMime.contains("vorbis", true)) {
                return false
            }

            if (muxOutput.exists()) muxOutput.delete()
            if (outputFile.exists()) outputFile.delete()
            muxer = try {
                MediaMuxer(muxOutput.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } catch (e: Exception) {
                Log.e(TAG, "MediaMuxer init failed", e)
                return false
            }
            val muxerVideoTrack = try {
                muxer.addTrack(videoFormat)
            } catch (e: Exception) {
                Log.e(TAG, "muxer add video track failed", e)
                return false
            }
            val muxerAudioTrack = if (audioTrackIndex != -1 && audioFormat != null) {
                try {
                    muxer.addTrack(audioFormat)
                } catch (e: Exception) {
                    Log.e(TAG, "muxer add audio track failed", e)
                    -1
                }
            } else -1

            muxer.start()

            val videoMax = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 1024 * 1024
            val audioMax = if (audioFormat != null && audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 512 * 1024
            val buffer = ByteBuffer.allocateDirect(maxOf(videoMax, audioMax, 1024 * 1024))
            val bufferInfo = MediaCodec.BufferInfo()

            videoExtractor.selectTrack(videoTrackIndex)
            if (muxerAudioTrack != -1 && audioTrackIndex != -1) {
                audioExtractor.selectTrack(audioTrackIndex)
            }

            var videoDone = false
            var audioDone = (muxerAudioTrack == -1)
            var lastVideoPts = 0L
            var lastAudioPts = 0L

            while (!videoDone || !audioDone) {
                val videoTime = if (!videoDone) videoExtractor.sampleTime else Long.MAX_VALUE
                val audioTime = if (!audioDone) audioExtractor.sampleTime else Long.MAX_VALUE

                if (!videoDone && (audioDone || videoTime <= audioTime)) {
                    bufferInfo.offset = 0
                    bufferInfo.size = videoExtractor.readSampleData(buffer, 0)
                    if (bufferInfo.size < 0) {
                        videoDone = true
                    } else {
                        val pts = if (videoTime >= 0L) maxOf(lastVideoPts, videoTime) else lastVideoPts
                        lastVideoPts = pts
                        bufferInfo.presentationTimeUs = pts
                        bufferInfo.flags = videoExtractor.sampleFlags
                        muxer.writeSampleData(muxerVideoTrack, buffer, bufferInfo)
                        videoExtractor.advance()
                    }
                } else if (!audioDone) {
                    bufferInfo.offset = 0
                    bufferInfo.size = audioExtractor.readSampleData(buffer, 0)
                    if (bufferInfo.size < 0) {
                        audioDone = true
                    } else {
                        val pts = if (audioTime >= 0L) maxOf(lastAudioPts, audioTime) else lastAudioPts
                        lastAudioPts = pts
                        bufferInfo.presentationTimeUs = pts
                        bufferInfo.flags = audioExtractor.sampleFlags
                        muxer.writeSampleData(muxerAudioTrack, buffer, bufferInfo)
                        audioExtractor.advance()
                    }
                }
            }

            muxer.stop()
            if (outputFile.exists()) outputFile.delete()
            if (!muxOutput.renameTo(outputFile)) {
                Log.e(TAG, "Could not finalize mux output to ${outputFile.name}")
                muxOutput.delete()
                return false
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "muxAudioVideo failed", e)
            if (muxOutput.exists()) muxOutput.delete()
            return false
        } finally {
            try { muxer?.release() } catch (_: Exception) {}
            try { videoExtractor?.release() } catch (_: Exception) {}
            try { audioExtractor?.release() } catch (_: Exception) {}
        }
    }

    fun isDownloaded(videoId: String): Boolean {
        if (videoId.isBlank()) return false
        if (downloadedIds.containsKey(videoId)) return true
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return false
        if (legacyDownloadDir.absolutePath != downloadDir.absolutePath) {
            val legacyFiles = legacyDownloadDir.listFiles()
            if (legacyFiles != null && legacyFiles.any { it.nameWithoutExtension == videoId && it.length() > 0 }) return true
        }
        val files = downloadDir.listFiles() ?: return false
        return files.any { it.nameWithoutExtension == videoId && it.length() > 0 }
    }

    fun downloadedAudioFile(videoId: String): File? =
        listOf("m4a", "webm")
            .map { File(downloadDir, "$videoId.$it") }
            .firstOrNull { it.exists() && it.length() > 0 }

    fun getDownloadedTracks(): List<MediaTrack> {
        val fromDb = kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            downloadsDb.getAllDownloadedTracks()
        }
        if (fromDb.isNotEmpty()) return fromDb

        val primary = downloadDir.listFiles()?.toList().orEmpty()
        val legacy = if (legacyDownloadDir.absolutePath != downloadDir.absolutePath) legacyDownloadDir.listFiles()?.toList().orEmpty() else emptyList()
        val allFiles = (primary + legacy).distinctBy { it.absolutePath }
        if (allFiles.isEmpty()) return emptyList()
        return allFiles.mapNotNull { file ->
            val videoId = file.nameWithoutExtension
            if (activeDownloads.containsKey(videoId)) return@mapNotNull null
            val fileUri = android.net.Uri.fromFile(file).toString()
            val isVid = file.extension == "mp4"
            if (file.extension == "m4a" || file.extension == "webm" || isVid) {
                MediaTrack(
                    id = videoId,
                    title = "Descargado • $videoId",
                    artist = "TSuki Offline",
                    artworkUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                    isLocal = true,
                    streamUrl = fileUri,
                    mediaType = if (isVid) MediaType.STREAM_VIDEO else MediaType.LOCAL_AUDIO,
                    videoId = videoId,
                    isVideoItem = isVid
                ).also { tr ->
                    scope.launch {
                        downloadsDb.saveDownloadIfAbsent(
                            videoId = videoId,
                            title = tr.title,
                            artist = tr.artist,
                            artworkUrl = tr.artworkUrl,
                            filePath = file.absolutePath,
                            isVideo = isVid,
                            fileSize = file.length()
                        )
                    }
                }
            } else null
        }.distinctBy { "${it.videoId ?: it.id}_${it.isVideoItem}" }
    }

    fun deleteDownloadedTrack(videoId: String, onlyVideo: Boolean? = null): Boolean {
        if (videoId.isBlank()) return false
        var deleted = false
        val exts = when (onlyVideo) {
            true -> listOf("mp4")
            false -> listOf("m4a", "webm", "opus", "mp3")
            null -> listOf("m4a", "webm", "opus", "mp3", "mp4")
        }
        exts.forEach { ext ->
            val f1 = File(downloadDir, "$videoId.$ext")
            if (f1.exists()) { f1.delete(); deleted = true }
            val f2 = File(legacyDownloadDir, "$videoId.$ext")
            if (f2.exists()) { f2.delete(); deleted = true }
            File(downloadDir, "$videoId.$ext.part").delete()
            File(downloadDir, "$videoId.video.tmp").delete()
            File(downloadDir, "$videoId.audio.tmp").delete()
        }
        val stillExists = downloadDir.listFiles()?.any { it.nameWithoutExtension == videoId && it.length() > 0 } == true ||
            legacyDownloadDir.listFiles()?.any { it.nameWithoutExtension == videoId && it.length() > 0 } == true
        if (!stillExists) {
            metaFile(videoId).delete()
            legacyMetaFile(videoId).delete()
            downloadedIds.remove(videoId)
        }
        scope.launch {
            downloadsDb.removeDownload(videoId, onlyVideo)
        }
        refresh()
        return deleted
    }

    fun getDownloadStorageSizeMb(): Float {
        var totalBytes = 0L
        downloadDir.listFiles()?.forEach { totalBytes += it.length() }
        legacyDownloadDir.listFiles()?.forEach { totalBytes += it.length() }
        return totalBytes / (1024f * 1024f)
    }

    data class DownloadBatchResult(
        val success: Int,
        val failed: Int,
        val skipped: Int
    )

    fun syncMissingInBackground(tracks: List<MediaTrack>) {
        scope.launch {
            val downloaded = tracks.map { it.videoId ?: it.id }.filter { isDownloaded(it) }.toSet()
            val missing = com.example.tsuki.data.local.computeMissingTracksForSync(tracks, downloaded)
            if (missing.isNotEmpty()) runCatching { downloadTracksBatch(missing) }
        }
    }

    suspend fun downloadTracksBatch(
        tracks: List<MediaTrack>,
        onProgress: (current: Int, total: Int, trackTitle: String) -> Unit = { _, _, _ -> }
    ): DownloadBatchResult = withContext(Dispatchers.IO) {
        val pending = tracks.filterNot { isDownloaded(it.videoId ?: it.id) }
        val skipped = tracks.size - pending.size
        var success = 0
        var failed = 0
        pendingStore.update { list ->
            pending.filterNot { it.isLocal }.fold(list) { acc, track ->
                DownloadQueuePolicy.enqueue(acc, track.toPending(track.videoId ?: track.id))
            }
        }
        DownloadRecoveryWorker.enqueue(context)
        try {
            pending.forEachIndexed { index, track ->
                val id = track.videoId ?: track.id
                val isQueued = { pendingStore.items.value.any { it.videoId == id && !it.paused } }
                if (!track.isLocal && !isQueued()) return@forEachIndexed
                onProgress(index + 1, pending.size, track.title)
                val res = try {
                    downloadTrack(track)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (res != null) success++ else if (track.isLocal || isQueued()) failed++
            }
        } finally {
            refresh()
        }
        DownloadBatchResult(success, failed, skipped)
    }
}
