package com.example.tsuki.ui.player

import androidx.compose.runtime.SideEffect
import com.example.tsuki.ui.components.LocalTrackFlight
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
        }.getOrDefault(false)
    }
}

@Composable
fun Modifier.playerChromeStagger(translate: Boolean = true): Modifier {
    val handoff = LocalPlayerArtworkHandoff.current ?: return this
    return graphicsLayer {
        if (!handoff.reducedMotion) {
            val chrome = computeTransitionChromeAlphas(handoff.progressProvider())
            alpha = chrome.fullChromeAlpha
            if (translate) translationY = chrome.fullChromeOffsetDp.dp.toPx()
        }
    }
}

@Composable
fun Modifier.playerBackdropFade(): Modifier {
    val handoff = LocalPlayerArtworkHandoff.current ?: return this
    return graphicsLayer {
        alpha = backdropFadeAlpha(handoff.progressProvider(), handoff.isOverlayActive)
    }
}

@Composable
fun PlayerArtworkMorphOverlay() {
    val handoff = LocalPlayerArtworkHandoff.current ?: return
    val flight = LocalTrackFlight.current
    val requested = flight?.request != null
    val flightTarget = if (requested) handoff.targetBounds else null
    DisposableEffect(handoff) {
        onDispose { handoff.externalFlight = false }
    }
    SideEffect {
        handoff.externalFlight = requested
        if (flightTarget != null) flight?.target = flightTarget
    }
    if (requested || !handoff.isOverlayActive) return
    val bitmap = handoff.imageBitmap ?: return
    val source = handoff.sourceBounds ?: return
    val target = handoff.targetBounds ?: return
    val presentation = handoff.targetPresentation
    val sourceCorner = handoff.sourceCornerDp
    val targetCorner = handoff.targetCornerDp
    val spec = {
        computeTransitionArtworkSpec(source, target, sourceCorner, targetCorner, presentation, handoff.progressProvider())
    }
    val scrimColor = MaterialTheme.colorScheme.scrim
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .layout { measurable, constraints ->
                val rect = spec().rect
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
                val current = spec()
                shape = RoundedCornerShape(current.cornerDp.dp)
                clip = true
                shadowElevation = current.shadowDp.dp.toPx()
                if (presentation == PlayerArtworkPresentation.IMMERSIVE) {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }
            .drawWithContent {
                drawContent()
                val strength = spec().bottomScrimAlpha
                if (strength > 0f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black,
                            0.56f to Color.Black,
                            0.82f to Color.Black.copy(alpha = 1f - 0.70f * strength),
                            1.0f to Color.Black.copy(alpha = 1f - strength)
                        ),
                        blendMode = BlendMode.DstIn
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to scrimColor.copy(alpha = 0.44f * strength),
                            0.24f to Color.Transparent
                        )
                    )
                }
            }
    )
}
