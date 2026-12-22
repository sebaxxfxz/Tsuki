package com.example.tsuki.ui.player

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.M3WavySlider
import com.example.tsuki.ui.components.TsukiWavyLoadingRing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class V9PlaybackButtonType { NONE, PREVIOUS, PLAY_PAUSE, NEXT }

data class PlayerChromeButtonColors(
    val container: Color,
    val content: Color,
    val border: Color?,
    val compactShape: Shape,
    val wideShape: Shape
)

@Composable
fun rememberPlayerChromeColors(
    controlsStyle: PlayerControlsStyle,
    accentColor: Color,
    active: Boolean = false
): PlayerChromeButtonColors {
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val onAccent = if (accentColor.luminance() > 0.52f) Color.Black else Color.White
    return when (controlsStyle) {
        PlayerControlsStyle.GLASS -> PlayerChromeButtonColors(
            container = if (active) {
                accentColor.copy(alpha = 0.34f)
            } else if (isLightSurface) {
                Color.Black.copy(alpha = 0.07f)
            } else {
                Color.White.copy(alpha = 0.13f)
            },
            content = MaterialTheme.colorScheme.onSurface.copy(alpha = if (active) 1f else 0.92f),
            border = if (active) {
                accentColor.copy(alpha = 0.72f)
            } else if (isLightSurface) {
                Color.Black.copy(alpha = 0.16f)
            } else {
                Color.White.copy(alpha = 0.26f)
            },
            compactShape = RoundedCornerShape(15.dp),
            wideShape = RoundedCornerShape(16.dp)
        )
        PlayerControlsStyle.PILL -> PlayerChromeButtonColors(
            container = if (active) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
            content = if (active) onAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
            border = null,
            compactShape = RoundedCornerShape(14.dp),
            wideShape = CircleShape
        )
        PlayerControlsStyle.CIRCULAR -> PlayerChromeButtonColors(
            container = if (active) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            content = if (active) onAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            border = null,
            compactShape = CircleShape,
            wideShape = CircleShape
        )
    }
}

@Composable
fun PlayerStyledActionButton(
    controlsStyle: PlayerControlsStyle,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    wide: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val chrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = active)
    val shape = if (wide) chrome.wideShape else chrome.compactShape
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "styledBtnScale"
    )
    Surface(
        shape = shape,
        color = chrome.container,
        border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                } else Modifier
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun FadingMarqueeText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    modifier: Modifier = Modifier
) {
    var textWidthPx by remember(text) { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                if (textWidthPx > size.width) {
                    val fadeWidth = 24.dp.toPx().coerceAtMost(size.width * 0.3f)
                    val fadeStart = ((size.width - fadeWidth) / size.width).coerceIn(0f, 1f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Black,
                            fadeStart to Color.Black,
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
            }
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            textAlign = textAlign,
            maxLines = 1,
            onTextLayout = { textWidthPx = it.size.width },
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 1800,
                    velocity = 36.dp
                )
        )
    }
}

