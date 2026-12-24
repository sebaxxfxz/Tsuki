package com.example.tsuki.ui.viewmodels

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.playback.DownloadEngine
import com.example.tsuki.ui.player.canvas.resolveCanvasUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class FavoriteSyncOutcome {
    YT_ADDED, YT_REMOVED, LOCAL_ONLY_FALLBACK, LOCAL_ADDED, LOCAL_REMOVED
}

enum class DownloadActionOutcome {
    REMOVED, ALREADY_EXISTS, SAVED, FAILED
}

@Immutable
data class MusicPlayerTrackUiState(
    val trackKey: String = "",
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float? = null
)

class MusicPlayerViewModel(
    application: Application,
    private val playerPrefs: PlayerPreferences,
    private val favoritesManager: FavoritesManager,
    private val authManager: YouTubeAuthManager,
    private val innerTubeClient: TSukiInnerTubeClient,
    private val downloadEngine: DownloadEngine
) : AndroidViewModel(application) {

    val preferredAudioOutput: StateFlow<com.example.tsuki.playback.audio.AudioOutputPreference?> = playerPrefs.preferredAudioOutput
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val syncLikedEnabled: StateFlow<Boolean> = playerPrefs.syncLikedEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _trackState = MutableStateFlow(MusicPlayerTrackUiState())
    val trackState: StateFlow<MusicPlayerTrackUiState> = _trackState.asStateFlow()

    init {
        viewModelScope.launch {
            downloadEngine.offlineTracks.collect { list ->
                val key = _trackState.value.trackKey
                if (key.isNotBlank()) {
                    val downloaded = list.any { (it.videoId ?: it.id) == key } || downloadEngine.isDownloaded(key)
                    _trackState.update { it.copy(isDownloaded = downloaded) }
                }
            }
        }
    }

    fun bindTrack(track: MediaTrack) {
        val key = track.videoId ?: track.id
        val downloaded = downloadEngine.isDownloaded(key)
        _trackState.update {
            if (it.trackKey == key) it.copy(isDownloaded = downloaded)
            else MusicPlayerTrackUiState(trackKey = key, isDownloaded = downloaded)
        }
        viewModelScope.launch {
            val fav = favoritesManager.isFavorite(key)
            _trackState.update { cur -> if (cur.trackKey == key) cur.copy(isFavorite = fav) else cur }
        }
    }

    fun toggleFavorite(track: MediaTrack, onResult: (FavoriteSyncOutcome) -> Unit) {
        val key = track.videoId ?: track.id
        viewModelScope.launch {
            val nowFavorite = favoritesManager.toggleFavorite(track)
            _trackState.update { cur -> if (cur.trackKey == key) cur.copy(isFavorite = nowFavorite) else cur }
            val cookie = authManager.activeAccount.value?.cookie
            val visitor = authManager.activeAccount.value?.visitorData
            val outcome = if (syncLikedEnabled.value && !cookie.isNullOrBlank()) {
                val ok = withContext(Dispatchers.IO) {
                    innerTubeClient.setLikedVideo(key, nowFavorite, cookie, visitor)
                }
                when {
                    ok && nowFavorite -> FavoriteSyncOutcome.YT_ADDED
                    ok -> FavoriteSyncOutcome.YT_REMOVED
                    else -> FavoriteSyncOutcome.LOCAL_ONLY_FALLBACK
                }
            } else {
                if (nowFavorite) FavoriteSyncOutcome.LOCAL_ADDED else FavoriteSyncOutcome.LOCAL_REMOVED
            }
            onResult(outcome)
        }
    }

    fun toggleDownload(track: MediaTrack, onResult: (DownloadActionOutcome) -> Unit) {
        val key = track.videoId ?: track.id
        val cur = _trackState.value
        if (cur.isDownloaded) {
            val removed = downloadEngine.deleteDownloadedTrack(key)
            if (removed) {
                _trackState.update { if (it.trackKey == key) it.copy(isDownloaded = false) else it }
                onResult(DownloadActionOutcome.REMOVED)
            } else {
                onResult(DownloadActionOutcome.ALREADY_EXISTS)
            }
            return
        }
        if (cur.isDownloading) return
        _trackState.update { it.copy(isDownloading = true, downloadProgress = null) }
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) {
                downloadEngine.downloadTrack(track) { p ->
                    _trackState.update { st ->
                        if (st.trackKey == key) st.copy(downloadProgress = (p / 100f).coerceIn(0f, 1f)) else st
                    }
                }
            }
            _trackState.update { st ->
                if (st.trackKey == key) st.copy(isDownloaded = done != null, isDownloading = false, downloadProgress = null) else st
            }
            onResult(if (done != null) DownloadActionOutcome.SAVED else DownloadActionOutcome.FAILED)
        }
    }

    fun saveShareCardBitmap(bitmap: Bitmap, onResult: (Uri?) -> Unit) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(app.cacheDir, "shared").apply { mkdirs() }
                    val file = File(dir, "tsuki_share.png")
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
                }.getOrNull()
            }
            onResult(uri)
        }
    }

    fun prefetchCanvas(track: MediaTrack, preferVertical: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            resolveCanvasUrls(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                preferVertical = preferVertical,
                durationMs = track.durationMs
            )
        }
    }
}
