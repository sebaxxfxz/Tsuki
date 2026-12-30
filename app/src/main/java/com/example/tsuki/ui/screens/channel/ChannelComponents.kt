package com.example.tsuki.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.components.rememberListImageModel
import com.example.tsuki.ui.components.search.HighlightedText
import com.example.tsuki.ui.theme.tabularNums
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun MediaTrack.statsText(): String =
    listOfNotNull(viewCountText, publishedTimeText).filter { it.isNotBlank() }.joinToString(" • ")

@Composable
private fun ChannelMediaBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.75f),
    contentColor: Color = Color.White
) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.padding(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChannelVideoBadge(video: MediaTrack, modifier: Modifier) {
    val duration = video.durationText
    if (video.isLive) {
        ChannelMediaBadge(
            text = stringResource(R.string.chan_live_badge),
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            modifier = modifier
        )
    } else if (!duration.isNullOrBlank()) {
        ChannelMediaBadge(text = duration, modifier = modifier)
    }
}

@Composable
internal fun ChannelShortCard(
    short: MediaTrack,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrim = MaterialTheme.colorScheme.scrim
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.aspectRatio(9f / 16f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = rememberListImageModel(short.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to scrim.copy(alpha = 0.85f)))
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = short.title,
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                short.viewCountText?.takeIf { it.isNotBlank() }?.let { views ->
                    Text(
                        text = views,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChannelFeaturedVideo(video: MediaTrack, onClick: () -> Unit) {
    val stats = video.statsText()
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = rememberHiResImageModel(video.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            ChannelVideoBadge(video, Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp)
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (stats.isNotEmpty()) {
                Text(
                    text = stats,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ChannelVideoRow(
    video: MediaTrack,
    onClick: () -> Unit,
    highlightQuery: String = ""
) {
    val stats = video.statsText()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(144.dp)
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = rememberListImageModel(video.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            ChannelVideoBadge(video, Modifier.align(Alignment.BottomEnd))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HighlightedText(
                text = video.title,
                query = highlightQuery,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (highlightQuery.isNotBlank() && video.artist.isNotBlank()) {
                HighlightedText(
                    text = video.artist,
                    query = highlightQuery,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (stats.isNotEmpty()) {
                Text(
                    text = stats,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ChannelPlaylistCover(thumbnailUrl: String?, modifier: Modifier, badge: String? = null) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Icon(
            Icons.AutoMirrored.Rounded.PlaylistPlay,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.Center).size(28.dp)
        )
        AsyncImage(
            model = rememberListImageModel(thumbnailUrl),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (badge != null) {
            ChannelMediaBadge(
                text = badge,
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}

@Composable
internal fun ChannelPlaylistCard(
    playlist: TSukiInnerTubeClient.ChannelPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
    ) {
        ChannelPlaylistCover(
            thumbnailUrl = playlist.thumbnailUrl,
            badge = playlist.videoCountText?.takeIf { it.any(Char::isDigit) },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.large)
        )
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChannelPlaylistSheet(
    playlist: TSukiInnerTubeClient.ChannelPlaylist,
    innerTube: TSukiInnerTubeClient,
    isSaved: Boolean,
    isSaving: Boolean,
    onToggleSave: (List<MediaTrack>) -> Unit,
    onPlayTrack: (MediaTrack, List<MediaTrack>, String) -> Unit,
    onDismiss: () -> Unit,
    onTracksLoaded: (List<MediaTrack>) -> Unit = {}
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    var tracks by remember(playlist.id) { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var isLoading by remember(playlist.id) { mutableStateOf(true) }

    LaunchedEffect(playlist.id) {
        withContext(Dispatchers.IO) {
            try {
                tracks = innerTube.fetchYouTubePlaylistVideos(playlist.id)
                    .ifEmpty { innerTube.fetchPlaylistTracks(playlistId = playlist.id, cookie = "") }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
        isLoading = false
        onTracksLoaded(tracks)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                ChannelPlaylistCover(
                    thumbnailUrl = playlist.thumbnailUrl
                        ?: tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                    modifier = Modifier
                        .width(112.dp)
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.medium)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        playlist.title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    playlist.videoCountText?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalIconToggleButton(
                    checked = isSaved,
                    onCheckedChange = { onToggleSave(tracks) },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    enabled = !isLoading && tracks.isNotEmpty() && !isSaving
                ) {
                    if (isSaving) {
                        LoadingIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(if (isSaved) R.string.pld_saved_playlist else R.string.pld_save_playlist)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (isLoading) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            } else if (tracks.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.chan_fail), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    itemsIndexed(
                        tracks,
                        key = { idx, track -> "${track.id}_$idx" },
                        contentType = { _, _ -> "video" }
                    ) { _, video ->
                        ChannelVideoRow(video = video, onClick = {
                            onPlayTrack(video, tracks, playlist.title)
                            onDismiss()
                        })
                    }
                }
            }
        }
    }
}
