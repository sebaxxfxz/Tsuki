package com.example.tsuki.ui.player

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.example.tsuki.ui.components.artworkCandidateUrls
import com.example.tsuki.ui.components.rememberHiResImageModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

private const val SILK_PRISM_SHADER = """
uniform shader composable;
uniform float2 uResolution;
uniform float uProgress;
uniform float uDirection;

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    half4 color = composable.eval(fragCoord);

    float p = clamp(uProgress, 0.0, 1.0);
    if (p >= 0.999) {
        return color;
    }

    float axis = uDirection >= 0.0 ? ((1.0 - uv.x) * 0.78 + uv.y * 0.22) : (uv.x * 0.78 + uv.y * 0.22);
    float wave = sin(uv.y * 4.8 + p * 3.14159 + uDirection) * 0.055;
    float feather = 0.24;
    float front = mix(-feather - 0.08, 1.0 + feather + 0.08, p);
    float mask = 1.0 - smoothstep(front - feather, front + feather, axis + wave);

    float edgeDist = abs((axis + wave) - front);
    float rim = (1.0 - smoothstep(0.0, 0.11, edgeDist)) * sin(p * 3.14159) * 0.14;

    half3 litRgb = clamp(color.rgb + half3(rim, rim * 0.96, rim * 1.05) * color.a, half3(0.0), half3(1.0));
    return half4(litRgb * mask, color.a * mask);
}
"""

private const val SILK_ORGANIC_VEIL_SHADER = """
uniform shader composable;
uniform float2 uResolution;
uniform float uProgress;
uniform float uSeed;

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    half4 color = composable.eval(fragCoord);

    float p = clamp(uProgress, 0.0, 1.0);
    if (p <= 0.001) {
        return half4(0.0);
    }
    if (p >= 0.999) {
        return color;
    }

    float2 centered = uv - float2(0.5, 0.48);
    float radial = clamp(length(centered) * 1.15, 0.0, 1.0);
    float a = uSeed * 6.28318;
    float2 r1 = float2(uv.x * cos(a) - uv.y * sin(a), uv.x * sin(a) + uv.y * cos(a));
    float field = 0.50
        + 0.22 * sin(r1.x * 5.2 + uSeed * 3.1) * cos(r1.y * 4.6 - uSeed * 2.3)
        + 0.16 * sin((uv.x * 8.1 - uv.y * 6.7) + uSeed * 5.7)
        + 0.12 * cos((uv.x * 11.3 + uv.y * 9.4) - uSeed * 4.1);
    float pattern = clamp(field * 0.68 + radial * 0.32, 0.0, 1.0);

    float feather = 0.24;
    float threshold = mix(-feather, 1.0 + feather, p);
    float mask = 1.0 - smoothstep(threshold - feather, threshold + feather, pattern);

    return half4(color.rgb * mask, color.a * mask);
}
"""

private val SilkEase = CubicBezierEasing(0.22f, 0.0f, 0.34f, 1.0f)

internal enum class SilkTransitionMode {
    DIAGONAL_PRISM,
    ORGANIC_VEIL
}

internal data class SilkMotionSpec(
    val durationMs: Int,
    val useShader: Boolean,
    val maxBlurDp: Float,
    val blurCutoffFraction: Float,
    val maxSlideDp: Float,
    val useTransform: Boolean,
    val compactScaleDelta: Float
)

