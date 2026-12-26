package com.example.tsuki.ui.player

import com.example.tsuki.ui.theme.tabularNums
import androidx.lifecycle.repeatOnLifecycle

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.example.tsuki.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.M3WavySlider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


fun interpolatePlaybackPosition(
    sampledPositionMs: Long,
    elapsedRealtimeMs: Long,
    playbackSpeed: Float,
    durationMs: Long,
): Long {
    val sampled = sampledPositionMs.coerceAtLeast(0L)
    if (durationMs <= 0L) return sampled
    val boundedSample = sampled.coerceAtMost(durationMs)
    val elapsed = elapsedRealtimeMs.coerceAtLeast(0L)
    val speed = playbackSpeed.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val increment = (elapsed.toDouble() * speed).toLong()
    val remaining = durationMs - boundedSample
    return if (increment >= remaining) durationMs else boundedSample + increment
}

fun advanceSmoothSliderPosition(
    currentDisplayedMs: Long,
    targetSampleMs: Long,
    deltaFrameMs: Long,
    playbackSpeed: Float,
    durationMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
): Long {
    val safeTarget = if (durationMs > 0L) targetSampleMs.coerceIn(0L, durationMs) else targetSampleMs.coerceAtLeast(0L)
    if (durationMs <= 0L) return safeTarget
    val safeCurrent = currentDisplayedMs.coerceIn(0L, durationMs)
    if (!isPlaying) return safeTarget
    val drift = safeTarget - safeCurrent
    if (isBuffering) {
        return if (kotlin.math.abs(drift) > 1_200L) safeTarget else safeCurrent
    }
    if (drift < -1_200L || drift > 1_500L) {
        return safeTarget
    }
    val speed = playbackSpeed.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val dt = deltaFrameMs.coerceIn(0L, 100L)
    val baseStep = dt * speed
    val adjustedStep = when {
        drift < -400L -> 0.0
        drift < -120L -> baseStep * 0.55
        drift < -30L -> baseStep * 0.80
        drift > 80L -> baseStep + (drift * 0.12)
        else -> baseStep.toDouble()
    }
    val next = safeCurrent + adjustedStep.toLong().coerceAtLeast(0L)
    return next.coerceIn(0L, durationMs)
}

