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
import androidx.media3.common.util.StuckPlayerException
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.lyrics.LyricsHelper
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap


internal fun PlayerController.createPlayerListener(): Player.Listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                statsLastPlayingElapsedMs = android.os.SystemClock.elapsedRealtime()
                startProgressTracker()
            } else {
                captureLivePlayingDelta()
                statsLastPlayingElapsedMs = 0L
                flushListenTime()
                if (!crossfadeController.handingOff) {
                    progressJob?.cancel()
                    progressJob = null
                    val qs = _uiState.value
                    if (qs.queue.isNotEmpty()) {
                        val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
                        scope.launch(Dispatchers.IO) {
                            runCatching { queuePersistence.save(qs.queue, qs.queueIndex, pos, false) }
                        }
                    }
                }
            }
            if (!isPlaying && crossfadeController.isActive && mediaController?.playbackState != Player.STATE_ENDED) {
                crossfadeController.onPrimaryPaused()
            }
            if (isPlaying && pendingPauseAfterRemoteStart) {
                pendingPauseAfterRemoteStart = false
                mediaController?.pause()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val isBuffering = playbackState == Player.STATE_BUFFERING
            val duration = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
            _uiState.update {
                it.copy(
                    isBuffering = isBuffering,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage
                )
            }
            if (duration > 0L && _playbackTick.value.durationMs != duration) {
                _playbackTick.update { it.copy(durationMs = duration) }
            }
            if (duration > 0L && statsDurationMs <= 0L) {
                statsDurationMs = duration
            }
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                endedTransitionGuard.reset()
            }
            if (playbackState == Player.STATE_READY) {
                consecutiveErrorSkips = 0
                mediaController?.currentMediaItem?.mediaId?.let { id ->
                    val lastErr = lastErrorAtMap[id] ?: 0L
                    if (System.currentTimeMillis() - lastErr > RECOVERY_GRACE_MS) {
                        retryCountMap.remove(id)
                        recentlyFailed.remove(id)
                        networkBlockedIds.remove(id)
                        lastErrorAtMap.remove(id)
                    }
                }
            }
            if (playbackState == Player.STATE_ENDED) {
                val knownDur = liveDurationMs(mediaController).takeIf { it > 0L }
                    ?: _playbackTick.value.durationMs.takeIf { it > 0L }
                    ?: _uiState.value.currentTrack?.durationMs ?: 0L
                val recoveryPos = computePrematureSeekEndRecoveryMs(
                    msSinceUserSeek = android.os.SystemClock.uptimeMillis() - lastSeekAtMs,
                    alreadyRecovered = seekEndRecoveryAttempted,
                    knownDurationMs = knownDur,
                    pendingSeekMs = pendingSeekPosition
                )
                if (recoveryPos != null && !crossfadeController.isActive && !crossfadeController.handingOff) {
                    seekEndRecoveryAttempted = true
                    pendingSeekPosition = recoveryPos
                    mediaController?.seekTo(recoveryPos)
                    mediaController?.play()
                    _playbackTick.value = PlaybackTick(positionMs = recoveryPos, durationMs = knownDur)
                    return
                }
                val repeat = _uiState.value.repeatMode
                if (sleepAtSongEnd) {
                    sleepAtSongEnd = false
                    mediaController?.pause()
                    _sleepTimerState.value = PlayerController.SleepTimerInfo(null, false)
                    _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
                } else if (repeat == Player.REPEAT_MODE_ONE) {
                    mediaController?.seekTo(0)
                    mediaController?.play()
                } else {
                    val endedId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                    if (!crossfadeController.isActive && !crossfadeController.handingOff) {
                        if (endedTransitionGuard.tryClaim(playGeneration.get(), endedId)) {
                            playNext()
                        }
                    } else if (crossfadeController.isActive && !crossfadeController.handingOff && !crossfadeController.fadeLoopStarted) {
                        val claimed = endedTransitionGuard.tryClaim(playGeneration.get(), endedId)
                        crossfadeController.abortHard(
                            reason = "primary ended before fade started",
                            notifyPrimaryEnded = BackgroundTransitionPolicy.shouldAbortCrossfadeNotifyEnded(callerHandlesAdvance = claimed)
                        )
                        if (claimed) {
                            playNext()
                        }
                    }
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) return
            val reasonName = when (reason) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "USER_REQUEST"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "AUDIO_FOCUS_LOSS"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "AUDIO_BECOMING_NOISY"
                Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
                Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "END_OF_MEDIA_ITEM"
                Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "SUPPRESSED_TOO_LONG"
                else -> "UNKNOWN_$reason"
            }
            Log.i("PlaybackDiag", "paused reason=$reasonName foreground=${com.example.tsuki.util.AppForegroundState.isInForeground.value} mediaId=${mediaController?.currentMediaItem?.mediaId}")
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            val reasonName = when (playbackSuppressionReason) {
                Player.PLAYBACK_SUPPRESSION_REASON_NONE -> return
                Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> "TRANSIENT_AUDIO_FOCUS_LOSS"
                Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT -> "UNSUITABLE_AUDIO_OUTPUT"
                else -> "UNKNOWN_$playbackSuppressionReason"
            }
            Log.i("PlaybackDiag", "suppressed reason=$reasonName foreground=${com.example.tsuki.util.AppForegroundState.isInForeground.value} mediaId=${mediaController?.currentMediaItem?.mediaId}")
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e("PlayerController", "Playback error: ${error.errorCodeName} code=${error.errorCode}", error)
            val stuck = error.cause as? StuckPlayerException
            if (stuck != null) {
                Log.w("PlaybackDiag", "stuck type=${stuck.stuckType} timeoutMs=${stuck.timeoutMs}")
                if (stuck.stuckType == StuckPlayerException.STUCK_PLAYING_NO_PROGRESS) {
                    TSukiPlaybackService.instance?.disableAudioOffloadForSession()
                }
            }
            when (error.errorCode) {
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED ->
                    TSukiPlaybackService.instance?.disableAudioOffloadForSession()
            }
            val mediaId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
            if (mediaId == null) {
                _uiState.update { it.copy(isBuffering = false, errorMessage = error.message ?: context.getString(R.string.pc_playback_error)) }
                return
            }
            if (lastErrorAtMap.size >= 200) lastErrorAtMap.clear()
            lastErrorAtMap[mediaId] = System.currentTimeMillis()
            if (recentlyFailed.contains(mediaId)) {
                Log.w("PlayerController", "$mediaId en recentlyFailed, skip")
                skipToNextAfterError()
                return
            }
            val currentRetry = retryCountMap.getOrDefault(mediaId, 0)
            if (currentRetry >= MAX_RETRY_PER_SONG) {
                handleFinalFailure(mediaId)
                return
            }
            removeCachedStream(mediaId)
            com.example.tsuki.network.YouTubeExtractor.evictStreamCache(mediaId)
            val code = getHttpResponseCode(error)
            when {
                isNetworkError(error) -> {
                    networkBlockedIds.add(mediaId)
                    _uiState.update { it.copy(errorMessage = context.getString(R.string.pc_offline_retry)) }
                    scheduleRetry(mediaId, currentRetry, 1.5)
                }
                code == 403 -> {
                    val activeUri = mediaController?.currentMediaItem?.localConfiguration?.uri?.toString()
                    YouTubeExtractor.notifyStreamForbidden(activeUri, mediaId)
                    _uiState.update { it.copy(isBuffering = true, errorMessage = "Enlace expirado, refrescando...") }
                    val mult = if (currentRetry == 0) 0.2 else 0.6
                    scheduleRetry(mediaId, currentRetry, mult, clearCache = true)
                }
                code == 416 -> {
                    _uiState.update { it.copy(errorMessage = "Reintentando segmento...") }
                    scheduleRetry(mediaId, currentRetry, 0.8)
                }
                else -> {
                    _uiState.update { it.copy(isBuffering = true, errorMessage = context.getString(R.string.pc_retrying, currentRetry + 1, MAX_RETRY_PER_SONG)) }
                    scheduleRetry(mediaId, currentRetry, 1.0)
                }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            wakeBackgroundProgressPoll()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            val isRecentOwnSeek = (android.os.SystemClock.uptimeMillis() - lastSeekAtMs) < 400L &&
                crossfadeController.startedAtUptimeMs >= lastSeekAtMs
            if ((reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) &&
                crossfadeController.isActive &&
                !crossfadeController.handingOff &&
                !isRecentOwnSeek
            ) {
                crossfadeController.cancel("seek", suppressCurrent = false)
            }
            _playbackTick.value = _playbackTick.value.copy(positionMs = newPosition.positionMs)
            if (newPosition.positionMs > 2_000L) {
                val activeId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                if (activeId != null) lastKnownPositionForMediaId = activeId to newPosition.positionMs
            }
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                wakeBackgroundProgressPoll()
                val st = _uiState.value
                val curTrack = st.currentTrack
                if (curTrack != null) {
                    val dur = _playbackTick.value.durationMs.takeIf { it > 0L } ?: curTrack.durationMs
                    com.example.tsuki.discord.DiscordPresenceManager.onPlaybackChanged(
                        context = context,
                        track = curTrack,
                        positionMs = newPosition.positionMs.coerceAtLeast(0L),
                        durationMs = dur,
                        isPlaying = st.isPlaying,
                        isBuffering = st.isBuffering,
                        force = true
                    )
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val recentHandoff = isRecentCrossfadeHandoff(
                transitionTrackId = mediaItem?.mediaId,
                handoffTrackId = lastCrossfadeHandoffTrackId,
                handoffAtMs = lastCrossfadeHandoffAtMs,
                nowMs = android.os.SystemClock.elapsedRealtime()
            )
            if (recentHandoff) {
                val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _playbackTick.value.positionMs
                val dur = mediaController?.duration?.coerceAtLeast(0L) ?: _playbackTick.value.durationMs
                _playbackTick.value = PlaybackTick(positionMs = pos, durationMs = dur)
                return
            }
            _playbackTick.value = PlaybackTick()
            seekEndRecoveryAttempted = false
            endedTransitionGuard.reset()
            val currentPos = mediaController?.currentPosition ?: 0L
            if (BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(reason, isRecentCrossfadeHandoff = false, currentPositionMs = currentPos)) {
                mediaController?.seekTo(0L)
            }
            mediaItem?.let { item ->
                val trackId = item.mediaId
                val q = _uiState.value.queue
                val idx = q.indexOfFirst { it.id == trackId || (it.videoId != null && it.videoId == trackId) }.takeIf { it >= 0 } ?: mediaController?.currentMediaItemIndex ?: _uiState.value.queueIndex
                val track = q.getOrNull(idx) ?: q.find { it.id == trackId || (it.videoId != null && it.videoId == trackId) } ?: MediaTrack(
                    id = trackId,
                    title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { trackId },
                    artist = item.mediaMetadata.artist?.toString().orEmpty(),
                    album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
                    artworkUrl = item.mediaMetadata.artworkUri?.toString(),
                    videoId = trackId.takeIf { it.length == 11 }
                )
                if (_uiState.value.shuffleEnabled && shuffleIndices.isNotEmpty()) {
                    val ptr = shuffleIndices.indexOf(idx)
                    if (ptr >= 0) shufflePointer = ptr
                }
                _uiState.update { current ->
                    val updated = current.copy(currentTrack = track, queueIndex = idx.coerceAtLeast(0))
                    if (updated.isRadioQueue && updated.queue.size > 120) {
                        pruneRadioQueue(updated)
                    } else updated
                }
                _playbackTick.value = PlaybackTick()
            seekEndRecoveryAttempted = false
                loadLyricsForTrack(track)
                applyNormalizationForTrack(track)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    val hadPreAppend = preAppendedKey != null
                    preAppendedKey = null
                    preExtendedForIndex = -1
                    if (hadPreAppend && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        runCatching {
                            val c = mediaController
                            if (c != null && c.mediaItemCount == 2) c.removeMediaItem(0)
                        }
                    }
                    autoQueueAttemptedForIndex = -1
                    Log.d("PlayerController", "AUTO/REPEAT transition to ${track.id}, gapless advance")
                    scope.launch(Dispatchers.IO) { historyManager.recordPlayback(track) }
                    onStatsTrackStarted(track)
                    scheduleNextTrackPrecache()
                    val autoVid = track.videoId ?: track.id
                    _uiState.update { it.copy(sponsorSegments = emptyList(), dislikesData = null) }
                    if (!track.isLocal && autoVid.length == 11 &&
                        !com.example.tsuki.network.AudioQualityPolicy.isActive() &&
                        (com.example.tsuki.util.AppForegroundState.isInForeground.value || _uiState.value.isVideoMode)
                    ) {
                        scope.launch {
                            val segs = sponsorBlockClient.getSkipSegments(autoVid)
                            _uiState.update { st ->
                                if ((st.currentTrack?.videoId ?: st.currentTrack?.id) == autoVid) st.copy(sponsorSegments = segs)
                                else st
                            }
                        }
                        if (_uiState.value.isVideoMode) {
                            scope.launch {
                                val ryd = rydClient.getDislikes(autoVid)
                                _uiState.update { st ->
                                    if ((st.currentTrack?.videoId ?: st.currentTrack?.id) == autoVid) st.copy(dislikesData = ryd)
                                    else st
                                }
                            }
                        }
                    }
                }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _uiState.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            var realMime: String? = null
            var realCodecs: String? = null
            var realBitrate = 0
            outer@ for (group in tracks.groups) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    val mime = format.sampleMimeType ?: continue
                    if (mime.startsWith("audio/")) {
                        realMime = mime
                        realCodecs = format.codecs
                        _uiState.update {
                            it.copy(
                                audioDiagnostics = it.audioDiagnostics.copy(
                                    sampleRateHz = format.sampleRate.coerceAtLeast(0),
                                    channelCount = format.channelCount.coerceAtLeast(0),
                                    containerMimeType = format.containerMimeType
                                )
                            )
                        }
                        realBitrate = (if (format.averageBitrate > 0) format.averageBitrate else format.bitrate).takeIf { it > 0 } ?: 0
                        break@outer
                    }
                }
            }
            val codecName = realCodecName(realMime, realCodecs)
            val labelBitrate = if (realBitrate > 0) realBitrate else lastAdvertisedAudioBitrate
            if (codecName != null || labelBitrate > 0) {
                _uiState.update {
                    it.copy(
                        audioQualityLabel = audioQualityLabelText(labelBitrate, codecName),
                        selectedAudioCodec = codecName ?: it.selectedAudioCodec,
                        selectedAudioBitrate = if (labelBitrate > 0) labelBitrate else it.selectedAudioBitrate
                    )
                }
            }
        }
    }


