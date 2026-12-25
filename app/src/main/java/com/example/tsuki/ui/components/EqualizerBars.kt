package com.example.tsuki.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun EqualizerBars(animate: Boolean, color: Color, label: String) {
    val phase = if (animate) {
        rememberInfiniteTransition(label = "equalizer").animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "equalizerPhase"
        )
    } else null
    Canvas(Modifier.size(14.dp).semantics { contentDescription = label }) {
        val barWidth = size.width / 5f
        repeat(3) { bar ->
            val level = phase?.let { 0.65f + 0.35f * sin(it.value + bar * 2.1f) } ?: listOf(0.55f, 0.9f, 0.4f)[bar]
            val barHeight = size.height * level
            drawRoundRect(
                color = color,
                topLeft = Offset(bar * barWidth * 2f, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}
