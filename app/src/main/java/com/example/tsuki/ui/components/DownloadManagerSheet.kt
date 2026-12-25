package com.example.tsuki.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.playback.DownloadQueueItem
import com.example.tsuki.playback.DownloadStatus
import com.example.tsuki.ui.theme.tabularNums

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerSheet(
    queue: List<DownloadQueueItem>,
    storageMb: Int,
    onDismiss: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onClearFailed: () -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit
) {
    val canPause = queue.any { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
    val canResume = queue.any { it.status == DownloadStatus.PAUSED }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
            Column {
                Text(
                    text = stringResource(R.string.dl_manager_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.dl_storage_used, storageMb),
                    style = MaterialTheme.typography.bodyMedium.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = if (canPause) onPauseAll else onResumeAll, enabled = canPause || canResume) {
                    Text(stringResource(if (canPause || !canResume) R.string.dl_pause_all else R.string.dl_resume_all))
                }
                TextButton(onClick = onClearFailed, enabled = queue.any { it.status == DownloadStatus.FAILED }) {
                    Text(stringResource(R.string.dl_clear_failed))
                }
            }
            if (queue.isEmpty()) {
                Text(
                    text = stringResource(R.string.dl_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(queue, key = { it.videoId }) { item -> DownloadRow(item, onRetry, onCancel) }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(item: DownloadQueueItem, onRetry: (String) -> Unit, onCancel: (String) -> Unit) {
    val status = when (item.status) {
        DownloadStatus.DOWNLOADING -> "${item.progress}%"
        DownloadStatus.QUEUED -> stringResource(R.string.dl_status_queued)
        DownloadStatus.PAUSED -> stringResource(R.string.dl_status_paused)
        DownloadStatus.FAILED -> stringResource(R.string.dl_status_failed)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${item.artist} • $status",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.status == DownloadStatus.FAILED) {
                    IconButton(onClick = { onRetry(item.videoId) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.common_retry))
                    }
                }
                IconButton(onClick = { onCancel(item.videoId) }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_cancel))
                }
            }
            LinearProgressIndicator(
                progress = { item.progress / 100f },
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp)
            )
        }
    }
}