internal fun resolveSilkMotionSpec(
    compact: Boolean,
    reducedMotion: Boolean,
    sdkInt: Int
): SilkMotionSpec {
    if (reducedMotion) {
        return SilkMotionSpec(
            durationMs = 120,
            useShader = false,
            maxBlurDp = 0f,
            blurCutoffFraction = 0f,
            maxSlideDp = 0f,
            useTransform = false,
            compactScaleDelta = 0f
        )
    }
    if (compact) {
        return SilkMotionSpec(
            durationMs = 300,
            useShader = false,
            maxBlurDp = 0f,
            blurCutoffFraction = 0f,
            maxSlideDp = 0f,
            useTransform = true,
            compactScaleDelta = 0.02f
        )
    }
    val isApi33Plus = sdkInt >= Build.VERSION_CODES.TIRAMISU
    val isApi31To32 = sdkInt >= Build.VERSION_CODES.S && !isApi33Plus
    return SilkMotionSpec(
        durationMs = 800,
        useShader = isApi33Plus,
        maxBlurDp = when {
            isApi33Plus -> 7f
            isApi31To32 -> 5f
            else -> 0f
        },
        blurCutoffFraction = 0.55f,
        maxSlideDp = 24f,
        useTransform = true,
        compactScaleDelta = 0f
    )
}

private class SilkShaderEffectCache {
    private var lastMode: SilkTransitionMode? = null
    private var lastStep: Int = -1
    private var lastBlurStep: Int = -1
    private var lastWidth: Int = -1
    private var lastHeight: Int = -1
    private var lastDirection: Float = 0f
    private var lastSeed: Float = -1f
    private var effect: ComposeRenderEffect? = null

    fun getOrBuild(
        mode: SilkTransitionMode,
        progress: Float,
        width: Float,
        height: Float,
        direction: Float,
        seed: Float,
        blurPx: Float,
        prismShader: RuntimeShader?,
        organicShader: RuntimeShader?,
        fixedBlurEffect: RenderEffect?
    ): ComposeRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val wi = width.roundToInt()
        val hi = height.roundToInt()
        val step = (progress * 36f).roundToInt()
        val blurStep = if (mode == SilkTransitionMode.ORGANIC_VEIL) {
            (blurPx / 1.5f).roundToInt().coerceAtLeast(0)
        } else {
            if (blurPx > 0.6f) 1 else 0
        }
        if (effect != null &&
            lastMode == mode &&
            lastStep == step &&
            lastBlurStep == blurStep &&
            lastWidth == wi &&
            lastHeight == hi &&
            lastDirection == direction &&
            lastSeed == seed
        ) {
            return effect
        }
        val built = runCatching {
            val sweepEffect = when (mode) {
                SilkTransitionMode.DIAGONAL_PRISM -> {
                    val s = prismShader ?: return null
                    s.setFloatUniform("uResolution", width, height)
                    s.setFloatUniform("uProgress", progress)
                    s.setFloatUniform("uDirection", direction)
                    RenderEffect.createRuntimeShaderEffect(s, "composable")
                }
                SilkTransitionMode.ORGANIC_VEIL -> {
                    val s = organicShader ?: return null
                    s.setFloatUniform("uResolution", width, height)
                    s.setFloatUniform("uProgress", progress)
                    s.setFloatUniform("uSeed", seed)
                    RenderEffect.createRuntimeShaderEffect(s, "composable")
                }
            }
            val blurNode = when {
                mode == SilkTransitionMode.DIAGONAL_PRISM && blurStep > 0 -> fixedBlurEffect
                mode == SilkTransitionMode.ORGANIC_VEIL && blurPx > 0.8f ->
                    RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                else -> null
            }
            val chained = if (blurNode != null) {
                RenderEffect.createChainEffect(sweepEffect, blurNode)
            } else {
                sweepEffect
            }
            chained.asComposeRenderEffect()
        }.getOrNull()
        lastMode = mode
        lastStep = step
        lastBlurStep = blurStep
        lastWidth = wi
        lastHeight = hi
        lastDirection = direction
        lastSeed = seed
        effect = built
        return built
    }
}

@Stable
class SilkArtworkState(initialUrl: String? = null) {
    var currentUrl by mutableStateOf(initialUrl)
        internal set
    var outgoingUrl by mutableStateOf<String?>(null)
        internal set
    var direction by mutableFloatStateOf(1f)
        internal set
    val manualAnim = Animatable(1f)
    var isTransitioning by mutableStateOf(false)
        internal set
    internal var activeMode by mutableStateOf(SilkTransitionMode.DIAGONAL_PRISM)
    internal var veilSeed by mutableFloatStateOf(0.37f)

