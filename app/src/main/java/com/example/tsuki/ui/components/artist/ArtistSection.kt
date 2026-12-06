package com.example.tsuki.ui.components.artist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import com.example.tsuki.R
import com.example.tsuki.artist.ArtistRelease
import com.example.tsuki.artist.ArtistReleaseKind
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.ui.components.AlbumSearchRow

@Immutable
data class ArtistDiscographyGroup(
    val key: String,
    val kind: ArtistReleaseKind,
    val serverTitle: String?,
    val albums: List<MusicAlbumItem>
)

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
    modifier: Modifier = Modifier
) {
    val a11yDescription = stringResource(R.string.artist_section_a11y, title, itemCount)
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = a11yDescription
            }
    )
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
        AlbumSearchRow(
            albums = group.albums,
            onAlbumClick = onAlbumClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )
    }
}
