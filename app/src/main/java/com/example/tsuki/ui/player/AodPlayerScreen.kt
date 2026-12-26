package com.example.tsuki.ui.player

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.BatteryManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Battery3Bar
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.audio.AudioOutputDevice
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.ui.components.M3WavySlider
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.util.DisplayRefreshRateManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val AUTO_DIM_TIMEOUT_MS = 5000L
private const val AUTO_DIM_ALPHA = 0.55f
private const val DIM_BRIGHTNESS = 0.15f
private const val PAUSED_SCREEN_ON_TIMEOUT_MS = 15_000L
private const val SHAKE_THRESHOLD = 32f
private const val SLIDE_COMPLETE_FRACTION = 0.85f
private const val MINUTE_MS = 60_000L
internal const val AOD_PIXEL_SHIFT_MAX_DP = 8

private val AodPillColor = Color.White.copy(alpha = 0.10f)
private val AodMutedColor = Color.White.copy(alpha = 0.65f)

internal data class AodLyricLines(val current: String?, val next: String?)

private data class AodBattery(val percent: Int, val isCharging: Boolean)

internal fun formatAodTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

internal fun computeAodPixelShift(minuteTick: Int): DpOffset = DpOffset(
    x = (AOD_PIXEL_SHIFT_MAX_DP * sin(minuteTick * 0.7)).dp,
    y = (AOD_PIXEL_SHIFT_MAX_DP * cos(minuteTick * 0.45)).dp
)

internal fun resolveAodLyricLines(lyrics: List<LyricsEntry>, positionMs: Long): AodLyricLines? {
    if (lyrics.isEmpty() || lyrics.last().time <= 0L) return null
    val found = lyrics.binarySearch { it.time.compareTo(positionMs) }
    var index = if (found >= 0) found else -found - 2
    while (index in 0 until lyrics.lastIndex && lyrics[index + 1].time <= positionMs) index++
    return AodLyricLines(
        current = lyrics.getOrNull(index)?.text?.trim()?.takeIf { it.isNotEmpty() },
        next = (index + 1..lyrics.lastIndex).firstNotNullOfOrNull { i ->
            lyrics[i].text.trim().takeIf { it.isNotEmpty() }
        }
    )
}

internal fun resolveAodNextTrack(
    queue: List<MediaTrack>,
    queueIndex: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int
): MediaTrack? {
    if (shuffleEnabled || repeatMode == Player.REPEAT_MODE_ONE || queueIndex !in queue.indices) return null
    return queue.getOrNull(queueIndex + 1)
        ?: queue.first().takeIf { repeatMode == Player.REPEAT_MODE_ALL && queue.size > 1 }
}

private fun Intent?.toAodBattery(): AodBattery? {
    val level = this?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = this?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    if (level < 0 || scale <= 0) return null
    val status = this?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return AodBattery(
        percent = level * 100 / scale,
        isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    )
}

