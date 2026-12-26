package com.example.tsuki.ui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.AnimatedContent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.components.M3MotionTokens
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.SizeTransform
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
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
import com.example.tsuki.network.AudioStreamChoice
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
internal fun TopBarV9(
    selectedTab: Int,
    controlsStyle: PlayerControlsStyle,
    accentColor: Color,
    audioOutputDevice: AudioOutputDevice,
    onOutputDeviceClick: () -> Unit,
    onDismiss: () -> Unit,
    onTrackMenu: () -> Unit,
    compact: Boolean = false,
    mixing: com.example.tsuki.playback.CrossfadeVisualState.Mixing? = null,
    modifier: Modifier = Modifier
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val chrome = rememberPlayerChromeColors(
        controlsStyle = controlsStyle,
        accentColor = accentColor,
        active = false
    )
    val headerTitle = when (selectedTab) {
        1 -> stringResource(R.string.player_lyrics_label)
        2 -> stringResource(R.string.player_queue_title)
        else -> stringResource(R.string.player_now_playing)
    }

    val mixTitle = mixing?.let { state ->
        state.mixLabel?.takeIf { it.isNotBlank() } ?: "Mezclando · ${state.incomingTrack.title}"
    }
    val mixProgress = remember { mutableFloatStateOf(0f) }
    val mixFill = animateFloatAsState(
        targetValue = if (mixTitle != null) 0.32f else 0f,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "mixFill"
    )
    LaunchedEffect(mixing?.generation, mixTitle != null) {
        if (mixing == null || mixTitle == null) return@LaunchedEffect
        while (true) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - mixing.mixStartedElapsedMs
            mixProgress.floatValue = (elapsed.toFloat() / mixing.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            if (mixProgress.floatValue >= 1f) break
            withFrameNanos { }
        }
    }

    val barHeight = if (compact) 40.dp else 48.dp
    val btnSize = if (compact) 40.dp else 48.dp
    val dismissIconSize = if (compact) 20.dp else 24.dp
    val menuIconSize = if (compact) 20.dp else 22.dp
    val pillVertPad = if (compact) 5.dp else 7.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
    ) {
        V9TonalIconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onDismiss()
            },
            chrome = chrome,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(btnSize)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.common_close),
                modifier = Modifier.size(dismissIconSize)
            )
        }

        if (selectedTab == 0 || mixTitle != null) {
            Surface(
                onClick = onOutputDeviceClick,
                enabled = mixTitle == null,
                shape = chrome.wideShape,
                color = chrome.container,
                border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 52.dp)
            ) {
                AnimatedContent(
                    targetState = mixTitle,
                    transitionSpec = {
                        fadeIn(M3MotionTokens.effectsDefault()) togetherWith fadeOut(M3MotionTokens.effectsFast()) using
                            SizeTransform(clip = false) { _, _ -> M3MotionTokens.spatialSlow() }
                    },
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.drawBehind {
                        if (mixFill.value > 0f) {
                            drawRect(
                                color = accentColor.copy(alpha = mixFill.value.coerceIn(0f, 1f)),
                                size = Size(size.width * mixProgress.floatValue, size.height)
                            )
                        }
                    },
                    label = "outputPill"
                ) { shownMix ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = pillVertPad)
                    ) {
                        Icon(
                            imageVector = if (shownMix != null) Icons.Rounded.AutoAwesome else audioOutputDevice.kind.icon(),
                            contentDescription = if (shownMix != null) null else stringResource(R.string.audio_output_label),
                            tint = if (shownMix == null && audioOutputDevice.kind != AudioOutputKind.SPEAKER) {
                                accentColor
                            } else {
                                chrome.content
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = shownMix ?: audioOutputDevice.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = chrome.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee()
                        )
                    }
                }
            }
        } else {
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 64.dp)
                    .basicMarquee()
            )
        }

        V9TonalIconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onTrackMenu()
            },
            chrome = chrome,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(btnSize)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = stringResource(R.string.common_more_options),
                modifier = Modifier.size(menuIconSize)
            )
        }
    }
}

@Composable
internal fun InlineLyricsStageV9(
    track: MediaTrack,
    currentPosition: Long,
    isPlaying: Boolean,
    accentColor: Color,
    playerController: PlayerController,
    inlineMode: Boolean,
    modifier: Modifier = Modifier
) {
    val playerState by playerController.uiState.collectAsStateWithLifecycle()

    SyncedLyricsView(
        lyrics = playerState.lyrics,
        currentPositionMs = currentPosition,
        accentColor = accentColor,
        onSeekTo = { playerController.seekTo(it) },
        isPlaying = isPlaying,
        playbackSpeed = playerState.playbackSpeed,
        livePositionProvider = { playerController.currentPositionNow() },
        videoId = track.id,
        inlineMode = inlineMode,
        verticalFade = true,
        isLoading = playerState.isLyricsLoading,
        modifier = modifier.fillMaxSize()
    )
}

