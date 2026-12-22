package com.example.tsuki.ui.screens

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
import coil3.compose.AsyncImage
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

enum class LibrarySection {
    PLAYLISTS, LIKED, DOWNLOADS, LOCAL
}

private enum class LibraryPlaylistSort {
    RECENT, NAME, COUNT
}

private enum class LibraryTrackSort {
    ORIGINAL, TITLE, ARTIST
}

@Composable
fun LibraryScreen(
    localTracks: List<MediaTrack>,
    downloadedTracks: List<MediaTrack> = emptyList(),
    playerController: PlayerController? = null,
    onExpandPlayer: () -> Unit = {},
    onTrackClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onSettingsClick: () -> Unit = {},
    initialSection: LibrarySection = LibrarySection.PLAYLISTS,
    modifier: Modifier = Modifier
) {
    var selectedTrackForPlaylist by remember { mutableStateOf<MediaTrack?>(null) }
    var tagTrackTarget by remember { mutableStateOf<MediaTrack?>(null) }
    val context = LocalContext.current
    val connectivity = remember { ConnectivityObserver.getInstance(context) }
    val isOnline by connectivity.networkStatus.collectAsStateWithLifecycle(initialValue = connectivity.isCurrentlyOnline())
    val downloadEngine = remember { DownloadEngine.getInstance(context) }
    val playlistManager = remember { LocalPlaylistManager.getInstance(context) }
    val localPlaylistsFlow by playlistManager.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    var playlistSummaries by remember { mutableStateOf<List<LocalPlaylistManager.PlaylistSummary>>(emptyList()) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistToRename by remember { mutableStateOf<LocalPlaylistManager.PlaylistSummary?>(null) }
    var renamePlaylistName by remember { mutableStateOf("") }
    var playlistToDelete by remember { mutableStateOf<LocalPlaylistManager.PlaylistSummary?>(null) }
    var selectedPlaylistForDetail by remember { mutableStateOf<TSukiPlaylist?>(null) }
    var selectedMoodTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var moodGroups by remember { mutableStateOf<List<Pair<String, List<MediaTrack>>>>(emptyList()) }
    val tagsManager = remember { TrackTagsManager.getInstance(context) }

    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var playlistSort by rememberSaveable { mutableStateOf(LibraryPlaylistSort.RECENT) }
    var trackSort by rememberSaveable { mutableStateOf(LibraryTrackSort.ORIGINAL) }
    var downloadStorageMb by remember { mutableIntStateOf(0) }

    LaunchedEffect(downloadedTracks) {
        downloadStorageMb = withContext(Dispatchers.IO) {
            runCatching { downloadEngine.getDownloadStorageSizeMb().toInt() }.getOrDefault(0)
        }
    }

    LaunchedEffect(Unit) {
        tagsManager.tagsVersion.collect {
            moodGroups = tagsManager.getAllTags()
                .groupBy { it.mood.replaceFirstChar { c -> c.uppercase() } }
                .map { (mood, entries) ->
                    mood to entries.map { e ->
                        MediaTrack(
                            id = e.videoId,
                            title = e.title,
                            artist = e.artist,
                            artworkUrl = "https://i.ytimg.com/vi/${e.videoId}/hqdefault.jpg",
                            isLocal = false,
                            mediaType = MediaType.STREAM_AUDIO,
                            videoId = e.videoId
                        )
                    }
                }
        }
    }
    val scope = rememberCoroutineScope()

    val authManager = remember { YouTubeAuthManager(context) }
    val isLoggedIn by authManager.isLoggedIn.collectAsStateWithLifecycle(initialValue = false)
    val cookie by authManager.cookie.collectAsStateWithLifecycle(initialValue = null)
    val visitorData by authManager.visitorData.collectAsStateWithLifecycle(initialValue = null)
    val dataSyncId by authManager.dataSyncId.collectAsStateWithLifecycle(initialValue = null)
    val playerPrefs = remember { PlayerPreferences(context) }
    val syncLikedEnabled by playerPrefs.syncLikedEnabled.collectAsStateWithLifecycle(initialValue = true)
    val favManager = remember { FavoritesManager.getInstance(context) }
    val favVersion by favManager.favoritesVersion.collectAsStateWithLifecycle()

    var likedTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var isLoadingLiked by remember { mutableStateOf(false) }

    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }

    LaunchedEffect(localPlaylistsFlow, selectedSection) {
        playlistSummaries = withContext(Dispatchers.IO) {
            playlistManager.getPlaylistSummaries()
        }
    }

    LaunchedEffect(isLoggedIn, cookie, visitorData, dataSyncId, syncLikedEnabled, favVersion) {
        if (syncLikedEnabled && isLoggedIn && !cookie.isNullOrBlank()) {
            isLoadingLiked = true
            val ck = cookie ?: ""
            val fetched = withContext(Dispatchers.IO) {
                val remote = try { TSukiInnerTubeClient.getInstance().fetchLikedMusicTracks(ck, visitorData, dataSyncId) } catch (_: Exception) { emptyList() }
                if (remote.isNotEmpty()) remote else favManager.getFavoriteTracks()
            }
            likedTracks = fetched
            isLoadingLiked = false
        }
    }

    LaunchedEffect(isLoggedIn, syncLikedEnabled, favVersion) {
        if (!syncLikedEnabled || !isLoggedIn || cookie.isNullOrBlank()) {
            isLoadingLiked = true
            val localFavorites = withContext(Dispatchers.IO) {
                favManager.getFavoriteTracks()
            }
            likedTracks = localFavorites
            isLoadingLiked = false
        }
    }

    val filteredPlaylists = remember(playlistSummaries, searchQuery, playlistSort) {
        val q = searchQuery.trim()
        val matching = if (q.isBlank()) {
            playlistSummaries
        } else {
            playlistSummaries.filter { it.name.contains(q, ignoreCase = true) }
        }
        when (playlistSort) {
            LibraryPlaylistSort.RECENT -> matching
            LibraryPlaylistSort.NAME -> matching.sortedBy { it.name.lowercase() }
            LibraryPlaylistSort.COUNT -> matching.sortedByDescending { it.trackCount }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HomeRadialBackdrop(modifier = Modifier.align(Alignment.TopCenter))

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lib_collection_kicker).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.lib_title),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            if (isSearchOpen) {
                                isSearchOpen = false
                                searchQuery = ""
                            } else {
                                isSearchOpen = true
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isSearchOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isSearchOpen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(if (isSearchOpen) R.string.home_close_search else R.string.common_search),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (selectedSection == LibrarySection.PLAYLISTS) {
                        FilledTonalIconButton(
                            onClick = { isGridView = !isGridView },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                contentDescription = stringResource(if (isGridView) R.string.lib_view_list else R.string.lib_view_grid),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { showCreatePlaylistDialog = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.lib_create_playlist),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically(M3MotionTokens.spatialDefault()) + fadeIn(),
                exit = shrinkVertically(M3MotionTokens.spatialFast()) + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.lib_search_placeholder)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = stringResource(R.string.common_clear)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!isSearchOpen) {
                val downloadsSubtitle = if (downloadStorageMb > 0) {
                    "${downloadedTracks.size} • $downloadStorageMb MB"
                } else {
                    downloadedTracks.size.toString()
                }
                val likedSubtitle = if (isLoadingLiked && likedTracks.isEmpty()) {
                    "…"
                } else {
                    likedTracks.size.toString()
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LibrarySectionTile(
                            title = stringResource(R.string.lib_local_playlists),
                            subtitle = playlistSummaries.size.toString(),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onPrimaryContainer,
                            selected = selectedSection == LibrarySection.PLAYLISTS,
                            onClick = { selectedSection = LibrarySection.PLAYLISTS },
                            modifier = Modifier.weight(1f)
                        )
                        LibrarySectionTile(
                            title = stringResource(R.string.common_likes),
                            subtitle = likedSubtitle,
                            icon = Icons.Rounded.Favorite,
                            accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onTertiaryContainer,
                            selected = selectedSection == LibrarySection.LIKED,
                            onClick = { selectedSection = LibrarySection.LIKED },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LibrarySectionTile(
                            title = stringResource(R.string.lib_downloads),
                            subtitle = downloadsSubtitle,
                            icon = Icons.Rounded.DownloadDone,
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onSecondaryContainer,
                            selected = selectedSection == LibrarySection.DOWNLOADS,
                            onClick = { selectedSection = LibrarySection.DOWNLOADS },
                            modifier = Modifier.weight(1f)
                        )
                        LibrarySectionTile(
                            title = stringResource(R.string.music_source_local),
                            subtitle = localTracks.size.toString(),
                            icon = Icons.Rounded.Folder,
                            accentContainer = MaterialTheme.colorScheme.surfaceContainerHighest,
                            accentOnContainer = MaterialTheme.colorScheme.onSurfaceVariant,
                            selected = selectedSection == LibrarySection.LOCAL,
                            onClick = { selectedSection = LibrarySection.LOCAL },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        LibraryCompactTab(
                            title = stringResource(R.string.chan_playlists),
                            count = playlistSummaries.size,
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            selected = selectedSection == LibrarySection.PLAYLISTS,
                            onClick = { selectedSection = LibrarySection.PLAYLISTS }
                        )
                    }
                    item {
                        LibraryCompactTab(
                            title = stringResource(R.string.common_likes),
                            count = if (isLoadingLiked && likedTracks.isEmpty()) -1 else likedTracks.size,
                            icon = Icons.Rounded.Favorite,
                            selected = selectedSection == LibrarySection.LIKED,
                            onClick = { selectedSection = LibrarySection.LIKED }
                        )
                    }
                    item {
                        LibraryCompactTab(
                            title = stringResource(R.string.lib_downloads),
                            count = downloadedTracks.size,
                            icon = Icons.Rounded.DownloadDone,
                            selected = selectedSection == LibrarySection.DOWNLOADS,
                            onClick = { selectedSection = LibrarySection.DOWNLOADS }
                        )
                    }
                    item {
                        LibraryCompactTab(
                            title = stringResource(R.string.music_source_local),
                            count = localTracks.size,
                            icon = Icons.Rounded.Folder,
                            selected = selectedSection == LibrarySection.LOCAL,
                            onClick = { selectedSection = LibrarySection.LOCAL }
                        )
                    }
                }
            }

            OfflineBanner(visible = !isOnline)

            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = { m3SharedAxisTransition(isForward = targetState.ordinal >= initialState.ordinal) },
                modifier = Modifier.weight(1f),
                label = "LibrarySectionContent"
            ) { section ->
                if (section == LibrarySection.PLAYLISTS) {
                    if (playlistSummaries.isEmpty() && moodGroups.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = stringResource(R.string.lib_empty),
                            description = stringResource(R.string.lib_empty_playlists_hint),
                            actionLabel = stringResource(R.string.lib_create_playlist),
                            actionIcon = Icons.Rounded.Add,
                            onAction = { showCreatePlaylistDialog = true }
                        )
                    } else {
                        var showPlaylistSortMenu by remember { mutableStateOf(false) }

                        LazyColumn(
                            contentPadding = PaddingValues(top = 4.dp, bottom = 128.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (moodGroups.isNotEmpty() && searchQuery.isBlank()) {
                                item(key = "moods_section", contentType = "moods") {
                                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                        Text(
                                            text = stringResource(R.string.lib_by_mood),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                        )
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(moodGroups.size, key = { moodGroups[it].first }) { index ->
                                                val (mood, tracks) = moodGroups[index]
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier.m3PressBounce(targetScale = 0.94f) {
                                                        selectedMoodTracks = tracks
                                                        selectedPlaylistForDetail = TSukiPlaylist(
                                                            id = "mood:${mood.lowercase()}",
                                                            title = mood,
                                                            subtitle = context.getString(R.string.lib_tags_subtitle, tracks.size),
                                                            thumbnailUrl = tracks.firstOrNull()?.artworkUrl
                                                        )
                                                    }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Rounded.Label,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.tertiary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = mood,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = tracks.size.toString(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "playlists_toolbar", contentType = "toolbar") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.lib_local_playlists),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        if (filteredPlaylists.isNotEmpty()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = filteredPlaylists.size.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Box {
                                        FilledTonalIconButton(
                                            onClick = { showPlaylistSortMenu = true },
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                                contentDescription = stringResource(R.string.common_sort),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (showPlaylistSortMenu) {
                                            com.example.tsuki.ui.components.TsukiSelectSheet(
                                                title = stringResource(R.string.common_sort),
                                                options = listOf(
                                                    com.example.tsuki.ui.components.TsukiSelectOption(
                                                        label = stringResource(R.string.pld_sort_recent),
                                                        selected = playlistSort == LibraryPlaylistSort.RECENT,
                                                        onClick = { playlistSort = LibraryPlaylistSort.RECENT }
                                                    ),
                                                    com.example.tsuki.ui.components.TsukiSelectOption(
                                                        label = stringResource(R.string.pld_sort_title),
                                                        selected = playlistSort == LibraryPlaylistSort.NAME,
                                                        onClick = { playlistSort = LibraryPlaylistSort.NAME }
                                                    ),
                                                    com.example.tsuki.ui.components.TsukiSelectOption(
                                                        label = stringResource(R.string.lib_sort_most_songs),
                                                        selected = playlistSort == LibraryPlaylistSort.COUNT,
                                                        onClick = { playlistSort = LibraryPlaylistSort.COUNT }
                                                    )
                                                ),
                                                onDismiss = { showPlaylistSortMenu = false }
                                            )
                                        }
                                    }
                                }
                            }

                            if (filteredPlaylists.isEmpty()) {
                                item(key = "playlists_filtered_empty") {
                                    if (searchQuery.isNotBlank()) {
                                        Text(
                                            text = stringResource(R.string.lib_search_empty, searchQuery.trim()),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 32.dp)
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(24.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.lib_empty_playlists_hint),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.Center
                                                )
                                                Spacer(Modifier.height(12.dp))
                                                FilledTonalButton(onClick = { showCreatePlaylistDialog = true }) {
                                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(stringResource(R.string.lib_create_playlist))
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (isGridView) {
                                val rows = filteredPlaylists.chunked(2)
                                items(
                                    items = rows,
                                    key = { row -> row.joinToString("_") { it.id.toString() } },
                                    contentType = { "playlist_grid_row" }
                                ) { row ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
                                    ) {
                                        for (pl in row) {
                                            LibraryPlaylistGridCard(
                                                playlist = pl,
                                                onOpen = {
                                                    selectedPlaylistForDetail = TSukiPlaylist(
                                                        id = pl.id.toString(),
                                                        title = pl.name,
                                                        subtitle = context.getString(R.string.lib_local_subtitle, pl.trackCount),
                                                        thumbnailUrl = pl.firstTrackThumbnail
                                                    )
                                                },
                                                onRename = {
                                                    renamePlaylistName = pl.name
                                                    playlistToRename = pl
                                                },
                                                onDelete = { playlistToDelete = pl },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (row.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                items(
                                    items = filteredPlaylists,
                                    key = { it.id },
                                    contentType = { "playlist_list_row" }
                                ) { pl ->
                                    LibraryPlaylistListRow(
                                        playlist = pl,
                                        onOpen = {
                                            selectedPlaylistForDetail = TSukiPlaylist(
                                                id = pl.id.toString(),
                                                title = pl.name,
                                                subtitle = context.getString(R.string.lib_local_subtitle, pl.trackCount),
                                                thumbnailUrl = pl.firstTrackThumbnail
                                            )
                                        },
                                        onRename = {
                                            renamePlaylistName = pl.name
                                            playlistToRename = pl
                                        },
                                        onDelete = { playlistToDelete = pl }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val rawList = when (section) {
                        LibrarySection.PLAYLISTS -> emptyList()
                        LibrarySection.LIKED -> likedTracks
                        LibrarySection.DOWNLOADS -> downloadedTracks
                        LibrarySection.LOCAL -> localTracks
                    }

                    if (section == LibrarySection.LIKED && isLoadingLiked && likedTracks.isEmpty()) {
                        ShimmerTrackListRows(
                            modifier = Modifier.padding(top = 12.dp),
                            rowCount = 8
                        )
                    } else if (rawList.isEmpty()) {
                        val emptyIcon = when (section) {
                            LibrarySection.PLAYLISTS -> Icons.Rounded.LibraryMusic
                            LibrarySection.LIKED -> Icons.Rounded.FavoriteBorder
                            LibrarySection.DOWNLOADS -> Icons.Rounded.Download
                            LibrarySection.LOCAL -> Icons.Rounded.Folder
                        }
                        val emptyTitle = when (section) {
                            LibrarySection.PLAYLISTS -> stringResource(R.string.lib_empty)
                            LibrarySection.LIKED -> stringResource(R.string.lib_empty_no_likes)
                            LibrarySection.DOWNLOADS -> stringResource(R.string.lib_empty_no_downloads)
                            LibrarySection.LOCAL -> stringResource(R.string.lib_empty_no_local)
                        }
                        val emptyDesc = when (section) {
                            LibrarySection.PLAYLISTS -> stringResource(R.string.lib_empty_playlists_hint)
                            LibrarySection.LIKED -> if (!isLoggedIn) stringResource(R.string.lib_login_likes) else stringResource(R.string.lib_likes_hint)
                            LibrarySection.DOWNLOADS -> stringResource(R.string.lib_downloads_hint)
                            LibrarySection.LOCAL -> stringResource(R.string.lib_local_hint)
                        }

                        LibraryEmptyState(
                            icon = emptyIcon,
                            title = emptyTitle,
                            description = emptyDesc,
                            actionLabel = if (section == LibrarySection.LIKED && !isLoggedIn) stringResource(R.string.lib_open_settings) else null,
                            actionIcon = null,
                            onAction = if (section == LibrarySection.LIKED && !isLoggedIn) onSettingsClick else null
                        )
                    } else {
                        val filteredTracks = remember(rawList, searchQuery, trackSort) {
                            val q = searchQuery.trim()
                            val matching = if (q.isBlank()) {
                                rawList
                            } else {
                                rawList.filter {
                                    it.title.contains(q, ignoreCase = true) ||
                                        it.artist.contains(q, ignoreCase = true)
                                }
                            }
                            when (trackSort) {
                                LibraryTrackSort.ORIGINAL -> matching
                                LibraryTrackSort.TITLE -> matching.sortedBy { it.title.lowercase() }
                                LibraryTrackSort.ARTIST -> matching.sortedBy { it.artist.lowercase() }
                            }
                        }

                        var showTrackSortMenu by remember { mutableStateOf(false) }
                        val headerTitle = when (section) {
                            LibrarySection.LIKED -> stringResource(R.string.common_likes)
                            LibrarySection.DOWNLOADS -> stringResource(R.string.lib_offline)
                            LibrarySection.LOCAL -> stringResource(R.string.music_source_local)
                            LibrarySection.PLAYLISTS -> ""
                        }
                        val songsLabel = pluralStringResource(R.plurals.songs_count, filteredTracks.size, filteredTracks.size)
                        val headerSubtitle = when (section) {
                            LibrarySection.LIKED -> {
                                val source = stringResource(if (isLoggedIn && syncLikedEnabled) R.string.music_source_ytm else R.string.music_source_local)
                                "$songsLabel • $source"
                            }
                            LibrarySection.DOWNLOADS -> stringResource(R.string.lib_offline_storage, songsLabel, downloadStorageMb)
                            LibrarySection.LOCAL -> songsLabel
                            LibrarySection.PLAYLISTS -> ""
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(top = 4.dp, bottom = 128.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "track_actions_header", contentType = "toolbar") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = headerTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = headerSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (section == LibrarySection.DOWNLOADS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Box {
                                        FilledTonalIconButton(
                                            onClick = { showTrackSortMenu = true },
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                                contentDescription = stringResource(R.string.common_sort),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (showTrackSortMenu) {
                                            com.example.tsuki.ui.components.TsukiSelectSheet(
                                                title = stringResource(R.string.common_sort),
                                                options = listOf(
                                                    com.example.tsuki.ui.components.TsukiSelectOption(
                                                        label = stringResource(R.string.pld_sort_recent),
                                                        selected = trackSort == LibraryTrackSort.ORIGINAL,
                                                        onClick = { trackSort = LibraryTrackSort.ORIGINAL }
                                                    ),
                                                    com.example.tsuki.ui.components.TsukiSelectOption(
                                                        label = stringResource(R.string.pld_sort_title),
                                                        selected = trackSort == LibraryTrackSort.TITLE,
                                                        onClick = { trackSort = LibraryTrackSort.TITLE }
                                                    ),
                                                    com.example.tsuki.ui.components.TsukiSelectOption(
                                                        label = stringResource(R.string.pld_sort_artist),
                                                        selected = trackSort == LibraryTrackSort.ARTIST,
                                                        onClick = { trackSort = LibraryTrackSort.ARTIST }
                                                    )
                                                ),
                                                onDismiss = { showTrackSortMenu = false }
                                            )
                                        }
                                    }

                                    FilledTonalIconButton(
                                        onClick = {
                                            if (filteredTracks.isNotEmpty()) {
                                                onTrackClick(filteredTracks.first(), filteredTracks)
                                            }
                                        },
                                        enabled = filteredTracks.isNotEmpty(),
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(R.string.common_play),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            if (filteredTracks.isNotEmpty()) {
                                                val shuffled = filteredTracks.shuffled()
                                                onTrackClick(shuffled.first(), shuffled)
                                            }
                                        },
                                        enabled = filteredTracks.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.common_shuffle))
                                    }
                                }
                            }

                            if (filteredTracks.isEmpty() && searchQuery.isNotBlank()) {
                                item(key = "search_empty") {
                                    Text(
                                        text = stringResource(R.string.lib_search_empty, searchQuery.trim()),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 32.dp)
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredTracks,
                                    key = { index, track -> "${track.id}_$index" },
                                    contentType = { _, _ -> "track_item" }
                                ) { _, track ->
                                    TrackListItem(
                                        track = track,
                                        onClick = { onTrackClick(track, filteredTracks) },
                                        onMoreClick = { selectedTrackForPlaylist = track }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCreatePlaylistDialog) {
            com.example.tsuki.ui.components.TsukiInputSheet(
                title = stringResource(R.string.lib_new_playlist),
                value = newPlaylistName,
                onValueChange = { newPlaylistName = it },
                label = stringResource(R.string.lib_playlist_name),
                confirmLabel = stringResource(R.string.common_create),
                cancelLabel = stringResource(R.string.common_cancel),
                confirmEnabled = newPlaylistName.isNotBlank(),
                onDismiss = {
                    showCreatePlaylistDialog = false
                    newPlaylistName = ""
                },
                onConfirm = {
                    val name = newPlaylistName.trim()
                    if (name.isNotBlank()) {
                        scope.launch {
                            playlistManager.createPlaylist(name, emptyList())
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                        }
                    }
                }
            )
        }

        playlistToRename?.let { target ->
            com.example.tsuki.ui.components.TsukiInputSheet(
                title = stringResource(R.string.pld_rename_title),
                value = renamePlaylistName,
                onValueChange = { renamePlaylistName = it },
                label = stringResource(R.string.lib_playlist_name),
                confirmLabel = stringResource(R.string.common_save),
                cancelLabel = stringResource(R.string.common_cancel),
                confirmEnabled = renamePlaylistName.isNotBlank(),
                onDismiss = {
                    playlistToRename = null
                    renamePlaylistName = ""
                },
                onConfirm = {
                    val trimmed = renamePlaylistName.trim()
                    if (trimmed.isNotBlank()) {
                        scope.launch {
                            playlistManager.renamePlaylist(target.id, trimmed)
                            playlistToRename = null
                            renamePlaylistName = ""
                        }
                    }
                }
            )
        }

        playlistToDelete?.let { target ->
            com.example.tsuki.ui.components.TsukiConfirmSheet(
                title = stringResource(R.string.lib_delete_playlist),
                message = stringResource(R.string.lib_delete_confirm, target.name),
                confirmLabel = stringResource(R.string.common_delete),
                cancelLabel = stringResource(R.string.common_cancel),
                destructive = true,
                onDismiss = { playlistToDelete = null },
                onConfirm = {
                    scope.launch {
                        playlistManager.deletePlaylist(target.id)
                        playlistToDelete = null
                    }
                }
            )
        }

        selectedPlaylistForDetail?.let { pl ->
            PlaylistDetailScreen(
                playlist = pl,
                innerTubeClient = TSukiInnerTubeClient.getInstance(),
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId,
                playerController = playerController,
                onTrackClick = { track -> onTrackClick(track, listOf(track)) },
                onExpandPlayer = onExpandPlayer,
                onBack = { selectedPlaylistForDetail = null },
                initialTracks = if (pl.id.startsWith("mood:")) selectedMoodTracks else null
            )
        }

        selectedTrackForPlaylist?.let { track ->
            AddToPlaylistSheet(
                track = track,
                onDismiss = { selectedTrackForPlaylist = null },
                onTag = {
                    tagTrackTarget = selectedTrackForPlaylist
                    selectedTrackForPlaylist = null
                }
            )
        }

        tagTrackTarget?.let { track ->
            TagSongSheet(track = track, onDismiss = { tagTrackTarget = null })
        }
    }
}

@Composable
private fun LibrarySectionTile(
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
private fun LibraryCompactTab(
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
private fun LibraryPlaylistGridCard(
    playlist: LocalPlaylistManager.PlaylistSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val (fallbackBg, fallbackFg) = rememberTonalAvatarColorPair(playlist.name)
    val coverModel = rememberPlaylistCoverModel(playlist.id.toString(), playlist.firstTrackThumbnail)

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
                    .clip(RoundedCornerShape(12.dp))
                    .background(fallbackBg),
                contentAlignment = Alignment.Center
            ) {
                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = fallbackFg,
                        modifier = Modifier.size(38.dp)
                    )
                }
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
private fun LibraryPlaylistListRow(
    playlist: LocalPlaylistManager.PlaylistSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val (fallbackBg, fallbackFg) = rememberTonalAvatarColorPair(playlist.name)
    val coverModel = rememberPlaylistCoverModel(playlist.id.toString(), playlist.firstTrackThumbnail)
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
                    .clip(RoundedCornerShape(thumbCorner.dp))
                    .background(fallbackBg),
                contentAlignment = Alignment.Center
            ) {
                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = fallbackFg,
                        modifier = Modifier.size(26.dp)
                    )
                }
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
private fun LibraryPlaylistOverflowMenu(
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
private fun LibrarySortMenuItem(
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
private fun LibraryEmptyState(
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