private fun AodBattery.icon(): ImageVector = when {
    isCharging -> Icons.Rounded.BatteryChargingFull
    percent >= 80 -> Icons.Rounded.BatteryFull
    percent >= 50 -> Icons.Rounded.Battery5Bar
    percent >= 20 -> Icons.Rounded.Battery3Bar
    else -> Icons.Rounded.BatteryAlert
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AodPlayerScreen(
    track: MediaTrack,
    lyrics: List<LyricsEntry>,
    isPlaying: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    accentColor: Color,
    nextTrack: MediaTrack?,
    audioOutputDevice: AudioOutputDevice,
    isAudioOutputOpen: Boolean,
    sleepRemainingMs: Long?,
    onOpenAudioOutput: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var isLocked by remember { mutableStateOf(false) }
    var lastInteractionAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isDimmed by remember { mutableStateOf(false) }
    var isTouching by remember { mutableStateOf(false) }
    var battery by remember { mutableStateOf<AodBattery?>(null) }

    val activity = remember(context) {
        var currentContext = context
        while (currentContext is android.content.ContextWrapper) {
            if (currentContext is Activity) break
            currentContext = currentContext.baseContext
        }
        currentContext as? Activity
    }

    fun resetInteraction() {
        lastInteractionAt = System.currentTimeMillis()
        isDimmed = false
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)
        activity?.let { DisplayRefreshRateManager.applyAodRefreshRate(it) }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            activity?.setShowWhenLocked(true)
            activity?.setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window?.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        onDispose {
            window?.clearFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
            )
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                activity?.setShowWhenLocked(false)
                activity?.setTurnScreenOn(false)
            } else {
                @Suppress("DEPRECATION")
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            }
            window?.attributes = window?.attributes?.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            activity?.let { DisplayRefreshRateManager.restoreAfterAod(it) }
        }
    }

    LaunchedEffect(isPlaying, lastInteractionAt) {
        val window = activity?.window ?: return@LaunchedEffect
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!isPlaying) {
            delay(PAUSED_SCREEN_ON_TIMEOUT_MS)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(isDimmed) {
        val window = activity?.window ?: return@LaunchedEffect
        window.attributes = window.attributes.apply {
            screenBrightness = if (isDimmed) DIM_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    LaunchedEffect(lastInteractionAt, isLocked, isTouching, isAudioOutputOpen) {
        if (!isDimmed && !isTouching && !isAudioOutputOpen) {
            val timeout = if (isLocked) 3000L else AUTO_DIM_TIMEOUT_MS
            delay(timeout)
            isDimmed = true
        }
    }

    DisposableEffect(isLocked) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer == null) return@DisposableEffect onDispose { }
        var lastX = 0f
        var lastY = 0f
        var lastZ = 0f
        var first = true
        var lastShakeAt = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (first) {
                    lastX = event.values[0]; lastY = event.values[1]; lastZ = event.values[2]
                    first = false
                    return
                }
                val delta = abs(event.values[0] - lastX) + abs(event.values[1] - lastY) + abs(event.values[2] - lastZ)
                lastX = event.values[0]; lastY = event.values[1]; lastZ = event.values[2]
                val now = System.currentTimeMillis()
                if (delta > SHAKE_THRESHOLD && now - lastShakeAt > 1000L) {
                    lastShakeAt = now
                    isLocked = false
                    resetInteraction()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (isLocked) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose { sensorManager.unregisterListener(listener) }
    }

    DisposableEffect(Unit) {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val initialSticky = context.registerReceiver(null, filter)
        battery = initialSticky.toAodBattery()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                battery = intent.toAodBattery()
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    BackHandler(enabled = true) {
        if (isLocked) resetInteraction() else onExit()
    }

    val isAmbient = isDimmed || isLocked
    val motion = MaterialTheme.motionScheme
    val contentAlpha by animateFloatAsState(
        targetValue = if (isDimmed) AUTO_DIM_ALPHA else 1f,
        animationSpec = motion.slowEffectsSpec(),
        label = "aodContentFade"
    )
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(MINUTE_MS - value % MINUTE_MS)
        }
    }
    val shiftTarget = computeAodPixelShift((nowMs / MINUTE_MS).toInt())
    val shiftX by animateDpAsState(shiftTarget.x, motion.slowSpatialSpec(), label = "aodShiftX")
    val shiftY by animateDpAsState(shiftTarget.y, motion.slowSpatialSpec(), label = "aodShiftY")

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var volumeOverlayText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(volumeOverlayText) {
        if (volumeOverlayText != null) {
            delay(1200L)
            volumeOverlayText = null
        }
    }
    val latestOnPlayPause by rememberUpdatedState(onPlayPause)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = { resetInteraction() },
                    onDoubleTap = {
                        resetInteraction()
                        if (!isLocked) latestOnPlayPause()
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (isLocked) return@awaitEachGesture
                    isTouching = true
                    resetInteraction()
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                    isTouching = false
                    resetInteraction()
                }
            }
            .pointerInput(isLocked) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (isLocked) return@awaitEachGesture
                    var isVerticalDrag = false
                    var dragX = 0f
                    var dragY = 0f
                    var volumeAccum = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!isVerticalDrag && change.isConsumed) break
                        val delta = change.positionChange()
                        if (!isVerticalDrag) {
                            dragX += delta.x
                            dragY += delta.y
                            isVerticalDrag = abs(dragY) > viewConfiguration.touchSlop && abs(dragY) > abs(dragX) * 1.4f
                        }
                        if (isVerticalDrag) {
                            change.consume()
                            volumeAccum += delta.y
                            val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                            val step = size.height / (maxVol * 2.2f)
                            if (abs(volumeAccum) >= step) {
                                val steps = (volumeAccum / step).toInt()
                                volumeAccum -= steps * step
                                val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                val newVol = (current - steps).coerceIn(0, maxVol)
                                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                                volumeOverlayText = "${(newVol.toFloat() / maxVol * 100).toInt()}%"
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentAlpha
                    translationX = shiftX.toPx()
                    translationY = shiftY.toPx()
                }
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            val isLandscape = maxWidth > maxHeight
            val clockSize by animateDpAsState(
                targetValue = when {
                    isLandscape -> if (isAmbient) 112.dp else 80.dp
                    maxHeight < 620.dp -> if (isAmbient) 112.dp else 64.dp
                    else -> if (isAmbient) 136.dp else 88.dp
                },
                animationSpec = motion.defaultSpatialSpec(),
                label = "aodClockSize"
            )

            val statusRow: @Composable () -> Unit = {
                AodStatusRow(
                    battery = battery,
                    audioOutputDevice = audioOutputDevice,
                    sleepRemainingMs = sleepRemainingMs,
                    onOpenAudioOutput = onOpenAudioOutput,
                    onExit = onExit
                )
            }
            val header: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AodClock(nowMs = nowMs, digitSize = clockSize, accentColor = accentColor)
                    AodReveal(visible = !isAmbient) {
                        AodArtwork(
                            url = track.artworkUrl,
                            size = clockSize * 1.8f,
                            accentColor = accentColor,
                            modifier = Modifier.padding(start = 20.dp)
                        )
                    }
                }
            }
            val nowPlaying: @Composable () -> Unit = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AodMutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AodLyrics(lyrics = lyrics, positionMs = positionMs, accentColor = accentColor, showNext = !isAmbient)
                    Spacer(Modifier.height(8.dp))
                    Crossfade(targetState = isAmbient, animationSpec = motion.defaultEffectsSpec(), label = "aodProgress") { ambient ->
                        if (ambient) {
                            LinearProgressIndicator(
                                progress = {
                                    val duration = durationMs()
                                    if (duration > 0L) (positionMs().toFloat() / duration).coerceIn(0f, 1f) else 0f
                                },
                                color = accentColor,
                                trackColor = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        } else {
                            AodSliderSection(
                                positionMs = positionMs,
                                durationMs = durationMs,
                                accentColor = accentColor,
                                isPlaying = isPlaying,
                                onSeek = onSeek
                            )
                        }
                    }
                    AodReveal(visible = !isAmbient) {
                        AodControls(
                            isPlaying = isPlaying,
                            accentColor = accentColor,
                            onPlayPause = onPlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext
                        )
                    }
                }
            }
            val nextPill: @Composable () -> Unit = {
                AodReveal(visible = !isAmbient && nextTrack != null) {
                    nextTrack?.let { AodNextPill(track = it, onClick = onNext) }
                }
            }
            val lockPill: @Composable () -> Unit = {
                AodSlidePill(
                    text = stringResource(R.string.aod_slide_to_lock),
                    icon = Icons.Rounded.Lock,
                    accentColor = accentColor,
                    onComplete = {
                        isLocked = true
                        resetInteraction()
                    }
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                AodReveal(visible = !isAmbient) { statusRow() }
                if (isLandscape) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            header()
                            AodReveal(visible = !isAmbient) { lockPill() }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            nowPlaying()
                            nextPill()
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                    header()
                    Spacer(Modifier.weight(0.5f))
                    nowPlaying()
                    nextPill()
                    Spacer(Modifier.weight(1f))
                    AodReveal(visible = !isAmbient) { lockPill() }
                }
            }

            if (isLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { resetInteraction() } }
                )
                AodSlidePill(
                    text = stringResource(R.string.aod_slide_to_unlock),
                    icon = Icons.Rounded.LockOpen,
                    accentColor = accentColor,
                    onComplete = {
                        isLocked = false
                        resetInteraction()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        AnimatedVisibility(
            visible = volumeOverlayText != null,
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(color = Color(0xFF1C1C20), contentColor = Color.White, shape = MaterialTheme.shapes.large) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = accentColor)
                    Text(volumeOverlayText.orEmpty(), style = MaterialTheme.typography.titleMedium.tabularNums())
                }
            }
        }
    }
}

