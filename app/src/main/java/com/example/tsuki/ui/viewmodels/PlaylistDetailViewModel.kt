package com.example.tsuki.ui.viewmodels

import com.example.tsuki.ui.theme.PlayerColorManager
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.R
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.OfflinePlaylistSyncStore
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.AutoQueueHelper
import com.example.tsuki.playback.DownloadEngine
import com.example.tsuki.playlistimport.PlaylistExporters
import com.example.tsuki.ui.components.invalidatePlaylistCoverCache
import com.example.tsuki.ui.components.playlistCoverFile
import com.example.tsuki.ui.components.playlistCoverOriginalFile
import com.example.tsuki.ui.screens.playlist.CoverCrop
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_COVER_SOURCE_PX = 2560

enum class PlaylistSort(val labelRes: Int) {
    RECENT(R.string.pld_sort_recent),
    TITLE(R.string.pld_sort_title),
    ARTIST(R.string.pld_sort_artist),
    DURATION(R.string.pld_sort_duration)
}

@Immutable
data class PlaylistDetailUiState(
    val playlistId: String = "",
    val tracks: List<MediaTrack> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isLocalPlaylist: Boolean = false,
    val displayTitle: String = "",
    val coverFile: File? = null,
    val coverVersion: Long = 0L,
    val cropSource: Bitmap? = null,
    val isBatchDownloading: Boolean = false,
    val batchProgressText: String = "",
    val suggestionPool: List<MediaTrack> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val savedLocalId: Long? = null,
    val isSavingPlaylist: Boolean = false
) {
    val isSavedToLibrary: Boolean get() = savedLocalId != null

    fun visibleTracks(query: String, sortMode: PlaylistSort): List<MediaTrack> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) tracks else tracks.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
        return when (sortMode) {
            PlaylistSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            PlaylistSort.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            PlaylistSort.DURATION -> filtered.sortedByDescending { it.effectiveDurationSeconds }
            PlaylistSort.RECENT -> filtered
        }
    }

    fun totalDurationText(): String {
        val s = tracks.sumOf { it.effectiveDurationSeconds }
        return when {
            s <= 0 -> ""
            s >= 3600 -> "${s / 3600} h ${(s % 3600) / 60} min"
            s >= 60 -> "${s / 60} min"
            else -> "$s s"
        }
    }

    fun buildItemKeys(list: List<MediaTrack>): List<String> {
        val occurrenceMap = mutableMapOf<String, Int>()
        return list.map { item ->
            val k = item.videoId ?: item.id
            val count = occurrenceMap.getOrDefault(k, 0)
            occurrenceMap[k] = count + 1
            "${k}_#$count"
        }
    }
}

