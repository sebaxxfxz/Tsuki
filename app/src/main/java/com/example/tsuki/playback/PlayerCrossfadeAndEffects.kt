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


internal fun PlayerController.createCrossfadeHost(): CrossfadeController.Host = object : CrossfadeController.Host {
    override val mediaController: MediaController?
        get() = this@createCrossfadeHost.mediaController

    override fun crossfadeNextTrack(): MediaTrack? {
        if (sleepAtSongEnd) return null
        val state = _uiState.value
        if (state.queue.isEmpty() || state.queue.size < 2) return null
        val nextIndex = if (state.shuffleEnabled) {
            if (shuffleIndices.isNotEmpty() && shufflePointer in shuffleIndices.indices) {
                val nextPtr = (shufflePointer + 1) % shuffleIndices.size
                shuffleIndices[nextPtr]
            } else {
                val candidateIndices = state.queue.indices.filter { it != state.queueIndex }
                if (candidateIndices.isNotEmpty()) candidateIndices.random() else (state.queueIndex + 1) % state.queue.size
            }
        } else if (state.repeatMode == Player.REPEAT_MODE_ONE) {
            return null
        } else {
            val sequential = state.queueIndex + 1
            if (state.repeatMode == Player.REPEAT_MODE_OFF && sequential >= state.queue.size) return null
            sequential % state.queue.size
        }
        val next = state.queue.getOrNull(nextIndex) ?: return null
        if (crossfadeController.gapless) {
            val current = state.queue.getOrNull(state.queueIndex)
            if (current != null && current.album.isNotBlank() && current.album == next.album) return null
        }
        return next
    }

    override suspend fun resolveAudioUrl(track: MediaTrack): String? {
        if (track.isLocal) {
            val raw = track.streamUrl ?: return null
            return when {
                raw.startsWith("content://") || raw.startsWith("file://") || raw.startsWith("http") -> raw
                else -> try { android.net.Uri.fromFile(java.io.File(raw)).toString() } catch (_: Exception) { raw }
            }
        }
        downloadedAudioUrl(track)?.let { return it }
        val videoId = track.videoId ?: track.id
        if (videoId.length != 11) return null
        val cached = getFreshCachedStream(videoId)
        val detailed = cached ?: youtubeExtractor.getStreamUrlsDetailed(videoId)?.also {
            if (it.audioUrl != null || it.videoUrl != null) putCachedStream(videoId, it)
        } ?: return null
        return detailed.resolveAudioChoiceForPolicy()?.url ?: detailed.audioUrl ?: detailed.videoUrl
    }

    override fun downloadedAudioUrl(track: MediaTrack): String? {
        val videoId = track.videoId ?: track.id
        if (videoId.isBlank() || !downloadEngine.isDownloaded(videoId)) return null
        val offline = downloadEngine.offlineTracks.value.find { (it.videoId ?: it.id) == videoId }
            ?: downloadEngine.getDownloadedTracks().find { (it.videoId ?: it.id) == videoId }
        return offline?.streamUrl
    }

    private fun upcomingIndexOf(track: MediaTrack): Int? {
        val state = _uiState.value
        val expected = if (state.shuffleEnabled && shufflePointer in shuffleIndices.indices) {
            shuffleIndices[(shufflePointer + 1) % shuffleIndices.size]
        } else {
            (state.queueIndex + 1) % state.queue.size.coerceAtLeast(1)
        }
        return upcomingQueueIndex(state.queue.map { it.id }, track.id, expected)
    }

    override fun crossfadeCurrentTrack(): MediaTrack? = _uiState.value.currentTrack

    override fun onCrossfadeStarting() {
        dropPreAppended()
    }

    override fun onCrossfadeHandoff(secondary: ExoPlayer, track: MediaTrack): Boolean {
        val service = TSukiPlaybackService.instance ?: return false
        lastCrossfadeHandoffTrackId = track.id
        lastCrossfadeHandoffAtMs = android.os.SystemClock.elapsedRealtime()
        preAppendedKey = null
        preAppendJob?.cancel()
        preAppendJob = null
        preExtendedForIndex = -1
        autoQueueAttemptedForIndex = -1
        service.swapPlayer(secondary)
        val idx = upcomingIndexOf(track) ?: _uiState.value.queueIndex
        if (_uiState.value.shuffleEnabled && shuffleIndices.isNotEmpty()) {
            val ptr = shuffleIndices.indexOf(idx)
            if (ptr >= 0) shufflePointer = ptr
        }
        _playbackTick.value = PlaybackTick(
            positionMs = secondary.currentPosition.coerceAtLeast(0L),
            durationMs = secondary.duration.coerceAtLeast(0L)
        )
        _uiState.update {
            it.copy(
                currentTrack = track,
                queueIndex = idx.coerceAtLeast(0),
                isPlaying = true,
                sponsorSegments = emptyList(),
                dislikesData = null
            )
        }
        loadLyricsForTrack(track)
        scope.launch(Dispatchers.IO) { historyManager.recordPlayback(track) }
        onStatsTrackStarted(track)
        scheduleNextTrackPrecache()
        scheduleDeferredRadioTrimIfNeeded()
        applyNormalizationForTrack(track)
        val handoffVid = track.videoId ?: track.id
        if (!track.isLocal && handoffVid.length == 11 &&
            !com.example.tsuki.network.AudioQualityPolicy.isActive() &&
            (com.example.tsuki.util.AppForegroundState.isInForeground.value || _uiState.value.isVideoMode)
        ) {
            scope.launch {
                val segs = sponsorBlockClient.getSkipSegments(handoffVid)
                if (_uiState.value.currentTrack?.id == track.id) {
                    _uiState.update { it.copy(sponsorSegments = segs) }
                }
            }
        }
        return true
    }

    override fun loadNextOnPrimarySilently(track: MediaTrack, startPositionMs: Long) {
        val state = _uiState.value
        val nextIndex = upcomingIndexOf(track) ?: return
        playQueue(
            tracks = state.queue,
            startIndex = nextIndex,
            playAsVideo = false,
            startMuted = true,
            resumePositionMs = startPositionMs,
            silentSwap = true
        )
    }

    override fun onCrossfadeAborted(primaryEnded: Boolean) {
        scheduleDeferredRadioTrimIfNeeded()
        if (primaryEnded) {
            mainHandlerCompat.post {
                if (!crossfadeController.isActive &&
                    !crossfadeController.handingOff &&
                    mediaController?.playbackState == Player.STATE_ENDED
                ) {
                    val endedId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                    if (endedTransitionGuard.tryClaim(playGeneration.get(), endedId)) {
                        playNext()
                    }
                }
            }
        }
    }
}


