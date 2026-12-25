package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAccount
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.TSukiChannelSubscription
import com.example.tsuki.data.local.TSukiSubscriptionRepository
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.network.video.VideoCaptionTrack
import com.example.tsuki.network.video.VideoChapter
import com.example.tsuki.network.video.VideoItemLite
import com.example.tsuki.network.video.VideoRelatedPage
import com.example.tsuki.network.video.fetchCaptionText
import com.example.tsuki.network.video.fetchCaptionTracks
import com.example.tsuki.network.video.fetchRelatedPage
import com.example.tsuki.network.video.fetchVideoChapters
import com.example.tsuki.network.video.getCachedRelatedPage
import com.example.tsuki.network.video.toMediaTrack
import com.example.tsuki.ui.player.subtitle.SubtitleCue
import com.example.tsuki.ui.player.subtitle.parseVttToCues
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class VideoPlayerUiState(
    val videoId: String = "",
    val channelId: String = "",
    val isSaved: Boolean = false,
    val videoDescription: String? = null,
    val channelMetadata: TSukiInnerTubeClient.ChannelMetadata? = null,
    val relatedVideos: List<MediaTrack> = emptyList(),
    val relatedContinuation: String? = null,
    val isLoadingRelated: Boolean = false,
    val isLoadingMoreRelated: Boolean = false,
    val relatedRequested: Boolean = false,
    val captionTracks: List<VideoCaptionTrack> = emptyList(),
    val selectedCaptionTrack: VideoCaptionTrack? = null,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val videoChapters: List<VideoChapter> = emptyList(),
    val captionsLoaded: Boolean = false,
    val chaptersLoaded: Boolean = false,
    val userVote: String? = null
)

object VideoPlayerFormatters {
    fun mergeUniqueRelated(
        existing: List<MediaTrack>,
        incoming: List<MediaTrack>,
        currentVideoId: String
    ): List<MediaTrack> {
        val seen = existing.mapTo(mutableSetOf()) { it.videoId ?: it.id }
        seen.add(currentVideoId)
        val uniqueNew = incoming.filter { track ->
            val key = track.videoId ?: track.id
            key.isNotBlank() && seen.add(key)
        }
        return existing + uniqueNew
    }

    fun formatCount(count: Long): String = when {
        count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }

    fun formatTime(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        else String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}

class VideoPlayerViewModel(
    private val subscriptionRepo: TSukiSubscriptionRepository,
    private val favoritesManager: FavoritesManager,
    private val innerTubeClient: TSukiInnerTubeClient,
    private val authManager: YouTubeAuthManager,
    val watchProgressStore: VideoWatchProgressStore,
    private val youtubeExtractor: YouTubeExtractor
) : ViewModel() {

    val cookie: StateFlow<String?> = authManager.cookie.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val visitorData: StateFlow<String?> = authManager.visitorData.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val dataSyncId: StateFlow<String?> = authManager.dataSyncId.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val activeAccount: StateFlow<YouTubeAccount?> = authManager.activeAccount

    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    private var trackJob: Job? = null
    private var channelJob: Job? = null
    private var captionFetchJob: Job? = null

    fun isSubscribedFlow(channelId: String): Flow<Boolean> =
        if (channelId.isNotBlank()) subscriptionRepo.isSubscribed(channelId) else flowOf(false)

    suspend fun resolveResumePosition(videoId: String, durationMs: Long): Long? {
        val savedPos = watchProgressStore.getProgress(videoId) ?: return null
        if (!VideoWatchProgressStore.shouldResume(savedPos, durationMs)) return null
        return VideoWatchProgressStore.resolveStartPosition(savedPos, durationMs).takeIf { it > 0L }
    }

    fun bindTrack(track: MediaTrack?, dataSaverActive: Boolean) {
        val t = track ?: return
        val vid = t.videoId ?: t.id
        if (vid.isBlank()) return
        val cid = t.channelId.orEmpty()
        val isNewVideo = _uiState.value.videoId != vid
        val isNewChannel = _uiState.value.channelId != cid

        if (isNewVideo) {
            _uiState.value = VideoPlayerUiState(
                videoId = vid,
                channelId = cid,
                channelMetadata = if (isNewChannel) null else _uiState.value.channelMetadata
            )
        }

        trackJob?.cancel()
        trackJob = viewModelScope.launch {
            launch {
                val saved = favoritesManager.isFavorite(vid)
                _uiState.update { if (it.videoId == vid) it.copy(isSaved = saved) else it }
            }
            launch {
                delay(350L)
                val desc = withContext(Dispatchers.IO) {
                    runCatching { innerTubeClient.fetchVideoDescription(vid) }.getOrNull()
                }
                _uiState.update { if (it.videoId == vid) it.copy(videoDescription = desc) else it }
            }
            launch {
                val ck = cookie.value
                val vd = visitorData.value
                val ds = dataSyncId.value
                val cached = getCachedRelatedPage(vid, ck, ds)
                if (cached != null && cached.videos.isNotEmpty()) {
                    val mapped = VideoPlayerFormatters.mergeUniqueRelated(emptyList(), cached.videos.map { it.toMediaTrack() }, vid)
                    _uiState.update {
                        if (it.videoId == vid) it.copy(relatedVideos = mapped, relatedContinuation = cached.continuation, relatedRequested = true, isLoadingRelated = false) else it
                    }
                } else if (!dataSaverActive) {
                    _uiState.update { if (it.videoId == vid) it.copy(isLoadingRelated = true, relatedRequested = true) else it }
                    delay(200L)
                    fetchInitialRelated(t, vid, ck, vd, ds)
                }

                if (!dataSaverActive) {
                    delay(350L)
                    val caps = withContext(Dispatchers.IO) { runCatching { fetchCaptionTracks(vid, ck, vd) }.getOrNull() }
                    if (caps != null) {
                        _uiState.update { if (it.videoId == vid) it.copy(captionTracks = caps, captionsLoaded = true) else it }
                    }
                    val chaps = withContext(Dispatchers.IO) { runCatching { fetchVideoChapters(vid, ck, vd) }.getOrNull() }
                    if (chaps != null) {
                        _uiState.update { if (it.videoId == vid) it.copy(videoChapters = chaps, chaptersLoaded = true) else it }
                    }
                }
            }
        }

        if (isNewChannel && cid.startsWith("UC")) {
            channelJob?.cancel()
            channelJob = viewModelScope.launch {
                delay(350L)
                val meta = withContext(Dispatchers.IO) { runCatching { innerTubeClient.fetchChannelMetadata(cid) }.getOrNull() }
                _uiState.update { if (it.channelId == cid) it.copy(channelMetadata = meta) else it }
            }
        }
    }

    private suspend fun fetchInitialRelated(t: MediaTrack, vid: String, ck: String?, vd: String?, ds: String?) {
        try {
            val page: VideoRelatedPage = withContext(Dispatchers.IO) { fetchRelatedPage(vid, null, ck, vd, ds) }
            if (page.videos.isNotEmpty()) {
                val mapped = VideoPlayerFormatters.mergeUniqueRelated(emptyList(), page.videos.map { item: VideoItemLite -> item.toMediaTrack() }, vid)
                _uiState.update { if (it.videoId == vid) it.copy(relatedVideos = mapped, relatedContinuation = page.continuation, isLoadingRelated = false) else it }
            } else {
                val query = t.artist.ifBlank { t.title }
                val results = withContext(Dispatchers.IO) {
                    VideoPlayerFormatters.mergeUniqueRelated(emptyList(), youtubeExtractor.searchVideos(query), vid)
                }
                _uiState.update { if (it.videoId == vid) it.copy(relatedVideos = results, relatedContinuation = null, isLoadingRelated = false) else it }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val query = t.artist.ifBlank { t.title }
            val results = withContext(Dispatchers.IO) {
                runCatching { VideoPlayerFormatters.mergeUniqueRelated(emptyList(), youtubeExtractor.searchVideos(query), vid) }.getOrDefault(emptyList())
            }
            _uiState.update { if (it.videoId == vid) it.copy(relatedVideos = results, relatedContinuation = null, isLoadingRelated = false) else it }
        }
    }

    fun loadRelatedOnDemand(track: MediaTrack?) {
        val vid = track?.videoId ?: track?.id ?: return
        if (vid.isBlank()) return
        _uiState.update { it.copy(relatedRequested = true, isLoadingRelated = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    fetchRelatedPage(vid, null, cookie.value, visitorData.value, dataSyncId.value)
                }
                val mapped = VideoPlayerFormatters.mergeUniqueRelated(emptyList(), page.videos.map { it.toMediaTrack() }, vid)
                _uiState.update { if (it.videoId == vid) it.copy(relatedVideos = mapped, relatedContinuation = page.continuation, isLoadingRelated = false) else it }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingRelated = false) }
            }
        }
    }

    fun loadMoreRelated(track: MediaTrack?) {
        val cur = _uiState.value
        val cont = cur.relatedContinuation ?: return
        val vid = track?.videoId ?: track?.id ?: return
        if (cur.isLoadingMoreRelated) return
        _uiState.update { it.copy(isLoadingMoreRelated = true) }
        viewModelScope.launch {
            try {
                val nextPage = withContext(Dispatchers.IO) {
                    fetchRelatedPage(vid, cont, cookie.value, visitorData.value, dataSyncId.value)
                }
                val merged = VideoPlayerFormatters.mergeUniqueRelated(_uiState.value.relatedVideos, nextPage.videos.map { it.toMediaTrack() }, vid)
                _uiState.update { if (it.videoId == vid) it.copy(relatedVideos = merged, relatedContinuation = nextPage.continuation, isLoadingMoreRelated = false) else it }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMoreRelated = false) }
            }
        }
    }

    fun ensureCaptionsLoaded(videoId: String?) {
        val vid = videoId?.takeIf { it.isNotBlank() } ?: return
        if (_uiState.value.captionsLoaded) return
        _uiState.update { it.copy(captionsLoaded = true) }
        viewModelScope.launch {
            val tracks = withContext(Dispatchers.IO) { runCatching { fetchCaptionTracks(vid, cookie.value, visitorData.value) }.getOrNull() }
            _uiState.update { if (it.videoId != vid) it else if (tracks != null) it.copy(captionTracks = tracks) else it.copy(captionsLoaded = false) }
        }
    }

    fun ensureChaptersLoaded(videoId: String?) {
        val vid = videoId?.takeIf { it.isNotBlank() } ?: return
        if (_uiState.value.chaptersLoaded) return
        _uiState.update { it.copy(chaptersLoaded = true) }
        viewModelScope.launch {
            val chapters = withContext(Dispatchers.IO) { runCatching { fetchVideoChapters(vid, cookie.value, visitorData.value) }.getOrNull() }
            _uiState.update { if (it.videoId != vid) it else if (chapters != null) it.copy(videoChapters = chapters) else it.copy(chaptersLoaded = false) }
        }
    }

    fun selectCaptionTrack(capTrack: VideoCaptionTrack?) {
        _uiState.update { it.copy(selectedCaptionTrack = capTrack) }
        captionFetchJob?.cancel()
        if (capTrack == null) {
            _uiState.update { it.copy(subtitleCues = emptyList()) }
            return
        }
        captionFetchJob = viewModelScope.launch {
            val cues = withContext(Dispatchers.IO) {
                runCatching { parseVttToCues(fetchCaptionText(capTrack)) }.getOrDefault(emptyList())
            }
            _uiState.update { it.copy(subtitleCues = cues) }
        }
    }

    fun toggleSaved(track: MediaTrack, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val added = favoritesManager.toggleFavorite(track)
            _uiState.update { it.copy(isSaved = added) }
            onResult(added)
        }
    }

    fun toggleSubscription(
        channelId: String,
        channelName: String,
        channelThumb: String,
        subscribe: Boolean,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val ok = subscriptionRepo.toggleSubscription(
                TSukiChannelSubscription(channelId = channelId, channelName = channelName, channelThumbnail = channelThumb),
                subscribe = subscribe
            )
            onResult(ok)
        }
    }

    fun voteVideo(
        videoId: String,
        voteType: String,
        onRequireAuth: () -> Unit,
        onFailed: () -> Unit
    ) {
        if (videoId.isBlank()) return
        val prevVote = _uiState.value.userVote
        val nextVote = if (prevVote == voteType) null else voteType
        viewModelScope.launch {
            val account = authManager.getActiveAccount()
            if (account == null || !com.example.tsuki.auth.hasValidAuthCookie(account.cookie)) {
                onRequireAuth()
                return@launch
            }
            _uiState.update { it.copy(userVote = nextVote) }
            val rating = when (nextVote) {
                "LIKED" -> "LIKE"
                "DISLIKED" -> "DISLIKE"
                else -> "INDIFFERENT"
            }
            val ok = withContext(Dispatchers.IO) {
                innerTubeClient.setVideoRating(
                    videoId = videoId,
                    rating = rating,
                    cookie = account.cookie,
                    visitorData = account.visitorData,
                    dataSyncId = account.dataSyncId
                )
            }
            if (!ok) {
                _uiState.update { it.copy(userVote = prevVote) }
                onFailed()
            }
        }
    }
}