@Composable
private fun AodReveal(visible: Boolean, content: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandIn(motion.defaultSpatialSpec(), Alignment.Center),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkOut(motion.defaultSpatialSpec(), Alignment.Center)
    ) { content() }
}

@Composable
private fun AodStatusRow(
    battery: AodBattery?,
    audioOutputDevice: AudioOutputDevice,
    sleepRemainingMs: Long?,
    onOpenAudioOutput: () -> Unit,
    onExit: () -> Unit
) {
    val labelStyle = MaterialTheme.typography.labelLarge.tabularNums()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (battery != null) {
            AodStatusLabel(
                icon = battery.icon(),
                iconDescription = stringResource(
                    if (battery.isCharging) R.string.aod_battery_charging else R.string.aod_battery
                ),
                text = "${battery.percent}%"
            )
        }
        if (sleepRemainingMs != null) {
            AodStatusLabel(
                icon = Icons.Rounded.Bedtime,
                iconDescription = stringResource(R.string.player_sleep),
                text = if (sleepRemainingMs < 0L) stringResource(R.string.aod_sleep_end) else formatAodTime(sleepRemainingMs)
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            Surface(
                onClick = onOpenAudioOutput,
                shape = CircleShape,
                color = AodPillColor,
                contentColor = Color.White
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        audioOutputDevice.kind.icon(),
                        contentDescription = stringResource(R.string.audio_output_label),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(audioOutputDevice.name, style = labelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        IconButton(onClick = onExit) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.aod_exit), tint = AodMutedColor)
        }
    }
}