class PlaylistDetailViewModel(
    application: Application,
    private val connectivity: ConnectivityObserver,
    private val downloadEngine: DownloadEngine,
    private val favoritesManager: FavoritesManager,
    private val localManager: LocalPlaylistManager,
    private val playerPrefs: PlayerPreferences,
    private val syncStore: OfflinePlaylistSyncStore,
    private val autoQueueHelper: AutoQueueHelper
) : AndroidViewModel(application) {

    val syncedIds: StateFlow<Set<String>> = syncStore.syncedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private var suggestionsJob: Job? = null

    fun setAutoOffline(localId: Long, enabled: Boolean) {
        viewModelScope.launch {
            syncStore.setEnabled(localId, enabled)
            if (enabled) downloadEngine.syncMissingInBackground(_uiState.value.tracks)
        }
    }

    fun loadSuggestions(cookie: String?, visitorData: String?, dataSyncId: String?, force: Boolean = false) {
        if (suggestionsJob?.isActive == true) return
        if (!force && suggestionsJob != null) return
        suggestionsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSuggestions = true) }
            val tracks = _uiState.value.tracks
            val candidates = tracks
                .filter { (it.videoId ?: it.id).length == 11 }
                .shuffled()
                .take(2)
                .flatMap { seed ->
                    autoQueueHelper.extendQueue(
                        current = seed.copy(isLocal = false),
                        existingQueue = tracks,
                        forVideo = false,
                        cookie = cookie,
                        visitorData = visitorData,
                        dataSyncId = dataSyncId
                    )
                }
                .shuffled()
            _uiState.update { it.copy(suggestionPool = candidates.ifEmpty { it.suggestionPool }, isLoadingSuggestions = false) }
        }
    }

    fun addSuggestion(localId: Long, track: MediaTrack, onAdded: () -> Unit) {
        viewModelScope.launch {
            if (localManager.addTrackIfNotExists(localId, track)) {
                _uiState.update { it.copy(tracks = it.tracks + track) }
                onAdded()
            }
        }
    }

    val isOnline: StateFlow<Boolean> = connectivity.networkStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), connectivity.isCurrentlyOnline())

    private val _uiState = MutableStateFlow(PlaylistDetailUiState())
    val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

    private var batchJob: Job? = null
    private var orderSaveJob: Job? = null

    private val sortPrefs = application.getSharedPreferences("playlist_sort", Context.MODE_PRIVATE)

    fun savedSort(playlistId: String): PlaylistSort =
        PlaylistSort.entries.firstOrNull { it.name == sortPrefs.getString(playlistId, null) } ?: PlaylistSort.RECENT

    fun saveSort(playlistId: String, sort: PlaylistSort) {
        sortPrefs.edit().putString(playlistId, sort.name).apply()
    }

    private val savedPlaylistPrefs = application.getSharedPreferences("saved_remote_playlists", Context.MODE_PRIVATE)

    private suspend fun findSavedLocalId(remoteId: String): Long? = withContext(Dispatchers.IO) {
        resolveSavedLocalId(savedPlaylistPrefs.all, remoteId)?.takeIf { localManager.getPlaylist(it) != null }
    }

    fun toggleSaveRemotePlaylist(
        playlist: TSukiPlaylist,
        innerTubeClient: TSukiInnerTubeClient,
        cookie: String?,
        visitorData: String?,
        dataSyncId: String?,
        onDone: (Boolean) -> Unit
    ) {
        val cur = _uiState.value
        if (cur.isSavingPlaylist || !canSavePlaylist(playlist.id, cur.isLocalPlaylist, cur.tracks.isNotEmpty())) return
        _uiState.update { it.copy(isSavingPlaylist = true) }
        viewModelScope.launch {
            val key = normalizedPlaylistId(playlist.id)
            val existingId = findSavedLocalId(playlist.id)
            val newId = if (existingId == null) {
                localManager.createPlaylist(cur.displayTitle.ifBlank { playlist.title }, cur.tracks)
                    .also { savedPlaylistPrefs.edit().putLong(key, it).apply() }
            } else {
                localManager.deletePlaylist(existingId)
                savedPlaylistPrefs.edit().remove(key).apply()
                null
            }
            _uiState.update { it.copy(savedLocalId = newId, isSavingPlaylist = false) }
            onDone(newId != null)
            if (!cookie.isNullOrBlank() && !key.startsWith("MPRE")) {
                innerTubeClient.setPlaylistRating(key, newId != null, cookie, visitorData, dataSyncId)
            }
        }
    }

    fun loadCover(playlistId: String) {
        viewModelScope.launch {
            val (file, stamp) = withContext(Dispatchers.IO) {
                val cover = playlistCoverFile(getApplication(), playlistId)
                cover.takeIf { it.exists() } to cover.lastModified()
            }
            _uiState.update { it.copy(coverFile = file, coverVersion = stamp) }
        }
    }

    fun loadPlaylist(
        playlist: TSukiPlaylist,
        innerTubeClient: TSukiInnerTubeClient,
        cookie: String?,
        visitorData: String?,
        dataSyncId: String?,
        initialTracks: List<MediaTrack>?
    ) {
        val localId = playlist.id.toLongOrNull()
        _uiState.update {
            it.copy(
                playlistId = playlist.id,
                tracks = initialTracks ?: if (it.playlistId == playlist.id) it.tracks else emptyList(),
                displayTitle = if (it.playlistId == playlist.id && it.displayTitle.isNotBlank()) it.displayTitle else playlist.title,
                isLoading = initialTracks == null,
                loadFailed = false
            )
        }
        if (initialTracks != null) {
            _uiState.update { it.copy(isLocalPlaylist = false, tracks = initialTracks, isLoading = false) }
            return
        }
        viewModelScope.launch {
            val cookieVal = cookie.orEmpty()
            var failed = false
            val loaded = withContext(Dispatchers.IO) {
                if (playlist.id == "LM") {
                    val syncEnabled = playerPrefs.syncLikedEnabled.first()
                    if (syncEnabled && cookieVal.isNotBlank()) {
                        val fetched = runCatching { innerTubeClient.fetchLikedMusicTracks(cookieVal, visitorData, dataSyncId) }.getOrDefault(emptyList())
                        if (fetched.isNotEmpty()) fetched else favoritesManager.getFavoriteTracks()
                    } else {
                        favoritesManager.getFavoriteTracks()
                    }
                } else {
                    val localPl = if (localId != null) runCatching { localManager.getPlaylist(localId) }.getOrNull() else null
                    if (localPl != null) {
                        localPl.tracks
                    } else {
                        try {
                            val playlistTracks = if (playlist.id.startsWith("MPRE")) {
                                innerTubeClient.fetchAlbumTracks(playlist.id, visitorData, cookie)?.tracks ?: emptyList()
                            } else {
                                val fetched = innerTubeClient.fetchPlaylistTracks(playlist.id, cookieVal, visitorData, dataSyncId)
                                if (fetched.isNotEmpty()) fetched
                                else innerTubeClient.fetchAlbumTracks(playlist.id, visitorData, cookie)?.tracks ?: emptyList()
                            }
                            if (playlistTracks.isNotEmpty()) {
                                playlistTracks.map { track ->
                                    track.copy(
                                        album = if (track.album.isBlank()) playlist.title else track.album,
                                        artist = if ((track.artist.isBlank() || track.artist == "YouTube Music") && playlist.subtitle.isNotBlank() && !playlist.subtitle.contains("YouTube Music", ignoreCase = true)) playlist.subtitle else track.artist
                                    )
                                }
                            } else emptyList()
                        } catch (_: Exception) {
                            failed = true
                            emptyList()
                        }
                    }
                }
            }
            val localCheck = if (playlist.id != "LM" && localId != null) {
                withContext(Dispatchers.IO) { runCatching { localManager.getPlaylist(localId) }.getOrNull() }
            } else null
            val savedLocalId = if (canSavePlaylist(playlist.id, localCheck != null, loaded.isNotEmpty())) findSavedLocalId(playlist.id) else null
            _uiState.update { cur ->
                cur.copy(
                    isLocalPlaylist = localCheck != null,
                    savedLocalId = savedLocalId,
                    displayTitle = localCheck?.name ?: cur.displayTitle.ifBlank { playlist.title },
                    tracks = localCheck?.tracks ?: loaded,
                    loadFailed = failed,
                    isLoading = false
                )
            }
        }
    }

    fun isTrackDownloaded(trackKey: String): Boolean = downloadEngine.isDownloaded(trackKey)

    fun areAllTracksDownloaded(tracks: List<MediaTrack>): Boolean =
        tracks.isNotEmpty() && tracks.all { downloadEngine.isDownloaded(it.videoId ?: it.id) }

    fun reorderTrack(localId: Long, fromIndex: Int, toIndex: Int): Boolean {
        val cur = _uiState.value
        if (!cur.isLocalPlaylist || fromIndex !in cur.tracks.indices || toIndex !in cur.tracks.indices || fromIndex == toIndex) {
            return false
        }
        val updated = cur.tracks.toMutableList()
        val moved = updated.removeAt(fromIndex)
        updated.add(toIndex, moved)
        _uiState.update { it.copy(tracks = updated) }
        orderSaveJob?.cancel()
        orderSaveJob = viewModelScope.launch {
            delay(200)
            localManager.setTrackOrder(localId, updated)
        }
        return true
    }

    fun removeTrack(localId: Long, track: MediaTrack, onRemoved: () -> Unit) {
        viewModelScope.launch {
            val key = track.videoId ?: track.id
            val curTracks = _uiState.value.tracks
            val pos = curTracks.indexOfFirst { (it.videoId ?: it.id) == key }
            if (pos >= 0) {
                localManager.removeTrack(localId, pos)
                _uiState.update { it.copy(tracks = it.tracks.toMutableList().apply { if (pos in indices) removeAt(pos) }) }
                onRemoved()
            }
        }
    }

    fun renamePlaylist(localId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            localManager.renamePlaylist(localId, trimmed)
            _uiState.update { it.copy(displayTitle = trimmed) }
        }
    }

    fun deletePlaylist(localId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            localManager.deletePlaylist(localId)
            onDeleted()
        }
    }

    fun toggleFavorite(track: MediaTrack, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val added = favoritesManager.toggleFavorite(track)
            onResult(added)
        }
    }

    fun toggleTrackDownload(track: MediaTrack): Boolean {
        val key = track.videoId ?: track.id
        return if (downloadEngine.isDownloaded(key)) {
            downloadEngine.deleteDownloadedTrack(key)
            false
        } else {
            viewModelScope.launch { downloadEngine.downloadTrack(track) }
            true
        }
    }

    fun toggleBatchDownload(
        onStarted: () -> Unit,
        onCompleted: (success: Int, failed: Int) -> Unit
    ) {
        if (_uiState.value.isBatchDownloading) {
            downloadEngine.cancelDownloads(_uiState.value.tracks.mapTo(HashSet()) { it.videoId ?: it.id })
            batchJob?.cancel()
            return
        }
        val tracks = _uiState.value.tracks
        if (tracks.isEmpty()) return
        batchJob = viewModelScope.launch {
            _uiState.update { it.copy(isBatchDownloading = true) }
            onStarted()
            try {
                val result = downloadEngine.downloadTracksBatch(tracks) { cur, tot, title ->
                    _uiState.update { it.copy(batchProgressText = "$cur/$tot • $title") }
                }
                onCompleted(result.success, result.failed)
            } finally {
                _uiState.update { it.copy(isBatchDownloading = false, batchProgressText = "") }
                batchJob = null
            }
        }
    }

    fun exportM3u(uri: Uri, onResult: (Boolean) -> Unit) {
        val tracks = _uiState.value.tracks
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                        it.write(PlaylistExporters.exportToM3u(tracks).toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            onResult(ok)
        }
    }

    fun exportCsv(uri: Uri, onResult: (Boolean) -> Unit) {
        val tracks = _uiState.value.tracks
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                        it.write(PlaylistExporters.exportToCsv(tracks).toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            onResult(ok)
        }
    }

    private var cropSourceIsNew = false

    fun pickCustomCover(uri: Uri, onError: () -> Unit) = openCropSource(uri, isNew = true, onError = onError)

    fun reframeCustomCover(playlistId: String, onError: () -> Unit) {
        val app = getApplication<Application>()
        val original = playlistCoverOriginalFile(app, playlistId)
        val hasOriginal = original.exists()
        openCropSource(if (hasOriginal) original else playlistCoverFile(app, playlistId), isNew = !hasOriginal, onError = onError)
    }

    private fun openCropSource(data: Any, isNew: Boolean, onError: () -> Unit) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val request = ImageRequest.Builder(app)
                .data(data)
                .size(MAX_COVER_SOURCE_PX)
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            val bitmap = runCatching { SingletonImageLoader.get(app).execute(request).image?.toBitmap() }.getOrNull()
            if (bitmap == null) {
                onError()
            } else {
                cropSourceIsNew = isNew
                _uiState.update { it.copy(cropSource = bitmap) }
            }
        }
    }

    fun cancelCrop() {
        _uiState.update { it.copy(cropSource = null) }
    }

    fun saveCustomCover(playlistId: String, crop: CoverCrop, onResult: (Boolean) -> Unit) {
        val source = _uiState.value.cropSource ?: return
        val writeOriginal = cropSourceIsNew
        cancelCrop()
        viewModelScope.launch {
            val app = getApplication<Application>()
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = playlistCoverFile(app, playlistId)
                    dest.parentFile?.mkdirs()
                    if (writeOriginal) writeJpeg(source, playlistCoverOriginalFile(app, playlistId))
                    val cropped = Bitmap.createBitmap(source, crop.left, crop.top, crop.width, crop.height)
                    writeJpeg(cropped, dest)
                    dest
                }.getOrNull()
            }
            if (saved != null) {
                invalidatePlaylistCoverCache(playlistId)
                PlayerColorManager.evict(saved.absolutePath)
                val stamp = withContext(Dispatchers.IO) { saved.lastModified() }
                _uiState.update { it.copy(coverFile = saved, coverVersion = stamp) }
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    private fun writeJpeg(bitmap: Bitmap, dest: File) {
        val temp = File(dest.path + ".tmp")
        temp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
        check(temp.renameTo(dest))
    }

    fun removeCustomCover(onDone: () -> Unit) {
        val file = _uiState.value.coverFile ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    file.delete()
                    playlistCoverOriginalFile(getApplication(), file.nameWithoutExtension).delete()
                }
            }
            invalidatePlaylistCoverCache(file.nameWithoutExtension)
            PlayerColorManager.evict(file.absolutePath)
            _uiState.update { it.copy(coverFile = null) }
            onDone()
        }
    }
}
