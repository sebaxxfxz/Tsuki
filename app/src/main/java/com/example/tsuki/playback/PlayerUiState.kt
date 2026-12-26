package com.example.tsuki.playback

import androidx.compose.runtime.Immutable
import androidx.media3.common.Player
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.PlayerMode
import com.example.tsuki.network.AudioStreamChoice
import com.example.tsuki.network.AudioTrackOption
import com.example.tsuki.network.QualityOption
import com.example.tsuki.network.RydVoteData
import com.example.tsuki.playback.audio.BitPerfectState

@Immutable
data class AudioDiagnosticsState(
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val pcmEncoding: Int = 0,
    val containerMimeType: String? = null,
    val decoderName: String? = null,
    val itag: String? = null,
    val audioOffloadActive: Boolean = false,
    val bufferedDurationMs: Long = 0L,
    val isCached: Boolean = false,
    val bluetoothCodecLabel: String? = null,
    val bluetoothSampleRateHz: Int = 0,
    val bluetoothBitsPerSample: Int = 0
)

@Immutable
data class PlayerUiState(
    val currentTrack: MediaTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val playerMode: PlayerMode = PlayerMode.MiniPlayer,
    val videoStreamUrl: String? = null,
    val queue: List<MediaTrack> = emptyList(),
    val queueIndex: Int = 0,
    val queueSourceTitle: String? = null,
    val queueSeedTitle: String? = null,
    val isRadioQueue: Boolean = false,
    val radioContinuation: String? = null,
    val radioSeedId: String? = null,
    val autoQueueEnabled: Boolean = true,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val dislikesData: RydVoteData? = null,
    val sponsorSegments: List<Pair<Long, Long>> = emptyList(),
    val availableQualities: List<QualityOption> = emptyList(),
    val selectedQuality: String = "Auto",
    val availableAudioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioTrack: String? = null,
    val availableAudioStreams: List<AudioStreamChoice> = emptyList(),
    val selectedAudioCodec: String? = null,
    val selectedAudioBitrate: Int = 0,
    val lyrics: List<LyricsEntry> = emptyList(),
    val isLyricsLoading: Boolean = false,
    val lyricsRaw: String? = null,
    val sleepTimerActive: Boolean = false,
    val sleepTimerRemainingMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val playbackPitchSemitones: Int = 0,
    val skipSilenceEnabled: Boolean = false,
    val loudnessNormalizerLevel: Int = 0,
    val audioQualityLabel: String? = null,
    val audioDiagnostics: AudioDiagnosticsState = AudioDiagnosticsState(),
    val bitPerfect: BitPerfectState = BitPerfectState(),
    val crossfadeEnabled: Boolean = false,
    val crossfadeDurationSeconds: Float = 5f,
    val lyricsProvider: String = "Auto"
) {
    val isVideoMode: Boolean get() = playerMode is PlayerMode.VideoExpanded

    val addToQueueBlock: AddToQueueBlock?
        get() = addToQueueBlockForState(
            queueIsEmpty = queue.isEmpty(),
            isRadioQueue = isRadioQueue,
            playlistId = radioSeedId?.takeIf { it.startsWith("RD") },
            endlessQueue = autoQueueEnabled
        )
}

@Immutable
data class PlaybackTick(val positionMs: Long = 0L, val durationMs: Long = 0L)

