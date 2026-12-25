package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.core.data.paging.FavoriteSortOrder
import com.example.tsuki.core.data.paging.LocalLibraryPager
import com.example.tsuki.core.data.paging.PlaylistSortOrder
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.toPlaylistSummary
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.TrackTagsManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.playback.DownloadEngine
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

enum class LibraryPlaylistSort {
    RECENT, NAME, COUNT
}

enum class LibraryTrackSort {
    ORIGINAL, TITLE, ARTIST
}

@Immutable
data class LibraryUiState(
    val playlistSummaries: List<LocalPlaylistManager.PlaylistSummary> = emptyList(),
    val moodGroups: List<Pair<String, List<MediaTrack>>> = emptyList(),
    val likedTracks: List<MediaTrack> = emptyList(),
    val isUsingRemoteLiked: Boolean = false,
    val isLoadingLiked: Boolean = false,
    val downloadStorageMb: Int = 0,
    val errorMessage: String? = null
) {
    fun filteredPlaylists(query: String, sort: LibraryPlaylistSort): List<LocalPlaylistManager.PlaylistSummary> {
        val q = query.trim()
        val matching = if (q.isBlank()) {
            playlistSummaries
        } else {
            playlistSummaries.filter { it.name.contains(q, ignoreCase = true) }
        }
        return when (sort) {
            LibraryPlaylistSort.RECENT -> matching
            LibraryPlaylistSort.NAME -> matching.sortedBy { it.name.lowercase() }
            LibraryPlaylistSort.COUNT -> matching.sortedByDescending { it.trackCount }
        }
    }

    fun filteredTracks(rawList: List<MediaTrack>, query: String, sort: LibraryTrackSort): List<MediaTrack> {
        val q = query.trim()
        val matching = if (q.isBlank()) {
            rawList
        } else {
            rawList.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true)
            }
        }
        return when (sort) {
            LibraryTrackSort.ORIGINAL -> matching
            LibraryTrackSort.TITLE -> matching.sortedBy { it.title.lowercase() }
            LibraryTrackSort.ARTIST -> matching.sortedBy { it.artist.lowercase() }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val connectivity: ConnectivityObserver,
    val downloadEngine: DownloadEngine,
    private val playlistManager: LocalPlaylistManager,
    private val tagsManager: TrackTagsManager,
    private val authManager: YouTubeAuthManager,
    private val playerPrefs: PlayerPreferences,
    private val favManager: FavoritesManager,
    val innerTubeClient: TSukiInnerTubeClient,
    private val localLibraryPager: LocalLibraryPager
) : ViewModel() {

    private val pagingJson = Json { ignoreUnknownKeys = true }
    private val _searchQuery = MutableStateFlow("")
    private val _playlistSort = MutableStateFlow(LibraryPlaylistSort.RECENT)
    private val _trackSort = MutableStateFlow(LibraryTrackSort.ORIGINAL)
    private val _playlistReloadTrigger = MutableStateFlow(0L)

    val pagedLocalPlaylists: Flow<PagingData<LocalPlaylistManager.PlaylistSummary>> = combine(
        playlistManager.playlists,
        _playlistReloadTrigger,
        _searchQuery,
        _playlistSort
    ) { _, _, query, sort -> query to sort }.flatMapLatest { (query, sort) ->
        val order = when (sort) {
            LibraryPlaylistSort.RECENT -> PlaylistSortOrder.RECENT
            LibraryPlaylistSort.NAME -> PlaylistSortOrder.NAME
            LibraryPlaylistSort.COUNT -> PlaylistSortOrder.COUNT
        }
        localLibraryPager.localPlaylistsPagingFlow(query, order).map { pagingData ->
            pagingData.map { withContext(Dispatchers.Default) { it.toPlaylistSummary(pagingJson) } }
        }
    }.cachedIn(viewModelScope)

    val pagedLocalFavorites: Flow<PagingData<MediaTrack>> = combine(
        favManager.favoritesVersion,
        _searchQuery,
        _trackSort
    ) { _, query, sort -> query to sort }.flatMapLatest { (query, sort) ->
        val order = when (sort) {
            LibraryTrackSort.ORIGINAL -> FavoriteSortOrder.RECENT
            LibraryTrackSort.TITLE -> FavoriteSortOrder.TITLE
            LibraryTrackSort.ARTIST -> FavoriteSortOrder.ARTIST
        }
        localLibraryPager.favoritesPagingFlow(query, order)
    }.cachedIn(viewModelScope)

    val pagedWatchHistory: Flow<PagingData<MediaTrack>> =
        localLibraryPager.watchHistoryPagingFlow().cachedIn(viewModelScope)

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updatePlaylistSort(sort: LibraryPlaylistSort) {
        _playlistSort.value = sort
    }

    fun updateTrackSort(sort: LibraryTrackSort) {
        _trackSort.value = sort
    }

    val isOnline: StateFlow<Boolean> = connectivity.networkStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), connectivity.isCurrentlyOnline())
    val isLoggedIn: StateFlow<Boolean> = authManager.isLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val cookie: StateFlow<String?> = authManager.cookie
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val visitorData: StateFlow<String?> = authManager.visitorData
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val dataSyncId: StateFlow<String?> = authManager.dataSyncId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val syncLikedEnabled: StateFlow<Boolean> = playerPrefs.syncLikedEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            playlistManager.playlists.collect {
                refreshPlaylistSummaries()
            }
        }
        viewModelScope.launch {
            tagsManager.tagsVersion.collect {
                val groups = withContext(Dispatchers.IO) {
                    tagsManager.getAllTags()
                        .groupBy { it.mood.replaceFirstChar { c -> c.uppercase() } }
                        .map { (mood, entries) ->
                            mood to entries.map { e ->
                                MediaTrack(
                                    id = e.videoId,
                                    title = e.title,
                                    artist = e.artist,
                                    artworkUrl = "https://i.ytimg.com/vi/${e.videoId}/hqdefault.jpg",
                                    isLocal = false,
                                    mediaType = MediaType.STREAM_AUDIO,
                                    videoId = e.videoId
                                )
                            }
                        }
                }
                _uiState.update { it.copy(moodGroups = groups) }
            }
        }
        viewModelScope.launch {
            combine(
                combine(authManager.isLoggedIn, authManager.cookie, authManager.visitorData) { l, c, v -> Triple(l, c, v) },
                combine(authManager.dataSyncId, playerPrefs.syncLikedEnabled, favManager.favoritesVersion) { d, s, fv -> Triple(d, s, fv) }
            ) { (loggedIn, ck, vd), (ds, syncLiked, _) ->
                LikedSyncKey(loggedIn, ck, vd, ds, syncLiked)
            }.collect { key ->
                loadLikedTracks(key)
            }
        }
    }

    private data class LikedSyncKey(
        val loggedIn: Boolean,
        val cookie: String?,
        val visitorData: String?,
        val dataSyncId: String?,
        val syncLiked: Boolean
    )

    private suspend fun loadLikedTracks(key: LikedSyncKey) {
        _uiState.update { it.copy(isLoadingLiked = true, errorMessage = null) }
        val (fetched, usingRemote) = withContext(Dispatchers.IO) {
            if (key.syncLiked && key.loggedIn && !key.cookie.isNullOrBlank()) {
                val remote = runCatching {
                    innerTubeClient.fetchLikedMusicTracks(key.cookie, key.visitorData, key.dataSyncId)
                }.getOrDefault(emptyList())
                if (remote.isNotEmpty()) remote to true else favManager.getFavoriteTracks() to false
            } else {
                favManager.getFavoriteTracks() to false
            }
        }
        _uiState.update { it.copy(likedTracks = fetched, isUsingRemoteLiked = usingRemote, isLoadingLiked = false) }
    }

    fun refreshPlaylistSummaries() {
        viewModelScope.launch {
            val summaries = withContext(Dispatchers.IO) {
                runCatching { playlistManager.getPlaylistSummaries() }.getOrDefault(emptyList())
            }
            _uiState.update { it.copy(playlistSummaries = summaries) }
            _playlistReloadTrigger.value = System.currentTimeMillis()
        }
    }

    fun refreshDownloadStorage() {
        viewModelScope.launch {
            val mb = withContext(Dispatchers.IO) {
                runCatching { downloadEngine.getDownloadStorageSizeMb().toInt() }.getOrDefault(0)
            }
            _uiState.update { it.copy(downloadStorageMb = mb) }
        }
    }

    fun createPlaylist(name: String, onDone: () -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            playlistManager.createPlaylist(trimmed, emptyList())
            onDone()
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String, onDone: () -> Unit = {}) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            playlistManager.renamePlaylist(playlistId, trimmed)
            onDone()
        }
    }

    fun deletePlaylist(playlistId: Long, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            playlistManager.deletePlaylist(playlistId)
            onDone()
        }
    }
}
