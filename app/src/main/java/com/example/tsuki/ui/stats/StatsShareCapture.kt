package com.example.tsuki.ui.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import com.example.tsuki.R
import com.example.tsuki.data.local.StatsSnapshot
import com.example.tsuki.ui.player.ShareCardFormat
import com.example.tsuki.ui.player.StatsShareCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

suspend fun shareBitmapPng(context: Context, bitmap: Bitmap, fileName: String): Boolean {
    return withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, fileName)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.common_share)))
            }
            true
        }.getOrDefault(false)
    }
}

suspend fun captureWindowFallback(window: Window?, bounds: Rect?): Bitmap? {
    if (window == null || bounds == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val width = bounds.width.toInt().coerceAtLeast(1)
    val height = bounds.height.toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val rect = android.graphics.Rect(
        bounds.left.toInt(),
        bounds.top.toInt(),
        bounds.right.toInt(),
        bounds.bottom.toInt()
    )
    return suspendCancellableCoroutine { cont ->
        runCatching {
            PixelCopy.request(
                window,
                rect,
                bitmap,
                { result ->
                    if (cont.isActive) {
                        cont.resume(if (result == PixelCopy.SUCCESS) bitmap else null)
                    }
                },
                Handler(Looper.getMainLooper())
            )
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }
}

@Composable
fun StatsShareDialog(
    snapshot: StatsSnapshot,
    periodLabel: String,
    archetypeTitle: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    var format by remember { mutableStateOf(ShareCardFormat.STORY_9_16) }
    var isSharing by remember { mutableStateOf(false) }
    var cardBounds by remember { mutableStateOf<Rect?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = format == ShareCardFormat.STORY_9_16,
                        onClick = { format = ShareCardFormat.STORY_9_16 },
                        label = { Text(stringResource(R.string.stats_share_format_story)) }
                    )
                    FilterChip(
                        selected = format == ShareCardFormat.SQUARE_1_1,
                        onClick = { format = ShareCardFormat.SQUARE_1_1 },
                        label = { Text(stringResource(R.string.stats_share_format_square)) }
                    )
                }

                Box(
                    modifier = Modifier
                        .width(if (format == ShareCardFormat.STORY_9_16) 240.dp else 296.dp)
                        .onGloballyPositioned { cardBounds = it.boundsInWindow() }
                        .drawWithContent {
                            graphicsLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(graphicsLayer)
                        }
                ) {
                    StatsShareCard(
                        periodLabel = periodLabel,
                        totalTimeMs = snapshot.totals.totalTimeListenedMs,
                        plays = snapshot.totals.totalPlays,
                        uniqueSongs = snapshot.totals.uniqueSongs,
                        uniqueArtists = snapshot.totals.uniqueArtists,
                        topSongs = snapshot.topSongs,
                        topArtist = snapshot.topArtists.firstOrNull(),
                        archetypeTitle = archetypeTitle,
                        format = format
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, enabled = !isSharing) {
                        Text(stringResource(R.string.common_close))
                    }
                    FilledTonalButton(
                        enabled = !isSharing,
                        onClick = {
                            isSharing = true
                            scope.launch {
                                val captured = runCatching {
                                    graphicsLayer.toImageBitmap().asAndroidBitmap()
                                }.getOrNull() ?: captureWindowFallback(dialogWindow, cardBounds)
                                val fileName = "tsuki_stats_${snapshot.period.name.lowercase()}_${format.slug}.png"
                                val ok = captured != null && shareBitmapPng(context, captured, fileName)
                                isSharing = false
                                if (ok) {
                                    onDismiss()
                                } else {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.player_image_fail),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    ) {
                        if (isSharing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.common_share))
                    }
                }
            }
        }
    }
}
