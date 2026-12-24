@file:androidx.annotation.OptIn(UnstableApi::class)

package com.example.tsuki

import com.example.tsuki.ui.components.TrackFlightOverlay
import com.example.tsuki.ui.components.NowPlaying
import com.example.tsuki.ui.components.LocalNowPlaying
import com.example.tsuki.ui.components.TrackFlight
import com.example.tsuki.ui.components.LocalTrackFlight
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import com.example.tsuki.ui.components.RecognizeMusicIcon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.AppThemeMode
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.RefreshRateMode
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.LocalAudioScanner
import com.example.tsuki.data.local.RecommendationEngine
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.PlayerMode
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.CornerPipPlayer
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.MiniPlayer
import com.example.tsuki.ui.components.MiniPlayerActions
import com.example.tsuki.ui.components.MiniPlayerUiState
import com.example.tsuki.ui.components.MinimizedMiniPlayerOrb
import com.example.tsuki.ui.components.widthFraction
import com.example.tsuki.ui.components.PermissionRationaleSheet
import com.example.tsuki.ui.components.TSukiNavTabItem
import com.example.tsuki.ui.components.TSukiPillNavBar
import com.example.tsuki.ui.player.MiniPlayerStyle
import com.example.tsuki.ui.components.MiniPlayerDockOverlay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.Animatable
import com.example.tsuki.ui.components.m3TabFluidTransition
import com.example.tsuki.ui.player.MiniPlayerMinimizedMode
import com.example.tsuki.ui.player.MusicPlayerScreenV9
import com.example.tsuki.ui.player.PlayerBottomSheet
import com.example.tsuki.ui.player.PlayerScreen
import com.example.tsuki.ui.player.rememberPlayerSheetState
import com.example.tsuki.ui.screens.HomeScreen
import com.example.tsuki.ui.screens.ImportPlaylistScreen
import com.example.tsuki.ui.screens.LibraryScreen
import com.example.tsuki.ui.screens.LoginScreen
import com.example.tsuki.ui.screens.MusicScreen
import com.example.tsuki.ui.screens.OnboardingScreen
import com.example.tsuki.ui.screens.PersonalizationScreen
import com.example.tsuki.ui.screens.SettingsScreen
import com.example.tsuki.ui.screens.StatsScreen
import com.example.tsuki.ui.screens.SubscriptionsScreen
import com.example.tsuki.ui.screens.TSukiShortsScreen
import com.example.tsuki.ui.theme.TSukiTheme
import com.example.tsuki.ui.theme.LocalThumbCornerDp
import com.example.tsuki.ui.theme.PlayerColorManager
import com.example.tsuki.ui.player.playerCustomizationFlow
import com.example.tsuki.ui.theme.extractPlayerColors
import com.example.tsuki.ui.viewmodels.TSukiHomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.tsuki.util.DisplayRefreshRateManager

class MainActivity : ComponentActivity() {

    private lateinit var playerController: PlayerController
    private var activeRefreshRateMode: RefreshRateMode? = null
    @Volatile internal var allowAutoSystemPip: Boolean = false
    internal val isInSystemPipFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
    companion object {
        val pendingWidgetIntent = kotlinx.coroutines.flow.MutableStateFlow<Intent?>(null)
        internal const val TRENDING_CACHE_TTL_MS = 10L * 60L * 1000L
        @Volatile internal var cachedTrendingMusic: List<MediaTrack> = emptyList()
        @Volatile internal var cachedTrendingAtMs: Long = 0L
    }

    private val appearancePreferences by lazy { AppearancePreferences(this) }

