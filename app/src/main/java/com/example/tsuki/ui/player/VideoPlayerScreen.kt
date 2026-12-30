package com.example.tsuki.ui.player

import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.tsuki.MainActivity
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.media3.common.PlaybackParameters
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.lifecycle.repeatOnLifecycle

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.tsuki.ui.components.VideoDoubleTapSeekOverlay
import com.example.tsuki.ui.components.VideoLockShield
import com.example.tsuki.ui.components.VideoSubtitlesSlot
import com.example.tsuki.ui.components.VideoChaptersSheet
import com.example.tsuki.ui.components.VideoSubtitleTrackSheet
import com.example.tsuki.network.video.fetchRelatedPage
import com.example.tsuki.network.video.getCachedRelatedPage
import com.example.tsuki.network.video.toMediaTrack
import com.example.tsuki.network.video.VideoItemLite
import com.example.tsuki.network.video.VideoRelatedPage
import com.example.tsuki.network.video.fetchCaptionTracks
import com.example.tsuki.network.video.fetchCaptionText
import com.example.tsuki.network.video.VideoCaptionTrack
import com.example.tsuki.network.video.fetchVideoChapters
import com.example.tsuki.network.video.VideoChapter
import com.example.tsuki.network.video.CommentSortOption
import com.example.tsuki.network.video.CommentTimestampSpan
import com.example.tsuki.network.video.VideoComment
import com.example.tsuki.network.video.fetchCommentThreads
import com.example.tsuki.network.video.findCommentTimestamps
import com.example.tsuki.network.video.likeComment
import com.example.tsuki.network.video.loadRepliesPage
import com.example.tsuki.network.video.postComment
import com.example.tsuki.network.video.postCommentReply
import com.example.tsuki.ui.player.subtitle.SubtitleCue
import com.example.tsuki.ui.player.subtitle.SubtitleStyle
import com.example.tsuki.ui.player.subtitle.SubtitlePreferences
import com.example.tsuki.ui.player.subtitle.SubtitleCustomizer
import com.example.tsuki.ui.player.subtitle.parseVttToCues
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.data.local.WatchProgressSaveEffect
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.tsuki.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.example.tsuki.ui.components.M3MorphingPlayPauseButton
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.PlayerMode
import com.example.tsuki.network.RydVoteData
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.playback.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.collection.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private var lastAutoResumedVideoId: String? = null

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoPlayerScreen(
    track: MediaTrack?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    sponsorSegments: List<Pair<Long, Long>>,
    dislikesData: RydVoteData?,
    playerController: PlayerController,
    onDismiss: () -> Unit,
    onMinimizeToPip: () -> Unit = onDismiss,
    onEnterSystemPip: () -> Unit = {},
    attachVideoSurface: Boolean = true,
    modifier: Modifier = Modifier,
    viewModel: com.example.tsuki.ui.viewmodels.VideoPlayerViewModel = org.koin.compose.viewmodel.koinViewModel()
) {
    val context = LocalContext.current
    val activity = remember(context) {
        var currentContext = context
        while (currentContext is android.content.ContextWrapper) {
            if (currentContext is Activity) break
            currentContext = currentContext.baseContext
        }
        currentContext as? Activity
    }
    val scope = rememberCoroutineScope()
    val playerState by playerController.uiState.collectAsStateWithLifecycle()
    val activeSponsorSegments = playerState.sponsorSegments
    val activeDislikesData = playerState.dislikesData
    val offlineTracks by playerController.downloadEngine.offlineTracks.collectAsStateWithLifecycle()
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    var showControls by remember { mutableStateOf(false) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var showUnlockShield by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var seekOverlayText by remember { mutableStateOf<String?>(null) }
    var accumulatedSeekSeconds by remember { mutableIntStateOf(0) }
    var lastSeekTimeMs by remember { mutableLongStateOf(0L) }
    var lastSeekDirection by remember { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current
    var videoResizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var zoomBadgeText by remember { mutableStateOf<String?>(null) }
    var zoomBadgeJob by remember { mutableStateOf<Job?>(null) }

    fun setResizeModeWithFeedback(newMode: Int) {
        if (videoResizeMode == newMode) return
        videoResizeMode = newMode
        val textRes = when (newMode) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> R.string.vid_aspect_zoom_toast
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> R.string.vid_aspect_fill_toast
            else -> R.string.vid_aspect_fit_toast
        }
        zoomBadgeText = context.getString(textRes)
        try {
            val haptic = (context as? Activity)?.window?.decorView
            haptic?.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        } catch (_: Exception) {}
        zoomBadgeJob?.cancel()
        zoomBadgeJob = scope.launch {
            delay(1500)
            zoomBadgeText = null
        }
    }
    var speedBeforeBoost by remember { mutableStateOf<PlaybackParameters?>(null) }

    fun startSpeedBoost() {
        val controller = playerController.mediaController ?: return
        if (!controller.isPlaying || speedBeforeBoost != null) return
        speedBeforeBoost = controller.playbackParameters
        controller.playbackParameters = controller.playbackParameters.withSpeed(2f)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        zoomBadgeJob?.cancel()
        zoomBadgeText = "2x"
    }

    fun endSpeedBoost() {
        val previous = speedBeforeBoost ?: return
        speedBeforeBoost = null
        playerController.mediaController?.playbackParameters = previous
        zoomBadgeText = null
    }

    DisposableEffect(Unit) {
        onDispose { endSpeedBoost() }
    }
    var isDescriptionExpanded by remember { mutableStateOf(false) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSaved = uiState.isSaved
    val userVote = uiState.userVote
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showAudioTrackSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showChannelSheet by remember(track?.channelId) { mutableStateOf(false) }
    val videoDescription = uiState.videoDescription
    val channelMetadata = uiState.channelMetadata
    val activeChannelId = track?.channelId?.takeIf { it.isNotBlank() }.orEmpty()
    val isSubscribed by remember(activeChannelId) {
        viewModel.isSubscribedFlow(activeChannelId)
    }.collectAsStateWithLifecycle(initialValue = false)
    val playbackSpeed = playerState.playbackSpeed

    val cookie by viewModel.cookie.collectAsStateWithLifecycle()
    val visitorData by viewModel.visitorData.collectAsStateWithLifecycle()
    val dataSyncId by viewModel.dataSyncId.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()

    var hasResumedProgress by remember(track?.id) { mutableStateOf(false) }

    LaunchedEffect(track?.id) {
        val vid = track?.videoId ?: track?.id ?: return@LaunchedEffect
        if (vid != lastAutoResumedVideoId && !hasResumedProgress) {
            val dur = playerController.playbackTick.map { it.durationMs }.first { it > 0L }
            val livePos = playerController.mediaController?.currentPosition ?: playerController.currentPositionNow()
            if (livePos < 3000L) {
                val target = viewModel.resolveResumePosition(vid, dur)
                if (target != null) {
                    playerController.mediaController?.seekTo(target)
                }
            }
            lastAutoResumedVideoId = vid
            hasResumedProgress = true
        }
    }

    val relatedVideos = uiState.relatedVideos
    val relatedContinuation = uiState.relatedContinuation
    val isLoadingMoreRelated = uiState.isLoadingMoreRelated
    val captionTracks = uiState.captionTracks
    val selectedCaptionTrack = uiState.selectedCaptionTrack
    val subtitleCues = uiState.subtitleCues
    var showSubtitleTrackSheet by remember { mutableStateOf(false) }
    var showSubtitleCustomizerSheet by remember { mutableStateOf(false) }
    val subtitlePrefs = remember(context) { SubtitlePreferences(context) }
    val subtitleStyle by subtitlePrefs.styleFlow.collectAsStateWithLifecycle(initialValue = SubtitleStyle())

    val videoChapters = uiState.videoChapters
    var showChaptersSheet by remember { mutableStateOf(false) }
    val dataSaverActive by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val captionsLoadedForVid = uiState.captionsLoaded
    val chaptersLoadedForVid = uiState.chaptersLoaded
    val relatedRequestedForVid = uiState.relatedRequested
    val isLoadingRelated = uiState.isLoadingRelated

    LaunchedEffect(track?.id, cookie, visitorData, dataSyncId, dataSaverActive) {
        viewModel.bindTrack(track, dataSaverActive)
    }

    LaunchedEffect(showSubtitleTrackSheet, track?.id) {
        if (showSubtitleTrackSheet) viewModel.ensureCaptionsLoaded(track?.videoId ?: track?.id)
    }

    LaunchedEffect(showChaptersSheet, track?.id) {
        if (showChaptersSheet) viewModel.ensureChaptersLoaded(track?.videoId ?: track?.id)
    }

    val window = activity?.window
    val insetsController = remember(window) {
        window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            window?.let { w ->
                val attributes = w.attributes
                attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = attributes
            }
        }
    }

    DisposableEffect(isPlaying) {
        if (isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val configuration = LocalConfiguration.current
    var lastOrientation by remember { mutableIntStateOf(configuration.orientation) }
    var fullscreenByRotation by remember { mutableStateOf(false) }

    LaunchedEffect(configuration.orientation) {
        val orientation = configuration.orientation
        if (activity?.isInPictureInPictureMode == true || orientation == lastOrientation) return@LaunchedEffect
        lastOrientation = orientation
        if (isControlsLocked || configuration.smallestScreenWidthDp >= 600) return@LaunchedEffect
        if (orientation == Configuration.ORIENTATION_LANDSCAPE && !isFullscreen) {
            fullscreenByRotation = true
            isFullscreen = true
        } else if (orientation == Configuration.ORIENTATION_PORTRAIT && fullscreenByRotation) {
            isFullscreen = false
        }
    }

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            activity?.requestedOrientation = if (fullscreenByRotation) {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
            insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            fullscreenByRotation = false
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    var controlsInteractionTrigger by remember { mutableLongStateOf(0L) }
    LaunchedEffect(showControls, controlsInteractionTrigger) {
        if (showControls) {
            delay(3500)
            showControls = false
        }
    }

    LaunchedEffect(seekOverlayText, lastSeekTimeMs) {
        if (seekOverlayText != null) {
            delay(800L)
            seekOverlayText = null
            accumulatedSeekSeconds = 0
            lastSeekDirection = null
        }
    }

    LaunchedEffect(showUnlockShield) {
        if (showUnlockShield) {
            delay(3000L)
            showUnlockShield = false
        }
    }

    BackHandler(enabled = showChannelSheet) {
        showChannelSheet = false
    }
    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isFullscreen) Modifier else Modifier.statusBarsPadding())
                    .height(30.dp)
                    .pointerInput(isFullscreen) {
                        var totalDragY = 0f
                        var handled = false
                        detectDragGestures(
                            onDragStart = { totalDragY = 0f; handled = false },
                            onDrag = { change, dragAmount ->
                                if (!handled) {
                                    totalDragY += dragAmount.y
                                    if (totalDragY > 80f) {
                                        handled = true
                                        change.consume()
                                        if (isFullscreen) isFullscreen = false else onMinimizeToPip()
                                    }
                                }
                            }
                        )
                    }
                    .clickable { if (isFullscreen) showControls = !showControls else onMinimizeToPip() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
                .background(Color.Black)
                .pointerInput(isControlsLocked) {
                    if (isControlsLocked) {
                        detectTapGestures(
                            onTap = {
                                showUnlockShield = true
                            }
                        )
                    } else {
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                            onLongPress = { startSpeedBoost() },
                            onPress = {
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    endSpeedBoost()
                                }
                            },
                            onDoubleTap = { offset ->
                                val width = size.width
                                val now = System.currentTimeMillis()
                                if (offset.x < width * 0.38f) {
                                    if (lastSeekDirection == -1 && (now - lastSeekTimeMs) < 800L) {
                                        accumulatedSeekSeconds += 10
                                    } else {
                                        accumulatedSeekSeconds = 10
                                    }
                                    lastSeekDirection = -1
                                    lastSeekTimeMs = now
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val livePos = playerController.currentPositionNow()
                                    val newPos = maxOf(0L, livePos - 10000L)
                                    playerController.mediaController?.seekTo(newPos)
                                    seekOverlayText = "<< ${accumulatedSeekSeconds}s"
                                } else if (offset.x > width * 0.62f) {
                                    if (lastSeekDirection == 1 && (now - lastSeekTimeMs) < 800L) {
                                        accumulatedSeekSeconds += 10
                                    } else {
                                        accumulatedSeekSeconds = 10
                                    }
                                    lastSeekDirection = 1
                                    lastSeekTimeMs = now
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val livePos = playerController.currentPositionNow()
                                    val liveDur = playerController.playbackTick.value.durationMs
                                    val targetPos = livePos + 10000L
                                    val newPos = if (liveDur > 0L) minOf(liveDur, targetPos) else targetPos
                                    playerController.mediaController?.seekTo(newPos)
                                    seekOverlayText = ">> ${accumulatedSeekSeconds}s"
                                } else {
                                    if (playerController.mediaController?.isPlaying == true) playerController.mediaController?.pause() else playerController.mediaController?.play()
                                }
                                showControls = true
                            }
                        )
                    }
                }
                .pointerInput(isFullscreen, isControlsLocked) {
                    if (isControlsLocked) return@pointerInput
                    if (!isFullscreen) {
                        var totalDragY = 0f
                        var handled = false
                        detectDragGestures(
                            onDragStart = { totalDragY = 0f; handled = false },
                            onDrag = { change, dragAmount ->
                                if (!handled && speedBeforeBoost == null) {
                                    totalDragY += dragAmount.y
                                    if (totalDragY > 80f) {
                                        handled = true
                                        change.consume()
                                        onMinimizeToPip()
                                    } else if (totalDragY < -80f) {
                                        handled = true
                                        change.consume()
                                        isFullscreen = true
                                    }
                                }
                            }
                        )
                    } else {
                        awaitEachGesture {
                            var isBrightness = false
                            var isVolume = false
                            var totalZoom = 1f
                            var volumeDragAccum = 0f
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val width = size.width
                            if (down.position.x < width / 2) {
                                isBrightness = true
                                isVolume = false
                            } else {
                                isVolume = true
                                isBrightness = false
                            }
                            do {
                                val event = awaitPointerEvent()
                                val pointers = event.changes
                                if (pointers.size >= 2) {
                                    val zoom = event.calculateZoom()
                                    totalZoom *= zoom
                                    if (totalZoom > 1.12f) {
                                        setResizeModeWithFeedback(AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
                                        totalZoom = 1f
                                    } else if (totalZoom < 0.88f) {
                                        setResizeModeWithFeedback(AspectRatioFrameLayout.RESIZE_MODE_FIT)
                                        totalZoom = 1f
                                    }
                                    pointers.forEach { it.consume() }
                                } else if (pointers.size == 1) {
                                    val change = pointers.first()
                                    val dragY = change.position.y - change.previousPosition.y
                                    if (speedBeforeBoost == null && kotlin.math.abs(dragY) > 2f) {
                                        change.consume()
                                        if (isBrightness) {
                                            window?.let {
                                                val attributes = it.attributes
                                                val base = attributes.screenBrightness.takeIf { b -> b >= 0f } ?: 0.5f
                                                val newBrightness = (base - dragY / 1000f).coerceIn(0.01f, 1f)
                                                attributes.screenBrightness = newBrightness
                                                it.attributes = attributes
                                            }
                                        } else if (isVolume && audioManager != null) {
                                            volumeDragAccum += dragY
                                            val steps = (volumeDragAccum / 40f).toInt()
                                            if (steps != 0) {
                                                volumeDragAccum -= steps * 40f
                                                val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                                val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                val newVolume = (currentVolume - steps).coerceIn(0, maxVolume)
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0)
                                            }
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                }
        ) {
            val controller by playerController.mediaControllerFlow.collectAsStateWithLifecycle()
            var renderedMediaId by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(track?.id) {
                val targetId = track?.id
                if (targetId == null || renderedMediaId != targetId) {
                    val alreadyReady = controller != null &&
                        controller?.playbackState == Player.STATE_READY &&
                        controller?.currentMediaItem?.mediaId == targetId
                    renderedMediaId = if (alreadyReady) targetId else null
                }
            }

            DisposableEffect(controller, attachVideoSurface, track?.id) {
                val mc = controller
                if (mc != null && attachVideoSurface &&
                    mc.playbackState == Player.STATE_READY &&
                    mc.currentMediaItem?.mediaId == track?.id
                ) {
                    renderedMediaId = track?.id
                }
                val listener = object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        renderedMediaId = mc?.currentMediaItem?.mediaId
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && attachVideoSurface) {
                            val activeId = mc?.currentMediaItem?.mediaId
                            if (activeId != null && activeId == track?.id) {
                                renderedMediaId = activeId
                            }
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (mediaItem?.mediaId != renderedMediaId) {
                            renderedMediaId = null
                        }
                    }
                }
                mc?.addListener(listener)
                onDispose {
                    mc?.removeListener(listener)
                }
            }

            val isSwitchingVideo = track?.id != null && renderedMediaId != track.id

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = videoResizeMode
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setKeepContentOnPlayerReset(false)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        player = if (attachVideoSurface) playerController.mediaController else null
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    val targetPlayer = if (attachVideoSurface) controller else null
                    if (view.player != targetPlayer) {
                        view.player = targetPlayer
                    }
                    if (view.resizeMode != videoResizeMode) {
                        view.resizeMode = videoResizeMode
                    }
                },
                onRelease = { view ->
                    if (view.player != null) view.player = null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInWindow()
                        (activity as? MainActivity)?.pipSourceRect?.value = android.graphics.Rect(
                            bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt()
                        )
                    }
            )

            if (isSwitchingVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    if (track?.artworkUrl != null) {
                        AsyncImage(
                            model = com.example.tsuki.ui.components.rememberListImageModel(track.artworkUrl),
                            contentDescription = null,
                            contentScale = if (videoResizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = zoomBadgeText != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = fadeOut() + scaleOut(targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                        .padding(top = 16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.82f),
                        contentColor = Color.White,
                        tonalElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (videoResizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) Icons.Rounded.ZoomOutMap else Icons.Rounded.FitScreen,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = zoomBadgeText.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }

                if (showControls) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        IconButton(
                            onClick = {
                                if (isFullscreen) isFullscreen = false else onMinimizeToPip()
                            },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                                .padding(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.vid_minimize),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    isControlsLocked = true
                                    showControls = false
                                    showUnlockShield = false
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Bloquear",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            if (isFullscreen) {
                                IconButton(
                                    onClick = {
                                        val nextMode = if (videoResizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        } else {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                        setResizeModeWithFeedback(nextMode)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (videoResizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) Icons.Rounded.ZoomOutMap else Icons.Rounded.FitScreen,
                                        contentDescription = stringResource(R.string.vid_aspect_ratio),
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showSettingsSheet = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.vid_settings),
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = { isFullscreen = !isFullscreen }
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = stringResource(R.string.vid_fullscreen),
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        if (isBuffering || isSwitchingVideo) {
                            LoadingIndicator(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(56.dp),
                                color = Color.White
                            )
                        } else {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(24.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val newPos = (playerController.currentPositionNow() - 10000L).coerceAtLeast(0L)
                                        playerController.mediaController?.seekTo(newPos)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FastRewind,
                                        contentDescription = stringResource(R.string.vid_back10),
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                M3MorphingPlayPauseButton(
                                    isPlaying = isPlaying,
                                    isBuffering = isBuffering,
                                    onClick = {
                                        if (isPlaying) {
                                            playerController.mediaController?.pause()
                                        } else {
                                            playerController.mediaController?.play()
                                        }
                                    },
                                    size = 72.dp,
                                    iconSize = 38.dp,
                                    containerColor = Color.Black.copy(alpha = 0.65f),
                                    contentColor = Color.White
                                )

                                IconButton(
                                    onClick = {
                                        val liveDur = playerController.playbackTick.value.durationMs
                                        val targetPos = playerController.currentPositionNow() + 10000L
                                        val newPos = if (liveDur > 0L) targetPos.coerceAtMost(liveDur) else targetPos
                                        playerController.mediaController?.seekTo(newPos)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FastForward,
                                        contentDescription = stringResource(R.string.vid_forward10),
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }

                        VideoSeekBarRow(
                            playerController = playerController,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            playbackSpeed = if (speedBeforeBoost != null) 2f else playbackSpeed,
                            chapters = videoChapters,
                            onScrubChapter = { title ->
                                zoomBadgeJob?.cancel()
                                zoomBadgeText = title
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                if ((isBuffering || isSwitchingVideo) && playerState.errorMessage == null && !showControls) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(40.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeWidth = 3.5.dp,
                            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }
                }

                val activeErrorMessage = playerState.errorMessage
                if (activeErrorMessage != null && !isBuffering) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.82f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = activeErrorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                            FilledTonalButton(
                                onClick = { playerController.retryCurrentTrack() }
                            ) {
                                Text("Reintentar")
                            }
                        }
                    }
                }

                VideoDoubleTapSeekOverlay(
                    text = seekOverlayText,
                    modifier = Modifier.fillMaxSize()
                )

                if (isControlsLocked) {
                    VideoLockShield(
                        visible = showUnlockShield,
                        onUnlock = {
                            isControlsLocked = false
                            showUnlockShield = false
                            showControls = true
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                            .padding(top = 24.dp)
                    )
                }

                if (subtitleCues.isNotEmpty()) {
                    VideoSubtitlesLiveSlot(
                        cues = subtitleCues,
                        playerController = playerController,
                        style = subtitleStyle,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = if (showControls) 88.dp else 24.dp)
                    )
                }

                val activeVid = track?.videoId ?: track?.id ?: ""
                if (activeVid.isNotBlank()) {
                    WatchProgressSaveEffect(
                        videoId = activeVid,
                        isPlaying = isPlaying,
                        currentPositionMs = { playerController.currentPositionNow() },
                        durationMs = { playerController.playbackTick.value.durationMs },
                        store = viewModel.watchProgressStore
                    )
                }
            }
        }

        if (!isFullscreen) {
            val currentVid = track?.videoId ?: track?.id
            val displayList = androidx.compose.runtime.remember(relatedVideos, currentVid) {
                relatedVideos
                    .filter { currentVid.isNullOrBlank() || (it.videoId ?: it.id) != currentVid }
                    .distinctBy { it.videoId ?: it.id }
            }
            val listState = rememberLazyListState()
            LaunchedEffect(track?.id) {
                listState.scrollToItem(0)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Text(
                            text = track?.title ?: "",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                lineHeight = 26.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val viewInfo = buildString {
                                track?.viewCountText?.takeIf { it.isNotBlank() }?.let { append(it) }
                                track?.publishedTimeText?.takeIf { it.isNotBlank() }?.let { pub ->
                                    if (isNotEmpty()) append(" • ")
                                    append(pub)
                                }
                            }
                            Text(
                                text = viewInfo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isDescriptionExpanded) stringResource(R.string.vid_show_less) else stringResource(R.string.vid_show_more),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clickable { isDescriptionExpanded = !isDescriptionExpanded }
                            )
                        }

                        val effectiveDescription = videoDescription ?: track?.descriptionText
                        if (isDescriptionExpanded && !effectiveDescription.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = effectiveDescription,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !track?.channelId.isNullOrBlank()) { showChannelSheet = true }
                            ) {
                                com.example.tsuki.ui.components.ChannelAvatar(
                                    avatarUrl = track?.channelThumbnailUrl?.takeIf { it.isNotBlank() }
                                        ?: channelMetadata?.avatarUrl?.takeIf { it.isNotBlank() },
                                    channelName = channelMetadata?.title?.takeIf { it.isNotBlank() } ?: track?.artist,
                                    size = 42.dp,
                                    excludeArtworkUrl = track?.artworkUrl
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = channelMetadata?.title?.takeIf { it.isNotBlank() }
                                            ?: track?.artist
                                            ?: stringResource(R.string.common_channel),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = channelMetadata?.subscriberText
                                            ?: track?.subscriberCountText?.takeUnless {
                                                it.contains("visualización", true) || it.contains("vistas", true) || it.contains("view", true)
                                            }
                                            ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            val subSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val subPressed by subSource.collectIsPressedAsState()
                            val subScale by animateFloatAsState(
                                targetValue = if (subPressed) 0.94f else 1f,
                                animationSpec = androidx.compose.animation.core.spring(
                                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                                ),
                                label = "SubButtonScale"
                            )

                            Surface(
                                onClick = {
                                    if (activeChannelId.isBlank()) {
                                        Toast.makeText(context, context.getString(R.string.toast_channel_unavailable), Toast.LENGTH_SHORT).show()
                                    } else {
                                        val nextSub = !isSubscribed
                                        val chName = track?.artist?.ifBlank { "Canal" } ?: "Canal"
                                        val chThumb = track?.channelThumbnailUrl?.takeIf { it.isNotBlank() }
                                            ?: channelMetadata?.avatarUrl?.takeIf { it.isNotBlank() }
                                            ?: ""
                                        viewModel.toggleSubscription(activeChannelId, chName, chThumb, nextSub) { ok ->
                                            Toast.makeText(
                                                context,
                                                if (!ok) "Error al sincronizar suscripción"
                                                else if (nextSub) context.getString(R.string.vid_subscribed_to, chName)
                                                else context.getString(R.string.vid_unsubscribed),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                interactionSource = subSource,
                                shape = RoundedCornerShape(50),
                                color = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .height(48.dp)
                                    .graphicsLayer {
                                        scaleX = subScale
                                        scaleY = subScale
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    if (isSubscribed) {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.vid_subscribed),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.vid_subscribe),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val baseLikes = activeDislikesData?.likes ?: 0L
                                        val displayedLikes = if (userVote == "LIKED") baseLikes + 1 else baseLikes

                                        val likeSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                        val likePressed by likeSource.collectIsPressedAsState()
                                        val likeScale by animateFloatAsState(
                                            targetValue = if (likePressed) 0.94f else 1f,
                                            animationSpec = androidx.compose.animation.core.spring(
                                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                                stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                                            ),
                                            label = "LikeScale"
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .graphicsLayer {
                                                    scaleX = likeScale
                                                    scaleY = likeScale
                                                }
                                                .clickable(
                                                    interactionSource = likeSource,
                                                    indication = ripple(),
                                                    onClick = {
                                                        val vid = track?.videoId ?: track?.id ?: return@clickable
                                                        viewModel.voteVideo(
                                                            videoId = vid,
                                                            voteType = "LIKED",
                                                            onRequireAuth = { Toast.makeText(context, context.getString(R.string.toast_sign_in_like_yt), Toast.LENGTH_SHORT).show() },
                                                            onFailed = { Toast.makeText(context, context.getString(R.string.toast_like_update_failed), Toast.LENGTH_SHORT).show() }
                                                        )
                                                    }
                                                )
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (userVote == "LIKED") Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = if (userVote == "LIKED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = formatCount(displayedLikes),
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (userVote == "LIKED") FontWeight.Bold else FontWeight.Medium),
                                                color = if (userVote == "LIKED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(20.dp)
                                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        )

                                        val baseDislikes = activeDislikesData?.dislikes ?: 0L
                                        val displayedDislikes = if (userVote == "DISLIKED") baseDislikes + 1 else baseDislikes

                                        val dislikeSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                        val dislikePressed by dislikeSource.collectIsPressedAsState()
                                        val dislikeScale by animateFloatAsState(
                                            targetValue = if (dislikePressed) 0.94f else 1f,
                                            animationSpec = androidx.compose.animation.core.spring(
                                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                                stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                                            ),
                                            label = "DislikeScale"
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .graphicsLayer {
                                                    scaleX = dislikeScale
                                                    scaleY = dislikeScale
                                                }
                                                .clickable(
                                                    interactionSource = dislikeSource,
                                                    indication = ripple(),
                                                    onClick = {
                                                        val vid = track?.videoId ?: track?.id ?: return@clickable
                                                        viewModel.voteVideo(
                                                            videoId = vid,
                                                            voteType = "DISLIKED",
                                                            onRequireAuth = { Toast.makeText(context, context.getString(R.string.toast_sign_in_vote_yt), Toast.LENGTH_SHORT).show() },
                                                            onFailed = { Toast.makeText(context, context.getString(R.string.toast_vote_failed), Toast.LENGTH_SHORT).show() }
                                                        )
                                                    }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (userVote == "DISLIKED") Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = if (userVote == "DISLIKED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (displayedDislikes > 0) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = formatCount(displayedDislikes),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (userVote == "DISLIKED") FontWeight.Bold else FontWeight.Medium),
                                                    color = if (userVote == "DISLIKED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                ActionChip(
                                    icon = Icons.Rounded.SkipNext,
                                    label = stringResource(R.string.common_next),
                                    onClick = { playerController.playNext() }
                                )
                            }

                            item {
                                ActionChip(
                                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    label = stringResource(R.string.pld_add_queue),
                                    onClick = {
                                        track?.let { t ->
                                            playerController.addToQueue(t)
                                            Toast.makeText(context, context.getString(R.string.pld_added), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }

                            item {
                                ActionChip(
                                    icon = Icons.Rounded.Radio,
                                    label = stringResource(R.string.player_radio),
                                    onClick = {
                                        track?.let { t ->
                                            playerController.startRadio(t, asVideo = true)
                                            Toast.makeText(context, context.getString(R.string.pld_starting_radio), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }

                            item {
                                ActionChip(
                                    icon = Icons.Rounded.Tune,
                                    label = stringResource(R.string.vid_quality_chip, playerState.selectedQuality),
                                    tint = if (playerState.selectedQuality != "Auto") MaterialTheme.colorScheme.primary else null,
                                    onClick = { showQualitySheet = true }
                                )
                            }

                            item {
                                ActionChip(
                                    icon = Icons.Outlined.Headphones,
                                    label = playerState.selectedAudioTrack?.let { stringResource(R.string.vid_audio_chip, it) } ?: stringResource(R.string.vid_audio_track),
                                    tint = if (playerState.availableAudioTracks.size > 1) MaterialTheme.colorScheme.primary else null,
                                    onClick = { showAudioTrackSheet = true }
                                )
                            }

                            if (videoChapters.isNotEmpty() || (dataSaverActive && !chaptersLoadedForVid)) {
                                item {
                                    ActionChip(
                                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                        label = if (videoChapters.isNotEmpty()) "Capítulos (${videoChapters.size})" else "Capítulos",
                                        onClick = { showChaptersSheet = true }
                                    )
                                }
                            }

                            if (captionTracks.isNotEmpty() || (dataSaverActive && !captionsLoadedForVid)) {
                                item {
                                    ActionChip(
                                        icon = Icons.Outlined.ClosedCaption,
                                        label = selectedCaptionTrack?.label ?: "Subtítulos",
                                        isSelected = selectedCaptionTrack != null,
                                        onClick = { showSubtitleTrackSheet = true }
                                    )
                                }
                            }

                            item {
                                ActionChip(
                                    icon = if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                    label = if (isSaved) stringResource(R.string.vid_saved) else stringResource(R.string.vid_save),
                                    tint = if (isSaved) MaterialTheme.colorScheme.primary else null,
                                    onClick = {
                                        track?.let { t ->
                                            viewModel.toggleSaved(t) { added ->
                                                Toast.makeText(
                                                    context,
                                                    if (added) context.getString(R.string.vid_saved_fav) else context.getString(R.string.vid_removed_fav),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                )
                            }

                            item {
                                val trackVid = track?.videoId ?: track?.id
                                val isDownloaded = remember(trackVid, offlineTracks) {
                                    trackVid != null && (offlineTracks.any { (it.videoId ?: it.id) == trackVid } ||
                                        playerController.downloadEngine.isDownloaded(trackVid))
                                }
                                ActionChip(
                                    icon = if (isDownloaded) Icons.Outlined.DownloadDone else Icons.Outlined.Download,
                                    label = if (isDownloaded) stringResource(R.string.pld_downloaded) else stringResource(R.string.common_download),
                                    onClick = {
                                        val targetTrack = track ?: return@ActionChip
                                        val vid = targetTrack.videoId ?: targetTrack.id
                                        if (isDownloaded) {
                                            playerController.scope.launch(Dispatchers.IO) {
                                                playerController.downloadEngine.deleteDownloadedTrack(vid)
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(context, context.getString(R.string.vid_video_removed), Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            return@ActionChip
                                        }
                                        Toast.makeText(context, context.getString(R.string.vid_dl_start), Toast.LENGTH_SHORT).show()
                                        playerController.scope.launch(Dispatchers.IO) {
                                            val res = playerController.downloadEngine.downloadVideo(targetTrack)
                                            if (res != null) {
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(context, context.getString(R.string.vid_dl_done), Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            item {
                                ActionChip(
                                    icon = Icons.Outlined.Headphones,
                                    label = stringResource(R.string.vid_audio_only),
                                    onClick = {
                                        playerController.setPlayerMode(PlayerMode.AudioOnly)
                                        Toast.makeText(context, context.getString(R.string.vid_audio_only_switch), Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }

                            item {
                                ActionChip(
                                    icon = Icons.Outlined.Share,
                                    label = stringResource(R.string.common_share),
                                    onClick = {
                                        val videoId = track?.videoId ?: track?.id ?: ""
                                        val posSec = playerController.currentPositionNow() / 1000L
                                        val shareUrl = if (posSec > 2L) "https://youtu.be/$videoId?t=$posSec" else "https://youtu.be/$videoId"
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_TEXT, shareUrl)
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.player_share_chooser)))
                                    }
                                )
                            }
                        }

                        if (activeSponsorSegments.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.height(28.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.vid_sponsorblock_segments, activeSponsorSegments.size),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCommentsSheet = true }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = stringResource(R.string.vid_comments),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.vid_add_comment),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (dataSaverActive && displayList.isEmpty() && !relatedRequestedForVid) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingRelated) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.loadRelatedOnDemand(track) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Cargar vídeos relacionados")
                                }
                            }
                        }
                    }
                } else if (!dataSaverActive && isLoadingRelated && displayList.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = displayList,
                    key = { index, itemTrack -> "${itemTrack.id}_$index" },
                    contentType = { _, _ -> "related_video" }
                ) { _, itemTrack ->
                    RelatedVideoCard(
                        video = itemTrack,
                        onClick = {
                            playerController.playWithRadio(itemTrack, playAsVideo = true)
                        }
                    )
                }

                if (relatedContinuation != null && displayList.isNotEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMoreRelated) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.loadMoreRelated(track) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Cargar más vídeos")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCommentsSheet) {
        val vid = (track?.videoId ?: track?.id).orEmpty()
        VideoCommentsSheet(
            videoId = vid,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            activeAccount = activeAccount,
            onSeekTo = { pos -> playerController.seekTo(pos) },
            onDismiss = { showCommentsSheet = false }
        )
    }

    if (showChannelSheet && !track?.channelId.isNullOrBlank()) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            com.example.tsuki.ui.screens.ChannelScreen(
                channelId = track?.channelId ?: "",
                channelName = channelMetadata?.title ?: track?.artist,
                subscriberText = channelMetadata?.subscriberText,
                avatarUrl = channelMetadata?.avatarUrl?.takeIf { it.isNotBlank() }
                    ?: track?.channelThumbnailUrl?.takeIf { it.isNotBlank() },
                onPlayVideo = { video, queue ->
                    playerController.playQueue(queue, queue.indexOf(video).coerceAtLeast(0), true)
                },
                onPlayPlaylistTrack = { video, queue, title ->
                    playerController.playQueue(queue, queue.indexOf(video).coerceAtLeast(0), playAsVideo = true, queueTitle = title)
                    showChannelSheet = false
                },
                onBack = { showChannelSheet = false }
            )
        }
    }

    LaunchedEffect(showQualitySheet, showAudioTrackSheet) {
        if ((showQualitySheet && playerState.availableQualities.isEmpty()) ||
            (showAudioTrackSheet && playerState.availableAudioTracks.isEmpty())
        ) {
            playerController.refreshQualities()
        }
    }

    if (showQualitySheet) {
        VideoQualitySheet(
            playerState = playerState,
            playerController = playerController,
            onDismiss = { showQualitySheet = false }
        )
    }

    if (showAudioTrackSheet) {
        VideoAudioTrackSheet(
            playerState = playerState,
            playerController = playerController,
            onDismiss = { showAudioTrackSheet = false }
        )
    }

    if (showSettingsSheet) {
        VideoSettingsSheet(
            playerState = playerState,
            playerController = playerController,
            playbackSpeed = playbackSpeed,
            videoResizeMode = videoResizeMode,
            captionTracks = captionTracks,
            selectedCaptionTrack = selectedCaptionTrack,
            setResizeModeWithFeedback = ::setResizeModeWithFeedback,
            onOpenQuality = { showQualitySheet = true },
            onOpenAudioTrack = { showAudioTrackSheet = true },
            onOpenSubtitles = { showSubtitleTrackSheet = true },
            onEnterSystemPip = onEnterSystemPip,
            onDismiss = { showSettingsSheet = false }
        )
    }
    if (showChaptersSheet) {
        val activeChapterStartMs by remember(playerController, videoChapters) {
            playerController.playbackTick
                .map { tick ->
                    val positionSec = tick.positionMs / 1000L
                    (videoChapters.lastOrNull { positionSec >= it.startTimeSeconds }?.startTimeSeconds ?: -1) * 1000L
                }
                .distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = -1000L)
        VideoChaptersSheet(
            chapters = videoChapters,
            currentPositionMs = activeChapterStartMs,
            onSeekTo = { posMs ->
                playerController.mediaController?.seekTo(posMs)
            },
            onDismiss = { showChaptersSheet = false }
        )
    }

    if (showSubtitleTrackSheet) {
        VideoSubtitleTrackSheet(
            tracks = captionTracks,
            selectedTrack = selectedCaptionTrack,
            onSelectTrack = { viewModel.selectCaptionTrack(it) },
            onOpenCustomizer = { showSubtitleCustomizerSheet = true },
            onDismiss = { showSubtitleTrackSheet = false }
        )
    }

    if (showSubtitleCustomizerSheet) {
        SubtitleCustomizer(
            onDismiss = { showSubtitleCustomizerSheet = false }
        )
    }
}