internal fun PlayerController.realCodecName(sampleMimeType: String?, codecs: String?): String? {
    val mime = sampleMimeType?.lowercase().orEmpty()
    val codecId = codecs?.lowercase().orEmpty()
    return when {
        mime.contains("opus") || codecId.contains("opus") -> "Opus"
        mime.contains("flac") || codecId.contains("flac") -> "FLAC"
        mime.contains("vorbis") || codecId.contains("vorbis") -> "Vorbis"
        mime.contains("mp4a") || mime == "audio/mp4" || mime.contains("aac") || codecId.startsWith("mp4a.40") -> "AAC"
        mime.contains("mpeg") || codecId.contains("mp3") -> "MP3"
        mime.contains("wav") -> "WAV"
        else -> null
    }
}


internal fun PlayerController.getHttpResponseCode(error: PlaybackException): Int? {
    var cause: Throwable? = error.cause
    while (cause != null) {
        if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
        cause = cause.cause
    }
    return null
}

internal fun PlayerController.isNetworkError(error: PlaybackException): Boolean =
    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT


internal fun PlayerController.scheduleRetry(mediaId: String, currentRetry: Int, multiplier: Double, clearCache: Boolean = false) {
    if (clearCache) removeCachedStream(mediaId)
    if (retryCountMap.size >= 200) retryCountMap.clear()
    retryCountMap[mediaId] = currentRetry + 1
    val delayMs = (BASE_RETRY_MS.toDouble() * multiplier * (1 shl currentRetry)).toLong().coerceAtMost(MAX_RETRY_DELAY_MS)
    Log.d("PlayerController", "Retry $mediaId ${currentRetry+1}/$MAX_RETRY_PER_SONG in ${delayMs}ms")
    pendingRetryJob?.cancel()
    val expectedGen = playGeneration.get()
    TSukiPlaybackService.instance?.beginTrackTransition(delayMs + 10_000L)
    val livePos = mediaController?.currentPosition?.takeIf { it > 2_000L }
    val tickPos = _playbackTick.value.positionMs.takeIf { it > 2_000L }
    val savedPos = lastKnownPositionForMediaId?.takeIf { it.first == mediaId }?.second?.takeIf { it > 2_000L }
    val resumeAt = livePos ?: tickPos ?: savedPos ?: -1L
    pendingRetryJob = scope.launch {
        delay(delayMs)
        if (expectedGen != playGeneration.get()) return@launch
        val idx = _uiState.value.queueIndex
        val q = _uiState.value.queue
        if (q.isNotEmpty()) playQueue(q, idx, _uiState.value.isVideoMode, isRetry = true, resumePositionMs = resumeAt)
    }
}


