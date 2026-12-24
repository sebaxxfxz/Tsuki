package com.example.tsuki.ui.screens

import com.example.tsuki.ui.components.heroTopBarScrim
import com.example.tsuki.ui.components.rememberHeroPalette
import com.example.tsuki.ui.components.SquirclePlayButton
import com.example.tsuki.ui.components.HeroTopScrim
import com.example.tsuki.ui.screens.playlist.PlaylistHeroFooter
import com.example.tsuki.ui.screens.playlist.PlaylistCoverCropDialog
import com.example.tsuki.ui.screens.playlist.PLAYLIST_HERO_ASPECT
import androidx.compose.ui.platform.LocalConfiguration
import com.example.tsuki.data.local.playlistPreviewArtworkCache
import com.example.tsuki.ui.components.playlistCoverRequest
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clipToBounds
import com.example.tsuki.ui.components.parallaxProgress
import com.example.tsuki.ui.components.parallaxHeaderImage
import com.example.tsuki.ui.components.parallaxTopBarTitle
import com.example.tsuki.ui.components.tsukiSharedArtwork
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.tsuki.ui.screens.playlist.PlaylistArtworkMosaic
import com.example.tsuki.ui.screens.playlist.resolvePlaylistMosaicUrls
import com.example.tsuki.ui.theme.tabularNums
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.AudioQualityPolicy
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.ShimmerTrackListRows
import com.example.tsuki.ui.components.TsukiConfirmSheet
import com.example.tsuki.ui.components.TsukiInputSheet
import com.example.tsuki.ui.components.TsukiSelectOption
import com.example.tsuki.ui.components.TsukiSelectSheet
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.viewmodels.PlaylistDetailViewModel
import com.example.tsuki.ui.viewmodels.PlaylistSort
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetailScreen(
    playlist: TSukiPlaylist,
    innerTubeClient: TSukiInnerTubeClient,
    cookie: String?,
    visitorData: String?,
    dataSyncId: String?,
    playerController: PlayerController?,
    onTrackClick: (MediaTrack) -> Unit,
    onExpandPlayer: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialTracks: List<MediaTrack>? = null,
    viewModel: PlaylistDetailViewModel = koinViewModel(key = "pl_${playlist.id}")
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val playerState = playerController?.uiState?.collectAsStateWithLifecycle()?.value
    val currentId = playerState?.currentTrack?.let { it.videoId ?: it.id }
    val localId = playlist.id.toLongOrNull()

    val syncedIds by viewModel.syncedIds.collectAsStateWithLifecycle()
    val dataSaverActive by AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()

    var retryKey by remember { mutableIntStateOf(0) }
    var query by remember(playlist.id) { mutableStateOf("") }
    var isSearchOpen by remember(playlist.id) { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    var sortMode by remember(playlist.id) { mutableStateOf(viewModel.savedSort(playlist.id)) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showDockMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showCoverPreview by remember { mutableStateOf(false) }
    var longPressedTrack by remember { mutableStateOf<MediaTrack?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<MediaTrack?>(null) }
    val listState = rememberLazyListState()

    val exportM3uLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) {
            viewModel.exportM3u(uri) { ok ->
                Toast.makeText(context, if (ok) context.getString(R.string.pld_exported_m3u) else context.getString(R.string.pld_export_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            viewModel.exportCsv(uri) { ok ->
                Toast.makeText(context, if (ok) context.getString(R.string.pld_exported_csv) else context.getString(R.string.pld_export_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            viewModel.pickCustomCover(uri) {
                Toast.makeText(context, context.getString(R.string.pld_cover_save_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(playlist.id) { viewModel.loadCover(playlist.id) }
    LaunchedEffect(playlist.id, retryKey) {
        viewModel.loadPlaylist(playlist, innerTubeClient, cookie, visitorData, dataSyncId, initialTracks)
    }

    val cachedPreview = if (localId != null && state.isLoading && state.tracks.isEmpty()) playlistPreviewArtworkCache[playlist.id] else null
    val coverUrl = if (localId != null && (state.tracks.isNotEmpty() || cachedPreview != null)) null else playlist.thumbnailUrl
    val mosaicUrls = remember(state.coverFile, coverUrl, state.tracks, cachedPreview) {
        val artwork = cachedPreview ?: state.tracks.take(if (localId != null) 4 else 1).map { it.artworkUrl }
        resolvePlaylistMosaicUrls(state.coverFile != null, coverUrl, artwork)
    }
    val remoteCoverModel = rememberHiResImageModel(mosaicUrls.singleOrNull())
    val customCoverModel = remember(state.coverFile, state.coverVersion) {
        state.coverFile?.let { playlistCoverRequest(context, it, state.coverVersion) }
    }
    val coverModel: Any? = customCoverModel ?: remoteCoverModel
    val autoOffline = localId != null && state.isLocalPlaylist && localId.toString() in syncedIds

    val palette = rememberHeroPalette(state.coverFile?.absolutePath ?: mosaicUrls.firstOrNull(), state.coverVersion)
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { launch { entrance.animateTo(1f, M3MotionTokens.expressiveDefault()) } }

    BackHandler(onBack = onBack)
    BackHandler(enabled = isSearchOpen) {
        query = ""
        isSearchOpen = false
    }

    val visibleTracks by remember(state.tracks, query, sortMode) {
        derivedStateOf { state.visibleTracks(query, sortMode) }
    }
    val totalDurationText by remember(state.tracks) {
        derivedStateOf { state.totalDurationText() }
    }
    val suggestions by remember {
        derivedStateOf { filterPlaylistSuggestions(state.suggestionPool, state.tracks.mapTo(HashSet()) { it.videoId ?: it.id }) }
    }
    val canReorder = state.isLocalPlaylist && localId != null && query.isBlank() && sortMode == PlaylistSort.RECENT && state.tracks.size > 1
    val trackIndexOffset = 2
    val itemKeys = remember(visibleTracks) { state.buildItemKeys(visibleTracks) }
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        val lid = localId ?: return@rememberReorderableLazyListState
        if (viewModel.reorderTrack(lid, from.index - trackIndexOffset, to.index - trackIndexOffset)) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val heroHeight = (LocalConfiguration.current.screenWidthDp / PLAYLIST_HERO_ASPECT).dp.coerceAtMost(560.dp)
    val headerHeightPx = with(LocalDensity.current) { heroHeight.toPx() }
    val showBar by remember(headerHeightPx) {
        derivedStateOf { listState.parallaxProgress(headerHeightPx) >= 0.65f }
    }

    fun startPlayback(list: List<MediaTrack>, startIndex: Int, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        if (playerController != null) {
            playerController.setShuffleInternal(shuffle)
            if (shuffle) {
                val safeStart = if (startIndex == 0 && list.size > 1) list.indices.random() else startIndex.coerceIn(0, list.lastIndex)
                val head = list[safeStart]
                val rest = list.toMutableList().apply { removeAt(safeStart) }.shuffled()
                playerController.playQueue(listOf(head) + rest, 0, false, queueTitle = playlist.title)
            } else {
                playerController.playQueue(list, startIndex.coerceIn(0, list.lastIndex), false, queueTitle = playlist.title)
            }
            onExpandPlayer()
        } else {
            onTrackClick(list[startIndex.coerceIn(0, list.lastIndex)])
        }
    }

    fun sharePlaylist() {
        val url = if (state.isLocalPlaylist || playlist.id == "LM") "" else "https://music.youtube.com/playlist?list=${playlist.id}"
        val text = if (url.isBlank()) state.displayTitle else "${state.displayTitle} $url"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.pld_share_chooser))) }
    }

    fun openInYtm() {
        if (state.isLocalPlaylist || playlist.id == "LM") return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/playlist?list=${playlist.id}"))) }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PullToRefreshBox(isRefreshing = state.isLoading, onRefresh = { retryKey++ }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 150.dp)) {
                item(key = "hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight)
                            .clipToBounds()
                            .graphicsLayer { alpha = entrance.value }
                            .m3ExpressiveClickable(onClick = { showCoverPreview = true })
                    ) {
                        PlaylistArtworkMosaic(
                            coverModel = coverModel,
                            mosaicUrls = mosaicUrls,
                            shape = RectangleShape,
                            modifier = Modifier.fillMaxSize().tsukiSharedArtwork(playlist.id).parallaxHeaderImage(listState)
                        )
                        HeroTopScrim()
                        val source = stringResource(if (state.isLocalPlaylist) R.string.music_source_local_playlist else R.string.music_source_ytm)
                        val autoBadge = if (autoOffline) " • " + stringResource(R.string.pld_auto_offline) else ""
                        val meta = if (state.tracks.isEmpty()) "" else listOf(
                            pluralStringResource(R.plurals.songs_count, state.tracks.size, state.tracks.size),
                            totalDurationText,
                            if (state.isLocalPlaylist) "" else playlist.subtitle
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                        PlaylistHeroFooter(
                            eyebrow = source + autoBadge,
                            title = state.displayTitle.ifBlank { playlist.title },
                            meta = meta,
                            palette = palette,
                            playEnabled = state.tracks.isNotEmpty(),
                            onPlay = { startPlayback(state.visibleTracks("", sortMode), 0, shuffle = false) },
                            onShuffle = { startPlayback(state.tracks, 0, shuffle = true) }
                        )
                    }
                }
                item(key = "actions") {
                    Column(modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = entrance.value }) {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                            val wide = maxWidth >= 480.dp
                            Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                val allDownloaded = remember(state.tracks, state.isBatchDownloading) { viewModel.areAllTracksDownloaded(state.tracks) }
                                IconButton(
                                    onClick = {
                                        if (allDownloaded) {
                                            Toast.makeText(context, context.getString(R.string.pld_all_downloaded), Toast.LENGTH_SHORT).show()
                                        } else {
                                            viewModel.toggleBatchDownload(
                                                onStarted = { Toast.makeText(context, context.getString(R.string.pld_downloading_all), Toast.LENGTH_SHORT).show() },
                                                onCompleted = { ok, fail ->
                                                    val msg = if (fail > 0) context.getString(R.string.pld_batch_done, ok, fail) else context.getString(R.string.pld_batch_done_ok, ok)
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    },
                                    enabled = state.tracks.isNotEmpty(),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    if (state.isBatchDownloading) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                            contentDescription = if (allDownloaded) stringResource(R.string.pld_playlist_downloaded) else stringResource(R.string.pld_download_playlist),
                                            tint = if (allDownloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (state.isLocalPlaylist && localId != null) {
                                    val autoLabel = stringResource(R.string.pld_auto_offline)
                                    Surface(
                                        checked = autoOffline,
                                        onCheckedChange = { viewModel.setAutoOffline(localId, it) },
                                        shape = CircleShape,
                                        color = if (autoOffline) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                        contentColor = if (autoOffline) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.heightIn(min = 40.dp).widthIn(min = 48.dp).semantics { contentDescription = autoLabel }
                                    ) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                                            Icon(Icons.Rounded.OfflinePin, contentDescription = null, modifier = Modifier.size(20.dp))
                                            if (wide) Text(autoLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        }
                                    }
                                }
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                    if (state.tracks.size >= 5 || (state.tracks.size > 1 && (state.isLocalPlaylist || sortMode != PlaylistSort.RECENT))) {
                                        val sortLabel = stringResource(
                                            when (sortMode) {
                                                PlaylistSort.RECENT -> if (state.isLocalPlaylist) R.string.pld_sort_manual else R.string.pld_sort_short_recent
                                                PlaylistSort.TITLE -> R.string.pld_sort_short_title
                                                PlaylistSort.ARTIST -> R.string.pld_sort_artist
                                                PlaylistSort.DURATION -> R.string.pld_sort_duration
                                            }
                                        )
                                        TextButton(onClick = { showSortMenu = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                            Text("$sortLabel ▾", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                if (state.tracks.size >= 5) {
                                    IconButton(
                                        onClick = {
                                            if (isSearchOpen) query = "" else focusSearch = true
                                            isSearchOpen = !isSearchOpen
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.pld_search_hint), tint = if (isSearchOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { showDockMenu = true }, enabled = state.isLocalPlaylist || state.tracks.isNotEmpty(), modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.common_more_options))
                                }
                            }
                        }
                        AnimatedVisibility(visible = isSearchOpen && (state.tracks.size >= 5 || query.isNotEmpty())) {
                            val focusRequester = remember { FocusRequester() }
                            LaunchedEffect(Unit) {
                                if (focusSearch) {
                                    focusRequester.requestFocus()
                                    focusSearch = false
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).heightIn(min = 48.dp)
                            ) {
                                Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BasicTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                        decorationBox = { field ->
                                            Box {
                                                if (query.isEmpty()) {
                                                    Text(stringResource(R.string.pld_search_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                                }
                                                field()
                                            }
                                        }
                                    )
                                    Text("${visibleTracks.size}/${state.tracks.size}", style = MaterialTheme.typography.labelMedium.tabularNums(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    IconButton(onClick = { query = ""; isSearchOpen = false }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.pld_close_search), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (state.batchProgressText.isNotBlank()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                                Text(
                                    text = stringResource(R.string.pld_downloading_progress, state.batchProgressText),
                                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                when {
                    state.isLoading -> item(key = "loading") { ShimmerTrackListRows(modifier = Modifier.fillMaxWidth().padding(32.dp)) }
                    state.loadFailed -> item(key = "error") {
                        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(stringResource(R.string.pld_load_failed), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { retryKey++ }) { Text(stringResource(R.string.common_retry)) }
                        }
                    }
                    state.tracks.isEmpty() -> item(key = "empty") {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.pld_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    visibleTracks.isEmpty() -> item(key = "noresults") {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.home_no_results, query), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> itemsIndexed(visibleTracks, key = { index, _ -> itemKeys.getOrElse(index) { "track_$index" } }) { index, track ->
                        val itemKey = itemKeys.getOrElse(index) { "${track.videoId ?: track.id}_$index" }
                        val trackKey = track.videoId ?: track.id
                        ReorderableItem(reorderableState, key = itemKey) { isDragging ->
                            PlaylistDetailTrackRow(
                                track = track,
                                itemKey = itemKey,
                                isCurrent = currentId != null && currentId == trackKey,
                                isDragging = isDragging,
                                trackNumber = index + 1,
                                isPlaying = playerState?.isPlaying == true,
                                isLocalPlaylist = state.isLocalPlaylist,
                                canReorder = canReorder,
                                isDownloaded = remember(trackKey, state.isBatchDownloading) { viewModel.isTrackDownloaded(trackKey) },
                                onSwipeAction = {
                                    if (state.isLocalPlaylist && localId != null) {
                                        pendingDeleteTrack = track
                                    } else {
                                        playerController?.addToQueue(track)
                                        Toast.makeText(context, context.getString(R.string.pld_added), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onClick = { startPlayback(visibleTracks, index, shuffle = false) },
                                onLongClick = { longPressedTrack = track },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
                if (state.isLocalPlaylist && localId != null && query.isBlank() && state.tracks.isNotEmpty() && !state.isLoading && isOnline && !dataSaverActive) {
                    item(key = "suggestions_header") {
                        LaunchedEffect(Unit) { viewModel.loadSuggestions(cookie, visitorData, dataSyncId) }
                        PlaylistSuggestionsHeader(
                            isLoading = state.isLoadingSuggestions,
                            onRefresh = { viewModel.loadSuggestions(cookie, visitorData, dataSyncId, force = true) }
                        )
                    }
                    items(suggestions, key = { "suggestion_${it.videoId ?: it.id}" }) { suggestion ->
                        PlaylistSuggestionRow(
                            track = suggestion,
                            onClick = { startPlayback(listOf(suggestion), 0) },
                            onAdd = {
                                viewModel.addSuggestion(localId, suggestion) {
                                    Toast.makeText(context, context.getString(R.string.pld_suggestion_added), Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        Surface(color = Color.Transparent, modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().heroTopBarScrim(listState, heroHeight, palette)) {
            Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = CircleShape, color = if (showBar) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                AnimatedVisibility(visible = showBar, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.parallaxTopBarTitle(listState, heroHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaylistArtworkMosaic(coverModel = coverModel, mosaicUrls = mosaicUrls, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(36.dp), tilePx = 96)
                        Column(Modifier.weight(1f)) {
                            Text(state.displayTitle.ifBlank { playlist.title }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (state.tracks.isEmpty()) stringResource(R.string.pld_playlist_word) else pluralStringResource(R.plurals.songs_count, state.tracks.size, state.tracks.size), style = MaterialTheme.typography.labelSmall.tabularNums(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SquirclePlayButton(
                            size = 40.dp,
                            corner = 14.dp,
                            iconSize = 22.dp,
                            enabled = state.tracks.isNotEmpty(),
                            onClick = { startPlayback(state.tracks, 0, shuffle = false) }
                        )
                    }
                }
            }
        }

        if (showSortMenu) {
            TsukiSelectSheet(
                title = stringResource(R.string.common_sort),
                options = PlaylistSort.entries.map { mode ->
                    TsukiSelectOption(stringResource(if (mode == PlaylistSort.RECENT && state.isLocalPlaylist) R.string.pld_sort_manual else mode.labelRes), sortMode == mode) {
                        sortMode = mode
                        viewModel.saveSort(playlist.id, mode)
                    }
                },
                onDismiss = { showSortMenu = false }
            )
        }

        if (showDockMenu) {
            PlaylistDockMenuSheet(
                displayTitle = state.displayTitle.ifBlank { playlist.title },
                hasCustomCover = state.coverFile != null,
                isLocalPlaylist = state.isLocalPlaylist,
                showOpenInYtm = !state.isLocalPlaylist && playlist.id != "LM" && !playlist.id.startsWith("mood:"),
                onDismiss = { showDockMenu = false },
                onStartRadio = {
                    showDockMenu = false
                    state.tracks.firstOrNull()?.let { first ->
                        if (!isOnline) {
                            Toast.makeText(context, context.getString(R.string.common_no_connection), Toast.LENGTH_SHORT).show()
                        } else {
                            playerController?.playWithRadio(first, false)
                            onExpandPlayer()
                            Toast.makeText(context, context.getString(R.string.pld_starting_radio), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onAddAllToQueue = {
                    showDockMenu = false
                    state.tracks.forEach { playerController?.addToQueue(it) }
                    Toast.makeText(context, context.getString(R.string.pld_added_count, context.resources.getQuantityString(R.plurals.songs_count, state.tracks.size, state.tracks.size)), Toast.LENGTH_SHORT).show()
                },
                onShare = { showDockMenu = false; sharePlaylist() },
                onExportM3u = { showDockMenu = false; exportM3uLauncher.launch("${state.displayTitle}.m3u") },
                onExportCsv = { showDockMenu = false; exportCsvLauncher.launch("${state.displayTitle}.csv") },
                onChangeCover = { showDockMenu = false; pickCover.launch("image/*") },
                onReframeCover = {
                    showDockMenu = false
                    viewModel.reframeCustomCover(playlist.id) {
                        Toast.makeText(context, context.getString(R.string.pld_cover_save_failed), Toast.LENGTH_SHORT).show()
                    }
                },
                onRemoveCover = {
                    showDockMenu = false
                    viewModel.removeCustomCover { Toast.makeText(context, context.getString(R.string.pld_cover_reset), Toast.LENGTH_SHORT).show() }
                },
                onOpenInYtm = { showDockMenu = false; openInYtm() },
                onRename = { showDockMenu = false; renameText = state.displayTitle; showRename = true },
                onDelete = { showDockMenu = false; showDeleteConfirm = true }
            )
        }

        state.cropSource?.let { source ->
            PlaylistCoverCropDialog(
                source = source,
                onConfirm = { crop ->
                    viewModel.saveCustomCover(playlist.id, crop) { ok ->
                        Toast.makeText(context, context.getString(if (ok) R.string.pld_cover_updated else R.string.pld_cover_save_failed), Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = viewModel::cancelCrop
            )
        }

        if (showCoverPreview) {
            PlaylistCoverPreviewDialog(coverModel = coverModel, mosaicUrls = mosaicUrls, onDismiss = { showCoverPreview = false })
        }

        longPressedTrack?.let { sheetTrack ->
            val sheetKey = sheetTrack.videoId ?: sheetTrack.id
            PlaylistTrackActionsSheet(
                track = sheetTrack,
                isDownloaded = viewModel.isTrackDownloaded(sheetKey),
                onDismiss = { longPressedTrack = null },
                onStartRadio = {
                    longPressedTrack = null
                    if (!isOnline) {
                        Toast.makeText(context, context.getString(R.string.common_no_connection), Toast.LENGTH_SHORT).show()
                    } else {
                        playerController?.playWithRadio(sheetTrack, false)
                        onExpandPlayer()
                        Toast.makeText(context, context.getString(R.string.pld_starting_radio_artist, sheetTrack.artist), Toast.LENGTH_SHORT).show()
                    }
                },
                onPlayNext = {
                    longPressedTrack = null
                    playerController?.playNext(sheetTrack)
                    Toast.makeText(context, context.getString(R.string.pld_will_play_next), Toast.LENGTH_SHORT).show()
                },
                onAddToQueue = {
                    longPressedTrack = null
                    playerController?.addToQueue(sheetTrack)
                    Toast.makeText(context, context.getString(R.string.pld_added), Toast.LENGTH_SHORT).show()
                },
                onToggleFavorite = {
                    longPressedTrack = null
                    viewModel.toggleFavorite(sheetTrack) { added ->
                        Toast.makeText(context, context.getString(if (added) R.string.pld_added_like else R.string.pld_removed_like), Toast.LENGTH_SHORT).show()
                    }
                },
                onToggleDownload = {
                    longPressedTrack = null
                    val started = viewModel.toggleTrackDownload(sheetTrack)
                    Toast.makeText(context, context.getString(if (started) R.string.pld_downloading_track else R.string.pld_track_removed_dl), Toast.LENGTH_SHORT).show()
                }
            )
        }

        pendingDeleteTrack?.let { trackToDelete ->
            TsukiConfirmSheet(
                title = stringResource(R.string.pld_remove_title),
                message = stringResource(R.string.pld_remove_confirm, trackToDelete.title),
                confirmLabel = stringResource(R.string.common_delete),
                cancelLabel = stringResource(R.string.common_cancel),
                destructive = true,
                onDismiss = { pendingDeleteTrack = null },
                onConfirm = {
                    pendingDeleteTrack = null
                    localId?.let { lid ->
                        viewModel.removeTrack(lid, trackToDelete) {
                            Toast.makeText(context, context.getString(R.string.pld_track_removed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }

        if (showRename) {
            TsukiInputSheet(
                title = stringResource(R.string.pld_rename_title),
                value = renameText,
                onValueChange = { renameText = it },
                label = stringResource(R.string.lib_playlist_name),
                confirmLabel = stringResource(R.string.common_save),
                cancelLabel = stringResource(R.string.common_cancel),
                confirmEnabled = renameText.isNotBlank(),
                onDismiss = { showRename = false },
                onConfirm = {
                    localId?.let { viewModel.renamePlaylist(it, renameText) }
                    showRename = false
                }
            )
        }

        if (showDeleteConfirm) {
            TsukiConfirmSheet(
                title = stringResource(R.string.lib_delete_playlist),
                message = stringResource(R.string.pld_delete_confirm, state.displayTitle),
                confirmLabel = stringResource(R.string.common_delete),
                cancelLabel = stringResource(R.string.common_cancel),
                destructive = true,
                onDismiss = { showDeleteConfirm = false },
                onConfirm = {
                    showDeleteConfirm = false
                    localId?.let { lid ->
                        viewModel.deletePlaylist(lid) {
                            Toast.makeText(context, context.getString(R.string.pld_deleted), Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    }
                }
            )
        }
    }
}