    internal fun prepareTransition(
        targetUrl: String?,
        enabled: Boolean,
        suppressOutgoing: Boolean,
        transitionDirection: Float
    ): Boolean {
        if (targetUrl == currentUrl) {
            return enabled && !suppressOutgoing && isTransitioning && manualAnim.value < 0.999f
        }
        val prev = currentUrl
        if (!enabled || suppressOutgoing || prev.isNullOrBlank() || targetUrl.isNullOrBlank()) {
            outgoingUrl = null
            currentUrl = targetUrl
            if (suppressOutgoing) {
                direction = if (transitionDirection >= 0f) 1f else -1f
            }
            isTransitioning = false
            activeMode = SilkTransitionMode.DIAGONAL_PRISM
            return false
        }
        outgoingUrl = prev
        currentUrl = targetUrl
        direction = if (transitionDirection >= 0f) 1f else -1f
        isTransitioning = true
        activeMode = SilkTransitionMode.DIAGONAL_PRISM
        return true
    }

    internal fun commitCrossfadeReveal(incomingUrl: String?, progress: Float) {
        if (incomingUrl.isNullOrBlank()) return
        val clamped = progress.coerceIn(0f, 1f)
        if (clamped >= 0.98f) {
            outgoingUrl = null
            currentUrl = incomingUrl
            isTransitioning = false
            activeMode = SilkTransitionMode.DIAGONAL_PRISM
        } else if (clamped > 0.01f) {
            if (currentUrl != incomingUrl) {
                outgoingUrl = currentUrl
            }
            currentUrl = incomingUrl
            isTransitioning = true
            activeMode = SilkTransitionMode.ORGANIC_VEIL
        }
    }

    internal fun markSettled() {
        outgoingUrl = null
        isTransitioning = false
        activeMode = SilkTransitionMode.DIAGONAL_PRISM
    }

    internal suspend fun snapToUrl(url: String?) {
        outgoingUrl = null
        currentUrl = url
        isTransitioning = false
        activeMode = SilkTransitionMode.DIAGONAL_PRISM
        manualAnim.snapTo(1f)
    }

    private val resolvedCandidateUrls = LinkedHashMap<String, String>()

    internal fun recordResolvedUrl(originalUrl: String?, resolvedUrl: String?) {
        if (originalUrl.isNullOrBlank() || resolvedUrl.isNullOrBlank()) return
        if (resolvedCandidateUrls.size >= 16 && !resolvedCandidateUrls.containsKey(originalUrl)) {
            val firstKey = resolvedCandidateUrls.keys.firstOrNull()
            if (firstKey != null) resolvedCandidateUrls.remove(firstKey)
        }
        resolvedCandidateUrls[originalUrl] = resolvedUrl
    }

    internal fun resolvedUrlFor(originalUrl: String?): String? {
        if (originalUrl.isNullOrBlank()) return null
        return resolvedCandidateUrls[originalUrl]
    }
}

@Composable
fun rememberSilkArtworkState(initialUrl: String? = null): SilkArtworkState {
    return remember { SilkArtworkState(initialUrl) }
}

internal fun resolveEffectiveSilkDurationMs(
    baseDurationMs: Int,
    durationScale: Float,
    reducedMotion: Boolean
): Int {
    if (reducedMotion || durationScale <= 0f) return 120
    val clampedScale = durationScale.coerceIn(1f, 1.5f)
    return (baseDurationMs * clampedScale).roundToInt().coerceAtLeast(160)
}

internal fun resolveCrossfadeRevealWindow(totalCrossfadeMs: Long): Pair<Long, Long> {
    val safeTotal = totalCrossfadeMs.coerceAtLeast(1_000L)
    val leadMs = minOf(600L, (safeTotal * 0.16f).roundToInt().toLong())
    val windowMs = minOf(2_600L, (safeTotal - leadMs).coerceAtLeast(1_000L))
    return leadMs to windowMs
}

