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


internal fun PlayerController.buildAudioCacheKey(trackId: String, audioTrack: AudioTrackOption?, audioUrl: String): String {
    val suffix = audioTrack?.trackKey?.takeIf { it.isNotBlank() } ?: audioUrl.hashCode().toString()
    return "${trackId}_audio_$suffix"
}


internal fun PlayerController.refreshQualitiesImpl() {
    val state = _uiState.value
    val track = state.currentTrack ?: return
    val videoId = track.videoId ?: track.id
    if (!track.isLocal && videoId.length == 11) {
        scope.launch {
            val detailed = youtubeExtractor.getStreamUrlsDetailed(videoId)
            if (detailed.availableQualities.isNotEmpty() || detailed.availableAudioTracks.isNotEmpty()) {
                urlCache.put(videoId, detailed)
                _uiState.update {
                    it.copy(
                        availableQualities = detailed.availableQualities.ifEmpty { it.availableQualities },
                        availableAudioTracks = detailed.availableAudioTracks.ifEmpty { it.availableAudioTracks },
                        selectedAudioTrack = it.selectedAudioTrack ?: detailed.selectedAudioTrack,
                        selectedQuality = it.selectedQuality
                    )
                }
            }
        }
    }
}


internal fun PlayerController.setQualityImpl(label: String) {
    val state = _uiState.value
    val track = state.currentTrack ?: return
    val videoId = track.videoId ?: track.id
    val currentGen = playGeneration.incrementAndGet()
    pendingRetryJob?.cancel()
    pendingRetryJob = null
    val pos = mediaController?.currentPosition ?: 0L
    preferredVideoQuality = label
    scope.launch { playerPreferences.setDefaultVideoQuality(label) }
    _uiState.update { it.copy(selectedQuality = label, isBuffering = true) }

    scope.launch {
        try {
            if (currentGen != playGeneration.get()) return@launch
            var detailed = getFreshCachedStream(videoId)
            if (detailed == null || detailed.availableQualities.isEmpty()) {
                detailed = youtubeExtractor.getStreamUrlsDetailed(videoId)
                if (detailed.audioUrl != null || detailed.videoUrl != null) {
                    putCachedStream(videoId, detailed)
                }
            }
            if (currentGen != playGeneration.get()) return@launch

            var option = VideoStreamSelector.selectQualityOption(
                qualities = detailed.availableQualities,
                preferredLabel = label,
                isDataSaver = isDataSaverEnabled,
                isMetered = meteredNetworkMonitor.isMetered.value
            )
            val preservedAudio = activeAudioTrackOption?.takeIf { cur ->
                detailed.availableAudioTracks.any { it.url == cur.url }
            } ?: detailed.availableAudioTracks.find {
                it.label.equals(state.selectedAudioTrack, ignoreCase = true)
            }
            if (preservedAudio != null && !preservedAudio.isOriginal && option != null && !option.isVideoOnly) {
                option = detailed.availableQualities
                    .filter { it.isVideoOnly }
                    .minByOrNull { kotlin.math.abs(it.height - option.height) }
                    ?: option
            }

            activeQualityOption = option
            if (preservedAudio != null) activeAudioTrackOption = preservedAudio

            val targetUrl = option?.url ?: detailed.videoUrl ?: detailed.audioUrl ?: return@launch
            val stateQualityLabel = if (label.equals("Auto", ignoreCase = true)) "Auto" else (option?.label ?: label)
            val concreteResLabel = option?.label ?: label
            val isVideoOnly = option?.isVideoOnly ?: true
            val audioUrl = if (dataSaverActive && (preservedAudio == null || preservedAudio.isOriginal)) {
                detailed.resolveAudioChoiceForPolicy()?.url ?: preservedAudio?.url ?: detailed.audioUrl
            } else {
                preservedAudio?.url ?: detailed.audioUrl
            }
            val extras = Bundle().apply {
                putBoolean("is_video_stream", true)
                if (isVideoOnly && !audioUrl.isNullOrEmpty()) {
                    putString("audio_stream_url", audioUrl)
                    putString("audio_cache_key", buildAudioCacheKey(track.id, preservedAudio, audioUrl))
                }
            }

            val cacheKey = "${track.id}_${concreteResLabel}" + if (extras.containsKey("audio_stream_url")) "_vo" else ""

            val streamArtwork = if (dataSaverActive) {
                com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
            } else track.artworkUrl
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(streamArtwork?.let { Uri.parse(it) })
                .setExtras(extras)
                .build()
            val item = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(targetUrl)
                .setCustomCacheKey(cacheKey)
                .setMediaMetadata(metadata)
                .build()

            withContext(Dispatchers.Main) {
                if (currentGen != playGeneration.get()) return@withContext
                mediaController?.run {
                    setMediaItem(item, pos)
                    prepare()
                    play()
                }
                _playbackTick.update { it.copy(positionMs = pos) }
            }
            if (currentGen != playGeneration.get()) return@launch
            _uiState.update {
                it.copy(
                    selectedQuality = stateQualityLabel,
                    videoStreamUrl = targetUrl,
                    availableQualities = detailed.availableQualities,
                    availableAudioTracks = detailed.availableAudioTracks.ifEmpty { it.availableAudioTracks },
                    isBuffering = mediaController?.playbackState != Player.STATE_READY,
                    currentTrack = track.copy(
                        streamUrl = targetUrl,
                        videoStreamUrl = targetUrl,
                        audioStreamUrl = audioUrl ?: track.audioStreamUrl
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("PlayerController", "Error setting video quality: ${e.message}", e)
            _uiState.update { it.copy(isBuffering = false) }
        }
    }
}


internal fun PlayerController.setAudioTrackImpl(option: AudioTrackOption) {
    val state = _uiState.value
    val track = state.currentTrack ?: return
    val videoId = track.videoId ?: track.id
    val currentGen = playGeneration.incrementAndGet()
    val isVideo = state.isVideoMode
    val pos = mediaController?.currentPosition ?: 0L
    activeAudioTrackOption = option
    _uiState.update { it.copy(selectedAudioTrack = option.label, isBuffering = true) }

    scope.launch {
        try {
            if (currentGen != playGeneration.get()) return@launch
            var videoUrl = state.videoStreamUrl ?: track.videoStreamUrl
            if (isVideo && !option.isOriginal) {
                val currentOpt = activeQualityOption
                if (currentOpt != null && !currentOpt.isVideoOnly) {
                    val cached = urlCache.get(videoId)
                    val voMatch = cached?.availableQualities
                        ?.filter { it.isVideoOnly }
                        ?.minByOrNull { kotlin.math.abs(it.height - currentOpt.height) }
                    if (voMatch != null) {
                        activeQualityOption = voMatch
                        videoUrl = voMatch.url
                    }
                }
            }
            val streamUrlToPlay = if (isVideo && videoUrl != null) videoUrl else option.url
            val audioCacheKey = buildAudioCacheKey(track.id, option, option.url)

            val extras = Bundle().apply {
                if (isVideo) putBoolean("is_video_stream", true)
                if (isVideo && videoUrl != null) {
                    putString("audio_stream_url", option.url)
                    putString("audio_cache_key", audioCacheKey)
                }
            }

            val streamArtwork = if (dataSaverActive) {
                com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
            } else track.artworkUrl
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(streamArtwork?.let { Uri.parse(it) })
                .setExtras(extras)
                .build()

            val concreteQuality = activeQualityOption?.label ?: state.selectedQuality
            val item = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(streamUrlToPlay)
                .setCustomCacheKey(
                    if (isVideo && videoUrl != null) "${track.id}_${concreteQuality}_vo"
                    else audioCacheKey
                )
                .setMediaMetadata(metadata)
                .build()

            withContext(Dispatchers.Main) {
                if (currentGen != playGeneration.get()) return@withContext
                mediaController?.run {
                    setMediaItem(item, pos)
                    prepare()
                    play()
                }
                _playbackTick.update { it.copy(positionMs = pos) }
            }

            if (currentGen != playGeneration.get()) return@launch
            _uiState.update {
                it.copy(
                    selectedAudioTrack = option.label,
                    videoStreamUrl = videoUrl ?: it.videoStreamUrl,
                    isBuffering = mediaController?.playbackState != Player.STATE_READY,
                    selectedAudioCodec = null,
                    selectedAudioBitrate = option.bitrate,
                    audioQualityLabel = audioQualityLabelText(option.bitrate, null),
                    currentTrack = track.copy(
                        streamUrl = streamUrlToPlay,
                        videoStreamUrl = videoUrl ?: track.videoStreamUrl,
                        audioStreamUrl = option.url
                    )
                )
            }
            lastAdvertisedAudioBitrate = option.bitrate
        } catch (e: Exception) {
            Log.e("PlayerController", "Error setting audio track: ${e.message}", e)
            _uiState.update { it.copy(isBuffering = false) }
        }
    }
}


internal fun PlayerController.selectAudioStreamImpl(choice: AudioStreamChoice) {
    val state = _uiState.value
    val track = state.currentTrack ?: return
    val effectiveChoice = if (
        dataSaverActive &&
        com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(choice.bitrate) >
            com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
    ) {
        val videoId = track.videoId ?: track.id
        urlCache.get(videoId)?.resolveAudioChoiceForPolicy()
            ?: state.availableAudioStreams
                .filter {
                    com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(it.bitrate) <=
                        com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
                }
                .minByOrNull {
                    kotlin.math.abs(
                        com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(it.bitrate) -
                            com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
                    )
                }
            ?: return
    } else {
        choice
    }
    val currentGen = playGeneration.incrementAndGet()
    val isVideo = state.isVideoMode
    val pos = mediaController?.currentPosition ?: 0L
    _uiState.update {
        it.copy(
            selectedAudioCodec = effectiveChoice.codec,
            selectedAudioBitrate = effectiveChoice.bitrate,
            isBuffering = true
        )
    }

    scope.launch {
        try {
            if (currentGen != playGeneration.get()) return@launch
            val videoUrl = state.videoStreamUrl ?: track.videoStreamUrl
            val streamUrlToPlay = if (isVideo && videoUrl != null) videoUrl else effectiveChoice.url

            val extras = Bundle().apply {
                if (isVideo) putBoolean("is_video_stream", true)
                if (isVideo && videoUrl != null) {
                    putString("audio_stream_url", effectiveChoice.url)
                    putString("audio_cache_key", "${track.id}_audio_${effectiveChoice.codec}_${effectiveChoice.bitrate}")
                }
            }

            val streamArtwork = if (dataSaverActive) {
                com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
            } else track.artworkUrl
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(streamArtwork?.let { Uri.parse(it) })
                .setExtras(extras)
                .build()

            val item = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(streamUrlToPlay)
                .setCustomCacheKey("${track.id}_audio_${effectiveChoice.codec}_${effectiveChoice.bitrate}")
                .setMediaMetadata(metadata)
                .build()

            withContext(Dispatchers.Main) {
                if (currentGen != playGeneration.get()) return@withContext
                mediaController?.run {
                    setMediaItem(item, pos)
                    prepare()
                    play()
                }
                _playbackTick.update { it.copy(positionMs = pos) }
            }

            if (currentGen != playGeneration.get()) return@launch
            _uiState.update {
                it.copy(
                    selectedAudioCodec = effectiveChoice.codec,
                    selectedAudioBitrate = effectiveChoice.bitrate,
                    isBuffering = mediaController?.playbackState != Player.STATE_READY,
                    audioQualityLabel = audioQualityLabelText(effectiveChoice.bitrate, effectiveChoice.codec),
                    currentTrack = track.copy(streamUrl = streamUrlToPlay, audioStreamUrl = effectiveChoice.url)
                )
            }
            lastAdvertisedAudioBitrate = effectiveChoice.bitrate
        } catch (e: Exception) {
            Log.e("PlayerController", "Error setting audio stream: ${e.message}", e)
            _uiState.update { it.copy(isBuffering = false) }
        }
    }
}


internal fun PlayerController.audioQualityLabelText(bitrate: Int, codec: String?): String? {
    val codecPart = codec?.takeIf { it.isNotBlank() } ?: ""
    return when {
        bitrate > 0 -> {
            val kbpsValue = if (bitrate >= 1000) bitrate / 1000 else bitrate
            listOf(codecPart, "$kbpsValue kbps").filter { it.isNotBlank() }.joinToString(" ")
        }
        codecPart.isNotBlank() -> codecPart
        else -> null
    }
}


internal fun PlayerController.setPlayerModeImpl(mode: PlayerMode) {        val currentState = _uiState.value
    val track = currentState.currentTrack ?: return
    val wasVideo = currentState.isVideoMode
    val isNowVideo = mode is PlayerMode.VideoExpanded

    if (wasVideo == isNowVideo) return

    _uiState.update { it.copy(playerMode = mode) }

    if (!wasVideo && isNowVideo) {
        crossfadeController.abortHard("switching to video")
        crossfadeController.releaseSecondaryIfNotHandingOff()
        val expectedGen = playGeneration.get()
        scope.launch {
            val videoId = track.videoId ?: track.id
            val cached = if (!track.isLocal && videoId.length == 11) {
                getFreshCachedStream(videoId) ?: youtubeExtractor.getStreamUrlsDetailed(videoId).also {
                    if (it.videoUrl != null || it.audioUrl != null) putCachedStream(videoId, it)
                }
            } else null
            if (expectedGen != playGeneration.get()) return@launch

            val currentPref = preferredVideoQuality.ifBlank { _uiState.value.selectedQuality ?: "Auto" }
            val option = cached?.let {
                VideoStreamSelector.selectQualityOption(
                    qualities = it.availableQualities,
                    preferredLabel = currentPref,
                    isDataSaver = com.example.tsuki.network.AudioQualityPolicy.dataSaverActive,
                    isMetered = meteredNetworkMonitor.isMetered.value
                )
            }
            val vUrl = option?.url ?: track.videoStreamUrl ?: cached?.videoUrl
            val aUrl = if (dataSaverActive) {
                cached?.resolveAudioChoiceForPolicy()?.url ?: track.audioStreamUrl ?: cached?.audioUrl
            } else {
                track.audioStreamUrl ?: cached?.audioUrl
            }
            val isVideoOnly = option?.isVideoOnly ?: true

            if (vUrl != null) {
                val newTrack = track.copy(videoStreamUrl = vUrl, audioStreamUrl = aUrl)
                _uiState.update { it.copy(currentTrack = newTrack, videoStreamUrl = vUrl) }
                withContext(Dispatchers.Main) {
                    playTrackUrl(newTrack, vUrl, isVideo = true, audioUrl = aUrl, isVideoOnly = isVideoOnly)
                }
            }
        }
    } else if (wasVideo && !isNowVideo) {
        crossfadeController.abortHard("switching to audio")
        crossfadeController.releaseSecondaryIfNotHandingOff()
        val aUrl = track.audioStreamUrl
        if (aUrl != null) {
            val newTrack = track.copy(isVideoItem = false)
            _uiState.update { it.copy(currentTrack = newTrack) }
            playTrackUrl(newTrack, aUrl, isVideo = false)
        }
    }
}


internal fun PlayerController.playTrackUrl(
    track: MediaTrack,
    url: String,
    isVideo: Boolean = false,
    audioUrl: String? = track.audioStreamUrl,
    isVideoOnly: Boolean = true
) {
    val currentPos = mediaController?.currentPosition ?: 0L
    val extras = Bundle().apply {
        if (isVideo) putBoolean("is_video_stream", true)
        if (isVideo && isVideoOnly && !audioUrl.isNullOrEmpty() && url != audioUrl) {
            putString("audio_stream_url", audioUrl)
            putString("audio_cache_key", com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
        }
    }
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
    val mediaItem = MediaItem.Builder()
        .setMediaId(track.id)
        .setUri(url)
        .setCustomCacheKey(
            if (isVideo) {
                if (extras.containsKey("audio_stream_url")) "${track.id}_video_vo" else "${track.id}_video"
            } else com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id)
        )
        .setMediaMetadata(metadata)
        .build()
    if (isVideo) {
        TSukiPlaybackService.instance?.setAudioOffloadImmediate(false)
    }
    mediaController?.run {
        volume = 1f
        setMediaItem(mediaItem, currentPos)
        prepare()
        play()
    }
}


internal fun PlayerController.reloadCurrentForQuality() {
    val s = _uiState.value
    val track = s.currentTrack ?: return
    if (track.isLocal) return
    val vid = track.videoId ?: track.id
    if (vid.length != 11 || s.queue.isEmpty()) return
    Log.i("PlayerController", "quality reload vid=$vid effective=${com.example.tsuki.network.AudioQualityPolicy.effectiveQuality}")
    val pos = mediaController?.currentPosition?.takeIf { it > 2000L } ?: 0L
    playQueue(s.queue, s.queueIndex, s.isVideoMode, isRetry = true, resumePositionMs = pos, silentSwap = true, playWhenReady = s.isPlaying)
}


