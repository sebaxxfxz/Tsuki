package com.example.tsuki.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.lyrics.GeminiKeyStore
import com.example.tsuki.lyrics.LyricsRomanizer
import com.example.tsuki.lyrics.LyricsTranslator
import com.example.tsuki.lyrics.plainText
import com.example.tsuki.ui.player.lyrics.InstrumentalInterludeRow
import com.example.tsuki.ui.player.lyrics.KaraokeLyricRow
import com.example.tsuki.ui.player.lyrics.KaraokeWordByWordView
import com.example.tsuki.ui.player.lyrics.LyricShareCardSheet
import com.example.tsuki.ui.player.lyrics.LyricsEditorSheet
import com.example.tsuki.ui.player.lyrics.findActiveLyricEntryIndex
import com.example.tsuki.ui.player.lyrics.hasTimedLyrics
import com.example.tsuki.ui.player.lyrics.hasWordSyncedLine
import com.example.tsuki.ui.player.lyrics.instrumentalGapAfter
import com.example.tsuki.ui.player.lyrics.keepCentered
import com.example.tsuki.ui.player.lyrics.rememberSmoothPositionState
import com.example.tsuki.util.AppLocale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MANUAL_SCROLL_TIMEOUT_MS = 3_200L
private const val MANUAL_SCROLL_DEBOUNCE_MS = 50L
private const val MAX_SHARED_VERSES = 5

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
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
    onEditRequested: (() -> Unit)? = null,
    isLoading: Boolean = false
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
    val romanize by lyricsPrefs.lyricsRomanizationEnabled.collectAsStateWithLifecycle(initialValue = true)
    val translate by lyricsPrefs.lyricsTranslationEnabled.collectAsStateWithLifecycle(initialValue = false)
    val targetLanguage by lyricsPrefs.lyricsTargetLanguage.collectAsStateWithLifecycle(initialValue = PlayerPreferences.LYRICS_TARGET_LANG_AUTO)
    val translationProvider by lyricsPrefs.lyricsTranslationProvider.collectAsStateWithLifecycle(initialValue = PlayerPreferences.LYRICS_TRANSLATION_GOOGLE)
    val translator = remember(context) { LyricsTranslator(context.filesDir) }
    var displayLyrics by remember(currentLyrics) { mutableStateOf(currentLyrics) }
    var translating by remember { mutableStateOf(false) }
    var translationFailed by remember { mutableStateOf(false) }
    var translationAttempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentLyrics, romanize, translate, targetLanguage, translationProvider, translationAttempt) {
        translationFailed = false
        val base = if (romanize) {
            withContext(Dispatchers.Default) { LyricsRomanizer.romanizeAll(currentLyrics) }
        } else {
            currentLyrics
        }
        displayLyrics = base
        if (!translate || base.isEmpty()) return@LaunchedEffect
        translating = true
        try {
            val target = if (targetLanguage == PlayerPreferences.LYRICS_TARGET_LANG_AUTO) {
                AppLocale.resolveTag(AppLocale.readStored(context))
            } else {
                targetLanguage
            }
            val geminiKey = if (translationProvider == PlayerPreferences.LYRICS_TRANSLATION_GEMINI) GeminiKeyStore(context).read() else null
            displayLyrics = translator.translate(base, resolvedVideoId, target, geminiKey)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            translationFailed = true
        } finally {
            translating = false
        }
    }

    val fadeModifier = if (verticalFade) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.10f to Color.Black,
                        0.90f to Color.Black,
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
    var selectionMode by remember(currentLyrics) { mutableStateOf(false) }
    var selectedIndices by remember(currentLyrics) { mutableStateOf(emptySet<Int>()) }
    var shareCard by remember { mutableStateOf<Pair<MediaTrack, List<String>>?>(null) }
    val isTimed = remember(currentLyrics) { currentLyrics.hasTimedLyrics() }
    val browsing = isManualScrolling || selectionMode

    fun toggleVerse(index: Int) {
        if (index in selectedIndices) {
            selectedIndices = selectedIndices - index
        } else if (selectedIndices.size < MAX_SHARED_VERSES && currentLyrics.getOrNull(index)?.plainText()?.isNotBlank() == true) {
            selectedIndices = selectedIndices + index
        }
    }

    fun startSelection(index: Int) {
        if (!selectionMode) {
            selectedIndices = emptySet()
            selectionMode = true
        }
        toggleVerse(index)
    }

    fun endSelection() {
        selectionMode = false
        selectedIndices = emptySet()
        isManualScrolling = false
    }

    BackHandler(enabled = selectionMode) { endSelection() }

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
        if (currentLyrics.isEmpty() && isLoading) {
            LoadingIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (currentLyrics.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            modifier = Modifier.padding(16.dp).size(32.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.player_no_lyrics),
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FilledTonalButton(onClick = { showEditor = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.lyrics_add),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        } else if (currentLyrics.hasWordSyncedLine()) {
            KaraokeWordByWordView(
                lyrics = displayLyrics,
                basePositionMs = livePositionProvider ?: { currentPositionMs },
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                onSeekTo = onSeekTo,
                accentColor = accentColor,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScrollConnection)
                    .then(fadeModifier),
                textSizeSp = effectiveTextSizeSp,
                lineBlur = lyricsLineBlur,
                syncOffsetMs = lyricsSyncOffset,
                browsing = browsing,
                selectionMode = selectionMode,
                selectedIndices = selectedIndices,
                onLongPress = ::startSelection,
                onToggleSelect = ::toggleVerse
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val hasTiming = isTimed
                val topPad = if (hasTiming) maxHeight / 2 else 24.dp
                val bottomPad = if (hasTiming) maxHeight / 2 else 160.dp
                val sidePad = if (inlineMode) 12.dp else 20.dp
                val gaps = remember(currentLyrics, hasTiming) {
                    if (hasTiming) List(currentLyrics.size) { instrumentalGapAfter(currentLyrics, it) } else emptyList()
                }
                val introGap = remember(currentLyrics, hasTiming) {
                    if (hasTiming) instrumentalGapAfter(currentLyrics, -1) else null
                }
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
                val listState = remember(currentLyrics, hasTiming) {
                    LazyListState(firstVisibleItemIndex = initialIndex)
                }
                val hasCentered = remember(listState) { booleanArrayOf(false) }

                LaunchedEffect(listState, activeIndex, browsing, displayLyrics) {
                    if (browsing || activeIndex < 0) return@LaunchedEffect
                    val animate = hasCentered[0]
                    hasCentered[0] = true
                    listState.keepCentered(activeIndex, animate)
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
                        val entry = displayLyrics[index]
                        val distance = if (!hasTiming) 0 else if (activeIndex >= 0) abs(index - activeIndex) else 1

                        Column {
                            if (index == 0 && introGap != null) {
                                LineInterlude(introGap, livePositionProvider ?: { currentPositionMs }, lyricsSyncOffset, isPlaying, playbackSpeed, accentColor)
                            }
                            KaraokeLyricRow(
                                entry = entry,
                                isActive = hasTiming && activeIndex >= 0 && index == activeIndex,
                                distance = distance,
                                isManualScrolling = isManualScrolling,
                                accentColor = accentColor,
                                onSeekTo = if (hasTiming) onSeekTo else { _ -> },
                                textSizeSp = effectiveTextSizeSp,
                                isPast = hasTiming && activeIndex >= 0 && index < activeIndex,
                                selectionMode = selectionMode,
                                isSelected = index in selectedIndices,
                                onLongPress = { startSelection(index) },
                                onToggleSelect = { toggleVerse(index) },
                                enableBlur = lyricsLineBlur
                            )
                            gaps.getOrNull(index)?.let { gap ->
                                LineInterlude(gap, livePositionProvider ?: { currentPositionMs }, lyricsSyncOffset, isPlaying, playbackSpeed, accentColor)
                            }
                        }
                    }
                }
            }
        }

        if (translating) {
            LoadingIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(32.dp)
            )
        } else if (translationFailed) {
            FilledTonalIconButton(
                onClick = { translationAttempt++ },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.lyrics_translate_retry))
            }
        }

        AnimatedVisibility(
            visible = isManualScrolling && !selectionMode && currentLyrics.isNotEmpty(),
            enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
            exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    FilledTonalIconToggleButton(
                        checked = romanize,
                        onCheckedChange = { enabled ->
                            lastScrollTime = System.currentTimeMillis()
                            coroutineScope.launch { lyricsPrefs.setLyricsRomanizationEnabled(enabled) }
                        }
                    ) {
                        Icon(Icons.Rounded.Abc, contentDescription = stringResource(R.string.lyrics_romanize_title))
                    }
                    FilledTonalIconToggleButton(
                        checked = translate,
                        onCheckedChange = { enabled ->
                            lastScrollTime = System.currentTimeMillis()
                            coroutineScope.launch { lyricsPrefs.setLyricsTranslationEnabled(enabled) }
                        }
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = stringResource(R.string.lyrics_translate_title))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selectionMode,
            enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
            exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${selectedIndices.size}/$MAX_SHARED_VERSES",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (showEditButton) {
                        IconButton(
                            onClick = {
                                endSelection()
                                if (onEditRequested != null) onEditRequested() else showEditor = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.lyrics_edit),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = { endSelection() }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    Button(
                        onClick = {
                            currentTrack?.let { track ->
                                shareCard = track to selectedIndices.sorted().map { currentLyrics[it].plainText() }
                            }
                        },
                        enabled = selectedIndices.isNotEmpty() && currentTrack != null
                    ) {
                        Text(stringResource(R.string.lyrics_create_card), maxLines = 1)
                    }
                }
            }
        }

        shareCard?.let { (track, lines) ->
            LyricShareCardSheet(
                lines = lines,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                accentColor = accentColor,
                onDismiss = {
                    shareCard = null
                    endSelection()
                }
            )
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

@Composable
private fun LineInterlude(
    gap: LongRange,
    positionProvider: () -> Long,
    syncOffsetMs: Int,
    isPlaying: Boolean,
    playbackSpeed: Float,
    accentColor: Color
) {
    val smoothPosition = rememberSmoothPositionState(
        basePositionMsProvider = positionProvider,
        isPlaying = isPlaying,
        playbackSpeed = playbackSpeed
    )
    val visible by remember(gap, syncOffsetMs) {
        androidx.compose.runtime.derivedStateOf {
            val now = smoothPosition.value + syncOffsetMs
            now >= gap.first && now < gap.last
        }
    }
    InstrumentalInterludeRow(gap.first, gap.last, visible, { smoothPosition.value + syncOffsetMs }, accentColor)
}