internal fun PlayerController.applyNormalizationForTrack(track: MediaTrack?) {
    if (track == null || _uiState.value.loudnessNormalizerLevel <= 0) {
        NormalizationAudioGain.gain = 1f
        return
    }
    val videoId = track.videoId ?: track.id
    if (videoId.isBlank() || track.isLocal) {
        NormalizationAudioGain.gain = 1f
        return
    }
    val cachedDb = innerTubeClient.getCachedLoudnessDb(videoId)
    if (cachedDb != null) {
        NormalizationAudioGain.gain = NormalizationAudioGain.calculateFactor(cachedDb)
    } else if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
        NormalizationAudioGain.gain = 1f
    } else {
        scope.launch(Dispatchers.IO) {
            val cfg = innerTubeClient.fetchPlayerAudioConfig(videoId)
            val factor = NormalizationAudioGain.calculateFactor(cfg?.loudnessDb)
            withContext(Dispatchers.Main) {
                if (_uiState.value.currentTrack?.id == track.id && _uiState.value.loudnessNormalizerLevel > 0) {
                    NormalizationAudioGain.gain = factor
                }
            }
        }
    }
}


internal fun PlayerController.maybePrebufferNextTrack(posMs: Long, durMs: Long) {
    if (dataSaverActive) return
    if (preAppendedKey != null) return
    if (durMs <= 0L) return
    val remaining = durMs - posMs
    if (remaining !in 1..15_000L) return
    val state = _uiState.value
    if (state.isVideoMode) return
    val targetIndex = computeAdvanceIndex(state) ?: return
    val next = state.queue.getOrNull(targetIndex) ?: return
    if (next.isLocal) return
    val nextVid = next.videoId ?: next.id
    if (nextVid.length != 11) return
    if (lastPrebufferedId == nextVid) return
    lastPrebufferedId = nextVid
    val pref = state.selectedQuality ?: "Auto"
    scope.launch(Dispatchers.IO) {
        runCatching { NextTrackPrecacher.precache(context, next, youtubeExtractor, pref) }
    }
}


