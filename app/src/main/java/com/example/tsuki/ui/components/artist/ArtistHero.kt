package com.example.tsuki.ui.components.artist

import androidx.compose.ui.graphics.vector.ImageVector
import com.example.tsuki.ui.components.HeroTopScrim
import com.example.tsuki.ui.components.computeParallaxHeaderProgress
import com.example.tsuki.ui.components.computeParallaxHeaderSpec
import com.example.tsuki.ui.components.tsukiSharedArtwork
import com.example.tsuki.ui.player.rememberReducedMotion
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import com.example.tsuki.ui.components.EditorialHeroFooter
import com.example.tsuki.ui.components.SquirclePlayButton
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
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.rememberHiResImageModel
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import com.example.tsuki.ui.components.HeroPalette
import com.example.tsuki.ui.player.CanvasArtworkPlayer
import com.example.tsuki.ui.player.canvas.ArtistEditorialMedia
import com.example.tsuki.ui.theme.tabularNums

val ArtistHeroHeight = 420.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistHero(
    artist: ArtistPage,
    editorial: ArtistEditorialMedia?,
    showMotionVideo: Boolean,
    palette: HeroPalette,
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
    val reducedMotion = rememberReducedMotion()
    val entrance = remember(artist.browseId) { Animatable(0f) }
    LaunchedEffect(artist.browseId) {
        entrance.animateTo(1f, M3MotionTokens.expressiveDefault())
    }

    val statsLine = remember(artist.monthlyListenersText, artist.subscriberText) {
        listOfNotNull(
            artist.subscriberText?.takeIf { it.isNotBlank() },
            artist.monthlyListenersText?.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
    }
    val canPlayMusic = artist.topSongs.isNotEmpty() && isOnline
    val hasChannel = !artist.channelId.isNullOrBlank()

    val pills: @Composable (Modifier) -> Unit = { rowModifier ->
        FlowRow(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ArtistPill(Icons.Rounded.Shuffle, stringResource(R.string.artist_action_shuffle), canPlayMusic, onShuffle)
            ArtistPill(Icons.Rounded.Radio, stringResource(R.string.artist_action_radio), canPlayMusic, onRadio)
            if (hasChannel) {
                FilledTonalIconButton(onClick = onOpenChannel, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.artist_action_open_channel),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (isPortrait) {
        val heroHeightPx = with(LocalDensity.current) { ArtistHeroHeight.toPx() }
        val isHeroVisible by remember(heroHeightPx, scrollOffsetPx) {
            derivedStateOf { scrollOffsetPx() < heroHeightPx * 0.9f }
        }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = entrance.value }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ArtistHeroHeight)
                    .clipToBounds()
            ) {
                val parallax = Modifier.graphicsLayer {
                    val progress = computeParallaxHeaderProgress(0, scrollOffsetPx(), size.height)
                    val spec = computeParallaxHeaderSpec(progress, size.height)
                    alpha = spec.imageAlpha
                    if (!reducedMotion) {
                        translationY = spec.imageTranslationY
                        scaleX = spec.imageScale
                        scaleY = spec.imageScale
                    }
                }
                AsyncImage(
                    model = rememberHiResImageModel(editorial?.heroImageUrl ?: artist.avatarUrl),
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .tsukiSharedArtwork(artist.browseId)
                        .then(parallax)
                )
                if (showMotionVideo && !reducedMotion &&
                    (editorial?.motionVideoUrl != null || editorial?.motionFallbackUrl != null)
                ) {
                    CanvasArtworkPlayer(
                        primaryUrl = editorial.motionVideoUrl,
                        fallbackUrl = editorial.motionFallbackUrl,
                        isPlaying = isHeroVisible,
                        modifier = Modifier.fillMaxSize().then(parallax)
                    )
                }
                HeroTopScrim()
                EditorialHeroFooter(
                    eyebrow = stringResource(R.string.eyebrow_artist),
                    title = artist.name,
                    meta = statsLine,
                    palette = palette,
                    playEnabled = canPlayMusic,
                    onPlay = onPlay,
                    logoUrl = editorial?.logoUrl,
                    playColor = palette.accent,
                    playContentColor = palette.onAccent
                )
            }
            pills(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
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
                modifier = Modifier.tsukiSharedArtwork(artist.browseId).size(256.dp)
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
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (statsLine.isNotEmpty()) {
                    Text(
                        text = statsLine,
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = palette.meta,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SquirclePlayButton(
                    size = 56.dp,
                    corner = 18.dp,
                    iconSize = 28.dp,
                    enabled = canPlayMusic,
                    onClick = onPlay,
                    color = palette.accent,
                    contentColor = palette.onAccent
                )
                pills(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ArtistPill(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, shape = CircleShape, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
