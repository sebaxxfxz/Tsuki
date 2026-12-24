package com.example.tsuki.ui.components.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchResult
import com.example.tsuki.ui.components.SquirclePlayButton
import com.example.tsuki.ui.components.formatDuration
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.components.rememberHeroPalette
import com.example.tsuki.ui.components.rememberListImageModel
import com.example.tsuki.ui.components.tsukiSharedArtwork
import com.example.tsuki.ui.components.EqualizerBars
import com.example.tsuki.ui.theme.tabularNums

@Composable
internal fun SearchTopResultCard(
    result: MusicSearchResult,
    highlightQuery: String,
    onSongClick: (MediaTrack) -> Unit,
    onSongMoreClick: (MediaTrack) -> Unit,
    onAlbumClick: (MusicAlbumItem) -> Unit,
    onArtistClick: (MusicArtistItem) -> Unit,
    onPlaylistClick: (MusicPlaylistItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val artworkUrl: String?
    val eyebrow: Int
    val title: String
    val subtitle: String
    val sharedKey: String?
    val onClick: () -> Unit
    when (result) {
        is MusicSearchResult.Song -> {
            artworkUrl = result.track.artworkUrl
            eyebrow = R.string.search_section_songs
            title = result.track.title
            subtitle = result.track.artist
            sharedKey = null
            onClick = { onSongClick(result.track) }
        }
        is MusicSearchResult.Artist -> {
            artworkUrl = result.item.thumbnails.lastOrNull()
            eyebrow = R.string.search_section_artists
            title = result.item.name
            subtitle = result.item.subscribers.orEmpty()
            sharedKey = result.item.browseId
            onClick = { onArtistClick(result.item) }
        }
        is MusicSearchResult.Album -> {
            artworkUrl = result.item.thumbnails.lastOrNull()
            eyebrow = R.string.search_section_albums
            title = result.item.title
            subtitle = listOfNotNull(result.item.artist.takeIf { it.isNotBlank() }, result.item.year).joinToString(" • ")
            sharedKey = result.item.browseId
            onClick = { onAlbumClick(result.item) }
        }
        is MusicSearchResult.Playlist -> {
            artworkUrl = result.item.thumbnails.lastOrNull()
            eyebrow = R.string.search_section_playlists
            title = result.item.title
            subtitle = result.item.author.orEmpty()
            sharedKey = result.item.playlistId
            onClick = { onPlaylistClick(result.item) }
        }
    }
    val palette = rememberHeroPalette(artworkUrl)
    val dominant by palette.dominant
    val artworkShape = if (result is MusicSearchResult.Artist) CircleShape else RoundedCornerShape(12.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = lerp(MaterialTheme.colorScheme.surfaceContainerLow, dominant, 0.16f),
        border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = rememberListImageModel(artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .tsukiSharedArtwork(sharedKey)
                    .clip(artworkShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(eyebrow).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    maxLines = 1
                )
                HighlightedText(
                    text = title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (result is MusicSearchResult.Song) {
                SquirclePlayButton(
                    size = 44.dp,
                    corner = 14.dp,
                    iconSize = 22.dp,
                    enabled = true,
                    onClick = onClick,
                    color = palette.accent,
                    contentColor = palette.onAccent
                )
                IconButton(onClick = { onSongMoreClick(result.track) }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.common_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.accent
                )
            }
        }
    }
}

@Composable
internal fun SearchSongRow(
    track: MediaTrack,
    highlightQuery: String,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = rememberListImageModel(track.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    EqualizerBars(animate = isPlaying, color = Color.White, label = track.title)
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            HighlightedText(
                text = track.title,
                query = highlightQuery,
                style = MaterialTheme.typography.bodyLarge,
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
        if (track.durationMs > 0L) {
            Text(
                text = formatDuration((track.durationMs / 1000).toInt()),
                style = MaterialTheme.typography.labelMedium.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.common_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