internal fun PlayerController.retryCurrentTrackImpl() {
    val state = _uiState.value
    val track = state.currentTrack ?: return
    val mediaId = track.id
    val videoId = track.videoId ?: track.id
    retryCountMap.remove(mediaId)
    retryCountMap.remove(videoId)
    recentlyFailed.remove(mediaId)
    recentlyFailed.remove(videoId)
    networkBlockedIds.remove(mediaId)
    networkBlockedIds.remove(videoId)
    removeCachedStream(videoId)
    YouTubeExtractor.evictStreamCache(videoId)
    val livePos = mediaController?.currentPosition?.takeIf { it > 2_000L }
    val tickPos = _playbackTick.value.positionMs.takeIf { it > 2_000L }
    val savedPos = lastKnownPositionForMediaId?.takeIf { it.first == mediaId || it.first == videoId }?.second?.takeIf { it > 2_000L }
    val resumeAt = livePos ?: tickPos ?: savedPos ?: -1L
    val q = state.queue.ifEmpty { listOf(track) }
    val idx = state.queueIndex.coerceIn(0, q.lastIndex)
    playQueue(q, idx, state.isVideoMode, isRetry = true, resumePositionMs = resumeAt)
}


internal fun PlayerController.handleFinalFailure(mediaId: String) {
    Log.w("PlayerController", "Max retries exhausted for $mediaId")
    retryCountMap.remove(mediaId)
    val wasNetworkError = networkBlockedIds.remove(mediaId)
    val isOnline = connectivityObserver.isCurrentlyOnline()
    val isInFg = com.example.tsuki.util.AppForegroundState.isInForeground.value
    val shouldAutoSkip = BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
        isVideoMode = _uiState.value.isVideoMode,
        isInForeground = isInFg,
        isNetworkError = wasNetworkError,
        isOnline = isOnline
    )
    if (!shouldAutoSkip) {
        if (wasNetworkError || !isOnline) {
            val livePos = mediaController?.currentPosition?.takeIf { it > 2_000L }
            val tickPos = _playbackTick.value.positionMs.takeIf { it > 2_000L }
            val savedPos = lastKnownPositionForMediaId?.takeIf { it.first == mediaId }?.second?.takeIf { it > 2_000L }
            val pos = livePos ?: tickPos ?: savedPos ?: -1L
            waitingForNetworkMediaId = mediaId
            waitingForNetworkPositionMs = pos
        }
        TSukiPlaybackService.instance?.endTrackTransition()
        try { mediaController?.pause() } catch (_: Exception) {}
        _uiState.update {
            it.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = if (wasNetworkError || !isOnline) {
                    context.getString(R.string.pc_offline_retry)
                } else {
                    "Error de reproducción. Toca Reintentar."
                }
            )
        }
        return
    }
    if (recentlyFailed.size >= 50) recentlyFailed.remove(recentlyFailed.first())
    recentlyFailed.add(mediaId)
    _uiState.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = "No se pudo reproducir. Saltando...") }
    val failedIndex = _uiState.value.queueIndex
    TSukiPlaybackService.instance?.beginTrackTransition()
    scope.launch {
        delay(1500)
        val stillOnFailedTrack = mediaController?.currentMediaItem?.mediaId == mediaId &&
            _uiState.value.queueIndex == failedIndex
        if (!stillOnFailedTrack) return@launch
        skipToNextAfterError()
    }
}


