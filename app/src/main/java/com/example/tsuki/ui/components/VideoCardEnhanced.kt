@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.tsuki.ui.components

import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.outlined.Headphones
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.containsVideo
import com.example.tsuki.data.local.toggleWatchLater
import com.example.tsuki.data.local.watchLaterTracks
import com.example.tsuki.playback.PlayerController
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.R
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.DownloadEngine
import kotlinx.coroutines.launch

fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}

fun formatViewCount(count: Long): String = when {
    count >= 1_000_000_000 -> String.format("%.1fB", count / 1_000_000_000.0)
    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
    else -> count.toString()
}

@Composable
fun PulsingLiveDot(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val dotVisibility by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = M3MotionTokens.DurationExtraLong1, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_visibility"
    )
    Box(
        modifier = modifier
            .size(8.dp)
            .graphicsLayer { this.alpha = dotVisibility }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.error)
    )
}

@Composable
fun DownloadQualityDialog(
    track: MediaTrack,
    onDismiss: () -> Unit,
    onDownloadStarted: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadEngine = remember { com.example.tsuki.di.koinGet<DownloadEngine>() }
    var isDownloading by remember { mutableStateOf(false) }
    var progressPercent by remember { mutableIntStateOf(0) }

    val dlSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        sheetState = dlSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.video_dl_content),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isDownloading) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = stringResource(R.string.video_dl_progress, progressPercent),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.video_format_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                Surface(
                    onClick = {
                        isDownloading = true
                        onDownloadStarted(context.getString(R.string.video_dl_audio))
                        scope.launch {
                            val res = downloadEngine.downloadTrack(track) { p -> progressPercent = p }
                            isDownloading = false
                            if (res != null) {
                                Toast.makeText(context, context.getString(R.string.video_audio_ok), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, context.getString(R.string.video_audio_fail), Toast.LENGTH_SHORT).show()
                            }
                            onDismiss()
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.video_audio_hq), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.video_audio_hq_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Surface(
                    onClick = {
                        isDownloading = true
                        onDownloadStarted(context.getString(R.string.video_dl_1080))
                        scope.launch {
                            val res = downloadEngine.downloadVideo(track, quality = "1080p") { p -> progressPercent = p }
                            isDownloading = false
                            if (res != null) {
                                Toast.makeText(context, context.getString(R.string.video_video_ok), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, context.getString(R.string.video_video_fail), Toast.LENGTH_SHORT).show()
                            }
                            onDismiss()
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Hd, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.video_1080), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.video_1080_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Surface(
                    onClick = {
                        isDownloading = true
                        onDownloadStarted(context.getString(R.string.video_dl_720))
                        scope.launch {
                            val res = downloadEngine.downloadVideo(track, quality = "720p") { p -> progressPercent = p }
                            isDownloading = false
                            if (res != null) {
                                Toast.makeText(context, context.getString(R.string.video_720_ok), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, context.getString(R.string.video_video_fail), Toast.LENGTH_SHORT).show()
                            }
                            onDismiss()
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.video_720), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.video_720_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SponsorBlockProgressOverlay(
    progress: Float,
    durationSec: Int,
    sponsorSegments: List<Pair<Long, Long>>,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackBgColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)
    val sponsorColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)

    Canvas(modifier = modifier.fillMaxWidth().height(4.dp)) {
        val totalMs = if (durationSec > 0) durationSec * 1000L else 1L
        drawRect(color = trackBgColor, size = size)
        val progressWidth = (progress.coerceIn(0f, 1f)) * size.width
        drawRect(color = primaryColor, size = Size(progressWidth, size.height))
        if (durationSec > 0) {
            sponsorSegments.forEach { (startMs, endMs) ->
                val startX = (startMs.toFloat() / totalMs).coerceIn(0f, 1f) * size.width
                val endX = (endMs.toFloat() / totalMs).coerceIn(0f, 1f) * size.width
                val segWidth = (endX - startX).coerceAtLeast(2f)
                drawRect(
                    color = sponsorColor,
                    topLeft = Offset(startX, 0f),
                    size = Size(segWidth, size.height)
                )
            }
        }
    }
}

@Composable
fun MixArtworkPlaceholder(modifier: Modifier = Modifier) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val decorColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.32f),
                    tertiaryColor.copy(alpha = 0.14f),
                    MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
        )
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                decorColor.copy(alpha = 0.05f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.78f, size.height * 0.30f)
            )
            drawCircle(
                decorColor.copy(alpha = 0.04f),
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.18f, size.height * 0.78f)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(Alignment.Center)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = primaryColor.copy(alpha = 0.85f),
                modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.video_mix_noart),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "MIX",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 2.sp),
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun QuickAddToQueueButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        shape = CircleShape,
        modifier = modifier.size(28.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = stringResource(R.string.pld_add_queue),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun VideoCardEnhanced(
    video: MediaTrack,
    onClick: () -> Unit,
    onMoreClick: () -> Unit = {},
    onChannelClick: ((String) -> Unit)? = null,
    onAddToQueue: ((MediaTrack) -> Unit)? = null,
    onPlayNext: ((MediaTrack) -> Unit)? = null,
    onPlayRadio: ((MediaTrack) -> Unit)? = null,
    onResumeClick: ((MediaTrack, Long) -> Unit)? = null,
    watchProgress: Float? = null,
    showQuickAdd: Boolean = false,
    modifier: Modifier = Modifier,
    highlightQuery: String = ""
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val favManager = remember { com.example.tsuki.di.koinGet<FavoritesManager>() }

    var isFavorite by remember { mutableStateOf(false) }

    var showQuickActions by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPercent by remember { mutableFloatStateOf(0f) }

    val targetVideoId = video.videoId?.takeIf { it.isNotBlank() } ?: video.id
    val progressEntry = rememberWatchProgress(targetVideoId, fallbackId = video.id)
    val storedProgress = progressEntry?.progressFraction
    val effectiveProgress = watchProgress ?: storedProgress
    val isWatched = VideoWatchProgressStore.isWatched(effectiveProgress)
    val shouldResume = progressEntry != null && VideoWatchProgressStore.shouldResume(progressEntry.positionMs, progressEntry.durationMs)

    LaunchedEffect(showMenu) {
        if (showMenu) {
            isFavorite = runCatching { favManager.isTrackFavorite(video) }.getOrDefault(false)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = M3MotionTokens.expressiveBouncy(),
        label = "CardSpringScale"
    )

    var thumbnailReady by remember(video.id) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showQuickActions = true
                    },
                    onClick = onClick
                )
                .pointerInput(video.durationSeconds) {
                    if (video.durationSeconds > 0) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isScrubbing = true
                                scrubPercent = (offset.x / size.width).coerceIn(0f, 1f)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = { isScrubbing = false },
                            onDragCancel = { isScrubbing = false },
                            onHorizontalDrag = { _, dragAmount ->
                                val delta = dragAmount / size.width
                                scrubPercent = (scrubPercent + delta).coerceIn(0f, 1f)
                            }
                        )
                    }
                }
        ) {
            if (video.artworkUrl.isNullOrBlank()) {
                MixArtworkPlaceholder(modifier = Modifier.fillMaxSize())
            }

            AsyncImage(
                model = rememberVideoCardImageModel(video.artworkUrl),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                onState = { state ->
                    thumbnailReady = state is coil3.compose.AsyncImagePainter.State.Success ||
                        state is coil3.compose.AsyncImagePainter.State.Error
                },
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (video.isUpcoming) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.video_soon),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else if (video.isLive) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PulsingLiveDot()
                            Text(
                                text = stringResource(R.string.video_live),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                } else if (video.durationSeconds > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = formatDuration(video.durationSeconds),
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (showQuickAdd && onAddToQueue != null) {
                QuickAddToQueueButton(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    onClick = {
                        onAddToQueue.invoke(video)
                        Toast.makeText(context, context.getString(R.string.pld_added), Toast.LENGTH_SHORT).show()
                    }
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isScrubbing,
                enter = fadeIn(tween(M3MotionTokens.DurationShort3)),
                exit = fadeOut(tween(M3MotionTokens.DurationShort4)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val currentSeekSec = (scrubPercent * video.durationSeconds).toInt()
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                    tonalElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AvTimer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${formatDuration(currentSeekSec)} / ${formatDuration(video.durationSeconds)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isWatched) {
                WatchedBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }

            val displayProgress = if (isScrubbing) scrubPercent else effectiveProgress
            if (displayProgress != null) {
                VideoProgressBar(
                    progress = displayProgress,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable {
                        val channelId = video.channelId
                        if (channelId != null && onChannelClick != null) {
                            onChannelClick(channelId)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ChannelAvatar(
                    avatarUrl = video.channelThumbnailUrl,
                    channelName = video.artist,
                    size = 38.dp,
                    excludeArtworkUrl = video.artworkUrl,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                com.example.tsuki.ui.components.search.HighlightedText(
                    text = video.title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 18.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val viewsSuffix = stringResource(R.string.video_views)
                Text(
                    text = buildString {
                        append(video.artist)
                        if (video.viewCount > 0) {
                            append(" • ")
                            append(formatViewCount(video.viewCount))
                            append(viewsSuffix)
                        }
                        if (!video.publishedTimeText.isNullOrBlank()) {
                            append(" • ")
                            append(video.publishedTimeText)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.common_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (showMenu) {
                    val downloadEngine = remember { com.example.tsuki.di.koinGet<DownloadEngine>() }
                    val isDownloaded = remember(video.id) { downloadEngine.isDownloaded(video.videoId ?: video.id) }
                    val favLabel = if (isFavorite) stringResource(R.string.common_favorite) else stringResource(R.string.player_add_fav)
                    val radioLabel = stringResource(R.string.pld_start_radio)
                    val playNextLabel = stringResource(R.string.pld_play_next)
                    val addQueueLabel = stringResource(R.string.pld_add_queue)
                    val dlLabel = if (isDownloaded) stringResource(R.string.video_downloaded_saved) else stringResource(R.string.common_download)
                    val moreLabel = stringResource(R.string.common_more_options)
                    val inWatchLater = rememberInWatchLater(video)
                    val watchLaterLabel = stringResource(if (inWatchLater) R.string.vid_watch_later_remove else R.string.vid_watch_later)
                    val audioOnlyLabel = stringResource(R.string.vid_audio_only)
                    val resumeLabel = if (shouldResume && progressEntry != null) {
                        "Reanudar (${formatDuration((progressEntry.positionMs / 1000).toInt())})"
                    } else null

                    TsukiActionSheet(
                        title = video.title,
                        subtitle = video.artist,
                        actions = buildList {
                            add(
                                TsukiSheetAction(
                                    label = favLabel,
                                    icon = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        scope.launch { isFavorite = favManager.toggleFavorite(video) }
                                    }
                                )
                            )
                            if (resumeLabel != null && progressEntry != null) {
                                add(
                                    TsukiSheetAction(
                                        label = resumeLabel,
                                        icon = Icons.Rounded.AvTimer,
                                        onClick = {
                                            if (onResumeClick != null) {
                                                onResumeClick(video, progressEntry.positionMs)
                                            } else {
                                                onClick()
                                            }
                                        }
                                    )
                                )
                            }
                            if (onPlayRadio != null) {
                                add(
                                    TsukiSheetAction(
                                        label = radioLabel,
                                        icon = Icons.Rounded.Radio,
                                        onClick = {
                                            onPlayRadio.invoke(video)
                                            Toast.makeText(context, context.getString(R.string.pld_starting_radio_artist, video.artist), Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                )
                            }
                            add(
                                TsukiSheetAction(
                                    label = playNextLabel,
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    onClick = {
                                        onPlayNext?.invoke(video)
                                        Toast.makeText(context, context.getString(R.string.pld_will_play_next), Toast.LENGTH_SHORT).show()
                                    }
                                )
                            )
                            add(
                                TsukiSheetAction(
                                    label = addQueueLabel,
                                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    onClick = {
                                        onAddToQueue?.invoke(video)
                                        Toast.makeText(context, context.getString(R.string.pld_added), Toast.LENGTH_SHORT).show()
                                    }
                                )
                            )
                            add(
                                TsukiSheetAction(
                                    label = watchLaterLabel,
                                    icon = if (inWatchLater) Icons.Filled.WatchLater else Icons.Outlined.WatchLater,
                                    onClick = { scope.launch { toggleWatchLaterWithToast(context, video) } }
                                )
                            )
                            add(
                                TsukiSheetAction(
                                    label = audioOnlyLabel,
                                    icon = Icons.Outlined.Headphones,
                                    onClick = { playAudioOnly(video) }
                                )
                            )
                            add(
                                TsukiSheetAction(
                                    label = dlLabel,
                                    icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                    onClick = {
                                        if (isDownloaded) {
                                            downloadEngine.deleteDownloadedTrack(video.videoId ?: video.id)
                                            Toast.makeText(context, context.getString(R.string.pld_track_removed_dl), Toast.LENGTH_SHORT).show()
                                        } else {
                                            showDownloadDialog = true
                                        }
                                    }
                                )
                            )
                            add(
                                TsukiSheetAction(
                                    label = moreLabel,
                                    icon = Icons.Rounded.MoreVert,
                                    onClick = { showQuickActions = true }
                                )
                            )
                        },
                        onDismiss = { showMenu = false }
                    )
                }
            }
        }
    }

    if (showDownloadDialog) {
        DownloadQualityDialog(
            track = video,
            onDismiss = {
                showDownloadDialog = false
            },
            onDownloadStarted = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showQuickActions) {
        VideoQuickActionsSheetTSuki(
            video = video,
            onDismiss = {
                showQuickActions = false
            },
            onChannelClick = onChannelClick
        )
    }
}

@Composable
fun VideoCardCompact(
    video: MediaTrack,
    onClick: () -> Unit,
    onChannelClick: ((String) -> Unit)? = null,
    onAddToQueue: ((MediaTrack) -> Unit)? = null,
    onPlayNext: ((MediaTrack) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showQuickActions by remember { mutableStateOf(false) }
    val targetVideoId = video.videoId?.takeIf { it.isNotBlank() } ?: video.id
    val watchProgress = rememberWatchProgressFraction(targetVideoId, fallbackId = video.id)
    val isWatched = VideoWatchProgressStore.isWatched(watchProgress)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(132.dp)
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (video.artworkUrl.isNullOrBlank()) {
                MixArtworkPlaceholder(modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = rememberListImageModel(video.artworkUrl),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (video.durationSeconds > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                ) {
                    Text(
                        text = formatDuration(video.durationSeconds),
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            if (isWatched) {
                WatchedBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                )
            }
            if (watchProgress != null) {
                VideoProgressBar(
                    progress = watchProgress,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${video.artist}${if (video.viewCount > 0) " • " + formatViewCount(video.viewCount) else ""}",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = { showQuickActions = true },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.common_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    if (showQuickActions) {
        VideoQuickActionsSheetTSuki(
            video = video,
            onDismiss = { showQuickActions = false },
            onChannelClick = onChannelClick
        )
    }
}

@Composable
fun CompactVideoCard(
    video: MediaTrack,
    onClick: () -> Unit,
    onAddToQueue: ((MediaTrack) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val targetVideoId = video.videoId?.takeIf { it.isNotBlank() } ?: video.id
    val watchProgress = rememberWatchProgressFraction(targetVideoId, fallbackId = video.id)
    val isWatched = VideoWatchProgressStore.isWatched(watchProgress)
    Column(
        modifier = modifier
            .width(240.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (video.artworkUrl.isNullOrBlank()) {
                MixArtworkPlaceholder(modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = rememberListImageModel(video.artworkUrl),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (video.durationSeconds > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                ) {
                    Text(
                        text = formatDuration(video.durationSeconds),
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            if (onAddToQueue != null) {
                QuickAddToQueueButton(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    onClick = {
                        onAddToQueue.invoke(video)
                        Toast.makeText(context, context.getString(R.string.pld_added), Toast.LENGTH_SHORT).show()
                    }
                )
            }
            if (isWatched) {
                WatchedBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }
            if (watchProgress != null) {
                VideoProgressBar(
                    progress = watchProgress,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = video.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = buildString {
                append(video.artist)
                if (!video.publishedTimeText.isNullOrBlank()) {
                    append(" • ")
                    append(video.publishedTimeText)
                }
            },
            style = MaterialTheme.typography.labelSmall.tabularNums(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun VideoCardGrid(
    video: MediaTrack,
    onClick: () -> Unit,
    onChannelClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val targetVideoId = video.videoId?.takeIf { it.isNotBlank() } ?: video.id
    val watchProgress = rememberWatchProgressFraction(targetVideoId, fallbackId = video.id)
    val isWatched = VideoWatchProgressStore.isWatched(watchProgress)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = M3MotionTokens.expressiveBouncy(),
        label = "pressScale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = ripple(), onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (video.artworkUrl.isNullOrBlank()) {
                MixArtworkPlaceholder(modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = rememberListImageModel(video.artworkUrl),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (video.isLive || video.durationSeconds > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (video.isLive) stringResource(R.string.video_live) else formatDuration(video.durationSeconds),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
            if (isWatched) {
                WatchedBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }
            if (watchProgress != null) {
                VideoProgressBar(
                    progress = watchProgress,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = video.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = listOfNotNull(video.artist, video.viewCountText, video.publishedTimeText)
                .joinToString(" · "),
            style = MaterialTheme.typography.bodySmall.tabularNums(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun rememberInWatchLater(video: MediaTrack): Boolean {
    val context = LocalContext.current
    val tracks by remember {
        watchLaterTracks(HomePreferences(context), com.example.tsuki.di.koinGet<LocalPlaylistManager>())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(Unit) { com.example.tsuki.di.koinGet<LocalPlaylistManager>().refresh() }
    return tracks.containsVideo(video)
}

private suspend fun toggleWatchLaterWithToast(context: android.content.Context, video: MediaTrack) {
    runCatching {
        toggleWatchLater(
            HomePreferences(context),
            com.example.tsuki.di.koinGet<LocalPlaylistManager>(),
            video,
            context.getString(R.string.vid_watch_later)
        )
    }.onSuccess { added ->
        val message = if (added) R.string.pld_added else R.string.vid_watch_later_removed
        Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show()
    }
}

private fun playAudioOnly(video: MediaTrack) {
    com.example.tsuki.di.koinGet<PlayerController>().playTrack(video, playAsVideo = false)
}

@Composable
fun VideoQuickActionsSheetTSuki(
    video: MediaTrack,
    onDismiss: () -> Unit,
    onChannelClick: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { HomePreferences(context) }
    val favManager = remember { com.example.tsuki.di.koinGet<FavoritesManager>() }
    val historyManager = remember { com.example.tsuki.di.koinGet<WatchHistoryManager>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AsyncImage(
                    model = rememberListImageModel(video.artworkUrl),
                    contentDescription = null,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = video.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Surface(
                onClick = {
                    scope.launch {
                        favManager.addFavorite(video)
                        prefs.likeVideo(video.id)
                    }
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.video_like_hint), style = MaterialTheme.typography.bodyLarge)
                }
            }

            val inWatchLater = rememberInWatchLater(video)
            Surface(
                onClick = {
                    scope.launch {
                        toggleWatchLaterWithToast(context, video)
                        onDismiss()
                    }
                },
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (inWatchLater) Icons.Filled.WatchLater else Icons.Outlined.WatchLater, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text(stringResource(if (inWatchLater) R.string.vid_watch_later_remove else R.string.vid_watch_later), style = MaterialTheme.typography.bodyLarge)
                }
            }

            Surface(
                onClick = {
                    playAudioOnly(video)
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.vid_audio_only), style = MaterialTheme.typography.bodyLarge)
                }
            }

            val progressStore = remember { com.example.tsuki.di.koinGet<VideoWatchProgressStore>() }
            val targetVideoId = video.videoId?.takeIf { it.isNotBlank() } ?: video.id
            Surface(
                onClick = {
                    scope.launch {
                        historyManager.recordPlayback(video, watchDurationMs = video.durationMs)
                        progressStore.saveProgress(targetVideoId, if (video.durationMs > 0L) video.durationMs else 1000L, video.durationMs)
                    }
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.video_seen), style = MaterialTheme.typography.bodyLarge)
                }
            }

            Surface(
                onClick = {
                    scope.launch {
                        prefs.blockVideo(video.id)
                        video.channelId?.let { prefs.blockChannel(it) }
                    }
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.video_hide), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                }
            }

            val channelId = video.channelId
            if (onChannelClick != null && channelId != null) {
                Surface(
                    onClick = {
                        onDismiss()
                        onChannelClick(channelId)
                    },
                    shape = MaterialTheme.shapes.small,
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                        Text(stringResource(R.string.video_go_channel, video.artist), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.common_close))
            }
        }
    }
}
