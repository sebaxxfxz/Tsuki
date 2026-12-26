@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import kotlinx.coroutines.flow.update

internal class AudioDiagnosticsListener(private val owner: ExoPlayer) : AnalyticsListener {

    private var decoderName: String? = null
    private var outputEncoding = 0
    private var offloadActive = false

    override fun onAudioDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long
    ) {
        this.decoderName = decoderName
    }

    override fun onAudioDecoderReleased(eventTime: AnalyticsListener.EventTime, decoderName: String) {
        if (this.decoderName == decoderName) this.decoderName = null
    }

    override fun onAudioTrackInitialized(
        eventTime: AnalyticsListener.EventTime,
        audioTrackConfig: AudioSink.AudioTrackConfig
    ) {
        outputEncoding = audioTrackConfig.encoding
        offloadActive = audioTrackConfig.offload
    }

    override fun onEvents(player: Player, events: AnalyticsListener.Events) {
        if (TSukiPlaybackService.instance?.isCurrentPlayer(owner) != true) return
        PlayerController.peekInstance()?._uiState?.update {
            it.copy(
                audioDiagnostics = it.audioDiagnostics.copy(
                    decoderName = decoderName,
                    pcmEncoding = outputEncoding,
                    audioOffloadActive = offloadActive
                )
            )
        }
    }
}