@Composable
private fun AodStatusLabel(icon: ImageVector, iconDescription: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = iconDescription, tint = AodMutedColor, modifier = Modifier.size(18.dp))
        Text(text, color = AodMutedColor, style = MaterialTheme.typography.labelLarge.tabularNums(), maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AodClock(nowMs: Long, digitSize: Dp, accentColor: Color) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val now = Date(nowMs)
    val is24h = android.text.format.DateFormat.is24HourFormat(context)
    val datePattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
    val dateText = SimpleDateFormat(if (is24h) datePattern else "$datePattern · a", locale).format(now)
    val fontSize = with(LocalDensity.current) { digitSize.toSp() }
    val digitStyle = MaterialTheme.typography.displayLargeEmphasized.tabularNums().copy(
        fontSize = fontSize,
        lineHeight = fontSize * 0.9f
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(SimpleDateFormat(if (is24h) "HH" else "hh", locale).format(now), color = accentColor, style = digitStyle, maxLines = 1)
        Text(SimpleDateFormat("mm", locale).format(now), color = Color.White, style = digitStyle, maxLines = 1)
        Text(dateText, color = AodMutedColor, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun AodArtwork(url: String?, size: Dp, accentColor: Color, modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.25f
                    scaleY = 1.25f
                }
                .background(Brush.radialGradient(listOf(accentColor.copy(alpha = 0.28f), Color.Transparent)), CircleShape)
        )
        AsyncImage(
            model = rememberHiResImageModel(url),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Color(0xFF141418))
        )
    }
}

