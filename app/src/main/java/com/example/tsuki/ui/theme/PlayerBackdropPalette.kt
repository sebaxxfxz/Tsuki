package com.example.tsuki.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.tsuki.ui.player.PlayerBackdropIntensity
import kotlin.math.PI
import kotlin.math.abs

data class SwatchSample(
    val rgb: Int,
    val population: Int
)

data class PlayerBackdropPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val quaternary: Color
)

fun advanceBackdropPhase(
    currentPhase: Float,
    deltaNanos: Long,
    isPlaying: Boolean,
    speedRadPerSec: Float = 0.24f
): Float {
    if (!isPlaying || deltaNanos <= 0L) return currentPhase
    val dtSeconds = (deltaNanos / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
    val twoPi = (2.0 * PI).toFloat()
    val next = (currentPhase + dtSeconds * speedRadPerSec) % twoPi
    return if (next < 0f) next + twoPi else next
}

object PlayerPaletteSelector {

    private const val MIN_POPULATION_FRACTION = 0.005f

    fun rgbToHsv(r: Float, g: Float, b: Float): FloatArray {
        val rc = r.coerceIn(0f, 1f)
        val gc = g.coerceIn(0f, 1f)
        val bc = b.coerceIn(0f, 1f)
        val max = maxOf(rc, gc, bc)
        val min = minOf(rc, gc, bc)
        val delta = max - min

        val hue = when {
            delta <= 1e-6f -> 0f
            max == rc -> 60f * (((gc - bc) / delta) % 6f)
            max == gc -> 60f * (((bc - rc) / delta) + 2f)
            else -> 60f * (((rc - gc) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val saturation = if (max <= 1e-6f) 0f else delta / max
        return floatArrayOf(hue, saturation, max)
    }

    fun colorToHsv(color: Color): FloatArray = rgbToHsv(color.red, color.green, color.blue)

    fun hsvToColor(h: Float, s: Float, v: Float): Color {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val value = v.coerceIn(0f, 1f)
        val c = value * sat
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = value - c
        val (r1, g1, b1) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f)
        )
    }

    private fun intRgbToColor(rgb: Int): Color {
        val r = ((rgb shr 16) and 0xFF) / 255f
        val g = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        return Color(red = r, green = g, blue = b)
    }

    private fun isPerceptuallyDistinct(a: Color, b: Color): Boolean {
        val hsvA = colorToHsv(a)
        val hsvB = colorToHsv(b)
        var hueDelta = abs(hsvA[0] - hsvB[0])
        if (hueDelta > 180f) hueDelta = 360f - hueDelta
        val satDelta = abs(hsvA[1] - hsvB[1])
        val valDelta = abs(hsvA[2] - hsvB[2])
        return hueDelta >= 24f || satDelta >= 0.22f || valDelta >= 0.22f
    }

    private fun scoreCandidate(color: Color, population: Int, totalPopulation: Int): Float {
        val hsv = colorToHsv(color)
        if (hsv[2] < 0.07f || (hsv[2] > 0.96f && hsv[1] < 0.08f)) return 0f
        val popFraction = population.toFloat() / totalPopulation.coerceAtLeast(1)
        val midTone = (1f - abs(hsv[2] - 0.50f) * 1.15f).coerceIn(0.10f, 1f)
        val chromaBoost = 0.35f + 0.65f * hsv[1]
        return popFraction * chromaBoost * midTone
    }

    private fun synthesizeSlot(base: Color, slotIndex: Int): Color {
        val hsv = colorToHsv(base)
        return if (hsv[1] < 0.08f) {
            val vSteps = floatArrayOf(0.42f, 0.28f, 0.56f, 0.18f)
            hsvToColor(hsv[0], hsv[1].coerceAtMost(0.06f), vSteps[slotIndex.coerceIn(0, 3)])
        } else {
            val hueOffsets = floatArrayOf(0f, 28f, -28f, 55f)
            val satScales = floatArrayOf(1f, 0.92f, 1.08f, 0.85f)
            val valTargets = floatArrayOf(
                hsv[2].coerceIn(0.32f, 0.72f),
                (hsv[2] * 0.82f).coerceIn(0.24f, 0.64f),
                (hsv[2] * 1.15f).coerceIn(0.38f, 0.82f),
                (hsv[2] * 0.65f).coerceIn(0.18f, 0.50f)
            )
            val idx = slotIndex.coerceIn(0, 3)
            hsvToColor(
                h = hsv[0] + hueOffsets[idx],
                s = (hsv[1] * satScales[idx]).coerceIn(0.25f, 0.90f),
                v = valTargets[idx]
            )
        }
    }

    fun selectBackdropPalette(
        swatches: List<SwatchSample>,
        fallbackDominant: Color,
        fallbackAccent: Color
    ): PlayerBackdropPalette {
        if (swatches.isEmpty()) {
            val base = fallbackDominant
            val sec = if (isPerceptuallyDistinct(base, fallbackAccent)) fallbackAccent else synthesizeSlot(base, 1)
            val ter = synthesizeSlot(base, 2)
            val qua = synthesizeSlot(base, 3)
            return PlayerBackdropPalette(base, sec, ter, qua)
        }

        val totalPopulation = swatches.sumOf { it.population.coerceAtLeast(0) }.coerceAtLeast(1)
        val filtered = swatches.filter {
            it.population.toFloat() / totalPopulation >= MIN_POPULATION_FRACTION
        }.ifEmpty { swatches }

        val ranked = filtered.mapNotNull { sample ->
            val color = intRgbToColor(sample.rgb)
            val score = scoreCandidate(color, sample.population, totalPopulation)
            if (score > 0f) color to score else null
        }.sortedByDescending { it.second }.map { it.first }
            .ifEmpty {
                filtered.sortedByDescending { it.population }.map { intRgbToColor(it.rgb) }
            }

        val selected = mutableListOf<Color>()
        for (candidate in ranked) {
            if (selected.none { !isPerceptuallyDistinct(it, candidate) }) {
                selected.add(candidate)
                if (selected.size == 4) break
            }
        }

        val anchor = selected.firstOrNull() ?: fallbackDominant
        var synthIdx = 1
        while (selected.size < 4 && synthIdx <= 6) {
            val synthesized = synthesizeSlot(anchor, (selected.size + synthIdx - 1) % 4)
            if (selected.none { !isPerceptuallyDistinct(it, synthesized) } || synthIdx >= 4) {
                selected.add(synthesized)
            }
            synthIdx++
        }
        while (selected.size < 4) {
            selected.add(synthesizeSlot(anchor, selected.size))
        }

        return PlayerBackdropPalette(
            primary = selected[0],
            secondary = selected[1],
            tertiary = selected[2],
            quaternary = selected[3]
        )
    }

    fun tuneForBackdrop(
        palette: PlayerBackdropPalette,
        isDark: Boolean,
        intensity: PlayerBackdropIntensity = PlayerBackdropIntensity.NORMAL
    ): PlayerBackdropPalette {
        fun tuneColor(color: Color, darkMinV: Float, darkMaxV: Float, lightMinV: Float, lightMaxV: Float): Color {
            val hsv = colorToHsv(color)
            return if (isDark) {
                val baseSat = if (hsv[1] > 0.08f) hsv[1].coerceIn(0.38f, 0.82f) else hsv[1].coerceAtMost(0.06f)
                val baseVal = hsv[2].coerceIn(darkMinV, darkMaxV)
                when (intensity) {
                    PlayerBackdropIntensity.SUBTLE -> hsvToColor(
                        hsv[0],
                        (baseSat * 0.65f).coerceIn(0f, 0.56f),
                        (baseVal * 0.76f).coerceIn(0.10f, 0.42f)
                    )
                    PlayerBackdropIntensity.NORMAL -> hsvToColor(hsv[0], baseSat, baseVal)
                    PlayerBackdropIntensity.VIBRANT -> hsvToColor(
                        hsv[0],
                        if (hsv[1] > 0.08f) (baseSat * 1.24f).coerceIn(0.50f, 0.94f) else baseSat,
                        (baseVal * 1.18f).coerceIn(0.22f, 0.66f)
                    )
                }
            } else {
                val baseSat = if (hsv[1] > 0.08f) hsv[1].coerceIn(0.14f, 0.40f) else hsv[1].coerceAtMost(0.06f)
                val baseVal = hsv[2].coerceIn(lightMinV, lightMaxV)
                when (intensity) {
                    PlayerBackdropIntensity.SUBTLE -> hsvToColor(
                        hsv[0],
                        (baseSat * 0.65f).coerceIn(0f, 0.26f),
                        (baseVal + 0.04f).coerceIn(0.86f, 0.97f)
                    )
                    PlayerBackdropIntensity.NORMAL -> hsvToColor(hsv[0], baseSat, baseVal)
                    PlayerBackdropIntensity.VIBRANT -> hsvToColor(
                        hsv[0],
                        if (hsv[1] > 0.08f) (baseSat * 1.24f).coerceIn(0.22f, 0.54f) else baseSat,
                        (baseVal - 0.02f).coerceIn(0.78f, 0.94f)
                    )
                }
            }
        }

        return PlayerBackdropPalette(
            primary = tuneColor(palette.primary, 0.34f, 0.52f, 0.84f, 0.94f),
            secondary = tuneColor(palette.secondary, 0.26f, 0.44f, 0.82f, 0.92f),
            tertiary = tuneColor(palette.tertiary, 0.40f, 0.58f, 0.86f, 0.95f),
            quaternary = tuneColor(palette.quaternary, 0.16f, 0.28f, 0.80f, 0.90f)
        )
    }
}
