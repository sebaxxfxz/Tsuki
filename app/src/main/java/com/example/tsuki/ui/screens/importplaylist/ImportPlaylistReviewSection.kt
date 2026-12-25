package com.example.tsuki.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.playlistimport.ImportedSongResult
import com.example.tsuki.ui.viewmodels.ImportPlaylistUiState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val matchedCount = state.matchedTracks.size
    val hasMatches = matchedCount > 0
    val actionCount = if (hasMatches) 3 else 2
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 120.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        item(key = "hero") {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.import_loaded_summary, state.importedSongs.size),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onChangeSource,
                            enabled = !state.isResolving,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                        ) {
                            Text(stringResource(R.string.import_change_source))
                        }
                    }

                    if (state.linkEmbedLimitWarning) {
                        Text(
                            text = stringResource(R.string.import_link_embed_limit_hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    TextField(
                        value = state.playlistName,
                        onValueChange = onPlaylistNameChange,
                        label = { Text(stringResource(R.string.import_label_playlist_name)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val height = ButtonDefaults.MediumContainerHeight
                    Button(
                        onClick = onResolveSongs,
                        enabled = !state.isResolving,
                        shapes = ButtonDefaults.shapesFor(height),
                        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
                        modifier = Modifier.fillMaxWidth().heightIn(min = height)
                    ) {
                        if (state.isResolving) {
                            LoadingIndicator(modifier = Modifier.size(32.dp), color = LocalContentColor.current)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
                            )
                        }
                        Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                        Text(
                            text = stringResource(if (state.isResolving) R.string.import_label_syncing else R.string.import_label_sync),
                            style = ButtonDefaults.textStyleFor(height)
                        )
                    }

                    AnimatedVisibility(
                        visible = state.isResolving,
                        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec())
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearWavyProgressIndicator(progress = { state.resolveProgress }, modifier = Modifier.fillMaxWidth())
                            Text(text = state.progressText, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        item(key = "save_local") {
            ReviewActionItem(
                index = 0,
                count = actionCount,
                icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                label = if (state.isSaved) stringResource(R.string.import_label_saved) else stringResource(R.string.import_label_save_local, matchedCount),
                enabled = hasMatches && !state.isSaved,
                onClick = onSaveLocal
            )
        }

        item(key = "favorites") {
            ReviewActionItem(
                index = 1,
                count = actionCount,
                icon = Icons.Filled.Favorite,
                label = if (state.isSaved) stringResource(R.string.imp_added_like) else stringResource(R.string.imp_add_likes, matchedCount),
                enabled = hasMatches && !state.isSaved,
                onClick = onAddFavorites
            )
        }

        if (hasMatches) {
            item(key = "save_ytm") {
                ReviewActionItem(
                    index = 2,
                    count = actionCount,
                    icon = Icons.Filled.CloudUpload,
                    label = when {
                        state.isSavingYtm -> stringResource(R.string.import_label_ytm_saving, state.ytmProgressText)
                        state.ytmSaved -> stringResource(R.string.import_label_ytm_saved)
                        else -> stringResource(R.string.import_label_ytm_save)
                    },
                    hint = if (isLoggedInYtm) stringResource(R.string.import_hint_ytm_info, matchedCount) else stringResource(R.string.import_hint_ytm_login),
                    enabled = !state.isSavingYtm && !state.ytmSaved,
                    onClick = onSaveYtm
                )
            }
        }

        if (state.isSavingYtm) {
            item(key = "ytm_progress") {
                LinearWavyProgressIndicator(
                    progress = { state.ytmProgress },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
            }
        }

        item(key = "gap") { Spacer(modifier = Modifier.height(12.dp)) }

        itemsIndexed(state.songResults, key = { index, item -> "${item.original.title}_${item.original.artistsText}_$index" }) { index, item ->
            ReviewSongItem(item = item, index = index, count = state.songResults.size)
        }
    }
}

@Composable
private fun ReviewActionItem(
    index: Int,
    count: Int,
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    hint: String? = null
) {
    SegmentedListItem(
        onClick = onClick,
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            leadingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            supportingContentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        leadingContent = { Icon(imageVector = icon, contentDescription = null) },
        supportingContent = hint?.let { text -> { Text(text) } },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label)
    }
}

@Composable
private fun ReviewSongItem(item: ImportedSongResult, index: Int, count: Int) {
    val unresolved = item.status == ImportedSongResult.Status.UNRESOLVED
    val containerColor = if (unresolved) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer
    val contentColor = if (unresolved) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    val supportingColor = if (unresolved) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = containerColor,
            contentColor = contentColor,
            supportingContentColor = supportingColor
        ),
        leadingContent = {
            Icon(
                imageVector = when (item.status) {
                    ImportedSongResult.Status.MATCHED -> Icons.Default.CheckCircle
                    ImportedSongResult.Status.UNRESOLVED -> Icons.Default.ErrorOutline
                    ImportedSongResult.Status.PENDING -> Icons.Default.HourglassTop
                },
                contentDescription = null,
                tint = when (item.status) {
                    ImportedSongResult.Status.MATCHED -> MaterialTheme.colorScheme.primary
                    ImportedSongResult.Status.UNRESOLVED -> MaterialTheme.colorScheme.onErrorContainer
                    ImportedSongResult.Status.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        supportingContent = {
            Column {
                Text(item.original.artistsText.ifBlank { item.original.album ?: "Desconocido" })
                if (item.resolved != null) {
                    Text(
                        text = "→ ${item.resolved.title} • ${item.resolved.artist}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(item.original.title)
    }
}
