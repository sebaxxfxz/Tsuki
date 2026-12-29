package com.example.tsuki.ui.screens

import com.example.tsuki.ui.components.EqualizerBars
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import com.example.tsuki.ui.components.artist.ArtistAboutSection
import com.example.tsuki.ui.components.artist.ArtistHeroHeight
import com.example.tsuki.ui.components.artist.ArtistLatestRelease
import com.example.tsuki.ui.components.artist.latestArtistRelease
import com.example.tsuki.ui.components.artist.ArtistTopSongRow
import com.example.tsuki.ui.components.artist.SimilarArtistsSection
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.ui.player.rememberReducedMotion
import com.example.tsuki.ui.components.heroTopBarScrim
import com.example.tsuki.ui.components.rememberHeroPalette
import com.example.tsuki.ui.components.SquirclePlayButton
import com.example.tsuki.ui.components.HeroTopScrim
import com.example.tsuki.ui.components.HeroPalette
import com.example.tsuki.ui.components.EditorialHeroFooter
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.draw.clipToBounds
import com.example.tsuki.ui.components.parallaxProgress
import com.example.tsuki.ui.components.parallaxHeaderImage
import com.example.tsuki.ui.components.parallaxTopBarTitle
import com.example.tsuki.ui.components.parallaxTopBarScrim
import com.example.tsuki.ui.components.tsukiSharedArtwork
import com.example.tsuki.ui.components.m3ContentReveal
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.artist.ArtistError
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.AlbumDetail
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.TrackListItem
import com.example.tsuki.ui.components.artist.ArtistDiscographySection
import com.example.tsuki.ui.components.artist.ArtistEmptyState
import com.example.tsuki.ui.components.artist.ArtistErrorState
import com.example.tsuki.ui.components.artist.ArtistHero
import com.example.tsuki.ui.components.artist.ArtistLoadingSkeleton
import com.example.tsuki.ui.components.artist.ArtistOfflineState
import com.example.tsuki.ui.components.artist.ArtistSectionHeader
import com.example.tsuki.ui.components.artist.buildArtistDiscographyGroups
import com.example.tsuki.ui.components.rememberListImageModel
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.viewmodels.ArtistViewModel
import com.example.tsuki.ui.player.CanvasArtworkPlayer
import com.example.tsuki.ui.player.canvas.rememberAlbumCanvasUrls
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import com.example.tsuki.ui.theme.LocalThumbCornerDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun BrowseDetailTopBar(
    title: String,
    onBack: () -> Unit,
    listState: LazyListState? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.parallaxTopBarTitle(listState, 300.dp)
        )
    }
}

