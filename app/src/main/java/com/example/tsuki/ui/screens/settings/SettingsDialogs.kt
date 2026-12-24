package com.example.tsuki.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.data.backup.BackupExportFormat
import com.example.tsuki.data.backup.BackupExportOptions
import com.example.tsuki.data.local.LocalAudioScanner
import com.example.tsuki.ui.components.settings.ActionPreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsExportBottomSheet(
    step: Int,
    selectedFormat: BackupExportFormat,
    exportOptions: BackupExportOptions,
    onDismiss: () -> Unit,
    onSelectFormat: (BackupExportFormat) -> Unit,
    onOptionsChange: (BackupExportOptions) -> Unit,
    onBackStep: () -> Unit,
    onConfirmExport: (String) -> Unit
) {
    val exportSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = exportSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (step == 0) {
                Text(
                    text = stringResource(R.string.set_export_format_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ActionPreference(
                            title = stringResource(R.string.set_export_format_zip),
                            subtitle = stringResource(R.string.set_export_format_zip_sub),
                            icon = Icons.Rounded.Upload,
                            onClick = { onSelectFormat(BackupExportFormat.TSUKI_UNIVERSAL_ZIP) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = borderColor)
                        ActionPreference(
                            title = stringResource(R.string.set_export_format_json),
                            subtitle = stringResource(R.string.set_export_format_json_sub),
                            icon = Icons.Rounded.Upload,
                            onClick = { onSelectFormat(BackupExportFormat.TSUKI_JSON) }
                        )
                    }
                }
            } else {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
                val optionRows = listOf(
                    Triple(stringResource(R.string.set_export_opt_playlists), exportOptions.playlists) { c: Boolean -> onOptionsChange(exportOptions.copy(playlists = c)) },
                    Triple(stringResource(R.string.set_export_opt_favorites), exportOptions.favorites) { c: Boolean -> onOptionsChange(exportOptions.copy(favorites = c)) },
                    Triple(stringResource(R.string.set_export_opt_history), exportOptions.history) { c: Boolean -> onOptionsChange(exportOptions.copy(history = c)) },
                    Triple(stringResource(R.string.set_export_opt_lyrics), exportOptions.lyrics) { c: Boolean -> onOptionsChange(exportOptions.copy(lyrics = c)) },
                    Triple(stringResource(R.string.set_export_opt_tags), exportOptions.tags) { c: Boolean -> onOptionsChange(exportOptions.copy(tags = c)) },
                    Triple(stringResource(R.string.set_export_opt_recognitions), exportOptions.recognitions) { c: Boolean -> onOptionsChange(exportOptions.copy(recognitions = c)) },
                    Triple(stringResource(R.string.set_export_opt_search), exportOptions.searchHistory) { c: Boolean -> onOptionsChange(exportOptions.copy(searchHistory = c)) },
                    Triple(stringResource(R.string.set_export_opt_subscriptions), exportOptions.subscriptions) { c: Boolean -> onOptionsChange(exportOptions.copy(subscriptions = c)) },
                    Triple(stringResource(R.string.set_export_opt_settings), exportOptions.settings) { c: Boolean -> onOptionsChange(exportOptions.copy(settings = c)) },
                    Triple(stringResource(R.string.set_export_opt_credentials), exportOptions.credentials) { c: Boolean -> onOptionsChange(exportOptions.copy(credentials = c)) }
                )
                Text(
                    text = stringResource(R.string.set_export_content_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(optionRows) { (label, checked, onChange) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onChange(!checked) }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Checkbox(checked = checked, onCheckedChange = onChange)
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                if (exportOptions.credentials) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = stringResource(R.string.set_export_credentials_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = onBackStep,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.common_back), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        enabled = exportOptions.hasAnySelection,
                        onClick = {
                            val ext = if (selectedFormat == BackupExportFormat.TSUKI_UNIVERSAL_ZIP) "zip" else "json"
                            onConfirmExport("tsuki-backup-$stamp.$ext")
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.set_export_confirm_btn), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsExcludedFoldersSheet(
    audioFolders: List<LocalAudioScanner.AudioFolder>,
    excludedFolders: Set<String>,
    onToggleExcluded: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val folderSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = folderSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.set_folders_exclude_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (audioFolders.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.set_folders_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                        items(audioFolders, key = { it.path }) { folder ->
                            val isExcluded = folder.path in excludedFolders
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleExcluded(folder.path, !isExcluded) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Checkbox(
                                    checked = isExcluded,
                                    onCheckedChange = { onToggleExcluded(folder.path, it) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        folder.path.substringAfterLast('/'),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        folder.path,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    "${folder.trackCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.set_done), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
