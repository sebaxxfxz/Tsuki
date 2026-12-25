package com.example.tsuki.ui.player

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.rememberHiResImageModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerTrackMenuV9(
    track: MediaTrack,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onPlayRadio: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDownload: () -> Unit,
    onOpenSound: () -> Unit,
    onShowAod: () -> Unit,
    onShowTagSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reducedMotion = rememberReducedMotion()
    var hasAppeared by remember { mutableStateOf(reducedMotion) }
    var dnaExpanded by remember { mutableStateOf(false) }

    var dnaRecord by remember(track.id) { mutableStateOf<SongDnaRecord?>(SongDnaCache.get(track.id)) }
    var isDnaLoading by remember(track.id) { mutableStateOf(dnaRecord == null) }

    LaunchedEffect(Unit) {
        hasAppeared = true
    }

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

    val entrance by animateFloatAsState(
        targetValue = if (hasAppeared) 1f else 0f,
        animationSpec = M3MotionTokens.effectsSlow(),
        label = "menuEntrance"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .graphicsLayer {
                    alpha = entrance
                    translationY = (1f - entrance) * 24.dp.toPx()
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AsyncImage(
                    model = rememberHiResImageModel(track.artworkUrl, compact = true),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MaterialTheme.shapes.small)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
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

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                M3QuickTileButton(
                    icon = Icons.Rounded.Radio,
                    label = stringResource(R.string.artist_action_radio),
                    onClick = onPlayRadio,
                    modifier = Modifier.weight(1f)
                )
                M3QuickTileButton(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = stringResource(R.string.pld_playlist_word),
                    onClick = onAddToPlaylist,
                    modifier = Modifier.weight(1f)
                )
                M3QuickTileButton(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.common_share),
                    onClick = onShare,
                    modifier = Modifier.weight(1f)
                )
                M3QuickTileButton(
                    icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    label = if (isDownloaded) stringResource(R.string.common_downloaded) else stringResource(R.string.common_download),
                    active = isDownloaded,
                    onClick = onDownload,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            M3SegmentedCardItem(
                index = 0,
                count = 1,
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.tsuki_song_dna_title),
                subtitle = stringResource(R.string.tsuki_song_dna_sub),
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = { dnaExpanded = !dnaExpanded },
                trailing = { M3ExpandChevron(dnaExpanded) },
                contentBelow = {
                    M3SheetExpandable(visible = dnaExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            if (isDnaLoading) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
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
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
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
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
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
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Medium,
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
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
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
            )

            M3SheetSectionHeader(stringResource(R.string.menu_section_actions))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                M3SegmentedCardItem(
                    index = 0,
                    count = 2,
                    icon = Icons.Rounded.ContentCopy,
                    title = stringResource(R.string.player_link_only),
                    onClick = onCopyLink,
                    trailing = { M3SheetChevron() }
                )
                M3SegmentedCardItem(
                    index = 1,
                    count = 2,
                    icon = Icons.AutoMirrored.Rounded.Label,
                    title = stringResource(R.string.tag_title),
                    onClick = onShowTagSheet,
                    trailing = { M3SheetChevron() }
                )
            }

            M3SheetSectionHeader(stringResource(R.string.menu_section_modes))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                M3SegmentedCardItem(
                    index = 0,
                    count = 2,
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.player_sound),
                    onClick = onOpenSound,
                    trailing = { M3SheetChevron() }
                )
                M3SegmentedCardItem(
                    index = 1,
                    count = 2,
                    icon = Icons.Rounded.DarkMode,
                    title = stringResource(R.string.player_aod),
                    onClick = onShowAod,
                    trailing = { M3SheetChevron() }
                )
            }
        }
    }
}

@Composable
private fun DnaInfoBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
