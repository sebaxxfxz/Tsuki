package com.example.tsuki.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.tsuki.ui.player.PlayerBackdropIntensity
import com.example.tsuki.ui.player.PlayerBackgroundStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class PlayerBackdropPaletteTest {

    @Test
    fun selectBackdropPalette_fourDistinctSwatches_preservesFourDistinctColors() {
        val swatches = listOf(
            SwatchSample(rgb = 0xFFD32F2F.toInt(), population = 400),
            SwatchSample(rgb = 0xFF1976D2.toInt(), population = 320),
            SwatchSample(rgb = 0xFFFBC02D.toInt(), population = 240),
            SwatchSample(rgb = 0xFF7B1FA2.toInt(), population = 180)
        )

        val palette = PlayerPaletteSelector.selectBackdropPalette(
            swatches = swatches,
            fallbackDominant = Color(0xFF1E1B24),
            fallbackAccent = Color(0xFFE2E0F4)
        )

        val colors = listOf(palette.primary, palette.secondary, palette.tertiary, palette.quaternary)
        assertEquals(4, colors.distinct().size)
        colors.forEach { color ->
            val hsv = PlayerPaletteSelector.colorToHsv(color)
            assertTrue("Expected chromatic color, got sat=${hsv[1]}", hsv[1] > 0.35f)
        }
    }

    @Test
    fun selectBackdropPalette_singleChromaticSwatch_synthesizesFourDistinctHarmonizedColors() {
        val swatches = listOf(
            SwatchSample(rgb = 0xFF2E7D32.toInt(), population = 1000)
        )

        val palette = PlayerPaletteSelector.selectBackdropPalette(
            swatches = swatches,
            fallbackDominant = Color(0xFF2E7D32),
            fallbackAccent = Color(0xFF81C784)
        )

        val hsvList = listOf(
            palette.primary,
            palette.secondary,
            palette.tertiary,
            palette.quaternary
        ).map { PlayerPaletteSelector.colorToHsv(it) }

        for (i in hsvList.indices) {
            for (j in i + 1 until hsvList.size) {
                val a = hsvList[i]
                val b = hsvList[j]
                val same = kotlin.math.abs(a[0] - b[0]) < 1f &&
                    kotlin.math.abs(a[1] - b[1]) < 0.01f &&
                    kotlin.math.abs(a[2] - b[2]) < 0.01f
                assertTrue("Colors $i and $j should be distinct", !same)
            }
        }
    }

    @Test
    fun selectBackdropPalette_achromaticSwatches_keepsLowSaturation() {
        val swatches = listOf(
            SwatchSample(rgb = 0xFF121212.toInt(), population = 400),
            SwatchSample(rgb = 0xFF424242.toInt(), population = 350),
            SwatchSample(rgb = 0xFF9E9E9E.toInt(), population = 250),
            SwatchSample(rgb = 0xFFFAFAFA.toInt(), population = 200)
        )

        val palette = PlayerPaletteSelector.selectBackdropPalette(
            swatches = swatches,
            fallbackDominant = Color(0xFF2A2A2A),
            fallbackAccent = Color(0xFFD0D0D0)
        )

        val colors = listOf(palette.primary, palette.secondary, palette.tertiary, palette.quaternary)
        colors.forEach { color ->
            val hsv = PlayerPaletteSelector.colorToHsv(color)
            assertTrue("Expected low saturation <= 0.12f, got ${hsv[1]}", hsv[1] <= 0.12f)
        }
    }

    @Test
    fun selectBackdropPalette_emptySwatches_usesFallbackWithoutThrowing() {
        val fallbackDom = Color(0xFF3949AB)
        val fallbackAcc = Color(0xFFFF7043)

        val palette = PlayerPaletteSelector.selectBackdropPalette(
            swatches = emptyList(),
            fallbackDominant = fallbackDom,
            fallbackAccent = fallbackAcc
        )

        val colors = listOf(palette.primary, palette.secondary, palette.tertiary, palette.quaternary)
        assertEquals(4, colors.size)
        assertNotEquals(Color.Transparent, palette.primary)
    }

    @Test
    fun tuneForBackdrop_darkAndLightModes_respectBrightnessAndSaturationBounds() {
        val raw = PlayerBackdropPalette(
            primary = Color(0xFFFF1744),
            secondary = Color(0xFF2979FF),
            tertiary = Color(0xFFFFEA00),
            quaternary = Color(0xFF00E676)
        )

        val darkTuned = PlayerPaletteSelector.tuneForBackdrop(raw, isDark = true)
        listOf(darkTuned.primary, darkTuned.secondary, darkTuned.tertiary, darkTuned.quaternary).forEach { color ->
            val hsv = PlayerPaletteSelector.colorToHsv(color)
            assertTrue("Dark mode value should be <= 0.62f, got ${hsv[2]}", hsv[2] <= 0.62f)
        }

        val lightTuned = PlayerPaletteSelector.tuneForBackdrop(raw, isDark = false)
        listOf(lightTuned.primary, lightTuned.secondary, lightTuned.tertiary, lightTuned.quaternary).forEach { color ->
            val hsv = PlayerPaletteSelector.colorToHsv(color)
            assertTrue("Light mode value should be >= 0.78f, got ${hsv[2]}", hsv[2] >= 0.78f)
            assertTrue("Light mode saturation should be <= 0.42f, got ${hsv[1]}", hsv[1] <= 0.42f)
        }
    }

    @Test
    fun playerBackgroundStyle_fromString_parsesCaseInsensitiveAndDefaultsToMesh() {
        assertEquals(PlayerBackgroundStyle.MESH, PlayerBackgroundStyle.fromString("mesh"))
        assertEquals(PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.fromString("BLUR"))
        assertEquals(PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.fromString("Gradient"))
        assertEquals(PlayerBackgroundStyle.AMOLED, PlayerBackgroundStyle.fromString("amoled"))
        assertEquals(PlayerBackgroundStyle.MESH, PlayerBackgroundStyle.fromString(null))
        assertEquals(PlayerBackgroundStyle.MESH, PlayerBackgroundStyle.fromString("UNKNOWN"))
    }

    @Test
    fun advanceBackdropPhase_pausedVsPlaying_freezesOrAdvancesWithClampAndWrap() {
        val paused = advanceBackdropPhase(currentPhase = 1.25f, deltaNanos = 30_000_000L, isPlaying = false)
        assertEquals(1.25f, paused, 0.0001f)

        val zeroDelta = advanceBackdropPhase(currentPhase = 1.25f, deltaNanos = 0L, isPlaying = true)
        assertEquals(1.25f, zeroDelta, 0.0001f)

        val normalAdvance = advanceBackdropPhase(
            currentPhase = 0f,
            deltaNanos = 16_000_000L,
            isPlaying = true,
            speedRadPerSec = 1.0f
        )
        assertEquals(0.016f, normalAdvance, 0.001f)

        val clampedAdvance = advanceBackdropPhase(
            currentPhase = 0f,
            deltaNanos = 500_000_000L,
            isPlaying = true,
            speedRadPerSec = 1.0f
        )
        assertEquals(0.05f, clampedAdvance, 0.001f)

        val twoPi = (2.0 * PI).toFloat()
        val wrapped = advanceBackdropPhase(
            currentPhase = twoPi - 0.01f,
            deltaNanos = 50_000_000L,
            isPlaying = true,
            speedRadPerSec = 1.0f
        )
        assertTrue("Expected wrapped phase in [0, 2*PI), got $wrapped", wrapped >= 0f && wrapped < twoPi)
        assertEquals(0.04f, wrapped, 0.002f)
    }

    @Test
    fun tuneForBackdrop_intensityScalesChromaAndLuminance() {
        val raw = PlayerBackdropPalette(
            primary = Color(0xFFE53935),
            secondary = Color(0xFF1E88E5),
            tertiary = Color(0xFF8E24AA),
            quaternary = Color(0xFF43A047)
        )

        val subtle = PlayerPaletteSelector.tuneForBackdrop(raw, isDark = true, intensity = PlayerBackdropIntensity.SUBTLE)
        val normal = PlayerPaletteSelector.tuneForBackdrop(raw, isDark = true, intensity = PlayerBackdropIntensity.NORMAL)
        val vibrant = PlayerPaletteSelector.tuneForBackdrop(raw, isDark = true, intensity = PlayerBackdropIntensity.VIBRANT)

        val subtleHsv = PlayerPaletteSelector.colorToHsv(subtle.primary)
        val normalHsv = PlayerPaletteSelector.colorToHsv(normal.primary)
        val vibrantHsv = PlayerPaletteSelector.colorToHsv(vibrant.primary)

        assertTrue("Expected subtle sat < normal sat", subtleHsv[1] < normalHsv[1])
        assertTrue("Expected subtle val < normal val", subtleHsv[2] < normalHsv[2])
        assertTrue("Expected vibrant sat > normal sat", vibrantHsv[1] > normalHsv[1])
        assertTrue("Expected vibrant val > normal val", vibrantHsv[2] > normalHsv[2])
        assertTrue("Expected dark vibrant val <= 0.68f, got ${vibrantHsv[2]}", vibrantHsv[2] <= 0.68f)
    }
}
