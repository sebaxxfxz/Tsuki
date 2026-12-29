package com.example.tsuki.ui.screens

import com.example.tsuki.ui.screens.playlist.PlaylistArtworkMosaic
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.player.SoundSheetCard
import com.example.tsuki.ui.player.SoundSheetRow
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.components.rememberListImageModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistDockMenuSheet(
    displayTitle: String,
    hasCustomCover: Boolean,
    isLocalPlaylist: Boolean,
    showOpenInYtm: Boolean,
    isSavedToLibrary: Boolean,
    onToggleSave: (() -> Unit)?,
    onDismiss: () -> Unit,
    onStartRadio: () -> Unit,
    onAddAllToQueue: () -> Unit,
    onShare: () -> Unit,
    onExportM3u: () -> Unit,
    onExportCsv: () -> Unit,
    onChangeCover: () -> Unit,
    onReframeCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onOpenInYtm: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )
            SoundSheetCard {
                if (onToggleSave != null) {
                    SoundSheetRow(
                        if (isSavedToLibrary) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        stringResource(if (isSavedToLibrary) R.string.pld_saved_playlist else R.string.pld_save_playlist),
                        onClick = onToggleSave
                    )
                }
                SoundSheetRow(Icons.Rounded.Radio, stringResource(R.string.pld_start_radio_playlist), onClick = onStartRadio)
                SoundSheetRow(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.pld_add_all), onClick = onAddAllToQueue)
                SoundSheetRow(Icons.Rounded.Share, stringResource(R.string.pld_share), onClick = onShare)
                SoundSheetRow(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.pld_export_m3u), onClick = onExportM3u)
                SoundSheetRow(Icons.Rounded.TableChart, stringResource(R.string.pld_export_csv), onClick = onExportCsv)
                SoundSheetRow(Icons.Rounded.AddPhotoAlternate, stringResource(R.string.pld_change_cover), onClick = onChangeCover)
                if (hasCustomCover) {
                    SoundSheetRow(Icons.Rounded.Crop, stringResource(R.string.pld_reframe_cover), onClick = onReframeCover)
                    SoundSheetRow(Icons.Rounded.Close, stringResource(R.string.pld_remove_cover), onClick = onRemoveCover)
                }
                if (showOpenInYtm) {
                    SoundSheetRow(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.pld_open_ytm), onClick = onOpenInYtm)
                }
                if (isLocalPlaylist) {
                    SoundSheetRow(Icons.Rounded.Edit, stringResource(R.string.pld_rename), onClick = onRename)
                    SoundSheetRow(Icons.Rounded.Delete, stringResource(R.string.lib_delete_playlist), onClick = onDelete)
                }
            }
        }
    }
}

@Composable
internal fun PlaylistCoverPreviewDialog(
    coverModel: Any?,
    mosaicUrls: List<String>,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.85f))
                .m3ExpressiveClickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            if (coverModel == null && mosaicUrls.size >= 4) {
                PlaylistArtworkMosaic(
                    coverModel = null,
                    mosaicUrls = mosaicUrls,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(24.dp).aspectRatio(1f)
                )
            } else {
                AsyncImage(
                    model = coverModel ?: mosaicUrls.firstOrNull(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .clip(RoundedCornerShape(28.dp))
                )
            }
            FilledTonalIconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_close))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistTrackActionsSheet(
    track: MediaTrack,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onStartRadio: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 32.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.artworkUrl != null) {
                        AsyncImage(
                            model = rememberListImageModel(track.artworkUrl),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_close))
                }
            }
            PlaylistSheetRow(Icons.Rounded.Radio, stringResource(R.string.pld_start_radio), onStartRadio)
            PlaylistSheetRow(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.pld_play_next), onPlayNext)
            PlaylistSheetRow(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.pld_add_queue), onAddToQueue)
            PlaylistSheetRow(Icons.Rounded.Favorite, stringResource(R.string.pld_liked), onToggleFavorite)
            PlaylistSheetRow(
                if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                if (isDownloaded) stringResource(R.string.pld_remove_download) else stringResource(R.string.common_download),
                onToggleDownload
            )
        }
    }
}

@Composable
internal fun PlaylistSheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
