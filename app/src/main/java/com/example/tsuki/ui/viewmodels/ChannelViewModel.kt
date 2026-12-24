package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.data.local.TSukiChannelSubscription
import com.example.tsuki.data.local.TSukiSubscriptionRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiInnerTubeClient.ChannelTabKind
import com.example.tsuki.search.SearchQueryPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class ChannelUiState(
    val channelId: String = "",
    val metadata: TSukiInnerTubeClient.ChannelMetadata? = null,
    val aboutDetails: TSukiInnerTubeClient.ChannelMetadata? = null,
    val isLoadingAbout: Boolean = false,
    val selectedTabKind: ChannelTabKind = ChannelTabKind.HOME,
    val videos: List<MediaTrack> = emptyList(),
    val videosContinuation: String? = null,
    val isLoadingVideos: Boolean = true,
    val isLoadingMoreVideos: Boolean = false,
    val videoSortChips: List<TSukiInnerTubeClient.ChannelSortChip> = emptyList(),
    val selectedVideoSort: String? = null,
    val shorts: List<MediaTrack> = emptyList(),
    val shortsContinuation: String? = null,
    val isLoadingShorts: Boolean = false,
    val isLoadingMoreShorts: Boolean = false,
    val shortsLoaded: Boolean = false,
    val liveVideos: List<MediaTrack> = emptyList(),
    val liveContinuation: String? = null,
    val isLoadingLive: Boolean = false,
    val isLoadingMoreLive: Boolean = false,
    val liveLoaded: Boolean = false,
    val playlists: List<TSukiInnerTubeClient.ChannelPlaylist> = emptyList(),
    val playlistsContinuation: String? = null,
    val isLoadingPlaylists: Boolean = false,
    val isLoadingMorePlaylists: Boolean = false,
    val playlistsLoaded: Boolean = false,
    val isSubscribed: Boolean = false
) {
    val visibleTabs: List<ChannelTabKind>
        get() {
            val available = metadata?.availableTabs.orEmpty()
            return buildList {
                add(ChannelTabKind.HOME)
                add(ChannelTabKind.VIDEOS)
                if (available.any { it.kind == ChannelTabKind.SHORTS }) add(ChannelTabKind.SHORTS)
                if (available.any { it.kind == ChannelTabKind.LIVE }) add(ChannelTabKind.LIVE)
                if (metadata == null || available.isEmpty() || available.any { it.kind == ChannelTabKind.PLAYLISTS }) {
                    add(ChannelTabKind.PLAYLISTS)
                }
                add(ChannelTabKind.ABOUT)
            }
        }

    fun filteredVideos(query: String): List<MediaTrack> {
        val foldedQuery = SearchQueryPolicy.foldForMatch(SearchQueryPolicy.normalize(query))
        if (foldedQuery.isEmpty()) return videos
        return videos.filter { video ->
            SearchQueryPolicy.foldForMatch(video.title).contains(foldedQuery) ||
                SearchQueryPolicy.foldForMatch(video.artist).contains(foldedQuery)
        }
    }

    fun effectiveName(fallbackChannelName: String?): String {
        val rawName = metadata?.title ?: fallbackChannelName ?: ""
        val isRawNameInvalid = rawName.startsWith("UC") && rawName.length >= 20
        return if (rawName.isBlank() || isRawNameInvalid) {
            if (metadata != null || !isLoadingVideos) "Canal" else ""
        } else rawName
    }
}