internal fun PlayerController.skipToNextAfterError() {
    val state = _uiState.value
    if (consecutiveErrorSkips >= MAX_CONSECUTIVE_NETWORK_SKIPS) {
        waitingForNetworkMediaId = state.currentTrack?.id
        waitingForNetworkPositionMs = -1L
        TSukiPlaybackService.instance?.endTrackTransition()
        runCatching { mediaController?.pause() }
        _uiState.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = context.getString(R.string.pc_offline_retry)) }
        return
    }
    consecutiveErrorSkips++
    if (state.queue.size > 1) {
        if (state.shuffleEnabled) {
            playNext()
            return
        }
        val nextIndex = if (state.queueIndex < state.queue.lastIndex) {
            state.queueIndex + 1
        } else if (state.repeatMode == Player.REPEAT_MODE_ALL) {
            0
        } else {
            -1
        }
        if (nextIndex >= 0) {
            playQueue(state.queue, nextIndex, state.isVideoMode)
            return
        }
    }
    _uiState.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = "Error al reproducir la pista") }
}


internal fun PlayerController.liveDurationMs(controller: MediaController?): Long =
    TSukiPlaybackService.instance?.let { svc ->
        runCatching { svc.player.duration.takeIf { it > 0L } }.getOrNull()
    } ?: controller?.duration?.takeIf { it > 0L } ?: 0L