@Composable
private fun AodLyrics(lyrics: List<LyricsEntry>, positionMs: () -> Long, accentColor: Color, showNext: Boolean) {
    val latestPositionMs by rememberUpdatedState(positionMs)
    val lines by remember(lyrics) { derivedStateOf { resolveAodLyricLines(lyrics, latestPositionMs()) } }
    val shown = lines ?: return
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = shown,
        transitionSpec = {
            (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + fadeOut(motion.fastEffectsSpec()))
        },
        label = "aodLyrics",
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
    ) { target ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = target.current.orEmpty(),
                color = accentColor,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val next = target.next
            if (showNext && next != null) {
                Text(
                    text = next,
                    color = Color.White.copy(alpha = 0.5f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AodSliderSection(positionMs: () -> Long, durationMs: () -> Long, accentColor: Color, isPlaying: Boolean, onSeek: (Long) -> Unit) {
    val position = positionMs()
    val duration = durationMs()
    var localFraction by remember(duration) { mutableFloatStateOf(-1f) }
    val fraction = if (localFraction >= 0f) localFraction.coerceIn(0f, 1f) else {
        if (duration > 0) position.coerceIn(0L, duration).toFloat() / duration else 0f
    }
    val shown = (fraction * duration.coerceAtLeast(1L)).toLong()
    val timeStyle = MaterialTheme.typography.labelMedium.tabularNums()

    Column(modifier = Modifier.fillMaxWidth()) {
        M3WavySlider(
            value = fraction,
            onValueChange = { localFraction = it },
            onValueChangeFinished = {
                onSeek((localFraction.coerceIn(0f, 1f) * duration).toLong())
                localFraction = -1f
            },
            isPlaying = isPlaying && duration > 0,
            activeTrackColor = accentColor,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
            thumbColor = Color.White,
            waveAmplitude = 3.dp,
            waveLength = 30.dp,
            trackHeight = 4.dp
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatAodTime(shown), color = AodMutedColor, style = timeStyle)
            Text("-" + formatAodTime(duration - shown), color = AodMutedColor, style = timeStyle)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AodControls(
    isPlaying: Boolean,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrevious, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.player_previous), tint = Color.White, modifier = Modifier.size(36.dp))
        }
        FilledIconButton(
            onClick = onPlayPause,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = accentColor, contentColor = Color.Black),
            modifier = Modifier.size(72.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.common_play),
                modifier = Modifier.size(40.dp)
            )
        }
        IconButton(onClick = onNext, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.common_next), tint = Color.White, modifier = Modifier.size(36.dp))
        }
    }
}

@Composable
private fun AodNextPill(track: MediaTrack, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = AodPillColor, contentColor = Color.White) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(stringResource(R.string.player_queue_up_next), color = AodMutedColor, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Text(track.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AodSlidePill(
    text: String,
    icon: ImageVector,
    accentColor: Color,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnComplete by rememberUpdatedState(onComplete)
    val releaseSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val knobOffset = remember { Animatable(0f) }
    val pillWidth = 248.dp
    val knobSize = 40.dp
    val knobInset = 4.dp
    val travelPx = with(LocalDensity.current) { (pillWidth - knobSize - knobInset * 2).toPx() }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .size(width = pillWidth, height = 48.dp)
            .background(AodPillColor, CircleShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    latestOnComplete()
                    true
                }
            }
            .pointerInput(travelPx) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragged = (dragged + amount).coerceIn(0f, travelPx)
                        val target = dragged
                        scope.launch { knobOffset.snapTo(target) }
                    },
                    onDragEnd = {
                        scope.launch { knobOffset.animateTo(0f, releaseSpec) }
                        if (dragged >= travelPx * SLIDE_COMPLETE_FRACTION) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnComplete()
                        }
                    },
                    onDragCancel = { scope.launch { knobOffset.animateTo(0f, releaseSpec) } }
                )
            }
    ) {
        Text(
            text = text,
            color = AodMutedColor,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = knobSize + knobInset * 2, end = 12.dp)
                .graphicsLayer { alpha = 1f - (knobOffset.value / travelPx).coerceIn(0f, 1f) }
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(start = knobInset)
                .offset { IntOffset(knobOffset.value.roundToInt(), 0) }
                .size(knobSize)
                .background(accentColor, CircleShape)
        ) {
            Icon(icon, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
        }
    }
}