internal fun PlayerController.captureLivePlayingDelta() {
    val last = statsLastPlayingElapsedMs
    if (last <= 0L) return
    val now = android.os.SystemClock.elapsedRealtime()
    statsLastPlayingElapsedMs = now
    val delta = (now - last).coerceIn(0L, 300_000L)
    if (delta > 0L) {
        accumulateListenTime(delta)
    }
}


internal fun PlayerController.updateStatsMetadata(track: MediaTrack) {
    val vid = track.videoId ?: track.id
    if (statsVideoId != vid) return
    if (track.title.isNotBlank()) statsTitle = track.title
    val cleanArtist = com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(track.artist, track.album)
        .ifBlank { track.artist }
    if (cleanArtist.isNotBlank()) statsArtist = cleanArtist
    if (track.album.isNotBlank()) statsAlbum = track.album.trim()
    if (!track.artworkUrl.isNullOrBlank()) statsArtworkUrl = track.artworkUrl
    val resolvedDur = track.durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
    if (resolvedDur > 0L) statsDurationMs = resolvedDur
}


internal fun PlayerController.onStatsTrackStartedImpl(track: MediaTrack) {
    captureLivePlayingDelta()
    flushListenTime()
    val vid = track.videoId ?: track.id
    statsVideoId = vid
    statsTitle = track.title
    statsArtist = com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(track.artist, track.album)
        .ifBlank { track.artist }
    statsAlbum = track.album.trim()
    statsArtworkUrl = track.artworkUrl
    statsAccumulatedMs = 0L
    statsTotalListenedMs = 0L
    statsDurationMs = track.durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
    statsSessionId = "${vid}_${System.currentTimeMillis()}"
    statsLastPlayingElapsedMs = if (mediaController?.isPlaying == true) android.os.SystemClock.elapsedRealtime() else 0L
    playRecordedForTrack = false
    skipRecordedForTrack = false
}


internal fun PlayerController.accumulateListenTime(deltaMs: Long) {
    if (statsVideoId == null) {
        val track = _uiState.value.currentTrack
        if (track != null) {
            val vid = track.videoId ?: track.id
            statsVideoId = vid
            statsTitle = track.title
            statsArtist = com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(track.artist, track.album)
                .ifBlank { track.artist }
            statsAlbum = track.album.trim()
            statsArtworkUrl = track.artworkUrl
            statsDurationMs = track.durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
            statsSessionId = "${vid}_${System.currentTimeMillis()}"
        } else {
            return
        }
    }
    statsAccumulatedMs += deltaMs
    statsTotalListenedMs += deltaMs
    if (statsAccumulatedMs >= 60_000L) {
        val vid = statsVideoId ?: return
        val title = statsTitle ?: return
        val artist = statsArtist ?: "Desconocido"
        val album = statsAlbum
        val artwork = statsArtworkUrl
        val listened = statsAccumulatedMs
        val session = statsSessionId
        statsAccumulatedMs = 0L
        scope.launch(Dispatchers.IO) {
            historyManager.recordPlayEvent(vid, title, artist, artwork, listened, sessionId = session, album = album)
        }
    }
}


internal fun PlayerController.flushListenTimeImpl() {
    val accumulated = statsAccumulatedMs
    val vid = statsVideoId ?: return
    val title = statsTitle ?: return
    val artist = statsArtist ?: "Desconocido"
    val duration = statsDurationMs
    val totalListened = statsTotalListenedMs
    val session = statsSessionId
    val wasManualAdvance = manualAdvance
    manualAdvance = false
    val repository = musicTasteRepository
    if (wasManualAdvance && !skipRecordedForTrack && MusicTasteEngine.isSkip(totalListened)) {
        skipRecordedForTrack = true
        scope.launch(Dispatchers.IO) {
            repository.recordSkip(artist, vid)
        }
    }
    if (!playRecordedForTrack && MusicTasteEngine.isQualifiedPlay(totalListened, duration)) {
        playRecordedForTrack = true
        scope.launch(Dispatchers.IO) {
            repository.recordPlayIfQualified(vid, artist, title, totalListened, duration)
        }
    }
    if (accumulated < 1_000L) return
    val artwork = statsArtworkUrl
    val album = statsAlbum
    statsAccumulatedMs = 0L
    scope.launch(Dispatchers.IO) {
        historyManager.recordPlayEvent(vid, title, artist, artwork, accumulated, sessionId = session, album = album)
    }
}


internal fun PlayerController.setSleepTimerEndOfSongImpl() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    sleepAtSongEnd = true
    sleepEndsAtMillis = null
    _sleepTimerState.value = PlayerController.SleepTimerInfo(null, true, null)
    _uiState.update { it.copy(sleepTimerActive = true, sleepTimerRemainingMs = -1L) }
}


