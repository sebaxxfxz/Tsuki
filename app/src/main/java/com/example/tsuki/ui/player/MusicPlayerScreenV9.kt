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
import androidx.compose.animation.core.tween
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
    playerCustomization: PlayerCustomizationConfig? = null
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
    BackHandler(enabled = selectedTab != 0) {
        when (resolvePlayerStageBackAction(selectedTab, isStageFullscreen)) {
            PlayerStageBackAction.EXIT_FULLSCREEN -> isStageFullscreen = false
            PlayerStageBackAction.RETURN_TO_ARTWORK -> selectedTab = 0
            PlayerStageBackAction.NONE -> Unit
        }
    }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var showSoundSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    val playerPrefs = remember { com.example.tsuki.data.local.PlayerPreferences(context) }
    val preferredAudioOutput by playerPrefs.preferredAudioOutput.collectAsStateWithLifecycle(initialValue = null)
    val audioOutputDevice = rememberAudioOutputDevice(preferred = preferredAudioOutput)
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
    val nowPlayingStyle = playerCustom.nowPlayingStyle
    val playerBackgroundStyle = playerCustom.backgroundStyle
    var showTrackMenu by remember { mutableStateOf(false) }
    var isFavorite by remember { mutableStateOf(false) }
    val favoritesManager = remember { com.example.tsuki.data.local.FavoritesManager.getInstance(context) }
    val syncLikedEnabled by playerPrefs.syncLikedEnabled.collectAsStateWithLifecycle(initialValue = true)
    val authManager = remember { com.example.tsuki.auth.YouTubeAuthManager(context) }
    val innerTubeClient = remember { com.example.tsuki.network.TSukiInnerTubeClient.getInstance() }
    val sessionCookie by authManager.cookie.collectAsStateWithLifecycle(initialValue = null)
    val sessionVisitor by authManager.visitorData.collectAsStateWithLifecycle(initialValue = null)
    val controllerState by playerController.uiState.collectAsStateWithLifecycle()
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
    val downloadEngine = playerController.downloadEngine
    var isDownloaded by remember(track.id) { mutableStateOf(false) }
    var isDownloading by remember(track.id) { mutableStateOf(false) }
    var downloadProgress by remember(track.id) { mutableStateOf<Float?>(null) }
    LaunchedEffect(track.id) {
        isDownloaded = downloadEngine.isDownloaded(track.videoId ?: track.id)
    }
    LaunchedEffect(track.id) {
        downloadEngine.offlineTracks.collect { list ->
            val vid = track.videoId ?: track.id
            isDownloaded = list.any { (it.videoId ?: it.id) == vid } || downloadEngine.isDownloaded(vid)
        }
    }

    val toggleFavorite: () -> Unit = {
        scope.launch {
            val nowFavorite = favoritesManager.toggleFavorite(track)
            isFavorite = nowFavorite
            val cookie = sessionCookie
            if (syncLikedEnabled && !cookie.isNullOrBlank()) {
                val ok = innerTubeClient.setLikedVideo(track.videoId ?: track.id, nowFavorite, cookie, sessionVisitor)
                android.widget.Toast.makeText(
                    context,
                    when {
                        ok && nowFavorite -> context.getString(R.string.player_yt_added)
                        ok -> context.getString(R.string.player_yt_removed)
                        else -> context.getString(R.string.player_local_only)
                    },
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            } else {
                android.widget.Toast.makeText(
                    context,
                    if (nowFavorite) context.getString(R.string.player_local_added) else context.getString(R.string.player_local_removed),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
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
        scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
                    val file = java.io.File(dir, "tsuki_share.png")
                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context, "${context.packageName}.fileprovider", file
                    )
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(android.content.Intent.createChooser(sendIntent, context.getString(R.string.player_share_chooser)))
                    true
                }.getOrDefault(false)
            }
            if (!ok) android.widget.Toast.makeText(context, context.getString(R.string.player_image_fail), android.widget.Toast.LENGTH_SHORT).show()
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
        if (isDownloaded) {
            val vid = track.videoId ?: track.id
            val removed = downloadEngine.deleteDownloadedTrack(vid)
            if (removed) {
                isDownloaded = false
                android.widget.Toast.makeText(context, context.getString(R.string.player_dl_removed), android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(context, context.getString(R.string.player_dl_exists), android.widget.Toast.LENGTH_SHORT).show()
            }
        } else {
            if (!isDownloading) {
            isDownloading = true
            downloadProgress = null
            playerController.scope.launch {
                val done = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    downloadEngine.downloadTrack(track) { p -> downloadProgress = (p / 100f).coerceIn(0f, 1f) }
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isDownloaded = done != null
                    isDownloading = false
                    downloadProgress = null
                    android.widget.Toast.makeText(
                        context,
                        if (done != null) context.getString(R.string.player_dl_saved) else context.getString(R.string.player_dl_fail),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            }
        }
    }

    LaunchedEffect(track.id, track.videoId) {
        val favKey = track.videoId ?: track.id
        isFavorite = favoritesManager.isFavorite(favKey)
    }

    val themeBackgroundForContrast = MaterialTheme.colorScheme.background
    LaunchedEffect(track.artworkUrl, themeBackgroundForContrast) {
        val colors = PlayerColorManager.getOrExtract(context, track.artworkUrl)
        dominantColor = colors.dominant
        backdropPalette = colors.backdrop
        accentColor = com.example.tsuki.ui.theme.ensureContrastAgainst(
            foreground = colors.accent,
            background = themeBackgroundForContrast,
            minRatio = 3.2f
        )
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
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.tsuki.ui.player.canvas.resolveCanvasUrls(
                        trackId = incoming.id,
                        title = incoming.title,
                        artist = incoming.artist,
                        album = incoming.album,
                        preferVertical = artworkPresentation != PlayerArtworkPresentation.SQUARE
                    )
                }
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
                artworkUrl = track.artworkUrl,
                style = playerBackgroundStyle,
                isPlaying = isPlaying && !suppressBgMotion,
                intensity = playerCustom.backdropIntensity,
                motionEnabled = playerCustom.backgroundMotionEnabled && !suppressBgMotion,
                modifier = Modifier.fillMaxSize()
            )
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                TopBarV9(
                    selectedTab = selectedTab,
                    controlsStyle = playerCustom.controlsStyle,
                    accentColor = accentColor,
                    audioOutputDevice = audioOutputDevice,
                    onOutputDeviceClick = { showAudioOutputSheet = true },
                    onDismiss = onDismiss,
                    onTrackMenu = { showTrackMenu = true },
                    compact = isCompactHeightLandscape
                )

                val toggleInlineStage: (Int) -> Unit = { targetTab ->
                    if (selectedTab == targetTab) {
                        isStageFullscreen = false
                        selectedTab = 0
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
                                        controlsStyle = playerCustom.controlsStyle,
                                        playerController = playerController,
                                        inlineMode = true,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    else -> InlineQueueStageV9(
                                        playerController = playerController,
                                        accentColor = accentColor,
                                        controlsStyle = playerCustom.controlsStyle,
                                        mixLabel = queueMixLabel,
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
                                .then(
                                    if (isCompactHeightLandscape) Modifier.verticalScroll(rememberScrollState())
                                    else Modifier
                                ),
                            verticalArrangement = Arrangement.spacedBy(rightPaneSpacing, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PlayerTopActionsV9(
                                title = track.title,
                                artist = track.artist,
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
                                        onSelectStream = { playerController.selectAudioStream(it) }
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
                                V9FullTwoRowBottomBar(
                                    selectedTab = selectedTab,
                                    shuffleEnabled = shuffleEnabled,
                                    repeatMode = repeatMode,
                                    sleepActive = controllerState.sleepTimerActive,
                                    isDownloaded = isDownloaded,
                                    isDownloading = isDownloading,
                                    downloadProgress = downloadProgress,
                                    showUtilityRow = playerCustom.showUtilityRow,
                                    accentColor = accentColor,
                                    controlsStyle = playerCustom.controlsStyle,
                                    onQueue = { toggleInlineStage(2) },
                                    onShuffle = { playerController.toggleShuffle() },
                                    onRepeat = { playerController.toggleRepeat() },
                                    onLyrics = { toggleInlineStage(1) },
                                    onSound = { showSoundSheet = true },
                                    onDownload = downloadTrack,
                                    onShare = shareTrack,
                                    onTrackMenu = { showTrackMenu = true }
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
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.96f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)) + fadeIn(animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)))
                                    .togetherWith(scaleOut(targetScale = 0.96f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)) + fadeOut(animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f)))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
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
                                                    val pos = root.localPositionOf(coords, androidx.compose.ui.geometry.Offset.Zero)
                                                    squareSlotRect = androidx.compose.ui.geometry.Rect(
                                                        offset = pos,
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
                                    controlsStyle = playerCustom.controlsStyle,
                                    playerController = playerController,
                                    inlineMode = !isStageFullscreen,
                                    modifier = Modifier.fillMaxSize()
                                )
                                else -> InlineQueueStageV9(
                                    playerController = playerController,
                                    accentColor = accentColor,
                                    controlsStyle = playerCustom.controlsStyle,
                                    mixLabel = queueMixLabel,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isStageFullscreen && selectedTab != 0) 8.dp else 12.dp))

                        val controlsSpacing = when {
                            playerCustom.showVolumeSlider && playerCustom.bottomLayout == PlayerBottomLayout.FULL_TWO_ROWS -> 8.dp
                            playerCustom.bottomLayout == PlayerBottomLayout.COMPACT_ONE_ROW -> 12.dp
                            else -> 10.dp
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .swipeUpToOpenQueue(enabled = selectedTab == 0) { selectedTab = 2 },
                            verticalArrangement = Arrangement.spacedBy(controlsSpacing)
                        ) {
                            PlayerTopActionsV9(
                                title = track.title,
                                artist = track.artist,
                                accentColor = accentColor,
                                isFavorite = isFavorite,
                                onToggleFavorite = toggleFavorite,
                                onAddToPlaylist = { showAddToPlaylist = true },
                                alignment = playerCustom.titleAlignment,
                                artworkUrl = track.artworkUrl,
                                showMiniArtwork = selectedTab != 0,
                                onMiniArtworkClick = {
                                    isStageFullscreen = false
                                    selectedTab = 0
                                },
                                showFullscreenToggle = selectedTab != 0,
                                isLyricsFullscreen = isStageFullscreen,
                                onToggleLyricsFullscreen = { isStageFullscreen = !isStageFullscreen },
                                showCompactPlayPause = selectedTab != 0 && isStageFullscreen,
                                isPlaying = isPlaying,
                                onCompactPlayPause = { playerController.togglePlayPause() },
                                controlsStyle = playerCustom.controlsStyle,
                                fullscreenContentDescription = when (selectedTab) {
                                    2 -> stringResource(
                                        if (isStageFullscreen) R.string.player_queue_exit_fullscreen else R.string.player_queue_fullscreen
                                    )
                                    else -> stringResource(
                                        if (isStageFullscreen) R.string.player_lyrics_exit_fullscreen else R.string.player_lyrics_fullscreen
                                    )
                                }
                            )
                            AnimatedVisibility(
                                visible = !(selectedTab != 0 && isStageFullscreen),
                                enter = fadeIn(tween(220)) + expandVertically(),
                                exit = fadeOut(tween(180)) + shrinkVertically()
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
                                                onSelectStream = { playerController.selectAudioStream(it) }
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
                                        V9FullTwoRowBottomBar(
                                            selectedTab = selectedTab,
                                            shuffleEnabled = shuffleEnabled,
                                            repeatMode = repeatMode,
                                            sleepActive = controllerState.sleepTimerActive,
                                            isDownloaded = isDownloaded,
                                            isDownloading = isDownloading,
                                            downloadProgress = downloadProgress,
                                            showUtilityRow = playerCustom.showUtilityRow,
                                            accentColor = accentColor,
                                            controlsStyle = playerCustom.controlsStyle,
                                            onQueue = { toggleInlineStage(2) },
                                            onShuffle = { playerController.toggleShuffle() },
                                            onRepeat = { playerController.toggleRepeat() },
                                            onLyrics = { toggleInlineStage(1) },
                                            onSound = { showSoundSheet = true },
                                            onDownload = downloadTrack,
                                            onShare = shareTrack,
                                            onTrackMenu = { showTrackMenu = true }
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
                onShowAod = {
                    showTrackMenu = false
                    showAodMode = true
                },
                onShowTagSheet = {
                    showTrackMenu = false
                    showTagSheet = true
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
        if (showAudioOutputSheet) {
            AudioOutputSheet(
                preferred = preferredAudioOutput,
                onSelect = { preference -> playerController.selectAudioOutput(preference) },
                onError = {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.audio_output_switch_failed),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                onDismiss = { showAudioOutputSheet = false }
            )
        }
        if (showAddToPlaylist) {
            AddToPlaylistSheet(
                track = track,
                onDismiss = { showAddToPlaylist = false },
                onTag = {
                    showAddToPlaylist = false
                    showTagSheet = true
                }
            )
        }
        if (showTagSheet) {
            TagSongSheet(track = track, onDismiss = { showTagSheet = false })
        }
        if (showShareCard) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { showShareCard = false }) {
                shareDialogWindow = (LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                val shareLyrics = remember(track.id) { controllerState.lyrics.filter { it.text.isNotBlank() } }
                var selectedLyricLines by remember(track.id) { mutableStateOf<Set<Int>>(emptySet()) }
                var shareBgIndex by remember(track.id) { mutableStateOf(0) }
                val shareBgOptions = listOf(null, Color.Black, Color.White, Color(0xFF181320), accentColor)
                val chosenLyricLines = selectedLyricLines.sorted().mapNotNull { shareLyrics.getOrNull(it)?.text }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .verticalScroll(shareScrollState)
                ) {
                    Box(
                        modifier = Modifier
                            .width(240.dp)
                            .onGloballyPositioned { shareCardBounds = it.boundsInWindow() }
                            .drawWithContent {
                                shareGraphicsLayer.record(size.roundToIntSize()) { this@drawWithContent.drawContent() }
                                drawLayer(shareGraphicsLayer)
                            }
                    ) {
                        ShareCard(
                            track = track,
                            lyricLines = chosenLyricLines,
                            dominantColor = dominantColor,
                            accentColor = accentColor,
                            background = shareBgOptions[shareBgIndex]
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        shareBgOptions.forEachIndexed { i, option ->
                            val selected = i == shareBgIndex
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(
                                        when (option) {
                                            null -> dominantColor
                                            else -> option
                                        }
                                    )
                                    .clickable { shareBgIndex = i }
                                    .then(
                                        if (selected) Modifier.border(
                                            width = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = androidx.compose.foundation.shape.CircleShape
                                        ) else Modifier
                                    )
                            )
                        }
                    }
                    if (shareLyrics.isNotEmpty()) {
                        Column {
                            Text(
                                text = stringResource(R.string.player_lyrics_pick),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LazyColumn(
                                    modifier = Modifier.heightIn(max = 150.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    itemsIndexed(shareLyrics, key = { i, _ -> i }) { i, entry ->
                                        val selected = i in selectedLyricLines
                                        val canToggle = selected || selectedLyricLines.size < 5
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(enabled = canToggle) {
                                                    selectedLyricLines = if (selected) {
                                                        selectedLyricLines - i
                                                    } else {
                                                        selectedLyricLines + i
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = accentColor,
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .padding(end = 0.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                            }
                                            Text(
                                                text = entry.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showShareCard = false },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.common_cancel), maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = shareTrackText,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.player_link_only), maxLines = 1)
                            }
                        }
                        Button(
                            onClick = { shareCardImage() },
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.player_share_image), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBarV9(
    selectedTab: Int,
    controlsStyle: PlayerControlsStyle,
    accentColor: Color,
    audioOutputDevice: AudioOutputDevice,
    onOutputDeviceClick: () -> Unit,
    onDismiss: () -> Unit,
    onTrackMenu: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dismissInteraction = remember { MutableInteractionSource() }
    val isDismissPressed by dismissInteraction.collectIsPressedAsState()
    val dismissScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isDismissPressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "dismissScale"
    )
    val menuInteraction = remember { MutableInteractionSource() }
    val isMenuPressed by menuInteraction.collectIsPressedAsState()
    val menuScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isMenuPressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "topMenuScale"
    )
    val chrome = rememberPlayerChromeColors(
        controlsStyle = controlsStyle,
        accentColor = accentColor,
        active = false
    )
    val headerTitle = when (selectedTab) {
        1 -> stringResource(R.string.player_lyrics_label)
        2 -> stringResource(R.string.player_queue_title)
        else -> stringResource(R.string.player_now_playing)
    }

    val barHeight = if (compact) 36.dp else 44.dp
    val btnSize = if (compact) 36.dp else 42.dp
    val dismissIconSize = if (compact) 20.dp else 24.dp
    val menuIconSize = if (compact) 20.dp else 22.dp
    val pillVertPad = if (compact) 5.dp else 7.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
    ) {
        Surface(
            shape = chrome.compactShape,
            color = chrome.container,
            border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(btnSize)
                .clip(chrome.compactShape)
                .graphicsLayer {
                    scaleX = dismissScale
                    scaleY = dismissScale
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = dismissInteraction,
                        indication = ripple(),
                        onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.common_close),
                    tint = chrome.content,
                    modifier = Modifier.size(dismissIconSize)
                )
            }
        }

        if (selectedTab == 0) {
            Surface(
                onClick = onOutputDeviceClick,
                shape = chrome.wideShape,
                color = chrome.container,
                border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 52.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = pillVertPad)
                ) {
                    Icon(
                        imageVector = audioOutputDevice.kind.icon(),
                        contentDescription = stringResource(R.string.audio_output_label),
                        tint = if (audioOutputDevice.kind != AudioOutputKind.SPEAKER) accentColor else chrome.content,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = audioOutputDevice.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = chrome.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }
        } else {
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 64.dp)
                    .basicMarquee()
            )
        }

        Surface(
            shape = chrome.compactShape,
            color = chrome.container,
            border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(btnSize)
                .clip(chrome.compactShape)
                .graphicsLayer {
                    scaleX = menuScale
                    scaleY = menuScale
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = menuInteraction,
                        indication = ripple(),
                        onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onTrackMenu()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = stringResource(R.string.common_more_options),
                    tint = chrome.content,
                    modifier = Modifier.size(menuIconSize)
                )
            }
        }
    }
}

@Composable
private fun InlineLyricsStageV9(
    track: MediaTrack,
    currentPosition: Long,
    isPlaying: Boolean,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    playerController: PlayerController,
    inlineMode: Boolean,
    modifier: Modifier = Modifier
) {
    val playerState by playerController.uiState.collectAsStateWithLifecycle()
    val lyrics = playerState.lyrics
    val isLoading = playerState.isLyricsLoading
    val chipChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = false)

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isLoading && lyrics.isEmpty()) {
            CircularProgressIndicator(
                color = accentColor,
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp)
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = chipChrome.wideShape,
                        color = chipChrome.container,
                        border = chipChrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
                        modifier = Modifier
                            .clip(chipChrome.wideShape)
                            .clickable {
                                val providers = playerController.availableLyricsProviders
                                val idx = providers.indexOf(playerState.lyricsProvider)
                                playerController.setPreferredLyricsProvider(providers[(idx + 1) % providers.size])
                            }
                    ) {
                        Text(
                            text = stringResource(R.string.player_lyrics_from, playerState.lyricsProvider),
                            style = MaterialTheme.typography.labelSmall,
                            color = chipChrome.content,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                SyncedLyricsView(
                    lyrics = lyrics,
                    currentPositionMs = currentPosition,
                    accentColor = accentColor,
                    onSeekTo = { playerController.seekTo(it) },
                    isPlaying = isPlaying,
                    playbackSpeed = playerState.playbackSpeed,
                    livePositionProvider = { playerController.currentPositionNow() },
                    videoId = track.id,
                    inlineMode = inlineMode,
                    verticalFade = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun AnimatedToggleIconV9(
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accentColor: Color,
    onClick: () -> Unit,
    iconSize: androidx.compose.ui.unit.Dp = 26.dp
) {
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1.18f else 1f,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.spatialBouncy(),
        label = "toggleScale"
    )
    val tint by androidx.compose.animation.animateColorAsState(
        targetValue = if (active) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsDefault(),
        label = "toggleTint"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "togglePressScale"
    )
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    IconButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scale * pressScale
                    scaleY = scale * pressScale
                }
        )
    }
}

