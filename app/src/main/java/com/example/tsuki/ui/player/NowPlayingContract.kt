package com.example.tsuki.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.AudioStreamChoice

@Stable
data class NowPlayingState(
    val track: MediaTrack,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val currentPosition: Long,
    val duration: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
    val playbackSpeed: Float = 1.0f,
    val dominantColor: Color,
    val accentColor: Color,
    val selectedTab: Int = 0,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float? = null,
    val sleepTimerActive: Boolean = false,
    val availableAudioStreams: List<AudioStreamChoice> = emptyList(),
    val selectedAudioCodec: String? = null,
    val selectedAudioBitrate: Int = 0,
)

@Stable
data class NowPlayingActions(
    val onToggleFavorite: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onPrevious: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onToggleRepeat: () -> Unit,
    val onSound: () -> Unit,
    val onShare: () -> Unit,
    val onDownload: () -> Unit,
    val onSelectStream: (AudioStreamChoice) -> Unit,
    val onDismiss: () -> Unit,
    val onTabChange: (Int) -> Unit = {},
    val onShowEqualizer: () -> Unit = {},
    val onShowAod: () -> Unit = {},
    val onShowTagSheet: () -> Unit = {},
)
