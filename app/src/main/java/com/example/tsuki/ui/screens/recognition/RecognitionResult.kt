package com.example.tsuki.ui.screens.recognition

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.shazam.RecognitionOutcome
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.RecognizeMusicIcon
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.theme.PlayerColors
import com.example.tsuki.ui.theme.buildArtworkColorScheme

@Composable
internal fun RecognitionResultContent(
    outcome: RecognitionOutcome,
    artworkColors: PlayerColors?,
    liked: Boolean,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    onLike: () -> Unit,
    onPlaylist: () -> Unit,
    onShare: () -> Unit,
    onOpenShazam: (() -> Unit)?,
    onSearchAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    val baseScheme = MaterialTheme.colorScheme
    val dark = baseScheme.background.luminance() < 0.5f
    val artworkScheme = remember(artworkColors, dark) {
        artworkColors?.let { buildArtworkColorScheme(it.dominant, it.accent, dark) }
    }
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, M3MotionTokens.expressiveDefault()) }

    MaterialTheme(colorScheme = artworkScheme ?: baseScheme) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .graphicsLayer {
                    alpha = enter.value.coerceIn(0f, 1f)
                    scaleX = 0.92f + enter.value * 0.08f
                    scaleY = 0.92f + enter.value * 0.08f
                }
        ) {
            ResultCard(outcome = outcome, liked = liked, onPlay = onPlay, onLike = onLike)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ResultAction(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.common_queue), onQueue)
                ResultAction(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.pld_playlist_word), onPlaylist)
                ResultAction(Icons.Rounded.Share, stringResource(R.string.common_share), onShare)
                if (onOpenShazam != null) {
                    ResultAction(Icons.AutoMirrored.Rounded.OpenInNew, "Shazam", onOpenShazam)
                }
            }
            OutlinedButton(
                onClick = onSearchAnother,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(RecognizeMusicIcon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.rec_search_another))
            }
        }
    }
}

@Composable
private fun animatedColor(target: Color): Color {
    val color by animateColorAsState(target, M3MotionTokens.effectsSlow(), label = "artworkColor")
    return color
}

@Composable
private fun ResultCard(
    outcome: RecognitionOutcome,
    liked: Boolean,
    onPlay: () -> Unit,
    onLike: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = animatedColor(scheme.primaryContainer),
        contentColor = animatedColor(scheme.onPrimaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(scheme.surfaceContainerHighest)
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(72.dp)
                )
                AsyncImage(
                    model = rememberHiResImageModel(outcome.coverArtUrl),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 20.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(stringResource(R.string.rec_got_it), style = MaterialTheme.typography.labelLarge)
                Text(
                    outcome.title.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    outcome.artist.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!outcome.album.isNullOrBlank()) {
                    Text(
                        outcome.album,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val height = ButtonDefaults.MediumContainerHeight
                Button(
                    onClick = onPlay,
                    shapes = ButtonDefaults.shapesFor(height),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = animatedColor(scheme.primary),
                        contentColor = animatedColor(scheme.onPrimary)
                    ),
                    contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
                    modifier = Modifier.weight(1f).heightIn(min = height)
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
                    )
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                    Text(stringResource(R.string.common_play), style = ButtonDefaults.textStyleFor(height))
                }
                FilledIconToggleButton(
                    checked = liked,
                    onCheckedChange = { onLike() },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = scheme.surface,
                        contentColor = scheme.onSurface,
                        checkedContainerColor = scheme.tertiary,
                        checkedContentColor = scheme.onTertiary
                    ),
                    modifier = Modifier.size(height)
                ) {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(R.string.pld_liked)
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.ResultAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f)
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Icon(icon, contentDescription = label)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
