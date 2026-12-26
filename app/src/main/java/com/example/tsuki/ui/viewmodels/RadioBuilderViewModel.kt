package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.AiContentFilter
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.playback.RadioBuilderEngine
import com.example.tsuki.playback.RadioDiscovery
import com.example.tsuki.playback.RadioMood
import com.example.tsuki.playback.RadioSeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class RadioBuilderUiState(
    val artists: List<RadioSeed> = emptyList(),
    val songs: List<RadioSeed> = emptyList(),
    val query: String = "",
    val results: List<RadioSeed> = emptyList(),
    val isSearching: Boolean = false,
    val searchFailed: Boolean = false,
    val selected: List<RadioSeed> = emptyList(),
    val discovery: RadioDiscovery = RadioDiscovery.BALANCED,
    val mood: RadioMood? = null,
    val isWorking: Boolean = false
)

sealed interface RadioBuilderEvent {
    data class Play(val tracks: List<MediaTrack>, val label: String) : RadioBuilderEvent
    data class Saved(val name: String) : RadioBuilderEvent
    data object BuildFailed : RadioBuilderEvent
    data object SaveFailed : RadioBuilderEvent
}

class RadioBuilderViewModel(
    private val engine: RadioBuilderEngine,
    private val innerTubeClient: TSukiInnerTubeClient,
    private val authManager: YouTubeAuthManager,
    private val historyManager: WatchHistoryManager,
    private val favoritesManager: FavoritesManager,
    private val localPlaylistManager: LocalPlaylistManager
) : ViewModel() {

    private companion object {
        const val SEARCH_DELAY_MS = 400L
        const val SUGGESTIONS = 12
    }

    private val _uiState = MutableStateFlow(RadioBuilderUiState())
    val uiState: StateFlow<RadioBuilderUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<RadioBuilderEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<RadioBuilderEvent> = _events.asSharedFlow()

    private var searchJob: Job? = null
    private var built: Pair<Triple<List<RadioSeed>, RadioDiscovery, RadioMood?>, List<MediaTrack>>? = null

    init {
        viewModelScope.launch {
            val tracks = (historyManager.getSustainedAudioTracks(50) + favoritesManager.getFavoriteTracks().take(50))
                .filter { !it.isVideoItem && (it.videoId ?: it.id).length == 11 }
                .distinctBy { it.videoId ?: it.id }
            val artists = tracks
                .filter { it.artist.isNotBlank() }
                .distinctBy { AiContentFilter.credits(it.artist).firstOrNull() }
                .take(SUGGESTIONS)
                .map { RadioSeed("artist:${it.artist}", it.artist, it.artist, it.artworkUrl, track = it, isArtist = true) }
            _uiState.update { it.copy(artists = artists, songs = tracks.take(SUGGESTIONS).map(::songSeed)) }
        }
    }

    private fun songSeed(track: MediaTrack) =
        RadioSeed("song:${track.videoId ?: track.id}", track.title, track.artist, track.artworkUrl, track = track)

    fun setQuery(query: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(query = query, results = emptyList(), isSearching = query.isNotBlank(), searchFailed = false) }
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            try {
                val found = innerTubeClient.searchMusicTyped(
                    query.trim(), authManager.visitorData.first(), authManager.cookie.first(), throwOnAllFailed = true
                )
                val artists = found.artists.take(4).map {
                    RadioSeed("artist:${it.browseId}", it.name, it.name, it.thumbnails.lastOrNull(), artistBrowseId = it.browseId, isArtist = true)
                }
                val results = (artists + found.songs.take(12).map(::songSeed)).distinctBy { it.key }
                _uiState.update { it.copy(results = results, isSearching = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isSearching = false, searchFailed = true) }
            }
        }
    }

    fun toggleSeed(seed: RadioSeed) {
        _uiState.update { state ->
            val selected = when {
                state.selected.any { it.key == seed.key } -> state.selected.filterNot { it.key == seed.key }
                state.selected.size < RadioBuilderEngine.MAX_SEEDS -> state.selected + seed
                else -> state.selected
            }
            state.copy(selected = selected)
        }
    }

    fun setDiscovery(discovery: RadioDiscovery) = _uiState.update { it.copy(discovery = discovery) }

    fun toggleMood(mood: RadioMood) = _uiState.update { it.copy(mood = if (it.mood == mood) null else mood) }

    fun start() = withRadio { tracks, label -> _events.emit(RadioBuilderEvent.Play(tracks, label)) }

    fun save(nameFor: (String) -> String) = withRadio { tracks, label ->
        val name = nameFor(label)
        try {
            localPlaylistManager.createPlaylist(name, tracks)
            _events.emit(RadioBuilderEvent.Saved(name))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _events.emit(RadioBuilderEvent.SaveFailed)
        }
    }

    private fun withRadio(use: suspend (List<MediaTrack>, String) -> Unit) {
        val state = _uiState.value
        if (state.isWorking || state.selected.isEmpty()) return
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            try {
                val key = Triple(state.selected, state.discovery, state.mood)
                val tracks = built?.takeIf { it.first == key }?.second
                    ?: engine.build(state.selected, state.discovery, state.mood)
                if (tracks.isEmpty()) {
                    _events.emit(RadioBuilderEvent.BuildFailed)
                } else {
                    built = key to tracks
                    use(tracks, state.selected.joinToString(", ") { it.label })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _events.emit(RadioBuilderEvent.BuildFailed)
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }
}
