package com.example.tsuki.ui.components

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.example.tsuki.ui.theme.pureBlack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoHeaderColorsTest {

    @Test
    fun oledModeUsesNeutralTokens() {
        val baseDark = darkColorScheme(
            primary = Color(0xFF3366FF),
            primaryContainer = Color(0xFF102080),
            onPrimaryContainer = Color(0xFFD0E0FF),
            surface = Color(0xFF1C1B1F),
            onSurface = Color(0xFFE6E1E5),
            onSurfaceVariant = Color(0xFFCAC4D0),
            outlineVariant = Color(0xFF49454F)
        )
        val oledScheme = baseDark.pureBlack(true)

        val colors = videoHeaderColors(oledScheme, isOled = true)

        assertEquals(oledScheme.onSurface, colors.iconTint)
        assertNotEquals(oledScheme.primary, colors.iconTint)
        assertEquals(oledScheme.surfaceVariant, colors.avatarContainer)
        assertNotEquals(oledScheme.primaryContainer, colors.avatarContainer)
        assertEquals(oledScheme.onSurfaceVariant, colors.avatarContent)
        assertTrue(colors.hairline.alpha < 0.2f)
    }

    @Test
    fun standardModePreservesPrimaryTokens() {
        val baseDark = darkColorScheme(
            primary = Color(0xFF3366FF),
            primaryContainer = Color(0xFF102080),
            onPrimaryContainer = Color(0xFFD0E0FF),
            surface = Color(0xFF1C1B1F),
            onSurface = Color(0xFFE6E1E5),
            onSurfaceVariant = Color(0xFFCAC4D0),
            outlineVariant = Color(0xFF49454F)
        )

        val colors = videoHeaderColors(baseDark, isOled = false)

        assertEquals(baseDark.primary, colors.iconTint)
        assertEquals(baseDark.primaryContainer, colors.avatarContainer)
        assertEquals(baseDark.onPrimaryContainer, colors.avatarContent)
        assertEquals(baseDark.outlineVariant.copy(alpha = 0.35f), colors.hairline)
        assertEquals(baseDark.onSurface, colors.wordmark)
        assertEquals(baseDark.onSurfaceVariant, colors.metadata)
    }
}
