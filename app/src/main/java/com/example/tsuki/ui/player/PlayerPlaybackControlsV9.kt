package com.example.tsuki.ui.player

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import android.os.Build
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.ui.text.font.FontWeight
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


@Composable
fun V9FavoriteButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = Color.Transparent,
    borderColor: Color? = null,
    shape: Shape = CircleShape,
    buttonSize: Dp = 42.dp,
    iconSize: Dp = 22.dp
) {
    val haptic = LocalHapticFeedback.current
    val heartScale = remember { Animatable(1f) }
    val ringProgress = remember { Animatable(1f) }
    val reducedMotion = rememberReducedMotion()
    val coroutineScope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val baseScale by animateFloatAsState(
        targetValue = if (isPressed) 0.82f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "FavBaseScale"
    )

    fun triggerBurst() {
        if (reducedMotion) return
        coroutineScope.launch {
            val popSpring = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            heartScale.animateTo(1.24f, popSpring)
            heartScale.animateTo(1f, popSpring)
        }
        coroutineScope.launch {
            ringProgress.snapTo(0f)
            ringProgress.animateTo(1f, tween(durationMillis = 220, easing = LinearOutSlowInEasing))
        }
    }

    fun triggerDeflate() {
        if (reducedMotion) return
        coroutineScope.launch {
            heartScale.snapTo(0.85f)
            heartScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f)
            )
        }
    }

    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(shape)
            .background(containerColor, shape)
            .drawBehind {
                val progress = ringProgress.value
                if (progress < 1f) {
                    drawCircle(
                        color = activeColor,
                        radius = size.minDimension / 2f * (0.55f + 0.45f * progress),
                        alpha = 0.6f * (1f - progress),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .toggleable(
                value = isFavorite,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onValueChange = {
                    if (!isFavorite) {
                        haptic.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackType.Confirm
                            else HapticFeedbackType.LongPress
                        )
                        triggerBurst()
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        triggerDeflate()
                    }
                    onToggle()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isFavorite) stringResource(R.string.player_remove_fav) else stringResource(R.string.player_add_fav),
            tint = if (isFavorite) activeColor else inactiveColor.copy(alpha = 0.85f),
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = baseScale * heartScale.value
                    scaleY = baseScale * heartScale.value
                }
        )
    }
}

