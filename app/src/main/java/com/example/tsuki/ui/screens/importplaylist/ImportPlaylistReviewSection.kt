package com.example.tsuki.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.playlistimport.ImportedSongResult
import com.example.tsuki.ui.viewmodels.ImportPlaylistUiState

@Composable
internal fun ImportPlaylistReviewSection(
    state: ImportPlaylistUiState,
    isLoggedInYtm: Boolean,
    onChangeSource: () -> Unit,
    onPlaylistNameChange: (String) -> Unit,
    onResolveSongs: () -> Unit,
    onSaveLocal: () -> Unit,
    onAddFavorites: () -> Unit,
    onSaveYtm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val matchedTracks = state.matchedTracks
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.import_loaded_summary, state.importedSongs.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onChangeSource, enabled = !state.isResolving) {
                Text(stringResource(R.string.import_change_source))
            }
        }

        if (state.linkEmbedLimitWarning) {
            Text(
                text = stringResource(R.string.import_link_embed_limit_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        OutlinedTextField(
            value = state.playlistName,
            onValueChange = onPlaylistNameChange,
            label = { Text(stringResource(R.string.import_label_playlist_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onResolveSongs, enabled = !state.isResolving, modifier = Modifier.weight(1f)) {
                if (state.isResolving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.import_label_syncing))
                } else {
                    Text(stringResource(R.string.import_label_sync))
                }
            }

            Button(
                onClick = onSaveLocal,
                enabled = matchedTracks.isNotEmpty() && !state.isSaved,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.PlaylistAddCheck, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (state.isSaved) stringResource(R.string.import_label_saved) else stringResource(R.string.import_label_save_local, matchedTracks.size))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onAddFavorites,
            enabled = matchedTracks.isNotEmpty() && !state.isSaved,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(imageVector = Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (state.isSaved) stringResource(R.string.imp_added_like) else stringResource(R.string.imp_add_likes, matchedTracks.size))
        }

        if (matchedTracks.isNotEmpty()) {
            val matchedCount = matchedTracks.size
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onSaveYtm,
                enabled = !state.isSavingYtm && !state.ytmSaved,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isSavingYtm) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.import_label_ytm_saving, state.ytmProgressText))
                } else {
                    Icon(imageVector = Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (state.ytmSaved) stringResource(R.string.import_label_ytm_saved) else stringResource(R.string.import_label_ytm_save))
                }
            }
            if (state.isSavingYtm) {
                LinearProgressIndicator(progress = { state.ytmProgress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                Text(state.ytmProgressText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
            if (!isLoggedInYtm) {
                Text(stringResource(R.string.import_hint_ytm_login), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            } else {
                Text(stringResource(R.string.import_hint_ytm_info, matchedCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }

        AnimatedVisibility(visible = state.isResolving) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                LinearProgressIndicator(progress = { state.resolveProgress }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = state.progressText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(bottom = 120.dp, top = 8.dp)
        ) {
            itemsIndexed(state.songResults, key = { index, item -> "${item.original.title}_${item.original.artistsText}_$index" }) { _, item ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when (item.status) {
                            ImportedSongResult.Status.MATCHED -> MaterialTheme.colorScheme.surfaceContainerHigh
                            ImportedSongResult.Status.UNRESOLVED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                            ImportedSongResult.Status.PENDING -> MaterialTheme.colorScheme.surfaceContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (item.status) {
                                ImportedSongResult.Status.MATCHED -> Icons.Default.CheckCircle
                                ImportedSongResult.Status.UNRESOLVED -> Icons.Default.ErrorOutline
                                ImportedSongResult.Status.PENDING -> Icons.Default.HourglassTop
                            },
                            contentDescription = null,
                            tint = when (item.status) {
                                ImportedSongResult.Status.MATCHED -> MaterialTheme.colorScheme.primary
                                ImportedSongResult.Status.UNRESOLVED -> MaterialTheme.colorScheme.error
                                ImportedSongResult.Status.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.original.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(text = item.original.artistsText.ifBlank { item.original.album ?: "Desconocido" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (item.resolved != null) {
                                Text(text = "→ ${item.resolved.title} • ${item.resolved.artist}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
