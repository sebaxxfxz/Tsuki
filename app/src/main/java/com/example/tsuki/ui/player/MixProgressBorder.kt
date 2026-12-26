package com.example.tsuki.ui.player

import androidx.compose.runtime.FloatState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private const val TRACK_ALPHA = 0.28f
private const val CONTOUR_SAMPLES = 240

internal fun contourSegments(
    start: Float,
    length: Float,
    progress: Float,
    clockwise: Boolean
): List<Pair<Float, Float>> {
    val arc = length * progress.coerceIn(0f, 1f)
    if (arc >= length) return listOf(0f to length)
    val from = if (clockwise) start else start - arc
    val to = from + arc
    return when {
        from < 0f -> listOf(length + from to length, 0f to to)
        to > length -> listOf(from to length, 0f to to - length)
        else -> listOf(from to to)
    }
}

internal fun Modifier.mixProgressBorder(
    shape: Shape,
    color: Color,
    progress: FloatState,
    alpha: State<Float>
): Modifier = drawWithCache {
    val strokeWidth = 2.5.dp.toPx()
    val inner = Size(
        (size.width - strokeWidth).coerceAtLeast(1f),
        (size.height - strokeWidth).coerceAtLeast(1f)
    )
    val contour = Path().apply {
        addOutline(shape.createOutline(inner, layoutDirection, this@drawWithCache))
        translate(Offset(strokeWidth / 2f, strokeWidth / 2f))
    }
    val measure = PathMeasure().apply { setPath(contour, true) }
    val length = measure.length
    val topCenter = Offset(size.width / 2f, strokeWidth / 2f)
    val nearest = (0 until CONTOUR_SAMPLES).map { it * length / CONTOUR_SAMPLES }
        .minBy { (measure.getPosition(it) - topCenter).getDistanceSquared() }
    val clockwise = measure.getTangent(nearest).x >= 0f
    val offset = topCenter.x - measure.getPosition(nearest).x
    val start = (nearest + if (clockwise) offset else -offset).coerceIn(0f, length)
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    val segment = Path()
    onDrawBehind {
        val visible = alpha.value.coerceIn(0f, 1f)
        if (visible <= 0f) return@onDrawBehind
        drawPath(contour, color, alpha = visible * TRACK_ALPHA, style = stroke)
        val current = progress.floatValue
        if (current < 0f) return@onDrawBehind
        segment.rewind()
        contourSegments(start, length, current.coerceAtLeast(1f / length), clockwise).forEach { (from, to) ->
            measure.getSegment(from, to, segment, true)
        }
        drawPath(segment, color, alpha = visible, style = stroke)
    }
}