internal fun PlayerController.startProgressTracker() {
    progressJob?.cancel()
    progressJob = scope.launch {
        var lastLoopAt = System.currentTimeMillis()
        while (isActive) {
            mediaController?.let { controller ->
                val nowMs = System.currentTimeMillis()
                val loopDelta = (nowMs - lastLoopAt).coerceIn(0L, 1000L)
                lastLoopAt = nowMs
                val handingOff = crossfadeController.isActive && crossfadeController.handingOff
                val secondaryPos = if (handingOff) crossfadeController.getSecondaryPosition() else null
                if (controller.isPlaying || handingOff) {
                    val rawPos = if (handingOff && secondaryPos != null) secondaryPos.coerceAtLeast(0L) else controller.currentPosition.coerceAtLeast(0L)
                    val dur = liveDurationMs(controller)
                    val nowUp = android.os.SystemClock.uptimeMillis()
                    val timeSinceSeek = nowUp - lastSeekAtMs
                    val pos = if (handingOff) rawPos else if (pendingSeekPosition >= 0L) {
                        if (kotlin.math.abs(rawPos - pendingSeekPosition) < 3_000L || timeSinceSeek > 1_500L) {
                            pendingSeekPosition = -1L
                            rawPos
                        } else {
                            pendingSeekPosition
                        }
                    } else {
                        rawPos
                    }
                    if (!handingOff) {
                        val segments = _uiState.value.sponsorSegments
                        val match = segments.find { (s, e) -> pos in s until e }
                        if (match != null) {
                            val (segStart, segEnd) = match
                            val segmentValid = segEnd > segStart &&
                                (segEnd - segStart) < (dur.takeIf { it > 0 } ?: Long.MAX_VALUE) * 0.8
                            if (segmentValid && pos >= segStart && pos < segEnd && lastSponsorSeekAtMs + 1200L < System.currentTimeMillis()) {
                                lastSponsorSeekAtMs = System.currentTimeMillis()
                                controller.seekTo(segEnd + 200)
                            }
                        }
                    }
                    _playbackTick.value = PlaybackTick(positionMs = pos, durationMs = dur)
                    if (pos > 2_000L) {
                        val activeId = controller.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                        if (activeId != null) lastKnownPositionForMediaId = activeId to pos
                    }
                    if (controller.isPlaying && !handingOff) {
                        maybePreAppendNext(pos, dur)
                        maybePrebufferNextTrack(pos, dur)
                    }
                    if (!handingOff && timeSinceSeek >= 1_500L) {
                        crossfadeController.maybeStart(crossfadeHost, scope, pos, dur, _uiState.value.isVideoMode)
                    }
                    if (controller.isPlaying || handingOff) {
                        if (statsLastPlayingElapsedMs == 0L) {
                            statsLastPlayingElapsedMs = android.os.SystemClock.elapsedRealtime()
                        }
                        captureLivePlayingDelta()
                    }
                    if (controller.isPlaying && nowMs - lastQueuePersistAt > 60_000L) {
                        lastQueuePersistAt = nowMs
                        val qs = _uiState.value
                        if (qs.queue.isNotEmpty()) {
                            scope.launch(Dispatchers.IO) {
                                runCatching { queuePersistence.save(qs.queue, qs.queueIndex, pos, true) }
                            }
                        }
                    }
                } else {
                    if (statsLastPlayingElapsedMs > 0L) {
                        captureLivePlayingDelta()
                        statsLastPlayingElapsedMs = 0L
                    }
                    flushListenTime()
                    break
                }
            }
            val cur = mediaController
            val crossfading = crossfadeController.isActive || crossfadeController.handingOff
            if (cur?.isPlaying != true && !crossfading) break
            val isForeground = com.example.tsuki.util.AppForegroundState.isInForeground.value
            if (isForeground || crossfading) {
                delay(FOREGROUND_POLL_MS)
                continue
            }
            val curPos = cur?.currentPosition?.coerceAtLeast(0L) ?: 0L
            val curDur = liveDurationMs(cur)
            val sponsorSegments = _uiState.value.sponsorSegments
            val trackId = _uiState.value.currentTrack?.id
            val seekSettleMs = SEEK_SETTLE_MS - (android.os.SystemClock.uptimeMillis() - lastSeekAtMs)
            val sleepMs = if (seekSettleMs > 0L) seekSettleMs else computeBackgroundSleepMs(
                positionMs = curPos,
                durationMs = curDur,
                nextSponsorStartMs = sponsorSegments
                    .filter { (_, end) -> end > curPos }
                    .minOfOrNull { (start, _) -> start.coerceAtLeast(curPos) },
                crossfadeLeadMs = if (crossfadeController.enabled) {
                    crossfadeController.wakeLeadMs(curDur - curPos)
                } else 0L,
                prebufferLeadMs = if (curDur - curPos > PRE_APPEND_LEAD_MS) PRE_APPEND_LEAD_MS else PREBUFFER_LEAD_MS,
                speed = cur?.playbackParameters?.speed ?: 1f
            )
            withTimeoutOrNull(sleepMs) {
                combine(com.example.tsuki.util.AppForegroundState.isInForeground, _uiState) { foreground, state ->
                    foreground || state.sponsorSegments != sponsorSegments || state.currentTrack?.id != trackId
                }.first { it }
            }
        }
    }
}