@Composable
private fun V9PlayPauseIcon(playing: Boolean, tint: Color, size: Dp) {
    AnimatedContent(
        targetState = playing,
        transitionSpec = {
            (scaleIn(animationSpec = tween(150), initialScale = 0.65f) + fadeIn(tween(150)))
                .togetherWith(scaleOut(animationSpec = tween(100), targetScale = 0.65f) + fadeOut(tween(100)))
        },
        label = "v9PlayPauseMorph"
    ) { isPlayingIcon ->
        Icon(
            imageVector = if (isPlayingIcon) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlayingIcon) stringResource(R.string.player_pause) else stringResource(R.string.common_play),
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun V9AnimatedPlaybackControls(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    height: Dp = 78.dp,
    baseWeight: Float = 1f,
    expansionWeight: Float = 1.15f,
    compressionWeight: Float = 0.68f,
    colorOtherButtons: Color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
    colorPlayPause: Color = MaterialTheme.colorScheme.primary,
    tintPlayPauseIcon: Color = MaterialTheme.colorScheme.onPrimary,
    tintOtherIcons: Color = MaterialTheme.colorScheme.onSurface,
    playPauseCornerPlaying: Dp = 20.dp,
    playPauseCornerPaused: Dp = height / 2,
    controlsStyle: PlayerControlsStyle = PlayerControlsStyle.PILL
) {
    var lastClicked by remember { mutableStateOf<V9PlaybackButtonType?>(null) }
    var clickTrigger by remember { mutableIntStateOf(0) }
    val latestIsPlaying by rememberUpdatedState(newValue = isPlaying)
    val latestLastClicked by rememberUpdatedState(newValue = lastClicked)
    val isPlayPauseLocked = lastClicked == V9PlaybackButtonType.NEXT || lastClicked == V9PlaybackButtonType.PREVIOUS
    var playPauseVisualState by remember { mutableStateOf(isPlaying) }
    var pendingPlayPauseState by remember { mutableStateOf<Boolean?>(null) }
    val hapticFeedback = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(lastClicked, clickTrigger) {
        if (lastClicked != null) {
            val delayTime = when (lastClicked) {
                V9PlaybackButtonType.NEXT, V9PlaybackButtonType.PREVIOUS -> 550L
                else -> 220L
            }
            delay(delayTime)
            lastClicked = null
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            pendingPlayPauseState = true
            return@LaunchedEffect
        }
        val shouldDelay = latestLastClicked != V9PlaybackButtonType.PLAY_PAUSE
        if (shouldDelay) {
            delay(220L)
        }
        if (!latestIsPlaying) {
            pendingPlayPauseState = false
        }
    }

    LaunchedEffect(isPlayPauseLocked, pendingPlayPauseState) {
        if (!isPlayPauseLocked) {
            pendingPlayPauseState?.let {
                playPauseVisualState = it
                pendingPlayPauseState = null
            }
        }
    }

    if (controlsStyle == PlayerControlsStyle.CIRCULAR) {
        val prevInteractionSource = remember { MutableInteractionSource() }
        val isPrevPressed by prevInteractionSource.collectIsPressedAsState()
        val prevScale by animateFloatAsState(
            targetValue = if (isPrevPressed) 0.86f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 600f),
            label = "circPrevScale"
        )
        val playInteractionSource = remember { MutableInteractionSource() }
        val isPlayPressed by playInteractionSource.collectIsPressedAsState()
        val playScale by animateFloatAsState(
            targetValue = if (isPlayPressed) 0.90f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 600f),
            label = "circPlayScale"
        )
        val nextInteractionSource = remember { MutableInteractionSource() }
        val isNextPressed by nextInteractionSource.collectIsPressedAsState()
        val nextScale by animateFloatAsState(
            targetValue = if (isNextPressed) 0.86f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 600f),
            label = "circNextScale"
        )
        val compactControls = height <= 58.dp
        val circularPlaySize = height.coerceAtMost(74.dp)
        val circularSideSize = (height * 0.78f).coerceAtMost(56.dp)
        val circularSideIconSize = if (compactControls) 26.dp else 36.dp
        val circularPlayIconSize = if (compactControls) 28.dp else 38.dp
        val circularLoadingRingSize = if (compactControls) 32.dp else 42.dp
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            horizontalArrangement = Arrangement.spacedBy(if (compactControls) 18.dp else 24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(circularSideSize)
                    .graphicsLayer {
                        scaleX = prevScale
                        scaleY = prevScale
                    }
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = prevInteractionSource,
                        indication = null,
                        role = Role.Button
                    ) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevious()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous),
                    tint = tintOtherIcons,
                    modifier = Modifier.size(circularSideIconSize)
                )
            }
            Box(
                modifier = Modifier
                    .size(circularPlaySize)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                    }
                    .clip(CircleShape)
                    .background(colorPlayPause)
                    .clickable(
                        interactionSource = playInteractionSource,
                        indication = null,
                        role = Role.Button
                    ) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isBuffering) {
                    val loadingDesc = stringResource(R.string.tsuki_player_loading)
                    LoadingIndicator(
                        modifier = Modifier
                            .size(circularLoadingRingSize)
                            .semantics { contentDescription = loadingDesc },
                        color = tintPlayPauseIcon
                    )
                } else {
                    V9PlayPauseIcon(
                        playing = playPauseVisualState,
                        tint = tintPlayPauseIcon,
                        size = circularPlayIconSize
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(circularSideSize)
                    .graphicsLayer {
                        scaleX = nextScale
                        scaleY = nextScale
                    }
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = nextInteractionSource,
                        indication = null,
                        role = Role.Button
                    ) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.common_next),
                    tint = tintOtherIcons,
                    modifier = Modifier.size(circularSideIconSize)
                )
            }
        }
        return
    }

    val compactControls = height <= 58.dp
    val sideIconSize = if (compactControls) 24.dp else 32.dp
    val playIconSize = if (compactControls) 28.dp else 38.dp
    val loadingRingSize = if (compactControls) 32.dp else 44.dp

    val isGlass = controlsStyle == PlayerControlsStyle.GLASS
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val effectiveOtherBg = when {
        isGlass && isLightSurface -> Color.Black.copy(alpha = 0.08f)
        isGlass -> Color.White.copy(alpha = 0.14f)
        else -> colorOtherButtons
    }
    val effectivePlayBg = if (isGlass) colorPlayPause.copy(alpha = 0.34f) else colorPlayPause
    val effectivePlayTint = if (isGlass) MaterialTheme.colorScheme.onSurface else tintPlayPauseIcon
    val glassSideBorder = if (isGlass) {
        val borderColor = if (isLightSurface) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.24f)
        Modifier.border(1.dp, borderColor, CircleShape)
    } else Modifier

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            fun weightFor(button: V9PlaybackButtonType): Float = when (lastClicked) {
                button -> expansionWeight
                null -> baseWeight
                else -> compressionWeight
            }

            val springSpec = spring<Float>(dampingRatio = 0.7f, stiffness = 380f)
            val dpSpringSpec = spring<Dp>(dampingRatio = 0.72f, stiffness = 500f)

            val prevInteractionSource = remember { MutableInteractionSource() }
            val isPrevPressed by prevInteractionSource.collectIsPressedAsState()
            val prevButtonScale by animateFloatAsState(
                targetValue = if (isPrevPressed) 0.88f else 1.0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 600f),
                label = "prevButtonScale"
            )
            val prevWeight by animateFloatAsState(
                targetValue = weightFor(V9PlaybackButtonType.PREVIOUS),
                animationSpec = springSpec,
                label = "prevWeight"
            )
            Box(
                modifier = Modifier
                    .weight(prevWeight)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = prevButtonScale
                        scaleY = prevButtonScale
                    }
                    .clip(CircleShape)
                    .background(effectiveOtherBg)
                    .then(glassSideBorder)
                    .clickable(
                        interactionSource = prevInteractionSource,
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.Button
                    ) {
                        lastClicked = V9PlaybackButtonType.PREVIOUS
                        clickTrigger++
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevious()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous),
                    tint = tintOtherIcons,
                    modifier = Modifier.size(sideIconSize)
                )
            }

            val playWeight by animateFloatAsState(
                targetValue = weightFor(V9PlaybackButtonType.PLAY_PAUSE),
                animationSpec = springSpec,
                label = "playWeight"
            )
            val playCorner by animateDpAsState(
                targetValue = if (playPauseVisualState) playPauseCornerPlaying else playPauseCornerPaused,
                animationSpec = dpSpringSpec,
                label = "playCorner"
            )
            val playPauseInteractionSource = remember { MutableInteractionSource() }
            val isPlayPausePressed by playPauseInteractionSource.collectIsPressedAsState()
            val playPauseButtonScale by animateFloatAsState(
                targetValue = if (isPlayPausePressed) 0.90f else 1.0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 600f),
                label = "playPauseButtonScale"
            )

            Box(
                modifier = Modifier
                    .weight(playWeight)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = playPauseButtonScale
                        scaleY = playPauseButtonScale
                        clip = true
                        shape = RoundedCornerShape(playCorner)
                    }
                    .background(effectivePlayBg)
                    .then(
                        if (isGlass) Modifier.border(1.dp, colorPlayPause.copy(alpha = 0.70f), RoundedCornerShape(playCorner))
                        else Modifier
                    )
                    .clickable(
                        interactionSource = playPauseInteractionSource,
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.Button
                    ) {
                        lastClicked = V9PlaybackButtonType.PLAY_PAUSE
                        clickTrigger++
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                val bufferingSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
                val bufferingEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedContent(
                    targetState = isBuffering,
                    transitionSpec = {
                        (scaleIn(bufferingSpatial, initialScale = 0.6f) + fadeIn(bufferingEffects))
                            .togetherWith(scaleOut(bufferingSpatial, targetScale = 0.6f) + fadeOut(bufferingEffects))
                    },
                    label = "v9PlayPauseBufferingTransition"
                ) { buffering ->
                    if (buffering) {
                        val loadingDesc = stringResource(R.string.tsuki_player_loading)
                        LoadingIndicator(
                            modifier = Modifier
                                .size(loadingRingSize)
                                .semantics { contentDescription = loadingDesc },
                            color = effectivePlayTint
                        )
                    } else {
                        V9PlayPauseIcon(
                            playing = playPauseVisualState,
                            tint = effectivePlayTint,
                            size = playIconSize
                        )
                    }
                }
            }

            val nextInteractionSource = remember { MutableInteractionSource() }
            val isNextPressed by nextInteractionSource.collectIsPressedAsState()
            val nextButtonScale by animateFloatAsState(
                targetValue = if (isNextPressed) 0.88f else 1.0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 600f),
                label = "nextButtonScale"
            )
            val nextWeight by animateFloatAsState(
                targetValue = weightFor(V9PlaybackButtonType.NEXT),
                animationSpec = springSpec,
                label = "nextWeight"
            )
            Box(
                modifier = Modifier
                    .weight(nextWeight)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = nextButtonScale
                        scaleY = nextButtonScale
                    }
                    .clip(CircleShape)
                    .background(effectiveOtherBg)
                    .then(glassSideBorder)
                    .clickable(
                        interactionSource = nextInteractionSource,
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.Button
                    ) {
                        lastClicked = V9PlaybackButtonType.NEXT
                        clickTrigger++
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.common_next),
                    tint = tintOtherIcons,
                    modifier = Modifier.size(sideIconSize)
                )
            }
        }
    }
}

@Composable
fun V9SecondaryControlsRow(
    shuffleEnabled: Boolean,
    repeatMode: Int,
    accentColor: Color,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onShuffle()
            }
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.common_shuffle),
                tint = if (shuffleEnabled) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onEqualizer()
            }
        ) {
            Icon(
                imageVector = Icons.Rounded.Equalizer,
                contentDescription = stringResource(R.string.player_eq),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRepeat()
            }
        ) {
            Icon(
                imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = stringResource(R.string.player_repeat),
                tint = if (repeatMode != Player.REPEAT_MODE_OFF) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

