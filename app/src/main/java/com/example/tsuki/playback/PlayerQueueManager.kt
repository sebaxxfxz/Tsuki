@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.NormalizationAudioGain
import com.example.tsuki.playback.audio.SleepTimerAudioGain
import com.example.tsuki.R
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.recommendation.MusicTasteEngine
import com.example.tsuki.data.recommendation.MusicTasteRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.PlayerMode
import com.example.tsuki.network.AudioTrackOption
import com.example.tsuki.network.AudioStreamChoice
import com.example.tsuki.network.QualityOption
import com.example.tsuki.network.ReturnYouTubeDislikeClient
import com.example.tsuki.network.RydVoteData
import com.example.tsuki.network.SponsorBlockClient
import com.example.tsuki.network.StreamResult
import com.example.tsuki.network.VideoStreamSelector
import com.example.tsuki.network.YouTubeExtractor
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.lyrics.LyricsHelper
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap


internal fun PlayerController.rebuildShuffleIndices(queueSize: Int, currentIndex: Int) {
    if (queueSize <= 1) {
        shuffleIndices = if (queueSize == 1) listOf(0) else emptyList()
        shufflePointer = 0
        return
    }
    val others = (0 until queueSize).filter { it != currentIndex }.shuffled()
    shuffleIndices = listOf(currentIndex) + others
    shufflePointer = 0
}


internal fun PlayerController.pruneRadioQueue(state: PlayerUiState): PlayerUiState {
    if (!QueueAutomationPolicy.shouldAllowRadioTrim(
            isRadioQueue = state.isRadioQueue,
            shuffleEnabled = state.shuffleEnabled,
            isCrossfadeActive = crossfadeController.isActive
        )
    ) {
        if (QueueAutomationPolicy.shouldRescheduleRadioTrim(
                isRadioQueue = state.isRadioQueue,
                shuffleEnabled = state.shuffleEnabled,
                isCrossfadeActive = crossfadeController.isActive,
                queueSize = state.queue.size,
                currentIndex = state.queueIndex
            )
        ) {
            pendingRadioTrimAfterCrossfade = true
        }
        return state
    }
    if (!isTrimmingRadioQueue.compareAndSet(false, true)) return state
    return try {
        val pruned = RadioTrimPolicy.pruneIfNeeded(state.queue, state.queueIndex, state.isRadioQueue)
        if (pruned.droppedCount == 0) state
        else state.copy(queue = pruned.queue, queueIndex = pruned.queueIndex)
    } finally {
        isTrimmingRadioQueue.set(false)
    }
}

internal fun PlayerController.scheduleDeferredRadioTrimIfNeeded() {
    if (!pendingRadioTrimAfterCrossfade) return
    pendingRadioTrimAfterCrossfade = false
    scope.launch(Dispatchers.Main) {
        _uiState.update { current -> pruneRadioQueue(current) }
    }
}

internal fun PlayerController.playFromSharedVideoIdImpl(videoId: String, asVideo: Boolean = false) {
    val vid = videoId.trim()
    if (vid.length != 11) return
    scope.launch(Dispatchers.Main) {
        _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
        val detailed =
            withContext(Dispatchers.IO) {
                runCatching { youtubeExtractor.getStreamUrlsDetailed(vid) }.getOrNull()
            }
        val playable = detailed != null && (detailed.audioUrl != null || detailed.videoUrl != null)
        if (!playable) {
            Log.w("PlayerController", "Shared link could not be resolved for $vid")
            _uiState.update {
                it.copy(isBuffering = false, errorMessage = "No se pudo abrir el enlace de YouTube.")
            }
            return@launch
        }
        val seed =
            MediaTrack(
                id = vid,
                videoId = vid,
                title = detailed.title ?: "YouTube",
                artist = detailed.uploaderName ?: "YouTube",
                artworkUrl = detailed.thumbnailUrl,
                durationMs = detailed.durationMs,
                isVideoItem = asVideo,
            )

        val (cookie, visitorData, dataSyncId) = currentAuthTriple()
        val batch = autoQueueHelper.extendQueueBatch(
            current = seed,
            existingQueue = listOf(seed),
            continuation = null,
            forVideo = asVideo,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId
        )
        playQueue(listOf(seed) + batch.tracks, 0, asVideo, isRadio = true)
        _uiState.update { it.copy(radioContinuation = batch.continuation, radioSeedId = "RDAMVM$vid") }
    }
}


