package com.example.tsuki.playback

import com.example.tsuki.playback.audio.trackSinkLatency
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.util.BitmapLoader
import coil3.BitmapImage
import coil3.DrawableImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.example.tsuki.MainActivity
import com.example.tsuki.R
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.resolveAudioDeviceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@UnstableApi
class TSukiPlaybackService : MediaLibraryService() {

    companion object {
        const val COMMAND_SET_AUDIO_OUTPUT = "com.example.tsuki.SET_AUDIO_OUTPUT"
        const val EXTRA_AUDIO_OUTPUT_AUTO = "auto"
        private const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"
        const val EXTRA_AUDIO_DEVICE_TYPE = "device_type"
        const val EXTRA_AUDIO_DEVICE_NAME = "device_name"
        const val EXTRA_AUDIO_DEVICE_ADDRESS = "device_address"

        @Volatile
        var instance: TSukiPlaybackService? = null
            private set

        fun createMergedMediaSourceFactory(
            cacheDataSourceFactory: CacheDataSource.Factory,
            directDataSourceFactory: androidx.media3.datasource.DataSource.Factory? = null
        ): androidx.media3.exoplayer.source.MediaSource.Factory {
            val loadErrorPolicy = YouTubeLoadErrorHandlingPolicy()
            val cachedMediaSourceFactory = DefaultMediaSourceFactory(cacheDataSourceFactory)
                .setLoadErrorHandlingPolicy(loadErrorPolicy)
            val directMediaSourceFactory = directDataSourceFactory
                ?.let { DefaultMediaSourceFactory(it).setLoadErrorHandlingPolicy(loadErrorPolicy) }
                ?: cachedMediaSourceFactory
            return object : androidx.media3.exoplayer.source.MediaSource.Factory {
                override fun setDrmSessionManagerProvider(drmSessionManagerProvider: androidx.media3.exoplayer.drm.DrmSessionManagerProvider): androidx.media3.exoplayer.source.MediaSource.Factory {
                    cachedMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                    if (directMediaSourceFactory !== cachedMediaSourceFactory) {
                        directMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                    }
                    return this
                }

                override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy): androidx.media3.exoplayer.source.MediaSource.Factory {
                    cachedMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                    if (directMediaSourceFactory !== cachedMediaSourceFactory) {
                        directMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                    }
                    return this
                }

                override fun getSupportedTypes(): IntArray = cachedMediaSourceFactory.supportedTypes

                override fun createMediaSource(mediaItem: MediaItem): androidx.media3.exoplayer.source.MediaSource {
                    val extras = mediaItem.mediaMetadata.extras
                    val audioUrl = extras?.getString("audio_stream_url")
                    val isVideoStream = extras?.getBoolean("is_video_stream", false) == true || !audioUrl.isNullOrEmpty()
                    val targetFactory = if (isVideoStream) directMediaSourceFactory else cachedMediaSourceFactory
                    val mainSource = targetFactory.createMediaSource(mediaItem)
                    if (!audioUrl.isNullOrEmpty()) {
                        val audioCacheKey = extras?.getString("audio_cache_key")
                            ?.takeIf { it.isNotBlank() }
                            ?: "${mediaItem.mediaId}_audio_${audioUrl.hashCode()}"
                        val audioItem = MediaItem.Builder()
                            .setUri(audioUrl)
                            .setCustomCacheKey(audioCacheKey)
                            .build()
                        val audioSource = targetFactory.createMediaSource(audioItem)
                        return androidx.media3.exoplayer.source.MergingMediaSource(
                            true,
                            true,
                            mainSource,
                            audioSource
                        )
                    }
                    return mainSource
                }
            }
        }
    }

    private data class WidgetSyncSignal(
        val mediaId: String,
        val title: String,
        val artist: String,
        val artworkUrl: String,
        val isPlaying: Boolean,
        val shuffle: Boolean,
        val repeatMode: Int,
        val hasTrack: Boolean
    )

    private var delegatingForwardingPlayer: com.example.tsuki.playback.audio.DelegatingForwardingPlayer? = null
    private var activePlayerListener: Player.Listener? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var playerCache: androidx.media3.datasource.cache.Cache? = null
    lateinit var player: ExoPlayer
    @Volatile var primaryDjFilter: com.example.tsuki.playback.audio.DjTransitionFilterAudioProcessor? = null
    @Volatile var singleClockMixProcessor: com.example.tsuki.playback.audio.SingleClockMixAudioProcessor? = null
    private var serviceScope: CoroutineScope? = null
    @Volatile private var lastOffloadEnabled: Boolean? = null
    private var lastMediaNotification: android.app.Notification? = null
    private val serviceMainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var isExecutingAutoAction = false
    private var audioOutputObserver: com.example.tsuki.playback.audio.AudioOutputObserver? = null
    @Volatile var currentPreferredAudioDevice: AudioDeviceInfo? = null
        private set
    @Volatile private var currentPreferredAudioPref: AudioOutputPreference? = null
    private var routeDeviceCallback: AudioDeviceCallback? = null
    private var volumeKeys: ScreenOffVolumeKeySession? = null
    @Volatile private var isTransitioningTrack: Boolean = false
    private val transitionLock = Any()
    private var transitionWakeLock: android.os.PowerManager.WakeLock? = null
    private val transitionTimeoutRunnable = Runnable { endTrackTransition() }

    fun applyAudioOutputPreference(preference: AudioOutputPreference?, persist: Boolean): Boolean {
        val prefs = com.example.tsuki.data.local.PlayerPreferences(this)
        if (preference == null) {
            currentPreferredAudioPref = null
            currentPreferredAudioDevice = null
            if (::player.isInitialized) {
                runCatching { player.setPreferredAudioDevice(null) }
            }
            PlayerController.peekInstance()?.applyCrossfadePreferredAudioDevice(null)
            if (persist) {
                serviceScope?.launch { prefs.setPreferredAudioOutput(null) }
            }
            return true
        }
        val resolved = resolveAudioDeviceInfo(this, preference) ?: return false
        val applied = if (::player.isInitialized) {
            runCatching {
                player.setPreferredAudioDevice(resolved)
                true
            }.getOrDefault(false)
        } else {
            true
        }
        if (!applied) return false
        currentPreferredAudioPref = preference
        currentPreferredAudioDevice = resolved
        PlayerController.peekInstance()?.applyCrossfadePreferredAudioDevice(resolved)
        if (persist) {
            serviceScope?.launch { prefs.setPreferredAudioOutput(preference) }
        }
        return true
    }

    fun beginTrackTransition(timeoutMs: Long = BackgroundTransitionPolicy.TRANSITION_WAKELOCK_TIMEOUT_MS) {
        val clampedTimeout = timeoutMs.coerceIn(5_000L, 25_000L)
        isTransitioningTrack = true
        serviceMainHandler.removeCallbacks(transitionTimeoutRunnable)
        serviceMainHandler.postDelayed(transitionTimeoutRunnable, clampedTimeout)
        synchronized(transitionLock) {
            runCatching {
                val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                if (pm != null) {
                    val wl = transitionWakeLock ?: pm.newWakeLock(
                        android.os.PowerManager.PARTIAL_WAKE_LOCK,
                        "tsuki:track_transition"
                    ).apply {
                        setReferenceCounted(false)
                        transitionWakeLock = this
                    }
                    wl.acquire(clampedTimeout)
                }
            }
        }
        serviceMainHandler.post { repromoteForeground() }
    }

    fun endTrackTransition() {
        isTransitioningTrack = false
        serviceMainHandler.removeCallbacks(transitionTimeoutRunnable)
        synchronized(transitionLock) {
            runCatching {
                val wl = transitionWakeLock
                if (wl != null && wl.isHeld) {
                    wl.release()
                }
            }
        }
    }

    fun onUserManualPause() {
        endTrackTransition()
        audioOutputObserver?.coordinator?.onUserManualPause()
    }

    fun onUserManualPlay() {
        audioOutputObserver?.coordinator?.onUserManualPlay()
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val requireForeground = BackgroundTransitionPolicy.shouldKeepForegroundOnNotificationUpdate(
            startInForegroundRequired = startInForegroundRequired,
            isTransitioningTrack = isTransitioningTrack
        )
        try {
            super.onUpdateNotification(session, requireForeground)
        } catch (_: IllegalStateException) {
            endTrackTransition()
            val fallbackNotif = lastMediaNotification
            if (fallbackNotif != null) {
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                    nm?.notify(1001, fallbackNotif)
                }
            } else {
                runCatching { super.onUpdateNotification(session, false) }
            }
        }
    }

    private fun repromoteForeground() {
        val notification = lastMediaNotification ?: return
        if (!::player.isInitialized) return
        try {
            if (player.mediaItemCount == 0) return
            if (!(isTransitioningTrack || player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING))) return
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                startForeground(1001, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(1001, notification)
            }
        } catch (_: Exception) {}
    }

    fun setAudioOffloadImmediate(enableOffload: Boolean) {
        if (!::player.isInitialized) return
        updateAudioOffload(enableOffload)
    }

    private fun updateAudioOffload(enableOffload: Boolean) {
        if (!::player.isInitialized) return
        if (lastOffloadEnabled == enableOffload) return
        lastOffloadEnabled = enableOffload
        val mode = if (enableOffload) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val prefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(mode)
            .setIsGaplessSupportRequired(false)
            .setIsSpeedChangeSupportRequired(false)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(prefs)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        val httpDataSourceFactory = YouTubeHttpDataSource.Factory()

        playerCache = PlayerCacheProvider.get(this)

        val upstreamFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(requireNotNull(playerCache))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val mergedMediaSourceFactory = createMergedMediaSourceFactory(cacheDataSourceFactory, upstreamFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val loadControl = AudioBurstLoadControl(60_000, 120_000, 1_500, 3_000, 32 * 1024 * 1024, 3_000)

        val djFilter = com.example.tsuki.playback.audio.DjTransitionFilterAudioProcessor()
        primaryDjFilter = djFilter
        val mixProcessor = com.example.tsuki.playback.audio.SingleClockMixAudioProcessor()
        singleClockMixProcessor = mixProcessor

        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessorChain(
                        com.example.tsuki.playback.audio.SafeAudioProcessorChain(
                            arrayOf(
                                djFilter,
                                mixProcessor,
                                com.example.tsuki.playback.audio.SleepFadeAudioProcessor(),
                                com.example.tsuki.playback.audio.NormalizationAudioProcessor()
                            )
                        )
                    )
                    .build()
            }
        }.setEnableDecoderFallback(true)

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mergedMediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .build()
        player.trackSinkLatency(mixProcessor)

        val eqPrefs = com.example.tsuki.data.local.PlayerPreferences(this)
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        suspend fun reapplyEq() {
            try {
                val enabled = eqPrefs.eqEnabled.first()
                val bands = eqPrefs.eqBandLevels.first()
                bands.forEachIndexed { index, level -> AudioEqualizerHelper.setBandLevel(index, level) }
                AudioEqualizerHelper.setBassBoostStrength(eqPrefs.eqBassBoost.first())
                AudioEqualizerHelper.setVirtualizerStrength(eqPrefs.eqVirtualizer.first())
                AudioEqualizerHelper.setOutputGainMb(eqPrefs.eqOutputGainMb.first())
                AudioEqualizerHelper.setEnabled(enabled)
            } catch (_: Exception) {}
        }

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != 0) {
                    AudioEqualizerHelper.initAudioEffects(audioSessionId)
                    serviceScope?.launch { reapplyEq() }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                volumeKeys?.update()
                if (isPlaying) {
                    endTrackTransition()
                    serviceMainHandler.post { repromoteForeground() }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    val hasNext = delegatingForwardingPlayer?.hasNextMediaItem() == true
                    val stopAtEnd = PlayerController.peekInstance()?.isSleepAtSongEnd() == true
                    if (hasNext && !stopAtEnd) {
                        beginTrackTransition()
                    }
                } else if (playbackState == Player.STATE_BUFFERING) {
                    serviceMainHandler.post { repromoteForeground() }
                } else if (playbackState == Player.STATE_READY && !player.playWhenReady) {
                    endTrackTransition()
                }
            }
        }
        activePlayerListener = listener
        player.addListener(listener)

        try {
            if (player.audioSessionId != 0) {
                AudioEqualizerHelper.initAudioEffects(player.audioSessionId)
            }
            serviceScope?.launch {
                combine(
                    eqPrefs.eqEnabled,
                    eqPrefs.eqBandLevels,
                    eqPrefs.eqBassBoost,
                    eqPrefs.eqVirtualizer,
                    eqPrefs.eqOutputGainMb
                ) { enabled, bands, bass, virt, gain ->
                    bands.forEachIndexed { index, level -> AudioEqualizerHelper.setBandLevel(index, level) }
                    AudioEqualizerHelper.setBassBoostStrength(bass)
                    AudioEqualizerHelper.setVirtualizerStrength(virt)
                    AudioEqualizerHelper.setOutputGainMb(gain)
                    AudioEqualizerHelper.setEnabled(enabled)
                }.collect {}
            }
            serviceScope?.launch {
                eqPrefs.skipSilenceEnabled.collect { enabled ->
                    withContext(Dispatchers.Main) {
                        player.skipSilenceEnabled = enabled
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("TSukiPlaybackService", "EQ init failed: ${e.message}")
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            putExtra("open_player", true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val cbScope = serviceScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val callback = AutoLibrarySessionCallback(this, cbScope)

        val forwarding = object : com.example.tsuki.playback.audio.DelegatingForwardingPlayer(player) {
            override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
                super.setShuffleModeEnabled(shuffleModeEnabled)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.example.tsuki.di.koinGet<PlayerController>().setShuffleInternal(shuffleModeEnabled)
                }
            }

            override fun setRepeatMode(repeatMode: Int) {
                super.setRepeatMode(repeatMode)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.example.tsuki.di.koinGet<PlayerController>().setRepeatModeInternal(repeatMode)
                }
            }

            override fun hasNextMediaItem(): Boolean {
                val ctrl = com.example.tsuki.di.koinGet<PlayerController>()
                val s = ctrl.uiState.value
                return s.queue.isNotEmpty() && (s.queueIndex < s.queue.lastIndex || s.repeatMode != Player.REPEAT_MODE_OFF || s.shuffleEnabled)
            }

            override fun hasPreviousMediaItem(): Boolean {
                val ctrl = com.example.tsuki.di.koinGet<PlayerController>()
                val s = ctrl.uiState.value
                return s.queue.isNotEmpty() && (s.queueIndex > 0 || s.repeatMode != Player.REPEAT_MODE_OFF || s.shuffleEnabled)
            }

            override fun seekToNextMediaItem() {
                android.util.Log.d("TSukiMediaButton", "seekToNextMediaItem")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.example.tsuki.di.koinGet<PlayerController>().playNext()
                }
            }

            override fun seekToPreviousMediaItem() {
                android.util.Log.d("TSukiMediaButton", "seekToPreviousMediaItem")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.example.tsuki.di.koinGet<PlayerController>().playPrevious()
                }
            }

            override fun seekToNext() {
                android.util.Log.d("TSukiMediaButton", "seekToNext")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.example.tsuki.di.koinGet<PlayerController>().playNext()
                }
            }

            override fun seekToPrevious() {
                android.util.Log.d("TSukiMediaButton", "seekToPrevious")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.example.tsuki.di.koinGet<PlayerController>().playPrevious()
                }
            }

            override fun pause() {
                super.pause()
                if (!isExecutingAutoAction) {
                    audioOutputObserver?.coordinator?.onUserManualPause()
                }
            }

            override fun play() {
                super.play()
                if (!isExecutingAutoAction) {
                    audioOutputObserver?.coordinator?.onUserManualPlay()
                }
            }
        }
        delegatingForwardingPlayer = forwarding

        mediaLibrarySession = MediaLibrarySession.Builder(this, forwarding, callback)
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(CoilMediaBitmapLoader(applicationContext, cbScope))
            .build()

        val observer = com.example.tsuki.playback.audio.AudioOutputObserver(
            context = this,
            isPlaying = {
                PlayerController.peekInstance()?.uiState?.value?.isPlaying == true ||
                    (::player.isInitialized && player.isPlaying)
            },
            onPausePlayback = {
                isExecutingAutoAction = true
                try {
                    if (::player.isInitialized && player.isPlaying) {
                        player.pause()
                    }
                } finally {
                    isExecutingAutoAction = false
                }
            },
            onResumePlayback = {
                isExecutingAutoAction = true
                try {
                    if (::player.isInitialized && !player.isPlaying && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED) {
                        player.play()
                    }
                } finally {
                    isExecutingAutoAction = false
                }
            }
        )
        observer.start()
        audioOutputObserver = observer

        serviceScope?.launch {
            eqPrefs.pauseOnMute.collect { enabled ->
                audioOutputObserver?.setEnabled(enabled)
            }
        }

        serviceScope?.launch {
            val savedOutput = runCatching { eqPrefs.preferredAudioOutput.first() }.getOrNull()
            if (savedOutput != null) {
                withContext(Dispatchers.Main) {
                    val ok = applyAudioOutputPreference(savedOutput, persist = false)
                    if (!ok) {
                        serviceScope?.launch { eqPrefs.setPreferredAudioOutput(null) }
                    }
                }
            }
        }

        volumeKeys = ScreenOffVolumeKeySession(
            context = this,
            player = { delegatingForwardingPlayer },
            isCarConnected = {
                mediaLibrarySession?.connectedControllers
                    ?.any { it.packageName == ANDROID_AUTO_PACKAGE } == true
            }
        )
        serviceScope?.launch {
            eqPrefs.volumeKeyTrackSkip.collect { enabled ->
                withContext(Dispatchers.Main) { volumeKeys?.enabled = enabled }
            }
        }

        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val devCb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                volumeKeys?.update()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                volumeKeys?.update()
                val activePref = currentPreferredAudioPref ?: return
                if (resolveAudioDeviceInfo(this@TSukiPlaybackService, activePref) == null) {
                    serviceMainHandler.post {
                        val stillActive = currentPreferredAudioPref ?: return@post
                        if (resolveAudioDeviceInfo(this@TSukiPlaybackService, stillActive) == null) {
                            applyAudioOutputPreference(null, persist = true)
                        }
                    }
                }
            }
        }
        routeDeviceCallback = devCb
        runCatching { am?.registerAudioDeviceCallback(devCb, serviceMainHandler) }

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId("tsuki_playback")
            .setChannelName(R.string.notification_channel_playback)
            .setNotificationId(1001)
            .build()

        val cachingProvider = object : MediaNotification.Provider {
            override fun createNotification(
                session: MediaSession,
                mediaButtonPreferences: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val safeCallback = MediaNotification.Provider.Callback { updated ->
                    lastMediaNotification = updated.notification
                    try {
                        onNotificationChangedCallback.onNotificationChanged(updated)
                    } catch (_: IllegalStateException) {
                        runCatching {
                            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                            nm?.notify(updated.notificationId, updated.notification)
                        }
                    }
                }
                return notificationProvider.createNotification(
                    session,
                    mediaButtonPreferences,
                    actionFactory,
                    safeCallback
                ).also { lastMediaNotification = it.notification }
            }

            override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean {
                return notificationProvider.handleCustomCommand(session, action, extras)
            }
        }

        setMediaNotificationProvider(cachingProvider)
        val controller = com.example.tsuki.di.koinGet<PlayerController>()
        serviceScope?.launch {
            controller.uiState
                .map { Triple(it.shuffleEnabled, it.repeatMode, it.isPlaying) }
                .distinctUntilChanged()
                .collect { (shuffleEnabled, repeatMode, isPlaying) ->
                    val session = mediaLibrarySession ?: return@collect
                    val shuffleIcon = if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
                    val repeatIcon = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                        Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                        else -> CommandButton.ICON_REPEAT_OFF
                    }
                    val playPauseIcon = if (isPlaying) CommandButton.ICON_PAUSE else CommandButton.ICON_PLAY
                    val buttons = listOf(
                        CommandButton.Builder(shuffleIcon)
                            .setPlayerCommand(Player.COMMAND_SET_SHUFFLE_MODE)
                            .build(),
                        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                            .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                            .build(),
                        CommandButton.Builder(playPauseIcon)
                            .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                            .build(),
                        CommandButton.Builder(CommandButton.ICON_NEXT)
                            .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                            .build(),
                        CommandButton.Builder(repeatIcon)
                            .setPlayerCommand(Player.COMMAND_SET_REPEAT_MODE)
                            .build()
                    )
                    withContext(Dispatchers.Main) {
                        session.setCustomLayout(buttons)
                    }
                }
        }
        serviceScope?.launch {
            controller.uiState
                .map { s ->
                    val t = s.currentTrack
                    WidgetSyncSignal(
                        mediaId = t?.let { it.videoId ?: it.id }.orEmpty(),
                        title = t?.title.orEmpty(),
                        artist = t?.artist.orEmpty(),
                        artworkUrl = t?.artworkUrl.orEmpty(),
                        isPlaying = s.isPlaying,
                        shuffle = s.shuffleEnabled,
                        repeatMode = s.repeatMode,
                        hasTrack = t != null
                    )
                }
                .distinctUntilChanged()
                .collect { sig ->
                    if (!com.example.tsuki.ui.widget.TSukiWidgetManager.hasAnyActiveWidgets(this@TSukiPlaybackService)) {
                        return@collect
                    }
                    val fav = if (sig.mediaId.isNotBlank()) {
                        runCatching {
                            com.example.tsuki.di.koinGet<com.example.tsuki.data.local.FavoritesManager>().isFavorite(sig.mediaId)
                        }.getOrDefault(false)
                    } else false
                    com.example.tsuki.ui.widget.TSukiWidgetManager.onPlaybackStateChanged(
                        context = this@TSukiPlaybackService,
                        title = sig.title,
                        artist = sig.artist,
                        artworkUrl = sig.artworkUrl,
                        mediaId = sig.mediaId,
                        isPlaying = sig.isPlaying,
                        shuffle = sig.shuffle,
                        repeatMode = sig.repeatMode,
                        isFavorite = fav,
                        hasTrack = sig.hasTrack
                    )
                }
        }
        serviceScope?.launch {
            val playbackParamsFlow = combine(
                controller.uiState.map {
                    Triple(
                        it.isVideoMode,
                        it.playbackSpeed,
                        it.playbackPitchSemitones
                    )
                }.distinctUntilChanged(),
                controller.sleepTimerState.map { it.endsAtMillis != null }.distinctUntilChanged()
            ) { params, sleepActive -> params to sleepActive }
            combine(
                eqPrefs.eqEnabled,
                eqPrefs.loudnessNormalizerLevel,
                eqPrefs.skipSilenceEnabled,
                eqPrefs.crossfadeEnabled,
                playbackParamsFlow
            ) { eqOn, normLevel, skipSilence, crossfadeOn, (params, sleepActive) ->
                val (isVideo, speed, pitch) = params
                AudioOffloadPolicy.shouldEnableOffload(
                    eqEnabled = eqOn,
                    normalizerLevel = normLevel,
                    skipSilenceEnabled = skipSilence,
                    crossfadeEnabled = crossfadeOn,
                    sleepFadeActive = sleepActive,
                    playbackSpeed = speed,
                    playbackPitchSemitones = pitch,
                    isVideoMode = isVideo
                )
            }.distinctUntilChanged().collect { shouldOffload ->
                withContext(Dispatchers.Main) {
                    updateAudioOffload(shouldOffload)
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            PlayerController.peekInstance()?.persistCurrentQueueSnapshot()
            serviceScope?.launch { com.example.tsuki.playback.automix.NeuralAutoMixEngine.release() }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val shouldStop = if (::player.isInitialized) {
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = player.isPlaying,
                playWhenReady = player.playWhenReady,
                playbackState = player.playbackState,
                isTransitioningTrack = isTransitioningTrack
            )
        } else {
            true
        }
        if (!shouldStop) {
            repromoteForeground()
            return
        }
        endTrackTransition()
        if (::player.isInitialized) {
            player.pause()
            player.stop()
            player.clearMediaItems()
        }
        com.example.tsuki.discord.DiscordPresenceManager.clearAndStop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    fun swapPlayer(newPlayer: ExoPlayer) {
        val old = player
        val listener = activePlayerListener
        if (listener != null) {
            old.removeListener(listener)
            newPlayer.addListener(listener)
        }
        val oldPosInfo = Player.PositionInfo(
            null,
            old.currentMediaItemIndex,
            old.currentMediaItem,
            null,
            old.currentPeriodIndex,
            old.currentPosition,
            old.contentPosition,
            old.currentAdGroupIndex,
            old.currentAdIndexInAdGroup
        )
        newPlayer.skipSilenceEnabled = old.skipSilenceEnabled
        delegatingForwardingPlayer?.swapDelegate(newPlayer)
        player = newPlayer
        lastOffloadEnabled = false
        old.volume = 0f
        old.stop()
        val attrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        newPlayer.setAudioAttributes(attrs, true)
        if (newPlayer.audioSessionId != 0) {
            AudioEqualizerHelper.promoteSecondaryAudioEffects(newPlayer.audioSessionId)
        }
        delegatingForwardingPlayer?.notifyMediaItemChanged(
            newPlayer.currentMediaItem,
            Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
            oldPosInfo
        )
        old.release()
    }

    override fun onDestroy() {
        endTrackTransition()
        serviceMainHandler.removeCallbacksAndMessages(null)
        activePlayerListener?.let { listener ->
            if (::player.isInitialized) {
                runCatching { player.removeListener(listener) }
            }
        }
        activePlayerListener = null
        volumeKeys?.release()
        volumeKeys = null
        if (instance === this) {
            instance = null
        }
        try {
            audioOutputObserver?.stop()
        } catch (_: Exception) {}
        audioOutputObserver = null
        routeDeviceCallback?.let { cb ->
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            runCatching { am?.unregisterAudioDeviceCallback(cb) }
        }
        routeDeviceCallback = null
        currentPreferredAudioDevice = null
        currentPreferredAudioPref = null
        serviceScope?.let { try { it.cancel() } catch (_: Exception) {} }
        serviceScope = null
        com.example.tsuki.discord.DiscordPresenceManager.clearAndStop()
        try { AudioEqualizerHelper.release() } catch (_: Exception) {}
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }

    private class CoilMediaBitmapLoader(
        private val appContext: Context,
        private val scope: CoroutineScope
    ) : BitmapLoader {
        override fun supportsMimeType(mimeType: String): Boolean =
            mimeType.startsWith("image/", ignoreCase = true)

        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
            val future = SettableFuture.create<Bitmap>()
            scope.launch(Dispatchers.IO) {
                try {
                    val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
                    if (bmp != null) future.set(bmp)
                    else future.setException(IllegalArgumentException("Could not decode image bytes"))
                } catch (e: Exception) {
                    future.setException(e)
                }
            }
            return future
        }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            val future = SettableFuture.create<Bitmap>()
            val isSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
            val targetPx = if (isSaver) com.example.tsuki.ui.components.DATA_SAVER_LIST_ARTWORK_PX else 512
            val rawUrl = uri.toString()
            val resolvedUrl = if (isSaver) {
                com.example.tsuki.ui.components.optimizeListThumbnail(rawUrl, dataSaver = true) ?: rawUrl
            } else {
                rawUrl
            }
            val loader = SingletonImageLoader.get(appContext)
            val memHit = loader.memoryCache?.get(coil3.memory.MemoryCache.Key("${resolvedUrl}_$targetPx"))
            val memBmp = memHit?.let { v ->
                when (val img = v.image) {
                    is BitmapImage -> img.bitmap
                    is DrawableImage -> (img.drawable as? BitmapDrawable)?.bitmap
                        ?: runCatching { img.drawable.toBitmap() }.getOrNull()
                    else -> null
                }
            }
            if (memBmp != null) {
                future.set(memBmp)
                return future
            }
            scope.launch(Dispatchers.IO) {
                try {
                    val req = ImageRequest.Builder(appContext)
                        .data(resolvedUrl)
                        .diskCacheKey(resolvedUrl)
                        .size(targetPx, targetPx)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(req)
                    if (result is SuccessResult) {
                        val bmp = when (val img = result.image) {
                            is BitmapImage -> img.bitmap
                            is DrawableImage -> (img.drawable as? BitmapDrawable)?.bitmap
                                ?: runCatching { img.drawable.toBitmap() }.getOrNull()
                            else -> null
                        }
                        if (bmp != null) {
                            future.set(bmp)
                        } else {
                            future.setException(IllegalStateException("Null bitmap from Coil"))
                        }
                    } else {
                        future.setException(IllegalStateException("Coil image load failed for $resolvedUrl"))
                    }
                } catch (e: Exception) {
                    future.setException(e)
                }
            }
            return future
        }
    }
}