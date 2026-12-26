package com.example.tsuki.ui.components

import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.player.rememberReducedMotion

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedTrackList(
    tracks: List<MediaTrack>,
    onPlay: (MediaTrack) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val nowPlaying = LocalNowPlaying.current
    val reducedMotion = rememberReducedMotion()
    Column(
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = modifier.fillMaxWidth()
    ) {
        tracks.forEachIndexed { index, track ->
            val isActive = nowPlaying.matches(track)
            val flightSource = rememberFlightSource(track, 12f)
            SegmentedListItem(
                onClick = {
                    if (isActive) onTogglePlayPause() else {
                        flightSource.launch()
                        onPlay(track)
                    }
                },
                shapes = ListItemDefaults.segmentedShapes(index = index, count = tracks.size),
                colors = if (isActive) {
                    ListItemDefaults.segmentedColors(
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        supportingContentColor = scheme.onSecondaryContainer
                    )
                } else {
                    ListItemDefaults.segmentedColors(containerColor = scheme.surfaceContainer)
                },
                leadingContent = {
                    AsyncImage(
                        model = rememberListImageModel(track.artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).then(flightSource.modifier)
                    )
                },
                supportingContent = { Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = if (isActive) {
                    { M3EqualizerLiveWave(isPlaying = nowPlaying.isPlaying && !reducedMotion, color = scheme.onSecondaryContainer) }
                } else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun PagedTrackShelf(
    tracks: List<MediaTrack>,
    onPlay: (MediaTrack) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pages = remember(tracks) { tracks.chunked(3) }
    val rowState = rememberLazyListState()
    LazyRow(
        state = rowState,
        flingBehavior = rememberSnapFlingBehavior(rowState, SnapPosition.Start),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        items(pages, key = { page -> page.first().let { it.videoId ?: it.id } }) { page ->
            SegmentedTrackList(
                tracks = page,
                onPlay = onPlay,
                onTogglePlayPause = onTogglePlayPause,
                modifier = Modifier.fillParentMaxWidth(if (pages.size > 1) 0.9f else 1f)
            )
        }
    }
}
