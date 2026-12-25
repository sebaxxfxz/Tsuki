package com.example.tsuki.recognition

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil3.compose.AsyncImage
import com.example.tsuki.MainActivity
import com.example.tsuki.R
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.DarkModeSetting
import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.data.local.RecognitionHistoryManager
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.shazam.MusicRecognizer
import com.example.tsuki.shazam.RecognitionOutcome
import com.example.tsuki.ui.theme.TSukiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val ACTION_STOP = "com.example.tsuki.recognition.STOP_BUBBLE"
private const val CHANNEL_ID = "tsuki_floating_recognition"
private const val NOTIFICATION_ID = 2207
private const val RECOGNITION_MS = 8_000L

class FloatingRecognitionService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            runCatching {
                androidx.core.content.ContextCompat.startForegroundService(
                    context,
                    Intent(context, FloatingRecognitionService::class.java)
                )
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingRecognitionService::class.java))
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognitionJob: Job? = null
    private var overlay: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams
    private var match by mutableStateOf<RecognitionOutcome?>(null)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!promoteToForeground() || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (overlay == null) showOverlay()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        overlay?.let { view ->
            runCatching { getSystemService(WindowManager::class.java).removeView(view) }
        }
        overlay = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        RecognitionTileState.reset()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun promoteToForeground(): Boolean {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.rec_bubble_title), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val closeIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, FloatingRecognitionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.tsuki_ic_qs_recognize)
            .setContentTitle(getString(R.string.rec_bubble_title))
            .setSilent(true)
            .setOngoing(true)
            .addAction(0, getString(R.string.rec_bubble_close), closeIntent)
            .build()
        return try {
            val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            true
        } catch (e: SecurityException) {
            android.util.Log.w("FloatingRecognition", "Microphone foreground denied", e)
            false
        }
    }

    private fun showOverlay() {
        @Suppress("DEPRECATION")
        val windowType = if (Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = resources.displayMetrics.heightPixels / 3
        }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingRecognitionService)
            setViewTreeSavedStateRegistryOwner(this@FloatingRecognitionService)
            setContent { OverlayContent() }
        }
        runCatching { getSystemService(WindowManager::class.java).addView(view, params) }
            .onSuccess {
                overlay = view
                lifecycleRegistry.currentState = Lifecycle.State.RESUMED
                _isRunning.value = true
            }
            .onFailure { stopSelf() }
    }

    private fun moveBy(dx: Float, dy: Float) {
        val view = overlay ?: return
        params.x = (params.x + dx.roundToInt()).coerceIn(0, resources.displayMetrics.widthPixels - view.width)
        params.y = (params.y + dy.roundToInt()).coerceIn(0, resources.displayMetrics.heightPixels - view.height)
        runCatching { getSystemService(WindowManager::class.java).updateViewLayout(view, params) }
    }

    private fun snapToEdge() {
        val view = overlay ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        params.x = if (params.x + view.width / 2 < screenWidth / 2) 0 else screenWidth - view.width
        runCatching { getSystemService(WindowManager::class.java).updateViewLayout(view, params) }
    }

    private fun onBubbleTap() {
        if (recognitionJob?.isActive == true) {
            recognitionJob?.cancel()
            RecognitionTileState.reset()
            return
        }
        RecognitionTileState.update(RecognitionTileStatus.Listening)
        recognitionJob = scope.launch {
            val result = MusicRecognizer.recognizeFromMic(
                maxDurationMs = RECOGNITION_MS,
                attempts = 2,
                onProgress = { progress ->
                    if (progress >= 97) RecognitionTileState.update(RecognitionTileStatus.Processing)
                }
            )
            val outcome = result.getOrNull()
            if (outcome?.isMatch == true) {
                val title = outcome.title.orEmpty()
                val artist = outcome.artist.orEmpty()
                match = outcome
                RecognitionTileState.update(RecognitionTileStatus.Success(title, artist))
                withContext(Dispatchers.IO) {
                    com.example.tsuki.di.koinGet<RecognitionHistoryManager>().add(
                        RecognitionEntry(
                            title = title,
                            artist = artist,
                            album = outcome.album,
                            coverUrl = outcome.coverArtUrl,
                            shazamUrl = outcome.shazamUrl
                        )
                    )
                }
            } else {
                RecognitionTileState.reset()
                val message = if (result.isFailure) R.string.rec_bubble_error else R.string.rec_bubble_no_match
                Toast.makeText(this@FloatingRecognitionService, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun dismissMatch() {
        match = null
        RecognitionTileState.reset()
    }

    private fun play(outcome: RecognitionOutcome) {
        dismissMatch()
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                runCatching {
                    com.example.tsuki.di.koinGet<YouTubeExtractor>()
                        .searchVideos("${outcome.title.orEmpty()} ${outcome.artist.orEmpty()}")
                }.getOrDefault(emptyList())
            }
            if (results.isEmpty()) {
                Toast.makeText(this@FloatingRecognitionService, R.string.rec_not_found, Toast.LENGTH_SHORT).show()
                return@launch
            }
            com.example.tsuki.di.koinGet<PlayerController>().playQueue(results, 0, playAsVideo = false)
            runCatching {
                startActivity(
                    Intent(this@FloatingRecognitionService, MainActivity::class.java)
                        .putExtra("open_player", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }
        }
    }

    @Composable
    private fun OverlayContent() {
        val appearance = remember { AppearancePreferences(this) }
        val darkMode by appearance.darkMode.collectAsStateWithLifecycle(initialValue = DarkModeSetting.SYSTEM)
        val pureBlack by appearance.pureBlack.collectAsStateWithLifecycle(initialValue = false)
        val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
        val darkTheme = when (darkMode) {
            DarkModeSetting.LIGHT -> false
            DarkModeSetting.DARK -> true
            else -> systemDark
        }
        TSukiTheme(darkTheme = darkTheme, pureBlack = pureBlack) {
            val current = match
            if (current == null) Bubble() else MatchCard(current)
        }
    }

    private fun Modifier.draggableWindow(): Modifier = pointerInput(Unit) {
        detectDragGestures(onDragEnd = { snapToEdge() }) { change, amount ->
            change.consume()
            moveBy(amount.x, amount.y)
        }
    }

    @Composable
    private fun Bubble() {
        val status by RecognitionTileState.status.collectAsStateWithLifecycle()
        val busy = status is RecognitionTileStatus.Listening || status is RecognitionTileStatus.Processing
        val pulse = if (busy) {
            val transition = rememberInfiniteTransition(label = "bubblePulse")
            val scale by transition.animateFloat(
                initialValue = 0.88f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
                label = "bubbleScale"
            )
            scale
        } else 1f
        Surface(
            shape = CircleShape,
            color = if (busy) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                }
                .draggableWindow()
                .clip(CircleShape)
                .clickable { onBubbleTap() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (busy) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.rec_bubble_title)
                )
            }
        }
    }

    @Composable
    private fun MatchCard(outcome: RecognitionOutcome) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.width(300.dp).draggableWindow()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(
                        model = outcome.coverArtUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            outcome.title.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            outcome.artist.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { dismissMatch() }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.rec_bubble_close))
                    }
                }
                Button(onClick = { play(outcome) }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.common_play))
                }
            }
        }
    }
}