internal fun PlayerController.startRadioImpl(track: MediaTrack, asVideo: Boolean = false) {
    val seedId = track.videoId ?: track.id
    val currentId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
    val resumeAt = if (currentId == seedId) currentPositionNow().takeIf { it > 2000L } ?: -1L else -1L
    if (!track.isLocal && seedId.length != 11 && (seedId.startsWith("RD") || seedId.startsWith("VL"))) {
        _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
        playMixContents(seedId, asVideo)
        return
    }
    scope.launch(Dispatchers.Main) {
        _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
        val (cookie, visitorData, dataSyncId) = currentAuthTriple()
        val batch = withContext(Dispatchers.IO) {
            autoQueueHelper.extendQueueBatch(
                current = track,
                existingQueue = listOf(track),
                continuation = null,
                forVideo = asVideo,
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId
            )
        }
        val queue = listOf(track) + batch.tracks
        playQueue(queue, 0, asVideo, resumePositionMs = resumeAt, isRadio = true)
        _uiState.update { it.copy(radioContinuation = batch.continuation, radioSeedId = "RDAMVM$seedId") }
    }
}


internal fun PlayerController.maybeFillQueueWithRelated(tracks: List<MediaTrack>, startIndex: Int, playAsVideo: Boolean) {
    val seed = tracks.firstOrNull()
    val seedId = seed?.let { it.videoId ?: it.id }
    val allowsAutoExtend = com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)
    if (!QueueAutomationPolicy.shouldTriggerUpfrontAutoQueue(
            dataSaverAllowsAutoExtend = allowsAutoExtend,
            autoQueueEnabled = autoQueueEnabled,
            queueSize = tracks.size,
            startIndex = startIndex,
            isLocalTrack = seed?.isLocal ?: true,
            seedId = seedId,
            isExtendingQueue = isExtendingQueue
        )
    ) return
    val validSeed = seed ?: return
    val validSeedId = seedId ?: return

    isExtendingQueue = true
    val (cookie, visitorData, dataSyncId) = currentAuthTriple()
    scope.launch(Dispatchers.IO) {
        try {
            val batch = autoQueueHelper.extendQueueBatch(
                current = validSeed,
                existingQueue = tracks,
                continuation = null,
                forVideo = playAsVideo,
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId
            )
            if (batch.tracks.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    val current = _uiState.value
                    val stillSameSinglePlayback =
                        current.queue.size == 1 &&
                            current.currentTrack?.let { it.videoId ?: it.id } == validSeedId
                    if (stillSameSinglePlayback) {
                        dropPreAppended()
                        _uiState.update { state ->
                            state.copy(
                                queue = state.queue + batch.tracks,
                                radioContinuation = batch.continuation,
                                radioSeedId = state.radioSeedId ?: "RDAMVM$validSeedId"
                            )
                        }
                        prefetchTracks(batch.tracks)
                    }
                }
            } else {
                autoQueueAttemptedForIndex = -1
            }
        } catch (e: Exception) {
            Log.w("PlayerController", "Upfront AutoQueue error: ${e.message}")
            autoQueueAttemptedForIndex = -1
        } finally {
            isExtendingQueue = false
        }
    }
}

internal fun PlayerController.maybeRefillRadioQueue(track: MediaTrack) {
    val state = _uiState.value
    val seedId = track.videoId ?: track.id
    val allowsAutoExtend = com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)
    if (!QueueAutomationPolicy.shouldTriggerRadioRefill(
            dataSaverAllowsAutoExtend = allowsAutoExtend,
            autoQueueEnabled = autoQueueEnabled,
            isRadioQueue = state.isRadioQueue,
            isRepeatOne = state.repeatMode == Player.REPEAT_MODE_ONE,
            isCrossfadeActive = crossfadeController.isActive,
            isLocalTrack = track.isLocal,
            seedId = seedId,
            queueSize = state.queue.size,
            currentIndex = state.queueIndex,
            isExtendingQueue = isExtendingQueue,
            lastAttemptedIndex = radioRefillAttemptedForIndex,
            threshold = RADIO_REFILL_THRESHOLD
        )
    ) return
    radioRefillAttemptedForIndex = state.queueIndex
    isExtendingQueue = true
    scope.launch(Dispatchers.IO) {
        try {
            val latest = _uiState.value
            if (!latest.isRadioQueue) return@launch
            val current = latest.currentTrack
            val currentId = current?.let { it.videoId ?: it.id } ?: return@launch
            if (currentId != seedId) return@launch
            val (cookie, visitorData, dataSyncId) = currentAuthTriple()
            val batch = autoQueueHelper.extendQueueBatch(
                current = current,
                existingQueue = latest.queue,
                continuation = latest.radioContinuation,
                forVideo = latest.isVideoMode,
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId
            )
            if (batch.tracks.isEmpty()) return@launch
            withContext(Dispatchers.Main) {
                val s = _uiState.value
                if (!s.isRadioQueue) return@withContext
                val nowId = s.currentTrack?.let { it.videoId ?: it.id } ?: return@withContext
                if (nowId != seedId) return@withContext
                dropPreAppended()
                val appended = QueueAutomationPolicy.appendRadioBatch(
                    queue = s.queue,
                    currentIndex = s.queueIndex,
                    seedId = seedId,
                    incoming = batch.tracks,
                    nextContinuation = batch.continuation,
                    isRadioQueue = s.isRadioQueue,
                    shuffleEnabled = s.shuffleEnabled,
                    isCrossfadeActive = crossfadeController.isActive
                )
                if (QueueAutomationPolicy.shouldRescheduleRadioTrim(
                        isRadioQueue = s.isRadioQueue,
                        shuffleEnabled = s.shuffleEnabled,
                        isCrossfadeActive = crossfadeController.isActive,
                        queueSize = appended.queue.size,
                        currentIndex = appended.queueIndex
                    )
                ) {
                    pendingRadioTrimAfterCrossfade = true
                }
                _uiState.update {
                    it.copy(
                        queue = appended.queue,
                        queueIndex = appended.queueIndex,
                        radioContinuation = appended.nextContinuation,
                        radioSeedId = it.radioSeedId ?: "RDAMVM$seedId"
                    )
                }
                if (appended.appended.isNotEmpty()) {
                    prefetchTracks(appended.appended)
                }
            }
        } catch (e: Exception) {
            Log.w("PlayerController", "Radio refill error: ${e.message}")
        } finally {
            isExtendingQueue = false
        }
    }
}

