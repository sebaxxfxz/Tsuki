package com.example.tsuki.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TrackFlightOverlay(flight: TrackFlight, progressProvider: () -> Float) {
    val request = flight.request ?: return
    AsyncImage(
        model = rememberListImageModel(request.track.artworkUrl),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .layout { measurable, constraints ->
                val rect = flight.target?.let { interpolateDockRect(request.bounds, it, progressProvider()) }
                    ?: request.bounds
                val placeable = measurable.measure(
                    Constraints.fixed(
                        rect.width.roundToInt().coerceAtLeast(1),
                        rect.height.roundToInt().coerceAtLeast(1)
                    )
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(rect.left.roundToInt(), rect.top.roundToInt())
                }
            }
            .graphicsLayer {
                val target = flight.target
                if (target == null) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val progress = progressProvider().coerceIn(0f, 1f)
                val square = abs(target.width - target.height) < 2f
                if (!square) compositingStrategy = CompositingStrategy.Offscreen
                shape = RoundedCornerShape(lerp(request.cornerDp, if (square) 20f else 0f, progress).dp)
                clip = true
            }
            .drawWithContent {
                drawContent()
                val target = flight.target ?: return@drawWithContent
                if (abs(target.width - target.height) < 2f) return@drawWithContent
                val strength = progressProvider().coerceIn(0f, 1f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.56f to Color.Black,
                        0.82f to Color.Black.copy(alpha = 1f - 0.70f * strength),
                        1.0f to Color.Black.copy(alpha = 1f - strength)
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    )
}