private fun playDetailTrack(
    context: android.content.Context,
    playerController: PlayerController?,
    track: MediaTrack,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit
) {
    if (!isOnline) {
        android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    if (playerController != null) {
        playerController.playWithRadio(track, false)
        onExpandPlayer()
    }
}

private fun playDetailAll(
    context: android.content.Context,
    playerController: PlayerController?,
    tracks: List<MediaTrack>,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    queueTitle: String? = null
) {
    if (tracks.isEmpty()) return
    if (!isOnline) {
        android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    if (playerController != null) {
        playerController.playQueue(tracks, 0, false, queueTitle = queueTitle)
        onExpandPlayer()
    }
}

@Composable
private fun rememberHeaderCanvasPlaying(listState: LazyListState?): Boolean {
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val isHeaderVisible by remember(listState) {
        derivedStateOf { listState == null || listState.firstVisibleItemIndex == 0 }
    }
    return isHeaderVisible && lifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
}

@Composable
private fun BrowseDetailHeader(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    circular: Boolean,
    tracks: List<MediaTrack>,
    playerController: PlayerController?,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    canvasUrls: Pair<String?, String?>? = null,
    sharedKey: String? = null,
    listState: LazyListState? = null
) {
    val context = LocalContext.current
    val thumbCorner = LocalThumbCornerDp.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isPortrait = configuration.screenWidthDp < configuration.screenHeightDp

    if (isPortrait) {
        val entrance = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            launch { entrance.animateTo(1f, M3MotionTokens.expressiveDefault()) }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clipToBounds()
                .graphicsLayer { alpha = entrance.value }
        ) {
            Box(modifier = Modifier.fillMaxSize().tsukiSharedArtwork(sharedKey).parallaxHeaderImage(listState)) {
                AsyncImage(
                    model = rememberHiResImageModel(artworkUrl),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (canvasUrls != null && (canvasUrls.first != null || canvasUrls.second != null)) {
                    CanvasArtworkPlayer(
                        primaryUrl = canvasUrls.first,
                        fallbackUrl = canvasUrls.second,
                        isPlaying = rememberHeaderCanvasPlaying(listState),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                                0.35f to Color.Transparent,
                                0.65f to Color.Transparent,
                                1.0f to MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { playDetailAll(context, playerController, tracks, isOnline, onExpandPlayer, queueTitle = title) },
                    enabled = tracks.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_play))
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = if (circular) CircleShape else RoundedCornerShape(thumbCorner.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
                modifier = Modifier.size(280.dp).tsukiSharedArtwork(sharedKey)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = rememberHiResImageModel(artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (canvasUrls != null && (canvasUrls.first != null || canvasUrls.second != null)) {
                        CanvasArtworkPlayer(
                            primaryUrl = canvasUrls.first,
                            fallbackUrl = canvasUrls.second,
                            isPlaying = rememberHeaderCanvasPlaying(listState),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
            Spacer(Modifier.width(24.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.height(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { playDetailAll(context, playerController, tracks, isOnline, onExpandPlayer, queueTitle = title) },
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier.height(48.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.common_play))
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.browseDetailTrackList(
    tracks: List<MediaTrack>,
    playerController: PlayerController?,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    onTrackMore: (MediaTrack) -> Unit
) {
    itemsIndexed(tracks, key = { i, track -> "browse_detail_${track.id}_$i" }) { index, track ->
        val context = LocalContext.current
        TrackListItem(
            track = track,
            onClick = {
                if (!isOnline) {
                    android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
                    return@TrackListItem
                }
                if (playerController != null) {
                    playerController.playQueue(tracks, index, false)
                    onExpandPlayer()
                }
            },
            onMoreClick = { onTrackMore(track) }
        )
    }
}

@Composable
fun AlbumDetailScreen(
    browseId: String,
    initial: MusicAlbumItem?,
    cookie: String?,
    visitorData: String?,
    dataSyncId: String?,
    playerController: PlayerController?,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    onBack: () -> Unit,
    onTrackMore: (MediaTrack) -> Unit,
    onInvalid: () -> Unit
) {
    val innerTube = remember { com.example.tsuki.di.koinGet<TSukiInnerTubeClient>() }
    var detail by remember(browseId) { mutableStateOf<AlbumDetail?>(null) }
    var isLoading by remember(browseId) { mutableStateOf(true) }
    BackHandler(onBack = onBack)
    LaunchedEffect(browseId) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val album = innerTube.fetchAlbumTracks(browseId, visitorData, cookie)
            if (album != null) album
            else {
                val tracks = innerTube.fetchPlaylistTracks(browseId, cookie ?: "", visitorData, dataSyncId)
                if (tracks.isEmpty()) null
                else AlbumDetail(
                    header = initial?.copy(browseId = browseId)
                        ?: MusicAlbumItem(browseId, "", "", null, emptyList(), tracks.size),
                    tracks = tracks
                )
            }
        }
        detail = loaded
        isLoading = false
        if (loaded == null) onInvalid()
    }
    val listState = rememberLazyListState()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isPortrait = configuration.screenWidthDp < configuration.screenHeightDp
    val context = LocalContext.current
    val playerState = playerController?.uiState?.collectAsStateWithLifecycle()?.value
    val currentId = playerState?.currentTrack?.let { it.videoId ?: it.id }
    val palette = rememberHeroPalette(detail?.header?.thumbnails?.lastOrNull())
    val headerHeightPx = with(LocalDensity.current) { 360.dp.toPx() }
    val showBar by remember(headerHeightPx) {
        derivedStateOf { listState.parallaxProgress(headerHeightPx) >= 0.65f }
    }
    val overlayBar = isPortrait && detail != null && !isLoading
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!overlayBar) BrowseDetailTopBar(title = detail?.header?.title ?: "", onBack = onBack)
            val loaded = detail
            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                loaded != null -> {
                    val header = loaded.header
                    val tracks = loaded.tracks
                    val albumArtist = header.artist.ifBlank { tracks.firstOrNull()?.artist ?: "" }
                    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
                    val albumCanvasUrls = if (!dataSaver) {
                        rememberAlbumCanvasUrls(
                            albumKey = browseId,
                            albumTitle = header.title,
                            artist = albumArtist
                        )
                    } else null
                    val count = header.trackCount ?: tracks.size
                    val minutes = tracks.sumOf { it.effectiveDurationSeconds.toLong() } / 60
                    val meta = listOfNotNull(
                        albumArtist.takeIf { it.isNotBlank() },
                        header.year?.toString(),
                        pluralStringResource(R.plurals.songs_count, count, count),
                        when {
                            minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"
                            minutes > 0 -> "$minutes min"
                            else -> null
                        }
                    ).joinToString(" · ")
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                        modifier = Modifier.fillMaxSize().m3ContentReveal()
                    ) {
                        item(key = "album_header") {
                            if (isPortrait) {
                                AlbumHero(
                                    title = header.title,
                                    meta = meta,
                                    artworkUrl = header.thumbnails.lastOrNull(),
                                    canvasUrls = albumCanvasUrls,
                                    sharedKey = browseId,
                                    listState = listState,
                                    palette = palette,
                                    playEnabled = tracks.isNotEmpty(),
                                    onPlay = { playDetailAll(context, playerController, tracks, isOnline, onExpandPlayer, queueTitle = header.title) }
                                )
                            } else {
                                BrowseDetailHeader(
                                    title = header.title,
                                    subtitle = meta,
                                    artworkUrl = header.thumbnails.lastOrNull(),
                                    circular = false,
                                    tracks = tracks,
                                    playerController = playerController,
                                    isOnline = isOnline,
                                    onExpandPlayer = onExpandPlayer,
                                    canvasUrls = albumCanvasUrls,
                                    sharedKey = browseId,
                                    listState = listState
                                )
                            }
                        }
                        item(key = "album_actions") {
                            FilledTonalButton(
                                onClick = { playDetailAll(context, playerController, tracks.shuffled(), isOnline, onExpandPlayer, queueTitle = header.title) },
                                enabled = tracks.isNotEmpty(),
                                shape = CircleShape,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.common_shuffle))
                            }
                        }
                        itemsIndexed(tracks, key = { i, track -> "album_${track.id}_$i" }) { index, track ->
                            AlbumTrackRow(
                                track = track,
                                number = index + 1,
                                showArtist = track.artist != albumArtist,
                                isCurrent = currentId != null && currentId == (track.videoId ?: track.id),
                                isPlaying = playerState?.isPlaying == true,
                                onClick = {
                                    if (!isOnline) {
                                        android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
                                    } else if (playerController != null) {
                                        playerController.playQueue(tracks, index, false)
                                        onExpandPlayer()
                                    }
                                },
                                onMore = { onTrackMore(track) }
                            )
                        }
                    }
                }
            }
        }
        if (overlayBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heroTopBarScrim(listState, 360.dp, palette)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(shape = CircleShape, color = if (showBar) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                }
                if (showBar) {
                    Text(
                        detail?.header?.title.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).parallaxTopBarTitle(listState, 360.dp)
                    )
                    SquirclePlayButton(
                        size = 40.dp,
                        corner = 14.dp,
                        iconSize = 22.dp,
                        enabled = !detail?.tracks.isNullOrEmpty(),
                        onClick = { playDetailAll(context, playerController, detail?.tracks.orEmpty(), isOnline, onExpandPlayer, queueTitle = detail?.header?.title) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumHero(
    title: String,
    meta: String,
    artworkUrl: String?,
    canvasUrls: Pair<String?, String?>?,
    sharedKey: String,
    listState: LazyListState,
    palette: HeroPalette,
    playEnabled: Boolean,
    onPlay: () -> Unit
) {
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, M3MotionTokens.expressiveDefault()) }
    Box(modifier = Modifier.fillMaxWidth().height(360.dp).clipToBounds().graphicsLayer { alpha = entrance.value }) {
        Box(modifier = Modifier.fillMaxSize().tsukiSharedArtwork(sharedKey).parallaxHeaderImage(listState)) {
            AsyncImage(
                model = rememberHiResImageModel(artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (canvasUrls != null && (canvasUrls.first != null || canvasUrls.second != null)) {
                CanvasArtworkPlayer(
                    primaryUrl = canvasUrls.first,
                    fallbackUrl = canvasUrls.second,
                    isPlaying = rememberHeaderCanvasPlaying(listState),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        HeroTopScrim()
        EditorialHeroFooter(
            eyebrow = stringResource(R.string.eyebrow_album),
            title = title,
            meta = meta,
            palette = palette,
            playEnabled = playEnabled,
            onPlay = onPlay
        )
    }
}

@Composable
private fun AlbumTrackRow(
    track: MediaTrack,
    number: Int,
    showArtist: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val reducedMotion = rememberReducedMotion()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                EqualizerBars(animate = isPlaying && !reducedMotion, color = accent, label = stringResource(R.string.pld_now_playing))
            } else {
                Text(
                    number.toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showArtist) {
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        track.durationText?.let {
            Text(it, style = MaterialTheme.typography.labelMedium.tabularNums(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.common_more_options))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistDetailScreen(
    browseId: String,
    cookie: String?,
    visitorData: String?,
    playerController: PlayerController?,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    onBack: () -> Unit,
    onAlbumClick: (MusicAlbumItem) -> Unit,
    onTrackMore: (MediaTrack) -> Unit,
    onInvalid: () -> Unit,
    onOpenChannel: ((String, String?, String?, String?) -> Unit)? = null,
    onArtistClick: ((String) -> Unit)? = null
) {
    val viewModel: ArtistViewModel = org.koin.compose.viewmodel.koinViewModel(key = "artist_$browseId")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val effectiveOnline = isOnline && !uiState.isOffline

    BackHandler(onBack = onBack)
    LaunchedEffect(browseId) {
        viewModel.setArtistId(browseId)
    }

    val listState = rememberLazyListState()
    val headerHeightPx = with(LocalDensity.current) { ArtistHeroHeight.toPx() }
    val showBar by remember(headerHeightPx) {
        derivedStateOf { listState.parallaxProgress(headerHeightPx) >= 0.65f }
    }
    val barTitle = uiState.artist?.name.orEmpty()
    val palette = rememberHeroPalette(uiState.artist?.avatarUrl, accentHex = uiState.editorial?.accentColorHex)
    val playerState = playerController?.uiState?.collectAsStateWithLifecycle()?.value
    val currentTrackId = playerState?.currentTrack?.let { it.videoId ?: it.id }
    val isPlaying = playerState?.isPlaying == true
    var songsExpanded by remember(browseId) { mutableStateOf(false) }
    val hasMotion = uiState.editorial?.motionVideoUrl != null || uiState.editorial?.motionFallbackUrl != null

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize()
        ) {
            val loaded = uiState.artist
            when {
                uiState.isLoading && loaded == null -> {
                    ArtistLoadingSkeleton()
                }
                loaded != null -> {
                    val discographyGroups = remember(loaded.releases) {
                        buildArtistDiscographyGroups(loaded.releases)
                    }
                    val songsHeaderTitle = loaded.topSongsSectionTitle
                        ?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.artist_section_songs)

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                        modifier = Modifier.fillMaxSize().m3ContentReveal()
                    ) {
                        item(key = "artist_hero") {
                            ArtistHero(
                                artist = loaded,
                                editorial = uiState.editorial,
                                showMotionVideo = uiState.showMotionVideo,
                                palette = palette,
                                isOnline = effectiveOnline,
                                scrollOffsetPx = {
                                    if (listState.firstVisibleItemIndex == 0) {
                                        listState.firstVisibleItemScrollOffset
                                    } else {
                                        Int.MAX_VALUE
                                    }
                                },
                                onPlay = {
                                    playDetailAll(
                                        context = context,
                                        playerController = playerController,
                                        tracks = loaded.topSongs,
                                        isOnline = effectiveOnline,
                                        onExpandPlayer = onExpandPlayer,
                                        queueTitle = loaded.name
                                    )
                                },
                                onShuffle = {
                                    if (loaded.topSongs.isEmpty()) return@ArtistHero
                                    if (!effectiveOnline) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.common_no_connection),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@ArtistHero
                                    }
                                    val shuffled = loaded.topSongs.shuffled()
                                    if (playerController != null) {
                                        playerController.playQueue(shuffled, 0, false, queueTitle = loaded.name)
                                        onExpandPlayer()
                                    }
                                },
                                onRadio = {
                                    if (loaded.topSongs.isEmpty()) return@ArtistHero
                                    if (!effectiveOnline) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.common_no_connection),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@ArtistHero
                                    }
                                    scope.launch {
                                        val radioId = loaded.radioPlaylistId
                                        val radioTracks = if (!radioId.isNullOrBlank()) {
                                            viewModel.fetchRadioPlaylistTracks(radioId)
                                        } else {
                                            emptyList()
                                        }
                                        if (playerController != null) {
                                            if (radioTracks.isNotEmpty()) {
                                                playerController.playQueue(
                                                    tracks = radioTracks,
                                                    startIndex = 0,
                                                    playAsVideo = false,
                                                    isRadio = true,
                                                    queueTitle = loaded.name
                                                )
                                            } else {
                                                playerController.playWithRadio(loaded.topSongs.first(), false)
                                            }
                                            onExpandPlayer()
                                        }
                                    }
                                },
                                onOpenChannel = {
                                    val cid = loaded.channelId ?: return@ArtistHero
                                    if (onOpenChannel != null) {
                                        onOpenChannel(cid, loaded.name, loaded.subscriberText, loaded.avatarUrl)
                                    } else {
                                        runCatching {
                                            val intent = Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://music.youtube.com/channel/$cid")
                                            )
                                            context.startActivity(intent)
                                        }
                                    }
                                }
                            )
                        }
                        latestArtistRelease(loaded.releases)?.let { latest ->
                            item(key = "artist_latest") {
                                ArtistLatestRelease(latest, palette.accent, onClick = { onAlbumClick(latest) })
                            }
                        }
                        if (loaded.topSongs.isNotEmpty()) {
                            item(key = "artist_songs_header") {
                                ArtistSectionHeader(
                                    title = songsHeaderTitle,
                                    itemCount = loaded.topSongs.size,
                                    actionLabel = if (loaded.topSongs.size > 5) {
                                        stringResource(if (songsExpanded) R.string.artist_show_less else R.string.artist_show_more)
                                    } else {
                                        null
                                    },
                                    onActionClick = { songsExpanded = !songsExpanded }
                                )
                            }
                            itemsIndexed(
                                items = loaded.topSongs.take(if (songsExpanded) loaded.topSongs.size else 5),
                                key = { index, track -> "artist_song_${track.videoId ?: track.id}_$index" }
                            ) { index, track ->
                                ArtistTopSongRow(
                                    track = track,
                                    number = index + 1,
                                    isCurrent = currentTrackId != null && currentTrackId == (track.videoId ?: track.id),
                                    isPlaying = isPlaying,
                                    accent = palette.accent,
                                    onClick = {
                                        if (!effectiveOnline) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.common_no_connection),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@ArtistTopSongRow
                                        }
                                        if (playerController != null) {
                                            playerController.playQueue(
                                                tracks = loaded.topSongs,
                                                startIndex = index,
                                                playAsVideo = false,
                                                queueTitle = loaded.name
                                            )
                                            onExpandPlayer()
                                        }
                                    },
                                    onMore = { onTrackMore(track) }
                                )
                            }
                        }
                        discographyGroups.forEach { group ->
                            item(key = group.key) {
                                ArtistDiscographySection(
                                    group = group,
                                    onAlbumClick = onAlbumClick
                                )
                            }
                        }
                        loaded.description?.let { description ->
                            item(key = "artist_about") { ArtistAboutSection(description) }
                        }
                        if (loaded.similarArtists.isNotEmpty() && onArtistClick != null) {
                            item(key = "artist_similar") {
                                SimilarArtistsSection(loaded.similarArtists, onArtistClick)
                            }
                        }
                    }
                }
                uiState.error == ArtistError.EMPTY -> {
                    ArtistEmptyState(onRetry = { viewModel.retry() })
                }
                !effectiveOnline && uiState.error == ArtistError.NETWORK -> {
                    ArtistOfflineState(onRetry = { viewModel.retry() })
                }
                uiState.isOffline && uiState.error == null -> {
                    ArtistOfflineState(onRetry = { viewModel.retry() })
                }
                uiState.error != null -> {
                    ArtistErrorState(onRetry = { viewModel.retry() })
                }
                else -> {
                    ArtistEmptyState(onRetry = { viewModel.retry() })
                }
            }
        }
        Surface(
            color = Color.Transparent,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .heroTopBarScrim(listState, ArtistHeroHeight, palette)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (showBar) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Box(Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showBar,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Text(
                            modifier = Modifier.parallaxTopBarTitle(listState, ArtistHeroHeight),
                            text = barTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (showBar) {
                    SquirclePlayButton(
                        size = 40.dp,
                        corner = 14.dp,
                        iconSize = 22.dp,
                        enabled = effectiveOnline && !uiState.artist?.topSongs.isNullOrEmpty(),
                        onClick = {
                            playDetailAll(context, playerController, uiState.artist?.topSongs.orEmpty(), effectiveOnline, onExpandPlayer, queueTitle = barTitle)
                        },
                        color = palette.accent,
                        contentColor = palette.onAccent
                    )
                }
                uiState.artist?.let { artist ->
                    Surface(
                        shape = CircleShape,
                        color = if (showBar) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                    ) {
                        Row {
                            if (hasMotion) {
                                IconButton(onClick = { viewModel.toggleMotionVideo() }) {
                                    Icon(
                                        if (uiState.showMotionVideo) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                        contentDescription = stringResource(R.string.artist_toggle_motion),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            IconButton(onClick = {
                                val url = "https://music.youtube.com/channel/${artist.channelId ?: browseId}"
                                val send = Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, url)
                                context.startActivity(Intent.createChooser(send, artist.name))
                            }) {
                                Icon(
                                    Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.artist_share),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    initial: MusicPlaylistItem?,
    cookie: String?,
    visitorData: String?,
    dataSyncId: String?,
    playerController: PlayerController?,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    onBack: () -> Unit,
    onTrackMore: (MediaTrack) -> Unit,
    onInvalid: () -> Unit
) {
    val innerTube = remember { com.example.tsuki.di.koinGet<TSukiInnerTubeClient>() }
    var tracks by remember(playlistId) { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var isLoading by remember(playlistId) { mutableStateOf(true) }
    BackHandler(onBack = onBack)
    LaunchedEffect(playlistId) {
        isLoading = true
        val loaded = try {
            withContext(Dispatchers.IO) {
                val playlist = innerTube.fetchPlaylistTracks(playlistId, cookie ?: "", visitorData, dataSyncId)
                if (playlist.isNotEmpty()) playlist
                else innerTube.fetchAlbumTracks(playlistId, visitorData, cookie)?.tracks ?: emptyList()
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            isLoading = false
            onInvalid()
            return@LaunchedEffect
        }
        tracks = loaded
        isLoading = false
    }
    val current = tracks
    val subtitle = listOfNotNull(
        initial?.author?.takeIf { it.isNotBlank() },
        (initial?.trackCount ?: current.size.takeIf { it > 0 })?.let {
            pluralStringResource(R.plurals.songs_count, it, it)
        }
    ).joinToString(" • ")
    val listState = rememberLazyListState()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isPortrait = configuration.screenWidthDp < configuration.screenHeightDp
    Column(modifier = Modifier.fillMaxSize()) {
        BrowseDetailTopBar(title = initial?.title ?: "", onBack = onBack, listState = listState.takeIf { isPortrait && current.isNotEmpty() })
        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            current.isNotEmpty() -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                    modifier = Modifier.fillMaxSize().m3ContentReveal()
                ) {
                    item(key = "playlist_header") {
                        BrowseDetailHeader(
                            title = initial?.title ?: "",
                            subtitle = subtitle,
                            artworkUrl = initial?.thumbnails?.firstOrNull(),
                            circular = false,
                            tracks = current,
                            playerController = playerController,
                            isOnline = isOnline,
                            onExpandPlayer = onExpandPlayer,
                            sharedKey = playlistId,
                            listState = listState
                        )
                    }
                    browseDetailTrackList(
                        tracks = current,
                        playerController = playerController,
                        isOnline = isOnline,
                        onExpandPlayer = onExpandPlayer,
                        onTrackMore = onTrackMore
                    )
                }
            }
            else -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.pld_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