internal fun resolveCrossfadeVisualProgress(
    elapsedSinceMixStartMs: Long,
    totalCrossfadeMs: Long
): Float {
    val (leadMs, windowMs) = resolveCrossfadeRevealWindow(totalCrossfadeMs)
    val raw = ((elapsedSinceMixStartMs - leadMs).toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
    val smooth = raw * raw * (3f - 2f * raw)
    return (0.72f * smooth + 0.28f * raw).coerceIn(0f, 1f)
}

internal fun advanceSilkElapsedMs(
    elapsedMs: Float,
    frameDeltaMs: Float,
    maxStepMs: Float = 32f
): Float {
    val step = frameDeltaMs.coerceIn(0f, maxStepMs)
    return elapsedMs + step
}

internal fun isSilkTransitionActive(
    state: SilkArtworkState,
    targetArtworkUrl: String?,
    enabled: Boolean,
    suppressOutgoing: Boolean = false
): Boolean {
    if (!enabled || suppressOutgoing || targetArtworkUrl.isNullOrBlank()) return false
    if (state.isTransitioning) return true
    val prev = state.currentUrl
    return !prev.isNullOrBlank() && prev != targetArtworkUrl
}

internal fun shouldComposeCanvasArtwork(
    effectiveAnimated: Boolean,
    hasCanvasUrl: Boolean,
    silkTransitionActive: Boolean,
    isInteractiveWipe: Boolean
): Boolean {
    return effectiveAnimated && hasCanvasUrl && !silkTransitionActive && !isInteractiveWipe
}

internal fun shouldRevealCanvasArtwork(
    effectiveAnimated: Boolean,
    canvasVideoReady: Boolean,
    silkTransitionActive: Boolean,
    isInteractiveWipe: Boolean
): Boolean {
    return effectiveAnimated && canvasVideoReady && !silkTransitionActive && !isInteractiveWipe
}

@Composable
fun SilkArtworkTransition(
    artworkUrl: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    transitionDirection: Float = 1f,
    suppressOutgoing: Boolean = false,
    initialStartProgress: Float = 0f,
    interactiveProgress: Float? = null,
    interactiveDirection: Float = 1f,
    interactiveTargetUrl: String? = null,
    crossfadeMixing: com.example.tsuki.playback.CrossfadeVisualState.Mixing? = null,
    state: SilkArtworkState = rememberSilkArtworkState(artworkUrl),
    onTransitionFinished: (() -> Unit)? = null,
    onSuccess: ((AsyncImagePainter.State.Success) -> Unit)? = null
) {
    val currentOnTransitionFinished by rememberUpdatedState(onTransitionFinished)

    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) <= 0f
        }.getOrDefault(false)
    }
    val motionSpec = remember(compact, reducedMotion) {
        resolveSilkMotionSpec(
            compact = compact,
            reducedMotion = reducedMotion,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    var readyForUrl by remember { mutableStateOf<String?>(null) }
    var failedForUrl by remember { mutableStateOf<String?>(null) }
    val currentUrl = state.currentUrl
    val incomingReady = !currentUrl.isNullOrBlank() && readyForUrl == currentUrl
    val incomingFailed = !currentUrl.isNullOrBlank() && failedForUrl == currentUrl
    val handoff = if (compact) null else LocalPlayerArtworkHandoff.current
    val hasHandoffPreview = !compact && currentUrl != null && handoff?.matches(currentUrl) == true
    val crossfadeAnim = remember { Animatable(0f) }
    var lastCrossfadeUrl by remember(state) { mutableStateOf<String?>(null) }
    var lastCrossfadeProgress by remember(state) { mutableFloatStateOf(0f) }
    val crossfadeTargetUrl = crossfadeMixing?.incomingTrack?.artworkUrl?.takeIf { it.isNotBlank() }
    val isCrossfadeVeil = enabled &&
        !compact &&
        interactiveProgress == null &&
        crossfadeMixing != null &&
        crossfadeTargetUrl != null &&
        crossfadeTargetUrl != state.currentUrl

    LaunchedEffect(crossfadeMixing?.generation, enabled, compact, state) {
        val mixing = crossfadeMixing
        val incomingUrl = mixing?.incomingTrack?.artworkUrl?.takeIf { it.isNotBlank() }
        if (!enabled || compact || mixing == null || incomingUrl == null || incomingUrl == state.currentUrl) {
            crossfadeAnim.snapTo(0f)
            return@LaunchedEffect
        }
        state.veilSeed = ((mixing.generation * 0.618034f) % 1f).let { if (it < 0f) it + 1f else it }
        lastCrossfadeUrl = incomingUrl
        lastCrossfadeProgress = 0f
        crossfadeAnim.snapTo(0f)
        withTimeoutOrNull(1200L) {
            snapshotFlow { readyForUrl == incomingUrl || failedForUrl == incomingUrl }.first { it }
        }
        if (failedForUrl == incomingUrl) return@LaunchedEffect
        var latestProgress = 0f
        while (latestProgress < 0.999f) {
            withFrameNanos { }
            val elapsed = SystemClock.elapsedRealtime() - mixing.mixStartedElapsedMs
            val targetP = resolveCrossfadeVisualProgress(elapsed, mixing.durationMs)
            if (targetP > latestProgress) {
                latestProgress = targetP
                lastCrossfadeProgress = latestProgress
                crossfadeAnim.snapTo(latestProgress)
            }
        }
        crossfadeAnim.snapTo(1f)
        lastCrossfadeUrl = null
        lastCrossfadeProgress = 0f
        state.commitCrossfadeReveal(incomingUrl, 1f)
        state.manualAnim.snapTo(1f)
        currentOnTransitionFinished?.invoke()
    }

    LaunchedEffect(artworkUrl, enabled, suppressOutgoing, state) {
        val handedOffPartialVeil = !artworkUrl.isNullOrBlank() &&
            artworkUrl == lastCrossfadeUrl &&
            lastCrossfadeProgress in 0.02f..0.979f
        val partialVeilStart = if (handedOffPartialVeil) lastCrossfadeProgress else 0f
        if (artworkUrl != lastCrossfadeUrl || crossfadeMixing == null) {
            lastCrossfadeUrl = null
            lastCrossfadeProgress = 0f
        }
        val wasResume = artworkUrl == state.currentUrl
        val isRapidInterrupt = !wasResume && !handedOffPartialVeil && (state.isTransitioning || state.manualAnim.value < 0.85f)
        val shouldAnimate = state.prepareTransition(
            targetUrl = artworkUrl,
            enabled = enabled,
            suppressOutgoing = suppressOutgoing,
            transitionDirection = transitionDirection
        )
        if (handedOffPartialVeil && shouldAnimate) {
            state.activeMode = SilkTransitionMode.ORGANIC_VEIL
        }
        if (!shouldAnimate) {
            if (state.manualAnim.value < 0.999f || state.manualAnim.isRunning) {
                state.manualAnim.snapTo(1f)
            }
            state.markSettled()
            currentOnTransitionFinished?.invoke()
        } else {
            val startP = when {
                handedOffPartialVeil -> partialVeilStart.coerceIn(0f, 0.98f)
                wasResume -> state.manualAnim.value.coerceIn(0f, 0.99f)
                else -> initialStartProgress.coerceIn(0f, 0.92f)
            }
            val baseDuration = if (isRapidInterrupt && startP <= 0.01f && !reducedMotion) {
                minOf(motionSpec.durationMs, 180)
            } else {
                motionSpec.durationMs
            }
            val durationMs = if (startP > 0.01f) {
                (baseDuration * (1f - startP)).roundToInt().coerceAtLeast(160)
            } else {
                baseDuration
            }
            if (!wasResume) {
                state.manualAnim.snapTo(startP)
            }
            if (!artworkUrl.isNullOrBlank()) {
                withTimeoutOrNull(1200L) {
                    snapshotFlow {
                        readyForUrl == artworkUrl ||
                            failedForUrl == artworkUrl ||
                            (!compact && handoff?.matches(artworkUrl) == true)
                    }.first { it }
                }
            }
            if (failedForUrl != artworkUrl) {
                val scaleFactor = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                val effectiveDurationMs = resolveEffectiveSilkDurationMs(
                    baseDurationMs = durationMs,
                    durationScale = scaleFactor,
                    reducedMotion = reducedMotion
                ).toFloat()
                withFrameNanos { }
                var elapsedMs = 0f
                var lastFrameNanos = withFrameNanos { it }
                while (elapsedMs < effectiveDurationMs) {
                    val nowNanos = withFrameNanos { it }
                    val deltaMs = (nowNanos - lastFrameNanos) / 1_000_000f
                    lastFrameNanos = nowNanos
                    elapsedMs = advanceSilkElapsedMs(elapsedMs, deltaMs)
                    val t = (elapsedMs / effectiveDurationMs).coerceIn(0f, 1f)
                    val eased = if (startP > 0.001f) {
                        startP + (1f - startP) * SilkEase.transform(t)
                    } else {
                        SilkEase.transform(t)
                    }
                    state.manualAnim.snapTo(eased)
                }
                state.manualAnim.snapTo(1f)
            } else {
                state.manualAnim.snapTo(1f)
            }
            state.markSettled()
            currentOnTransitionFinished?.invoke()
        }
    }

    val isInteractiveWipe = enabled && interactiveProgress != null && !interactiveTargetUrl.isNullOrBlank()
    val effectiveOutgoingUrl = when {
        isInteractiveWipe -> state.currentUrl
        isCrossfadeVeil -> state.currentUrl
        else -> state.outgoingUrl
    }
    val effectiveIncomingUrl = when {
        isInteractiveWipe -> interactiveTargetUrl
        isCrossfadeVeil -> crossfadeTargetUrl
        else -> state.currentUrl
    }
    val effectiveMode = when {
        isInteractiveWipe -> SilkTransitionMode.DIAGONAL_PRISM
        isCrossfadeVeil -> SilkTransitionMode.ORGANIC_VEIL
        else -> state.activeMode
    }
    val effectiveDirection = if (isInteractiveWipe) {
        if (interactiveDirection >= 0f) 1f else -1f
    } else {
        state.direction
    }
    val progressProvider: () -> Float = {
        when {
            !enabled -> 1f
            isInteractiveWipe -> (interactiveProgress ?: 0f).coerceIn(0f, 1f)
            isCrossfadeVeil -> crossfadeAnim.value.coerceIn(0f, 1f)
            else -> state.manualAnim.value.coerceIn(0f, 1f)
        }
    }
    val incomingAvailable = when {
        isInteractiveWipe -> true
        isCrossfadeVeil -> readyForUrl == crossfadeTargetUrl
        else -> incomingReady || hasHandoffPreview
    }

    val showOutgoing = effectiveOutgoingUrl != null &&
        effectiveOutgoingUrl != effectiveIncomingUrl &&
        !incomingFailed &&
        (isInteractiveWipe || isCrossfadeVeil || state.isTransitioning || !incomingAvailable)

    val density = LocalDensity.current
    val maxSlidePx = with(density) { motionSpec.maxSlideDp.dp.toPx() }
    val maxBlurPx = with(density) { motionSpec.maxBlurDp.dp.toPx() }
    val maxVeilBlurPx = with(density) { 14.dp.toPx() }

    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(SILK_PRISM_SHADER) }.getOrNull()
        } else null
    }
    val organicShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(SILK_ORGANIC_VEIL_SHADER) }.getOrNull()
        } else null
    }
    val rawBlurEffect = remember(maxBlurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && maxBlurPx > 0.6f) {
            RenderEffect.createBlurEffect(maxBlurPx, maxBlurPx, Shader.TileMode.CLAMP)
        } else null
    }
    val composeBlurEffect = remember(rawBlurEffect) {
        rawBlurEffect?.asComposeRenderEffect()
    }
    val shaderEffectCache = remember { SilkShaderEffectCache() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = contentAlignment
    ) {
        if (currentUrl.isNullOrBlank() || incomingFailed) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxSize(if (compact) 0.56f else 0.42f)
                )
            }
        } else if (!incomingAvailable && !showOutgoing) {
            val shimmer = rememberInfiniteTransition(label = "artworkShimmer")
            val shimmerAlpha by shimmer.animateFloat(
                initialValue = 0.22f,
                targetValue = 0.52f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "artworkShimmerAlpha"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = shimmerAlpha))
            )
        }

        if (showOutgoing) {
            SilkArtworkImage(
                url = effectiveOutgoingUrl,
                preferredResolvedUrl = state.resolvedUrlFor(effectiveOutgoingUrl),
                compact = compact,
                contentAlignment = contentAlignment,
                onSuccess = null,
                onAllFailed = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val rawP = progressProvider()
                        val outP = if (enabled && incomingAvailable) rawP else 0f
                        val isVeil = effectiveMode == SilkTransitionMode.ORGANIC_VEIL
                        val outScale = when {
                            !motionSpec.useTransform -> 1f
                            isVeil -> 1f - 0.03f * outP
                            compact -> 1f + motionSpec.compactScaleDelta * outP
                            else -> 1f - 0.08f * outP
                        }
                        val outAlpha = if (isVeil) {
                            (1f - ((outP - 0.55f) / 0.45f).coerceIn(0f, 1f))
                        } else {
                            (1f - outP * 1.12f).coerceIn(0f, 1f)
                        }
                        val outBlurActive = !isVeil && motionSpec.maxBlurDp > 0f && outP > 0.05f && outP < motionSpec.blurCutoffFraction
                        scaleX = outScale
                        scaleY = outScale
                        translationX = if (!isVeil && motionSpec.useTransform && maxSlidePx > 0f) -maxSlidePx * effectiveDirection * outP else 0f
                        alpha = outAlpha
                        renderEffect = if (outBlurActive) composeBlurEffect else null
                    }
            )
        }

        if (!effectiveIncomingUrl.isNullOrBlank() && !incomingFailed) {
            SilkArtworkImage(
                url = effectiveIncomingUrl,
                preferredResolvedUrl = state.resolvedUrlFor(effectiveIncomingUrl),
                compact = compact,
                contentAlignment = contentAlignment,
                onSuccess = { requestedUrl, resolvedUrl, imgState ->
                    state.recordResolvedUrl(requestedUrl, resolvedUrl)
                    if (requestedUrl == effectiveIncomingUrl) {
                        readyForUrl = effectiveIncomingUrl
                        if (failedForUrl == effectiveIncomingUrl) {
                            failedForUrl = null
                        }
                        if (!isInteractiveWipe) {
                            onSuccess?.invoke(imgState)
                        }
                    }
                },
                onAllFailed = {
                    if (!isInteractiveWipe) {
                        failedForUrl = effectiveIncomingUrl
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val inP = progressProvider()
                        val isVeil = effectiveMode == SilkTransitionMode.ORGANIC_VEIL
                        val inScale = when {
                            !enabled || !motionSpec.useTransform -> 1f
                            isVeil -> 1.035f - 0.035f * inP
                            compact -> 1f + motionSpec.compactScaleDelta * (1f - inP)
                            else -> 1.05f - 0.05f * inP
                        }
                        val inTranslate = if (!isVeil && enabled && motionSpec.useTransform && maxSlidePx > 0f) {
                            maxSlidePx * effectiveDirection * (1f - inP) * 0.65f
                        } else 0f
                        val veilBlurPx = if (isVeil && enabled && !reducedMotion && inP < 0.82f) {
                            maxVeilBlurPx * (1f - (inP / 0.82f)).coerceIn(0f, 1f)
                        } else 0f
                        val inBlurActive = !isVeil && enabled && motionSpec.maxBlurDp > 0f && inP < motionSpec.blurCutoffFraction
                        val activeShaderAvailable = if (isVeil) organicShader != null else shader != null
                        val useActiveShader = enabled && motionSpec.useShader && activeShaderAvailable && inP < 0.999f
                        val inAlpha = if (enabled) {
                            if (inP <= 0.001f) 0f
                            else if (useActiveShader) 1f
                            else if (isVeil) inP.coerceIn(0f, 1f)
                            else (inP * 1.15f).coerceIn(0f, 1f)
                        } else 1f
                        scaleX = inScale
                        scaleY = inScale
                        translationX = inTranslate
                        alpha = inAlpha
                        if (useActiveShader && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val w = size.width.coerceAtLeast(1f)
                            val h = size.height.coerceAtLeast(1f)
                            val blurArg = if (isVeil) veilBlurPx else if (inBlurActive) maxBlurPx else 0f
                            renderEffect = shaderEffectCache.getOrBuild(
                                mode = effectiveMode,
                                progress = inP,
                                width = w,
                                height = h,
                                direction = effectiveDirection,
                                seed = state.veilSeed,
                                blurPx = blurArg,
                                prismShader = shader,
                                organicShader = organicShader,
                                fixedBlurEffect = rawBlurEffect
                            )
                        } else {
                            renderEffect = when {
                                isVeil && veilBlurPx > 0.8f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                                    RenderEffect.createBlurEffect(veilBlurPx, veilBlurPx, Shader.TileMode.CLAMP).asComposeRenderEffect()
                                inBlurActive -> composeBlurEffect
                                else -> null
                            }
                        }
                    }
            )
        }
    }
}

