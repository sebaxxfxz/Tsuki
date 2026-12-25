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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.onGloballyPositioned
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

internal enum class V9PlaybackButtonType { NONE, PREVIOUS, PLAY_PAUSE, NEXT }

@androidx.compose.runtime.Immutable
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
private fun TrackTextRelay(
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
    content: @Composable (String, String) -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedContent(
        targetState = title to artist,
        transitionSpec = {
            val enter = fadeIn(M3MotionTokens.effectsDefault())
            val exit = fadeOut(M3MotionTokens.effectsFast())
            if (reducedMotion) {
                enter togetherWith exit
            } else {
                (enter + slideInVertically(M3MotionTokens.spatialSlow()) { it / 2 } togetherWith
                    exit + slideOutVertically(M3MotionTokens.spatialSlow()) { -it / 2 }) using SizeTransform(clip = false)
            }
        },
        modifier = modifier,
        label = "trackTextRelay"
    ) { (shownTitle, shownArtist) -> content(shownTitle, shownArtist) }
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
            TrackTextRelay(title, artist) { shownTitle, shownArtist ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FadingMarqueeText(
                        text = shownTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    FadingMarqueeText(
                        text = shownArtist,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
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

    val reducedMotion = rememberReducedMotion()
    val slotEnter = if (reducedMotion) {
        fadeIn(M3MotionTokens.effectsDefault())
    } else {
        expandHorizontally(M3MotionTokens.spatialDefault()) +
            scaleIn(M3MotionTokens.expressiveBouncy(), 0.72f) +
            fadeIn(M3MotionTokens.effectsDefault())
    }
    val slotExit = if (reducedMotion) {
        fadeOut(M3MotionTokens.effectsFast())
    } else {
        shrinkHorizontally(M3MotionTokens.spatialFast()) +
            scaleOut(M3MotionTokens.effectsFast(), 0.72f) +
            fadeOut(M3MotionTokens.effectsFast())
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AnimatedVisibility(
            visible = showMiniArtwork && !artworkUrl.isNullOrBlank(),
            enter = slotEnter,
            exit = slotExit
        ) {
            val handoff = LocalPlayerArtworkHandoff.current
            val publishedBounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
            DisposableEffect(handoff) {
                onDispose { handoff?.clearMiniTarget(publishedBounds[0]) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .graphicsLayer { alpha = if (handoff?.isOverlayActive == true || handoff?.isCoverFlying == true) 0f else 1f }
                        .size(48.dp)
                        .onGloballyPositioned { coords ->
                            if (showMiniArtwork && handoff != null && handoff.progressProvider() >= 0.92f) {
                                handoff.boundsInSheet(coords)?.let {
                                    publishedBounds[0] = it
                                    handoff.publishMiniTarget(it)
                                }
                            }
                        }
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

        TrackTextRelay(title, artist, Modifier.weight(1f)) { shownTitle, shownArtist ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                FadingMarqueeText(
                    text = shownTitle,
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
                    text = shownArtist,
                    style = if (showMiniArtwork || compact) {
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    } else {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                    },
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                visible = showCompactPlayPause && onCompactPlayPause != null,
                enter = slotEnter,
                exit = slotExit
            ) {
                val playChrome = rememberPlayerChromeColors(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = true
                )
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = true,
                    onClick = { onCompactPlayPause?.invoke() },
                    modifier = Modifier.padding(start = 8.dp).size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) stringResource(R.string.player_pause) else stringResource(R.string.common_play),
                        tint = playChrome.content,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            AnimatedVisibility(
                visible = showFullscreenToggle && onToggleLyricsFullscreen != null,
                enter = slotEnter,
                exit = slotExit
            ) {
                val fsChrome = rememberPlayerChromeColors(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = isLyricsFullscreen
                )
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    active = isLyricsFullscreen,
                    onClick = { if (showFullscreenToggle) onToggleLyricsFullscreen?.invoke() },
                    modifier = Modifier.padding(start = 8.dp).size(40.dp)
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
            val actionBtnSize = if (compact) 38.dp else 42.dp
            val actionIconSize = if (compact) 20.dp else 22.dp
            AnimatedVisibility(
                visible = !showCompactPlayPause && !showMiniArtwork && onAddToPlaylist != null,
                enter = slotEnter,
                exit = slotExit
            ) {
                val addChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = false)
                PlayerStyledActionButton(
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    onClick = { onAddToPlaylist?.invoke() },
                    modifier = Modifier.padding(start = 8.dp).size(actionBtnSize)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = stringResource(R.string.player_add_to_playlist),
                        tint = addChrome.content,
                        modifier = Modifier.size(actionIconSize)
                    )
                }
            }
            AnimatedVisibility(
                visible = !showCompactPlayPause,
                enter = slotEnter,
                exit = slotExit
            ) {
                val favChrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = isFavorite)
                Box(modifier = Modifier.padding(start = 8.dp)) {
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
}

