package com.example.tsuki.ui.components.artist

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.rememberHiResImageModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistHero(
    artist: ArtistPage,
    isOnline: Boolean,
    scrollOffsetPx: () -> Int,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRadio: () -> Unit,
    onOpenChannel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.screenWidthDp < configuration.screenHeightDp
    val entrance = remember(artist.browseId) { Animatable(0f) }
    LaunchedEffect(artist.browseId) {
        entrance.animateTo(1f, M3MotionTokens.expressiveDefault())
    }

    val statsLine = remember(artist.monthlyListenersText, artist.subscriberText) {
        listOfNotNull(
            artist.monthlyListenersText?.takeIf { it.isNotBlank() },
            artist.subscriberText?.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
    }
    val hasSongs = artist.topSongs.isNotEmpty()
    val canPlayMusic = hasSongs && isOnline
    val hasChannel = !artist.channelId.isNullOrBlank()

    if (isPortrait) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = entrance.value }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .clipToBounds()
            ) {
                AsyncImage(
                    model = rememberHiResImageModel(artist.avatarUrl),
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = scrollOffsetPx().coerceAtLeast(0).toFloat()
                            val clampedShift = (offset * 0.35f).coerceAtMost(size.height * 0.28f)
                            translationY = clampedShift
                            val scale = 1f + (clampedShift / size.height.coerceAtLeast(1f)) * 0.14f
                            scaleX = scale
                            scaleY = scale
                        }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f),
                                    0.32f to Color.Transparent,
                                    0.62f to MaterialTheme.colorScheme.background.copy(alpha = 0.35f),
                                    1.0f to MaterialTheme.colorScheme.background
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (statsLine.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = statsLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            ArtistActionRow(
                canPlayMusic = canPlayMusic,
                hasChannel = hasChannel,
                centered = true,
                onPlay = onPlay,
                onShuffle = onShuffle,
                onRadio = onRadio,
                onOpenChannel = onOpenChannel,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .graphicsLayer { alpha = entrance.value },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
                modifier = Modifier.size(256.dp)
            ) {
                AsyncImage(
                    model = rememberHiResImageModel(artist.avatarUrl),
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(24.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (statsLine.isNotEmpty()) {
                    Text(
                        text = statsLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                ArtistActionRow(
                    canPlayMusic = canPlayMusic,
                    hasChannel = hasChannel,
                    centered = false,
                    onPlay = onPlay,
                    onShuffle = onShuffle,
                    onRadio = onRadio,
                    onOpenChannel = onOpenChannel,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistActionRow(
    canPlayMusic: Boolean,
    hasChannel: Boolean,
    centered: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRadio: () -> Unit,
    onOpenChannel: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = if (centered) {
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        } else {
            Arrangement.spacedBy(8.dp)
        },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = onPlay,
            enabled = canPlayMusic,
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.common_play), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = onShuffle,
            enabled = canPlayMusic,
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Rounded.Shuffle, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.artist_action_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = onRadio,
            enabled = canPlayMusic,
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Rounded.Radio, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.artist_action_radio), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hasChannel) {
            OutlinedButton(
                onClick = onOpenChannel,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.artist_action_open_channel), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
