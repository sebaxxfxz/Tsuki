package com.example.tsuki.ui.components

import androidx.compose.ui.graphics.Color
import com.example.tsuki.ui.player.rememberReducedMotion
import com.example.tsuki.ui.theme.tabularNums
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.components.search.HighlightedText

@Composable
fun TrackListItem(
    track: MediaTrack,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    highlightQuery: String = ""
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val nowPlaying = LocalNowPlaying.current
    val isCurrent = nowPlaying.matches(track)
    val flightSource = rememberFlightSource(track, com.example.tsuki.ui.theme.LocalThumbCornerDp.current.toFloat())
    val playWithFlight = {
        flightSource.launch()
        onClick()
    }
    val isDownloaded = remember(track.id) {
        com.example.tsuki.di.koinGet<com.example.tsuki.playback.DownloadEngine>().isDownloaded(track.videoId ?: track.id)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .m3PressBounce(targetScale = 0.98f, onClick = playWithFlight)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val thumbCorner = com.example.tsuki.ui.theme.LocalThumbCornerDp.current
        Surface(
            shape = RoundedCornerShape(thumbCorner.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.size(56.dp).then(flightSource.modifier)
        ) {
            AsyncImage(
                model = rememberListImageModel(track.artworkUrl),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (isCurrent) NowPlayingVeil(nowPlaying.isPlaying)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = stringResource(R.string.common_downloaded),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                HighlightedText(
                    text = track.title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HighlightedText(
                text = track.artist,
                query = highlightQuery,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!track.viewCountText.isNullOrBlank() || track.durationText != null) {
                Text(
                    text = listOfNotNull(track.viewCountText, track.durationText).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.common_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun TrackCard(
    track: MediaTrack,
    onClick: () -> Unit,
    onPlayRadio: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showMenu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val nowPlaying = LocalNowPlaying.current
    val isCurrent = nowPlaying.matches(track)
    val flightSource = rememberFlightSource(track, com.example.tsuki.ui.theme.LocalThumbCornerDp.current.toFloat())
    val playWithFlight = {
        flightSource.launch()
        onClick()
    }
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .width(140.dp)
                .m3PressBounce(targetScale = 0.95f, onClick = playWithFlight)
                .padding(8.dp)
        ) {
            val thumbCorner = com.example.tsuki.ui.theme.LocalThumbCornerDp.current
            Box {
                AsyncImage(
                    model = rememberListImageModel(track.artworkUrl),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(thumbCorner.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(flightSource.modifier),
                    contentScale = ContentScale.Crop
                )
                if (isCurrent) {
                    NowPlayingVeil(nowPlaying.isPlaying, Modifier.matchParentSize().clip(RoundedCornerShape(thumbCorner.dp)))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showMenu && onPlayRadio != null) {
            TsukiActionSheet(
                title = track.title,
                subtitle = track.artist,
                actions = listOf(
                    TsukiSheetAction(
                        label = stringResource(R.string.pld_start_radio),
                        icon = Icons.Rounded.Radio,
                        onClick = onPlayRadio
                    )
                ),
                onDismiss = { showMenu = false }
            )
        }
    }
}

@Composable
internal fun NowPlayingVeil(isPlaying: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier.background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        EqualizerBars(
            animate = isPlaying && !rememberReducedMotion(),
            color = Color.White,
            label = stringResource(R.string.pld_now_playing)
        )
    }
}