@Composable
private fun V9FullTwoRowBottomBar(
    selectedTab: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    sleepActive: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float?,
    showUtilityRow: Boolean,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    onQueue: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onLyrics: () -> Unit,
    onSound: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onTrackMenu: () -> Unit
) {
    val queueChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = selectedTab == 2)
    val shuffleChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = shuffleEnabled)
    val repeatActive = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
    val repeatChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = repeatActive)
    val lyricsChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = selectedTab == 1)
    val soundChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = sleepActive)
    val dlChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = isDownloaded)
    val neutralChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = false)

    val isCircular = controlsStyle == PlayerControlsStyle.CIRCULAR

    @Composable
    fun androidx.compose.foundation.layout.RowScope.ActionSlot(
        active: Boolean,
        enabled: Boolean = true,
        onClick: () -> Unit,
        content: @Composable () -> Unit
    ) {
        val slotModifier = if (isCircular) {
            Modifier.size(46.dp)
        } else {
            Modifier.weight(1f).height(44.dp)
        }
        PlayerStyledActionButton(
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            active = active,
            wide = !isCircular,
            enabled = enabled,
            onClick = onClick,
            modifier = slotModifier,
            content = content
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isCircular) Arrangement.SpaceEvenly else Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionSlot(active = selectedTab == 2, onClick = onQueue) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = stringResource(R.string.common_queue),
                    tint = queueChrome.content,
                    modifier = Modifier.size(20.dp)
                )
            }
            ActionSlot(active = shuffleEnabled, onClick = onShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.common_shuffle),
                    tint = shuffleChrome.content,
                    modifier = Modifier.size(20.dp)
                )
            }
            ActionSlot(active = repeatActive, onClick = onRepeat) {
                Icon(
                    imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = stringResource(R.string.player_repeat),
                    tint = repeatChrome.content,
                    modifier = Modifier.size(20.dp)
                )
            }
            ActionSlot(active = selectedTab == 1, onClick = onLyrics) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = stringResource(R.string.player_lyrics_label),
                    tint = lyricsChrome.content,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showUtilityRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isCircular) Arrangement.SpaceEvenly else Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionSlot(active = sleepActive, onClick = onSound) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = stringResource(R.string.player_sound),
                        tint = soundChrome.content,
                        modifier = Modifier.size(20.dp)
                    )
                }
                ActionSlot(active = isDownloaded, enabled = !isDownloading, onClick = onDownload) {
                    if (isDownloading) {
                        val target = downloadProgress
                        val smooth by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = target ?: 0f,
                            animationSpec = com.example.tsuki.ui.components.M3MotionTokens.expressiveDefault(),
                            label = "M3DownloadProgress"
                        )
                        if (target != null) {
                            CircularProgressIndicator(
                                progress = { smooth },
                                modifier = Modifier.size(18.dp),
                                color = accentColor,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = accentColor,
                                strokeWidth = 2.5.dp
                            )
                        }
                    } else {
                        Icon(
                            imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            contentDescription = if (isDownloaded) stringResource(R.string.player_downloaded_tap) else stringResource(R.string.common_download),
                            tint = dlChrome.content,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                ActionSlot(active = false, onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.common_share),
                        tint = neutralChrome.content,
                        modifier = Modifier.size(20.dp)
                    )
                }
                ActionSlot(active = false, onClick = onTrackMenu) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.common_more_options),
                        tint = neutralChrome.content,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioQualityCenterBadge(
    sleepActive: Boolean,
    audioStreams: List<AudioStreamChoice>,
    selectedCodec: String?,
    selectedBitrate: Int,
    controlsStyle: PlayerControlsStyle,
    accentColor: Color,
    onSelectStream: (AudioStreamChoice) -> Unit
) {
    val codecs = audioStreams.map { it.codec }.distinct()
    val shortBitrate = if (selectedBitrate >= 1000) selectedBitrate / 1000 else selectedBitrate
    val label = when {
        sleepActive -> stringResource(R.string.player_timer_active)
        selectedCodec != null && selectedBitrate > 0 -> "$selectedCodec · ${shortBitrate}k"
        selectedCodec != null -> selectedCodec
        selectedBitrate > 0 -> "${shortBitrate}k"
        else -> null
    } ?: return

    val canCycle = !sleepActive && audioStreams.size > 1
    val chrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = sleepActive)
    val badgeShape = if (controlsStyle == PlayerControlsStyle.GLASS) RoundedCornerShape(10.dp) else CircleShape
    Surface(
        shape = badgeShape,
        color = chrome.container,
        border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
        modifier = Modifier
            .height(26.dp)
            .clip(badgeShape)
            .then(
                if (canCycle) {
                    Modifier.clickable {
                        val nextCodec = if (codecs.size > 1 && selectedCodec != null) {
                            codecs[(codecs.indexOf(selectedCodec) + 1).mod(codecs.size)]
                        } else selectedCodec
                        val target = audioStreams.filter { nextCodec == null || it.codec == nextCodec }
                            .maxByOrNull { it.bitrate } ?: audioStreams.first()
                        onSelectStream(target)
                    }
                } else Modifier
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = chrome.content,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = chrome.content,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun V9CompactBottomBar(
    selectedTab: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    sleepActive: Boolean,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    showSoundButton: Boolean = true,
    onToggleQueue: () -> Unit,
    onToggleLyrics: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSound: () -> Unit,
    compact: Boolean = false
) {
    val queueChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = selectedTab == 2)
    val lyricsChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = selectedTab == 1)
    val soundChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = sleepActive)
    val shuffleChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = shuffleEnabled)
    val repeatActive = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
    val repeatChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = repeatActive)

    val barHeight = if (compact) 38.dp else 44.dp
    val sideWidth = if (controlsStyle == PlayerControlsStyle.CIRCULAR) barHeight else if (compact) 48.dp else 56.dp
    val iconSize = if (compact) 19.dp else 20.dp
    val queueIconSize = if (compact) 19.dp else 21.dp
    val innerWidth = if (compact) 40.dp else 46.dp
    val innerHeight = if (compact) 30.dp else 36.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        PlayerStyledActionButton(
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            active = selectedTab == 2,
            wide = controlsStyle != PlayerControlsStyle.CIRCULAR,
            onClick = onToggleQueue,
            modifier = Modifier.size(width = sideWidth, height = barHeight)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = stringResource(R.string.common_queue),
                tint = queueChrome.content,
                modifier = Modifier.size(queueIconSize)
            )
        }

        if (controlsStyle == PlayerControlsStyle.CIRCULAR) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showSoundButton) {
                    PlayerStyledActionButton(
                        controlsStyle = controlsStyle,
                        accentColor = accentColor,
                        active = sleepActive,
                        onClick = onSound,
                        modifier = Modifier.size(barHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = stringResource(R.string.player_sound),
                            tint = soundChrome.content,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = shuffleEnabled,
                    onClick = onShuffle,
                    modifier = Modifier.size(barHeight)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.common_shuffle),
                        tint = shuffleChrome.content,
                        modifier = Modifier.size(iconSize)
                    )
                }
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = repeatActive,
                    onClick = onRepeat,
                    modifier = Modifier.size(barHeight)
                ) {
                    Icon(
                        imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = stringResource(R.string.player_repeat),
                        tint = repeatChrome.content,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        } else {
            val dockChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = false)
            val innerShape = if (controlsStyle == PlayerControlsStyle.GLASS) RoundedCornerShape(12.dp) else CircleShape
            Surface(
                shape = dockChrome.wideShape,
                color = dockChrome.container,
                border = dockChrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
                modifier = Modifier.height(barHeight)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (showSoundButton) {
                        Box(
                            modifier = Modifier
                                .size(width = innerWidth, height = innerHeight)
                                .clip(innerShape)
                                .then(if (sleepActive) Modifier.background(soundChrome.container) else Modifier)
                                .clickable(onClick = onSound),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = stringResource(R.string.player_sound),
                                tint = soundChrome.content,
                                modifier = Modifier.size(iconSize)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(width = innerWidth, height = innerHeight)
                            .clip(innerShape)
                            .then(if (shuffleEnabled) Modifier.background(shuffleChrome.container) else Modifier)
                            .clickable(onClick = onShuffle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.common_shuffle),
                            tint = shuffleChrome.content,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = innerWidth, height = innerHeight)
                            .clip(innerShape)
                            .then(if (repeatActive) Modifier.background(repeatChrome.container) else Modifier)
                            .clickable(onClick = onRepeat),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = stringResource(R.string.player_repeat),
                            tint = repeatChrome.content,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }
        }

        PlayerStyledActionButton(
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            active = selectedTab == 1,
            wide = controlsStyle != PlayerControlsStyle.CIRCULAR,
            onClick = onToggleLyrics,
            modifier = Modifier.size(width = sideWidth, height = barHeight)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lyrics,
                contentDescription = stringResource(R.string.player_lyrics_label),
                tint = lyricsChrome.content,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun Modifier.swipeUpToOpenQueue(
    enabled: Boolean,
    onOpenQueue: () -> Unit
): Modifier {
    val density = LocalDensity.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestOnOpen by androidx.compose.runtime.rememberUpdatedState(onOpenQueue)
    val thresholdPx = with(density) { 52.dp.toPx() }
    return this.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var totalUp = 0f
            var triggered = false
            val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                if (over < 0f) {
                    totalUp += -over
                    change.consume()
                }
            }
            if (drag != null && drag.position.y < down.position.y) {
                verticalDrag(drag.id) { change ->
                    val dy = change.position.y - change.previousPosition.y
                    if (dy < 0f) {
                        totalUp += -dy
                        change.consume()
                        if (!triggered && totalUp >= thresholdPx) {
                            triggered = true
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            latestOnOpen()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SoundSheetCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            content = content
        )
    }
}

@Composable
fun SoundSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    support: String? = null,
    supportActive: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (support != null) {
                Text(
                    text = support,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (supportActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke(this)
    }
}

@Composable
private fun InlineQueueStageV9(
    playerController: PlayerController,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    mixLabel: String,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val queue by playerController.uiState.collectAsStateWithLifecycle()
    val queueList = queue.queue
    val currentIndex = queue.queueIndex

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = mixLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (queueList.isEmpty()) stringResource(R.string.player_queue_empty) else pluralStringResource(R.plurals.songs_count, queueList.size, queueList.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                )
            }

            if (queueList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.player_queue_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.player_queue_hint_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        )
                    }
                }
            } else {
                ReorderableQueueList(
                    queue = queueList,
                    queueIndex = currentIndex,
                    playerController = playerController,
                    snackbarHostState = snackbarHostState,
                    isPlaying = queue.isPlaying,
                    searchQuery = "",
                    translucentStyle = true,
                    accentColor = accentColor,
                    verticalFade = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 4.dp)
        )
    }
}