internal fun PlayerController.prefetchTracksImpl(tracks: List<MediaTrack>) {
    if (dataSaverActive) return
    scope.launch(Dispatchers.IO) {
        tracks.take(2).forEach { track ->
            val videoId = track.videoId ?: track.id
            if (!track.isLocal && videoId.length == 11 && urlCache.get(videoId) == null) {
                runCatching {
                    val res = youtubeExtractor.getStreamUrlsDetailed(videoId)
                    if (res.audioUrl != null || res.videoUrl != null) {
                        urlCache.put(videoId, res)
                    }
                }
            }
        }
    }
}


internal fun PlayerController.scheduleNextTrackPrecache() {
    nextTrackPrecacheJob?.cancel()
    if (dataSaverActive) return
    if (com.example.tsuki.network.AudioQualityPolicy.isActive()) return
    if (!com.example.tsuki.util.AppForegroundState.isInForeground.value) return
    val state = _uiState.value
    if (state.isVideoMode) return
    val next = state.queue.getOrNull(state.queueIndex + 1) ?: return
    if (next.isLocal) return
    val pref = state.selectedQuality ?: "Auto"
    nextTrackPrecacheJob = scope.launch(Dispatchers.IO) {
        kotlinx.coroutines.delay(8_000L)
        runCatching { NextTrackPrecacher.precache(context, next, youtubeExtractor, pref) }
    }
}


internal fun PlayerController.computeAdvanceIndex(state: PlayerUiState): Int? {
    if (state.queue.isEmpty()) return null
    if (state.shuffleEnabled && state.queue.size > 1 && state.repeatMode != Player.REPEAT_MODE_ONE) {
        if (shuffleIndices.size == state.queue.size && shufflePointer in shuffleIndices.indices) {
            return shuffleIndices[(shufflePointer + 1) % shuffleIndices.size]
        }
        val recentSet = synchronized(shuffleHistory) {
            shuffleHistory.take(minOf(state.queue.size / 2, 20)).toSet()
        }
        val candidates = state.queue.indices.filter { it != state.queueIndex && it !in recentSet }
        return if (candidates.isNotEmpty()) candidates.random()
        else {
            val t = kotlin.random.Random.nextInt(state.queue.size)
            if (t == state.queueIndex) (t + 1) % state.queue.size else t
        }
    }
    if (state.repeatMode == Player.REPEAT_MODE_ONE) return null
    if (state.repeatMode == Player.REPEAT_MODE_OFF && state.queueIndex == state.queue.lastIndex) return null
    return (state.queueIndex + 1) % state.queue.size
}


internal fun PlayerController.dropPreAppended() {
    preAppendedKey = null
    preAppendJob?.cancel()
    preAppendJob = null
    try {
        val mc = mediaController
        if (mc != null && mc.mediaItemCount == 2) mc.removeMediaItem(1)
    } catch (_: Exception) {}
}


