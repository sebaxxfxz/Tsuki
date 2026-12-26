/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Modificado por TSuki (2026-12-02): portado desde app/src/main/kotlin/moe/rukamori/archivetune/ui/screens/HomeScreenComponents.kt
 */

package com.example.tsuki.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPicksHeroSection(
    tracks: List<MediaTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlay: (MediaTrack) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val distinctTracks = remember(tracks) { tracks.distinctBy { it.id } }
    if (distinctTracks.isEmpty()) return

    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val heroHeight = when {
        screenWidth >= 840.dp -> 340.dp
        screenWidth >= 600.dp -> 320.dp
        else -> 288.dp
    }
    val heroMaxWidth = (screenWidth - 48.dp)
        .coerceAtLeast(232.dp)
        .coerceAtMost(440.dp)

    HorizontalCenteredHeroCarousel(
        state = rememberCarouselState { distinctTracks.size },
        preferredItemWidth = heroMaxWidth,
        itemSpacing = 10.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
    ) { index ->
        val track = distinctTracks[index]
        val isActive = track.id == currentTrackId || (!track.videoId.isNullOrBlank() && track.videoId == currentTrackId)
        QuickPickHeroCard(
            track = track,
            isActive = isActive,
            isPlaying = isPlaying,
            onClick = {
                if (isActive) onTogglePlayPause() else onPlay(track)
            },
            onPlayButtonClick = {
                if (isActive) onTogglePlayPause() else onPlay(track)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.QuickPickHeroCard(
    track: MediaTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayButtonClick: () -> Unit
) {
    val isActivelyPlaying = isActive && isPlaying
    val playButtonColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primary,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "quickPickPlayColor"
    )
    val playCorner by animateDpAsState(
        targetValue = if (isActivelyPlaying) 16.dp else 28.dp,
        animationSpec = M3MotionTokens.spatialDefault(),
        label = "quickPickPlayCorner"
    )
    val playIconColor = if (isActive) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimary
    val playLabel = stringResource(if (isActivelyPlaying) R.string.common_pause else R.string.common_play)
    val flightSource = rememberFlightSource(track, 28f)
    val launchFlight = { if (!isActive) flightSource.launch() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(MaterialTheme.shapes.extraLarge)
            .then(flightSource.modifier)
            .focusable()
            .clickable {
                launchFlight()
                onClick()
            }
    ) {
        AsyncImage(
            model = rememberHiResImageModel(track.artworkUrl, maxPx = HERO_ARTWORK_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, -0.5f),
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.52f to Color.Black.copy(alpha = 0.12f),
                            1f to Color.Black.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, bottom = 16.dp)
                .graphicsLayer {
                    val drawInfo = carouselItemDrawInfo
                    val visibleFraction = if (drawInfo.maxSize > 0f) drawInfo.size / drawInfo.maxSize else 1f
                    alpha = ((visibleFraction - 0.6f) / 0.4f).coerceIn(0f, 1f)
                }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 4.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(playCorner))
                    .background(playButtonColor)
                    .clickable(
                        onClickLabel = playLabel,
                        role = Role.Button,
                        onClick = {
                            launchFlight()
                            onPlayButtonClick()
                        }
                    )
            ) {
                Icon(
                    imageVector = if (isActivelyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = playLabel,
                    tint = playIconColor,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
