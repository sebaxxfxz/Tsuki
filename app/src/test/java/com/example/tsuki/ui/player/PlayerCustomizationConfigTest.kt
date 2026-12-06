package com.example.tsuki.ui.player

import com.example.tsuki.data.local.ProgressBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerCustomizationConfigTest {

    @Test
    fun playerArtworkStyle_fromString_parsesCaseInsensitiveAndDefaultsToSquare() {
        assertEquals(PlayerArtworkStyle.SQUARE, PlayerArtworkStyle.fromString("square"))
        assertEquals(PlayerArtworkStyle.IMMERSIVE, PlayerArtworkStyle.fromString("IMMERSIVE"))
        assertEquals(PlayerArtworkStyle.IMMERSIVE, PlayerArtworkStyle.fromString("Immersive"))
        assertEquals(PlayerArtworkStyle.SQUARE, PlayerArtworkStyle.fromString(null))
        assertEquals(PlayerArtworkStyle.SQUARE, PlayerArtworkStyle.fromString("INVALID"))
    }

    @Test
    fun sanitizeCornerDp_clampsBoundsAndHandlesNonFinite() {
        assertEquals(0f, PlayerCustomizationConfig.sanitizeCornerDp(-5f), 0.001f)
        assertEquals(36f, PlayerCustomizationConfig.sanitizeCornerDp(60f), 0.001f)
        assertEquals(
            PlayerCustomizationConfig.DEFAULT_ARTWORK_CORNER_DP,
            PlayerCustomizationConfig.sanitizeCornerDp(Float.NaN),
            0.001f
        )
        assertEquals(
            PlayerCustomizationConfig.DEFAULT_ARTWORK_CORNER_DP,
            PlayerCustomizationConfig.sanitizeCornerDp(Float.POSITIVE_INFINITY),
            0.001f
        )
        assertEquals(18f, PlayerCustomizationConfig.sanitizeCornerDp(18f), 0.001f)
    }

    @Test
    fun playerCustomizationConfig_defaultsMatchApprovedSpec() {
        val defaults = PlayerCustomizationConfig()
        assertEquals(PlayerArtworkStyle.SQUARE, defaults.artworkStyle)
        assertEquals(PlayerBackgroundStyle.MESH, defaults.backgroundStyle)
        assertEquals(NowPlayingStyle.MODERN, defaults.nowPlayingStyle)
        assertEquals(28f, defaults.artworkCornerDp, 0.001f)
        assertTrue(defaults.animatedArtworkEnabled)
        assertFalse(defaults.showVolumeSlider)
    }

    @Test
    fun volumeMapping_handlesBoundsAndRounding() {
        assertEquals(0f, volumeIndexToProgress(current = 5, maxVolume = 0), 0.001f)
        assertEquals(0, volumeProgressToIndex(progress = 0.5f, maxVolume = 0))
        assertEquals(0f, volumeIndexToProgress(current = -2, maxVolume = 15), 0.001f)
        assertEquals(1f, volumeIndexToProgress(current = 20, maxVolume = 15), 0.001f)
        assertEquals(0.5f, volumeIndexToProgress(current = 5, maxVolume = 10), 0.001f)
        assertEquals(0, volumeProgressToIndex(progress = -0.3f, maxVolume = 15))
        assertEquals(15, volumeProgressToIndex(progress = 1.5f, maxVolume = 15))
        assertEquals(8, volumeProgressToIndex(progress = 0.5f, maxVolume = 15))
    }

    @Test
    fun controlsStyle_titleAlignment_backdropIntensity_andHeroHeight_parseCorrectly() {
        assertEquals(PlayerControlsStyle.PILL, PlayerControlsStyle.fromString("pill"))
        assertEquals(PlayerControlsStyle.CIRCULAR, PlayerControlsStyle.fromString("CIRCULAR"))
        assertEquals(PlayerControlsStyle.GLASS, PlayerControlsStyle.fromString("Glass"))
        assertEquals(PlayerControlsStyle.PILL, PlayerControlsStyle.fromString(null))
        assertEquals(PlayerControlsStyle.PILL, PlayerControlsStyle.fromString("OTHER"))

        assertEquals(PlayerTitleAlignment.START, PlayerTitleAlignment.fromString("start"))
        assertEquals(PlayerTitleAlignment.CENTER, PlayerTitleAlignment.fromString("CENTER"))
        assertEquals(PlayerTitleAlignment.START, PlayerTitleAlignment.fromString(null))

        assertEquals(PlayerBackdropIntensity.SUBTLE, PlayerBackdropIntensity.fromString("subtle"))
        assertEquals(PlayerBackdropIntensity.NORMAL, PlayerBackdropIntensity.fromString("NORMAL"))
        assertEquals(PlayerBackdropIntensity.VIBRANT, PlayerBackdropIntensity.fromString("Vibrant"))
        assertEquals(PlayerBackdropIntensity.NORMAL, PlayerBackdropIntensity.fromString(null))

        assertEquals(0.50f, ImmersiveHeroHeight.fromString("COMPACT").fraction, 0.001f)
        assertEquals(0.60f, ImmersiveHeroHeight.fromString("medium").fraction, 0.001f)
        assertEquals(0.70f, ImmersiveHeroHeight.fromString("TALL").fraction, 0.001f)
        assertEquals(ImmersiveHeroHeight.MEDIUM, ImmersiveHeroHeight.fromString(null))
    }

    @Test
    fun presetSpec_returnsDistinctAndCoherentConfigurations() {
        val (tsukiCfg, tsukiBar) = presetSpec(PlayerCustomizationPreset.TSUKI)
        assertEquals(PlayerArtworkStyle.SQUARE, tsukiCfg.artworkStyle)
        assertEquals(PlayerBackgroundStyle.MESH, tsukiCfg.backgroundStyle)
        assertEquals(ProgressBarStyle.WAVY, tsukiBar)

        val (immCfg, _) = presetSpec(PlayerCustomizationPreset.IMMERSIVE)
        assertEquals(PlayerArtworkStyle.IMMERSIVE, immCfg.artworkStyle)
        assertTrue(immCfg.showVolumeSlider)

        val (appleCfg, _) = presetSpec(PlayerCustomizationPreset.APPLE)
        assertEquals(PlayerBackgroundStyle.BLUR, appleCfg.backgroundStyle)
        assertEquals(PlayerControlsStyle.CIRCULAR, appleCfg.controlsStyle)
        assertEquals(PlayerTitleAlignment.CENTER, appleCfg.titleAlignment)

        val (amoledCfg, _) = presetSpec(PlayerCustomizationPreset.AMOLED)
        assertEquals(PlayerBackgroundStyle.AMOLED, amoledCfg.backgroundStyle)
        assertEquals(PlayerControlsStyle.GLASS, amoledCfg.controlsStyle)
        assertFalse(amoledCfg.backgroundMotionEnabled)
    }

    @Test
    fun miniPlayerStyle_fromString_parsesCaseInsensitiveAndDefaultsToFloatingPill() {
        assertEquals(MiniPlayerStyle.FLOATING_PILL, MiniPlayerStyle.fromString("floating_pill"))
        assertEquals(MiniPlayerStyle.ARTWORK_TINT, MiniPlayerStyle.fromString("ARTWORK_TINT"))
        assertEquals(MiniPlayerStyle.COMPACT_DOCK, MiniPlayerStyle.fromString("Compact_Dock"))
        assertEquals(MiniPlayerStyle.FLOATING_PILL, MiniPlayerStyle.fromString(null))
        assertEquals(MiniPlayerStyle.FLOATING_PILL, MiniPlayerStyle.fromString("UNKNOWN"))
    }

    @Test
    fun bottomLayout_fromString_parsesCaseInsensitiveAndDefaultsToCompactOneRow() {
        assertEquals(PlayerBottomLayout.COMPACT_ONE_ROW, PlayerBottomLayout.fromString("compact_one_row"))
        assertEquals(PlayerBottomLayout.FULL_TWO_ROWS, PlayerBottomLayout.fromString("FULL_TWO_ROWS"))
        assertEquals(PlayerBottomLayout.COMPACT_ONE_ROW, PlayerBottomLayout.fromString(null))
        assertEquals(PlayerBottomLayout.COMPACT_ONE_ROW, PlayerBottomLayout.fromString("UNKNOWN"))
        assertEquals(PlayerBottomLayout.COMPACT_ONE_ROW, PlayerCustomizationConfig().bottomLayout)
    }

    @Test
    fun resolveLyricsBackAction_handlesInactiveInlineAndFullscreenStates() {
        assertEquals(LyricsBackAction.NONE, resolveLyricsBackAction(isLyricsActive = false, isLyricsFullscreen = false))
        assertEquals(LyricsBackAction.NONE, resolveLyricsBackAction(isLyricsActive = false, isLyricsFullscreen = true))
        assertEquals(LyricsBackAction.CLOSE_LYRICS, resolveLyricsBackAction(isLyricsActive = true, isLyricsFullscreen = false))
        assertEquals(LyricsBackAction.EXIT_FULLSCREEN, resolveLyricsBackAction(isLyricsActive = true, isLyricsFullscreen = true))
    }

    @Test
    fun resolveLyricsTextSizeSp_clampsInlineAndPreservesFullscreen() {
        assertEquals(26, resolveLyricsTextSizeSp(configuredSp = 30, inlineMode = true))
        assertEquals(20, resolveLyricsTextSizeSp(configuredSp = 18, inlineMode = true))
        assertEquals(24, resolveLyricsTextSizeSp(configuredSp = 24, inlineMode = true))
        assertEquals(30, resolveLyricsTextSizeSp(configuredSp = 30, inlineMode = false))
        assertEquals(16, resolveLyricsTextSizeSp(configuredSp = 10, inlineMode = false))
        assertEquals(40, resolveLyricsTextSizeSp(configuredSp = 50, inlineMode = false))
    }

    @Test
    fun resolvePlayerStageBackAction_handlesArtworkInlineAndFullscreen() {
        assertEquals(PlayerStageBackAction.NONE, resolvePlayerStageBackAction(selectedTab = 0, isStageFullscreen = false))
        assertEquals(PlayerStageBackAction.NONE, resolvePlayerStageBackAction(selectedTab = 0, isStageFullscreen = true))
        assertEquals(PlayerStageBackAction.RETURN_TO_ARTWORK, resolvePlayerStageBackAction(selectedTab = 1, isStageFullscreen = false))
        assertEquals(PlayerStageBackAction.RETURN_TO_ARTWORK, resolvePlayerStageBackAction(selectedTab = 2, isStageFullscreen = false))
        assertEquals(PlayerStageBackAction.EXIT_FULLSCREEN, resolvePlayerStageBackAction(selectedTab = 1, isStageFullscreen = true))
        assertEquals(PlayerStageBackAction.EXIT_FULLSCREEN, resolvePlayerStageBackAction(selectedTab = 2, isStageFullscreen = true))
    }
}