private const val FOREGROUND_POLL_MS = 500L
private const val SEEK_SETTLE_MS = 1_500L
private const val PRE_APPEND_LEAD_MS = 30_000L
private const val PREBUFFER_LEAD_MS = 15_000L
private const val MIN_BACKGROUND_SLEEP_MS = 500L
private const val MAX_BACKGROUND_SLEEP_MS = 30_000L
private const val UNKNOWN_DURATION_POLL_MS = 1_000L

internal fun computeBackgroundSleepMs(
    positionMs: Long,
    durationMs: Long,
    nextSponsorStartMs: Long?,
    crossfadeLeadMs: Long,
    prebufferLeadMs: Long,
    speed: Float
): Long {
    val milestones = mutableListOf<Long>()
    if (nextSponsorStartMs != null) milestones.add(nextSponsorStartMs.coerceAtLeast(positionMs))
    if (durationMs > 0L) {
        listOf(crossfadeLeadMs, prebufferLeadMs)
            .filter { it > 0L }
            .map { durationMs - it }
            .filterTo(milestones) { it > positionMs }
    }
    val next = milestones.minOrNull()
    val target = next
        ?: if (durationMs > 0L) durationMs else return UNKNOWN_DURATION_POLL_MS
    val realMs = ((target - positionMs) / speed.coerceAtLeast(1f)).toLong()
    val capped = if (next != null) realMs.coerceAtMost(MAX_BACKGROUND_SLEEP_MS) else realMs
    return capped.coerceAtLeast(MIN_BACKGROUND_SLEEP_MS)
}

private fun PlayerController.wakeBackgroundProgressPoll() {
    if (!com.example.tsuki.util.AppForegroundState.isInForeground.value && mediaController?.isPlaying == true) {
        startProgressTracker()
    }
}


