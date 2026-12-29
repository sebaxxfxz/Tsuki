package com.example.tsuki.ui.screens

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.data.shorts.TSukiShortsRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.ui.player.shorts.ShortsPlayerPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
@Composable
fun TSukiShortsScreen(
    onBack: () -> Unit,
    initialIndex: Int = 0,
    initialTracks: List<MediaTrack> = emptyList()
) {
    val context = LocalContext.current
    val repo = remember { com.example.tsuki.di.koinGet<TSukiShortsRepository>() }
    val extractor = remember { YouTubeExtractor() }
    val progressStore = remember { com.example.tsuki.di.koinGet<VideoWatchProgressStore>() }
    val playerPool = remember { ShortsPlayerPool(context) }
    var shorts by remember { mutableStateOf(initialTracks) }
    var isLoading by remember { mutableStateOf(initialTracks.isEmpty()) }
    var watchedVideoIds by remember { mutableStateOf(setOf<String>()) }
    val allProgress by progressStore.allProgress.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, playerPool) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                playerPool.pauseAll()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                playerPool.onLifecycleResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerPool.pauseAll()
            playerPool.release()
        }
    }

    LaunchedEffect(Unit) {
        val pc = com.example.tsuki.di.koinGet<com.example.tsuki.playback.PlayerController>()
        pc.abortCrossfadeForExternalPlayback()
        pc.mediaController?.pause()
        if (shorts.isEmpty()) {
            withContext(Dispatchers.IO) {
                val fetched = repo.getHomeFeedShorts()
                withContext(Dispatchers.Main) {
                    shorts = fetched
                    isLoading = false
                }
            }
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
            IconButton(
                onClick = {
                    playerPool.pauseAll()
                    onBack()
                },
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 8.dp, start = 8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = Color.White)
            }
        }
        return
    }

    if (shorts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Text("No hay shorts disponibles", color = Color.White, modifier = Modifier.align(Alignment.Center).padding(24.dp))
            IconButton(
                onClick = {
                    playerPool.pauseAll()
                    onBack()
                },
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 8.dp, start = 8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = Color.White)
            }
        }
        return
    }

    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, shorts.size - 1), pageCount = { shorts.size })

    LaunchedEffect(pagerState.currentPage) {
        if (com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoLoadMoreShorts(
                com.example.tsuki.network.AudioQualityPolicy.isActive()
            ) && pagerState.currentPage >= shorts.size - 3
        ) {
            withContext(Dispatchers.IO) {
                val more = repo.getHomeFeedShorts()
                val newOnes = more.filter { n -> shorts.none { it.id == n.id } }
                if (newOnes.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        shorts = shorts + newOnes
                    }
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, shorts) {
        val current = pagerState.currentPage
        if (current + 1 < shorts.size) {
            playerPool.preload(current + 1, shorts[current + 1].id, extractor)
        }
        if (current - 1 >= 0) {
            playerPool.preload(current - 1, shorts[current - 1].id, extractor)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            key = { shorts[it].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val track = shorts[page]
            val isWatched = allProgress[track.id]?.isWatched == true || watchedVideoIds.contains(track.id)
            ShortPage(
                track = track,
                page = page,
                isCurrentPage = pagerState.currentPage == page,
                playerPool = playerPool,
                progressStore = progressStore,
                extractor = extractor,
                isWatched = isWatched,
                onMarkWatched = { id -> watchedVideoIds = watchedVideoIds + id }
            )
        }
        IconButton(
            onClick = {
                playerPool.pauseAll()
                onBack()
            },
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 8.dp, start = 8.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = Color.White)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortPage(
    track: MediaTrack,
    page: Int,
    isCurrentPage: Boolean,
    playerPool: ShortsPlayerPool,
    progressStore: VideoWatchProgressStore,
    extractor: YouTubeExtractor,
    isWatched: Boolean,
    onMarkWatched: (String) -> Unit
) {
    val player = remember(page) { playerPool.getPlayer(page) }
    var isBuffering by remember(track.id) { mutableStateOf(true) }
    var isPlaying by remember(track.id) { mutableStateOf(true) }

    DisposableEffect(player, track.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }
        }
        player.addListener(listener)
        isBuffering = player.playbackState != Player.STATE_READY
        onDispose {
            player.removeListener(listener)
        }
    }

    LaunchedEffect(isCurrentPage, isPlaying, track.id) {
        if (isCurrentPage) {
            isBuffering = player.playbackState != Player.STATE_READY
            val loaded = playerPool.prepareAndPlay(page, track.id, extractor, playWhenReady = isPlaying)
            if (!loaded) {
                isBuffering = false
            }
        } else {
            playerPool.pause(page)
        }
    }

    val shortsLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(shortsLifecycleOwner, isCurrentPage, isPlaying, track.id) {
        if (isCurrentPage && isPlaying) {
            shortsLifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    delay(10_000L)
                    val pos = player.currentPosition
                    val dur = player.duration
                    if (pos > 0L && dur > 0L) {
                        progressStore.saveProgress(track.id, pos, dur)
                    }
                }
            }
        }
    }

    LaunchedEffect(shortsLifecycleOwner, isCurrentPage, isPlaying, track.id) {
        if (isCurrentPage) {
            var markedWatched = false
            shortsLifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (!markedWatched) {
                    val duration = player.duration
                    val position = player.currentPosition
                    if (duration > 0L && position > 0L) {
                        val progress = position.toFloat() / duration.toFloat()
                        if (progress >= VideoWatchProgressStore.WATCHED_THRESHOLD) {
                            markedWatched = true
                            onMarkWatched(track.id)
                            progressStore.saveProgress(track.id, position, duration)
                            break
                        }
                    }
                    delay(500L)
                }
            }
        }
    }

    DisposableEffect(isCurrentPage, track.id) {
        onDispose {
            if (isCurrentPage) {
                playerPool.saveProgress(page, track.id)
            }
        }
    }

    val view = LocalView.current
    DisposableEffect(isPlaying, isCurrentPage) {
        view.keepScreenOn = isPlaying && isCurrentPage
        onDispose { view.keepScreenOn = false }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable {
                if (!isCurrentPage) return@clickable
                val next = !isPlaying
                isPlaying = next
                if (next) {
                    playerPool.play(page)
                } else {
                    playerPool.pause(page)
                }
            }
    ) {
        AsyncImage(
            model = com.example.tsuki.ui.components.rememberHiResImageModel(track.artworkUrl),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerPool.attachPlayerView(page, playerView)
            },
            onRelease = { playerView ->
                playerPool.detachPlayerView(playerView)
            },
            modifier = Modifier.fillMaxSize()
        )
        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(48.dp),
                color = Color.White
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = track.title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isWatched) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = "Visto",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!track.viewCountText.isNullOrBlank()) {
                Text(
                    text = track.viewCountText ?: "",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (isPlaying) 0f else 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            if (!isPlaying) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}
