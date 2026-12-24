package com.example.tsuki.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.ui.player.lyrics.KaraokeLyricRow
import com.example.tsuki.ui.player.lyrics.KaraokeWordByWordView
import com.example.tsuki.ui.player.lyrics.LyricsEditorSheet
import com.example.tsuki.ui.player.lyrics.findActiveLyricEntryIndex
import com.example.tsuki.ui.player.lyrics.hasTimedLyrics
import com.example.tsuki.ui.player.lyrics.hasWordSyncedLine
import com.example.tsuki.ui.player.lyrics.rememberSmoothPositionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MANUAL_SCROLL_TIMEOUT_MS = 3000L
private const val MANUAL_SCROLL_DEBOUNCE_MS = 50L

@Composable
fun SyncedLyricsView(
    lyrics: List<LyricsEntry>,
    currentPositionMs: Long,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    playbackSpeed: Float = 1f,
    livePositionProvider: (() -> Long)? = null,
    videoId: String? = null,
    inlineMode: Boolean = false,
    verticalFade: Boolean = false,
    showEditButton: Boolean = true,
    onEditRequested: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showEditor by remember { mutableStateOf(false) }
    var currentLyrics by remember(lyrics) { mutableStateOf(lyrics) }

    val resolvedVideoId = videoId ?: runCatching {
        com.example.tsuki.di.koinGet<com.example.tsuki.playback.PlayerController>().uiState.value.currentTrack?.id
    }.getOrNull().orEmpty()

    val currentTrack = runCatching {
        com.example.tsuki.di.koinGet<com.example.tsuki.playback.PlayerController>().uiState.value.currentTrack
    }.getOrNull()

    val lyricsPrefs = remember { com.example.tsuki.data.local.PlayerPreferences(context) }
    val lyricsTextSize by lyricsPrefs.lyricsTextSize.collectAsStateWithLifecycle(initialValue = 30)
    val effectiveTextSizeSp = resolveLyricsTextSizeSp(lyricsTextSize, inlineMode)
    val lyricsLineBlur by lyricsPrefs.lyricsLineBlur.collectAsStateWithLifecycle(initialValue = true)
    val lyricsSyncOffset by lyricsPrefs.lyricsSyncOffsetMs.collectAsStateWithLifecycle(initialValue = 0)
    val fadeModifier = if (verticalFade) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.12f to Color.Black,
                        0.84f to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    } else {
        Modifier
    }

    var isManualScrolling by remember { mutableStateOf(false) }
    var lastScrollTime by remember { mutableLongStateOf(0L) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    val currentTime = System.currentTimeMillis()
                    if (currentTime - lastScrollTime > MANUAL_SCROLL_DEBOUNCE_MS) {
                        isManualScrolling = true
                    }
                    lastScrollTime = currentTime
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    lastScrollTime = System.currentTimeMillis()
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(isManualScrolling, lastScrollTime) {
        if (isManualScrolling) {
            delay(MANUAL_SCROLL_TIMEOUT_MS)
            isManualScrolling = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (currentLyrics.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.player_no_lyrics),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { showEditor = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.lyrics_add),
                            modifier = Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        } else if (currentLyrics.hasWordSyncedLine()) {
            KaraokeWordByWordView(
                lyrics = currentLyrics,
                basePositionMs = livePositionProvider ?: { currentPositionMs },
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                onSeekTo = onSeekTo,
                modifier = Modifier
                    .fillMaxSize()
                    .then(fadeModifier),
                textSizeSp = effectiveTextSizeSp,
                lineBlur = lyricsLineBlur,
                syncOffsetMs = lyricsSyncOffset
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val hasTiming = remember(currentLyrics) { currentLyrics.hasTimedLyrics() }
                val topPad = if (inlineMode) (maxHeight * 0.24f).coerceAtLeast(36.dp) else 56.dp
                val bottomPad = if (inlineMode) (maxHeight * 0.42f).coerceAtLeast(72.dp) else 160.dp
                val sidePad = if (inlineMode) 12.dp else 20.dp
                val density = LocalDensity.current
                val topPadPx = with(density) { topPad.roundToPx() }
                val activeIndex = if (hasTiming) {
                    val smoothPosState = rememberSmoothPositionState(
                        basePositionMsProvider = livePositionProvider ?: { currentPositionMs },
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        tickIntervalMs = 200L
                    )
                    val derivedIndex by remember(currentLyrics, lyricsSyncOffset) {
                        androidx.compose.runtime.derivedStateOf {
                            findActiveLyricEntryIndex(currentLyrics, smoothPosState.value + lyricsSyncOffset)
                        }
                    }
                    derivedIndex
                } else {
                    -1
                }
                val initialIndex = remember(currentLyrics, hasTiming) {
                    if (hasTiming) {
                        val livePos = livePositionProvider?.invoke() ?: currentPositionMs
                        findActiveLyricEntryIndex(currentLyrics, livePos + lyricsSyncOffset).coerceAtLeast(0)
                    } else {
                        0
                    }
                }
                val initialScrollOffsetPx = if (hasTiming && initialIndex > 0) -topPadPx else 0
                val listState = remember(currentLyrics, hasTiming) {
                    LazyListState(
                        firstVisibleItemIndex = initialIndex,
                        firstVisibleItemScrollOffset = initialScrollOffsetPx
                    )
                }
                var lastScrolledIndex by remember(currentLyrics, hasTiming) { mutableStateOf(initialIndex) }
                var wasManualScrolling by remember(currentLyrics, hasTiming) { mutableStateOf(false) }

                LaunchedEffect(currentLyrics, hasTiming) {
                    if (hasTiming && !isManualScrolling && activeIndex >= 0) {
                        lastScrolledIndex = activeIndex
                        listState.scrollToItem(activeIndex, -topPadPx)
                    }
                }

                LaunchedEffect(activeIndex, isManualScrolling, hasTiming) {
                    if (!hasTiming) return@LaunchedEffect
                    if (isManualScrolling) {
                        wasManualScrolling = true
                        return@LaunchedEffect
                    }
                    if (activeIndex >= 0 && (wasManualScrolling || activeIndex != lastScrolledIndex)) {
                        wasManualScrolling = false
                        lastScrolledIndex = activeIndex
                        val jump = abs(listState.firstVisibleItemIndex - activeIndex)
                        if (jump > 15) {
                            listState.scrollToItem(activeIndex, -topPadPx)
                        } else {
                            listState.animateScrollToItem(activeIndex, -topPadPx)
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(nestedScrollConnection)
                        .then(fadeModifier),
                    contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = sidePad, end = sidePad),
                    verticalArrangement = Arrangement.spacedBy(if (inlineMode) 18.dp else 24.dp)
                ) {
                    items(
                        count = currentLyrics.size,
                        key = { index -> "${currentLyrics[index].time}_$index" },
                        contentType = { "lyric" }
                    ) { index ->
                        val entry = currentLyrics[index]
                        val distance = if (!hasTiming) 0 else if (activeIndex >= 0) abs(index - activeIndex) else 1

                        KaraokeLyricRow(
                            entry = entry,
                            isActive = hasTiming && activeIndex >= 0 && index == activeIndex,
                            distance = distance,
                            isManualScrolling = isManualScrolling,
                            accentColor = accentColor,
                            onSeekTo = if (hasTiming) onSeekTo else { _ -> },
                            textSizeSp = effectiveTextSizeSp,
                            isPast = hasTiming && activeIndex >= 0 && index < activeIndex,
                            modifier = Modifier
                        )
                    }
                }
            }
        }

        if (currentLyrics.isNotEmpty() && showEditButton) {
            IconButton(
                onClick = { if (onEditRequested != null) onEditRequested() else showEditor = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.lyrics_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (showEditor) {
            LyricsEditorSheet(
                initialLyrics = currentLyrics,
                rawLyrics = null,
                currentTimeMsProvider = livePositionProvider ?: { currentPositionMs },
                onSeekTo = onSeekTo,
                onSave = { lrcString, updatedEntries ->
                    currentLyrics = updatedEntries
                    coroutineScope.launch(Dispatchers.IO) {
                        val title = currentTrack?.title.orEmpty()
                        val artist = currentTrack?.artist.orEmpty()
                        val id = if (resolvedVideoId.isNotEmpty()) resolvedVideoId else (currentTrack?.id.orEmpty())
                        if (id.isNotEmpty()) {
                            com.example.tsuki.di.koinGet<com.example.tsuki.data.local.LyricsDatabase>()
                                .saveLyrics(id, title, artist, lrcString, "USER")
                        }
                    }
                },
                onDismiss = { showEditor = false }
            )
        }
    }
}