@Composable
fun PlayerSliderV9(
    currentPosition: Long,
    duration: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    playbackSpeed: Float = 1f,
    centerBadge: (@Composable () -> Unit)? = null,
    mixWindowStart: Float? = null,
    isMixing: Boolean = false
) {
    val latestPosition by rememberUpdatedState(currentPosition)
    val latestSpeed by rememberUpdatedState(playbackSpeed)
    val latestDuration by rememberUpdatedState(duration)
    val latestBuffering by rememberUpdatedState(isBuffering)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val interpolatedPositionState = remember { androidx.compose.runtime.mutableLongStateOf(currentPosition) }
    LaunchedEffect(currentPosition, isPlaying) {
        if (!isPlaying || duration <= 0L) {
            interpolatedPositionState.longValue = currentPosition
        }
    }
    LaunchedEffect(lifecycleOwner, isPlaying, duration) {
        if (isPlaying && duration > 0L) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                var lastFrameNanos = 0L
                while (true) {
                    kotlinx.coroutines.delay(120L)
                    withFrameNanos { frameNanos ->
                        val deltaMs = if (lastFrameNanos == 0L) 0L else (frameNanos - lastFrameNanos) / 1_000_000L
                        lastFrameNanos = frameNanos
                        interpolatedPositionState.longValue = advanceSmoothSliderPosition(
                            currentDisplayedMs = interpolatedPositionState.longValue,
                            targetSampleMs = latestPosition,
                            deltaFrameMs = deltaMs,
                            playbackSpeed = latestSpeed,
                            durationMs = latestDuration,
                            isPlaying = true,
                            isBuffering = latestBuffering,
                        )
                    }
                }
            }
        }
    }

    val hasValidDuration = duration > 0L
    val max = if (hasValidDuration) duration.toFloat() else 1f
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val isScrubbing by remember { androidx.compose.runtime.derivedStateOf { dragValue != null } }
    var optimisticProgress by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(currentPosition) {
        if (optimisticProgress != null) {
            val optPos = (optimisticProgress!! * max).toLong()
            if (kotlin.math.abs(currentPosition - optPos) < 600L) {
                optimisticProgress = null
            }
        }
    }

    LaunchedEffect(optimisticProgress) {
        if (optimisticProgress != null) {
            kotlinx.coroutines.delay(800)
            optimisticProgress = null
        }
    }

    val displaySeconds by remember(hasValidDuration, max) {
        androidx.compose.runtime.derivedStateOf {
            val pos = when {
                dragValue != null -> (dragValue!! * max).toLong()
                optimisticProgress != null -> (optimisticProgress!! * max).toLong()
                else -> interpolatedPositionState.longValue
            }
            (pos / 1000L).coerceAtLeast(0L)
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { com.example.tsuki.data.local.PlayerPreferences(context) }
    val sliderStyle by prefs.progressBarStyle.collectAsStateWithLifecycle(initialValue = com.example.tsuki.data.local.ProgressBarStyle.STANDARD)
    val (trackHeight, waveAmp) = when (sliderStyle) {
        com.example.tsuki.data.local.ProgressBarStyle.WAVY -> 4.5.dp to 4.2.dp
        com.example.tsuki.data.local.ProgressBarStyle.THICK -> 8.dp to 0.dp
        com.example.tsuki.data.local.ProgressBarStyle.MINIMAL -> 2.dp to 0.dp
        else -> 4.dp to 0.dp
    }

    Column(modifier = modifier.fillMaxWidth()) {
        M3WavySlider(
            value = 0f,
            valueProvider = {
                if (!hasValidDuration) 0f
                else dragValue ?: optimisticProgress ?: (interpolatedPositionState.longValue.toFloat() / max).coerceIn(0f, 1f)
            },
            onValueChange = { frac -> if (hasValidDuration) dragValue = frac },
            onValueChangeFinished = {
                if (hasValidDuration) {
                    dragValue?.let { frac ->
                        val targetMs = (frac * max).toLong()
                        interpolatedPositionState.longValue = targetMs
                        optimisticProgress = frac
                        onSeek(targetMs)
                    }
                }
                dragValue = null
            },
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            activeTrackColor = accentColor,
            thumbColor = accentColor,
            inactiveTrackColor = accentColor.copy(alpha = 0.22f),
            waveAmplitude = waveAmp,
            trackHeight = trackHeight,
            mixWindowStart = mixWindowStart,
            isMixing = isMixing,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-8).dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTimeV9(displaySeconds * 1000L),
                style = (if (isScrubbing) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelMedium).tabularNums(),
                color = if (isScrubbing) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
            centerBadge?.invoke()
            Text(
                text = if (duration > 0L) formatTimeV9(duration) else "--:--",
                style = MaterialTheme.typography.labelMedium.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatTimeV9(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

@Composable
fun PlayerVolumeSliderV9(
    accentColor: Color,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var volumeFraction by remember(audioManager, maxVolume) {
        androidx.compose.runtime.mutableFloatStateOf(
            volumeIndexToProgress(
                audioManager?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: 0,
                maxVolume
            )
        )
    }

    androidx.compose.runtime.DisposableEffect(context, audioManager, maxVolume) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
                val am = audioManager ?: return
                volumeFraction = volumeIndexToProgress(
                    am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC),
                    maxVolume
                )
            }
        }
        val filter = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 28.dp else 34.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp)
        )
        androidx.compose.material3.Slider(
            value = volumeFraction,
            onValueChange = { next ->
                volumeFraction = next.coerceIn(0f, 1f)
                val targetIndex = volumeProgressToIndex(volumeFraction, maxVolume)
                audioManager?.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, targetIndex, 0)
            },
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = accentColor.copy(alpha = 0.22f)
            ),
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp)
        )
    }
}