@Composable
private fun SilkArtworkImage(
    url: String?,
    preferredResolvedUrl: String? = null,
    compact: Boolean,
    contentAlignment: Alignment,
    onSuccess: ((String, String, AsyncImagePainter.State.Success) -> Unit)?,
    onAllFailed: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (url.isNullOrBlank()) return
    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val candidates = remember(url, preferredResolvedUrl, dataSaver) {
        val base = artworkCandidateUrls(url)
        if (!dataSaver && !preferredResolvedUrl.isNullOrBlank()) {
            (listOf(preferredResolvedUrl) + base).distinct()
        } else {
            base
        }
    }
    var candidateIndex by remember(url, preferredResolvedUrl, dataSaver) { mutableIntStateOf(0) }
    val activeUrl = candidates.getOrNull(candidateIndex) ?: url
    if (compact) {
        AsyncImage(
            model = rememberHiResImageModel(activeUrl, compact = true, crossfadeMs = 0),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = contentAlignment,
            onSuccess = { state -> onSuccess?.invoke(url, activeUrl, state) },
            onError = {
                if (candidateIndex + 1 < candidates.size) {
                    candidateIndex++
                } else {
                    onAllFailed?.invoke()
                }
            },
            modifier = modifier
        )
        return
    }
    val handoff = LocalPlayerArtworkHandoff.current
    val previewBitmap = if (handoff?.matches(url) == true) handoff.imageBitmap else null
    var hiResLoaded by remember(url) { mutableStateOf(false) }

    Box(modifier = modifier) {
        if (previewBitmap != null && !hiResLoaded) {
            Image(
                bitmap = previewBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = contentAlignment,
                modifier = Modifier.fillMaxSize()
            )
        }
        AsyncImage(
            model = rememberHiResImageModel(activeUrl, compact = false, crossfadeMs = 0),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = contentAlignment,
            onSuccess = { state ->
                hiResLoaded = true
                onSuccess?.invoke(url, activeUrl, state)
            },
            onError = {
                if (candidateIndex + 1 < candidates.size) {
                    candidateIndex++
                } else {
                    onAllFailed?.invoke()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
