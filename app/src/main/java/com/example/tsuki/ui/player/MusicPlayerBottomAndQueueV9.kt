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
internal fun InlineQueueStageV9(
    playerController: PlayerController,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    mixLabel: String,
    onCloseStage: () -> Unit,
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
                    .swipeDownToCloseStage(onCloseStage)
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
internal fun LivePlayerSliderV9(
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
internal fun LiveInlineLyricsStageV9(
    track: MediaTrack,
    isPlaying: Boolean,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    playerController: PlayerController,
    inlineMode: Boolean,
    onCloseStage: () -> Unit,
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
        onCloseStage = onCloseStage,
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
        onPlayPause = onPlayPause,
        onPrevious = onPrevious,
        onNext = onNext,
        onSeek = onSeek,
        onExit = onExit
    )
}
