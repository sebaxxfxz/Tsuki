package com.example.tsuki.playback.audio

import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import java.util.concurrent.CopyOnWriteArrayList

@UnstableApi
open class DelegatingForwardingPlayer(
    initialDelegate: Player
) : ForwardingPlayer(initialDelegate) {

    private val delegateHolder = DelegatingTargetHolder(initialDelegate)

    val currentDelegate: Player
        get() = delegateHolder.current

    override fun getWrappedPlayer(): Player = currentDelegate

    private val trackedListeners = CopyOnWriteArrayList<Player.Listener>()

    private val internalListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            trackedListeners.forEach { it.onEvents(this@DelegatingForwardingPlayer, events) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            trackedListeners.forEach { it.onTimelineChanged(timeline, reason) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            trackedListeners.forEach { it.onMediaItemTransition(mediaItem, reason) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            trackedListeners.forEach { it.onTracksChanged(tracks) }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            trackedListeners.forEach { it.onMediaMetadataChanged(mediaMetadata) }
        }

        override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) {
            trackedListeners.forEach { it.onPlaylistMetadataChanged(mediaMetadata) }
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            trackedListeners.forEach { it.onIsLoadingChanged(isLoading) }
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            val merged = this@DelegatingForwardingPlayer.availableCommands
            trackedListeners.forEach { it.onAvailableCommandsChanged(merged) }
        }

        override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) {
            trackedListeners.forEach { it.onTrackSelectionParametersChanged(parameters) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            trackedListeners.forEach { it.onPlaybackStateChanged(playbackState) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            trackedListeners.forEach { it.onPlayWhenReadyChanged(playWhenReady, reason) }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            trackedListeners.forEach { it.onPlaybackSuppressionReasonChanged(playbackSuppressionReason) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            trackedListeners.forEach { it.onIsPlayingChanged(isPlaying) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            trackedListeners.forEach { it.onRepeatModeChanged(repeatMode) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            trackedListeners.forEach { it.onShuffleModeEnabledChanged(shuffleModeEnabled) }
        }

        override fun onPlayerError(error: PlaybackException) {
            trackedListeners.forEach { it.onPlayerError(error) }
        }

        override fun onPlayerErrorChanged(error: PlaybackException?) {
            trackedListeners.forEach { it.onPlayerErrorChanged(error) }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            trackedListeners.forEach { it.onPositionDiscontinuity(oldPosition, newPosition, reason) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            trackedListeners.forEach { it.onPlaybackParametersChanged(playbackParameters) }
        }

        override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) {
            trackedListeners.forEach { it.onSeekBackIncrementChanged(seekBackIncrementMs) }
        }

        override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) {
            trackedListeners.forEach { it.onSeekForwardIncrementChanged(seekForwardIncrementMs) }
        }

        override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) {
            trackedListeners.forEach { it.onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs) }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            trackedListeners.forEach { it.onAudioSessionIdChanged(audioSessionId) }
        }

        override fun onAudioAttributesChanged(audioAttributes: AudioAttributes) {
            trackedListeners.forEach { it.onAudioAttributesChanged(audioAttributes) }
        }

        override fun onVolumeChanged(volume: Float) {
            trackedListeners.forEach { it.onVolumeChanged(volume) }
        }

        override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
            trackedListeners.forEach { it.onSkipSilenceEnabledChanged(skipSilenceEnabled) }
        }

        override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
            trackedListeners.forEach { it.onDeviceInfoChanged(deviceInfo) }
        }

        override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
            trackedListeners.forEach { it.onDeviceVolumeChanged(volume, muted) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            trackedListeners.forEach { it.onVideoSizeChanged(videoSize) }
        }

        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            trackedListeners.forEach { it.onSurfaceSizeChanged(width, height) }
        }

        override fun onRenderedFirstFrame() {
            trackedListeners.forEach { it.onRenderedFirstFrame() }
        }

        override fun onCues(cueGroup: CueGroup) {
            trackedListeners.forEach { it.onCues(cueGroup) }
        }

        override fun onMetadata(metadata: androidx.media3.common.Metadata) {
            trackedListeners.forEach { it.onMetadata(metadata) }
        }
    }

    init {
        initialDelegate.addListener(internalListener)
    }

    override fun addListener(listener: Player.Listener) {
        trackedListeners.add(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        trackedListeners.remove(listener)
    }

    fun swapDelegate(newDelegate: Player): Boolean {
        return delegateHolder.swap(
            newTarget = newDelegate,
            onBeforeSwap = { old ->
                old.removeListener(internalListener)
            },
            onAfterSwap = { newPlayer ->
                newPlayer.addListener(internalListener)
            }
        )
    }

    fun notifyMediaItemChanged(
        mediaItem: MediaItem? = null,
        reason: Int = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
        oldPositionInfo: Player.PositionInfo? = null
    ) {
        val item = mediaItem ?: currentDelegate.currentMediaItem ?: MediaItem.EMPTY
        val metadata = currentDelegate.mediaMetadata
        val commands = availableCommands
        val state = playbackState
        val timeline = runCatching { currentDelegate.currentTimeline }.getOrNull()
        val tracks = runCatching { currentDelegate.currentTracks }.getOrNull()
        val params = runCatching { currentDelegate.playbackParameters }.getOrNull()
        val playWhenReady = runCatching { currentDelegate.playWhenReady }.getOrDefault(false)
        val playing = runCatching { currentDelegate.isPlaying }.getOrDefault(false)
        val newPosInfo = runCatching {
            Player.PositionInfo(
                null,
                currentDelegate.currentMediaItemIndex,
                item,
                null,
                currentDelegate.currentPeriodIndex,
                currentDelegate.currentPosition,
                currentDelegate.contentPosition,
                currentDelegate.currentAdGroupIndex,
                currentDelegate.currentAdIndexInAdGroup
            )
        }.getOrNull()
        val events = runCatching {
            Player.Events(
                androidx.media3.common.FlagSet.Builder()
                    .addAll(
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TRACKS_CHANGED,
                        Player.EVENT_MEDIA_METADATA_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY,
                        Player.EVENT_AVAILABLE_COMMANDS_CHANGED,
                        Player.EVENT_PLAYBACK_PARAMETERS_CHANGED
                    )
                    .build()
            )
        }.getOrNull()
        trackedListeners.forEach { listener ->
            runCatching {
                if (timeline != null) {
                    listener.onTimelineChanged(timeline, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
                }
                if (newPosInfo != null) {
                    listener.onPositionDiscontinuity(
                        oldPositionInfo ?: newPosInfo,
                        newPosInfo,
                        Player.DISCONTINUITY_REASON_AUTO_TRANSITION
                    )
                }
                listener.onMediaItemTransition(item, reason)
                if (tracks != null) listener.onTracksChanged(tracks)
                listener.onMediaMetadataChanged(metadata)
                if (params != null) listener.onPlaybackParametersChanged(params)
                listener.onPlaybackStateChanged(state)
                listener.onPlayWhenReadyChanged(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                listener.onIsPlayingChanged(playing)
                listener.onAvailableCommandsChanged(commands)
                if (events != null) listener.onEvents(this@DelegatingForwardingPlayer, events)
            }
        }
    }

    fun notifyDeviceChanged() {
        val info = currentDelegate.deviceInfo
        val volume = currentDelegate.deviceVolume
        val muted = currentDelegate.isDeviceMuted
        val events = Player.Events(
            androidx.media3.common.FlagSet.Builder()
                .addAll(Player.EVENT_DEVICE_INFO_CHANGED, Player.EVENT_DEVICE_VOLUME_CHANGED)
                .build()
        )
        trackedListeners.forEach { listener ->
            listener.onDeviceInfoChanged(info)
            listener.onDeviceVolumeChanged(volume, muted)
            listener.onEvents(this@DelegatingForwardingPlayer, events)
        }
    }

    override fun isCommandAvailable(command: Int): Boolean {
        if (command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_TO_NEXT ||
            command == Player.COMMAND_SEEK_TO_PREVIOUS ||
            command == Player.COMMAND_SET_SHUFFLE_MODE ||
            command == Player.COMMAND_SET_REPEAT_MODE
        ) {
            return true
        }
        return currentDelegate.isCommandAvailable(command)
    }

    override fun getAvailableCommands(): Player.Commands {
        return currentDelegate.availableCommands.buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SET_SHUFFLE_MODE)
            .add(Player.COMMAND_SET_REPEAT_MODE)
            .build()
    }

    override fun getApplicationLooper(): Looper = currentDelegate.applicationLooper
    override fun setMediaItems(mediaItems: MutableList<MediaItem>) = currentDelegate.setMediaItems(mediaItems)
    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) = currentDelegate.setMediaItems(mediaItems, resetPosition)
    override fun setMediaItems(mediaItems: MutableList<MediaItem>, startWindowIndex: Int, startPositionMs: Long) = currentDelegate.setMediaItems(mediaItems, startWindowIndex, startPositionMs)
    override fun setMediaItem(mediaItem: MediaItem) = currentDelegate.setMediaItem(mediaItem)
    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) = currentDelegate.setMediaItem(mediaItem, startPositionMs)
    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) = currentDelegate.setMediaItem(mediaItem, resetPosition)
    override fun addMediaItem(mediaItem: MediaItem) = currentDelegate.addMediaItem(mediaItem)
    override fun addMediaItem(index: Int, mediaItem: MediaItem) = currentDelegate.addMediaItem(index, mediaItem)
    override fun addMediaItems(mediaItems: MutableList<MediaItem>) = currentDelegate.addMediaItems(mediaItems)
    override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) = currentDelegate.addMediaItems(index, mediaItems)
    override fun moveMediaItem(currentIndex: Int, newIndex: Int) = currentDelegate.moveMediaItem(currentIndex, newIndex)
    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) = currentDelegate.moveMediaItems(fromIndex, toIndex, newIndex)
    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) = currentDelegate.replaceMediaItem(index, mediaItem)
    override fun replaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: MutableList<MediaItem>) = currentDelegate.replaceMediaItems(fromIndex, toIndex, mediaItems)
    override fun removeMediaItem(index: Int) = currentDelegate.removeMediaItem(index)
    override fun removeMediaItems(fromIndex: Int, toIndex: Int) = currentDelegate.removeMediaItems(fromIndex, toIndex)
    override fun clearMediaItems() = currentDelegate.clearMediaItems()
    override fun canAdvertiseSession(): Boolean = currentDelegate.canAdvertiseSession()
    override fun prepare() = currentDelegate.prepare()
    override fun getPlaybackState(): Int = currentDelegate.playbackState
    override fun getPlaybackSuppressionReason(): Int = currentDelegate.playbackSuppressionReason
    override fun isPlaying(): Boolean = currentDelegate.isPlaying
    override fun getPlayerError(): PlaybackException? = currentDelegate.playerError
    override fun play() = currentDelegate.play()
    override fun pause() = currentDelegate.pause()
    override fun setPlayWhenReady(playWhenReady: Boolean) = currentDelegate.setPlayWhenReady(playWhenReady)
    override fun getPlayWhenReady(): Boolean = currentDelegate.playWhenReady
    override fun setRepeatMode(repeatMode: Int) = currentDelegate.setRepeatMode(repeatMode)
    override fun getRepeatMode(): Int = currentDelegate.repeatMode
    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) = currentDelegate.setShuffleModeEnabled(shuffleModeEnabled)
    override fun getShuffleModeEnabled(): Boolean = currentDelegate.shuffleModeEnabled
    override fun isLoading(): Boolean = currentDelegate.isLoading
    override fun seekToDefaultPosition() = currentDelegate.seekToDefaultPosition()
    override fun seekToDefaultPosition(mediaItemIndex: Int) = currentDelegate.seekToDefaultPosition(mediaItemIndex)
    override fun seekTo(positionMs: Long) = currentDelegate.seekTo(positionMs)
    override fun seekTo(mediaItemIndex: Int, positionMs: Long) = currentDelegate.seekTo(mediaItemIndex, positionMs)
    override fun getSeekBackIncrement(): Long = currentDelegate.seekBackIncrement
    override fun seekBack() = currentDelegate.seekBack()
    override fun getSeekForwardIncrement(): Long = currentDelegate.seekForwardIncrement
    override fun seekForward() = currentDelegate.seekForward()
    override fun hasPreviousMediaItem(): Boolean = currentDelegate.hasPreviousMediaItem()
    override fun seekToPreviousMediaItem() = currentDelegate.seekToPreviousMediaItem()
    override fun getMaxSeekToPreviousPosition(): Long = currentDelegate.maxSeekToPreviousPosition
    override fun seekToPrevious() = currentDelegate.seekToPrevious()
    override fun hasNextMediaItem(): Boolean = currentDelegate.hasNextMediaItem()
    override fun seekToNextMediaItem() = currentDelegate.seekToNextMediaItem()
    override fun seekToNext() = currentDelegate.seekToNext()
    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = currentDelegate.setPlaybackParameters(playbackParameters)
    override fun setPlaybackSpeed(playbackSpeed: Float) = currentDelegate.setPlaybackSpeed(playbackSpeed)
    override fun mute() = currentDelegate.mute()
    override fun unmute() = currentDelegate.unmute()
    override fun getAudioSessionId(): Int = currentDelegate.audioSessionId
    override fun getPlaybackParameters(): PlaybackParameters = currentDelegate.playbackParameters
    override fun stop() = currentDelegate.stop()
    override fun release() = currentDelegate.release()
    override fun getCurrentTracks(): Tracks = currentDelegate.currentTracks
    override fun getTrackSelectionParameters(): TrackSelectionParameters = currentDelegate.trackSelectionParameters
    override fun setTrackSelectionParameters(parameters: TrackSelectionParameters) = currentDelegate.setTrackSelectionParameters(parameters)
    override fun getMediaMetadata(): MediaMetadata = currentDelegate.mediaMetadata
    override fun getPlaylistMetadata(): MediaMetadata = currentDelegate.playlistMetadata
    override fun setPlaylistMetadata(mediaMetadata: MediaMetadata) = currentDelegate.setPlaylistMetadata(mediaMetadata)
    override fun getCurrentManifest(): Any? = currentDelegate.currentManifest
    override fun getCurrentTimeline(): Timeline = currentDelegate.currentTimeline
    override fun getCurrentPeriodIndex(): Int = currentDelegate.currentPeriodIndex
    override fun getCurrentWindowIndex(): Int = currentDelegate.currentWindowIndex
    override fun getCurrentMediaItemIndex(): Int = currentDelegate.currentMediaItemIndex
    override fun getNextWindowIndex(): Int = currentDelegate.nextWindowIndex
    override fun getNextMediaItemIndex(): Int = currentDelegate.nextMediaItemIndex
    override fun getPreviousWindowIndex(): Int = currentDelegate.previousWindowIndex
    override fun getPreviousMediaItemIndex(): Int = currentDelegate.previousMediaItemIndex
    override fun getCurrentMediaItem(): MediaItem? = currentDelegate.currentMediaItem
    override fun getMediaItemCount(): Int = currentDelegate.mediaItemCount
    override fun getMediaItemAt(index: Int): MediaItem = currentDelegate.getMediaItemAt(index)
    override fun getDuration(): Long = currentDelegate.duration
    override fun getCurrentPosition(): Long = currentDelegate.currentPosition
    override fun getBufferedPosition(): Long = currentDelegate.bufferedPosition
    override fun getBufferedPercentage(): Int = currentDelegate.bufferedPercentage
    override fun getTotalBufferedDuration(): Long = currentDelegate.totalBufferedDuration
    override fun isCurrentWindowDynamic(): Boolean = currentDelegate.isCurrentWindowDynamic
    override fun isCurrentMediaItemDynamic(): Boolean = currentDelegate.isCurrentMediaItemDynamic
    override fun isCurrentWindowLive(): Boolean = currentDelegate.isCurrentWindowLive
    override fun isCurrentMediaItemLive(): Boolean = currentDelegate.isCurrentMediaItemLive
    override fun getCurrentLiveOffset(): Long = currentDelegate.currentLiveOffset
    override fun isCurrentWindowSeekable(): Boolean = currentDelegate.isCurrentWindowSeekable
    override fun isCurrentMediaItemSeekable(): Boolean = currentDelegate.isCurrentMediaItemSeekable
    override fun isPlayingAd(): Boolean = currentDelegate.isPlayingAd
    override fun getCurrentAdGroupIndex(): Int = currentDelegate.currentAdGroupIndex
    override fun getCurrentAdIndexInAdGroup(): Int = currentDelegate.currentAdIndexInAdGroup
    override fun getContentDuration(): Long = currentDelegate.contentDuration
    override fun getContentPosition(): Long = currentDelegate.contentPosition
    override fun getContentBufferedPosition(): Long = currentDelegate.contentBufferedPosition
    override fun getAudioAttributes(): AudioAttributes = currentDelegate.audioAttributes
    override fun setVolume(volume: Float) = currentDelegate.setVolume(volume)
    override fun getVolume(): Float = currentDelegate.volume
    override fun getVideoSize(): VideoSize = currentDelegate.videoSize
    override fun getSurfaceSize(): Size = currentDelegate.surfaceSize
    override fun clearVideoSurface() = currentDelegate.clearVideoSurface()
    override fun clearVideoSurface(surface: Surface?) = currentDelegate.clearVideoSurface(surface)
    override fun setVideoSurface(surface: Surface?) = currentDelegate.setVideoSurface(surface)
    override fun setVideoSurfaceHolder(surfaceHolder: SurfaceHolder?) = currentDelegate.setVideoSurfaceHolder(surfaceHolder)
    override fun clearVideoSurfaceHolder(surfaceHolder: SurfaceHolder?) = currentDelegate.clearVideoSurfaceHolder(surfaceHolder)
    override fun setVideoSurfaceView(surfaceView: SurfaceView?) = currentDelegate.setVideoSurfaceView(surfaceView)
    override fun clearVideoSurfaceView(surfaceView: SurfaceView?) = currentDelegate.clearVideoSurfaceView(surfaceView)
    override fun setVideoTextureView(textureView: TextureView?) = currentDelegate.setVideoTextureView(textureView)
    override fun clearVideoTextureView(textureView: TextureView?) = currentDelegate.clearVideoTextureView(textureView)
    override fun getCurrentCues(): CueGroup = currentDelegate.currentCues
    override fun getDeviceInfo(): DeviceInfo = currentDelegate.deviceInfo
    override fun getDeviceVolume(): Int = currentDelegate.deviceVolume
    override fun isDeviceMuted(): Boolean = currentDelegate.isDeviceMuted
    override fun setDeviceVolume(volume: Int) = currentDelegate.setDeviceVolume(volume)
    override fun setDeviceVolume(volume: Int, flags: Int) = currentDelegate.setDeviceVolume(volume, flags)
    override fun increaseDeviceVolume() = currentDelegate.increaseDeviceVolume()
    override fun increaseDeviceVolume(flags: Int) = currentDelegate.increaseDeviceVolume(flags)
    override fun decreaseDeviceVolume() = currentDelegate.decreaseDeviceVolume()
    override fun decreaseDeviceVolume(flags: Int) = currentDelegate.decreaseDeviceVolume(flags)
    override fun setDeviceMuted(muted: Boolean) = currentDelegate.setDeviceMuted(muted)
    override fun setDeviceMuted(muted: Boolean, flags: Int) = currentDelegate.setDeviceMuted(muted, flags)
    override fun setAudioAttributes(audioAttributes: AudioAttributes, handleAudioFocus: Boolean) = currentDelegate.setAudioAttributes(audioAttributes, handleAudioFocus)
}
