package com.example.tsuki.ui.screens

import androidx.compose.ui.unit.Dp
import com.example.tsuki.ui.components.tsukiSharedArtwork
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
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
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


private fun LibrarySection.icon(): ImageVector = when (this) {
    LibrarySection.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
    LibrarySection.LIKED -> Icons.Rounded.Favorite
    LibrarySection.DOWNLOADS -> Icons.Rounded.DownloadDone
    LibrarySection.LOCAL -> Icons.Rounded.Folder
}

private fun LibrarySection.labelRes(): Int = when (this) {
    LibrarySection.PLAYLISTS -> R.string.chan_playlists
    LibrarySection.LIKED -> R.string.common_likes
    LibrarySection.DOWNLOADS -> R.string.lib_downloads
    LibrarySection.LOCAL -> R.string.music_source_local
}

@Composable
internal fun LibrarySectionSelector(
    selected: LibrarySection,
    counts: Map<LibrarySection, Int?>,
    onSelect: (LibrarySection) -> Unit
) {
    val sections = LibrarySection.entries
    val haptic = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .selectableGroup()
    ) {
        sections.forEachIndexed { index, section ->
            val isSelected = section == selected
            val label = stringResource(section.labelRes())
            val weight by animateFloatAsState(
                targetValue = if (isSelected) 2.8f else 1f,
                animationSpec = M3MotionTokens.spatialDefault(),
                label = "librarySectionWeight"
            )
            ToggleButton(
                checked = isSelected,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect(section)
                },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    sections.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(weight)
                    .height(48.dp)
                    .semantics { role = Role.RadioButton }
            ) {
                Icon(
                    imageVector = section.icon(),
                    contentDescription = label.takeUnless { isSelected },
                    modifier = Modifier.size(20.dp)
                )
                if (isSelected) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    counts[section]?.let { count ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryOverviewCards(
    likedTracks: List<MediaTrack>,
    downloadsCount: Int,
    localCount: Int,
    onPlayLiked: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(184.dp)
    ) {
        Surface(
            onClick = { onOpenSection(LibrarySection.LIKED) },
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .weight(1.5f)
                .fillMaxHeight()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.common_likes),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pluralStringResource(R.plurals.songs_count, likedTracks.size, likedTracks.size),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledIconButton(
                        onClick = onPlayLiked,
                        enabled = likedTracks.isNotEmpty(),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.common_play))
                    }
                    val covers = remember(likedTracks) {
                        likedTracks.mapNotNull { track -> track.artworkUrl?.takeIf { it.isNotBlank() } }.distinct().take(4)
                    }
                    if (covers.isNotEmpty()) {
                        PlaylistArtworkMosaic(
                            coverModel = null,
                            mosaicUrls = if (covers.size < 4) covers.take(1) else covers,
                            shape = MaterialShapes.Cookie9Sided.toShape(),
                            modifier = Modifier.size(96.dp),
                            tilePx = 270
                        )
                    }
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            LibraryOverviewTile(
                section = LibrarySection.DOWNLOADS,
                count = downloadsCount,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                onOpenSection = onOpenSection,
                modifier = Modifier.weight(1f)
            )
            LibraryOverviewTile(
                section = LibrarySection.LOCAL,
                count = localCount,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                onOpenSection = onOpenSection,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LibraryOverviewTile(
    section: LibrarySection,
    count: Int,
    containerColor: Color,
    onOpenSection: (LibrarySection) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onOpenSection(section) },
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(section.icon(), contentDescription = null, modifier = Modifier.size(22.dp))
                Text(count.toString(), style = MaterialTheme.typography.titleLargeEmphasized.tabularNums(), maxLines = 1)
            }
            Text(
                text = stringResource(section.labelRes()),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LibraryCreateBadge(size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(size / 2)
        )
    }
}

@Composable
internal fun LibraryCreateGridCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .m3PressBounce(targetScale = 0.96f, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            LibraryCreateBadge(72.dp)
        }
        Text(
            text = stringResource(R.string.lib_create_playlist),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp)
        )
    }
}

@Composable
internal fun LibraryCreateListRow(count: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = { LibraryCreateBadge(56.dp) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Text(stringResource(R.string.lib_create_playlist))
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

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .m3PressBounce(targetScale = 0.96f, onClick = onOpen)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .tsukiSharedArtwork(playlist.id.toString())
                .clip(MaterialTheme.shapes.large)
                .background(fallbackBg),
            contentAlignment = Alignment.Center
        ) {
            LibraryPlaylistCover(coverModel, mosaicUrls, fallbackFg, 48.dp, 270)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        ) {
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
                IconButton(onClick = { showMenu = true }) {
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

@Composable
internal fun LibraryPlaylistListRow(
    playlist: LocalPlaylistManager.PlaylistSummary,
    index: Int,
    count: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val (fallbackBg, fallbackFg) = rememberTonalAvatarColorPair(playlist.name)
    val (coverModel, mosaicUrls) = rememberLibraryPlaylistArtwork(playlist)
    val thumbCorner = LocalThumbCornerDp.current

    SegmentedListItem(
        onClick = onOpen,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = {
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
        },
        supportingContent = {
            Text(pluralStringResource(R.plurals.songs_count, playlist.trackCount, playlist.trackCount))
        },
        trailingContent = {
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
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = playlist.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
