package com.example.tsuki.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SegmentedListItem
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.components.rememberHiResImageModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerTrackMenuV9(
    track: MediaTrack,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float?,
    onDismiss: () -> Unit,
    onPlayRadio: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDownload: () -> Unit,
    onOpenSound: () -> Unit,
    onShowStats: () -> Unit,
    onShowAod: () -> Unit,
    onShowTagSheet: () -> Unit,
    onHideAiArtist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var dnaExpanded by remember { mutableStateOf(false) }

    var dnaRecord by remember(track.id) { mutableStateOf<SongDnaRecord?>(SongDnaCache.get(track.id)) }
    var isDnaLoading by remember(track.id) { mutableStateOf(dnaRecord == null) }

    LaunchedEffect(track.id) {
        if (dnaRecord == null) {
            if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
                isDnaLoading = false
                return@LaunchedEffect
            }
            isDnaLoading = true
            dnaRecord = resolveSongDna(track)
            isDnaLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AsyncImage(
                    model = rememberHiResImageModel(track.artworkUrl, compact = true),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(MaterialTheme.shapes.medium)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (track.album.isNotBlank()) "${track.artist} • ${track.album}" else track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier.fillMaxWidth()
            ) {
                TrackMenuAction(
                    label = stringResource(R.string.artist_action_radio),
                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    onClick = onPlayRadio
                ) {
                    Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(24.dp))
                }
                TrackMenuAction(
                    label = stringResource(R.string.pld_playlist_word),
                    shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                    onClick = onAddToPlaylist
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(24.dp))
                }
                TrackMenuAction(
                    label = stringResource(if (isDownloaded) R.string.common_downloaded else R.string.common_download),
                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    enabled = !isDownloading,
                    onClick = onDownload
                ) {
                    val downloadingLabel = stringResource(R.string.pld_downloading_track)
                    val progressModifier = Modifier
                        .size(24.dp)
                        .semantics { contentDescription = downloadingLabel }
                    when {
                        isDownloading && downloadProgress != null -> CircularWavyProgressIndicator(
                            progress = { downloadProgress },
                            modifier = progressModifier
                        )
                        isDownloading -> CircularWavyProgressIndicator(modifier = progressModifier)
                        else -> Icon(
                            imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            val rowCount = if (dnaExpanded) 9 else 8
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                TrackMenuRow(
                    index = 0,
                    count = rowCount,
                    icon = Icons.Rounded.Share,
                    title = stringResource(R.string.common_share),
                    onClick = onShare
                )
                TrackMenuRow(
                    index = 1,
                    count = rowCount,
                    icon = Icons.Rounded.ContentCopy,
                    title = stringResource(R.string.player_link_only),
                    onClick = onCopyLink
                )
                TrackMenuRow(
                    index = 2,
                    count = rowCount,
                    icon = Icons.AutoMirrored.Rounded.Label,
                    title = stringResource(R.string.tag_title),
                    onClick = onShowTagSheet
                )
                TrackMenuRow(
                    index = 3,
                    count = rowCount,
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.player_sound),
                    onClick = onOpenSound
                )
                TrackMenuRow(
                    index = 4,
                    count = rowCount,
                    icon = Icons.Rounded.Analytics,
                    title = stringResource(R.string.nerd_stats_title),
                    onClick = onShowStats
                )
                TrackMenuRow(
                    index = 5,
                    count = rowCount,
                    icon = Icons.Rounded.DarkMode,
                    title = stringResource(R.string.player_aod),
                    onClick = onShowAod
                )
                TrackMenuRow(
                    index = 6,
                    count = rowCount,
                    icon = Icons.Rounded.VisibilityOff,
                    title = stringResource(R.string.ai_filter_hide_artist),
                    onClick = onHideAiArtist
                )
                TrackMenuRow(
                    index = 7,
                    count = rowCount,
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.tsuki_song_dna_title),
                    subtitle = stringResource(R.string.tsuki_song_dna_sub),
                    onClick = { dnaExpanded = !dnaExpanded },
                    trailing = { M3ExpandChevron(dnaExpanded) }
                )
                M3SheetExpandable(visible = dnaExpanded) {
                    Surface(
                        shape = ListItemDefaults.segmentedShapes(index = 8, count = 9).shape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (isDnaLoading) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LoadingIndicator()
                                }
                            } else {
                                val record = dnaRecord
                                if (record != null) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (record.album != null) {
                                            DnaInfoBadge(text = record.album)
                                        }
                                        if (record.releaseDate != null) {
                                            DnaInfoBadge(text = record.releaseDate)
                                        }
                                        if (record.recordLabel != null) {
                                            DnaInfoBadge(text = record.recordLabel)
                                        }
                                    }

                                    if (!record.storySummary.isNullOrBlank()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.tsuki_song_dna_story),
                                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = record.storySummary,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    if (record.credits.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = stringResource(R.string.tsuki_song_dna_credits),
                                                style = MaterialTheme.typography.labelLargeEmphasized,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            record.credits.forEach { credit ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = credit.role,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = credit.names.joinToString(", "),
                                                        style = MaterialTheme.typography.bodySmallEmphasized,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (!record.artistBio.isNullOrBlank()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.tsuki_song_dna_about_artist),
                                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                            Text(
                                                text = record.artistBio,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = stringResource(R.string.tsuki_song_dna_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.TrackMenuAction(
    label: String,
    shapes: ToggleButtonShapes,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: @Composable () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(shape = shapes.shape, pressedShape = shapes.pressedShape),
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 72.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            icon()
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrackMenuRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = { Icon(icon, contentDescription = null) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = trailing,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(title)
    }
}

@Composable
private fun DnaInfoBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