internal fun PlayerController.maybePreAppendNext(posMs: Long, durMs: Long) {
    if (dataSaverActive) return
    if (durMs <= 0L) return
    val remaining = durMs - posMs
    if (remaining <= 0L || remaining > 30_000L) return
    if (crossfadeController.isActive) return
    if (preAppendJob?.isActive == true) return
    val state = _uiState.value
    val target = computeAdvanceIndex(state)
    if (target == null) {
        if (state.repeatMode == Player.REPEAT_MODE_OFF &&
            state.queueIndex == state.queue.lastIndex &&
            preExtendedForIndex != state.queueIndex
        ) {
            preExtendedForIndex = state.queueIndex
            extendQueueAtEnd(state, playNow = false)
        }
        return
    }
    if (remaining > 30_000L) return
    val next = state.queue.getOrNull(target) ?: return
    val currentTrack = state.queue.getOrNull(state.queueIndex)
    val gaplessSameAlbum = crossfadeController.enabled &&
        crossfadeController.gapless &&
        currentTrack != null &&
        currentTrack.album.isNotBlank() &&
        currentTrack.album == next.album
    if (!shouldPreAppendNextTrack(crossfadeController.enabled, crossfadeController.isActive, gaplessSameAlbum)) {
        return
    }
    val nextVid = next.videoId ?: next.id
    val isOfflineDownloaded = !next.isLocal && nextVid.isNotBlank() && downloadEngine.isDownloaded(nextVid)
    if (!next.isLocal && !isOfflineDownloaded && nextVid.length != 11) return
    val key = "${state.queueIndex}_$nextVid"
    if (preAppendedKey == key) return
    if (TSukiPlaybackService.instance?.isCasting == true) return
    val mc = mediaController ?: return
    if (mc.mediaItemCount != 1) return
    preAppendJob?.cancel()
    preAppendJob = scope.launch(Dispatchers.IO) {
        try {
            val item = buildPreAppendItem(next, state.isVideoMode) ?: return@launch
            withContext(Dispatchers.Main) {
                val now = _uiState.value
                val cur = mediaController
                if (cur == null || cur.mediaItemCount != 1) return@withContext
                if (now.queueIndex != state.queueIndex) return@withContext
                val check = now.queue.getOrNull(target)
                if ((check?.videoId ?: check?.id) != nextVid) return@withContext
                if (!(cur.isPlaying || (cur.playWhenReady && cur.playbackState == Player.STATE_BUFFERING))) return@withContext
                runCatching { cur.addMediaItem(item) }
                preAppendedKey = key
                Log.d("PlayerController", "Pre-appended $nextVid for gapless advance")
            }
        } catch (_: Exception) {}
    }
}