internal fun PlayerController.cancelSleepTimerImpl() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    sleepAtSongEnd = false
    sleepEndsAtMillis = null
    SleepTimerAudioGain.gain = 1f
    _sleepTimerState.value = PlayerController.SleepTimerInfo(null, false, null)
    _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
}


internal fun PlayerController.addSleepTimerMinutesImpl(extraMinutes: Int) {
    val currentEnd = sleepEndsAtMillis
    if (currentEnd != null && currentEnd > System.currentTimeMillis()) {
        val newEnd = currentEnd + extraMinutes * 60_000L
        val remainingMs = newEnd - System.currentTimeMillis()
        val remainingMins = (remainingMs / 60_000L).toInt()
        sleepEndsAtMillis = newEnd
        if (remainingMs > 30_000L) {
            SleepTimerAudioGain.gain = 1f
        }
        _sleepTimerState.value = PlayerController.SleepTimerInfo(newEnd, false, remainingMins)
        _uiState.update { it.copy(sleepTimerRemainingMs = remainingMs) }
    } else {
        setSleepTimer(extraMinutes)
    }
}


internal fun PlayerController.setSleepTimerImpl(minutes: Int?) {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    sleepAtSongEnd = false
    if (minutes == null || minutes <= 0) {
        sleepEndsAtMillis = null
        SleepTimerAudioGain.gain = 1f
        _sleepTimerState.value = PlayerController.SleepTimerInfo(null, false, null)
        _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
        return
    }
    val endAt = System.currentTimeMillis() + minutes * 60_000L
    sleepEndsAtMillis = endAt
    _sleepTimerState.value = PlayerController.SleepTimerInfo(endAt, false, minutes)
    _uiState.update { it.copy(sleepTimerActive = true, sleepTimerRemainingMs = minutes * 60_000L) }
    sleepTimerJob = scope.launch {
        while (true) {
            val currentEnd = sleepEndsAtMillis ?: break
            val remaining = currentEnd - System.currentTimeMillis()
            if (remaining <= 0) {
                SleepTimerAudioGain.gain = 0f
                mediaController?.pause()
                SleepTimerAudioGain.gain = 1f
                sleepEndsAtMillis = null
                _sleepTimerState.value = PlayerController.SleepTimerInfo(null, false, null)
                _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
                break
            }
            if (remaining in 1..30_000) {
                val progress = (remaining.toFloat() / 30_000f).coerceIn(0f, 1f)
                val factor = Math.pow(progress.toDouble(), 1.8).toFloat().coerceIn(0.01f, 1f)
                SleepTimerAudioGain.gain = factor
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(1_000)
            } else if (com.example.tsuki.util.AppForegroundState.isInForeground.value) {
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(1_000)
            } else {
                val step = (remaining - 30_000L).coerceIn(1_000L, 15_000L)
                delay(step)
            }
        }
    }
}


internal fun PlayerController.applyPlaybackParameters(
    newSpeed: Float,
    newPitchSemitones: Int
) {
    val pitchFactor = Math.pow(2.0, newPitchSemitones / 12.0).toFloat()
    val params = androidx.media3.common.PlaybackParameters(newSpeed, pitchFactor)
    mediaController?.playbackParameters = params
}


internal fun PlayerController.setPlaybackSpeedImpl(speed: Float) {
    val clamped = speed.coerceIn(0.25f, 3f)
    val currentPitch = _uiState.value.playbackPitchSemitones
    if (!_uiState.value.bitPerfect.isBypassingDsp) {
        applyPlaybackParameters(clamped, currentPitch)
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }
    scope.launch { playerPreferences.setPlaybackSpeed(clamped) }
}


internal fun PlayerController.setPlaybackPitchImpl(semitones: Int) {
    val clamped = semitones.coerceIn(-6, 6)
    val currentSpeed = _uiState.value.playbackSpeed
    if (!_uiState.value.bitPerfect.isBypassingDsp) {
        applyPlaybackParameters(currentSpeed, clamped)
        _uiState.update { it.copy(playbackPitchSemitones = clamped) }
    }
    scope.launch { playerPreferences.setPlaybackPitchSemitones(clamped) }
}


