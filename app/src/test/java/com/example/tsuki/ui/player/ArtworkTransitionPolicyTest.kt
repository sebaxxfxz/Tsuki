package com.example.tsuki.ui.player

import android.os.Build
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkTransitionPolicyTest {

    @Test
    fun `swipe beyond negative threshold commits next`() {
        val action = resolveSwipeCommit(offsetPx = -120f, velocityPxPerSec = 0f, thresholdPx = 100f)
        assertEquals(SwipeCommitAction.NEXT, action)
    }

    @Test
    fun `swipe beyond positive threshold commits previous`() {
        val action = resolveSwipeCommit(offsetPx = 120f, velocityPxPerSec = 0f, thresholdPx = 100f)
        assertEquals(SwipeCommitAction.PREVIOUS, action)
    }

    @Test
    fun `fast flick below distance threshold commits in fling direction`() {
        assertEquals(
            SwipeCommitAction.NEXT,
            resolveSwipeCommit(offsetPx = -30f, velocityPxPerSec = -200f, thresholdPx = 100f)
        )
        assertEquals(
            SwipeCommitAction.PREVIOUS,
            resolveSwipeCommit(offsetPx = 30f, velocityPxPerSec = 200f, thresholdPx = 100f)
        )
    }

    @Test
    fun `tiny tap jitter with velocity does not commit`() {
        assertEquals(
            SwipeCommitAction.NONE,
            resolveSwipeCommit(offsetPx = -5f, velocityPxPerSec = -250f, thresholdPx = 100f)
        )
        assertEquals(
            SwipeCommitAction.NONE,
            resolveSwipeCommit(offsetPx = 40f, velocityPxPerSec = 50f, thresholdPx = 100f)
        )
    }

    @Test
    fun `direction prefers explicit swipe then queue index delta`() {
        assertEquals(1f, resolveArtworkDirection(explicitDirection = 1, previousIndex = 5, currentIndex = 4), 0.001f)
        assertEquals(-1f, resolveArtworkDirection(explicitDirection = -1, previousIndex = 2, currentIndex = 3), 0.001f)
        assertEquals(1f, resolveArtworkDirection(explicitDirection = null, previousIndex = 2, currentIndex = 3), 0.001f)
        assertEquals(-1f, resolveArtworkDirection(explicitDirection = null, previousIndex = 3, currentIndex = 2), 0.001f)
        assertEquals(1f, resolveArtworkDirection(explicitDirection = null, previousIndex = -1, currentIndex = -1), 0.001f)
    }

    @Test
    fun `compact motion spec has short duration and no blur or slide`() {
        val spec = resolveSilkMotionSpec(compact = true, reducedMotion = false, sdkInt = Build.VERSION_CODES.TIRAMISU)
        assertTrue(spec.durationMs in 280..320)
        assertFalse(spec.useShader)
        assertEquals(0f, spec.maxBlurDp, 0.001f)
        assertEquals(0f, spec.maxSlideDp, 0.001f)
        assertEquals(0.02f, spec.compactScaleDelta, 0.001f)
    }

    @Test
    fun `full player motion spec differentiates API 33 plus and API 31 to 32`() {
        val api33 = resolveSilkMotionSpec(compact = false, reducedMotion = false, sdkInt = Build.VERSION_CODES.TIRAMISU)
        assertTrue(api33.durationMs in 750..850)
        assertTrue(api33.useShader)
        assertTrue(api33.maxBlurDp in 6f..8f)
        assertTrue(api33.blurCutoffFraction in 0.5f..0.6f)

        val api31 = resolveSilkMotionSpec(compact = false, reducedMotion = false, sdkInt = Build.VERSION_CODES.S)
        assertTrue(api31.durationMs in 750..850)
        assertFalse(api31.useShader)
        assertTrue(api31.maxBlurDp <= 6f)
    }

    @Test
    fun `reduced motion uses 120ms crossfade without transform or blur`() {
        val spec = resolveSilkMotionSpec(compact = false, reducedMotion = true, sdkInt = Build.VERSION_CODES.TIRAMISU)
        assertEquals(120, spec.durationMs)
        assertFalse(spec.useShader)
        assertFalse(spec.useTransform)
        assertEquals(0f, spec.maxBlurDp, 0.001f)
        assertEquals(0f, spec.maxSlideDp, 0.001f)
    }

    @Test
    fun `handoff transform interpolates from mini player bounds to full artwork bounds`() {
        val start = computeHandoffTransform(
            sourceCenterX = 80f,
            sourceCenterY = 900f,
            sourceWidth = 100f,
            targetCenterX = 540f,
            targetCenterY = 400f,
            targetWidth = 800f,
            progress = 0f
        )
        assertEquals(-460f, start.translationX, 0.01f)
        assertEquals(500f, start.translationY, 0.01f)
        assertEquals(0.125f, start.scale, 0.01f)

        val end = computeHandoffTransform(
            sourceCenterX = 80f,
            sourceCenterY = 900f,
            sourceWidth = 100f,
            targetCenterX = 540f,
            targetCenterY = 400f,
            targetWidth = 800f,
            progress = 1f
        )
        assertEquals(0f, end.translationX, 0.001f)
        assertEquals(0f, end.translationY, 0.001f)
        assertEquals(1f, end.scale, 0.001f)
    }

    @Test
    fun `canvas stays hidden until silk transition finishes`() {
        val state = SilkArtworkState("urlA")
        val pendingBeforePrepare = isSilkTransitionActive(state, "urlB", enabled = true)
        assertTrue(pendingBeforePrepare)
        assertFalse(
            shouldRevealCanvasArtwork(
                effectiveAnimated = true,
                canvasVideoReady = true,
                silkTransitionActive = pendingBeforePrepare,
                isInteractiveWipe = false
            )
        )

        val started = state.prepareTransition(
            targetUrl = "urlB",
            enabled = true,
            suppressOutgoing = false,
            transitionDirection = 1f
        )
        assertTrue(started)
        val activeDuringWipe = isSilkTransitionActive(state, "urlB", enabled = true)
        assertTrue(activeDuringWipe)
        assertFalse(
            shouldRevealCanvasArtwork(
                effectiveAnimated = true,
                canvasVideoReady = true,
                silkTransitionActive = activeDuringWipe,
                isInteractiveWipe = false
            )
        )

        state.markSettled()
        val activeAfterFinish = isSilkTransitionActive(state, "urlB", enabled = true)
        assertFalse(activeAfterFinish)
        assertTrue(
            shouldRevealCanvasArtwork(
                effectiveAnimated = true,
                canvasVideoReady = true,
                silkTransitionActive = activeAfterFinish,
                isInteractiveWipe = false
            )
        )
        assertFalse(
            shouldRevealCanvasArtwork(
                effectiveAnimated = true,
                canvasVideoReady = true,
                silkTransitionActive = false,
                isInteractiveWipe = true
            )
        )
    }

    @Test
    fun `hoisted state preserves previousUrl across composable recreation`() = runBlocking {
        val state = SilkArtworkState("urlA")
        assertTrue(
            state.prepareTransition(
                targetUrl = "urlB",
                enabled = true,
                suppressOutgoing = false,
                transitionDirection = 1f
            )
        )
        assertEquals("urlA", state.outgoingUrl)
        assertEquals("urlB", state.currentUrl)
        assertTrue(state.isTransitioning)

        state.manualAnim.snapTo(0.4f)
        assertTrue(
            state.prepareTransition(
                targetUrl = "urlB",
                enabled = true,
                suppressOutgoing = false,
                transitionDirection = 1f
            )
        )
        assertEquals("urlA", state.outgoingUrl)
        assertEquals("urlB", state.currentUrl)
        assertTrue(state.isTransitioning)

        assertFalse(
            state.prepareTransition(
                targetUrl = "urlC",
                enabled = false,
                suppressOutgoing = false,
                transitionDirection = 1f
            )
        )
        assertNull(state.outgoingUrl)
        assertEquals("urlC", state.currentUrl)
        assertFalse(state.isTransitioning)

        assertFalse(
            state.prepareTransition(
                targetUrl = "urlD",
                enabled = true,
                suppressOutgoing = true,
                transitionDirection = -1f
            )
        )
        assertNull(state.outgoingUrl)
        assertEquals("urlD", state.currentUrl)
        assertFalse(state.isTransitioning)
    }

    @Test
    fun `compact duration stays at least 200ms`() {
        val spec = resolveSilkMotionSpec(
            compact = true,
            reducedMotion = false,
            sdkInt = Build.VERSION_CODES.TIRAMISU
        )
        assertTrue(spec.durationMs >= 200)
    }

    @Test
    fun `effective silk duration clamps half scale and respects reduced motion`() {
        assertEquals(800, resolveEffectiveSilkDurationMs(800, 1.0f, reducedMotion = false))
        assertEquals(800, resolveEffectiveSilkDurationMs(800, 0.5f, reducedMotion = false))
        assertEquals(300, resolveEffectiveSilkDurationMs(300, 0.5f, reducedMotion = false))
        assertEquals(120, resolveEffectiveSilkDurationMs(800, 0.0f, reducedMotion = false))
        assertEquals(120, resolveEffectiveSilkDurationMs(800, 1.0f, reducedMotion = true))
    }

    @Test
    fun `frame pacing clamps main thread stalls to max step`() {
        assertEquals(16f, advanceSilkElapsedMs(0f, 16f), 0.001f)
        assertEquals(48f, advanceSilkElapsedMs(16f, 250f), 0.001f)
        assertEquals(48f, advanceSilkElapsedMs(48f, -10f), 0.001f)
    }

    @Test
    fun `canvas is not composed during silk transition or interactive wipe`() {
        assertFalse(
            shouldComposeCanvasArtwork(
                effectiveAnimated = true,
                hasCanvasUrl = true,
                silkTransitionActive = true,
                isInteractiveWipe = false
            )
        )
        assertFalse(
            shouldComposeCanvasArtwork(
                effectiveAnimated = true,
                hasCanvasUrl = true,
                silkTransitionActive = false,
                isInteractiveWipe = true
            )
        )
        assertTrue(
            shouldComposeCanvasArtwork(
                effectiveAnimated = true,
                hasCanvasUrl = true,
                silkTransitionActive = false,
                isInteractiveWipe = false
            )
        )
        assertFalse(
            shouldComposeCanvasArtwork(
                effectiveAnimated = false,
                hasCanvasUrl = true,
                silkTransitionActive = false,
                isInteractiveWipe = false
            )
        )
    }

    @Test
    fun `hoisted state caches resolved candidate urls for instant outgoing display`() {
        val state = SilkArtworkState("rawA")
        assertNull(state.resolvedUrlFor("rawA"))
        state.recordResolvedUrl("rawA", "sdA")
        assertEquals("sdA", state.resolvedUrlFor("rawA"))
    }

    @Test
    fun `crossfade visual progress follows organic reveal window`() {
        val (lead, window) = resolveCrossfadeRevealWindow(8_000L)
        assertEquals(600L, lead)
        assertEquals(2_600L, window)
        assertEquals(0f, resolveCrossfadeVisualProgress(0L, 8_000L), 0.001f)
        assertEquals(0f, resolveCrossfadeVisualProgress(600L, 8_000L), 0.001f)
        val mid = resolveCrossfadeVisualProgress(1_900L, 8_000L)
        assertTrue(mid in 0.45f..0.55f)
        assertEquals(1f, resolveCrossfadeVisualProgress(3_200L, 8_000L), 0.001f)
        assertEquals(1f, resolveCrossfadeVisualProgress(2_000L, 2_000L), 0.001f)
    }

    @Test
    fun `hoisted state absorbs completed crossfade dissolve without double wipe`() = runBlocking {
        val state = SilkArtworkState("urlA")
        state.commitCrossfadeReveal("urlB", 1f)
        assertEquals("urlB", state.currentUrl)
        assertNull(state.outgoingUrl)
        assertFalse(state.isTransitioning)
        assertFalse(
            state.prepareTransition(
                targetUrl = "urlB",
                enabled = true,
                suppressOutgoing = false,
                transitionDirection = 1f
            )
        )

        val partial = SilkArtworkState("urlA")
        partial.manualAnim.snapTo(0.55f)
        partial.commitCrossfadeReveal("urlB", 0.55f)
        assertEquals("urlA", partial.outgoingUrl)
        assertEquals("urlB", partial.currentUrl)
        assertTrue(partial.isTransitioning)
        assertTrue(
            partial.prepareTransition(
                targetUrl = "urlB",
                enabled = true,
                suppressOutgoing = false,
                transitionDirection = 1f
            )
        )
    }

    @Test
    fun `unified presentation resolves square immersive and canvas full`() {
        assertEquals(
            PlayerArtworkPresentation.CANVAS_FULL,
            resolvePlayerArtworkPresentation(NowPlayingStyle.CANVAS, PlayerArtworkStyle.SQUARE, useTwoPane = false)
        )
        assertEquals(
            PlayerArtworkPresentation.IMMERSIVE,
            resolvePlayerArtworkPresentation(NowPlayingStyle.MODERN, PlayerArtworkStyle.IMMERSIVE, useTwoPane = false)
        )
        assertEquals(
            PlayerArtworkPresentation.SQUARE,
            resolvePlayerArtworkPresentation(NowPlayingStyle.MODERN, PlayerArtworkStyle.IMMERSIVE, useTwoPane = true)
        )
        assertEquals(
            PlayerArtworkPresentation.SQUARE,
            resolvePlayerArtworkPresentation(NowPlayingStyle.MODERN, PlayerArtworkStyle.SQUARE, useTwoPane = false)
        )
    }

    @Test
    fun `artwork host tab alpha keeps host mounted and dims non artwork tabs`() {
        assertEquals(1f, resolveArtworkHostTabAlpha(PlayerArtworkPresentation.SQUARE, 0), 0.001f)
        assertEquals(0f, resolveArtworkHostTabAlpha(PlayerArtworkPresentation.SQUARE, 1), 0.001f)
        val immersiveDim = resolveArtworkHostTabAlpha(PlayerArtworkPresentation.IMMERSIVE, 1)
        assertTrue(immersiveDim in 0.10f..0.20f)
        val canvasDim = resolveArtworkHostTabAlpha(PlayerArtworkPresentation.CANVAS_FULL, 2)
        assertTrue(canvasDim in 0.10f..0.20f)
    }
}
