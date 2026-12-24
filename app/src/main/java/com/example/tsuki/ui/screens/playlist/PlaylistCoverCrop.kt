package com.example.tsuki.ui.screens.playlist

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.tsuki.R
import kotlin.math.roundToInt

const val PLAYLIST_HERO_ASPECT = 0.85f

private const val MAX_ZOOM = 5f

data class CoverCrop(val left: Int, val top: Int, val width: Int, val height: Int)

fun coverCrop(imageWidth: Int, imageHeight: Int, aspect: Float, zoom: Float, centerX: Float, centerY: Float): CoverCrop {
    val baseWidth = minOf(imageWidth.toFloat(), imageHeight * aspect)
    val width = (baseWidth / zoom).roundToInt().coerceIn(1, imageWidth)
    val height = (baseWidth / aspect / zoom).roundToInt().coerceIn(1, imageHeight)
    val left = (centerX - width / 2f).roundToInt().coerceIn(0, imageWidth - width)
    val top = (centerY - height / 2f).roundToInt().coerceIn(0, imageHeight - height)
    return CoverCrop(left, top, width, height)
}

@Composable
internal fun PlaylistCoverCropDialog(
    source: Bitmap,
    onConfirm: (CoverCrop) -> Unit,
    onDismiss: () -> Unit
) {
    val image = remember(source) { source.asImageBitmap() }
    var zoom by remember(source) { mutableFloatStateOf(1f) }
    var center by remember(source) { mutableStateOf(Offset(source.width / 2f, source.height / 2f)) }
    var frame by remember { mutableStateOf(IntSize.Zero) }

    fun crop() = coverCrop(source.width, source.height, PLAYLIST_HERO_ASPECT, zoom, center.x, center.y)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.pld_cover_crop_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f, fill = false)) {
                Canvas(
                    Modifier
                        .aspectRatio(PLAYLIST_HERO_ASPECT)
                        .clip(RoundedCornerShape(28.dp))
                        .onSizeChanged { frame = it }
                        .pointerInput(source) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                if (frame.width == 0) return@detectTransformGestures
                                zoom = (zoom * gestureZoom).coerceIn(1f, MAX_ZOOM)
                                val current = crop()
                                val scale = current.width / frame.width.toFloat()
                                center = Offset(
                                    current.left + current.width / 2f - pan.x * scale,
                                    current.top + current.height / 2f - pan.y * scale
                                )
                            }
                        }
                ) {
                    val current = crop()
                    drawImage(
                        image = image,
                        srcOffset = IntOffset(current.left, current.top),
                        srcSize = IntSize(current.width, current.height),
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        filterQuality = FilterQuality.Medium
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
                Button(onClick = { onConfirm(crop()) }) { Text(stringResource(R.string.common_save)) }
            }
        }
    }
}
