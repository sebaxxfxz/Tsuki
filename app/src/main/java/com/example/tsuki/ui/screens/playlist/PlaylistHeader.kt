package com.example.tsuki.ui.screens.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.text.style.TextAlign
import com.example.tsuki.R
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.theme.tabularNums

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlaylistHeader(
    title: String,
    meta: String,
    coverModel: Any?,
    mosaicUrls: List<String>,
    coverModifier: Modifier,
    playEnabled: Boolean,
    allDownloaded: Boolean,
    isDownloading: Boolean,
    isSaved: Boolean,
    isSaving: Boolean,
    onToggleSave: (() -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onDownload: () -> Unit,
    onCoverClick: () -> Unit,
    onEditCover: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val coverShape = MaterialTheme.shapes.extraLarge
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = coverModifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(0.8f)
                .aspectRatio(1f)
        ) {
            PlaylistArtworkMosaic(
                coverModel = coverModel,
                mosaicUrls = mosaicUrls,
                shape = coverShape,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(16.dp, coverShape)
                    .m3ExpressiveClickable(onClick = onCoverClick)
            )
            if (onEditCover != null) {
                FilledTonalIconButton(
                    onClick = onEditCover,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.pld_change_cover))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineMediumEmphasized,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                meta,
                style = MaterialTheme.typography.bodyMedium.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (onToggleSave != null) 8.dp else 12.dp)
        ) {
            FilledTonalIconButton(onClick = onDownload, enabled = playEnabled, modifier = Modifier.size(56.dp)) {
                if (isDownloading) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        contentDescription = stringResource(if (allDownloaded) R.string.pld_playlist_downloaded else R.string.pld_download_playlist)
                    )
                }
            }
            Button(
                onClick = onPlay,
                enabled = playEnabled,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f, fill = false).width(168.dp).height(64.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.common_play), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
            FilledTonalIconButton(
                onClick = onShuffle,
                enabled = playEnabled,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.common_shuffle))
            }
            if (onToggleSave != null) {
                FilledTonalIconToggleButton(
                    checked = isSaved,
                    onCheckedChange = { onToggleSave() },
                    enabled = !isSaving,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(R.string.pld_save_playlist)
                    )
                }
            }
        }
    }
}