@Composable
private fun LivePlayerSliderV9(
    playerController: PlayerController,
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    playbackSpeed: Float,
    centerBadge: (@Composable () -> Unit)? = null
) {
    val tick by playerController.playbackTick.collectAsStateWithLifecycle()
    PlayerSliderV9(
        currentPosition = tick.positionMs,
        duration = tick.durationMs,
        isPlaying = isPlaying,
        isBuffering = isBuffering,
        accentColor = accentColor,
        onSeek = onSeek,
        playbackSpeed = playbackSpeed,
        centerBadge = centerBadge
    )
}

@Composable
private fun LiveInlineLyricsStageV9(
    track: MediaTrack,
    isPlaying: Boolean,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    playerController: PlayerController,
    inlineMode: Boolean,
    modifier: Modifier = Modifier
) {
    val tick by playerController.playbackTick.collectAsStateWithLifecycle()
    InlineLyricsStageV9(
        track = track,
        currentPosition = tick.positionMs,
        isPlaying = isPlaying,
        accentColor = accentColor,
        controlsStyle = controlsStyle,
        playerController = playerController,
        inlineMode = inlineMode,
        modifier = modifier
    )
}

@Composable
private fun LiveAodPlayerScreen(
    track: MediaTrack,
    lyrics: List<com.example.tsuki.domain.model.LyricsEntry>,
    isPlaying: Boolean,
    playerController: PlayerController,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onExit: () -> Unit
) {
    val tick by playerController.playbackTick.collectAsStateWithLifecycle()
    AodPlayerScreen(
        track = track,
        lyrics = lyrics,
        isPlaying = isPlaying,
        positionMs = tick.positionMs,
        durationMs = tick.durationMs,
        accentColor = accentColor,
        onPlayPause = onPlayPause,
        onPrevious = onPrevious,
        onNext = onNext,
        onSeek = onSeek,
        onExit = onExit
    )
}
