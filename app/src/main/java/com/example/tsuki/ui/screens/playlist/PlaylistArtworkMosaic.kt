package com.example.tsuki.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.ui.components.rememberHiResImageModel

fun resolvePlaylistMosaicUrls(
    customCoverExists: Boolean,
    coverUrl: String?,
    trackArtworkUrls: List<String?>
): List<String> {
    if (customCoverExists || !coverUrl.isNullOrBlank()) return listOfNotNull(coverUrl?.takeIf { it.isNotBlank() })
    val distinct = trackArtworkUrls.filterNotNull().filter { it.isNotBlank() }.distinct()
    return distinct.take(if (distinct.size >= 4) 4 else 1)
}

@Composable
fun PlaylistArtworkMosaic(
    coverModel: Any?,
    mosaicUrls: List<String>,
    shape: Shape,
    modifier: Modifier = Modifier,
    tilePx: Int = 540
) {
    Box(
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (coverModel == null && mosaicUrls.size >= 4) {
            val gap = 1.5.dp
            Column(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                mosaicUrls.take(4).chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        pair.forEach { url ->
                            AsyncImage(
                                model = rememberHiResImageModel(url, maxPx = tilePx),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }
            }
        } else {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxSize(0.35f)
            )
            AsyncImage(
                model = coverModel ?: mosaicUrls.firstOrNull(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
