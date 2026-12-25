package com.example.tsuki.ui.player

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerTransitionMathTest {
    private val source = Rect(20f, 800f, 70f, 850f)
    private val target = Rect(0f, 0f, 400f, 500f)
    private val eps = 0.001f

    private fun spec(presentation: PlayerArtworkPresentation, progress: Float) =
        computeTransitionArtworkSpec(source, target, 12f, 20f, presentation, progress)

    @Test
    fun lerpRectIsExactAtEndsAndMiddleAndClamps() {
        assertEquals(source, lerpRect(source, target, 0f))
        assertEquals(target, lerpRect(source, target, 1f))
        assertEquals(Rect(10f, 400f, 235f, 675f), lerpRect(source, target, 0.5f))
        assertEquals(source, lerpRect(source, target, -1f))
        assertEquals(target, lerpRect(source, target, 2f))
    }

    @Test
    fun squareMorphsCornerAndShadowWithoutScrim() {
        val mid = spec(PlayerArtworkPresentation.SQUARE, 0.5f)
        assertEquals(16f, mid.cornerDp, eps)
        assertEquals(10f, mid.shadowDp, eps)
        assertEquals(0f, mid.bottomScrimAlpha, eps)
        assertEquals(20f, spec(PlayerArtworkPresentation.SQUARE, 1f).cornerDp, eps)
        assertEquals(18f, spec(PlayerArtworkPresentation.SQUARE, 1f).shadowDp, eps)
    }

    @Test
    fun immersiveFlattensCornersAndFadesScrimLate() {
        val mid = spec(PlayerArtworkPresentation.IMMERSIVE, 0.5f)
        assertEquals(6f, mid.cornerDp, eps)
        assertEquals(1f, mid.shadowDp, eps)
        assertEquals(0f, spec(PlayerArtworkPresentation.IMMERSIVE, 0.55f).bottomScrimAlpha, eps)
        assertEquals(0.5f, spec(PlayerArtworkPresentation.IMMERSIVE, 0.775f).bottomScrimAlpha, eps)
        assertEquals(1f, spec(PlayerArtworkPresentation.IMMERSIVE, 1f).bottomScrimAlpha, eps)
        assertEquals(0f, spec(PlayerArtworkPresentation.IMMERSIVE, 1f).canvasVideoAlpha, eps)
    }

    @Test
    fun canvasFullHasNoScrimAndRevealsVideoAtTheEnd() {
        val end = spec(PlayerArtworkPresentation.CANVAS_FULL, 1f)
        assertEquals(0f, end.cornerDp, eps)
        assertEquals(0f, end.bottomScrimAlpha, eps)
        assertEquals(1f, end.canvasVideoAlpha, eps)
        assertEquals(0f, spec(PlayerArtworkPresentation.CANVAS_FULL, 0.85f).canvasVideoAlpha, eps)
        assertEquals(0.5f, spec(PlayerArtworkPresentation.CANVAS_FULL, 0.925f).canvasVideoAlpha, eps)
    }

    @Test
    fun chromeStaggersMiniOutThenFullIn() {
        val start = computeTransitionChromeAlphas(0f)
        assertEquals(1f, start.miniContentAlpha, eps)
        assertEquals(0f, start.miniContentOffsetDp, eps)
        assertEquals(0f, start.fullChromeAlpha, eps)
        assertEquals(24f, start.fullChromeOffsetDp, eps)
        val miniGone = computeTransitionChromeAlphas(0.24f)
        assertEquals(0f, miniGone.miniContentAlpha, eps)
        assertEquals(-8f, miniGone.miniContentOffsetDp, eps)
        assertEquals(0f, computeTransitionChromeAlphas(0.45f).fullChromeAlpha, eps)
        val end = computeTransitionChromeAlphas(0.92f)
        assertEquals(1f, end.fullChromeAlpha, eps)
        assertEquals(0f, end.fullChromeOffsetDp, eps)
    }

    @Test
    fun fallbackContentFadesInEarly() {
        for (progress in listOf(0f, 0.02f, 0.15f)) {
            assertEquals(0f, playerFallbackContentAlpha(progress), eps)
        }
        assertEquals(0.5f, playerFallbackContentAlpha(0.315f), eps)
        assertEquals(1f, playerFallbackContentAlpha(0.48f), eps)
        assertEquals(1f, playerFallbackContentAlpha(1f), eps)
    }

    @Test
    fun sheetShapeAndRecessFollowProgress() {
        assertEquals(28f, sheetCornerDp(0f), eps)
        assertEquals(14f, sheetCornerDp(0.5f), eps)
        assertEquals(0f, sheetCornerDp(1f), eps)
        assertEquals(12f, sheetHorizontalInsetDp(0f), eps)
        assertEquals(6f, sheetHorizontalInsetDp(0.175f), eps)
        assertEquals(0f, sheetHorizontalInsetDp(0.35f), eps)
        val recess = backgroundRecessSpec(1f)
        assertEquals(0.94f, recess.scale, eps)
        assertEquals(24f, recess.cornerDp, eps)
        assertEquals(0.45f, recess.scrimAlpha, eps)
        assertEquals(1f, backgroundRecessSpec(0f).scale, eps)
    }

    @Test
    fun overlayShowsOnlyMidTransitionWithoutReducedMotion() {
        fun shows(
            progress: Float,
            reducedMotion: Boolean = false,
            ready: Boolean = true,
            presentation: PlayerArtworkPresentation = PlayerArtworkPresentation.SQUARE
        ) = shouldShowTransitionOverlay(progress, reducedMotion, ready, presentation)
        assertTrue(shows(0.5f))
        assertFalse(shows(0.001f))
        assertFalse(shows(0.999f))
        assertFalse(shows(0.5f, reducedMotion = true))
        assertFalse(shows(0.5f, ready = false))
        assertFalse(shows(0.5f, presentation = PlayerArtworkPresentation.IMMERSIVE))
        assertFalse(shows(0.5f, presentation = PlayerArtworkPresentation.CANVAS_FULL))
        assertFalse(PlayerArtworkHandoff().shouldShowOverlay(0.5f, reducedMotion = false))
    }

    @Test
    fun backdropWaitsForSquareFlightAndSheetTurnsOpaqueEarly() {
        assertEquals(0f, backdropFadeAlpha(0.55f, overlayActive = true), eps)
        assertEquals(1f, backdropFadeAlpha(1f, overlayActive = true), eps)
        assertEquals(1f, backdropFadeAlpha(0.1f, overlayActive = false), eps)
        assertEquals(0.5f, sheetSurfaceAlpha(0.09f), eps)
        assertEquals(1f, sheetSurfaceAlpha(0.18f), eps)
        assertEquals(1f, sheetSurfaceAlpha(1f), eps)
    }
}