@Composable
fun PlayerTopActionsV9(
    title: String,
    artist: String,
    accentColor: Color,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onAddToPlaylist: (() -> Unit)? = null,
    alignment: PlayerTitleAlignment = PlayerTitleAlignment.START,
    artworkUrl: String? = null,
    showMiniArtwork: Boolean = false,
    onMiniArtworkClick: (() -> Unit)? = null,
    showFullscreenToggle: Boolean = false,
    isLyricsFullscreen: Boolean = false,
    onToggleLyricsFullscreen: (() -> Unit)? = null,
    showCompactPlayPause: Boolean = false,
    isPlaying: Boolean = false,
    onCompactPlayPause: (() -> Unit)? = null,
    controlsStyle: PlayerControlsStyle = PlayerControlsStyle.PILL,
    fullscreenContentDescription: String? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    if (alignment == PlayerTitleAlignment.CENTER && !showMiniArtwork && !compact) {
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FadingMarqueeText(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            FadingMarqueeText(
                text = artist,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onAddToPlaylist != null) {
                    val addChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = false)
                    PlayerStyledActionButton(
                        controlsStyle = controlsStyle,
                        accentColor = accentColor,
                        onClick = onAddToPlaylist,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = stringResource(R.string.player_add_to_playlist),
                            tint = addChrome.content,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                val favChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = isFavorite)
                V9FavoriteButton(
                    isFavorite = isFavorite,
                    onToggle = onToggleFavorite,
                    activeColor = if (controlsStyle == PlayerControlsStyle.GLASS) accentColor else favChrome.content,
                    inactiveColor = favChrome.content,
                    containerColor = favChrome.container,
                    borderColor = favChrome.border,
                    shape = favChrome.compactShape
                )
            }
        }
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AnimatedVisibility(
            visible = showMiniArtwork && !artworkUrl.isNullOrBlank(),
            enter = fadeIn(tween(220)) + expandHorizontally(),
            exit = fadeOut(tween(180)) + shrinkHorizontally()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMiniArtworkClick?.invoke()
                        }
                ) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberListImageModel(artworkUrl),
                        contentDescription = stringResource(R.string.player_show_artwork),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FadingMarqueeText(
                text = title,
                style = if (showMiniArtwork || compact) {
                    MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                } else {
                    MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    )
                },
                color = MaterialTheme.colorScheme.onSurface
            )
            FadingMarqueeText(
                text = artist,
                style = if (showMiniArtwork || compact) {
                    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                } else {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                },
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showCompactPlayPause && onCompactPlayPause != null) {
                val playChrome = rememberPlayerChromeColors(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = true
                )
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = true,
                    onClick = onCompactPlayPause,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) stringResource(R.string.player_pause) else stringResource(R.string.common_play),
                        tint = playChrome.content,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (showFullscreenToggle && onToggleLyricsFullscreen != null) {
                val fsChrome = rememberPlayerChromeColors(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = isLyricsFullscreen
                )
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = isLyricsFullscreen,
                    onClick = onToggleLyricsFullscreen,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isLyricsFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = fullscreenContentDescription ?: stringResource(
                            if (isLyricsFullscreen) R.string.player_lyrics_exit_fullscreen else R.string.player_lyrics_fullscreen
                        ),
                        tint = fsChrome.content,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (!showCompactPlayPause) {
                val actionBtnSize = if (compact) 38.dp else 42.dp
                val actionIconSize = if (compact) 20.dp else 22.dp
                if (onAddToPlaylist != null && !showMiniArtwork) {
                    val addChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = false)
                    PlayerStyledActionButton(
                        controlsStyle = controlsStyle,
                        accentColor = accentColor,
                        onClick = onAddToPlaylist,
                        modifier = Modifier.size(actionBtnSize)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = stringResource(R.string.player_add_to_playlist),
                            tint = addChrome.content,
                            modifier = Modifier.size(actionIconSize)
                        )
                    }
                }
                val favChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = isFavorite)
                V9FavoriteButton(
                    isFavorite = isFavorite,
                    onToggle = onToggleFavorite,
                    activeColor = if (controlsStyle == PlayerControlsStyle.GLASS) accentColor else favChrome.content,
                    inactiveColor = favChrome.content,
                    containerColor = favChrome.container,
                    borderColor = favChrome.border,
                    shape = favChrome.compactShape,
                    buttonSize = actionBtnSize,
                    iconSize = actionIconSize
                )
            }
        }
    }
}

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
    val ringScale = remember { Animatable(0.6f) }
    val ringAlpha = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val baseScale by animateFloatAsState(
        targetValue = if (isPressed) 0.82f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "FavBaseScale"
    )

    fun triggerBurst() {
        coroutineScope.launch {
            heartScale.snapTo(0.68f)
            heartScale.animateTo(
                targetValue = 1.35f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f)
            )
            heartScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f)
            )
        }
        coroutineScope.launch {
            ringScale.snapTo(0.6f)
            ringAlpha.snapTo(0.85f)
            ringScale.animateTo(
                targetValue = 1.5f,
                animationSpec = tween(durationMillis = M3MotionTokens.DurationMedium2, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            )
        }
        coroutineScope.launch {
            ringAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = M3MotionTokens.DurationMedium2, easing = androidx.compose.animation.core.LinearEasing)
            )
        }
    }

    fun triggerDeflate() {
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
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .toggleable(
                value = isFavorite,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onValueChange = {
                    if (!isFavorite) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
        if (ringAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        scaleX = ringScale.value
                        scaleY = ringScale.value
                        alpha = ringAlpha.value
                    }
                    .border(
                        width = 2.dp,
                        color = activeColor,
                        shape = CircleShape
                    )
            )
        }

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
    playPauseCornerPlaying: Dp = 56.dp,
    playPauseCornerPaused: Dp = 24.dp,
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
                    TsukiWavyLoadingRing(
                        modifier = Modifier.size(circularLoadingRingSize),
                        color = tintPlayPauseIcon,
                        contentDescription = stringResource(R.string.tsuki_player_loading)
                    )
                } else {
                    Icon(
                        imageVector = if (playPauseVisualState) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playPauseVisualState) stringResource(R.string.player_pause) else stringResource(R.string.common_play),
                        tint = tintPlayPauseIcon,
                        modifier = Modifier.size(circularPlayIconSize)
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
            val dpSpringSpec = spring<Dp>(dampingRatio = 0.75f, stiffness = 350f)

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

            val playPauseRotation by animateFloatAsState(
                targetValue = if (playPauseVisualState) 90f else 0f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
                label = "playPauseRotation"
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
                AnimatedContent(
                    targetState = isBuffering,
                    transitionSpec = {
                        (scaleIn(
                            animationSpec = spring(dampingRatio = 0.6f, stiffness = 450f),
                            initialScale = 0.6f
                        ) + fadeIn(tween(160)))
                            .togetherWith(
                                scaleOut(
                                    animationSpec = spring(dampingRatio = 0.75f, stiffness = 650f),
                                    targetScale = 0.6f
                                ) + fadeOut(tween(120))
                            )
                    },
                    label = "v9PlayPauseBufferingTransition"
                ) { buffering ->
                    if (buffering) {
                        TsukiWavyLoadingRing(
                            modifier = Modifier.size(loadingRingSize),
                            color = effectivePlayTint,
                            contentDescription = stringResource(R.string.tsuki_player_loading)
                        )
                    } else {
                        AnimatedContent(
                            targetState = playPauseVisualState,
                            transitionSpec = {
                                (scaleIn(
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 480f),
                                    initialScale = 0.65f
                                ) + fadeIn(tween(M3MotionTokens.DurationShort3)))
                                    .togetherWith(
                                        scaleOut(
                                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 650f),
                                            targetScale = 0.65f
                                        ) + fadeOut(tween(M3MotionTokens.DurationShort2))
                                    )
                            },
                            label = "v9PlayPauseMorph"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) stringResource(R.string.player_pause) else stringResource(R.string.common_play),
                                tint = effectivePlayTint,
                                modifier = Modifier
                                    .size(playIconSize)
                                    .graphicsLayer {
                                        rotationZ = if (playing) (playPauseRotation - 90f) else playPauseRotation
                                    }
                            )
                        }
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
    centerBadge: (@Composable () -> Unit)? = null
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
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTimeV9(displaySeconds * 1000L),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
            )
            centerBadge?.invoke()
            Text(
                text = if (duration > 0L) formatTimeV9(duration) else "--:--",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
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
