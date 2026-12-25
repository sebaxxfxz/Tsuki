package com.example.tsuki.ui.viewmodels

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.playlistimport.ArchiveTuneBackupParser
import com.example.tsuki.playlistimport.ImportSongResolver
import com.example.tsuki.playlistimport.ImportedSong
import com.example.tsuki.playlistimport.ImportedSongResult
import com.example.tsuki.playlistimport.PlaylistCsvParser
import com.example.tsuki.playlistimport.PlaylistM3uParser
import com.example.tsuki.playlistimport.SpotifyPlaylistParser
import com.example.tsuki.spotify.SpotifyApiClient
import com.example.tsuki.spotify.SpotifyAuthManager
import com.example.tsuki.spotify.SpotifyAuthState
import com.example.tsuki.spotify.SpotifyRemotePlaylist
import com.example.tsuki.ui.screens.MusicHomeMemory
import com.example.tsuki.ui.screens.MusicRefreshBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class ImportPlaylistUiState(
    val isAuthenticating: Boolean = false,
    val spotifyAuthError: String? = null,
    val isLoadingPlaylists: Boolean = false,
    val spotifyPlaylists: List<SpotifyRemotePlaylist> = emptyList(),
    val spotifyLoadError: String? = null,
    val isFetchingTracks: Boolean = false,
    val fetchTracksText: String = "",
    val isFetchingLink: Boolean = false,
    val linkEmbedLimitWarning: Boolean = false,
    val playlistName: String = "Playlist Importada",
    val importedSongs: List<ImportedSong> = emptyList(),
    val songResults: List<ImportedSongResult> = emptyList(),
    val isResolving: Boolean = false,
    val resolveProgress: Float = 0f,
    val progressText: String = "",
    val isSaved: Boolean = false,
    val ytmSaved: Boolean = false,
    val isSavingYtm: Boolean = false,
    val ytmProgress: Float = 0f,
    val ytmProgressText: String = ""
) {
    val matchedTracks: List<MediaTrack>
        get() = songResults.mapNotNull { it.resolved }
}

object ImportPlaylistMapper {
    fun buildInitialResults(songs: List<ImportedSong>): List<ImportedSongResult> = songs.map { song ->
        if (!song.videoId.isNullOrBlank() && song.videoId.length == 11) {
            val track = MediaTrack(
                id = song.videoId,
                title = song.title,
                artist = song.artistsText.ifBlank { "YouTube Music" },
                artworkUrl = song.thumbnailUrl ?: "https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg",
                isLocal = false,
                mediaType = MediaType.STREAM_AUDIO,
                videoId = song.videoId,
                durationMs = song.durationMs?.toLong() ?: 0L,
                durationSeconds = song.durationMs?.let { it / 1000 } ?: 0
            )
            ImportedSongResult(song, track, ImportedSongResult.Status.MATCHED)
        } else {
            ImportedSongResult(song, null, ImportedSongResult.Status.PENDING)
        }
    }

    fun extractValidVideoIds(tracks: List<MediaTrack>): List<String> = tracks.mapNotNull { track ->
        val vid1 = track.videoId
        if (vid1 != null && vid1.length == 11) vid1
        else track.id.takeIf { it.length == 11 }
    }
}