private suspend fun PlayerController.buildPreAppendItem(track: MediaTrack, isVideo: Boolean): MediaItem? {
    val videoId = track.videoId ?: track.id
    if (track.isLocal) {
        val raw = track.streamUrl ?: return null
        val localUrl = when {
            raw.startsWith("content://") || raw.startsWith("file://") || raw.startsWith("http") -> raw
            else -> try { android.net.Uri.fromFile(java.io.File(raw)).toString() } catch (_: Exception) { raw }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUrl?.let { Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(localUrl)
            .setCustomCacheKey(com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
            .setMediaMetadata(metadata)
            .build()
    }
    if (videoId.isNotBlank() && downloadEngine.isDownloaded(videoId)) {
        val offlineTrack = downloadEngine.offlineTracks.value.find { (it.videoId ?: it.id) == videoId }
            ?: downloadEngine.getDownloadedTracks().find { (it.videoId ?: it.id) == videoId }
        val offlineUrl = offlineTrack?.streamUrl
        if (!offlineUrl.isNullOrBlank()) {
            val offlineArtwork = if (dataSaverActive) {
                com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
            } else track.artworkUrl
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(offlineArtwork?.let { Uri.parse(it) })
                .build()
            return MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(offlineUrl)
                .setCustomCacheKey(com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
                .setMediaMetadata(metadata)
                .build()
        }
    }
    if (videoId.length != 11) return null
    val cached = getFreshCachedStream(videoId)
    val detailed: StreamResult =
        if (cached != null && (cached.availableAudioTracks.isNotEmpty() || cached.availableQualities.isNotEmpty())) cached
        else {
            val res = youtubeExtractor.getStreamUrlsDetailed(videoId)
            if (res.audioUrl != null || res.videoUrl != null) putCachedStream(videoId, res)
            res
        }
    val currentPref = preferredVideoQuality.ifBlank { _uiState.value.selectedQuality ?: "Auto" }
    var option = VideoStreamSelector.selectQualityOption(
        qualities = detailed.availableQualities,
        preferredLabel = currentPref,
        isDataSaver = isDataSaverEnabled,
        isMetered = meteredNetworkMonitor.isMetered.value
    )
    val chosenAudio = if (isVideo) {
        VideoStreamSelector.selectAudioTrackOption(detailed.availableAudioTracks, preferredVideoAudioLang)
    } else null
    if (isVideo && chosenAudio != null && !chosenAudio.isOriginal && option != null && !option.isVideoOnly) {
        option = detailed.availableQualities
            .filter { it.isVideoOnly }
            .minByOrNull { kotlin.math.abs(it.height - option.height) }
            ?: option
    }
    val videoOnly = option?.isVideoOnly ?: true
    val effectiveAudioUrl = if (isVideo) {
        if (dataSaverActive && (chosenAudio == null || chosenAudio.isOriginal)) {
            detailed.resolveAudioChoiceForPolicy()?.url ?: chosenAudio?.url ?: detailed.audioUrl
        } else {
            chosenAudio?.url ?: detailed.audioUrl
        }
    } else {
        detailed.resolveAudioChoiceForPolicy()?.url ?: detailed.audioUrl
    }
    val url = if (isVideo && option?.url != null) option.url else (effectiveAudioUrl ?: detailed.videoUrl)
    if (url.isNullOrBlank()) return null
    val qualityLabel = option?.label ?: (if (currentPref.equals("Auto", ignoreCase = true)) "Auto" else currentPref)
    val extras = Bundle().apply {
        if (isVideo) putBoolean("is_video_stream", true)
        if (effectiveAudioUrl != null && isVideo && detailed.videoUrl != null && videoOnly) {
            putString("audio_stream_url", effectiveAudioUrl)
            putString("audio_cache_key", buildAudioCacheKey(track.id, chosenAudio, effectiveAudioUrl))
        }
    }
    val mergedAudio = extras.containsKey("audio_stream_url")
    val resolvedTrackArtwork = if (dataSaverActive) {
        com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
    } else track.artworkUrl
    val metadata = MediaMetadata.Builder()
        .setTitle(track.title)
        .setArtist(track.artist)
        .setAlbumTitle(track.album)
        .setArtworkUri(resolvedTrackArtwork?.let { Uri.parse(it) })
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(track.id)
        .setUri(url)
        .setCustomCacheKey(
            when {
                mergedAudio -> "${track.id}_${qualityLabel}_vo"
                isVideo -> "${track.id}_$qualityLabel"
                else -> com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id)
            }
        )
        .setMediaMetadata(metadata)
        .build()
}


internal fun PlayerController.extendQueueAtEnd(state: PlayerUiState, playNow: Boolean): Boolean {
    val currentTrack = state.currentTrack ?: state.queue.lastOrNull()
    val allowsAutoExtend = com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)
    when (QueueAutomationPolicy.shouldExtendQueueAtEnd(
        dataSaverAllowsAutoExtend = allowsAutoExtend,
        autoQueueEnabled = autoQueueEnabled,
        isExtendingQueue = isExtendingQueue,
        lastAttemptedIndex = autoQueueAttemptedForIndex,
        currentIndex = state.queueIndex,
        hasNonLocalTrack = currentTrack != null && !currentTrack.isLocal
    )) {
        EndExtensionDecision.SKIP -> return false
        EndExtensionDecision.WAIT_FOR_IN_FLIGHT -> {
            if (playNow) pendingAdvanceAfterExtend = true
            return true
        }
        EndExtensionDecision.EXTEND -> Unit
    }
    val validTrack = currentTrack ?: return false
    autoQueueAttemptedForIndex = state.queueIndex
    isExtendingQueue = true
    if (playNow) _uiState.update { it.copy(isBuffering = true) }
    scope.launch(Dispatchers.IO) {
        try {
            val (cookie, visitorData, dataSyncId) = currentAuthTriple()
            val convertToEndlessRadio = QueueAutomationPolicy.shouldConvertFiniteQueueToEndlessRadio(
                autoQueueEnabled = autoQueueEnabled,
                isRadioQueue = state.isRadioQueue,
                hasNextTrack = state.queueIndex < state.queue.lastIndex,
                hasContinuation = !state.radioContinuation.isNullOrBlank()
            )
            val batch = autoQueueHelper.extendQueueBatch(
                current = validTrack,
                existingQueue = state.queue,
                continuation = if (convertToEndlessRadio) null else state.radioContinuation,
                forVideo = state.isVideoMode,
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId
            )
            if (batch.tracks.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    val latestState = _uiState.value
                    if (latestState.queue.isNotEmpty() && latestState.queueIndex == state.queueIndex) {
                        val seedVid = validTrack.videoId ?: validTrack.id
                        val nextIsRadio = latestState.isRadioQueue || convertToEndlessRadio
                        val appended = QueueAutomationPolicy.appendRadioBatch(
                            queue = latestState.queue,
                            currentIndex = latestState.queueIndex,
                            seedId = seedVid,
                            incoming = batch.tracks,
                            nextContinuation = batch.continuation,
                            isRadioQueue = nextIsRadio,
                            shuffleEnabled = latestState.shuffleEnabled,
                            isCrossfadeActive = crossfadeController.isActive
                        )
                        if (appended.appended.isEmpty()) {
                            autoQueueAttemptedForIndex = -1
                            if (playNow) {
                                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                                mediaController?.pause()
                            }
                        } else {
                            val resolvedSeedId = if (convertToEndlessRadio) "RDAMVM$seedVid"
                            else latestState.radioSeedId ?: "RDAMVM$seedVid"
                            _uiState.update {
                                it.copy(
                                    queue = appended.queue,
                                    queueIndex = appended.queueIndex,
                                    isRadioQueue = nextIsRadio,
                                    radioContinuation = appended.nextContinuation,
                                    radioSeedId = resolvedSeedId
                                )
                            }
                            if (playNow || pendingAdvanceAfterExtend) {
                                pendingAdvanceAfterExtend = false
                                playQueue(
                                    appended.queue,
                                    appended.queueIndex + 1,
                                    latestState.isVideoMode,
                                    isRadio = nextIsRadio
                                )
                            }
                        }
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    autoQueueAttemptedForIndex = -1
                    if (playNow) {
                        _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                        mediaController?.pause()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("PlayerController", "AutoQueue error: ${e.message}")
            withContext(Dispatchers.Main) {
                autoQueueAttemptedForIndex = -1
                if (playNow) {
                    _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                    mediaController?.pause()
                }
            }
        } finally {
            isExtendingQueue = false
            pendingAdvanceAfterExtend = false
        }
    }
    return true
}

internal fun PlayerController.resyncQueueFromPlayer(reason: String) {
    dropPreAppended()
    val mc = mediaController ?: return
    Log.w("PlayerController", "Playlist mutation failed ($reason), resyncing queue from player")
    val count = mc.mediaItemCount
    if (count <= 1) {
        val currentId = mc.currentMediaItem?.mediaId ?: return
        _uiState.update { st ->
            val idx = st.queue.indexOfFirst { it.id == currentId }
            if (idx >= 0) st.copy(queueIndex = idx, currentTrack = st.queue[idx]) else st
        }
        return
    }
    val state = _uiState.value
    val synced = (0 until count).mapNotNull { i -> state.queue.find { it.id == mc.getMediaItemAt(i).mediaId } }
    if (synced.isEmpty()) return
    val currentIdx = mc.currentMediaItemIndex.coerceIn(0, synced.lastIndex)
    _uiState.update {
        it.copy(
            queue = synced,
            queueIndex = currentIdx,
            currentTrack = synced.getOrNull(currentIdx) ?: it.currentTrack
        )
    }
}


internal fun PlayerController.syncExternalQueueImpl(tracks: List<MediaTrack>, startIndex: Int) {
    if (tracks.isEmpty()) return
    val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
    playGeneration.incrementAndGet()
    playJob?.cancel()
    playJob = null
    pendingRetryJob?.cancel()
    pendingRetryJob = null
    val track = tracks[safeIndex]
    _uiState.update {
        it.copy(
            queue = tracks,
            queueIndex = safeIndex,
            isRadioQueue = false,
            currentTrack = track,
            playerMode = if (track.isVideoItem) PlayerMode.VideoExpanded else PlayerMode.AudioOnly,
            errorMessage = null
        )
    }
    scheduleQueueSave()
}


internal fun PlayerController.persistCurrentQueueSnapshotImpl() {
    val s = _uiState.value
    if (s.queue.isEmpty()) return
    val pos = try {
        mediaController?.currentPosition ?: _playbackTick.value.positionMs
    } catch (_: Exception) { _playbackTick.value.positionMs }
    scope.launch(Dispatchers.IO) {
        runCatching { queuePersistence.save(s.queue, s.queueIndex, pos, s.isPlaying) }
    }
}


internal fun PlayerController.scheduleQueueSave() {
    queueSaveJob?.cancel()
    queueSaveJob = scope.launch(Dispatchers.IO) {
        delay(1500)
        runCatching {
            val s = _uiState.value
            if (s.queue.isEmpty()) {
                queuePersistence.clear()
                return@launch
            }
            val pos = try {
                mediaController?.currentPosition ?: _playbackTick.value.positionMs
            } catch (_: Exception) { _playbackTick.value.positionMs }
            queuePersistence.save(s.queue, s.queueIndex, pos, s.isPlaying)
        }
    }
}


internal fun PlayerController.restoreQueueIfNeeded() {
    if (queueRestored) return
    queueRestored = true
    scope.launch(Dispatchers.IO) {
        runCatching {
            val enabled = playerPreferences.queueRestoreEnabled.first()
            if (!enabled) return@launch
            val persisted = queuePersistence.load() ?: return@launch
            if (_uiState.value.queue.isNotEmpty()) return@launch
            if (persisted.tracks.isEmpty()) return@launch
            val musicOnly = com.example.tsuki.data.local.HomePreferences(context).contentMode.first() == com.example.tsuki.data.local.HomePreferences.CONTENT_MODE_MUSIC_ONLY
            val restoreTracks = if (musicOnly) persisted.tracks.filterNot { it.isVideoItem } else persisted.tracks
            if (restoreTracks.isEmpty()) return@launch
            val currentId = persisted.tracks.getOrNull(persisted.index)?.id
            val startIndex = restoreTracks.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
            val resumePlaying = persisted.wasPlaying &&
                System.currentTimeMillis() - persisted.savedAt < AUTO_RESUME_MS
            withContext(Dispatchers.Main) {
                playQueue(restoreTracks, startIndex, playAsVideo = if (musicOnly) false else null, resumePositionMs = persisted.positionMs, playWhenReady = resumePlaying)
            }
        }
    }
}


internal fun PlayerController.appendExternalTracksImpl(tracks: List<MediaTrack>) {
    if (tracks.isEmpty()) return
    _uiState.update { it.copy(queue = it.queue + tracks) }
    scheduleQueueSave()
}


internal fun PlayerController.moveQueueItemImpl(from: Int, to: Int) {
    dropPreAppended()
    val state = _uiState.value
    if (from !in state.queue.indices || to !in state.queue.indices || from == to) return
    val newQueue = state.queue.toMutableList().apply { add(to, removeAt(from)) }
    val newIndex = when {
        state.queueIndex == from -> to
        state.queueIndex in (minOf(from, to)..maxOf(from, to)) -> if (from < to) state.queueIndex - 1 else state.queueIndex + 1
        else -> state.queueIndex
    }
    _uiState.update { it.copy(queue = newQueue, queueIndex = newIndex.coerceAtLeast(0)) }
    scheduleQueueSave()
    try {
        val mc = mediaController
        if (mc != null && from in 0 until mc.mediaItemCount && to in 0 until mc.mediaItemCount) {
            mc.moveMediaItem(from, to)
        }
    } catch (_: Exception) {}
}


internal fun PlayerController.removeQueueItemImpl(index: Int): MediaTrack? {
    dropPreAppended()
    val state = _uiState.value
    if (index !in state.queue.indices) return null
    val removed = state.queue[index]
    val newQueue = state.queue.toMutableList().apply { removeAt(index) }
    val newIndex = when {
        newQueue.isEmpty() -> 0
        index < state.queueIndex -> state.queueIndex - 1
        index == state.queueIndex -> index.coerceAtMost(newQueue.lastIndex)
        else -> state.queueIndex
    }
    val newTrack = if (index == state.queueIndex) newQueue.getOrNull(newIndex) else null
    _uiState.update { it.copy(queue = newQueue, queueIndex = newIndex, currentTrack = newTrack ?: it.currentTrack) }
    scheduleQueueSave()
    if (newQueue.isEmpty()) {
        progressJob?.cancel()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _playbackTick.value = PlaybackTick()
        _uiState.update { it.copy(isPlaying = false, currentTrack = null, queueIndex = 0) }
    } else if (index == state.queueIndex) {
        newTrack?.let { playQueue(newQueue, newIndex, state.isVideoMode) }
    }
    return removed
}


internal fun PlayerController.restoreQueueItemImpl(index: Int, track: MediaTrack) {
    dropPreAppended()
    val state = _uiState.value
    val safeIndex = index.coerceIn(0, state.queue.size)
    val newQueue = state.queue.toMutableList().apply { add(safeIndex, track) }
    val newQueueIndex = if (safeIndex <= state.queueIndex) state.queueIndex + 1 else state.queueIndex
    _uiState.update { it.copy(queue = newQueue, queueIndex = newQueueIndex) }
    scheduleQueueSave()
}


internal fun PlayerController.deduplicateQueueImpl(): Int {
    val state = _uiState.value
    val result = deduplicateQueuePreservingCurrent(state.queue, state.queueIndex)
    if (result.removedCount == 0) return 0
    dropPreAppended()
    _uiState.update { it.copy(queue = result.queue, queueIndex = result.queueIndex) }
    scheduleQueueSave()
    return result.removedCount
}


internal fun PlayerController.addToQueueImpl(track: MediaTrack) {
    val state = _uiState.value
    val block = state.addToQueueBlock
    if (block != null) {
        val msgRes = when (block) {
            AddToQueueBlock.RADIO -> R.string.queue_blocked_radio
            AddToQueueBlock.ENDLESS_QUEUE -> R.string.queue_blocked_endless
        }
        mainHandlerCompat.post {
            android.widget.Toast.makeText(context, context.getString(msgRes), android.widget.Toast.LENGTH_SHORT).show()
        }
        return
    }
    dropPreAppended()
    if (state.queue.isEmpty()) {
        playQueue(listOf(track), 0, track.isVideoItem)
        return
    }
    val newQueue = state.queue + track
    _uiState.update { it.copy(queue = newQueue) }
    scheduleQueueSave()
}


internal fun PlayerController.playNextTrackImpl(track: MediaTrack) {
    dropPreAppended()
    val state = _uiState.value
    if (state.queue.isEmpty()) {
        playQueue(listOf(track), 0, track.isVideoItem)
        return
    }
    val insertIndex = (state.queueIndex + 1).coerceAtMost(state.queue.size)
    val newQueue = state.queue.toMutableList().apply { add(insertIndex, track) }
    _uiState.update { it.copy(queue = newQueue) }
    scheduleQueueSave()
}


internal fun PlayerController.playMixContents(seedId: String, playAsVideo: Boolean) {
    radioJob?.cancel()
    radioJob = scope.launch(Dispatchers.IO) {
        val startId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
        try {
            val contents = if (seedId.startsWith("RD")) innerTubeClient.fetchMixTracks(seedId)
            else innerTubeClient.fetchYouTubePlaylistVideos(seedId)
            Log.i("PlayerController", "playMixContents id=$seedId fetched=${contents.size}")
            withContext(Dispatchers.Main) {
                val nowId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
                if (nowId != startId) return@withContext
                if (contents.isNotEmpty()) {
                    dropPreAppended()
                    playQueue(contents, 0, playAsVideo)
                } else {
                    _uiState.update { it.copy(isBuffering = false, errorMessage = context.getString(R.string.pc_playback_error)) }
                }
            }
        } catch (_: Exception) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBuffering = false) }
            }
        }
    }
}


internal fun PlayerController.playWithRadioImpl(track: MediaTrack, playAsVideo: Boolean = track.isVideoItem) {
    radioJob?.cancel()
    val seedId = track.videoId ?: track.id
    val currentId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
    val resumeAt = if (currentId == seedId) currentPositionNow().takeIf { it > 2000L } ?: -1L else -1L
    if (!track.isLocal && seedId.length != 11 && (seedId.startsWith("RD") || seedId.startsWith("VL"))) {
        _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
        playMixContents(seedId, playAsVideo)
        return
    }
    playQueue(listOf(track), 0, playAsVideo, resumePositionMs = resumeAt, isRadio = true)
    if (track.isLocal || seedId.length != 11) return
    if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)) return
    radioJob = scope.launch(Dispatchers.IO) {
        try {
            val (cookie, visitorData, dataSyncId) = currentAuthTriple()
            val batch = autoQueueHelper.extendQueueBatch(
                current = track,
                existingQueue = listOf(track),
                continuation = null,
                forVideo = playAsVideo,
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId
            )
            if (batch.tracks.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    val current = _uiState.value
                    val currentId = current.currentTrack?.let { it.videoId ?: it.id }
                    if (currentId == seedId) {
                        val existingIds = setOf(seedId)
                        val uniqueRelated = batch.tracks.filter { (it.videoId ?: it.id) !in existingIds }
                        val headTrack = current.currentTrack ?: track
                        val newQueue = listOf(headTrack) + uniqueRelated
                        dropPreAppended()
                        _uiState.update {
                            it.copy(
                                queue = newQueue,
                                radioContinuation = batch.continuation,
                                radioSeedId = "RDAMVM$seedId"
                            )
                        }
                        prefetchTracks(uniqueRelated)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("PlayerController", "playWithRadio error: ${e.message}")
        }
    }
}


internal fun PlayerController.shuffleQueueImpl() {
    dropPreAppended()
    val state = _uiState.value
    if (state.queue.size < 2) return
    val current = state.currentTrack
    val remaining = state.queue.filter { it.id != current?.id }.shuffled()
    val newQueue = listOfNotNull(current) + remaining
    _uiState.update { it.copy(queue = newQueue, queueIndex = 0) }
}


internal fun PlayerController.clearQueueImpl() {
    TSukiPlaybackService.instance?.endTrackTransition()
    playGeneration.incrementAndGet()
    endedTransitionGuard.reset()
    playJob?.cancel()
    playJob = null
    pendingRetryJob?.cancel()
    pendingRetryJob = null
    deferredTrackMetaJob?.cancel()
    deferredTrackMetaJob = null
    radioJob?.cancel()
    radioJob = null
    nextTrackPrecacheJob?.cancel()
    nextTrackPrecacheJob = null
    lyricsJob?.cancel()
    lyricsJob = null
    waitingForNetworkMediaId = null
    waitingForNetworkPositionMs = -1L
    dropPreAppended()
    _uiState.update {
        it.copy(
            queue = emptyList(),
            queueIndex = 0,
            queueSourceTitle = null,
            queueSeedTitle = null,
            currentTrack = null,
            isPlaying = false,
            isRadioQueue = false,
            radioContinuation = null,
            radioSeedId = null
        )
    }
    try { mediaController?.clearMediaItems(); mediaController?.stop() } catch (e: Exception) { resyncQueueFromPlayer("clearQueue") }
    com.example.tsuki.discord.DiscordPresenceManager.clearAndStop()
    scheduleQueueSave()
}


