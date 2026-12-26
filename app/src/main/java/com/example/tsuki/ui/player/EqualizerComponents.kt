package com.example.tsuki.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.example.tsuki.R
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.theme.tabularNums
import java.util.Locale
import kotlin.math.abs

private val PlotInset = 20.dp
private val ScaleLabelInset = 12.dp
private val ScrollingBandWidth = 56.dp
private const val MaxFittedBands = 6

private fun levelFraction(level: Float, minLevel: Int, maxLevel: Int): Float =
    ((level - minLevel) / (maxLevel - minLevel).coerceAtLeast(1)).coerceIn(0f, 1f)

private fun Path.setEqCurve(ys: FloatArray, width: Float) {
    reset()
    val step = width / ys.size
    val slopes = FloatArray(ys.size) { i ->
        if (i == 0 || i == ys.lastIndex) return@FloatArray 0f
        val before = ys[i] - ys[i - 1]
        val after = ys[i + 1] - ys[i]
        if (before * after <= 0f) 0f else {
            val limit = 3f * minOf(abs(before), abs(after))
            ((before + after) / 2f).coerceIn(-limit, limit)
        }
    }
    moveTo(0f, ys[0])
    lineTo(step / 2f, ys[0])
    for (i in 0 until ys.lastIndex) {
        val x = step * (i + 0.5f)
        cubicTo(
            x + step / 3f, ys[i] + slopes[i] / 3f,
            x + step * 2f / 3f, ys[i + 1] - slopes[i + 1] / 3f,
            x + step, ys[i + 1]
        )
    }
    lineTo(width, ys.last())
}

private fun DrawScope.drawEqCurve(
    ys: FloatArray,
    zeroY: Float,
    stroke: Path,
    fill: Path,
    startColor: Color,
    endColor: Color,
    strokeWidth: Dp
) {
    stroke.setEqCurve(ys, size.width)
    fill.reset()
    fill.addPath(stroke)
    fill.lineTo(size.width, zeroY)
    fill.lineTo(0f, zeroY)
    fill.close()
    drawPath(fill, Brush.horizontalGradient(listOf(startColor.copy(alpha = 0.28f), endColor.copy(alpha = 0.28f))))
    drawPath(
        path = stroke,
        brush = Brush.horizontalGradient(listOf(startColor, endColor)),
        style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
    )
}