    private val youtubeVideoIdRegex = Regex("(?:[?&]v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.example.tsuki.util.AppLocale.wrap(newBase, com.example.tsuki.util.AppLocale.readStored(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playerController = com.example.tsuki.di.koinGet()
        android.view.Choreographer.getInstance().postFrameCallback {
            playerController.startSession()
        }
        enableEdgeToEdge()
        window.decorView.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                activeRefreshRateMode?.let { DisplayRefreshRateManager.applyRefreshRate(this@MainActivity, it) }
            }
            override fun onViewDetachedFromWindow(v: android.view.View) {}
        })
        setContent {
            val refreshRateMode by appearancePreferences.refreshRateMode.collectAsStateWithLifecycle(initialValue = null)
            LaunchedEffect(refreshRateMode) {
                val mode = refreshRateMode ?: return@LaunchedEffect
                activeRefreshRateMode = mode
                DisplayRefreshRateManager.applyRefreshRate(this@MainActivity, mode)
            }
            val themeMode by appearancePreferences.appThemeMode.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
            val darkModeSetting by appearancePreferences.darkMode.collectAsStateWithLifecycle(initialValue = com.example.tsuki.data.local.DarkModeSetting.SYSTEM)
            val pureBlack by appearancePreferences.pureBlack.collectAsStateWithLifecycle(initialValue = false)
            val thumbCornerDp by appearancePreferences.thumbCornerDp.collectAsStateWithLifecycle(initialValue = com.example.tsuki.data.local.AppearancePreferences.THUMB_CORNER_DEFAULT)
            val dataSaverActive by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
            val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = when (darkModeSetting) {
                com.example.tsuki.data.local.DarkModeSetting.LIGHT -> false
                com.example.tsuki.data.local.DarkModeSetting.DARK -> true
                else -> isSystemDark
            }
            CompositionLocalProvider(
                LocalThumbCornerDp provides thumbCornerDp,
                com.example.tsuki.ui.components.LocalDataSaverActive provides dataSaverActive
            ) {
                val accentColor by appearancePreferences.accentColor.collectAsStateWithLifecycle(initialValue = com.example.tsuki.data.local.AppearancePreferences.ACCENT_AUTO)
                val artworkUrlFlow = remember(playerController) {
                    playerController.uiState
                        .map { it.currentTrack?.artworkUrl }
                        .distinctUntilChanged()
                }
                val artworkUrl by artworkUrlFlow.collectAsStateWithLifecycle(initialValue = null)
                var artworkColors by remember { mutableStateOf<Pair<Color, Color>?>(null) }
                LaunchedEffect(artworkUrl, themeMode) {
                    if (themeMode == AppThemeMode.ARTWORK && artworkUrl != null) {
                        val colors = PlayerColorManager.getOrExtract(this@MainActivity, artworkUrl)
                        Log.d("DynamicTheme", "artwork=$artworkUrl dom=${colors.dominant} acc=${colors.accent}")
                        artworkColors = Pair(colors.dominant, colors.accent)
                    } else {
                        Log.d("DynamicTheme", "mode=$themeMode artworkUrl=$artworkUrl -> system scheme")
                        artworkColors = null
                    }
                }
                val fixedAccentColors = if (accentColor != com.example.tsuki.data.local.AppearancePreferences.ACCENT_AUTO) {
                    runCatching {
                        val seed = Color(android.graphics.Color.parseColor("#$accentColor".replace("0x", "")))
                        Pair(seed, seed)
                    }.getOrNull()
                } else null
                TSukiTheme(
                    darkTheme = darkTheme,
                    pureBlack = pureBlack,
                    artworkColors = fixedAccentColors
                        ?: if (themeMode == AppThemeMode.ARTWORK) artworkColors else null
                ) {
                    TSukiMainScreen(playerController = playerController)
                }
            }
        }
        pendingWidgetIntent.value = intent
        handleExternalYouTubeIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingWidgetIntent.value = intent
        handleExternalYouTubeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        activeRefreshRateMode?.let { DisplayRefreshRateManager.applyRefreshRate(this, it) }
    }

    override fun onPause() {
        DisplayRefreshRateManager.restoreSystemOverridesOnPause(this)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            activeRefreshRateMode?.let { DisplayRefreshRateManager.applyRefreshRate(this, it) }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        activeRefreshRateMode?.let { DisplayRefreshRateManager.applyRefreshRate(this, it) }
    }

    private var lastHandledYouTubeLink: String? = null
    private var lastHandledAtMs: Long = 0L

    private fun handleExternalYouTubeIntent(intent: Intent?) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        if (intent.action == Intent.ACTION_MAIN) return
        val raw = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            else -> null
        } ?: return

        val spotifyUrl = com.example.tsuki.spotify.SpotifyUrlParser.extractUrlFromText(raw)
        if (spotifyUrl != null && com.example.tsuki.spotify.SpotifyUrlParser.parse(spotifyUrl) != null) {
            com.example.tsuki.spotify.SpotifyDeepLinkBus.pendingSpotifyUrl.value = spotifyUrl
            return
        }
        if (spotifyUrl != null && com.example.tsuki.spotify.SpotifyUrlParser.isShortSpotifyLink(spotifyUrl)) {
            com.example.tsuki.spotify.SpotifyDeepLinkBus.pendingSpotifyUrl.value = spotifyUrl
            return
        }

        val videoId =
            youtubeVideoIdRegex.find(raw)?.groupValues?.get(1)
                ?: intent.data?.getQueryParameter("v")?.takeIf { it.length == 11 }
        if (videoId != null) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (videoId == lastHandledYouTubeLink && now - lastHandledAtMs < 2000L) return
            lastHandledYouTubeLink = videoId
            lastHandledAtMs = now
            playerController.playFromSharedVideoId(videoId)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInSystemPipFlow.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = playerController.uiState.value
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            allowAutoSystemPip &&
            state.playerMode is PlayerMode.VideoExpanded &&
            state.isPlaying
        ) {
            runCatching {
                val builder = PictureInPictureParams.Builder()
                val videoSize = playerController.mediaController?.videoSize
                val rational = if (videoSize != null && videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() / videoSize.height.toFloat()).coerceIn(1f / 2.39f, 2.39f)
                    Rational((ratio * 10000).toInt(), 10000)
                } else {
                    Rational(16, 9)
                }
                builder.setAspectRatio(rational)
                val actions = mutableListOf<android.app.RemoteAction>()
                val playPauseIcon = android.graphics.drawable.Icon.createWithResource(
                    this,
                    if (state.isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                )
                val playPauseDesc = if (state.isPlaying) "Pausar" else "Reproducir"
                val playPauseIntent = Intent(this, com.example.tsuki.ui.widget.TSukiWidgetActionReceiver::class.java).apply {
                    action = com.example.tsuki.ui.widget.TSukiWidgetActionReceiver.ACTION_PLAY_PAUSE
                }
                val playPausePending = android.app.PendingIntent.getBroadcast(
                    this,
                    101,
                    playPauseIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                actions.add(android.app.RemoteAction(playPauseIcon, playPauseDesc, playPauseDesc, playPausePending))
                if (state.queue.isNotEmpty() && state.queueIndex < state.queue.size - 1) {
                    val nextIcon = android.graphics.drawable.Icon.createWithResource(this, R.drawable.widget_ic_next)
                    val nextDesc = "Siguiente"
                    val nextIntent = Intent(this, com.example.tsuki.ui.widget.TSukiWidgetActionReceiver::class.java).apply {
                        action = com.example.tsuki.ui.widget.TSukiWidgetActionReceiver.ACTION_NEXT
                    }
                    val nextPending = android.app.PendingIntent.getBroadcast(
                        this,
                        102,
                        nextIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    actions.add(android.app.RemoteAction(nextIcon, nextDesc, nextDesc, nextPending))
                }
                builder.setActions(actions)
                enterPictureInPictureMode(builder.build())
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}

@Suppress("SpellCheckingInspection")
enum class TSukiDestination(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Rounded.Home),
    MUSIC(R.string.music_title, Icons.Rounded.MusicNote),
    SUBSCRIPTIONS(R.string.subs_title, Icons.Rounded.Subscriptions),
    LIBRARY(R.string.lib_title, Icons.Rounded.LibraryMusic),
    RECOGNIZE(R.string.nav_recognize, RecognizeMusicIcon),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings)
}

sealed interface Screen {
    data object Personalization : Screen
    data object Stats : Screen
    data object ImportPlaylist : Screen
    data object DiscordSettings : Screen
    data object Login : Screen
    data class Shorts(val tracks: List<MediaTrack> = emptyList(), val startIndex: Int = 0) : Screen
}

enum class VideoDisplayMode {
    HIDDEN,
    CORNER_PIP,
    EXPANDED
}

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun TSukiMainScreen(playerController: PlayerController) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    var currentDestination by rememberSaveable { mutableStateOf(TSukiDestination.HOME) }
    var libraryInitialSection by rememberSaveable { mutableStateOf(com.example.tsuki.ui.screens.LibrarySection.PLAYLISTS) }
    var screenStack by remember { mutableStateOf<List<Screen>>(emptyList()) }
    var videoDisplayMode by rememberSaveable { mutableStateOf(VideoDisplayMode.HIDDEN) }

    fun navigateTo(screen: Screen) {
        screenStack = screenStack + screen
    }
    fun popScreen() {
        if (screenStack.isNotEmpty()) {
            screenStack = screenStack.dropLast(1)
        }
    }
    fun dismissScreen(target: Screen) {
        screenStack = screenStack.filterNot { it == target }
    }

    val activeOverlay = screenStack.lastOrNull()
    val isOverlayOpen = activeOverlay != null
    val showPersonalization = activeOverlay is Screen.Personalization
    val showStats = activeOverlay is Screen.Stats
    val showImportPlaylist = activeOverlay is Screen.ImportPlaylist
    val showDiscordSettings = activeOverlay is Screen.DiscordSettings
    val showLogin = activeOverlay is Screen.Login
    val showShorts = activeOverlay is Screen.Shorts
    val activeShorts = activeOverlay as? Screen.Shorts
    val shortsInitialTracks = activeShorts?.tracks ?: emptyList()
    val shortsStartIndex = activeShorts?.startIndex ?: 0

    val isPlayerExpanded = videoDisplayMode == VideoDisplayMode.EXPANDED
    val isCornerPip = videoDisplayMode == VideoDisplayMode.CORNER_PIP

    val pendingSpotifyUrl by com.example.tsuki.spotify.SpotifyDeepLinkBus.pendingSpotifyUrl.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(pendingSpotifyUrl) {
        if (pendingSpotifyUrl != null && !screenStack.any { it is Screen.ImportPlaylist }) {
            navigateTo(Screen.ImportPlaylist)
        }
    }
    var activeUpdateInfo by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.example.tsuki.util.UpdateInfo?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (com.example.tsuki.network.AudioQualityPolicy.isActive()) return@LaunchedEffect
        val result = com.example.tsuki.util.UpdateChecker.checkForUpdates(context)
        val info = result.getOrNull()
        if (info != null && info.isUpdateAvailable) {
            activeUpdateInfo = info
            com.example.tsuki.util.UpdateNotificationHelper.showUpdateNotification(context, info)
        }
    }
    val authManager: YouTubeAuthManager = org.koin.compose.koinInject()
    val playerState by playerController.uiState.collectAsStateWithLifecycle()
    val currentTrackForNav = playerState.currentTrack
    val isVideoModeForNav = playerState.isVideoMode
    val isVideoPlayingNav = currentTrackForNav != null && isVideoModeForNav
    val isMusicPlayingNav = currentTrackForNav != null && !isVideoModeForNav
    val homePrefsOnboarding = remember { HomePreferences(context) }
    var onboardingDone by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var contentMode by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        homePrefsOnboarding.onboardingDone.collect { onboardingDone = it }
    }
    LaunchedEffect(Unit) {
        homePrefsOnboarding.contentMode.collect { contentMode = it }
    }
    val musicOnly = contentMode == com.example.tsuki.data.local.HomePreferences.CONTENT_MODE_MUSIC_ONLY
    LaunchedEffect(musicOnly) {
        if (musicOnly && (currentDestination == TSukiDestination.HOME || currentDestination == TSukiDestination.SUBSCRIPTIONS)) {
            currentDestination = TSukiDestination.MUSIC
        }
    }
    val effectiveDestination = if (musicOnly && (currentDestination == TSukiDestination.HOME || currentDestination == TSukiDestination.SUBSCRIPTIONS)) TSukiDestination.MUSIC else currentDestination

    fun enterSystemPip() {
        val targetContext = activity ?: context
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            targetContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                val state = playerController.uiState.value
                val builder = PictureInPictureParams.Builder()
                val videoSize = playerController.mediaController?.videoSize
                val rational = if (videoSize != null && videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() / videoSize.height.toFloat()).coerceIn(1f / 2.39f, 2.39f)
                    Rational((ratio * 10000).toInt(), 10000)
                } else {
                    Rational(16, 9)
                }
                builder.setAspectRatio(rational)
                val actions = mutableListOf<android.app.RemoteAction>()
                val playPauseIcon = android.graphics.drawable.Icon.createWithResource(
                    targetContext,
                    if (state.isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                )
                val playPauseDesc = if (state.isPlaying) "Pausar" else "Reproducir"
                val playPauseIntent = Intent(targetContext, com.example.tsuki.ui.widget.TSukiWidgetActionReceiver::class.java).apply {
                    action = com.example.tsuki.ui.widget.TSukiWidgetActionReceiver.ACTION_PLAY_PAUSE
                }
                val playPausePending = android.app.PendingIntent.getBroadcast(
                    targetContext,
                    101,
                    playPauseIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                actions.add(android.app.RemoteAction(playPauseIcon, playPauseDesc, playPauseDesc, playPausePending))
                if (state.queue.isNotEmpty() && state.queueIndex < state.queue.size - 1) {
                    val nextIcon = android.graphics.drawable.Icon.createWithResource(targetContext, R.drawable.widget_ic_next)
                    val nextDesc = "Siguiente"
                    val nextIntent = Intent(targetContext, com.example.tsuki.ui.widget.TSukiWidgetActionReceiver::class.java).apply {
                        action = com.example.tsuki.ui.widget.TSukiWidgetActionReceiver.ACTION_NEXT
                    }
                    val nextPending = android.app.PendingIntent.getBroadcast(
                        targetContext,
                        102,
                        nextIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    actions.add(android.app.RemoteAction(nextIcon, nextDesc, nextDesc, nextPending))
                }
                builder.setActions(actions)
                activity?.enterPictureInPictureMode(builder.build())
            }
        }
    }

    fun minimizeToCornerPip() {
        videoDisplayMode = VideoDisplayMode.CORNER_PIP
    }

    fun expandFromCornerPip() {
        videoDisplayMode = VideoDisplayMode.EXPANDED
    }
    val homeViewModel: TSukiHomeViewModel = org.koin.compose.viewmodel.koinViewModel()

    val homePrefsChat = remember { com.example.tsuki.data.local.HomePreferences(context) }
    val excludedFolders by homePrefsChat.excludedFolders.collectAsStateWithLifecycle(initialValue = emptySet())
    var localTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var trendingMusic by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var recommendations by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var downloadedTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var isLoadingMusic by remember { mutableStateOf(true) }

    val audioScanner = remember { LocalAudioScanner(context) }
    val youtubeExtractor = remember { YouTubeExtractor() }
    val recommendationEngine = remember { RecommendationEngine(context) }

    var pendingStartupPermissions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showStartupRationale by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (grants[audioPermission] == true) {
            scope.launch(Dispatchers.IO) {
                val scanned = audioScanner.scanLocalTracks(excludedFolders)
                withContext(Dispatchers.Main) { localTracks = scanned }
            }
        }
    }

    LaunchedEffect(excludedFolders) {
        localTracks = withContext(Dispatchers.IO) { audioScanner.scanLocalTracks(excludedFolders) }
    }
    LaunchedEffect(Unit) {
        launch { playerController.downloadEngine.offlineTracks.collect { downloadedTracks = it } }
        scope.launch(Dispatchers.IO) {
            if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
                withContext(Dispatchers.Main) { isLoadingMusic = false }
                return@launch
            }
            try {
                val now = System.currentTimeMillis()
                val fetched = if (MainActivity.cachedTrendingMusic.isNotEmpty() && (now - MainActivity.cachedTrendingAtMs) < MainActivity.TRENDING_CACHE_TTL_MS) {
                    MainActivity.cachedTrendingMusic
                } else {
                    youtubeExtractor.getHomeMusic().also {
                        if (it.isNotEmpty()) {
                            MainActivity.cachedTrendingMusic = it
                            MainActivity.cachedTrendingAtMs = System.currentTimeMillis()
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    trendingMusic = fetched
                    isLoadingMusic = false
                }
                val recs = recommendationEngine.getPersonalizedRecommendations(fetched + localTracks)
                withContext(Dispatchers.Main) { recommendations = recs }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { isLoadingMusic = false }
            }
        }
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, audioPermission) != PackageManager.PERMISSION_GRANTED) {
            missing.add(audioPermission)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            pendingStartupPermissions = missing
            showStartupRationale = true
        }
    }

    val isVideoPlaying = isVideoPlayingNav
    val isMusicPlaying = isMusicPlayingNav

    val windowSizeClass = activity?.let { calculateWindowSizeClass(it) }
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val playerCustom by context.playerCustomizationFlow.collectAsStateWithLifecycle(
        initialValue = com.example.tsuki.ui.player.PlayerCustomizationConfig()
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    var isMiniPlayerMinimized by remember { mutableStateOf(false) }
    var feedScrolledDownPx by remember { mutableFloatStateOf(0f) }
    var awaitingFurtherScrollDown by remember { mutableStateOf(false) }
    var furtherScrollDownPx by remember { mutableFloatStateOf(0f) }
    var miniMinimizeDragProgress by remember { mutableFloatStateOf(0f) }
    var miniArtworkBounds by remember { mutableStateOf<Rect?>(null) }
    var dockRestBounds by remember { mutableStateOf<Rect?>(null) }
    var miniReleaseBounds by remember { mutableStateOf<Rect?>(null) }
    var dockTargetBounds by remember { mutableStateOf<Rect?>(null) }
    var dockFlightFrom by remember { mutableStateOf<Rect?>(null) }
    var dockFlightFrozenTarget by remember { mutableStateOf<Rect?>(null) }
    var dockFlightActive by remember { mutableStateOf(false) }
    val dockFlightProgress = remember { Animatable(0f) }
    val dockLandingScale = remember { Animatable(1f) }
    val dockHaptic = LocalHapticFeedback.current
    val dockReducedMotion = com.example.tsuki.ui.player.rememberReducedMotion()
    val wasMiniMinimized = remember { booleanArrayOf(false) }

    val trackFlight = remember { TrackFlight() }
    val trackFlightProgress = remember { Animatable(0f) }
    trackFlight.enabled = !dockReducedMotion
    val nowPlaying = NowPlaying(
        playerState.currentTrack?.id,
        playerState.currentTrack?.videoId,
        playerState.isPlaying
    )
    LaunchedEffect(trackFlight.request) {
        if (trackFlight.request == null) return@LaunchedEffect
        trackFlightProgress.snapTo(0f)
        if (withTimeoutOrNull(600L) { snapshotFlow { trackFlight.target }.filterNotNull().first() } != null) {
            trackFlightProgress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 380f))
        }
        trackFlight.clear()
    }
    CompositionLocalProvider(LocalNowPlaying provides nowPlaying, LocalTrackFlight provides trackFlight) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val screenHeight = maxHeight
    val totalCollapsedBound = (navBottomInset + 148.dp).coerceAtMost(screenHeight)

    val playerSheetState = rememberPlayerSheetState(
        dismissedBound = 0.dp,
        collapsedBound = totalCollapsedBound,
        expandedBound = screenHeight
    )
    LaunchedEffect(isMusicPlaying, playerState.currentTrack) {
        if (!isMusicPlaying || playerState.currentTrack == null) {
            if (!playerSheetState.isDismissed) playerSheetState.dismiss()
        } else {
            if (playerSheetState.isDismissed && !playerSheetState.isExpandedOrExpanding) playerSheetState.collapseSoft()
        }
    }

    val widgetIntent by MainActivity.pendingWidgetIntent.collectAsStateWithLifecycle()
    var pendingOpenPlayer by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(widgetIntent) {
        val cur = widgetIntent ?: return@LaunchedEffect
        val dest = cur.getStringExtra("destination") ?: cur.data?.lastPathSegment
        if (dest != null) {
            if (playerSheetState.isExpanded) playerSheetState.collapseSoft()
            videoDisplayMode = VideoDisplayMode.HIDDEN
            when (dest) {
                "HOME" -> currentDestination = if (musicOnly) TSukiDestination.MUSIC else TSukiDestination.HOME
                "MUSIC", "SEARCH" -> currentDestination = TSukiDestination.MUSIC
                "LIBRARY" -> {
                    currentDestination = TSukiDestination.LIBRARY
                    libraryInitialSection = com.example.tsuki.ui.screens.LibrarySection.PLAYLISTS
                }
                "LIKES" -> {
                    currentDestination = TSukiDestination.LIBRARY
                    libraryInitialSection = com.example.tsuki.ui.screens.LibrarySection.LIKED
                }
                "SUBSCRIPTIONS" -> currentDestination = if (musicOnly) TSukiDestination.MUSIC else TSukiDestination.SUBSCRIPTIONS
                "STATS" -> if (screenStack.lastOrNull() != Screen.Stats) navigateTo(Screen.Stats)
            }
        }
        if (cur.getBooleanExtra("open_player", false) || cur.action == "com.example.tsuki.action.OPEN_PLAYER") {
            pendingOpenPlayer = true
        }
        MainActivity.pendingWidgetIntent.value = null
    }
    LaunchedEffect(pendingOpenPlayer) {
        if (!pendingOpenPlayer) return@LaunchedEffect
        kotlinx.coroutines.delay(2500L)
        pendingOpenPlayer = false
    }
    LaunchedEffect(pendingOpenPlayer, playerState.currentTrack?.id, playerState.isVideoMode) {
        if (!pendingOpenPlayer) return@LaunchedEffect
        if (playerState.currentTrack == null) return@LaunchedEffect
        if (playerState.isVideoMode) {
            videoDisplayMode = VideoDisplayMode.EXPANDED
            playerSheetState.collapseImmediate()
        } else {
            if (screenStack.isNotEmpty()) screenStack = emptyList()
            playerSheetState.expandSoft()
            videoDisplayMode = VideoDisplayMode.HIDDEN
        }
        pendingOpenPlayer = false
    }
    LaunchedEffect(playerState.currentTrack?.id, playerState.isVideoMode, playerState.isPlaying) {
        if (playerState.currentTrack != null &&
            playerState.isVideoMode &&
            playerState.isPlaying &&
            videoDisplayMode == VideoDisplayMode.HIDDEN
        ) {
            videoDisplayMode = if (isOverlayOpen) VideoDisplayMode.CORNER_PIP else VideoDisplayMode.EXPANDED
            playerSheetState.collapseImmediate()
        }
    }

    fun closeCornerPip() {
        videoDisplayMode = VideoDisplayMode.HIDDEN
        playerController.mediaController?.pause()
    }

    BackHandler(enabled = isPlayerExpanded && isVideoPlaying) {
        minimizeToCornerPip()
    }
    BackHandler(enabled = screenStack.isNotEmpty()) {
        popScreen()
    }

    LaunchedEffect(playerState.isVideoMode) {
        if (playerState.isVideoMode && !playerSheetState.isCollapsed) {
            playerSheetState.collapseImmediate()
        }
    }

    if (onboardingDone == null || (onboardingDone == true && contentMode == null)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return@BoxWithConstraints
    }
    if (onboardingDone == false) {
        OnboardingScreen(onComplete = {
            scope.launch {
                homePrefsOnboarding.setOnboardingDone(true)
                homeViewModel.loadFeed()
            }
        })
        return@BoxWithConstraints
    }

    val mainActivity = activity as? MainActivity
    val isInSystemPip by (mainActivity?.isInSystemPipFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    androidx.compose.runtime.SideEffect {
        mainActivity?.allowAutoSystemPip = isPlayerExpanded && isVideoPlayingNav && !showShorts
    }

    if (isInSystemPip && isVideoPlayingNav) {
        val pipController by playerController.mediaControllerFlow.collectAsStateWithLifecycle()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    androidx.media3.ui.PlayerView(ctx).apply {
                        useController = false
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(androidx.media3.ui.PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        player = playerController.mediaController
                    }
                },
                update = { view ->
                    if (view.player != pipController) {
                        view.player = pipController
                    }
                },
                onRelease = { view ->
                    if (view.player != null) view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return@BoxWithConstraints
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (showLogin) {
            LoginScreen(
                authManager = authManager,
                onLoginSuccess = {
                    popScreen()
                    scope.launch { homeViewModel.loadFeed() }
                },
                onBack = { popScreen() }
            )
        } else if (showPersonalization) {
            PersonalizationScreen(
                onBack = { popScreen() }
            )
        } else if (showStats) {
            StatsScreen(
                onBack = { popScreen() }
            )
        } else if (showImportPlaylist) {
            ImportPlaylistScreen(
                onBack = { popScreen() }
            )
        } else if (showDiscordSettings && BuildConfig.ENABLE_DISCORD) {
            com.example.tsuki.ui.screens.DiscordSettingsScreen(
                playerController = playerController,
                onBack = { popScreen() }
            )
        } else {
            val isPlayerExpandedNow = playerSheetState.isExpanded
            LaunchedEffect(
                currentDestination,
                screenStack.size,
                isMusicPlaying,
                isPlayerExpandedNow,
                playerCustom.miniPlayerAutoMinimizeOnScroll
            ) {
                feedScrolledDownPx = 0f
                awaitingFurtherScrollDown = false
                furtherScrollDownPx = 0f
                if (!isMusicPlaying || isPlayerExpandedNow || !playerCustom.miniPlayerAutoMinimizeOnScroll) {
                    isMiniPlayerMinimized = false
                }
            }
            LaunchedEffect(currentDestination) {
                isMiniPlayerMinimized = false
            }
            val latestAutoMin by rememberUpdatedState(playerCustom.miniPlayerAutoMinimizeOnScroll)
            val latestMusicPlaying by rememberUpdatedState(isMusicPlaying)
            val latestExpanded by rememberUpdatedState(playerSheetState.isExpanded)
            val miniPlayerScrollConnection = remember(density) {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: androidx.compose.ui.geometry.Offset,
                        available: androidx.compose.ui.geometry.Offset,
                        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                    ): androidx.compose.ui.geometry.Offset {
                        if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput &&
                            latestAutoMin && latestMusicPlaying && !latestExpanded
                        ) {
                            val minThresholdPx = with(density) { 108.dp.toPx() }
                            val restoreThresholdPx = with(density) { 24.dp.toPx() }
                            val reMinimizeThresholdPx = with(density) { 48.dp.toPx() }
                            if (consumed.y < -1f) {
                                val down = -consumed.y
                                feedScrolledDownPx = (feedScrolledDownPx + down).coerceAtMost(minThresholdPx * 4f)
                                if (!isMiniPlayerMinimized) {
                                    if (awaitingFurtherScrollDown) {
                                        furtherScrollDownPx += down
                                        if (furtherScrollDownPx >= reMinimizeThresholdPx) {
                                            isMiniPlayerMinimized = true
                                            awaitingFurtherScrollDown = false
                                            furtherScrollDownPx = 0f
                                        }
                                    } else if (feedScrolledDownPx >= minThresholdPx) {
                                        isMiniPlayerMinimized = true
                                    }
                                }
                            } else if (consumed.y > 1f) {
                                feedScrolledDownPx = (feedScrolledDownPx - consumed.y).coerceAtLeast(0f)
                                furtherScrollDownPx = 0f
                                if (feedScrolledDownPx <= restoreThresholdPx) {
                                    isMiniPlayerMinimized = false
                                    awaitingFurtherScrollDown = false
                                }
                            }
                            if (available.y > 10f) {
                                feedScrolledDownPx = 0f
                                furtherScrollDownPx = 0f
                                isMiniPlayerMinimized = false
                                awaitingFurtherScrollDown = false
                            }
                        }
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                }
            }
            val tabStateHolder = rememberSaveableStateHolder()
            val reducedMotion = com.example.tsuki.ui.player.rememberReducedMotion()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!reducedMotion) {
                            val recess = com.example.tsuki.ui.player.backgroundRecessSpec(playerSheetState.progress)
                            scaleX = recess.scale
                            scaleY = recess.scale
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                                topStart = recess.cornerDp.dp,
                                topEnd = recess.cornerDp.dp
                            )
                            clip = recess.cornerDp > 0.5f
                        }
                    }
                    .nestedScroll(miniPlayerScrollConnection)
            ) {
            AnimatedContent(
                targetState = effectiveDestination,
                transitionSpec = {
                    m3TabFluidTransition(
                        isForward = targetState.ordinal > initialState.ordinal,
                        reducedMotion = reducedMotion
                    )
                },
                label = "NavDestination"
            ) { destination ->
                key(destination) {
                    tabStateHolder.SaveableStateProvider(key = destination.name) {
                        when (destination) {
                            TSukiDestination.HOME -> {
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    playerController = playerController,
                                    onExpandPlayer = {
                                        if (playerController.uiState.value.isVideoMode) {
                                            videoDisplayMode = VideoDisplayMode.EXPANDED
                                            playerSheetState.collapseImmediate()
                                        } else {
                                            playerSheetState.expandSoft()
                                            videoDisplayMode = VideoDisplayMode.HIDDEN
                                        }
                                    },
                                    onPersonalizationClick = { navigateTo(Screen.Personalization) },
                                    onShortClick = { tracks, index ->
                                        navigateTo(Screen.Shorts(tracks, index))
                                    },
                                    onLoginClick = { navigateTo(Screen.Login) }
                                )
                            }

                            TSukiDestination.MUSIC -> MusicScreen(
                                trendingMusic = trendingMusic,
                                recommendations = recommendations,
                                isLoading = isLoadingMusic,
                                playerController = playerController,
                                onExpandPlayer = { playerSheetState.expandSoft(); videoDisplayMode = VideoDisplayMode.HIDDEN },
                                onLoginClick = { navigateTo(Screen.Login) },
                                onTrackClick = { track ->
                                    val queue = when {
                                        trendingMusic.any { it.id == track.id } -> trendingMusic
                                        recommendations.any { it.id == track.id } -> recommendations
                                        else -> listOf(track)
                                    }
                                    val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    playerController.playQueue(
                                        tracks = queue,
                                        startIndex = idx,
                                        playAsVideo = false
                                    )
                                    videoDisplayMode = VideoDisplayMode.HIDDEN
                                }
                            )

                            TSukiDestination.SUBSCRIPTIONS -> SubscriptionsScreen(
                                playerController = playerController,
                                onExpandPlayer = {
                                    if (playerController.uiState.value.isVideoMode) {
                                        videoDisplayMode = VideoDisplayMode.EXPANDED
                                        playerSheetState.collapseImmediate()
                                    } else {
                                        playerSheetState.expandSoft()
                                        videoDisplayMode = VideoDisplayMode.HIDDEN
                                    }
                                },
                                onExploreClick = { currentDestination = if (musicOnly) TSukiDestination.MUSIC else TSukiDestination.HOME }
                            )

                            TSukiDestination.LIBRARY -> LibraryScreen(
                                localTracks = localTracks,
                                downloadedTracks = downloadedTracks,
                                playerController = playerController,
                                onExpandPlayer = { playerSheetState.expandSoft() },
                                onSettingsClick = { currentDestination = TSukiDestination.SETTINGS },
                                initialSection = libraryInitialSection,
                                onTrackClick = { track, queue ->
                                    val idx = queue.indexOfFirst { it.id == track.id || (track.videoId != null && it.videoId == track.videoId) }.coerceAtLeast(0)
                                    playerController.playQueue(
                                        tracks = queue.ifEmpty { listOf(track) },
                                        startIndex = idx,
                                        playAsVideo = track.isVideoItem
                                    )
                                    if (track.isVideoItem) {
                                        videoDisplayMode = VideoDisplayMode.EXPANDED
                                        playerSheetState.collapseImmediate()
                                    } else {
                                        playerSheetState.expandSoft()
                                        videoDisplayMode = VideoDisplayMode.HIDDEN
                                    }
                                }
                            )

                            TSukiDestination.RECOGNIZE -> {
                                com.example.tsuki.ui.screens.RecognitionScreen(
                                    onBack = { currentDestination = if (musicOnly) TSukiDestination.MUSIC else TSukiDestination.HOME },
                                    playerController = playerController,
                                    resolveTrack = { title, artist ->
                                        runCatching {
                                            youtubeExtractor.searchVideos("$title $artist")
                                        }.getOrNull()?.firstOrNull()
                                    },
                                    onPlayResult = { title, artist ->
                                        scope.launch(Dispatchers.IO) {
                                            val results = youtubeExtractor.searchVideos("$title $artist")
                                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                                val first = results.firstOrNull()
                                                if (first != null) {
                                                    playerController.playQueue(results, 0, playAsVideo = false)
                                                    playerSheetState.expandSoft()
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            TSukiDestination.SETTINGS -> {
                                SettingsScreen(
                                    onBack = { currentDestination = if (musicOnly) TSukiDestination.MUSIC else TSukiDestination.HOME },
                                    onImportSpotifyClick = { navigateTo(Screen.ImportPlaylist) },
                                    onDiscordClick = {
                                        if (BuildConfig.ENABLE_DISCORD) {
                                            navigateTo(Screen.DiscordSettings)
                                        }
                                    },
                                    onPersonalizationClick = { navigateTo(Screen.Personalization) },
                                    onStatsClick = { navigateTo(Screen.Stats) }
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        activeUpdateInfo?.let { info ->
            com.example.tsuki.ui.components.UpdateDialog(updateInfo = info, onDismiss = { activeUpdateInfo = null })
        }

        val restoreMiniPlayer: () -> Unit = {
            isMiniPlayerMinimized = false
            awaitingFurtherScrollDown = feedScrolledDownPx > 0f
            furtherScrollDownPx = 0f
        }
        val minimizeMiniPlayer: () -> Unit = {
            isMiniPlayerMinimized = true
            awaitingFurtherScrollDown = false
            furtherScrollDownPx = 0f
        }
        LaunchedEffect(isMiniPlayerMinimized) {
            if (wasMiniMinimized[0] == isMiniPlayerMinimized) return@LaunchedEffect
            wasMiniMinimized[0] = isMiniPlayerMinimized
            val releaseBounds = miniReleaseBounds
            miniReleaseBounds = null
            if (isMiniPlayerMinimized && !dockFlightActive) dockRestBounds = miniArtworkBounds
            val from = if (dockFlightActive) dockFlightFrom else releaseBounds ?: dockRestBounds
            val target = if (dockReducedMotion || from == null || !isMusicPlaying || isPlayerExpanded || isOverlayOpen) {
                null
            } else {
                withTimeoutOrNull(250L) { snapshotFlow { dockTargetBounds }.filterNotNull().first() }
            }
            if (target == null) {
                dockFlightActive = false
                return@LaunchedEffect
            }
            if (!dockFlightActive) dockFlightProgress.snapTo(if (isMiniPlayerMinimized) 0f else 1f)
            dockFlightFrom = from
            dockFlightFrozenTarget = if (isMiniPlayerMinimized) null else target
            dockFlightActive = true
            if (isMiniPlayerMinimized) {
                dockFlightProgress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 520f))
                dockFlightActive = false
                dockHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                dockLandingScale.snapTo(1.07f)
                dockLandingScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
            } else {
                dockFlightProgress.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 500f))
                dockFlightActive = false
            }
        }
        val dockLandingModifier = Modifier.graphicsLayer {
            scaleX = dockLandingScale.value
            scaleY = dockLandingScale.value
        }
        val miniProgressProvider: () -> Float = {
            val t = playerController.playbackTick.value
            if (t.durationMs > 0) (t.positionMs.toFloat() / t.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
        }
        val miniLiveColors by PlayerColorManager.currentColors.collectAsStateWithLifecycle()

        val playerSilkState = com.example.tsuki.ui.player.rememberSilkArtworkState(playerState.currentTrack?.artworkUrl)
        val miniSilkState = com.example.tsuki.ui.player.rememberSilkArtworkState(playerState.currentTrack?.artworkUrl)
        LaunchedEffect(playerState.currentTrack?.artworkUrl, playerSheetState.isCollapsed) {
            val url = playerState.currentTrack?.artworkUrl
            if (playerSheetState.isCollapsed && !url.isNullOrBlank()) {
                if (playerSilkState.currentUrl.isNullOrBlank()) {
                    playerSilkState.snapToUrl(url)
                } else if (playerSilkState.currentUrl != url) {
                    kotlinx.coroutines.delay(900L)
                    playerSilkState.snapToUrl(url)
                }
            }
        }

        val isPillHidden = isOverlayOpen
        if (!isPillHidden) {
            val scrimAlpha = remember(playerSheetState) {
                derivedStateOf { (1f - (playerSheetState.progress * 3.5f)).coerceIn(0f, 1f) }
            }
            val showScrim = remember(scrimAlpha) {
                derivedStateOf { scrimAlpha.value > 0.01f }
            }
            if (showScrim.value) {
                val bgColor = MaterialTheme.colorScheme.background
                val scrimHeight = if (isMusicPlaying && !isMiniPlayerMinimized) {
                    navBottomInset + 160.dp
                } else {
                    navBottomInset + 92.dp
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(scrimHeight)
                        .graphicsLayer { alpha = scrimAlpha.value }
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to bgColor.copy(alpha = 0.65f),
                                1f to bgColor.copy(alpha = 0.96f)
                            )
                        )
                )
            }
        }
        if (!isOverlayOpen) {
            PlayerBottomSheet(
                state = playerSheetState,
                onDismiss = { if (isMusicPlaying) playerController.stopAndClearPlayback() },
                collapsedContent = {
                    if (isMusicPlaying) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(totalCollapsedBound),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            AnimatedVisibility(
                                visible = !isMiniPlayerMinimized,
                                enter = fadeIn(M3MotionTokens.effectsDefault()) +
                                    scaleIn(M3MotionTokens.expressiveDefault(), initialScale = 0.88f) +
                                    slideInVertically(M3MotionTokens.spatialDefault()) { it / 2 },
                                exit = fadeOut(M3MotionTokens.effectsFast()) +
                                    scaleOut(M3MotionTokens.effectsFast(), targetScale = 0.86f) +
                                    slideOutVertically(M3MotionTokens.spatialFast()) { it / 2 }
                            ) {
                                MiniPlayer(
                                    state = MiniPlayerUiState(
                                        track = playerState.currentTrack,
                                        isPlaying = playerState.isPlaying,
                                        isBuffering = playerState.isBuffering,
                                        isVideoMode = playerState.isVideoMode,
                                        showVideoToggle = !musicOnly,
                                        style = playerCustom.miniPlayerStyle,
                                        artworkTransitionEnabled = playerCustom.artworkTransitionEnabled && playerCustom.artworkTransitionMiniPlayer
                                    ),
                                    actions = MiniPlayerActions(
                                        onPlayPause = { playerController.togglePlayPause() },
                                        onVideoToggle = {
                                            playerController.toggleVideoMode()
                                            if (!playerState.isVideoMode) {
                                                videoDisplayMode = VideoDisplayMode.EXPANDED
                                                playerSheetState.collapseImmediate()
                                            }
                                        },
                                        onNext = { playerController.playNext() },
                                        onPrevious = { playerController.playPrevious() },
                                        onExpand = { playerSheetState.expandSoft() },
                                        onDismiss = { playerSheetState.dismiss(); if (isMusicPlaying) playerController.stopAndClearPlayback() },
                                        onMinimize = minimizeMiniPlayer
                                    ),
                                    progressProvider = miniProgressProvider,
                                    liveColors = miniLiveColors,
                                    silkArtworkState = miniSilkState,
                                    onMinimizeDragProgress = { miniMinimizeDragProgress = it },
                                    hideArtworkForDockFlight = dockFlightActive,
                                    onArtworkBounds = { if (!isMiniPlayerMinimized) miniArtworkBounds = it },
                                    onArtworkReleased = { miniReleaseBounds = it },
                                    minimized = isMiniPlayerMinimized,
                                    modifier = Modifier
                                        .fillMaxWidth(playerCustom.miniPlayerStyle.widthFraction())
                                        .widthIn(max = 560.dp)
                                )
                            }
                        }
                    }
                },
                content = {
                    if (playerState.currentTrack != null && !playerState.isVideoMode) {
                        MusicPlayerScreenV9(
                            track = playerState.currentTrack,
                            isPlaying = playerState.isPlaying,
                            isBuffering = playerState.isBuffering,
                            shuffleEnabled = playerState.shuffleEnabled,
                            repeatMode = playerState.repeatMode,
                            playerController = playerController,
                            onDismiss = { playerSheetState.collapseSoft() },
                            windowSizeClass = windowSizeClass,
                            silkArtworkState = playerSilkState,
                            playerCustomization = playerCustom
                        )
                    }
                }
            )
        }

        if (!isPillHidden) {
            val bottomBarVisibility = remember(playerSheetState) {
                derivedStateOf { (1f - (playerSheetState.progress * 3.5f)).coerceIn(0f, 1f) }
            }
            val showBottomBar = remember {
                derivedStateOf { bottomBarVisibility.value > 0.01f }
            }
            if (showBottomBar.value) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                        .graphicsLayer { alpha = bottomBarVisibility.value },
                    contentAlignment = Alignment.Center
                ) {
                        val visibleDestinations = remember(musicOnly) {
                            if (musicOnly) {
                                listOf(TSukiDestination.MUSIC, TSukiDestination.LIBRARY, TSukiDestination.RECOGNIZE, TSukiDestination.SETTINGS)
                            } else {
                                TSukiDestination.entries
                            }
                        }
                        val pillItems = remember(effectiveDestination, visibleDestinations) {
                            visibleDestinations.map { dest ->
                                TSukiNavTabItem(
                                    label = context.resources.getString(dest.labelRes),
                                    icon = dest.icon,
                                    selected = dest == effectiveDestination,
                                    onClick = {
                                        currentDestination = dest
                                    }
                                )
                            }
                        }
                        val libraryTabIndex = remember(visibleDestinations) {
                            visibleDestinations.indexOf(TSukiDestination.LIBRARY)
                        }
                        val showOrbInNavBar = isMiniPlayerMinimized &&
                            isMusicPlaying &&
                            playerCustom.miniPlayerMinimizedMode == MiniPlayerMinimizedMode.NAV_BAR_DISC &&
                            !isPlayerExpanded
                        TSukiPillNavBar(
                            items = pillItems,
                            centerSlotAfterIndex = libraryTabIndex,
                            centerSlotVisible = showOrbInNavBar,
                            centerSlotPreviewFraction = if (
                                playerCustom.miniPlayerMinimizedMode == MiniPlayerMinimizedMode.NAV_BAR_DISC
                            ) miniMinimizeDragProgress else 0f,
                            onCenterSlotBoundsChanged = { dockTargetBounds = it },
                            centerSlot = {
                                MinimizedMiniPlayerOrb(
                                    track = playerState.currentTrack,
                                    isPlaying = playerState.isPlaying,
                                    isBuffering = playerState.isBuffering,
                                    progressProvider = miniProgressProvider,
                                    liveColors = miniLiveColors,
                                    onRestore = restoreMiniPlayer,
                                    onPlayPause = { playerController.togglePlayPause() },
                                    size = 44.dp,
                                    elevated = false,
                                    modifier = dockLandingModifier,
                                    hideForDockFlight = dockFlightActive,
                                    onBoundsChanged = { dockTargetBounds = it }
                                )
                            }
                        )
                }
            }
            AnimatedVisibility(
                visible = isMiniPlayerMinimized &&
                    isMusicPlaying &&
                    playerCustom.miniPlayerMinimizedMode == MiniPlayerMinimizedMode.CORNER_BUBBLE &&
                    !isPlayerExpanded &&
                    showBottomBar.value,
                enter = scaleIn(M3MotionTokens.expressiveBouncy(), initialScale = 0.7f) + fadeIn(M3MotionTokens.effectsDefault()),
                exit = scaleOut(M3MotionTokens.effectsFast(), targetScale = 0.7f) + fadeOut(M3MotionTokens.effectsFast()),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 78.dp)
            ) {
                MinimizedMiniPlayerOrb(
                    track = playerState.currentTrack,
                    isPlaying = playerState.isPlaying,
                    isBuffering = playerState.isBuffering,
                    progressProvider = miniProgressProvider,
                    liveColors = miniLiveColors,
                    onRestore = restoreMiniPlayer,
                    onPlayPause = { playerController.togglePlayPause() },
                    size = 56.dp,
                    elevated = true,
                    modifier = dockLandingModifier,
                    hideForDockFlight = dockFlightActive,
                    onBoundsChanged = { dockTargetBounds = it }
                )
            }
        }

        TrackFlightOverlay(trackFlight) { trackFlightProgress.value }

        val dockOrbSizeDp = if (playerCustom.miniPlayerMinimizedMode == MiniPlayerMinimizedMode.CORNER_BUBBLE) 56f else 44f
        MiniPlayerDockOverlay(
            track = playerState.currentTrack,
            fromRect = dockFlightFrom,
            toRect = { dockFlightFrozenTarget ?: dockTargetBounds },
            fromCornerDp = if (playerCustom.miniPlayerStyle == MiniPlayerStyle.COMPACT_DOCK) 12f else 19f,
            toCornerDp = dockOrbSizeDp / 2f,
            toSizeDp = dockOrbSizeDp,
            progressProvider = { dockFlightProgress.value },
            visible = dockFlightActive && !isOverlayOpen && !isPlayerExpanded
        )

        AnimatedVisibility(
            visible = !isInSystemPip && isVideoPlaying && isCornerPip && !isPlayerExpanded && !isOverlayOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            CornerPipPlayer(
                track = playerState.currentTrack,
                isPlaying = playerState.isPlaying,
                isVideoMode = true,
                playerController = playerController,
                onExpand = { expandFromCornerPip() },
                onClose = { closeCornerPip() },
                onEnterSystemPip = { enterSystemPip() },
                attachVideoSurface = !isInSystemPip && isVideoPlaying && isCornerPip && !isPlayerExpanded && !isOverlayOpen
            )
        }

        AnimatedVisibility(
            visible = !isInSystemPip && isPlayerExpanded && isVideoPlaying,
            enter = slideInVertically(
                animationSpec = tween(
                    durationMillis = M3MotionTokens.DurationLong2,
                    easing = M3MotionTokens.EmphasizedDecelerateEasing
                ),
                initialOffsetY = { it }
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = M3MotionTokens.DurationMedium2,
                    easing = LinearEasing
                )
            ),
            exit = slideOutVertically(
                animationSpec = tween(
                    durationMillis = M3MotionTokens.DurationMedium4,
                    easing = M3MotionTokens.EmphasizedAccelerateEasing
                ),
                targetOffsetY = { it }
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = M3MotionTokens.DurationShort4,
                    easing = LinearEasing
                )
            )
        ) {
            PlayerScreen(
                track = playerState.currentTrack,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                isVideoMode = true,
                shuffleEnabled = playerState.shuffleEnabled,
                repeatMode = playerState.repeatMode,
                playerController = playerController,
                onDismiss = {
                    if (isVideoPlaying) {
                        minimizeToCornerPip()
                    } else {
                        videoDisplayMode = VideoDisplayMode.HIDDEN
                    }
                },
                onMinimizeToPip = { minimizeToCornerPip() },
                onEnterSystemPip = { enterSystemPip() },
                attachVideoSurface = !isInSystemPip && isPlayerExpanded && isVideoPlaying
            )
        }

        AnimatedVisibility(
            visible = showShorts,
            enter = slideInVertically(
                animationSpec = tween(
                    durationMillis = M3MotionTokens.DurationLong2,
                    easing = M3MotionTokens.EmphasizedDecelerateEasing
                ),
                initialOffsetY = { it }
            ) + fadeIn(),
            exit = slideOutVertically(
                animationSpec = tween(
                    durationMillis = M3MotionTokens.DurationMedium4,
                    easing = M3MotionTokens.EmphasizedAccelerateEasing
                ),
                targetOffsetY = { it }
            ) + fadeOut()
        ) {
            TSukiShortsScreen(
                onBack = { popScreen() },
                initialIndex = shortsStartIndex,
                initialTracks = shortsInitialTracks
            )
        }

        if (showStartupRationale) {
            PermissionRationaleSheet(
                title = stringResource(R.string.perm_title),
                body = stringResource(R.string.perm_body),
                icon = Icons.Rounded.MusicNote,
                onConfirm = {
                    showStartupRationale = false
                    permissionLauncher.launch(pendingStartupPermissions.toTypedArray())
                },
                onDismiss = { showStartupRationale = false }
            )
        }
    }
    }
    }
}
