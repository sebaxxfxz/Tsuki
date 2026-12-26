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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.ui.res.stringResource
import com.example.tsuki.R
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.material3.ButtonGroupDefaults

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi::class)

@Composable
internal fun V9CompactBottomBar(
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
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val repeatActive = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
    val isCircular = controlsStyle == PlayerControlsStyle.CIRCULAR

    val barHeight = if (compact) 38.dp else 44.dp
    val sideWidth = if (isCircular) barHeight else if (compact) 48.dp else 56.dp
    val iconSize = if (compact) 19.dp else 20.dp
    val queueIconSize = if (compact) 19.dp else 21.dp
    val innerWidth = if (isCircular) barHeight else if (compact) 40.dp else 46.dp
    val dockCount = if (showSoundButton) 3 else 2

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        V9TonalIconToggleButton(
            checked = selectedTab == 2,
            onCheckedChange = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onToggleQueue()
            },
            colors = v9IconToggleColors(controlsStyle, accentColor),
            borderColor = rememberPlayerChromeColors(controlsStyle, accentColor, active = selectedTab == 2).border,
            stateLabel = v9ToggleStateLabel(selectedTab == 2),
            modifier = Modifier.size(width = sideWidth, height = barHeight)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = stringResource(R.string.common_queue),
                modifier = Modifier.size(queueIconSize)
            )
        }

        Row(
            modifier = Modifier.v9CircularPanel(isCircular),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCircular) 8.dp else ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            val dockModifier = Modifier.size(width = innerWidth, height = barHeight)
            V9TonalToggleButton(
                checked = shuffleEnabled,
                onClick = onShuffle,
                shapes = v9ConnectedShapes(0, dockCount, isCircular),
                controlsStyle = controlsStyle,
                accentColor = accentColor,
                stateLabel = v9ToggleStateLabel(shuffleEnabled),
                modifier = dockModifier
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.common_shuffle),
                    modifier = Modifier.size(iconSize)
                )
            }
            if (showSoundButton) {
                V9TonalToggleButton(
                    checked = sleepActive,
                    onClick = onSound,
                    shapes = v9ConnectedShapes(1, dockCount, isCircular),
                    controlsStyle = controlsStyle,
                    accentColor = accentColor,
                    stateLabel = if (sleepActive) stringResource(R.string.player_timer_active) else v9ToggleStateLabel(false),
                    modifier = dockModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = stringResource(R.string.player_sound),
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            V9TonalToggleButton(
                checked = repeatActive,
                onClick = onRepeat,
                shapes = v9ConnectedShapes(dockCount - 1, dockCount, isCircular),
                controlsStyle = controlsStyle,
                accentColor = accentColor,
                stateLabel = v9RepeatStateLabel(repeatMode),
                modifier = dockModifier
            ) {
                Icon(
                    imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = stringResource(R.string.player_repeat),
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        V9TonalIconToggleButton(
            checked = selectedTab == 1,
            onCheckedChange = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onToggleLyrics()
            },
            colors = v9IconToggleColors(controlsStyle, accentColor),
            borderColor = rememberPlayerChromeColors(controlsStyle, accentColor, active = selectedTab == 1).border,
            stateLabel = v9ToggleStateLabel(selectedTab == 1),
            modifier = Modifier.size(width = sideWidth, height = barHeight)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lyrics,
                contentDescription = stringResource(R.string.player_lyrics_label),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
internal fun Modifier.swipeUpToOpenQueue(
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
internal fun Modifier.swipeDownToCloseStage(onCloseStage: () -> Unit): Modifier {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestOnClose by androidx.compose.runtime.rememberUpdatedState(onCloseStage)
    return this.pointerInput(Unit) {
        val thresholdPx = 48.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var totalDown = 0f
            var triggered = false
            val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                if (over > 0f) {
                    totalDown = change.position.y - down.position.y
                    change.consume()
                }
            }
            if (drag != null) {
                verticalDrag(drag.id) { change ->
                    totalDown += change.position.y - change.previousPosition.y
                    change.consume()
                    if (!triggered && totalDown > thresholdPx) {
                        triggered = true
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        latestOnClose()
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
internal fun LivePlayerSliderV9(
    playerController: PlayerController,
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    playbackSpeed: Float,
    centerBadge: (@Composable () -> Unit)? = null,
    mixWindowStart: Float? = null,
    isMixing: Boolean = false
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
        centerBadge = centerBadge,
        mixWindowStart = mixWindowStart,
        isMixing = isMixing
    )
}

@Composable
internal fun LiveInlineLyricsStageV9(
    track: MediaTrack,
    isPlaying: Boolean,
    accentColor: Color,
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
        playerController = playerController,
        inlineMode = inlineMode,
        modifier = modifier
    )
}

@Composable
internal fun LiveAodPlayerScreen(
    track: MediaTrack,
    lyrics: List<com.example.tsuki.domain.model.LyricsEntry>,
    isPlaying: Boolean,
    playerController: PlayerController,
    accentColor: Color,
    nextTrack: MediaTrack?,
    audioOutputDevice: com.example.tsuki.playback.audio.AudioOutputDevice,
    isAudioOutputOpen: Boolean,
    sleepRemainingMs: Long?,
    onOpenAudioOutput: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onExit: () -> Unit
) {
    val tick = playerController.playbackTick.collectAsStateWithLifecycle()
    AodPlayerScreen(
        track = track,
        lyrics = lyrics,
        isPlaying = isPlaying,
        positionMs = { tick.value.positionMs },
        durationMs = { tick.value.durationMs },
        accentColor = accentColor,
        nextTrack = nextTrack,
        audioOutputDevice = audioOutputDevice,
        isAudioOutputOpen = isAudioOutputOpen,
        sleepRemainingMs = sleepRemainingMs,
        onOpenAudioOutput = onOpenAudioOutput,
        onPlayPause = onPlayPause,
        onPrevious = onPrevious,
        onNext = onNext,
        onSeek = onSeek,
        onExit = onExit
    )
}
