package com.example.tsuki.ui.player

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.tsuki.ui.theme.tabularNums
import androidx.lifecycle.repeatOnLifecycle

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.tsuki.ui.components.VideoDoubleTapSeekOverlay
import com.example.tsuki.ui.components.VideoLockShield
import com.example.tsuki.ui.components.VideoSubtitlesSlot
import com.example.tsuki.ui.components.VideoChaptersSheet
import com.example.tsuki.ui.components.VideoSubtitleTrackSheet
import com.example.tsuki.network.video.fetchRelatedPage
import com.example.tsuki.network.video.getCachedRelatedPage
import com.example.tsuki.network.video.toMediaTrack
import com.example.tsuki.network.video.VideoItemLite
import com.example.tsuki.network.video.VideoRelatedPage
import com.example.tsuki.network.video.fetchCaptionTracks
import com.example.tsuki.network.video.fetchCaptionText
import com.example.tsuki.network.video.VideoCaptionTrack
import com.example.tsuki.network.video.fetchVideoChapters
import com.example.tsuki.network.video.VideoChapter
import com.example.tsuki.network.video.CommentSortOption
import com.example.tsuki.network.video.CommentTimestampSpan
import com.example.tsuki.network.video.VideoComment
import com.example.tsuki.network.video.fetchCommentThreads
import com.example.tsuki.network.video.findCommentTimestamps
import com.example.tsuki.network.video.likeComment
import com.example.tsuki.network.video.loadRepliesPage
import com.example.tsuki.network.video.postComment
import com.example.tsuki.network.video.postCommentReply
import com.example.tsuki.ui.player.subtitle.SubtitleCue
import com.example.tsuki.ui.player.subtitle.SubtitleStyle
import com.example.tsuki.ui.player.subtitle.SubtitlePreferences
import com.example.tsuki.ui.player.subtitle.SubtitleCustomizer
import com.example.tsuki.ui.player.subtitle.parseVttToCues
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.data.local.WatchProgressSaveEffect
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.tsuki.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.example.tsuki.ui.components.M3MorphingPlayPauseButton
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.PlayerMode
import com.example.tsuki.network.RydVoteData
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.playback.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.collection.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext


@OptIn(UnstableApi::class)
internal fun chapterFractions(startSeconds: List<Int>, durationMs: Long): List<Float> =
    if (durationMs <= 0L) emptyList()
    else startSeconds.map { it * 1000f / durationMs }.filter { it > 0f && it < 1f }

@Composable
internal fun VideoSeekBarRow(
    playerController: PlayerController,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackSpeed: Float,
    chapters: List<VideoChapter>,
    onScrubChapter: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val tick by playerController.playbackTick.collectAsStateWithLifecycle()
    val currentPosition = tick.positionMs
    val duration = tick.durationMs
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        var videoSliderDragValue by remember { mutableStateOf<Float?>(null) }
        val latestPosition by rememberUpdatedState(currentPosition)
        val latestSpeed by rememberUpdatedState(playbackSpeed)
        val latestDuration by rememberUpdatedState(duration)
        val latestBuffering by rememberUpdatedState(isBuffering)
        val videoLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val interpolatedPositionState = remember { mutableLongStateOf(currentPosition) }
        LaunchedEffect(currentPosition, isPlaying) {
            if (!isPlaying || duration <= 0L) {
                interpolatedPositionState.longValue = currentPosition
            }
        }
        LaunchedEffect(videoLifecycleOwner, isPlaying, duration) {
            if (isPlaying && duration > 0L) {
                videoLifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                    var lastFrameNanos = 0L
                    while (true) {
                        delay(120L)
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
        val displaySeconds by remember(duration) {
            androidx.compose.runtime.derivedStateOf {
                val pos = videoSliderDragValue?.let { (it * duration).toLong() }
                    ?: interpolatedPositionState.longValue
                (pos / 1000L).coerceAtLeast(0L)
            }
        }
        Text(
            text = formatTime(displaySeconds * 1000L),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabularNums()
        )
        val videoProgress by remember(duration) {
            androidx.compose.runtime.derivedStateOf {
                if (duration > 0L) {
                    ((interpolatedPositionState.longValue / 100L) * 100f / duration.toFloat()).coerceIn(0f, 1f)
                } else 0f
            }
        }
        val chapterMarks = remember(chapters, duration) {
            chapterFractions(chapters.map { it.startTimeSeconds }, duration)
        }
        Slider(
            value = videoSliderDragValue ?: videoProgress,
            onValueChange = { value ->
                videoSliderDragValue = value
                if (chapters.isNotEmpty()) {
                    val seconds = (value * duration).toLong() / 1000L
                    onScrubChapter(chapters.lastOrNull { it.startTimeSeconds <= seconds }?.title)
                }
            },
            onValueChangeFinished = {
                videoSliderDragValue?.let { frac ->
                    playerController.seekTo((frac * duration).toLong())
                }
                videoSliderDragValue = null
                if (chapters.isNotEmpty()) onScrubChapter(null)
            },
            colors = SliderDefaults.colors(
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                thumbColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .drawWithContent {
                    drawContent()
                    val inset = 2.dp.toPx()
                    val mark = Size(2.dp.toPx(), 6.dp.toPx())
                    chapterMarks.forEach { fraction ->
                        val x = inset + fraction * (size.width - inset * 2)
                        drawRect(
                            color = Color.Black.copy(alpha = 0.7f),
                            topLeft = Offset(x - mark.width / 2, center.y - mark.height / 2),
                            size = mark
                        )
                    }
                }
        )
        Text(
            text = formatTime(duration),
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabularNums()
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoSubtitlesLiveSlot(
    cues: List<SubtitleCue>,
    playerController: PlayerController,
    style: SubtitleStyle,
    modifier: Modifier = Modifier
) {
    val tick by playerController.playbackTick.collectAsStateWithLifecycle()
    VideoSubtitlesSlot(
        cues = cues,
        positionMs = tick.positionMs,
        style = style,
        modifier = modifier
    )
}

@Composable
fun ActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color? = null,
    isSelected: Boolean = false
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "ActionChipScale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(50),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else if (tint != null) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surfaceContainerHighest,
        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                       else tint ?: MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else tint ?: MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun RelatedVideoCard(
    video: MediaTrack,
    onClick: () -> Unit
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "RelatedCardScale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (video.artworkUrl != null) {
                AsyncImage(
                    model = com.example.tsuki.ui.components.rememberVideoCardImageModel(video.artworkUrl),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (video.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatTime(video.durationMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.Top
        ) {
            com.example.tsuki.ui.components.ChannelAvatar(
                avatarUrl = video.channelThumbnailUrl,
                channelName = video.artist,
                size = 38.dp,
                excludeArtworkUrl = video.artworkUrl
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(2.dp))

                val subInfo = buildString {
                    append(video.artist)
                    if (!video.viewCountText.isNullOrBlank()) {
                        append(" • ")
                        append(video.viewCountText)
                    }
                    if (!video.publishedTimeText.isNullOrBlank()) {
                        append(" • ")
                        append(video.publishedTimeText)
                    }
                }

                Text(
                    text = subInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

        }
    }
}

internal fun formatCount(count: Long): String {
    return when {
        count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
        count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}

internal fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}

@Composable
fun VideoRelatedPagedSlot(
    videoId: String,
    modifier: Modifier = Modifier
) {
}

