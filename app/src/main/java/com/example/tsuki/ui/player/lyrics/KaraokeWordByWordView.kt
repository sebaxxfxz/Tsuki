package com.example.tsuki.ui.player.lyrics

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tsuki.R
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.WordTimestamp
import kotlin.math.PI
import kotlin.math.sin

private const val INTERLUDE_MIN_MS = 4_500L
private const val DEFAULT_LINE_MS = 4000L
private const val WAVE_MIN_MS = 900L
private const val WAVE_MAX_CHARS = 12
private val SoftSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 90f)

internal data class KaraokeSpan(val text: String, val startMs: Long, val endMs: Long)

internal data class KaraokeRow(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<List<KaraokeSpan>>,
    val backing: List<List<KaraokeSpan>> = emptyList(),
    val align: Alignment.Horizontal = Alignment.Start,
    val sourceIndex: Int = -1,
    val romanized: String? = null,
    val translated: String? = null
) {
    val isInterlude: Boolean get() = words.isEmpty()
}

private fun List<WordTimestamp>.toWords(): List<List<KaraokeSpan>> {
    val words = mutableListOf<MutableList<KaraokeSpan>>()
    var openWord = false
    forEach { word ->
        val start = (word.startTime * 1000).toLong().coerceAtLeast(0L)
        val end = (word.endTime * 1000).toLong().coerceAtLeast(start + 1L)
        val span = KaraokeSpan(word.text.trim(), start, end)
        if (span.text.isNotEmpty()) {
            if (openWord) words.last().add(span) else words.add(mutableListOf(span))
        }
        openWord = span.text.isNotEmpty() && !word.text.last().isWhitespace()
    }
    return words
}

internal fun buildKaraokeRows(lyrics: List<LyricsEntry>): List<KaraokeRow> {
    val timedIndices = lyrics.indices.filter { i ->
        lyrics[i].time >= 0L && (lyrics[i].text.isNotBlank() || lyrics[i].hasWordSync)
    }
    val timed = timedIndices.map { lyrics[it] }
    val rows = mutableListOf<KaraokeRow>()
    var previousEnd = 0L
    timed.forEachIndexed { index, entry ->
        val all = entry.words.orEmpty()
        val main = all.filterNot { it.isBackground }.ifEmpty { all }
        val backing = if (all.any { !it.isBackground }) all.filter { it.isBackground } else emptyList()
        var words = main.toWords()
        val nextStart = timed.getOrNull(index + 1)?.time ?: Long.MAX_VALUE
        val start = words.firstOrNull()?.first()?.startMs ?: entry.time
        val end = words.lastOrNull()?.last()?.endMs
            ?: minOf(nextStart, start + DEFAULT_LINE_MS).coerceAtLeast(start + 1L)
        if (words.isEmpty()) {
            words = entry.text.trim().split(Regex("\\s+")).map { listOf(KaraokeSpan(it, start, start + 1L)) }
        }
        if (start - previousEnd >= INTERLUDE_MIN_MS) {
            rows.add(KaraokeRow(previousEnd, start, "", emptyList()))
        }
        rows.add(
            KaraokeRow(
                startMs = start,
                endMs = end,
                text = words.joinToString(" ") { word -> word.joinToString("") { it.text } },
                words = words,
                backing = backing.toWords(),
                align = agentAlignment(entry.agent),
                sourceIndex = timedIndices[index],
                romanized = entry.romanizedText,
                translated = entry.translatedText
            )
        )
        previousEnd = maxOf(previousEnd, end)
    }
    return rows
}

internal fun instrumentalGapAfter(lyrics: List<LyricsEntry>, index: Int): LongRange? {
    val next = lyrics.getOrNull(index + 1) ?: return null
    if (next.time < 0L || next.text.isBlank()) return null
    val entry = lyrics.getOrNull(index)
    val start = when {
        entry == null -> 0L
        entry.time < 0L -> return null
        entry.text.isBlank() -> entry.time
        else -> entry.time + DEFAULT_LINE_MS
    }
    return (start..next.time).takeIf { next.time - start >= INTERLUDE_MIN_MS }
}