@Composable
internal fun EqBandsPanel(
    bandLevels: List<Int>,
    centerFreqMiliHz: List<Int>,
    minLevel: Int,
    maxLevel: Int,
    enabled: Boolean,
    onLevelChange: (Int, Int) -> Unit,
    onLevelChangeFinished: () -> Unit,
    onLevelReset: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var draggedBand by remember { mutableIntStateOf(-1) }
    val animatedLevels = bandLevels.mapIndexed { index, level ->
        animateFloatAsState(
            targetValue = level.toFloat(),
            animationSpec = if (draggedBand == index) snap() else M3MotionTokens.spatialDefault(),
            label = "eqBandLevel"
        )
    }
    val fitted = bandLevels.size <= MaxFittedBands

    Row(modifier = modifier) {
        EqDbScale(minLevel = minLevel, maxLevel = maxLevel, modifier = Modifier.fillMaxHeight())
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(if (fitted) Modifier else Modifier.horizontalScroll(rememberScrollState()))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(if (fitted) Modifier.fillMaxWidth() else Modifier.width(ScrollingBandWidth * bandLevels.size))
            ) {
                EqPlotColumn(modifier = Modifier.fillMaxSize()) {
                    EqCurveBackground(
                        levels = animatedLevels,
                        minLevel = minLevel,
                        maxLevel = maxLevel,
                        enabled = enabled,
                        modifier = Modifier.fillMaxSize().padding(vertical = PlotInset)
                    )
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    bandLevels.forEachIndexed { index, level ->
                        EqBandColumn(
                            level = level,
                            animatedLevel = animatedLevels[index],
                            centerFreqMiliHz = centerFreqMiliHz.getOrNull(index) ?: 0,
                            minLevel = minLevel,
                            maxLevel = maxLevel,
                            enabled = enabled,
                            nodeColor = lerp(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary,
                                index / bandLevels.lastIndex.coerceAtLeast(1).toFloat()
                            ),
                            dragging = draggedBand == index,
                            onDraggingChange = { dragging ->
                                if (dragging) draggedBand = index else if (draggedBand == index) draggedBand = -1
                            },
                            onValueChange = { onLevelChange(index, it.toInt()) },
                            onValueChangeFinished = onLevelChangeFinished,
                            onDoubleTapReset = { onLevelReset(index) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqPlotColumn(
    modifier: Modifier = Modifier,
    topLabel: String = "",
    bottomLabel: String = "",
    highlighted: Boolean = false,
    topColor: Color = Color.Unspecified,
    content: @Composable BoxScope.() -> Unit
) {
    val labelStyle = MaterialTheme.typography.labelSmall.tabularNums()
    val pillColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.primary.copy(alpha = if (highlighted) 1f else 0f),
        animationSpec = M3MotionTokens.effectsFast(),
        label = "eqBandPill"
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = CircleShape, color = pillColor) {
            Text(
                text = topLabel,
                style = labelStyle,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else topColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Box(modifier = Modifier.weight(1f), content = content)
        Text(
            text = bottomLabel,
            style = labelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun EqDbScale(minLevel: Int, maxLevel: Int, modifier: Modifier = Modifier) {
    val zeroBias = 1f - 2f * levelFraction(0f, minLevel, maxLevel)
    EqPlotColumn(modifier = modifier.clearAndSetSemantics { }) {
        listOf(maxLevel to -1f, 0 to zeroBias, minLevel to 1f).forEach { (level, bias) ->
            Text(
                text = if (level == 0) "0" else String.format(Locale.US, "%+d", level / 100),
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .align(BiasAlignment(1f, bias))
                    .padding(end = 4.dp, top = ScaleLabelInset, bottom = ScaleLabelInset)
            )
        }
    }
}

@Composable
private fun EqCurveBackground(
    levels: List<State<Float>>,
    minLevel: Int,
    maxLevel: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val startColor by animateColorAsState(
        targetValue = if (enabled) scheme.primary else scheme.outline,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqCurveStart"
    )
    val endColor by animateColorAsState(
        targetValue = if (enabled) scheme.tertiary else scheme.outline,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqCurveEnd"
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val strokePath = remember { Path() }
    val fillPath = remember { Path() }

    Canvas(modifier = modifier) {
        val zeroY = size.height * (1f - levelFraction(0f, minLevel, maxLevel))
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        listOf(0f, zeroY, size.height).forEach { y ->
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = if (y == zeroY) null else dash
            )
        }
        if (levels.isEmpty()) return@Canvas

        val ys = FloatArray(levels.size) { size.height * (1f - levelFraction(levels[it].value, minLevel, maxLevel)) }
        drawEqCurve(ys, zeroY, strokePath, fillPath, startColor, endColor, 4.dp)
    }
}

@Composable
internal fun EqPresetCard(
    label: String,
    levels: List<Int>,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        targetValue = if (selected) 32.dp else 16.dp,
        animationSpec = M3MotionTokens.spatialDefault(),
        label = "eqPresetCorner"
    )
    val container by animateColorAsState(
        targetValue = if (selected && enabled) scheme.primaryContainer else scheme.surfaceContainerHigh,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqPresetContainer"
    )
    val strokePath = remember { Path() }
    val fillPath = remember { Path() }
    val startColor = if (enabled) scheme.primary else scheme.outline
    val endColor = if (enabled) scheme.tertiary else scheme.outline
    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(corner),
        color = container,
        contentColor = if (selected && enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        modifier = modifier.semantics { role = Role.RadioButton }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Canvas(modifier = Modifier.fillMaxWidth().height(40.dp)) {
                val ys = FloatArray(levels.size) { size.height * (1f - levelFraction(levels[it].toFloat(), -800, 800)) }
                drawEqCurve(ys, size.height / 2f, strokePath, fillPath, startColor, endColor, 3.dp)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun EqBandColumn(
    level: Int,
    animatedLevel: State<Float>,
    centerFreqMiliHz: Int,
    minLevel: Int,
    maxLevel: Int,
    enabled: Boolean,
    nodeColor: Color,
    dragging: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onDoubleTapReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val frequency = formatFreq(centerFreqMiliHz)
    EqPlotColumn(
        modifier = modifier,
        topLabel = String.format(Locale.US, "%+.1f", level / 100f),
        bottomLabel = frequency,
        highlighted = dragging,
        topColor = if (enabled && level != 0) nodeColor else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        EqBandNode(
            value = level.toFloat(),
            animatedValue = animatedLevel,
            label = frequency,
            nodeColor = nodeColor,
            dragging = dragging,
            onDraggingChange = onDraggingChange,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            onDoubleTapReset = onDoubleTapReset,
            minLevel = minLevel,
            maxLevel = maxLevel,
            enabled = enabled,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun EqBandNode(
    value: Float,
    animatedValue: State<Float>,
    label: String,
    nodeColor: Color,
    dragging: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onDoubleTapReset: () -> Unit,
    minLevel: Int,
    maxLevel: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor by animateColorAsState(
        targetValue = if (enabled) nodeColor else MaterialTheme.colorScheme.outline,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqNodeColor"
    )
    val coreColor = MaterialTheme.colorScheme.surfaceContainer
    val nodeRadius = animateDpAsState(
        targetValue = if (dragging) 18.dp else 12.dp,
        animationSpec = M3MotionTokens.spatialFast(),
        label = "eqNodeRadius"
    )
    val insetPx = with(LocalDensity.current) { PlotInset.toPx() }
    val haptic = LocalHapticFeedback.current

    var lastSign by remember { mutableIntStateOf(0) }
    val latestValue by rememberUpdatedState(value)
    val latestOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTapReset)

    fun signOf(level: Float): Int = if (level > 40f) 1 else if (level < -40f) -1 else 0

    fun emitFromY(y: Float, height: Int) {
        val trackHeight = (height - insetPx * 2f).coerceAtLeast(1f)
        val fraction = (1f - (y - insetPx) / trackHeight).coerceIn(0f, 1f)
        val newValue = minLevel + fraction * (maxLevel - minLevel)
        val newSign = signOf(newValue)
        if (newSign != lastSign && lastSign != 0) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastSign = newSign
        latestOnValueChange(newValue)
    }

    Canvas(
        modifier = modifier
            .semantics {
                contentDescription = label
                stateDescription = formatDb(value / 100f)
                progressBarRangeInfo = ProgressBarRangeInfo(value, minLevel.toFloat()..maxLevel.toFloat())
                if (enabled) {
                    setProgress { target ->
                        latestOnValueChange(target.coerceIn(minLevel.toFloat(), maxLevel.toFloat()))
                        latestOnFinished()
                        true
                    }
                } else {
                    disabled()
                }
            }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(minLevel, maxLevel, insetPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                                if (start != null) {
                                    lastSign = signOf(latestValue)
                                    latestOnDraggingChange(true)
                                    try {
                                        emitFromY(start.position.y, size.height)
                                        verticalDrag(start.id) { change ->
                                            change.consume()
                                            emitFromY(change.position.y, size.height)
                                        }
                                    } finally {
                                        latestOnDraggingChange(false)
                                        latestOnFinished()
                                    }
                                }
                            }
                        }
                        .pointerInput(minLevel, maxLevel, insetPx) {
                            detectTapGestures(
                                onDoubleTap = { latestOnDoubleTap() },
                                onTap = { offset ->
                                    lastSign = signOf(latestValue)
                                    emitFromY(offset.y, size.height)
                                    latestOnFinished()
                                }
                            )
                        }
                } else Modifier
            )
            .padding(vertical = PlotInset)
    ) {
        val center = Offset(size.width / 2f, size.height * (1f - levelFraction(animatedValue.value, minLevel, maxLevel)))
        val radius = nodeRadius.value.toPx()
        drawCircle(color = activeColor.copy(alpha = 0.24f), radius = radius + 6.dp.toPx(), center = center)
        drawCircle(color = activeColor, radius = radius, center = center)
        drawCircle(color = coreColor, radius = radius * 0.4f, center = center)
    }
}

@Composable
internal fun EqEffectItem(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    value: Int,
    valueLabel: String,
    supported: Boolean,
    eqEnabled: Boolean,
    onValueChange: (Int) -> Unit,
    onFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1000f,
    neutralValue: Int = 0
) {
    val enabled = eqEnabled && supported
    val active = enabled && value != neutralValue
    val pillColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqEffectPill"
    )
    val pillContent by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqEffectPillContent"
    )
    M3SegmentedCardItem(
        index = index,
        count = count,
        icon = icon,
        title = title,
        subtitle = if (supported) null else stringResource(R.string.eq_unavailable),
        active = active,
        iconContainerColor = pillColor,
        iconTint = pillContent,
        trailing = {
            Surface(shape = CircleShape, color = pillColor) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelLarge.tabularNums(),
                    color = pillContent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        },
        contentBelow = {
            Slider(
                value = value.toFloat().coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = { onValueChange(it.toInt()) },
                onValueChangeFinished = onFinished,
                valueRange = valueRange,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.tertiary,
                    activeTrackColor = MaterialTheme.colorScheme.tertiary,
                    inactiveTrackColor = MaterialTheme.colorScheme.tertiaryContainer
                ),
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .semantics {
                        contentDescription = title
                        stateDescription = valueLabel
                    }
            )
        }
    )
}

private fun formatFreq(miliHz: Int): String {
    val hz = miliHz / 1000
    return when {
        hz >= 1000 -> String.format(Locale.US, "%.1fk", hz / 1000f)
        else -> "${hz}Hz"
    }
}

internal fun formatDb(db: Float): String =
    String.format(Locale.US, "%+.1fdB", db)
