package com.example.tsuki.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
    onBack: () -> Unit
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
            overflow = TextOverflow.Ellipsis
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
private fun BrowseDetailHeader(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    circular: Boolean,
    tracks: List<MediaTrack>,
    playerController: PlayerController?,
    isOnline: Boolean,
    onExpandPlayer: () -> Unit,
    canvasUrls: Pair<String?, String?>? = null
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
                .graphicsLayer { alpha = entrance.value }
        ) {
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
                    isPlaying = true,
                    modifier = Modifier.fillMaxSize()
                )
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
                modifier = Modifier.size(280.dp)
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
                            isPlaying = true,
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
    val innerTube = remember { TSukiInnerTubeClient.getInstance() }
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
    Column(modifier = Modifier.fillMaxSize()) {
        BrowseDetailTopBar(title = detail?.header?.title ?: "", onBack = onBack)
        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            detail != null -> {
                val loaded = detail
                if (loaded != null) {
                    val header = loaded.header
                    val albumArtist = header.artist.ifBlank { loaded.tracks.firstOrNull()?.artist ?: "" }
                    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
                    val albumCanvasUrls = if (!dataSaver) {
                        rememberAlbumCanvasUrls(
                            albumKey = browseId,
                            albumTitle = header.title,
                            artist = albumArtist
                        )
                    } else null
                    val subtitle = listOfNotNull(
                        albumArtist.takeIf { it.isNotBlank() },
                        header.year,
                        header.trackCount?.let { pluralStringResource(R.plurals.songs_count, it, it) }
                    ).joinToString(" • ")
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 120.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "album_header") {
                            BrowseDetailHeader(
                                title = header.title,
                                subtitle = subtitle,
                                artworkUrl = header.thumbnails.lastOrNull(),
                                circular = false,
                                tracks = loaded.tracks,
                                playerController = playerController,
                                isOnline = isOnline,
                                onExpandPlayer = onExpandPlayer,
                                canvasUrls = albumCanvasUrls
                            )
                        }
                        browseDetailTrackList(
                            tracks = loaded.tracks,
                            playerController = playerController,
                            isOnline = isOnline,
                            onExpandPlayer = onExpandPlayer,
                            onTrackMore = onTrackMore
                        )
                    }
                }
            }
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
    onOpenChannel: ((String, String?, String?, String?) -> Unit)? = null
) {
    val viewModel: ArtistViewModel = viewModel(key = "artist_$browseId")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val effectiveOnline = isOnline && !uiState.isOffline

    BackHandler(onBack = onBack)
    LaunchedEffect(browseId) {
        viewModel.setArtistId(browseId)
    }

    val listState = rememberLazyListState()
    val barThresholdPx = with(LocalDensity.current) { 270.dp.roundToPx() }
    val showBar by remember(barThresholdPx) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > barThresholdPx }
    }
    val barColor by animateColorAsState(
        targetValue = if (showBar) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f) else Color.Transparent,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "artistBar"
    )
    val barTitle = uiState.artist?.name.orEmpty()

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
                        contentPadding = PaddingValues(bottom = 120.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "artist_hero") {
                            ArtistHero(
                                artist = loaded,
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
                        if (loaded.topSongs.isNotEmpty()) {
                            item(key = "artist_songs_header") {
                                ArtistSectionHeader(
                                    title = songsHeaderTitle,
                                    itemCount = loaded.topSongs.size
                                )
                            }
                            itemsIndexed(
                                items = loaded.topSongs,
                                key = { index, track -> "artist_song_${track.videoId ?: track.id}_$index" }
                            ) { index, track ->
                                TrackListItem(
                                    track = track,
                                    onClick = {
                                        if (!effectiveOnline) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.common_no_connection),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@TrackListItem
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
                                    onMoreClick = { onTrackMore(track) }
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
            color = barColor,
            tonalElevation = if (showBar) 3.dp else 0.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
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
                    color = if (showBar) Color.Transparent else MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = if (showBar) MaterialTheme.colorScheme.onSurface else Color.White
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showBar,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        barTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
    val innerTube = remember { TSukiInnerTubeClient.getInstance() }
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
    Column(modifier = Modifier.fillMaxSize()) {
        BrowseDetailTopBar(title = initial?.title ?: "", onBack = onBack)
        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            current.isNotEmpty() -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 120.dp),
                    modifier = Modifier.fillMaxSize()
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
                            onExpandPlayer = onExpandPlayer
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
