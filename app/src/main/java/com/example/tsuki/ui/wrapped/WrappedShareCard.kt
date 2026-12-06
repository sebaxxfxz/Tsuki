package com.example.tsuki.ui.wrapped

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.local.WrappedSlideType
import com.example.tsuki.ui.player.ShareCardFormat
import com.example.tsuki.ui.player.formatStatsTime
import com.example.tsuki.ui.stats.archetypeTitleRes
import com.example.tsuki.ui.stats.captureWindowFallback
import com.example.tsuki.ui.stats.shareBitmapPng
import kotlinx.coroutines.launch

@Composable
fun WrappedShareDialog(
    report: WrappedPeriodReport,
    slideType: WrappedSlideType,
    dominantColor: Color,
    accentColor: Color,
    periodLabel: String,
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
            color = Color(0xFF191922),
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
                    WrappedShareCardPreview(
                        report = report,
                        slideType = slideType,
                        dominantColor = dominantColor,
                        accentColor = accentColor,
                        periodLabel = periodLabel,
                        format = format
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, enabled = !isSharing) {
                        Text(stringResource(R.string.common_close), color = Color(0xFFD6D6DE))
                    }
                    FilledTonalButton(
                        enabled = !isSharing,
                        onClick = {
                            isSharing = true
                            scope.launch {
                                val captured = runCatching {
                                    graphicsLayer.toImageBitmap().asAndroidBitmap()
                                }.getOrNull() ?: captureWindowFallback(dialogWindow, cardBounds)
                                val fileName = "tsuki_wrapped_${report.granularity.name.lowercase()}_${slideType.name.lowercase()}_${format.slug}.png"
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

@Composable
private fun WrappedShareCardPreview(
    report: WrappedPeriodReport,
    slideType: WrappedSlideType,
    dominantColor: Color,
    accentColor: Color,
    periodLabel: String,
    format: ShareCardFormat
) {
    val ratio = if (format == ShareCardFormat.STORY_9_16) 9f / 16f else 1f
    val kicker = when (report.granularity) {
        WrappedGranularity.MONTHLY -> stringResource(R.string.wrap_intro_monthly)
        else -> stringResource(R.string.wrap_intro_weekly)
    }
    val primaryText = Color(0xFFF5F5F7)
    val secondaryText = Color(0xFFC4C4CC)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF0E0E13))
            .background(
                Brush.verticalGradient(
                    listOf(
                        dominantColor.copy(alpha = 0.45f),
                        accentColor.copy(alpha = 0.22f),
                        Color(0xFF0E0E13)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (format == ShareCardFormat.STORY_9_16) 22.dp else 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = kicker,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        ),
                        color = accentColor
                    )
                    Text(
                        text = if (report.isInProgress) {
                            "$periodLabel · ${stringResource(R.string.stats_in_progress)}"
                        } else periodLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "月 TSuki",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = primaryText
                )
            }

            when (slideType) {
                WrappedSlideType.TOP_SONG -> {
                    val song = report.topSongs.firstOrNull()
                    if (song != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ShareArtwork(
                                url = song.artworkUrl,
                                sizeDp = if (format == ShareCardFormat.STORY_9_16) 136 else 96,
                                circular = false
                            )
                            Text(
                                text = stringResource(R.string.wrap_top_song_kicker),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = primaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${song.subtitle} · ${formatStatsTime(song.timeListenedMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                WrappedSlideType.TOP_ARTIST -> {
                    val artist = report.topArtists.firstOrNull()
                    if (artist != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ShareArtwork(
                                url = artist.artworkUrl,
                                sizeDp = if (format == ShareCardFormat.STORY_9_16) 136 else 96,
                                circular = true
                            )
                            Text(
                                text = stringResource(R.string.wrap_top_artist_kicker),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = artist.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = primaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatStatsTime(artist.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, artist.plays)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText
                            )
                        }
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = formatStatsTime(report.totalTimeMs),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                            color = primaryText,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(
                                R.string.stats_card_summary,
                                report.plays,
                                report.uniqueSongs,
                                report.uniqueArtists
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryText
                        )
                        report.personality?.let { p ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accentColor.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = stringResource(archetypeTitleRes(p.archetype)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = primaryText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val songCount = if (format == ShareCardFormat.STORY_9_16) 4 else 2
                        report.topSongs.take(songCount).forEachIndexed { idx, song ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                    color = accentColor
                                )
                                Text(
                                    text = "${song.title} · ${song.subtitle}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(primaryText.copy(alpha = 0.16f))
                )
                Text(
                    text = stringResource(R.string.stats_share_made_with),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryText.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
private fun ShareArtwork(url: String?, sizeDp: Int, circular: Boolean) {
    val shape = if (circular) CircleShape else RoundedCornerShape(18.dp)
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = com.example.tsuki.ui.components.rememberListImageModel(url),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .background(Color(0xFF23232F))
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .background(Color(0xFF23232F)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color(0xFFA0A0AE),
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