internal fun PlayerController.setAudioPresetImpl(speed: Float, semitones: Int) {
    val clampedSpeed = speed.coerceIn(0.25f, 3f)
    val clampedPitch = semitones.coerceIn(-6, 6)
    if (!_uiState.value.bitPerfect.isBypassingDsp) {
        applyPlaybackParameters(clampedSpeed, clampedPitch)
        _uiState.update { it.copy(playbackSpeed = clampedSpeed, playbackPitchSemitones = clampedPitch) }
    }
    scope.launch {
        playerPreferences.setPlaybackSpeed(clampedSpeed)
        playerPreferences.setPlaybackPitchSemitones(clampedPitch)
    }
}


internal fun PlayerController.loadLyricsForTrackImpl(track: MediaTrack, forceRefresh: Boolean = false, userOpenedLyrics: Boolean = false) {
    lyricsJob?.cancel()
    val isFg = com.example.tsuki.util.AppForegroundState.isInForeground.value
    val isVid = _uiState.value.isVideoMode
    val skipNetworkForSaver = !forceRefresh && !userOpenedLyrics &&
        !com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoLoadLyricsOnPlay(dataSaverActive, false)
    if ((!forceRefresh && !isFg && !isVid) || skipNetworkForSaver) {
        pendingLyricsTrack = track
        lyricsJob = scope.launch(Dispatchers.IO) {
            val videoId = track.videoId ?: track.id
            val cachedRaw = runCatching {
                lyricsDatabase.getLyrics(videoId)
            }.getOrNull() ?: track.streamUrl?.takeIf(com.example.tsuki.lyrics.LocalLyricsReader::isLocalUri)?.let {
                com.example.tsuki.lyrics.LocalLyricsReader.read(context, it)
            }
            if (!cachedRaw.isNullOrBlank()) {
                val parsed = com.example.tsuki.lyrics.LyricsUtils.parseLyrics(cachedRaw)
                if (_uiState.value.currentTrack?.id == track.id) {
                    _uiState.update { it.copy(lyrics = parsed, lyricsRaw = cachedRaw, isLyricsLoading = false) }
                }
                pendingLyricsTrack = null
            } else if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.update { it.copy(lyrics = emptyList(), lyricsRaw = null, isLyricsLoading = false) }
            }
        }
        return
    }
    pendingLyricsTrack = null
    _uiState.update { it.copy(lyrics = emptyList(), isLyricsLoading = true, lyricsRaw = null) }


    val state = _uiState.value
    val currentIndex = state.queue.indexOfFirst { it.id == track.id }
    if (!dataSaverActive && precacheLyricsEnabled && currentIndex >= 0 && currentIndex + 1 < state.queue.size) {
        val upcoming = state.queue.subList(currentIndex + 1, state.queue.size)
        lyricsPreloadManager.preloadNext(
            tracks = upcoming,
            count = 2,
            preferredProvider = preferredLyricsProvider.takeIf { it != com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO }
        )
    }

    lyricsJob = scope.launch(Dispatchers.IO) {
        val durationSec = if (track.durationSeconds > 0) track.durationSeconds else (track.durationMs / 1000).toInt()
        val videoId = track.videoId ?: track.id
        val rawLyrics = lyricsHelper.getLyrics(
            videoId = videoId,
            title = track.title,
            artist = track.artist,
            durationSeconds = durationSec,
            forceRefresh = forceRefresh,
            preferredProvider = preferredLyricsProvider.takeIf { it != com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO },
            localUri = track.streamUrl
        )
        val parsed = com.example.tsuki.lyrics.LyricsUtils.parseLyrics(rawLyrics)
        if (_uiState.value.currentTrack?.id == track.id) {
            _uiState.update {
                it.copy(
                    lyrics = parsed,
                    lyricsRaw = rawLyrics,
                    isLyricsLoading = false
                )
            }
        }
    }
}


internal fun PlayerController.ensureLyricsLoadedForVisibleTabImpl() {
    val state = _uiState.value
    val track = state.currentTrack ?: return
    if (state.lyrics.isEmpty() && !state.isLyricsLoading) {
        loadLyricsForTrack(track, forceRefresh = false, userOpenedLyrics = true)
    }
}


internal fun PlayerController.refreshLyricsImpl() {
    _uiState.value.currentTrack?.let { loadLyricsForTrack(it, forceRefresh = true) }
}



internal fun PlayerController.setPreferredLyricsProviderImpl(name: String) {
    scope.launch {
        playerPreferences.setPreferredLyricsProvider(name)
        _uiState.value.currentTrack?.let { loadLyricsForTrack(it, forceRefresh = true) }
    }
}



