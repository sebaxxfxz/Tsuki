package com.example.tsuki.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiPlaylist
import kotlinx.serialization.Serializable

@Serializable
@androidx.compose.runtime.Immutable
data class CommunityPlaylistEntry(
    val playlist: TSukiPlaylist,
    val previewTracks: List<MediaTrack> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityPlaylistsCarousel(
    entries: List<CommunityPlaylistEntry>,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onPlayPlaylist: (CommunityPlaylistEntry) -> Unit,
    onPlayRadio: (CommunityPlaylistEntry) -> Unit,
    onPlayTrack: (MediaTrack, List<MediaTrack>) -> Unit,
    modifier: Modifier = Modifier
) {
    val distinctEntries = remember(entries) { entries.distinctBy { it.playlist.id } }
    if (distinctEntries.isEmpty()) return

    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val heroHeight = 472.dp
    val heroMaxWidth = (screenWidth - 36.dp)
        .coerceAtLeast(304.dp)
        .coerceAtMost(444.dp)

    HorizontalCenteredHeroCarousel(
        state = rememberCarouselState { distinctEntries.size },
        preferredItemWidth = heroMaxWidth,
        itemSpacing = 10.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
    ) { index ->
        val entry = distinctEntries[index]
        CommunityPlaylistHeroCard(
            entry = entry,
            onOpenPlaylist = { onOpenPlaylist(entry.playlist) },
            onPlayPlaylist = { onPlayPlaylist(entry) },
            onPlayRadio = { onPlayRadio(entry) },
            onPlayTrack = { track -> onPlayTrack(track, entry.previewTracks) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.CommunityPlaylistHeroCard(
    entry: CommunityPlaylistEntry,
    onOpenPlaylist: () -> Unit,
    onPlayPlaylist: () -> Unit,
    onPlayRadio: () -> Unit,
    onPlayTrack: (MediaTrack) -> Unit
) {
    val openLabel = stringResource(R.string.music_community_open_playlist)
    val coverUrl = entry.playlist.thumbnailUrl ?: entry.previewTracks.firstOrNull()?.artworkUrl

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxSize()
            .maskClip(RoundedCornerShape(28.dp))
            .focusable()
            .clickable(onClickLabel = openLabel, onClick = onOpenPlaylist)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = rememberHiResImageModel(coverUrl, maxPx = HERO_ARTWORK_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val drawInfo = carouselItemDrawInfo
                        val f = if (drawInfo.maxSize > 0f) drawInfo.size / drawInfo.maxSize else 1f
                        val expandAlpha = ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        alpha = (1f - expandAlpha).coerceIn(0f, 1f)
                    }
            )

            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
                    .graphicsLayer {
                        val drawInfo = carouselItemDrawInfo
                        val f = if (drawInfo.maxSize > 0f) drawInfo.size / drawInfo.maxSize else 1f
                        alpha = ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CommunityMosaicCover(
                        playlistThumb = entry.playlist.thumbnailUrl,
                        tracks = entry.previewTracks,
                        modifier = Modifier.size(112.dp).tsukiSharedArtwork(entry.playlist.id)
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = entry.playlist.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (entry.playlist.subtitle.isNotBlank()) {
                            Text(
                                text = entry.playlist.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val tracks = entry.previewTracks.take(4)
                    if (tracks.isEmpty()) {
                        repeat(4) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.68f)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.45f)
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
                                    )
                                }
                            }
                        }
                    } else {
                        tracks.forEach { track ->
                            val nowPlaying = LocalNowPlaying.current
                            val isCurrent = nowPlaying.matches(track)
                            val flightSource = rememberFlightSource(track, 12f)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        flightSource.launch()
                                        onPlayTrack(track)
                                    }
                                    .padding(vertical = 2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.size(48.dp).then(flightSource.modifier)
                                ) {
                                    AsyncImage(
                                        model = rememberListImageModel(track.artworkUrl),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isCurrent) NowPlayingVeil(nowPlaying.isPlaying)
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = if (!track.durationText.isNullOrBlank()) {
                                        "${track.artist} • ${track.durationText}"
                                    } else {
                                        track.artist
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onPlayPlaylist,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.common_play),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onPlayRadio,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = stringResource(R.string.pld_start_radio_playlist),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onOpenPlaylist,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = openLabel,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityMosaicCover(
    playlistThumb: String?,
    tracks: List<MediaTrack>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (tracks.size >= 4) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(
                        model = rememberListImageModel(tracks[0].artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    AsyncImage(
                        model = rememberListImageModel(tracks[1].artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(
                        model = rememberListImageModel(tracks[2].artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    AsyncImage(
                        model = rememberListImageModel(tracks[3].artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        } else {
            AsyncImage(
                model = rememberListImageModel(playlistThumb ?: tracks.firstOrNull()?.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