class ImportPlaylistViewModel(
    application: Application,
    private val localPlaylistManager: LocalPlaylistManager,
    private val favoritesManager: FavoritesManager,
    private val authManager: YouTubeAuthManager,
    private val innerTubeClient: TSukiInnerTubeClient
) : AndroidViewModel(application) {

    val spotifyAuthManager = SpotifyAuthManager(application)
    val spotifyAuthState: StateFlow<SpotifyAuthState> = spotifyAuthManager.authState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SpotifyAuthState())
    val ytmCookie: StateFlow<String?> = authManager.cookie
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val ytmVisitorData: StateFlow<String?> = authManager.visitorData
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _uiState = MutableStateFlow(ImportPlaylistUiState())
    val uiState: StateFlow<ImportPlaylistUiState> = _uiState.asStateFlow()

    fun updatePlaylistName(name: String) {
        _uiState.update { it.copy(playlistName = name) }
    }

    fun clearLoadedSongs() {
        if (_uiState.value.isResolving) return
        _uiState.update {
            it.copy(importedSongs = emptyList(), songResults = emptyList(), linkEmbedLimitWarning = false)
        }
    }

    fun applyLoadedSongs(name: String, songs: List<ImportedSong>, embedTruncated: Boolean = false) {
        _uiState.update {
            it.copy(
                playlistName = name.ifBlank { "Playlist Importada" },
                importedSongs = songs,
                songResults = ImportPlaylistMapper.buildInitialResults(songs),
                isSaved = false,
                ytmSaved = false,
                linkEmbedLimitWarning = embedTruncated
            )
        }
    }

    fun clearSpotifyPlaylists() {
        _uiState.update { it.copy(spotifyPlaylists = emptyList()) }
    }

    fun refreshSpotifyPlaylists() {
        if (!spotifyAuthState.value.isConnected || _uiState.value.isLoadingPlaylists) return
        _uiState.update { it.copy(isLoadingPlaylists = true, spotifyLoadError = null) }
        viewModelScope.launch {
            val res = runCatching { SpotifyApiClient.getAllUserPlaylists(spotifyAuthManager) }
            res.onSuccess { list ->
                _uiState.update { it.copy(isLoadingPlaylists = false, spotifyPlaylists = list) }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingPlaylists = false, spotifyLoadError = err.message) }
            }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            spotifyAuthManager.disconnect()
            _uiState.update { it.copy(spotifyPlaylists = emptyList(), spotifyAuthError = null) }
        }
    }

    fun connectSpotifyWithCookies(spDc: String, spKey: String, onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
        _uiState.update { it.copy(isAuthenticating = true) }
        viewModelScope.launch {
            val res = spotifyAuthManager.connectWithCookies(spDc = spDc, spKey = spKey)
            _uiState.update { it.copy(isAuthenticating = false) }
            res.onSuccess { profile ->
                _uiState.update { it.copy(spotifyAuthError = null) }
                onSuccess(profile.displayName)
                refreshSpotifyPlaylists()
            }.onFailure { err ->
                val msg = err.message ?: "Error Spotify"
                _uiState.update { it.copy(spotifyAuthError = msg) }
                onFailure(msg)
            }
        }
    }

    fun loadSpotifyLikedSongs(defaultTitle: String, onSuccess: (Int) -> Unit, onEmpty: () -> Unit, onError: (String?) -> Unit) {
        if (_uiState.value.isFetchingTracks) return
        _uiState.update { it.copy(isFetchingTracks = true, fetchTracksText = "") }
        viewModelScope.launch {
            val res = runCatching {
                SpotifyApiClient.getLikedSongs(spotifyAuthManager) { cur, total ->
                    _uiState.update { it.copy(fetchTracksText = if (total > 0) "$cur / $total" else "$cur") }
                }
            }
            _uiState.update { it.copy(isFetchingTracks = false, fetchTracksText = "") }
            res.onSuccess { songs ->
                if (songs.isEmpty()) onEmpty() else {
                    applyLoadedSongs(defaultTitle, songs)
                    onSuccess(songs.size)
                }
            }.onFailure { err -> onError(err.message) }
        }
    }

    fun loadSpotifyPlaylistTracks(playlist: SpotifyRemotePlaylist, onSuccess: (Int) -> Unit, onEmpty: () -> Unit, onError: (String?) -> Unit) {
        if (_uiState.value.isFetchingTracks) return
        _uiState.update { it.copy(isFetchingTracks = true, fetchTracksText = "") }
        viewModelScope.launch {
            val res = runCatching {
                SpotifyApiClient.getPlaylistWithTracks(authManager = spotifyAuthManager, playlistId = playlist.id) { cur, total ->
                    _uiState.update { it.copy(fetchTracksText = if (total > 0) "$cur / $total" else "$cur") }
                }
            }
            _uiState.update { it.copy(isFetchingTracks = false, fetchTracksText = "") }
            res.onSuccess { parsed ->
                if (parsed.songs.isEmpty()) onEmpty() else {
                    applyLoadedSongs(parsed.playlistName, parsed.songs)
                    onSuccess(parsed.songs.size)
                }
            }.onFailure { err -> onError(err.message) }
        }
    }

    fun loadSpotifyLink(rawUrl: String, onSuccess: (Int) -> Unit, onEmpty: () -> Unit, onError: (String?) -> Unit) {
        val target = rawUrl.trim()
        if (target.isBlank() || _uiState.value.isFetchingLink) return
        _uiState.update { it.copy(isFetchingLink = true, linkEmbedLimitWarning = false, fetchTracksText = "") }
        viewModelScope.launch {
            val res = runCatching {
                SpotifyApiClient.fetchByLink(target, spotifyAuthManager) { cur, total ->
                    _uiState.update { it.copy(fetchTracksText = if (total > 0) "$cur / $total" else "$cur") }
                }
            }
            _uiState.update { it.copy(isFetchingLink = false, fetchTracksText = "") }
            res.onSuccess { fetched ->
                if (fetched.parsed.songs.isEmpty()) onEmpty() else {
                    applyLoadedSongs(fetched.parsed.playlistName, fetched.parsed.songs, fetched.truncatedAtEmbedLimit)
                    onSuccess(fetched.parsed.songs.size)
                }
            }.onFailure { err -> onError(err.message) }
        }
    }

    fun importFromUri(
        uri: Uri,
        onReadError: () -> Unit,
        onZipNoPlaylists: () -> Unit,
        onDbSuccess: (Int) -> Unit,
        onTextSuccess: (Int) -> Unit,
        onNoValidTracks: () -> Unit
    ) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val rawBytes = withContext(Dispatchers.IO) {
                runCatching {
                    val sizeBytes = app.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
                    if (sizeBytes > 30 * 1024 * 1024) return@runCatching null
                    app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (rawBytes == null || rawBytes.isEmpty()) {
                onReadError()
                return@launch
            }
            var content: String? = null
            var zipName: String? = null
            var dbParsed: List<ImportedSong>? = null
            if (ArchiveTuneBackupParser.isZip(rawBytes)) {
                val dbResult = withContext(Dispatchers.IO) {
                    ArchiveTuneBackupParser.extractArchiveTuneDbPlaylists(app, rawBytes)
                }
                if (dbResult != null && dbResult.songs.isNotEmpty()) {
                    _uiState.update { it.copy(playlistName = dbResult.playlistName) }
                    dbParsed = dbResult.songs
                    zipName = dbResult.playlistName
                } else {
                    content = ArchiveTuneBackupParser.extractTextFromZip(rawBytes)
                    zipName = "Importado ZIP"
                    if (content == null) {
                        onZipNoPlaylists()
                        return@launch
                    }
                }
            } else {
                content = rawBytes.toString(Charsets.UTF_8)
            }
            if (dbParsed != null) {
                applyLoadedSongs(_uiState.value.playlistName, dbParsed)
                onDbSuccess(dbParsed.size)
                return@launch
            }
            if (content.isNullOrBlank()) {
                onReadError()
                return@launch
            }
            val trimmed = content.trim().trimStart('\uFEFF')
            var resolvedName = zipName ?: "Spotify Playlist"
            val parsed = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                val spResult = SpotifyPlaylistParser.parse(trimmed, defaultName = resolvedName)
                if (spResult.playlistName.isNotBlank()) resolvedName = spResult.playlistName
                if (spResult.songs.isNotEmpty()) spResult.songs else PlaylistCsvParser.parse(trimmed)
            } else if (trimmed.contains("#EXTM3U")) {
                PlaylistM3uParser.parse(trimmed)
            } else {
                val csv = PlaylistCsvParser.parse(trimmed)
                if (csv.isNotEmpty()) csv else PlaylistM3uParser.parse(trimmed)
            }
            if (parsed.isEmpty()) {
                onNoValidTracks()
            } else {
                applyLoadedSongs(resolvedName, parsed)
                onTextSuccess(parsed.size)
            }
        }
    }

    fun resolveSongs(onCompleted: (matched: Int, total: Int) -> Unit) {
        val state = _uiState.value
        if (state.isResolving) return
        _uiState.update { it.copy(isResolving = true, resolveProgress = 0f, progressText = "") }
        viewModelScope.launch {
            val resolver = ImportSongResolver()
            val results = resolver.resolve(
                songs = state.importedSongs,
                concurrency = 3,
                onProgress = { current, total ->
                    _uiState.update {
                        it.copy(
                            resolveProgress = if (total > 0) current.toFloat() / total else 0f,
                            progressText = "$current / $total pistas"
                        )
                    }
                }
            )
            _uiState.update { it.copy(songResults = results, isResolving = false) }
            onCompleted(results.count { it.status == ImportedSongResult.Status.MATCHED }, results.size)
        }
    }

    fun saveAsLocalPlaylist(onSaved: (Int) -> Unit) {
        val matched = _uiState.value.matchedTracks
        if (matched.isEmpty()) return
        val name = _uiState.value.playlistName.ifBlank { "Playlist Importada" }
        viewModelScope.launch {
            localPlaylistManager.createPlaylist(name, matched)
            _uiState.update { it.copy(isSaved = true) }
            onSaved(matched.size)
        }
    }

    fun addToFavorites(onSaved: (Int) -> Unit) {
        val matched = _uiState.value.matchedTracks
        if (matched.isEmpty()) return
        viewModelScope.launch {
            favoritesManager.addFavorites(matched, clearExisting = false)
            _uiState.update { it.copy(isSaved = true) }
            runCatching { MusicHomeMemory.invalidate() }
            runCatching { MusicRefreshBus.trigger() }
            onSaved(matched.size)
        }
    }

    fun saveToYtm(onResult: (Boolean, Int) -> Unit) {
        val state = _uiState.value
        val matched = state.matchedTracks
        val cookieVal = ytmCookie.value.orEmpty()
        if (cookieVal.isBlank() || state.isSavingYtm || state.ytmSaved || matched.isEmpty()) return
        val matchedCount = matched.size
        _uiState.update { it.copy(isSavingYtm = true, ytmProgress = 0f, ytmProgressText = "0 / $matchedCount") }
        val name = state.playlistName.ifBlank { "Playlist Importada" }
        val visitor = ytmVisitorData.value
        viewModelScope.launch(Dispatchers.IO) {
            val vids = ImportPlaylistMapper.extractValidVideoIds(matched)
            val pid = runCatching {
                innerTubeClient.createYTMPlaylist(name, vids, cookieVal, visitor) { cur, total ->
                    _uiState.update {
                        it.copy(
                            ytmProgress = if (total > 0) cur.toFloat() / total else 0f,
                            ytmProgressText = "$cur / $total"
                        )
                    }
                }
            }.getOrNull()
            withContext(NonCancellable + Dispatchers.Main) {
                val ok = !pid.isNullOrBlank()
                _uiState.update { it.copy(isSavingYtm = false, ytmSaved = it.ytmSaved || ok) }
                if (ok) {
                    runCatching { MusicHomeMemory.invalidate() }
                    runCatching { MusicRefreshBus.trigger() }
                }
                onResult(ok, matchedCount)
            }
        }
    }
}
