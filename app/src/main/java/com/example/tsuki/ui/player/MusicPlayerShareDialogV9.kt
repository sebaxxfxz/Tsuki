package com.example.tsuki.ui.player

import android.view.Window
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import com.example.tsuki.R
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.MediaTrack

@Composable
internal fun MusicPlayerShareCardDialog(
    track: MediaTrack,
    lyrics: List<LyricsEntry>,
    dominantColor: Color,
    accentColor: Color,
    shareScrollState: ScrollState,
    shareGraphicsLayer: GraphicsLayer,
    onWindowCaptured: (Window?) -> Unit,
    onBoundsCaptured: (Rect) -> Unit,
    onDismiss: () -> Unit,
    onShareLinkOnly: () -> Unit,
    onShareImage: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        onWindowCaptured((LocalView.current.parent as? DialogWindowProvider)?.window)
        val shareLyrics = remember(track.id, lyrics) { lyrics.filter { it.text.isNotBlank() } }
        var selectedLyricLines by remember(track.id) { mutableStateOf<Set<Int>>(emptySet()) }
        var shareBgIndex by remember(track.id) { mutableIntStateOf(0) }
        val shareBgOptions = listOf(null, Color.Black, Color.White, Color(0xFF181320), accentColor)
        val chosenLyricLines = selectedLyricLines.sorted().mapNotNull { shareLyrics.getOrNull(it)?.text }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 8.dp).verticalScroll(shareScrollState)
        ) {
            Box(
                modifier = Modifier
                    .width(240.dp)
                    .onGloballyPositioned { onBoundsCaptured(it.boundsInWindow()) }
                    .drawWithContent {
                        shareGraphicsLayer.record(size.roundToIntSize()) { this@drawWithContent.drawContent() }
                        drawLayer(shareGraphicsLayer)
                    }
            ) {
                ShareCard(
                    track = track,
                    lyricLines = chosenLyricLines,
                    dominantColor = dominantColor,
                    accentColor = accentColor,
                    background = shareBgOptions[shareBgIndex]
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                shareBgOptions.forEachIndexed { i, option ->
                    val selected = i == shareBgIndex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(option ?: dominantColor)
                            .clickable { shareBgIndex = i }
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                    )
                }
            }
            if (shareLyrics.isNotEmpty()) {
                Column {
                    Text(
                        text = stringResource(R.string.player_lyrics_pick),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        LazyColumn(modifier = Modifier.heightIn(max = 150.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                            itemsIndexed(shareLyrics, key = { i, _ -> i }) { i, entry ->
                                val selected = i in selectedLyricLines
                                val canToggle = selected || selectedLyricLines.size < 5
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canToggle) {
                                            selectedLyricLines = if (selected) selectedLyricLines - i else selectedLyricLines + i
                                        }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Icon(imageVector = Icons.Rounded.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = entry.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.common_cancel), maxLines = 1)
                    }
                    FilledTonalButton(onClick = onShareLinkOnly, shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.player_link_only), maxLines = 1)
                    }
                }
                Button(onClick = onShareImage, shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.player_share_image), maxLines = 1)
                }
            }
        }
    }
}