class ChannelViewModel(
    val innerTube: TSukiInnerTubeClient,
    private val subscriptionRepo: TSukiSubscriptionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelUiState())
    val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

    private var bindJob: Job? = null
    private var subJob: Job? = null

    fun bindChannel(channelId: String) {
        if (_uiState.value.channelId == channelId) return
        _uiState.value = ChannelUiState(channelId = channelId, isLoadingVideos = true)

        subJob?.cancel()
        subJob = viewModelScope.launch {
            subscriptionRepo.isSubscribed(channelId).collect { sub ->
                _uiState.update { if (it.channelId == channelId) it.copy(isSubscribed = sub) else it }
            }
        }

        bindJob?.cancel()
        bindJob = viewModelScope.launch {
            launch {
                val meta = withContext(Dispatchers.IO) { runCatching { innerTube.fetchChannelMetadata(channelId) }.getOrNull() }
                _uiState.update { cur ->
                    if (cur.channelId != channelId) cur
                    else {
                        val next = cur.copy(metadata = meta)
                        if (next.selectedTabKind !in next.visibleTabs) next.copy(selectedTabKind = ChannelTabKind.HOME) else next
                    }
                }
            }
            launch {
                val page = withContext(Dispatchers.IO) {
                    runCatching { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.VIDEOS, null, null) }.getOrNull()
                }
                _uiState.update { cur ->
                    if (cur.channelId != channelId) cur
                    else cur.copy(
                        videos = page?.tracks ?: emptyList(),
                        videosContinuation = page?.continuation,
                        videoSortChips = page?.sortChips ?: emptyList(),
                        selectedVideoSort = page?.sortChips?.firstOrNull { it.isSelected }?.title ?: page?.sortChips?.firstOrNull()?.title,
                        isLoadingVideos = false
                    )
                }
            }
        }
    }

    fun selectTab(tab: ChannelTabKind) {
        _uiState.update { it.copy(selectedTabKind = tab) }
        ensureTabLoaded(tab)
    }

    fun ensureTabLoaded(tab: ChannelTabKind) {
        val state = _uiState.value
        val channelId = state.channelId
        if (channelId.isBlank()) return
        val availableTabs = state.metadata?.availableTabs.orEmpty()
        when (tab) {
            ChannelTabKind.SHORTS -> {
                if (state.shortsLoaded || state.isLoadingShorts) return
                _uiState.update { it.copy(isLoadingShorts = true) }
                val tabParams = availableTabs.firstOrNull { it.kind == ChannelTabKind.SHORTS }?.params
                viewModelScope.launch {
                    val page = withContext(Dispatchers.IO) {
                        runCatching { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.SHORTS, tabParams, null) }
                            .getOrDefault(TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null))
                    }
                    _uiState.update {
                        if (it.channelId == channelId) it.copy(shorts = page.tracks, shortsContinuation = page.continuation, shortsLoaded = true, isLoadingShorts = false) else it
                    }
                }
            }
            ChannelTabKind.LIVE -> {
                if (state.liveLoaded || state.isLoadingLive) return
                _uiState.update { it.copy(isLoadingLive = true) }
                val tabParams = availableTabs.firstOrNull { it.kind == ChannelTabKind.LIVE }?.params
                viewModelScope.launch {
                    val page = withContext(Dispatchers.IO) {
                        runCatching { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.LIVE, tabParams, null) }
                            .getOrDefault(TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null))
                    }
                    _uiState.update {
                        if (it.channelId == channelId) it.copy(liveVideos = page.tracks, liveContinuation = page.continuation, liveLoaded = true, isLoadingLive = false) else it
                    }
                }
            }
            ChannelTabKind.PLAYLISTS -> {
                if (state.playlistsLoaded || state.isLoadingPlaylists) return
                _uiState.update { it.copy(isLoadingPlaylists = true) }
                val tabParams = availableTabs.firstOrNull { it.kind == ChannelTabKind.PLAYLISTS }?.params
                viewModelScope.launch {
                    val page = withContext(Dispatchers.IO) {
                        runCatching { innerTube.fetchChannelPlaylistsPage(channelId, tabParams, null) }
                            .getOrDefault(TSukiInnerTubeClient.ChannelPlaylistsPage(emptyList(), null))
                    }
                    _uiState.update {
                        if (it.channelId == channelId) it.copy(playlists = page.playlists, playlistsContinuation = page.continuation, playlistsLoaded = true, isLoadingPlaylists = false) else it
                    }
                }
            }
            ChannelTabKind.ABOUT -> {
                if (state.aboutDetails != null || state.isLoadingAbout) return
                _uiState.update { it.copy(isLoadingAbout = true) }
                val token = state.metadata?.aboutContinuationToken
                viewModelScope.launch {
                    val fetched = withContext(Dispatchers.IO) { runCatching { innerTube.fetchChannelAbout(channelId, token) }.getOrNull() }
                    _uiState.update {
                        if (it.channelId == channelId) it.copy(aboutDetails = fetched ?: it.aboutDetails, isLoadingAbout = false) else it
                    }
                }
            }
            else -> Unit
        }
    }

    fun selectVideoSort(chip: TSukiInnerTubeClient.ChannelSortChip) {
        val state = _uiState.value
        if (chip.title == state.selectedVideoSort && !state.isLoadingVideos) return
        val channelId = state.channelId
        _uiState.update { it.copy(selectedVideoSort = chip.title, isLoadingVideos = true) }
        viewModelScope.launch {
            val page = withContext(Dispatchers.IO) {
                runCatching { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.VIDEOS, null, chip.continuationToken) }.getOrNull()
            }
            _uiState.update {
                if (it.channelId == channelId) it.copy(
                    videos = page?.tracks ?: it.videos,
                    videosContinuation = page?.continuation ?: it.videosContinuation,
                    isLoadingVideos = false
                ) else it
            }
        }
    }

    fun loadMoreVideos() {
        val state = _uiState.value
        val token = state.videosContinuation ?: return
        if (state.isLoadingMoreVideos) return
        val channelId = state.channelId
        _uiState.update { it.copy(isLoadingMoreVideos = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.VIDEOS, null, token) }
                _uiState.update { cur ->
                    if (cur.channelId != channelId) cur
                    else {
                        val existing = cur.videos.map { it.id }.toSet()
                        cur.copy(videos = cur.videos + page.tracks.filterNot { it.id in existing }, videosContinuation = page.continuation, isLoadingMoreVideos = false)
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMoreVideos = false) }
            }
        }
    }

    fun loadMoreShorts() {
        val state = _uiState.value
        val token = state.shortsContinuation ?: return
        if (state.isLoadingMoreShorts) return
        val channelId = state.channelId
        _uiState.update { it.copy(isLoadingMoreShorts = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.SHORTS, null, token) }
                _uiState.update { cur ->
                    if (cur.channelId != channelId) cur
                    else {
                        val existing = cur.shorts.map { it.id }.toSet()
                        cur.copy(shorts = cur.shorts + page.tracks.filterNot { it.id in existing }, shortsContinuation = page.continuation, isLoadingMoreShorts = false)
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMoreShorts = false) }
            }
        }
    }

    fun loadMoreLive() {
        val state = _uiState.value
        val token = state.liveContinuation ?: return
        if (state.isLoadingMoreLive) return
        val channelId = state.channelId
        _uiState.update { it.copy(isLoadingMoreLive = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.LIVE, null, token) }
                _uiState.update { cur ->
                    if (cur.channelId != channelId) cur
                    else {
                        val existing = cur.liveVideos.map { it.id }.toSet()
                        cur.copy(liveVideos = cur.liveVideos + page.tracks.filterNot { it.id in existing }, liveContinuation = page.continuation, isLoadingMoreLive = false)
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMoreLive = false) }
            }
        }
    }

    fun loadMorePlaylists() {
        val state = _uiState.value
        val token = state.playlistsContinuation ?: return
        if (state.isLoadingMorePlaylists) return
        val channelId = state.channelId
        _uiState.update { it.copy(isLoadingMorePlaylists = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { innerTube.fetchChannelPlaylistsPage(channelId, null, token) }
                _uiState.update { cur ->
                    if (cur.channelId != channelId) cur
                    else {
                        val existing = cur.playlists.map { it.id }.toSet()
                        cur.copy(playlists = cur.playlists + page.playlists.filterNot { it.id in existing }, playlistsContinuation = page.continuation, isLoadingMorePlaylists = false)
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMorePlaylists = false) }
            }
        }
    }

    fun toggleSubscription(channelId: String, name: String, avatar: String, subscribe: Boolean, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = subscriptionRepo.toggleSubscription(
                TSukiChannelSubscription(channelId = channelId, channelName = name, channelThumbnail = avatar),
                subscribe = subscribe
            )
            onResult(ok)
        }
    }
}
