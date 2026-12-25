package com.example.tsuki.ui.player

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.example.tsuki.ui.components.M3MotionTokens
import kotlinx.coroutines.delay

private const val CONTROLS_IDLE_TIMEOUT_MS = 4_000L
private const val BACKDROP_VEIL_ALPHA = 0.5f
private const val MINI_CORNER_DP = 10f
private val StageSpring = spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.001f)

@Composable
internal fun LyricsBlurBackdrop(artworkUrl: String?, visible: Boolean) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = StageSpring,
        label = "lyricsBackdrop"
    )
    val isShown by remember { derivedStateOf { alpha > 0.001f } }
    if (!isShown) return
    val context = LocalContext.current
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
        Crossfade(targetState = artworkUrl, animationSpec = M3MotionTokens.effectsDefault(), label = "lyricsBackdropArt") { url ->
            AsyncImage(
                model = remember(url) {
                    ImageRequest.Builder(context).data(url).size(if (canBlur) 160 else 24).build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.2f
                        scaleY = 1.2f
                    }
                    .then(if (canBlur) Modifier.blur(48.dp) else Modifier)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = BACKDROP_VEIL_ALPHA))
        )
    }
}

@Composable
internal fun PlayerCoverFlight(
    artworkUrl: String?,
    open: Boolean,
    enabled: Boolean,
    presentation: PlayerArtworkPresentation
) {
    val handoff = LocalPlayerArtworkHandoff.current ?: return
    val canFly = enabled && !rememberReducedMotion() && !artworkUrl.isNullOrBlank()
    val isFirstRun = remember(handoff) { booleanArrayOf(true) }
    LaunchedEffect(handoff, open, canFly) {
        val target = if (open) 1f else 0f
        if (isFirstRun[0] || !canFly || handoff.heroTarget == null) {
            isFirstRun[0] = false
            handoff.coverFlight.snapTo(target)
        } else {
            handoff.coverFlight.animateTo(target, StageSpring)
        }
    }
    if (!handoff.isCoverFlying) return
    val lastRects = remember { arrayOfNulls<Rect>(2) }
    val spec = {
        handoff.miniTarget?.let { lastRects[0] = it }
        handoff.heroTarget?.let { lastRects[1] = it }
        val hero = lastRects[1] ?: Rect.Zero
        computeTransitionArtworkSpec(
            source = lastRects[0] ?: hero,
            target = hero,
            sourceCornerDp = MINI_CORNER_DP,
            targetCornerDp = handoff.heroCornerDp,
            presentation = presentation,
            progress = 1f - handoff.coverFlight.value
        )
    }
    val morphModifier = Modifier.artworkMorph(presentation, MaterialTheme.colorScheme.scrim, spec)
    val bitmap = handoff.imageBitmap?.takeIf { handoff.matches(artworkUrl) }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = morphModifier)
    } else {
        AsyncImage(model = artworkUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = morphModifier)
    }
}

internal class IdleControlsState(val hidden: Boolean, val touchModifier: Modifier)

@Composable
internal fun rememberIdleControlsState(enabled: Boolean): IdleControlsState {
    val accessibilityManager = LocalAccessibilityManager.current
    var hidden by remember { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(enabled, touches) {
        if (!enabled) {
            hidden = false
            return@LaunchedEffect
        }
        delay(
            accessibilityManager?.calculateRecommendedTimeoutMillis(CONTROLS_IDLE_TIMEOUT_MS, containsControls = true)
                ?: CONTROLS_IDLE_TIMEOUT_MS
        )
        hidden = true
    }
    val touchModifier = if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touches++
            var isTap = true
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) isTap = false
            } while (event.changes.any { it.pressed })
            touches++
            if (isTap) hidden = false
        }
    }
    return IdleControlsState(enabled && hidden, touchModifier)
}
