package com.example.tsuki.ui.viewmodels

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.artist.ArtistError
import com.example.tsuki.artist.ArtistLoadResult
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.ArtistCache
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.ui.player.canvas.ArtistEditorialFetcher
import com.example.tsuki.ui.player.canvas.ArtistEditorialMedia
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class ArtistUiState(
    val artist: ArtistPage? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: ArtistError? = null,
    val isOffline: Boolean = false,
    val editorial: ArtistEditorialMedia? = null,
    val showMotionVideo: Boolean = true
)

class ArtistViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val connectivity: ConnectivityObserver,
    private val authManager: YouTubeAuthManager,
    private val innerTubeClient: TSukiInnerTubeClient,
    private val appContext: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ArtistUiState(isOffline = !connectivity.isCurrentlyOnline())
    )
    val uiState: StateFlow<ArtistUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var editorialJob: Job? = null
    private var lastAccountKey: String? = null
    private var accountInitialized = false

    private var currentBrowseId: String
        get() = savedStateHandle.get<String>(KEY_ARTIST_BROWSE_ID).orEmpty()
        set(value) {
            savedStateHandle[KEY_ARTIST_BROWSE_ID] = value
        }

    init {
        viewModelScope.launch {
            connectivity.networkStatus.collect { online ->
                _uiState.update { it.copy(isOffline = !online) }
            }
        }
        viewModelScope.launch {
            authManager.awaitInitialized()
            authManager.activeAccount.collect { account ->
                val newKey = ArtistCache.accountKeyFor(
                    accountId = account?.id,
                    cookie = account?.cookie,
                    dataSyncId = account?.dataSyncId
                )
                if (!accountInitialized) {
                    accountInitialized = true
                    lastAccountKey = newKey
                    if (currentBrowseId.isNotBlank() && _uiState.value.artist == null && !_uiState.value.isLoading) {
                        load(force = false)
                    }
                } else if (newKey != lastAccountKey) {
                    lastAccountKey = newKey
                    innerTubeClient.clearArtistCache()
                    if (currentBrowseId.isNotBlank()) {
                        load(force = true)
                    }
                }
            }
        }
    }

    fun setArtistId(browseId: String) {
        if (browseId.isBlank()) return
        val changed = browseId != currentBrowseId
        if (changed) {
            currentBrowseId = browseId
            _uiState.update {
                ArtistUiState(
                    artist = null,
                    isLoading = true,
                    isRefreshing = false,
                    error = null,
                    isOffline = !connectivity.isCurrentlyOnline()
                )
            }
            load(force = false)
        } else if (_uiState.value.artist == null && !_uiState.value.isLoading && _uiState.value.error == null) {
            load(force = false)
        }
    }

    fun load(force: Boolean = false) {
        val browseId = currentBrowseId
        if (browseId.isBlank()) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val existingArtist = _uiState.value.artist
            val isRefreshingNow = _uiState.value.isRefreshing
            _uiState.update {
                it.copy(
                    isLoading = existingArtist == null && !isRefreshingNow,
                    error = if (existingArtist == null) null else it.error
                )
            }
            val account = authManager.getActiveAccount()
            val accountKey = ArtistCache.accountKeyFor(
                accountId = account?.id,
                cookie = account?.cookie,
                dataSyncId = account?.dataSyncId
            )
            lastAccountKey = accountKey
            val online = connectivity.isCurrentlyOnline()
            val result = try {
                innerTubeClient.fetchArtistPage(
                    browseId = browseId,
                    accountKey = accountKey,
                    visitorData = account?.visitorData,
                    cookie = account?.cookie,
                    isOnline = online,
                    forceRefresh = force
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ArtistLoadResult.Failure(ArtistError.NETWORK)
            }
            when (result) {
                is ArtistLoadResult.Success -> {
                    _uiState.update {
                        it.copy(
                            artist = result.page,
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            isOffline = !connectivity.isCurrentlyOnline()
                        )
                    }
                    loadEditorial(result.page.name)
                }
                is ArtistLoadResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = result.error,
                            isOffline = !connectivity.isCurrentlyOnline()
                        )
                    }
                }
            }
        }
    }

    private fun loadEditorial(artistName: String) {
        editorialJob?.cancel()
        editorialJob = viewModelScope.launch {
            val media = ArtistEditorialFetcher.fetch(appContext, artistName) ?: return@launch
            _uiState.update { if (it.artist?.name == artistName) it.copy(editorial = media) else it }
        }
    }

    fun toggleMotionVideo() {
        _uiState.update { it.copy(showMotionVideo = !it.showMotionVideo) }
    }

    fun retry() {
        _uiState.update { it.copy(error = null) }
        load(force = true)
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        load(force = true)
    }

    suspend fun fetchRadioPlaylistTracks(playlistId: String): List<MediaTrack> {
        if (playlistId.isBlank()) return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                val account = authManager.getActiveAccount()
                innerTubeClient.fetchPlaylistTracks(
                    playlistId = playlistId,
                    cookie = account?.cookie.orEmpty(),
                    visitorData = account?.visitorData,
                    maxTracks = 25
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    companion object {
        const val KEY_ARTIST_BROWSE_ID = "artist_browse_id"
    }
}
