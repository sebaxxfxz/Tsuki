@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback

import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.DefaultAllocator

private const val AUDIO_MIN_BUFFER_US = 20_000_000L
private const val AUDIO_MAX_BUFFER_US = 150_000_000L
private const val AUDIO_MAX_BUFFER_BYTES = 4 * 1024 * 1024

internal class AudioBurstLoadControl(
    videoMinBufferMs: Int,
    videoMaxBufferMs: Int,
    bufferForPlaybackMs: Int,
    bufferForPlaybackAfterRebufferMs: Int,
    videoTargetBufferBytes: Int,
    backBufferMs: Int,
    private val sharedAllocator: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
) : DefaultLoadControl(
    sharedAllocator,
    videoMinBufferMs,
    videoMinBufferMs,
    videoMaxBufferMs,
    videoMaxBufferMs,
    bufferForPlaybackMs,
    bufferForPlaybackMs,
    bufferForPlaybackAfterRebufferMs,
    bufferForPlaybackAfterRebufferMs,
    videoTargetBufferBytes,
    true,
    true,
    backBufferMs,
    false
) {
    private var hasVideo = false
    private var bursting = true

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>
    ) {
        super.onTracksSelected(parameters, trackGroups, trackSelections)
        hasVideo = trackSelections.any { MimeTypes.isVideo(it?.getFormat(0)?.sampleMimeType) }
        bursting = true
    }

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (hasVideo) return super.shouldContinueLoading(parameters)
        val buffered = parameters.bufferedDurationUs
        if (buffered < AUDIO_MIN_BUFFER_US) {
            bursting = true
        } else if (buffered >= AUDIO_MAX_BUFFER_US || sharedAllocator.totalBytesAllocated >= AUDIO_MAX_BUFFER_BYTES) {
            bursting = false
        }
        return bursting
    }
}