internal fun karaokeProgress(positionMs: Long, startMs: Long, endMs: Long): Float =
    ((positionMs - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

@Composable
fun KaraokeWordByWordView(
    lyrics: List<LyricsEntry>,
    basePositionMs: () -> Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onSeekTo: (Long) -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    textSizeSp: Int = 30,
    lineBlur: Boolean = true,
    syncOffsetMs: Int = 0,
    browsing: Boolean = false,
    selectionMode: Boolean = false,
    selectedIndices: Set<Int> = emptySet(),
    onLongPress: (Int) -> Unit = {},
    onToggleSelect: (Int) -> Unit = {}
) {
    val rows = remember(lyrics) { buildKaraokeRows(lyrics) }
    val smoothPosition = rememberSmoothPositionState(
        basePositionMsProvider = basePositionMs,
        isPlaying = isPlaying,
        playbackSpeed = playbackSpeed,
    )
    val position = { (smoothPosition.value + syncOffsetMs).coerceAtLeast(0L) }

    val focusIndex by remember(rows, syncOffsetMs) {
        derivedStateOf {
            val now = position()
            val singing = rows.indexOfFirst { now >= it.startMs && now < it.endMs }
            if (singing >= 0) singing else rows.indexOfLast { it.startMs <= now }.coerceAtLeast(0)
        }
    }

    val listState = rememberLazyListState()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val centerPadding = maxHeight / 2
        val hasCentered = remember(rows) { booleanArrayOf(false) }

        LaunchedEffect(focusIndex, browsing, rows) {
            if (!browsing && rows.isNotEmpty()) {
                val animate = hasCentered[0]
                hasCentered[0] = true
                listState.keepCentered(focusIndex, animate)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = centerPadding, bottom = centerPadding)
        ) {
            itemsIndexed(rows) { index, row ->
                val singing by remember(row, syncOffsetMs) {
                    derivedStateOf { position().let { it >= row.startMs && it < row.endMs } }
                }
                if (row.isInterlude) {
                    InstrumentalInterludeRow(row.startMs, row.endMs, singing, position, accentColor)
                } else {
                    KaraokeLine(
                        row = row,
                        active = singing || index == focusIndex,
                        distance = kotlin.math.abs(index - focusIndex),
                        browsing = browsing,
                        lineBlur = lineBlur,
                        textSizeSp = textSizeSp,
                        accentColor = accentColor,
                        position = position,
                        selectionMode = selectionMode,
                        selected = row.sourceIndex in selectedIndices,
                        onLongPress = { onLongPress(row.sourceIndex) },
                        onClick = {
                            if (selectionMode) {
                                onToggleSelect(row.sourceIndex)
                            } else {
                                onSeekTo((row.startMs - syncOffsetMs).coerceAtLeast(0L))
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KaraokeLine(
    row: KaraokeRow,
    active: Boolean,
    distance: Int,
    browsing: Boolean,
    lineBlur: Boolean,
    textSizeSp: Int,
    accentColor: Color,
    position: () -> Long,
    selectionMode: Boolean,
    selected: Boolean,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "line_press"
    )
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val unsungColor = when {
        selected -> contentColor
        active -> contentColor.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scale by animateFloatAsState(
        targetValue = if (active) 1f else 0.86f,
        animationSpec = SoftSpring,
        label = "line_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = when {
            active || selected -> 1f
            browsing -> 0.85f
            distance <= 1 -> 0.50f
            distance == 2 -> 0.28f
            else -> 0.18f
        },
        animationSpec = SoftSpring,
        label = "line_alpha"
    )
    val blur by animateDpAsState(
        targetValue = if (!lineBlur || active || browsing) 0.dp else (distance * 1.5f).coerceAtMost(6f).dp,
        animationSpec = spring(stiffness = 90f),
        label = "line_blur"
    )
    val style = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = textSizeSp.sp,
        lineHeight = (textSizeSp * 1.22f).sp
    )
    val backingStyle = style.copy(fontSize = (textSizeSp * 0.65f).sp, lineHeight = (textSizeSp * 0.65f + 6).sp)
    val space = with(LocalDensity.current) { (textSizeSp * 0.28f).sp.toDp() }
    val arrangement = Arrangement.spacedBy(space, row.align)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale * pressScale
                scaleY = scale * pressScale
                this.alpha = alpha
                transformOrigin = TransformOrigin(
                    pivotFractionX = when (row.align) {
                        Alignment.End -> 1f
                        Alignment.CenterHorizontally -> 0.5f
                        else -> 0f
                    },
                    pivotFractionY = 0.5f
                )
            }
            .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lineBlur && !browsing && blur > 0.15.dp) Modifier.blur(blur) else Modifier)
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium)
                } else Modifier
            )
            .then(if (selectionMode) Modifier.semantics { this.selected = selected } else Modifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                hapticFeedbackEnabled = false,
                onLongClickLabel = stringResource(R.string.lyrics_select_verse),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(modifier = Modifier.clearAndSetSemantics { contentDescription = row.text }) {
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = arrangement) {
                    row.words.forEach { KaraokeWord(it, active, style, accentColor, unsungColor, position) }
                }
                if (row.backing.isNotEmpty()) {
                    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = arrangement) {
                        row.backing.forEach { KaraokeWord(it, active, backingStyle, accentColor, unsungColor, position) }
                    }
                }
            }
        }
        LyricSubLines(
            romanized = row.romanized,
            translated = row.translated,
            textSizeSp = textSizeSp,
            textAlign = when (row.align) {
                Alignment.End -> TextAlign.End
                Alignment.CenterHorizontally -> TextAlign.Center
                else -> TextAlign.Start
            },
            color = if (selected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun KaraokeWord(
    spans: List<KaraokeSpan>,
    active: Boolean,
    style: TextStyle,
    accentColor: Color,
    unsungColor: Color,
    position: () -> Long
) {
    val startMs = spans.first().startMs
    val endMs = spans.last().endMs
    val singing by remember(spans, active) {
        derivedStateOf { active && position().let { it >= startMs && it < endMs } }
    }
    val reached by remember(spans, active) {
        derivedStateOf { active && position() >= startMs }
    }
    val lift by animateFloatAsState(
        targetValue = if (reached) 1f else 0f,
        animationSpec = SoftSpring,
        label = "word_lift"
    )
    val swell by animateFloatAsState(
        targetValue = if (singing) 1f else 0f,
        animationSpec = SoftSpring,
        label = "word_swell"
    )
    val wave = endMs - startMs >= WAVE_MIN_MS &&
        spans.sumOf { it.text.length } <= WAVE_MAX_CHARS &&
        spans.all { span -> span.text.all { it.code < 0x250 || it == '’' } }

    Row(
        modifier = Modifier.graphicsLayer {
            scaleX = 1f + 0.04f * swell
            scaleY = 1f + 0.04f * swell
            translationY = -2.dp.toPx() * lift
            transformOrigin = TransformOrigin(0.5f, 1f)
        }
    ) {
        spans.forEach { span ->
            val progress = { if (active) karaokeProgress(position(), span.startMs, span.endMs) else 0f }
            if (wave) {
                span.text.forEachIndexed { index, char ->
                    val letter = { (progress() * span.text.length - index).coerceIn(0f, 1f) }
                    KaraokeText(
                        text = char.toString(),
                        progress = letter,
                        style = style,
                        accentColor = accentColor,
                        unsungColor = unsungColor,
                        modifier = Modifier.graphicsLayer {
                            val phase = ((progress() * (span.text.length + 2) - index) / 3f).coerceIn(0f, 1f)
                            val rise = sin(phase * PI).toFloat()
                            translationY = -4.dp.toPx() * rise
                            scaleX = 1f + 0.06f * rise
                            scaleY = 1f + 0.06f * rise
                        }
                    )
                }
            } else {
                KaraokeText(span.text, progress, style, accentColor, unsungColor)
            }
        }
    }
}

@Composable
private fun KaraokeText(
    text: String,
    progress: () -> Float,
    style: TextStyle,
    accentColor: Color,
    unsungColor: Color,
    modifier: Modifier = Modifier
) {
    val layout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val sung = lerp(LocalContentColor.current, accentColor, 0.3f)
    Text(
        text = text,
        style = style,
        color = unsungColor,
        softWrap = false,
        onTextLayout = { layout[0] = it },
        modifier = modifier.drawWithContent {
            drawContent()
            val result = layout[0] ?: return@drawWithContent
            val fraction = progress()
            if (fraction <= 0f) return@drawWithContent
            val feather = size.height * 1.2f
            val edge = fraction * (size.width + feather)
            drawText(
                textLayoutResult = result,
                brush = Brush.horizontalGradient(
                    colors = listOf(sung, sung.copy(alpha = 0f)),
                    startX = edge - feather,
                    endX = edge
                ),
                shadow = Shadow(accentColor.copy(alpha = 0.6f), Offset.Zero, size.height * 0.35f)
            )
        }
    )
}

@Composable
internal fun InstrumentalInterludeRow(
    startMs: Long,
    endMs: Long,
    visible: Boolean,
    position: () -> Long,
    accentColor: Color
) {
    val color = lerp(MaterialTheme.colorScheme.onSurface, accentColor, 0.3f)
    Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        if (visible) {
            Canvas(modifier = Modifier.padding(vertical = 12.dp).width(56.dp).height(16.dp)) {
                val now = position()
                val progress = karaokeProgress(now, startMs, endMs)
                val breath = 1f + 0.18f * sin(now / 1000f * PI.toFloat())
                repeat(3) { index ->
                    val lit = (progress * 3f - index).coerceIn(0f, 1f)
                    drawCircle(
                        color = color.copy(alpha = 0.3f + 0.7f * lit),
                        radius = 4.dp.toPx() * breath,
                        center = Offset((14 + index * 14).dp.toPx(), size.height / 2f)
                    )
                }
            }
        }
    }
}
