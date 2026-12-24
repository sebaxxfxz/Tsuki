package com.example.tsuki.ui.components.artist

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import com.example.tsuki.artist.SimilarArtist
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.components.rememberListImageModel
import com.example.tsuki.ui.components.tsukiSharedArtwork
import com.example.tsuki.ui.player.rememberReducedMotion
import com.example.tsuki.ui.components.EqualizerBars
import com.example.tsuki.ui.theme.tabularNums
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tsuki.R
import com.example.tsuki.artist.ArtistRelease
import com.example.tsuki.artist.ArtistReleaseKind
import com.example.tsuki.network.MusicAlbumItem

@Immutable
data class ArtistDiscographyGroup(
    val key: String,
    val kind: ArtistReleaseKind,
    val serverTitle: String?,
    val albums: List<MusicAlbumItem>
)

fun latestArtistRelease(releases: List<ArtistRelease>): MusicAlbumItem? =
    releases.map { it.album }
        .filter { it.year?.toIntOrNull() != null }
        .maxByOrNull { it.year?.toIntOrNull() ?: 0 }

fun buildArtistDiscographyGroups(releases: List<ArtistRelease>): List<ArtistDiscographyGroup> {
    if (releases.isEmpty()) return emptyList()
    val groups = mutableListOf<ArtistDiscographyGroup>()

    val albums = releases.filter { it.kind == ArtistReleaseKind.ALBUM }
    if (albums.isNotEmpty()) {
        groups.add(
            ArtistDiscographyGroup(
                key = "discography_albums",
                kind = ArtistReleaseKind.ALBUM,
                serverTitle = albums.firstNotNullOfOrNull { it.sectionTitle.takeIf(String::isNotBlank) },
                albums = albums.map { it.album }
            )
        )
    }

    val singlesAndEps = releases.filter {
        it.kind == ArtistReleaseKind.SINGLE || it.kind == ArtistReleaseKind.EP
    }
    if (singlesAndEps.isNotEmpty()) {
        groups.add(
            ArtistDiscographyGroup(
                key = "discography_singles",
                kind = ArtistReleaseKind.SINGLE,
                serverTitle = singlesAndEps.firstNotNullOfOrNull { it.sectionTitle.takeIf(String::isNotBlank) },
                albums = singlesAndEps.map { it.album }
            )
        )
    }

    val compilations = releases.filter { it.kind == ArtistReleaseKind.COMPILATION }
    if (compilations.isNotEmpty()) {
        groups.add(
            ArtistDiscographyGroup(
                key = "discography_compilations",
                kind = ArtistReleaseKind.COMPILATION,
                serverTitle = compilations.firstNotNullOfOrNull { it.sectionTitle.takeIf(String::isNotBlank) },
                albums = compilations.map { it.album }
            )
        )
    }

    val other = releases.filter { it.kind == ArtistReleaseKind.OTHER }
    if (other.isNotEmpty()) {
        groups.add(
            ArtistDiscographyGroup(
                key = "discography_other",
                kind = ArtistReleaseKind.OTHER,
                serverTitle = null,
                albums = other.map { it.album }
            )
        )
    }

    return groups
}

@Composable
fun ArtistSectionHeader(
    title: String,
    itemCount: Int,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val a11yDescription = stringResource(R.string.artist_section_a11y, title, itemCount)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    heading()
                    contentDescription = a11yDescription
                }
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ArtistTopSongRow(
    track: MediaTrack,
    number: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            number.toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelLarge.tabularNums(),
            color = if (isCurrent) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(24.dp),
            maxLines = 1,
            softWrap = false
        )
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))) {
            AsyncImage(
                model = rememberListImageModel(track.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            if (isCurrent) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    EqualizerBars(
                        animate = isPlaying && !reducedMotion,
                        color = accent,
                        label = stringResource(R.string.pld_now_playing)
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        track.durationText?.let {
            Text(it, style = MaterialTheme.typography.labelMedium.tabularNums(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.common_more_options))
        }
    }
}

@Composable
fun ArtistDiscographySection(
    group: ArtistDiscographyGroup,
    onAlbumClick: (MusicAlbumItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val fallbackTitle = when (group.kind) {
        ArtistReleaseKind.ALBUM -> stringResource(R.string.artist_section_albums)
        ArtistReleaseKind.SINGLE, ArtistReleaseKind.EP -> stringResource(R.string.artist_section_singles)
        ArtistReleaseKind.COMPILATION -> stringResource(R.string.artist_section_compilations)
        ArtistReleaseKind.OTHER -> stringResource(R.string.artist_section_other)
    }
    val resolvedTitle = group.serverTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle
    Column(modifier = modifier.fillMaxWidth()) {
        ArtistSectionHeader(
            title = resolvedTitle,
            itemCount = group.albums.size
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(group.albums, key = { it.browseId }) { album ->
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .clickable { onAlbumClick(album) }
                ) {
                    AsyncImage(
                        model = rememberHiResImageModel(album.thumbnails.lastOrNull(), compact = true),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(156.dp)
                            .tsukiSharedArtwork(album.browseId)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        album.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    album.year?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistLatestRelease(
    album: MusicAlbumItem,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AsyncImage(
                model = rememberHiResImageModel(album.thumbnails.lastOrNull(), compact = true),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(12.dp))
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.artist_latest_release).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.2.sp,
                    color = accent
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    album.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                album.year?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ArtistAboutSection(description: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var overflows by remember(description) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth().padding(top = 16.dp)) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        val title = stringResource(R.string.artist_about)
        ArtistSectionHeader(title = title, itemCount = 1)
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
                modifier = Modifier.animateContentSize(M3MotionTokens.expressiveDefault())
            )
            if (overflows) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.artist_read_less else R.string.artist_read_more))
                }
            }
        }
    }
}

@Composable
fun SimilarArtistsSection(
    artists: List<SimilarArtist>,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        ArtistSectionHeader(title = stringResource(R.string.artist_similar), itemCount = artists.size)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(artists, key = { it.browseId }) { artist ->
                Column(
                    modifier = Modifier
                        .width(88.dp)
                        .clickable { onArtistClick(artist.browseId) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = rememberListImageModel(artist.avatarUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(88.dp)
                            .tsukiSharedArtwork(artist.browseId)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        artist.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
