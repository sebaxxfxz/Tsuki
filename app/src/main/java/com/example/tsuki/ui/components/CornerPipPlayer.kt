package com.example.tsuki.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerController
import kotlin.math.roundToInt

internal data class PipDragBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float
)

internal fun computeCornerPipBounds(
    containerWidthPx: Float,
    containerHeightPx: Float,
    pipWidthPx: Float,
    pipHeightPx: Float,
    leftInsetPx: Float,
    topInsetPx: Float,
    rightInsetPx: Float,
    bottomInsetPx: Float,
    edgeMarginPx: Float,
    bottomClearancePx: Float
): PipDragBounds {
    val minX = leftInsetPx + edgeMarginPx
    val maxX = (containerWidthPx - rightInsetPx - edgeMarginPx - pipWidthPx).coerceAtLeast(minX)
    val minY = topInsetPx + edgeMarginPx
    val maxY = (containerHeightPx - bottomInsetPx - bottomClearancePx - pipHeightPx).coerceAtLeast(minY)
    return PipDragBounds(minX = minX, maxX = maxX, minY = minY, maxY = maxY)
}

internal fun resolvePipPosition(
    bounds: PipDragBounds,
    fractionX: Float,
    fractionY: Float
): Pair<Float, Float> {
    val fx = fractionX.coerceIn(0f, 1f)
    val fy = fractionY.coerceIn(0f, 1f)
    val x = bounds.minX + (bounds.maxX - bounds.minX) * fx
    val y = bounds.minY + (bounds.maxY - bounds.minY) * fy
    return x to y
}

@UnstableApi
@Composable
fun CornerPipPlayer(
    track: MediaTrack?,
    isPlaying: Boolean,
    isVideoMode: Boolean,
    playerController: PlayerController,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onEnterSystemPip: () -> Unit,
    attachVideoSurface: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (track == null) return

    var fractionX by rememberSaveable { mutableFloatStateOf(1f) }
    var fractionY by rememberSaveable { mutableFloatStateOf(1f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val isCompactHeight = maxHeight < 500.dp
        val pipWidthDp = if (isCompactHeight) 208.dp else 252.dp
        val pipWidthPx = with(density) { pipWidthDp.toPx() }
        var pipHeightPx by remember(pipWidthDp) { mutableFloatStateOf(0f) }
        val effectivePipHeightPx = if (pipHeightPx > 0f) {
            pipHeightPx
        } else {
            (pipWidthPx * 9f / 16f) + with(density) { 64.dp.toPx() }
        }
        val safeInsets = WindowInsets.safeDrawing
        val leftInsetPx = safeInsets.getLeft(density, layoutDirection).toFloat()
        val topInsetPx = safeInsets.getTop(density).toFloat()
        val rightInsetPx = safeInsets.getRight(density, layoutDirection).toFloat()
        val bottomInsetPx = safeInsets.getBottom(density).toFloat()
        val edgeMarginPx = with(density) { 12.dp.toPx() }
        val bottomClearancePx = with(density) { (if (isCompactHeight) 74.dp else 80.dp).toPx() }
        val bounds = computeCornerPipBounds(
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            pipWidthPx = pipWidthPx,
            pipHeightPx = effectivePipHeightPx,
            leftInsetPx = leftInsetPx,
            topInsetPx = topInsetPx,
            rightInsetPx = rightInsetPx,
            bottomInsetPx = bottomInsetPx,
            edgeMarginPx = edgeMarginPx,
            bottomClearancePx = bottomClearancePx
        )
        val latestBounds by rememberUpdatedState(bounds)

        Box(
            modifier = Modifier
                .offset {
                    val (px, py) = resolvePipPosition(bounds, fractionX, fractionY)
                    IntOffset(px.roundToInt(), py.roundToInt())
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val b = latestBounds
                        val (curX, curY) = resolvePipPosition(b, fractionX, fractionY)
                        val nextX = (curX + dragAmount.x).coerceIn(b.minX, b.maxX)
                        val nextY = (curY + dragAmount.y).coerceIn(b.minY, b.maxY)
                        val spanX = b.maxX - b.minX
                        val spanY = b.maxY - b.minY
                        fractionX = if (spanX > 1f) ((nextX - b.minX) / spanX).coerceIn(0f, 1f) else 1f
                        fractionY = if (spanY > 1f) ((nextY - b.minY) / spanY).coerceIn(0f, 1f) else 1f
                    }
                }
                .onSizeChanged { if (it.height > 0) pipHeightPx = it.height.toFloat() }
                .shadow(12.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .width(pipWidthDp)
        ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(Color.Black)
            ) {
                if (isVideoMode) {
                    val ctrl by playerController.mediaControllerFlow.collectAsStateWithLifecycle()
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                player = if (attachVideoSurface) playerController.mediaController else null
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            val targetPlayer = if (attachVideoSurface) ctrl else null
                            if (view.player != targetPlayer) view.player = targetPlayer
                        },
                        onRelease = { view ->
                            if (view.player != null) view.player = null
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    if (track.artworkUrl != null) {
                        AsyncImage(
                            model = rememberListImageModel(track.artworkUrl),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .clickable { playerController.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(if (isPlaying) R.string.common_pause else R.string.common_play),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        IconButton(onClick = onEnterSystemPip, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.vid_pip),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        IconButton(onClick = onExpand, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = stringResource(R.string.vid_fullscreen),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_close),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).clickable { onExpand() }) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { playerController.togglePlayPause() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.common_pause else R.string.common_play),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
    }
}