@Composable
internal fun AnimatedToggleIconV9(
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accentColor: Color,
    onClick: () -> Unit,
    iconSize: androidx.compose.ui.unit.Dp = 26.dp
) {
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1.18f else 1f,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.spatialBouncy(),
        label = "toggleScale"
    )
    val tint by androidx.compose.animation.animateColorAsState(
        targetValue = if (active) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsDefault(),
        label = "toggleTint"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "togglePressScale"
    )
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    IconButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scale * pressScale
                    scaleY = scale * pressScale
                }
        )
    }
}

@Composable
internal fun V9FullBottomBar(
    selectedTab: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    sleepActive: Boolean,
    showSoundButton: Boolean,
    accentColor: Color,
    controlsStyle: PlayerControlsStyle,
    onQueue: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onLyrics: () -> Unit,
    onSound: () -> Unit
) {
    val repeatActive = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
    val isCircular = controlsStyle == PlayerControlsStyle.CIRCULAR
    val count = if (showSoundButton) 5 else 4

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .v9CircularPanel(isCircular)
            .padding(vertical = if (isCircular) 4.dp else 0.dp),
        horizontalArrangement = if (isCircular) Arrangement.SpaceEvenly else Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val slotModifier = if (isCircular) Modifier.size(48.dp) else Modifier.weight(1f).height(48.dp)
        V9TonalToggleButton(
            checked = selectedTab == 2,
            onClick = onQueue,
            shapes = v9ConnectedShapes(0, count, isCircular),
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            stateLabel = v9ToggleStateLabel(selectedTab == 2),
            modifier = slotModifier
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = stringResource(R.string.common_queue),
                modifier = Modifier.size(20.dp)
            )
        }
        V9TonalToggleButton(
            checked = shuffleEnabled,
            onClick = onShuffle,
            shapes = v9ConnectedShapes(1, count, isCircular),
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            stateLabel = v9ToggleStateLabel(shuffleEnabled),
            modifier = slotModifier
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.common_shuffle),
                modifier = Modifier.size(20.dp)
            )
        }
        if (showSoundButton) {
            V9TonalToggleButton(
                checked = sleepActive,
                onClick = onSound,
                shapes = v9ConnectedShapes(2, count, isCircular),
                controlsStyle = controlsStyle,
                accentColor = accentColor,
                stateLabel = if (sleepActive) stringResource(R.string.player_timer_active) else v9ToggleStateLabel(false),
                modifier = slotModifier
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = stringResource(R.string.player_sound),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        V9TonalToggleButton(
            checked = repeatActive,
            onClick = onRepeat,
            shapes = v9ConnectedShapes(count - 2, count, isCircular),
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            stateLabel = v9RepeatStateLabel(repeatMode),
            modifier = slotModifier
        ) {
            Icon(
                imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = stringResource(R.string.player_repeat),
                modifier = Modifier.size(20.dp)
            )
        }
        V9TonalToggleButton(
            checked = selectedTab == 1,
            onClick = onLyrics,
            shapes = v9ConnectedShapes(count - 1, count, isCircular),
            controlsStyle = controlsStyle,
            accentColor = accentColor,
            stateLabel = v9ToggleStateLabel(selectedTab == 1),
            modifier = slotModifier
        ) {
            Icon(
                imageVector = Icons.Rounded.Lyrics,
                contentDescription = stringResource(R.string.player_lyrics_label),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun AudioQualityCenterBadge(
    sleepActive: Boolean,
    audioStreams: List<AudioStreamChoice>,
    selectedCodec: String?,
    selectedBitrate: Int,
    controlsStyle: PlayerControlsStyle,
    accentColor: Color,
    onSelectStream: (AudioStreamChoice) -> Unit
) {
    val codecs = audioStreams.map { it.codec }.distinct()
    val shortBitrate = if (selectedBitrate >= 1000) selectedBitrate / 1000 else selectedBitrate
    val label = when {
        sleepActive -> stringResource(R.string.player_timer_active)
        selectedCodec != null && selectedBitrate > 0 -> "$selectedCodec · ${shortBitrate}k"
        selectedCodec != null -> selectedCodec
        selectedBitrate > 0 -> "${shortBitrate}k"
        else -> null
    } ?: return

    val canCycle = !sleepActive && audioStreams.size > 1
    val chrome = rememberPlayerChromeColors(controlsStyle, accentColor, active = sleepActive)
    val badgeShape = if (controlsStyle == PlayerControlsStyle.GLASS) RoundedCornerShape(10.dp) else CircleShape
    Surface(
        shape = badgeShape,
        color = chrome.container,
        border = chrome.border?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
        modifier = Modifier
            .height(26.dp)
            .clip(badgeShape)
            .then(
                if (canCycle) {
                    Modifier.clickable {
                        val nextCodec = if (codecs.size > 1 && selectedCodec != null) {
                            codecs[(codecs.indexOf(selectedCodec) + 1).mod(codecs.size)]
                        } else selectedCodec
                        val target = audioStreams.filter { nextCodec == null || it.codec == nextCodec }
                            .maxByOrNull { it.bitrate } ?: audioStreams.first()
                        onSelectStream(target)
                    }
                } else Modifier
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = chrome.content,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = chrome.content,
                maxLines = 1
            )
        }
    }
}

