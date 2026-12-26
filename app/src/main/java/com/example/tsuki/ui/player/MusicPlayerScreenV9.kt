package com.example.tsuki.ui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.tsuki.R
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import coil3.compose.AsyncImage
import com.example.tsuki.ui.components.AddToPlaylistSheet
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.TagSongSheet
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.AudioStreamChoice
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.audio.AudioOutputDevice
import com.example.tsuki.playback.audio.AudioOutputKind
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.playback.audio.rememberAudioOutputDevice
import com.example.tsuki.ui.theme.PlayerColorManager
import com.example.tsuki.ui.theme.extractPlayerColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MIX_PREPARING_MS = 8_000L

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun MusicPlayerScreenV9(
    track: MediaTrack?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    playerController: PlayerController,
    onDismiss: () -> Unit,
    windowSizeClass: WindowSizeClass? = null,
    modifier: Modifier = Modifier,
    silkArtworkState: SilkArtworkState = rememberSilkArtworkState(track?.artworkUrl),
    playerCustomization: PlayerCustomizationConfig? = null,
    viewModel: com.example.tsuki.ui.viewmodels.MusicPlayerViewModel = org.koin.compose.viewmodel.koinViewModel()
) {
    if (track == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialDominant = MaterialTheme.colorScheme.surfaceContainerHigh
    val initialAccent = MaterialTheme.colorScheme.primary
    var dominantColor by remember { mutableStateOf(initialDominant) }
    var accentColor by remember { mutableStateOf(initialAccent) }
    val animatedDominantColor by androidx.compose.animation.animateColorAsState(
        targetValue = dominantColor,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsSlow(),
        label = "playerDominantColor"
    )
    val animatedAccentColor by androidx.compose.animation.animateColorAsState(
        targetValue = accentColor,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsSlow(),
        label = "playerAccentColor"
    )
    var backdropPalette by remember {
        mutableStateOf(
            com.example.tsuki.ui.theme.PlayerBackdropPalette(
                initialDominant,
                initialAccent,
                initialDominant,
                initialDominant
            )
        )
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isStageFullscreen by remember { mutableStateOf(false) }
    val isLyricsOpen = selectedTab == 1
    val artworkHandoff = LocalPlayerArtworkHandoff.current
    SideEffect {
        artworkHandoff?.targetUrl = track.artworkUrl
        artworkHandoff?.targetIsMini = selectedTab != 0
    }
    BackHandler(enabled = selectedTab != 0) {
        when (resolvePlayerStageBackAction(selectedTab, isStageFullscreen)) {
            PlayerStageBackAction.EXIT_FULLSCREEN -> isStageFullscreen = false
            PlayerStageBackAction.RETURN_TO_ARTWORK -> selectedTab = 0
            PlayerStageBackAction.NONE -> Unit
        }
    }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var showSoundSheet by remember { mutableStateOf(false) }
    var showStatsSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    val preferredAudioOutput by viewModel.preferredAudioOutput.collectAsStateWithLifecycle()
    val audioOutputDevice = rememberAudioOutputDevice(preferred = preferredAudioOutput)
    val castState by playerController.castState.collectAsStateWithLifecycle()
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    var showShareCard by remember { mutableStateOf(false) }
    val shareGraphicsLayer = rememberGraphicsLayer()
    var showAodMode by remember { mutableStateOf(false) }
    val collectedPlayerCustom by context.playerCustomizationFlow.collectAsStateWithLifecycle(
        initialValue = playerCustomization ?: PlayerCustomizationConfig()
    )
    val playerCustom = playerCustomization ?: collectedPlayerCustom
    val dataSaverActive by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val effectiveAnimatedArtwork = playerCustom.animatedArtworkEnabled && !dataSaverActive
    val crossfadeVisualState by playerController.crossfadeVisualState.collectAsStateWithLifecycle()
    val mixing = crossfadeVisualState as? com.example.tsuki.playback.CrossfadeVisualState.Mixing
    var relayedGeneration by remember { mutableStateOf(-1L) }
    val armedMix = crossfadeVisualState as? com.example.tsuki.playback.CrossfadeVisualState.Armed
    val preparingMix by androidx.compose.runtime.produceState(false, armedMix) {
        value = false
        val startFraction = armedMix?.mixStartFraction ?: return@produceState
        playerController.playbackTick.collect { tick ->
            value = tick.durationMs > 0L && startFraction * tick.durationMs - tick.positionMs <= MIX_PREPARING_MS
        }
    }
    LaunchedEffect(mixing?.generation) {
        val active = mixing ?: return@LaunchedEffect
        val (leadMs, windowMs) = resolveCrossfadeRevealWindow(active.durationMs)
        val relayAt = active.mixStartedElapsedMs + leadMs + windowMs / 2
        kotlinx.coroutines.delay((relayAt - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        relayedGeneration = active.generation
    }
    val shownTrack = mixing?.takeIf { it.generation == relayedGeneration }?.incomingTrack ?: track
    val nowPlayingStyle = playerCustom.nowPlayingStyle
    val playerBackgroundStyle = playerCustom.backgroundStyle
    var showTrackMenu by remember { mutableStateOf(false) }
    val trackUiState by viewModel.trackState.collectAsStateWithLifecycle()
    val isFavorite = trackUiState.isFavorite
    val isDownloaded = trackUiState.isDownloaded
    val isDownloading = trackUiState.isDownloading
    val downloadProgress = trackUiState.downloadProgress
    val controllerState by playerController.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(shownTrack.id, shownTrack.videoId) {
        viewModel.bindTrack(shownTrack)
    }
    LaunchedEffect(track.id, controllerState.queueIndex, controllerState.queue.size, dataSaverActive) {
        if (dataSaverActive) return@LaunchedEffect
        val queue = controllerState.queue
        val idx = controllerState.queueIndex
        val neighbors = listOfNotNull(
            queue.getOrNull(idx + 1)?.artworkUrl,
            queue.getOrNull(idx - 1)?.artworkUrl
        ).distinct()
        if (neighbors.isNotEmpty()) {
            val loader = coil3.SingletonImageLoader.get(context)
            neighbors.forEach { neighborUrl ->
                val primaryUrl = com.example.tsuki.ui.components.artworkCandidateUrls(neighborUrl).firstOrNull() ?: neighborUrl
                loader.enqueue(
                    com.example.tsuki.ui.components.buildHiResImageRequest(
                        context = context,
                        url = primaryUrl,
                        compact = false,
                        crossfadeMs = 0
                    )
                )
            }
        }
    }

    val toggleFavorite: () -> Unit = {
        viewModel.toggleFavorite(shownTrack) { outcome ->
            val msgRes = when (outcome) {
                com.example.tsuki.ui.viewmodels.FavoriteSyncOutcome.YT_ADDED -> R.string.player_yt_added
                com.example.tsuki.ui.viewmodels.FavoriteSyncOutcome.YT_REMOVED -> R.string.player_yt_removed
                com.example.tsuki.ui.viewmodels.FavoriteSyncOutcome.LOCAL_ONLY_FALLBACK -> R.string.player_local_only
                com.example.tsuki.ui.viewmodels.FavoriteSyncOutcome.LOCAL_ADDED -> R.string.player_local_added
                com.example.tsuki.ui.viewmodels.FavoriteSyncOutcome.LOCAL_REMOVED -> R.string.player_local_removed
            }
            android.widget.Toast.makeText(context, context.getString(msgRes), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val shareTrackText: () -> Unit = {
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                android.content.Intent.EXTRA_TEXT,
                "${track.title} • ${track.artist}\nhttps://music.youtube.com/watch?v=${track.videoId ?: track.id}"
            )
        }
        context.startActivity(android.content.Intent.createChooser(sendIntent, context.getString(R.string.player_share_chooser)))
    }
    val shareTrack: () -> Unit = { showShareCard = true }
    var shareCardBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var shareDialogWindow by remember { mutableStateOf<android.view.Window?>(null) }
    val shareScrollState = rememberScrollState()
    val saveAndShareBitmap: (android.graphics.Bitmap) -> Unit = { bitmap ->
        viewModel.saveShareCardBitmap(bitmap) { uri ->
            if (uri != null) {
                val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(android.content.Intent.createChooser(sendIntent, context.getString(R.string.player_share_chooser)))
            } else {
                android.widget.Toast.makeText(context, context.getString(R.string.player_image_fail), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val shareCardImage: () -> Unit = {
        val bounds = shareCardBounds
        val window = shareDialogWindow
        if (window != null && bounds != null && android.os.Build.VERSION.SDK_INT >= 26) {
            scope.launch {
                shareScrollState.scrollTo(0)
                kotlinx.coroutines.delay(120)
                val fresh = shareCardBounds
                if (fresh == null) return@launch
                val width = fresh.width.toInt().coerceAtLeast(1)
                val height = fresh.height.toInt().coerceAtLeast(1)
                val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                val copyRect = android.graphics.Rect(
                    fresh.left.toInt(), fresh.top.toInt(), fresh.right.toInt(), fresh.bottom.toInt()
                )
                android.view.PixelCopy.request(
                    window,
                    copyRect,
                    bitmap,
                    { result ->
                        if (result == android.view.PixelCopy.SUCCESS) {
                            showShareCard = false
                            saveAndShareBitmap(bitmap)
                        } else {
                            android.widget.Toast.makeText(context, context.getString(R.string.player_image_fail), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    android.os.Handler(android.os.Looper.getMainLooper())
                )
            }
        } else {
            scope.launch {
                val bitmap = shareGraphicsLayer.toImageBitmap().asAndroidBitmap()
                showShareCard = false
                saveAndShareBitmap(bitmap)
            }
        }
    }

    val downloadTrack: () -> Unit = {
        viewModel.toggleDownload(shownTrack) { outcome ->
            val msgRes = when (outcome) {
                com.example.tsuki.ui.viewmodels.DownloadActionOutcome.REMOVED -> R.string.player_dl_removed
                com.example.tsuki.ui.viewmodels.DownloadActionOutcome.ALREADY_EXISTS -> R.string.player_dl_exists
                com.example.tsuki.ui.viewmodels.DownloadActionOutcome.SAVED -> R.string.player_dl_saved
                com.example.tsuki.ui.viewmodels.DownloadActionOutcome.FAILED -> R.string.player_dl_fail
            }
            android.widget.Toast.makeText(context, context.getString(msgRes), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val themeBackgroundForContrast = MaterialTheme.colorScheme.background
    LaunchedEffect(track.artworkUrl, themeBackgroundForContrast, mixing?.generation) {
        fun show(colors: com.example.tsuki.ui.theme.PlayerColors) {
            dominantColor = colors.dominant
            backdropPalette = colors.backdrop
            accentColor = com.example.tsuki.ui.theme.ensureContrastAgainst(
                foreground = colors.accent,
                background = themeBackgroundForContrast,
                minRatio = 3.2f
            )
        }
        val outgoing = PlayerColorManager.getOrExtract(context, track.artworkUrl)
        show(outgoing)
        val active = mixing ?: return@LaunchedEffect
        val incomingArtwork = active.incomingTrack.artworkUrl
        if (incomingArtwork.isNullOrBlank() || incomingArtwork == track.artworkUrl) return@LaunchedEffect
        val incoming = PlayerColorManager.getOrExtract(context, incomingArtwork, publish = false)
        while (true) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - active.mixStartedElapsedMs
            val progress = (elapsed.toFloat() / active.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            show(com.example.tsuki.ui.theme.lerpPlayerColors(outgoing, incoming, progress))
            if (progress >= 1f) break
            kotlinx.coroutines.delay(200L)
        }
    }

    val nowPlayingState = remember(
        track,
        isPlaying,
        isBuffering,
        shuffleEnabled,
        repeatMode,
        controllerState.playbackSpeed,
        dominantColor,
        accentColor,
        selectedTab,
        isFavorite,
        isDownloaded,
        isDownloading,
        downloadProgress,
        controllerState.sleepTimerActive,
        controllerState.availableAudioStreams,
        controllerState.selectedAudioCodec,
        controllerState.selectedAudioBitrate
    ) {
        NowPlayingState(
            track = track,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            currentPosition = 0L,
            duration = 0L,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            playbackSpeed = controllerState.playbackSpeed,
            dominantColor = dominantColor,
            accentColor = accentColor,
            selectedTab = selectedTab,
            isFavorite = isFavorite,
            isDownloaded = isDownloaded,
            isDownloading = isDownloading,
            downloadProgress = downloadProgress,
            sleepTimerActive = controllerState.sleepTimerActive,
            availableAudioStreams = controllerState.availableAudioStreams,
            selectedAudioCodec = controllerState.selectedAudioCodec,
            selectedAudioBitrate = controllerState.selectedAudioBitrate
        )
    }

    val nowPlayingActions = remember(
        track,
        playerController,
        toggleFavorite,
        downloadTrack,
        shareTrack,
        onDismiss
    ) {
        NowPlayingActions(
            onToggleFavorite = toggleFavorite,
            onAddToPlaylist = { showAddToPlaylist = true },
            onSeek = { playerController.seekTo(it) },
            onPrevious = { playerController.playPrevious() },
            onPlayPause = { playerController.togglePlayPause() },
            onNext = { playerController.playNext() },
            onToggleShuffle = { playerController.toggleShuffle() },
            onToggleRepeat = { playerController.toggleRepeat() },
            onSound = { showSoundSheet = true },
            onShare = shareTrack,
            onDownload = downloadTrack,
            onSelectStream = { playerController.selectAudioStream(it) },
            onDismiss = onDismiss,
            onTabChange = {
                selectedTab = it
                if (it == 0) isStageFullscreen = false
            },
            onShowEqualizer = { showEqualizerDialog = true },
            onShowAod = { showAodMode = true },
            onShowTagSheet = { showTagSheet = true }
        )
    }

    val isExpandedWidth = windowSizeClass?.widthSizeClass == WindowWidthSizeClass.Expanded

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val useTwoPane = isExpandedWidth || isLandscape
        val isCompactHeightLandscape = useTwoPane && maxHeight < 500.dp
        val isAodActive = showAodMode || nowPlayingStyle == NowPlayingStyle.AOD
        val artworkPresentation = resolvePlayerArtworkPresentation(
            nowPlayingStyle = nowPlayingStyle,
            artworkStyle = playerCustom.artworkStyle,
            useTwoPane = useTwoPane
        )
        val artworkSwipeState = remember { PlayerArtworkSwipeState() }
        val nextTrackArtworkUrl = controllerState.queue.getOrNull(controllerState.queueIndex + 1)?.artworkUrl
        val previousTrackArtworkUrl = controllerState.queue.getOrNull(controllerState.queueIndex - 1)?.artworkUrl

        LaunchedEffect(crossfadeVisualState, effectiveAnimatedArtwork, artworkPresentation, dataSaverActive) {
            val armed = crossfadeVisualState as? com.example.tsuki.playback.CrossfadeVisualState.Armed ?: return@LaunchedEffect
            val incoming = armed.incomingTrack
            val artUrl = incoming.artworkUrl
            if (!dataSaverActive && !artUrl.isNullOrBlank()) {
                val loader = coil3.SingletonImageLoader.get(context)
                val primaryUrl = com.example.tsuki.ui.components.artworkCandidateUrls(artUrl).firstOrNull() ?: artUrl
                loader.enqueue(
                    com.example.tsuki.ui.components.buildHiResImageRequest(
                        context = context,
                        url = primaryUrl,
                        compact = false,
                        crossfadeMs = 0
                    )
                )
            }
            if (effectiveAnimatedArtwork) {
                viewModel.prefetchCanvas(incoming, preferVertical = artworkPresentation != PlayerArtworkPresentation.SQUARE)
            }
        }

        if (!isAodActive) {
        var rootCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
        var squareSlotRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        var canvasActive by remember { mutableStateOf(false) }
        val heroHeightFraction = if (effectiveAnimatedArtwork) {
            maxOf(playerCustom.immersiveHeroHeight.fraction, 0.66f)
        } else {
            playerCustom.immersiveHeroHeight.fraction
        }
        val suppressBgMotion = artworkPresentation == PlayerArtworkPresentation.CANVAS_FULL && canvasActive

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootCoords = coords
                }
        ) {
            PlayerBackgroundV9(
                dominantColor = animatedDominantColor,
                accentColor = animatedAccentColor,
                backdropPalette = backdropPalette,
                artworkUrl = shownTrack.artworkUrl,
                artworkFadeMs = if (mixing != null) 1_000 else 500,
                style = playerBackgroundStyle,
                isPlaying = isPlaying && !suppressBgMotion,
                intensity = playerCustom.backdropIntensity,
                motionEnabled = playerCustom.backgroundMotionEnabled && !suppressBgMotion,
                modifier = Modifier
                    .fillMaxSize()
                    .playerBackdropFade()
            )
            PlayerArtworkMorphOverlay()
            if (!useTwoPane) {
                UnifiedPlayerArtworkHost(
                    artworkUrl = track.artworkUrl,
                    isPlaying = isPlaying,
                    accentColor = animatedAccentColor,
                    presentation = artworkPresentation,
                    selectedTab = selectedTab,
                    trackId = track.id,
                    trackTitle = track.title,
                    trackArtist = track.artist,
                    trackAlbum = track.album,
                    trackDurationMs = track.durationMs,
                    cornerDp = playerCustom.artworkCornerDp,
                    immersiveHeroFraction = heroHeightFraction,
                    animatedArtworkEnabled = effectiveAnimatedArtwork,
                    artworkTransitionEnabled = playerCustom.artworkTransitionEnabled,
                    queueIndex = controllerState.queueIndex,
                    nextArtworkUrl = nextTrackArtworkUrl,
                    previousArtworkUrl = previousTrackArtworkUrl,
                    swipeState = artworkSwipeState,
                    silkState = silkArtworkState,
                    crossfadeVisualState = crossfadeVisualState,
                    squareSlotRect = if (artworkPresentation == PlayerArtworkPresentation.SQUARE) squareSlotRect else null,
                    onCanvasActiveChanged = { canvasActive = it }
                )
            }
            LyricsBlurBackdrop(artworkUrl = shownTrack.artworkUrl, visible = selectedTab != 0)
            PlayerCoverFlight(
                artworkUrl = track.artworkUrl,
                open = selectedTab != 0,
                enabled = !useTwoPane && artworkPresentation != PlayerArtworkPresentation.CANVAS_FULL,
                presentation = artworkPresentation
            )
            val idleControls = rememberIdleControlsState(enabled = isLyricsOpen && !useTwoPane)
            val areStageControlsHidden = selectedTab != 0 && (isStageFullscreen || idleControls.hidden)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(idleControls.touchModifier)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .then(
                        if (isCompactHeightLandscape) {
                            Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 6.dp)
                        } else {
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.playerChromeStagger()) {
                TopBarV9(
                    selectedTab = selectedTab,
                    controlsStyle = playerCustom.controlsStyle,
                    accentColor = accentColor,
                    audioOutputDevice = audioOutputDevice,
                    bluetoothCodecLabel = controllerState.audioDiagnostics.bluetoothCodecLabel,
                    bitPerfectLabel = bitPerfectBadgeLabel(controllerState.bitPerfect),
                    onOutputDeviceClick = { showAudioOutputSheet = true },
                    onDismiss = onDismiss,
                    onTrackMenu = { showTrackMenu = true },
                    compact = isCompactHeightLandscape,
                    mixing = mixing,
                    preparingMix = preparingMix,
                    castDevice = castState.activeDevice,
                    showCastButton = castState.activeDevice != null || castState.discoveredDevices.isNotEmpty(),
                    onCastDisconnect = { scope.launch { playerController.disconnectCast() } }
                )
                if (castState.activeDevice != null && selectedTab == 0 && !isCompactHeightLandscape) {
                    CastVolumeSlider(
                        volume = castState.volume,
                        onVolumeChange = playerController::setCastVolume
                    )
                }
                }

                val closeStage: () -> Unit = {
                    isStageFullscreen = false
                    selectedTab = 0
                }
                val toggleInlineStage: (Int) -> Unit = { targetTab ->
                    if (selectedTab == targetTab) {
                        closeStage()
                    } else {
                        selectedTab = targetTab
                    }
                }
                LaunchedEffect(selectedTab, track.id) {
                    if (selectedTab == 1) {
                        playerController.ensureLyricsLoadedForVisibleTab()
                    }
                }
                val queueMixLabel = com.example.tsuki.playback.formatQueueMixLabel(
                    sourceTitle = controllerState.queueSourceTitle,
                    seedTitle = controllerState.queueSeedTitle,
                    firstTrackTitle = controllerState.queue.firstOrNull()?.title ?: track.title,
                    mixPrefix = stringResource(R.string.player_queue_mix_prefix),
                    fallbackLabel = stringResource(R.string.common_queue)
                )

                if (useTwoPane) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = if (isCompactHeightLandscape) 4.dp else 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactHeightLandscape) 24.dp else 28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(if (isCompactHeightLandscape) 0.44f else 1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            val seekPrefs = remember { com.example.tsuki.data.local.PlayerPreferences(context) }
                            val seekExtra by seekPrefs.seekExtraSeconds.collectAsStateWithLifecycle(initialValue = false)
                            UnifiedPlayerArtworkHost(
                                artworkUrl = track.artworkUrl,
                                isPlaying = isPlaying,
                                accentColor = animatedAccentColor,
                                presentation = PlayerArtworkPresentation.SQUARE,
                                selectedTab = selectedTab,
                                trackId = track.id,
                                trackTitle = track.title,
                                trackArtist = track.artist,
                                trackAlbum = track.album,
                                trackDurationMs = track.durationMs,
                                cornerDp = playerCustom.artworkCornerDp,
                                animatedArtworkEnabled = effectiveAnimatedArtwork,
                                artworkTransitionEnabled = playerCustom.artworkTransitionEnabled,
                                queueIndex = controllerState.queueIndex,
                                nextArtworkUrl = nextTrackArtworkUrl,
                                previousArtworkUrl = previousTrackArtworkUrl,
                                swipeState = artworkSwipeState,
                                silkState = silkArtworkState,
                                crossfadeVisualState = crossfadeVisualState,
                                modifier = if (isCompactHeightLandscape) {
                                    Modifier.fillMaxHeight().padding(vertical = 4.dp)
                                } else {
                                    Modifier.fillMaxWidth()
                                }
                            )
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)) + fadeIn(animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)))
                                        .togetherWith(scaleOut(targetScale = 0.94f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)) + fadeOut(animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)))
                                },
                                modifier = Modifier.playerChromeStagger(translate = false),
                                label = "artworkLyricsV9TwoPane"
                            ) { tab ->
                                when (tab) {
                                    0 -> Box(
                                        modifier = (if (isCompactHeightLandscape) {
                                            Modifier.fillMaxHeight().padding(vertical = 4.dp)
                                        } else {
                                            Modifier.fillMaxWidth()
                                        })
                                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                            .playerArtworkGestures(
                                                swipeState = artworkSwipeState,
                                                nextArtworkUrl = nextTrackArtworkUrl,
                                                previousArtworkUrl = previousTrackArtworkUrl,
                                                onSwipeNext = { playerController.playNext() },
                                                onSwipePrevious = { playerController.playPrevious() },
                                                onSeekForward = {
                                                    val tick = playerController.playbackTick.value
                                                    val maxDur = tick.durationMs.coerceAtLeast(tick.positionMs)
                                                    playerController.seekTo((tick.positionMs + (if (seekExtra) 20000 else 10000)).coerceAtMost(maxDur))
                                                },
                                                onSeekBackward = {
                                                    val pos = playerController.playbackTick.value.positionMs
                                                    playerController.seekTo((pos - (if (seekExtra) 15000 else 5000)).coerceAtLeast(0))
                                                }
                                            )
                                    )
                                    1 -> LiveInlineLyricsStageV9(
                                        track = track,
                                        isPlaying = isPlaying,
                                        accentColor = accentColor,
                                        playerController = playerController,
                                        inlineMode = true,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    else -> InlineQueueStageV9(
                                        playerController = playerController,
                                        mixLabel = queueMixLabel,
                                        onCloseStage = closeStage,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        val rightPaneSpacing = when {
                            !isCompactHeightLandscape -> 14.dp
                            playerCustom.showVolumeSlider -> 6.dp
                            else -> 10.dp
                        }
                        val twoPaneControlsHeight = when {
                            isCompactHeightLandscape && playerCustom.showVolumeSlider -> 46.dp
                            isCompactHeightLandscape -> 56.dp
                            playerCustom.showVolumeSlider -> 68.dp
                            else -> 76.dp
                        }
                        Column(
                            modifier = Modifier
                                .weight(if (isCompactHeightLandscape) 0.56f else 0.95f)
                                .fillMaxHeight()
                                .playerChromeStagger()
                                .then(
                                    if (isCompactHeightLandscape) Modifier.verticalScroll(rememberScrollState())
                                    else Modifier
                                ),
                            verticalArrangement = Arrangement.spacedBy(rightPaneSpacing, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PlayerTopActionsV9(
                                title = shownTrack.title,
                                artist = shownTrack.artist,
                                accentColor = accentColor,
                                isFavorite = isFavorite,
                                onToggleFavorite = toggleFavorite,
                                onAddToPlaylist = { showAddToPlaylist = true },
                                alignment = playerCustom.titleAlignment,
                                controlsStyle = playerCustom.controlsStyle,
                                compact = isCompactHeightLandscape
                            )
                            LivePlayerSliderV9(
                                playerController = playerController,
                                isPlaying = isPlaying,
                                isBuffering = isBuffering,
                                accentColor = accentColor,
                                onSeek = { playerController.seekTo(it) },
                                playbackSpeed = nowPlayingState.playbackSpeed,
                                centerBadge = {
                                    AudioQualityCenterBadge(
                                        sleepActive = controllerState.sleepTimerActive,
                                        audioStreams = controllerState.availableAudioStreams,
                                        selectedCodec = controllerState.selectedAudioCodec,
                                        selectedBitrate = controllerState.selectedAudioBitrate,
                                        controlsStyle = playerCustom.controlsStyle,
                                        accentColor = accentColor,
                                        onSelectStream = { playerController.selectAudioStream(it) },
                                        onShowStats = { showStatsSheet = true }
                                    )
                                }
                            )
                            V9AnimatedPlaybackControls(
                                isPlaying = isPlaying,
                                isBuffering = isBuffering,
                                onPrevious = { playerController.playPrevious() },
                                onPlayPause = { playerController.togglePlayPause() },
                                onNext = { playerController.playNext() },
                                height = twoPaneControlsHeight,
                                colorPlayPause = accentColor,
                                controlsStyle = playerCustom.controlsStyle
                            )
                            if (playerCustom.showVolumeSlider) {
                                PlayerVolumeSliderV9(
                                    accentColor = accentColor,
                                    compact = isCompactHeightLandscape
                                )
                            }
                            if (isCompactHeightLandscape || playerCustom.bottomLayout == PlayerBottomLayout.COMPACT_ONE_ROW) {
                                V9CompactBottomBar(
                                    selectedTab = selectedTab,
                                    shuffleEnabled = shuffleEnabled,
                                    repeatMode = repeatMode,
                                    sleepActive = controllerState.sleepTimerActive,
                                    accentColor = accentColor,
                                    controlsStyle = playerCustom.controlsStyle,
                                    showSoundButton = playerCustom.showUtilityRow,
                                    onToggleQueue = { toggleInlineStage(2) },
                                    onToggleLyrics = { toggleInlineStage(1) },
                                    onShuffle = { playerController.toggleShuffle() },
                                    onRepeat = { playerController.toggleRepeat() },
                                    onSound = { showSoundSheet = true },
                                    compact = isCompactHeightLandscape
                                )
                            } else {
                                V9FullBottomBar(
                                    selectedTab = selectedTab,
                                    shuffleEnabled = shuffleEnabled,
                                    repeatMode = repeatMode,
                                    sleepActive = controllerState.sleepTimerActive,
                                    showSoundButton = playerCustom.showUtilityRow,
                                    accentColor = accentColor,
                                    controlsStyle = playerCustom.controlsStyle,
                                    onQueue = { toggleInlineStage(2) },
                                    onShuffle = { playerController.toggleShuffle() },
                                    onRepeat = { playerController.toggleRepeat() },
                                    onLyrics = { toggleInlineStage(1) },
                                    onSound = { showSoundSheet = true }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        val seekPrefs = remember { com.example.tsuki.data.local.PlayerPreferences(context) }
                        val seekExtra by seekPrefs.seekExtraSeconds.collectAsStateWithLifecycle(initialValue = false)
                        val reducedMotion = rememberReducedMotion()
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                playerStageContentTransform(initialState, targetState, reducedMotion)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .playerChromeStagger(translate = false),
                            label = "artworkLyrics"
                        ) { tab ->
                            when (tab) {
                                0 -> Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .swipeUpToOpenQueue(enabled = true) { selectedTab = 2 }
                                        .playerArtworkGestures(
                                            swipeState = artworkSwipeState,
                                            nextArtworkUrl = nextTrackArtworkUrl,
                                            previousArtworkUrl = previousTrackArtworkUrl,
                                            onSwipeNext = { playerController.playNext() },
                                            onSwipePrevious = { playerController.playPrevious() },
                                            onSeekForward = {
                                                val tick = playerController.playbackTick.value
                                                val maxDur = tick.durationMs.coerceAtLeast(tick.positionMs)
                                                playerController.seekTo((tick.positionMs + (if (seekExtra) 20000 else 10000)).coerceAtMost(maxDur))
                                            },
                                            onSeekBackward = {
                                                val pos = playerController.playbackTick.value.positionMs
                                                playerController.seekTo((pos - (if (seekExtra) 15000 else 5000)).coerceAtLeast(0))
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                            .onGloballyPositioned { coords ->
                                                val sz = coords.size
                                                val root = rootCoords
                                                if (sz.width > 1 && sz.height > 1 && root != null && root.isAttached) {
                                                    val halfSize = androidx.compose.ui.geometry.Offset(sz.width / 2f, sz.height / 2f)
                                                    val topLeft = root.localPositionOf(coords, halfSize) - halfSize
                                                    squareSlotRect = androidx.compose.ui.geometry.Rect(
                                                        offset = androidx.compose.ui.geometry.Offset(
                                                            topLeft.x.roundToInt().toFloat(),
                                                            topLeft.y.roundToInt().toFloat()
                                                        ),
                                                        size = androidx.compose.ui.geometry.Size(
                                                            sz.width.toFloat(),
                                                            sz.height.toFloat()
                                                        )
                                                    )
                                                }
                                            }
                                    )
                                }
                                1 -> LiveInlineLyricsStageV9(
                                    track = track,
                                    isPlaying = isPlaying,
                                    accentColor = accentColor,
                                    playerController = playerController,
                                    inlineMode = !isStageFullscreen,
                                    modifier = Modifier.fillMaxSize()
                                )
                                else -> InlineQueueStageV9(
                                    playerController = playerController,
                                    mixLabel = queueMixLabel,
                                    onCloseStage = closeStage,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = toggleFavorite,
                                    isFullscreen = isStageFullscreen,
                                    onToggleFullscreen = { isStageFullscreen = !isStageFullscreen },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (areStageControlsHidden) 8.dp else 12.dp))

                        val controlsSpacing = 12.dp

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .playerChromeStagger()
                                .swipeUpToOpenQueue(enabled = selectedTab == 0) { selectedTab = 2 },
                            verticalArrangement = Arrangement.spacedBy(controlsSpacing)
                        ) {
                            AnimatedVisibility(
                                visible = selectedTab != 2,
                                enter = expandVertically(M3MotionTokens.spatialDefault()) + fadeIn(M3MotionTokens.effectsDefault()),
                                exit = shrinkVertically(M3MotionTokens.spatialFast()) + fadeOut(M3MotionTokens.effectsFast())
                            ) {
                                PlayerTopActionsV9(
                                    title = shownTrack.title,
                                    artist = shownTrack.artist,
                                    accentColor = accentColor,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = toggleFavorite,
                                    onAddToPlaylist = { showAddToPlaylist = true },
                                    alignment = playerCustom.titleAlignment,
                                    artworkUrl = track.artworkUrl,
                                    showMiniArtwork = isLyricsOpen,
                                    onMiniArtworkClick = closeStage,
                                    showFullscreenToggle = isLyricsOpen,
                                    isLyricsFullscreen = isStageFullscreen,
                                    onToggleLyricsFullscreen = { isStageFullscreen = !isStageFullscreen },
                                    showCompactPlayPause = areStageControlsHidden,
                                    isPlaying = isPlaying,
                                    onCompactPlayPause = { playerController.togglePlayPause() },
                                    controlsStyle = playerCustom.controlsStyle,
                                    fullscreenContentDescription = stringResource(
                                        if (isStageFullscreen) R.string.player_lyrics_exit_fullscreen else R.string.player_lyrics_fullscreen
                                    )
                                )
                            }
                            AnimatedVisibility(
                                visible = !areStageControlsHidden,
                                enter = expandVertically(M3MotionTokens.spatialDefault()) + fadeIn(M3MotionTokens.effectsDefault()),
                                exit = shrinkVertically(M3MotionTokens.spatialFast()) + fadeOut(M3MotionTokens.effectsFast())
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(controlsSpacing)
                                ) {
                                    LivePlayerSliderV9(
                                        playerController = playerController,
                                        isPlaying = isPlaying,
                                        isBuffering = isBuffering,
                                        accentColor = accentColor,
                                        onSeek = { playerController.seekTo(it) },
                                        playbackSpeed = nowPlayingState.playbackSpeed,
                                        centerBadge = {
                                            AudioQualityCenterBadge(
                                                sleepActive = controllerState.sleepTimerActive,
                                                audioStreams = controllerState.availableAudioStreams,
                                                selectedCodec = controllerState.selectedAudioCodec,
                                                selectedBitrate = controllerState.selectedAudioBitrate,
                                                controlsStyle = playerCustom.controlsStyle,
                                                accentColor = accentColor,
                                                onSelectStream = { playerController.selectAudioStream(it) },
                                                onShowStats = { showStatsSheet = true }
                                            )
                                        }
                                    )
                                    V9AnimatedPlaybackControls(
                                        isPlaying = isPlaying,
                                        isBuffering = isBuffering,
                                        onPrevious = { playerController.playPrevious() },
                                        onPlayPause = { playerController.togglePlayPause() },
                                        onNext = { playerController.playNext() },
                                        height = if (playerCustom.showVolumeSlider) 66.dp else 74.dp,
                                        colorPlayPause = accentColor,
                                        controlsStyle = playerCustom.controlsStyle
                                    )
                                    if (playerCustom.showVolumeSlider) {
                                        PlayerVolumeSliderV9(accentColor = accentColor)
                                    }
                                    if (playerCustom.bottomLayout == PlayerBottomLayout.COMPACT_ONE_ROW) {
                                        V9CompactBottomBar(
                                            selectedTab = selectedTab,
                                            shuffleEnabled = shuffleEnabled,
                                            repeatMode = repeatMode,
                                            sleepActive = controllerState.sleepTimerActive,
                                            accentColor = accentColor,
                                            controlsStyle = playerCustom.controlsStyle,
                                            showSoundButton = playerCustom.showUtilityRow,
                                            onToggleQueue = { toggleInlineStage(2) },
                                            onToggleLyrics = { toggleInlineStage(1) },
                                            onShuffle = { playerController.toggleShuffle() },
                                            onRepeat = { playerController.toggleRepeat() },
                                            onSound = { showSoundSheet = true }
                                        )
                                    } else {
                                        V9FullBottomBar(
                                            selectedTab = selectedTab,
                                            shuffleEnabled = shuffleEnabled,
                                            repeatMode = repeatMode,
                                            sleepActive = controllerState.sleepTimerActive,
                                            showSoundButton = playerCustom.showUtilityRow,
                                            accentColor = accentColor,
                                            controlsStyle = playerCustom.controlsStyle,
                                            onQueue = { toggleInlineStage(2) },
                                            onShuffle = { playerController.toggleShuffle() },
                                            onRepeat = { playerController.toggleRepeat() },
                                            onLyrics = { toggleInlineStage(1) },
                                            onSound = { showSoundSheet = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        } else {
            LiveAodPlayerScreen(
                track = track,
                lyrics = controllerState.lyrics,
                isPlaying = isPlaying,
                playerController = playerController,
                accentColor = accentColor,
                nextTrack = resolveAodNextTrack(
                    queue = controllerState.queue,
                    queueIndex = controllerState.queueIndex,
                    shuffleEnabled = controllerState.shuffleEnabled,
                    repeatMode = controllerState.repeatMode
                ),
                audioOutputDevice = audioOutputDevice,
                isAudioOutputOpen = showAudioOutputSheet,
                sleepRemainingMs = controllerState.sleepTimerRemainingMs.takeIf { controllerState.sleepTimerActive },
                onOpenAudioOutput = { showAudioOutputSheet = true },
                onPlayPause = { playerController.togglePlayPause() },
                onPrevious = { playerController.playPrevious() },
                onNext = { playerController.playNext() },
                onSeek = { playerController.seekTo(it) },
                onExit = {
                    if (showAodMode) {
                        showAodMode = false
                    } else {
                        onDismiss()
                    }
                }
            )
        }

        if (showTrackMenu) {
            PlayerTrackMenuV9(
                track = track,
                isDownloaded = isDownloaded,
                isDownloading = isDownloading,
                downloadProgress = downloadProgress,
                onDismiss = { showTrackMenu = false },
                onPlayRadio = {
                    showTrackMenu = false
                    playerController.playWithRadio(track, false)
                },
                onAddToPlaylist = {
                    showTrackMenu = false
                    showAddToPlaylist = true
                },
                onShare = {
                    showTrackMenu = false
                    showShareCard = true
                },
                onCopyLink = {
                    showTrackMenu = false
                    shareTrackText()
                },
                onDownload = {
                    showTrackMenu = false
                    downloadTrack()
                },
                onOpenSound = {
                    showTrackMenu = false
                    showSoundSheet = true
                },
                onShowStats = {
                    showTrackMenu = false
                    showStatsSheet = true
                },
                onShowAod = {
                    showTrackMenu = false
                    showAodMode = true
                },
                onShowTagSheet = {
                    showTrackMenu = false
                    showTagSheet = true
                },
                onHideAiArtist = {
                    showTrackMenu = false
                    val entry = com.example.tsuki.data.local.AiContentFilter.hiddenEntry(track)
                    if (entry != null) {
                        scope.launch {
                            com.example.tsuki.di.koinGet<com.example.tsuki.data.local.HomePreferences>().hideAiArtist(entry)
                            val name = com.example.tsuki.data.local.AiContentFilter.artistName(entry)
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.ai_filter_artist_hidden, name),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }

        if (showEqualizerDialog) {
            EqualizerDialog(onDismiss = { showEqualizerDialog = false })
        }
        if (showSoundSheet) {
            V9SoundSheetV9(
                playerController = playerController,
                qualityLabel = controllerState.audioQualityLabel,
                sleepActive = controllerState.sleepTimerActive,
                sleepRemainingMs = controllerState.sleepTimerRemainingMs,
                playbackSpeed = controllerState.playbackSpeed,
                crossfadeEnabled = controllerState.crossfadeEnabled,
                crossfadeDurationSeconds = controllerState.crossfadeDurationSeconds,
                onOpenEqualizer = {
                    showSoundSheet = false
                    showEqualizerDialog = true
                },
                onOpenAudioOutput = {
                    showSoundSheet = false
                    showAudioOutputSheet = true
                },
                onDismiss = { showSoundSheet = false },
                onAodClick = { showAodMode = true }
            )
        }
        if (showStatsSheet) {
            StatsForNerdsSheet(
                playerController = playerController,
                audioOutputDevice = audioOutputDevice,
                onDismiss = { showStatsSheet = false }
            )
        }
        if (showAudioOutputSheet) {
            AudioOutputSheet(
                playerController = playerController,
                preferred = preferredAudioOutput,
                onSelect = { preference -> playerController.selectAudioOutput(preference) },
                onError = {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.audio_output_switch_failed),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                onCastError = {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.cast_connect_failed),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                onDismiss = { showAudioOutputSheet = false }
            )
        }
        if (showAddToPlaylist) {
            AddToPlaylistSheet(
                track = shownTrack,
                onDismiss = { showAddToPlaylist = false },
                onTag = {
                    showAddToPlaylist = false
                    showTagSheet = true
                }
            )
        }
        if (showTagSheet) {
            TagSongSheet(track = shownTrack, onDismiss = { showTagSheet = false })
        }
        if (showShareCard) {
            MusicPlayerShareCardDialog(
                track = track,
                lyrics = controllerState.lyrics,
                dominantColor = dominantColor,
                accentColor = accentColor,
                shareScrollState = shareScrollState,
                shareGraphicsLayer = shareGraphicsLayer,
                onWindowCaptured = { shareDialogWindow = it },
                onBoundsCaptured = { shareCardBounds = it },
                onDismiss = { showShareCard = false },
                onShareLinkOnly = shareTrackText,
                onShareImage = shareCardImage
            )
        }
    }
}

