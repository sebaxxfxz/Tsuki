package com.example.tsuki.ui.screens

import androidx.compose.ui.unit.Dp
import com.example.tsuki.ui.components.tsukiSharedArtwork
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.screens.playlist.PlaylistArtworkMosaic
import com.example.tsuki.ui.screens.playlist.resolvePlaylistMosaicUrls
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.TrackTagsManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.DownloadEngine
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.AddToPlaylistSheet
import com.example.tsuki.ui.components.HomeRadialBackdrop
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.OfflineBanner
import com.example.tsuki.ui.components.ShimmerTrackListRows
import com.example.tsuki.ui.components.TagSongSheet
import com.example.tsuki.ui.components.TrackListItem
import com.example.tsuki.ui.components.m3PressBounce
import com.example.tsuki.ui.components.m3SharedAxisTransition
import com.example.tsuki.ui.components.rememberPlaylistCoverModel
import com.example.tsuki.ui.components.rememberTonalAvatarColorPair
import com.example.tsuki.ui.theme.LocalThumbCornerDp
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
internal fun LibrarySectionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentContainer: Color,
    accentOnContainer: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cornerDp by animateDpAsState(
        targetValue = if (selected) 26.dp else 16.dp,
        animationSpec = M3MotionTokens.spatialDefault(),
        label = "LibraryTileCorner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "LibraryTileBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        label = "LibraryTileFg"
    )
    val badgeBg = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f) else accentContainer
    val badgeFg = if (selected) MaterialTheme.colorScheme.onPrimary else accentOnContainer

    Surface(
        shape = RoundedCornerShape(cornerDp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .height(62.dp)
            .semantics { this.selected = selected }
            .m3PressBounce(targetScale = 0.96f, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun LibraryCompactTab(
    title: String,
    count: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "CompactTabBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        label = "CompactTabFg"
    )

    Surface(
        shape = CircleShape,
        color = bgColor,
        contentColor = fgColor,
        modifier = Modifier
            .height(38.dp)
            .semantics { this.selected = selected }
            .m3PressBounce(targetScale = 0.94f, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            if (count >= 0) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = fgColor.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun rememberLibraryPlaylistArtwork(playlist: LocalPlaylistManager.PlaylistSummary): Pair<Any?, List<String>> {
    val customCover = rememberPlaylistCoverModel(playlist.id.toString(), null)
    val urls = remember(customCover, playlist.previewArtworkUrls) {
        resolvePlaylistMosaicUrls(customCover != null, null, playlist.previewArtworkUrls)
    }
    val single = rememberHiResImageModel(urls.singleOrNull(), compact = true)
    return (customCover ?: single) to urls
}

@Composable
private fun LibraryPlaylistCover(coverModel: Any?, mosaicUrls: List<String>, fallbackTint: Color, iconSize: Dp, tilePx: Int) {
    if (coverModel != null || mosaicUrls.isNotEmpty()) {
        PlaylistArtworkMosaic(coverModel = coverModel, mosaicUrls = mosaicUrls, shape = RectangleShape, modifier = Modifier.fillMaxSize(), tilePx = tilePx)
    } else {
        Icon(imageVector = Icons.Rounded.LibraryMusic, contentDescription = null, tint = fallbackTint, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun LibraryPlaylistGridCard(
    playlist: LocalPlaylistManager.PlaylistSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val (fallbackBg, fallbackFg) = rememberTonalAvatarColorPair(playlist.name)
    val (coverModel, mosaicUrls) = rememberLibraryPlaylistArtwork(playlist)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.m3PressBounce(targetScale = 0.96f, onClick = onOpen)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .tsukiSharedArtwork(playlist.id.toString())
                    .clip(RoundedCornerShape(12.dp))
                    .background(fallbackBg),
                contentAlignment = Alignment.Center
            ) {
                LibraryPlaylistCover(coverModel, mosaicUrls, fallbackFg, 38.dp, 270)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(R.plurals.songs_count, playlist.trackCount, playlist.trackCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.common_options),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    LibraryPlaylistOverflowMenu(
                        expanded = showMenu,
                        onDismiss = { showMenu = false },
                        onRename = {
                            showMenu = false
                            onRename()
                        },
                        onDelete = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryPlaylistListRow(
    playlist: LocalPlaylistManager.PlaylistSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val (fallbackBg, fallbackFg) = rememberTonalAvatarColorPair(playlist.name)
    val (coverModel, mosaicUrls) = rememberLibraryPlaylistArtwork(playlist)
    val thumbCorner = LocalThumbCornerDp.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .m3PressBounce(targetScale = 0.98f, onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .tsukiSharedArtwork(playlist.id.toString())
                    .clip(RoundedCornerShape(thumbCorner.dp))
                    .background(fallbackBg),
                contentAlignment = Alignment.Center
            ) {
                LibraryPlaylistCover(coverModel, mosaicUrls, fallbackFg, 26.dp, 96)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pluralStringResource(R.plurals.songs_count, playlist.trackCount, playlist.trackCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.common_options))
                }
                LibraryPlaylistOverflowMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    onRename = {
                        showMenu = false
                        onRename()
                    },
                    onDelete = {
                        showMenu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
internal fun LibraryPlaylistOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    if (expanded) {
        com.example.tsuki.ui.components.TsukiActionSheet(
            actions = listOf(
                com.example.tsuki.ui.components.TsukiSheetAction(
                    label = stringResource(R.string.pld_rename),
                    icon = Icons.Rounded.Edit,
                    onClick = onRename
                ),
                com.example.tsuki.ui.components.TsukiSheetAction(
                    label = stringResource(R.string.lib_delete_playlist),
                    icon = Icons.Rounded.Delete,
                    destructive = true,
                    onClick = onDelete
                )
            ),
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun LibrarySortMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
        trailingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else null,
        onClick = onClick
    )
}

@Composable
internal fun LibraryEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction) {
                if (actionIcon != null) {
                    Icon(actionIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(actionLabel)
            }
        }
    }
}
