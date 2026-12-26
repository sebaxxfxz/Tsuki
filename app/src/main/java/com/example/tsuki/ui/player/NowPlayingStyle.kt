package com.example.tsuki.ui.player

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.ProgressBarStyle
import com.example.tsuki.data.local.playerDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

enum class NowPlayingStyle(val id: String) {
    MODERN("MODERN"),
    CANVAS("CANVAS"),
    AOD("AOD");

    companion object {
        val KEY_NOW_PLAYING_STYLE = stringPreferencesKey("now_playing_style")

        fun fromString(value: String?): NowPlayingStyle = when (value?.uppercase()) {
            "CANVAS" -> CANVAS
            "AOD" -> AOD
            else -> MODERN
        }
    }
}

val Context.nowPlayingStyleFlow: Flow<NowPlayingStyle>
    get() = playerDataStore.data.map { prefs ->
        NowPlayingStyle.fromString(prefs[NowPlayingStyle.KEY_NOW_PLAYING_STYLE])
    }

suspend fun Context.setNowPlayingStyle(style: NowPlayingStyle) {
    playerDataStore.edit { prefs ->
        prefs[NowPlayingStyle.KEY_NOW_PLAYING_STYLE] = style.id
    }
}

enum class PlayerBackgroundStyle(val id: String) {
    MESH("MESH"),
    BLUR("BLUR"),
    GRADIENT("GRADIENT"),
    AMOLED("AMOLED");

    companion object {
        val KEY_PLAYER_BACKGROUND_STYLE = stringPreferencesKey("player_background_style")

        fun fromString(value: String?): PlayerBackgroundStyle = when (value?.uppercase()) {
            "BLUR" -> BLUR
            "GRADIENT" -> GRADIENT
            "AMOLED" -> AMOLED
            else -> MESH
        }
    }
}

val Context.playerBackgroundStyleFlow: Flow<PlayerBackgroundStyle>
    get() = playerDataStore.data.map { prefs ->
        PlayerBackgroundStyle.fromString(prefs[PlayerBackgroundStyle.KEY_PLAYER_BACKGROUND_STYLE])
    }

suspend fun Context.setPlayerBackgroundStyle(style: PlayerBackgroundStyle) {
    playerDataStore.edit { prefs ->
        prefs[PlayerBackgroundStyle.KEY_PLAYER_BACKGROUND_STYLE] = style.id
    }
}

enum class PlayerArtworkStyle(val id: String) {
    SQUARE("SQUARE"),
    IMMERSIVE("IMMERSIVE");

    companion object {
        val KEY_PLAYER_ARTWORK_STYLE = stringPreferencesKey("player_artwork_style")

        fun fromString(value: String?): PlayerArtworkStyle = when (value?.uppercase()) {
            "IMMERSIVE" -> IMMERSIVE
            else -> SQUARE
        }
    }
}

enum class PlayerControlsStyle(val id: String) {
    PILL("PILL"),
    CIRCULAR("CIRCULAR"),
    GLASS("GLASS");

    companion object {
        val KEY_PLAYER_CONTROLS_STYLE = stringPreferencesKey("player_controls_style")

        fun fromString(value: String?): PlayerControlsStyle = when (value?.uppercase()) {
            "CIRCULAR" -> CIRCULAR
            "GLASS" -> GLASS
            else -> PILL
        }
    }
}

enum class PlayerTitleAlignment(val id: String) {
    START("START"),
    CENTER("CENTER");

    companion object {
        val KEY_PLAYER_TITLE_ALIGNMENT = stringPreferencesKey("player_title_alignment")

        fun fromString(value: String?): PlayerTitleAlignment = when (value?.uppercase()) {
            "CENTER" -> CENTER
            else -> START
        }
    }
}

enum class PlayerBackdropIntensity(val id: String) {
    SUBTLE("SUBTLE"),
    NORMAL("NORMAL"),
    VIBRANT("VIBRANT");

    companion object {
        val KEY_PLAYER_BACKDROP_INTENSITY = stringPreferencesKey("player_backdrop_intensity")

        fun fromString(value: String?): PlayerBackdropIntensity = when (value?.uppercase()) {
            "SUBTLE" -> SUBTLE
            "VIBRANT" -> VIBRANT
            else -> NORMAL
        }
    }
}

enum class ImmersiveHeroHeight(val id: String, val fraction: Float) {
    COMPACT("COMPACT", 0.50f),
    MEDIUM("MEDIUM", 0.60f),
    TALL("TALL", 0.70f);

    companion object {
        val KEY_IMMERSIVE_HERO_HEIGHT = stringPreferencesKey("player_immersive_hero_height")

        fun fromString(value: String?): ImmersiveHeroHeight = when (value?.uppercase()) {
            "COMPACT" -> COMPACT
            "TALL" -> TALL
            else -> MEDIUM
        }
    }
}

enum class PlayerCustomizationPreset {
    TSUKI,
    IMMERSIVE,
    APPLE,
    AMOLED
}

enum class MiniPlayerStyle(val id: String) {
    FLOATING_PILL("FLOATING_PILL"),
    ARTWORK_TINT("ARTWORK_TINT"),
    COMPACT_DOCK("COMPACT_DOCK");

    companion object {
        val KEY_MINI_PLAYER_STYLE = stringPreferencesKey("mini_player_style")

        fun fromString(value: String?): MiniPlayerStyle = when (value?.uppercase()) {
            "ARTWORK_TINT" -> ARTWORK_TINT
            "COMPACT_DOCK" -> COMPACT_DOCK
            else -> FLOATING_PILL
        }
    }
}

enum class MiniPlayerMinimizedMode(val id: String) {
    NAV_BAR_DISC("NAV_BAR_DISC"),
    CORNER_BUBBLE("CORNER_BUBBLE");

    companion object {
        val KEY_MINI_PLAYER_MINIMIZED_MODE = stringPreferencesKey("mini_player_minimized_mode")

        fun fromString(value: String?): MiniPlayerMinimizedMode = when (value?.uppercase()) {
            "CORNER_BUBBLE" -> CORNER_BUBBLE
            else -> NAV_BAR_DISC
        }
    }
}

enum class PlayerBottomLayout(val id: String) {
    COMPACT_ONE_ROW("COMPACT_ONE_ROW"),
    FULL_TWO_ROWS("FULL_TWO_ROWS");

    companion object {
        val KEY_PLAYER_BOTTOM_LAYOUT = stringPreferencesKey("player_bottom_layout")

        fun fromString(value: String?): PlayerBottomLayout = when (value?.uppercase()) {
            "COMPACT_ONE_ROW" -> COMPACT_ONE_ROW
            else -> FULL_TWO_ROWS
        }
    }
}

data class PlayerCustomizationConfig(
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.MODERN,
    val backgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.MESH,
    val artworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.SQUARE,
    val artworkCornerDp: Float = DEFAULT_ARTWORK_CORNER_DP,
    val animatedArtworkEnabled: Boolean = true,
    val showVolumeSlider: Boolean = false,
    val controlsStyle: PlayerControlsStyle = PlayerControlsStyle.PILL,
    val titleAlignment: PlayerTitleAlignment = PlayerTitleAlignment.START,
    val backdropIntensity: PlayerBackdropIntensity = PlayerBackdropIntensity.NORMAL,
    val backgroundMotionEnabled: Boolean = true,
    val showUtilityRow: Boolean = true,
    val immersiveHeroHeight: ImmersiveHeroHeight = ImmersiveHeroHeight.MEDIUM,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_PILL,
    val bottomLayout: PlayerBottomLayout = PlayerBottomLayout.FULL_TWO_ROWS,
    val miniPlayerMinimizedMode: MiniPlayerMinimizedMode = MiniPlayerMinimizedMode.NAV_BAR_DISC,
    val miniPlayerAutoMinimizeOnScroll: Boolean = true,
    val artworkTransitionEnabled: Boolean = true,
    val artworkTransitionMiniPlayer: Boolean = true
) {
    companion object {
        const val MIN_ARTWORK_CORNER_DP = 0f
        const val MAX_ARTWORK_CORNER_DP = 36f
        const val DEFAULT_ARTWORK_CORNER_DP = 28f

        val KEY_PLAYER_ARTWORK_CORNER_DP = floatPreferencesKey("player_artwork_corner_dp")
        val KEY_PLAYER_ANIMATED_ARTWORK = booleanPreferencesKey("player_animated_artwork")
        val KEY_PLAYER_SHOW_VOLUME_SLIDER = booleanPreferencesKey("player_show_volume_slider")
        val KEY_PLAYER_BACKGROUND_MOTION = booleanPreferencesKey("player_background_motion")
        val KEY_PLAYER_SHOW_UTILITY_ROW = booleanPreferencesKey("player_show_utility_row")
        val KEY_MINI_PLAYER_AUTO_MINIMIZE_ON_SCROLL = booleanPreferencesKey("mini_player_auto_minimize_on_scroll")
        val KEY_PLAYER_ARTWORK_TRANSITION = booleanPreferencesKey("player_artwork_transition")
        val KEY_PLAYER_MINI_ARTWORK_TRANSITION = booleanPreferencesKey("player_mini_artwork_transition")

        fun sanitizeCornerDp(value: Float): Float {
            if (!value.isFinite()) return DEFAULT_ARTWORK_CORNER_DP
            return value.coerceIn(MIN_ARTWORK_CORNER_DP, MAX_ARTWORK_CORNER_DP)
        }
    }
}

fun presetSpec(preset: PlayerCustomizationPreset): Pair<PlayerCustomizationConfig, ProgressBarStyle> {
    return when (preset) {
        PlayerCustomizationPreset.TSUKI -> PlayerCustomizationConfig(
            nowPlayingStyle = NowPlayingStyle.MODERN,
            backgroundStyle = PlayerBackgroundStyle.MESH,
            artworkStyle = PlayerArtworkStyle.SQUARE,
            artworkCornerDp = 28f,
            animatedArtworkEnabled = true,
            showVolumeSlider = false,
            controlsStyle = PlayerControlsStyle.PILL,
            titleAlignment = PlayerTitleAlignment.START,
            backdropIntensity = PlayerBackdropIntensity.NORMAL,
            backgroundMotionEnabled = true,
            showUtilityRow = true,
            immersiveHeroHeight = ImmersiveHeroHeight.MEDIUM,
            miniPlayerStyle = MiniPlayerStyle.FLOATING_PILL
        ) to ProgressBarStyle.WAVY

        PlayerCustomizationPreset.IMMERSIVE -> PlayerCustomizationConfig(
            nowPlayingStyle = NowPlayingStyle.MODERN,
            backgroundStyle = PlayerBackgroundStyle.MESH,
            artworkStyle = PlayerArtworkStyle.IMMERSIVE,
            artworkCornerDp = 28f,
            animatedArtworkEnabled = true,
            showVolumeSlider = true,
            controlsStyle = PlayerControlsStyle.PILL,
            titleAlignment = PlayerTitleAlignment.START,
            backdropIntensity = PlayerBackdropIntensity.VIBRANT,
            backgroundMotionEnabled = true,
            showUtilityRow = true,
            immersiveHeroHeight = ImmersiveHeroHeight.MEDIUM,
            miniPlayerStyle = MiniPlayerStyle.ARTWORK_TINT
        ) to ProgressBarStyle.THICK

        PlayerCustomizationPreset.APPLE -> PlayerCustomizationConfig(
            nowPlayingStyle = NowPlayingStyle.MODERN,
            backgroundStyle = PlayerBackgroundStyle.BLUR,
            artworkStyle = PlayerArtworkStyle.SQUARE,
            artworkCornerDp = 16f,
            animatedArtworkEnabled = true,
            showVolumeSlider = true,
            controlsStyle = PlayerControlsStyle.CIRCULAR,
            titleAlignment = PlayerTitleAlignment.CENTER,
            backdropIntensity = PlayerBackdropIntensity.NORMAL,
            backgroundMotionEnabled = true,
            showUtilityRow = false,
            immersiveHeroHeight = ImmersiveHeroHeight.MEDIUM,
            miniPlayerStyle = MiniPlayerStyle.COMPACT_DOCK
        ) to ProgressBarStyle.STANDARD

        PlayerCustomizationPreset.AMOLED -> PlayerCustomizationConfig(
            nowPlayingStyle = NowPlayingStyle.MODERN,
            backgroundStyle = PlayerBackgroundStyle.AMOLED,
            artworkStyle = PlayerArtworkStyle.SQUARE,
            artworkCornerDp = 24f,
            animatedArtworkEnabled = false,
            showVolumeSlider = false,
            controlsStyle = PlayerControlsStyle.GLASS,
            titleAlignment = PlayerTitleAlignment.START,
            backdropIntensity = PlayerBackdropIntensity.SUBTLE,
            backgroundMotionEnabled = false,
            showUtilityRow = true,
            immersiveHeroHeight = ImmersiveHeroHeight.COMPACT,
            miniPlayerStyle = MiniPlayerStyle.COMPACT_DOCK
        ) to ProgressBarStyle.MINIMAL
    }
}

fun volumeIndexToProgress(current: Int, maxVolume: Int): Float {
    if (maxVolume <= 0) return 0f
    return (current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
}

fun volumeProgressToIndex(progress: Float, maxVolume: Int): Int {
    if (maxVolume <= 0) return 0
    return (progress.coerceIn(0f, 1f) * maxVolume.toFloat()).roundToInt().coerceIn(0, maxVolume)
}

val Context.playerCustomizationFlow: Flow<PlayerCustomizationConfig>
    get() = playerDataStore.data.map { prefs ->
        PlayerCustomizationConfig(
            nowPlayingStyle = NowPlayingStyle.fromString(prefs[NowPlayingStyle.KEY_NOW_PLAYING_STYLE]),
            backgroundStyle = PlayerBackgroundStyle.fromString(prefs[PlayerBackgroundStyle.KEY_PLAYER_BACKGROUND_STYLE]),
            artworkStyle = PlayerArtworkStyle.fromString(prefs[PlayerArtworkStyle.KEY_PLAYER_ARTWORK_STYLE]),
            artworkCornerDp = PlayerCustomizationConfig.sanitizeCornerDp(
                prefs[PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_CORNER_DP]
                    ?: PlayerCustomizationConfig.DEFAULT_ARTWORK_CORNER_DP
            ),
            animatedArtworkEnabled = prefs[PlayerCustomizationConfig.KEY_PLAYER_ANIMATED_ARTWORK] ?: true,
            showVolumeSlider = prefs[PlayerCustomizationConfig.KEY_PLAYER_SHOW_VOLUME_SLIDER] ?: false,
            controlsStyle = PlayerControlsStyle.fromString(prefs[PlayerControlsStyle.KEY_PLAYER_CONTROLS_STYLE]),
            titleAlignment = PlayerTitleAlignment.fromString(prefs[PlayerTitleAlignment.KEY_PLAYER_TITLE_ALIGNMENT]),
            backdropIntensity = PlayerBackdropIntensity.fromString(prefs[PlayerBackdropIntensity.KEY_PLAYER_BACKDROP_INTENSITY]),
            backgroundMotionEnabled = prefs[PlayerCustomizationConfig.KEY_PLAYER_BACKGROUND_MOTION] ?: true,
            showUtilityRow = prefs[PlayerCustomizationConfig.KEY_PLAYER_SHOW_UTILITY_ROW] ?: true,
            immersiveHeroHeight = ImmersiveHeroHeight.fromString(prefs[ImmersiveHeroHeight.KEY_IMMERSIVE_HERO_HEIGHT]),
            miniPlayerStyle = MiniPlayerStyle.fromString(prefs[MiniPlayerStyle.KEY_MINI_PLAYER_STYLE]),
            bottomLayout = PlayerBottomLayout.fromString(prefs[PlayerBottomLayout.KEY_PLAYER_BOTTOM_LAYOUT]),
            miniPlayerMinimizedMode = MiniPlayerMinimizedMode.fromString(prefs[MiniPlayerMinimizedMode.KEY_MINI_PLAYER_MINIMIZED_MODE]),
            miniPlayerAutoMinimizeOnScroll = prefs[PlayerCustomizationConfig.KEY_MINI_PLAYER_AUTO_MINIMIZE_ON_SCROLL] ?: true,
            artworkTransitionEnabled = prefs[PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_TRANSITION] ?: true,
            artworkTransitionMiniPlayer = prefs[PlayerCustomizationConfig.KEY_PLAYER_MINI_ARTWORK_TRANSITION] ?: true
        )
    }

suspend fun Context.setMiniPlayerMinimizedMode(mode: MiniPlayerMinimizedMode) {
    playerDataStore.edit { prefs ->
        prefs[MiniPlayerMinimizedMode.KEY_MINI_PLAYER_MINIMIZED_MODE] = mode.id
    }
}

suspend fun Context.setMiniPlayerAutoMinimizeOnScroll(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_MINI_PLAYER_AUTO_MINIMIZE_ON_SCROLL] = enabled
    }
}

suspend fun Context.setPlayerArtworkStyle(style: PlayerArtworkStyle) {
    playerDataStore.edit { prefs ->
        prefs[PlayerArtworkStyle.KEY_PLAYER_ARTWORK_STYLE] = style.id
    }
}

suspend fun Context.setPlayerArtworkCornerDp(cornerDp: Float) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_CORNER_DP] =
            PlayerCustomizationConfig.sanitizeCornerDp(cornerDp)
    }
}

suspend fun Context.setPlayerAnimatedArtworkEnabled(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_ANIMATED_ARTWORK] = enabled
    }
}

suspend fun Context.setPlayerArtworkTransitionEnabled(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_TRANSITION] = enabled
    }
}

suspend fun Context.setPlayerMiniArtworkTransitionEnabled(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_MINI_ARTWORK_TRANSITION] = enabled
    }
}

suspend fun Context.setPlayerShowVolumeSlider(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_SHOW_VOLUME_SLIDER] = enabled
    }
}

suspend fun Context.setPlayerControlsStyle(style: PlayerControlsStyle) {
    playerDataStore.edit { prefs ->
        prefs[PlayerControlsStyle.KEY_PLAYER_CONTROLS_STYLE] = style.id
    }
}

suspend fun Context.setPlayerTitleAlignment(alignment: PlayerTitleAlignment) {
    playerDataStore.edit { prefs ->
        prefs[PlayerTitleAlignment.KEY_PLAYER_TITLE_ALIGNMENT] = alignment.id
    }
}

suspend fun Context.setPlayerBackdropIntensity(intensity: PlayerBackdropIntensity) {
    playerDataStore.edit { prefs ->
        prefs[PlayerBackdropIntensity.KEY_PLAYER_BACKDROP_INTENSITY] = intensity.id
    }
}

suspend fun Context.setPlayerBackgroundMotionEnabled(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_BACKGROUND_MOTION] = enabled
    }
}

suspend fun Context.setPlayerShowUtilityRow(enabled: Boolean) {
    playerDataStore.edit { prefs ->
        prefs[PlayerCustomizationConfig.KEY_PLAYER_SHOW_UTILITY_ROW] = enabled
    }
}

suspend fun Context.setImmersiveHeroHeight(height: ImmersiveHeroHeight) {
    playerDataStore.edit { prefs ->
        prefs[ImmersiveHeroHeight.KEY_IMMERSIVE_HERO_HEIGHT] = height.id
    }
}

suspend fun Context.setMiniPlayerStyle(style: MiniPlayerStyle) {
    playerDataStore.edit { prefs ->
        prefs[MiniPlayerStyle.KEY_MINI_PLAYER_STYLE] = style.id
    }
}

suspend fun Context.setPlayerBottomLayout(layout: PlayerBottomLayout) {
    playerDataStore.edit { prefs ->
        prefs[PlayerBottomLayout.KEY_PLAYER_BOTTOM_LAYOUT] = layout.id
    }
}

suspend fun Context.applyPlayerCustomizationPreset(preset: PlayerCustomizationPreset) {
    val (cfg, _) = presetSpec(preset)
    playerDataStore.edit { prefs ->
        prefs[NowPlayingStyle.KEY_NOW_PLAYING_STYLE] = cfg.nowPlayingStyle.id
        prefs[PlayerBackgroundStyle.KEY_PLAYER_BACKGROUND_STYLE] = cfg.backgroundStyle.id
        prefs[PlayerArtworkStyle.KEY_PLAYER_ARTWORK_STYLE] = cfg.artworkStyle.id
        prefs[PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_CORNER_DP] = cfg.artworkCornerDp
        prefs[PlayerCustomizationConfig.KEY_PLAYER_ANIMATED_ARTWORK] = cfg.animatedArtworkEnabled
        prefs[PlayerCustomizationConfig.KEY_PLAYER_SHOW_VOLUME_SLIDER] = cfg.showVolumeSlider
        prefs[PlayerControlsStyle.KEY_PLAYER_CONTROLS_STYLE] = cfg.controlsStyle.id
        prefs[PlayerTitleAlignment.KEY_PLAYER_TITLE_ALIGNMENT] = cfg.titleAlignment.id
        prefs[PlayerBackdropIntensity.KEY_PLAYER_BACKDROP_INTENSITY] = cfg.backdropIntensity.id
        prefs[PlayerCustomizationConfig.KEY_PLAYER_BACKGROUND_MOTION] = cfg.backgroundMotionEnabled
        prefs[PlayerCustomizationConfig.KEY_PLAYER_SHOW_UTILITY_ROW] = cfg.showUtilityRow
        prefs[ImmersiveHeroHeight.KEY_IMMERSIVE_HERO_HEIGHT] = cfg.immersiveHeroHeight.id
        prefs[MiniPlayerStyle.KEY_MINI_PLAYER_STYLE] = cfg.miniPlayerStyle.id
        prefs[PlayerBottomLayout.KEY_PLAYER_BOTTOM_LAYOUT] = cfg.bottomLayout.id
        prefs[PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_TRANSITION] = cfg.artworkTransitionEnabled
        prefs[PlayerCustomizationConfig.KEY_PLAYER_MINI_ARTWORK_TRANSITION] = cfg.artworkTransitionMiniPlayer
        prefs[MiniPlayerMinimizedMode.KEY_MINI_PLAYER_MINIMIZED_MODE] = cfg.miniPlayerMinimizedMode.id
        prefs[PlayerCustomizationConfig.KEY_MINI_PLAYER_AUTO_MINIMIZE_ON_SCROLL] = cfg.miniPlayerAutoMinimizeOnScroll
    }
}

suspend fun Context.resetPlayerCustomization() {
    playerDataStore.edit { prefs ->
        prefs.remove(NowPlayingStyle.KEY_NOW_PLAYING_STYLE)
        prefs.remove(PlayerBackgroundStyle.KEY_PLAYER_BACKGROUND_STYLE)
        prefs.remove(PlayerArtworkStyle.KEY_PLAYER_ARTWORK_STYLE)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_CORNER_DP)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_ANIMATED_ARTWORK)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_SHOW_VOLUME_SLIDER)
        prefs.remove(PlayerControlsStyle.KEY_PLAYER_CONTROLS_STYLE)
        prefs.remove(PlayerTitleAlignment.KEY_PLAYER_TITLE_ALIGNMENT)
        prefs.remove(PlayerBackdropIntensity.KEY_PLAYER_BACKDROP_INTENSITY)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_BACKGROUND_MOTION)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_SHOW_UTILITY_ROW)
        prefs.remove(ImmersiveHeroHeight.KEY_IMMERSIVE_HERO_HEIGHT)
        prefs.remove(MiniPlayerStyle.KEY_MINI_PLAYER_STYLE)
        prefs.remove(PlayerBottomLayout.KEY_PLAYER_BOTTOM_LAYOUT)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_ARTWORK_TRANSITION)
        prefs.remove(PlayerCustomizationConfig.KEY_PLAYER_MINI_ARTWORK_TRANSITION)
        prefs.remove(MiniPlayerMinimizedMode.KEY_MINI_PLAYER_MINIMIZED_MODE)
        prefs.remove(PlayerCustomizationConfig.KEY_MINI_PLAYER_AUTO_MINIMIZE_ON_SCROLL)
    }
}

enum class LyricsBackAction {
    NONE,
    EXIT_FULLSCREEN,
    CLOSE_LYRICS
}

fun resolveLyricsBackAction(isLyricsActive: Boolean, isLyricsFullscreen: Boolean): LyricsBackAction {
    if (!isLyricsActive) return LyricsBackAction.NONE
    return if (isLyricsFullscreen) LyricsBackAction.EXIT_FULLSCREEN else LyricsBackAction.CLOSE_LYRICS
}

fun resolveLyricsTextSizeSp(configuredSp: Int, inlineMode: Boolean): Int {
    return if (inlineMode) configuredSp.coerceIn(20, 26) else configuredSp.coerceIn(PlayerPreferences.LYRICS_TEXT_SIZE_MIN, PlayerPreferences.LYRICS_TEXT_SIZE_MAX)
}

enum class PlayerStageBackAction {
    NONE,
    EXIT_FULLSCREEN,
    RETURN_TO_ARTWORK
}

fun resolvePlayerStageBackAction(selectedTab: Int, isStageFullscreen: Boolean): PlayerStageBackAction {
    if (selectedTab == 0) return PlayerStageBackAction.NONE
    return if (isStageFullscreen) PlayerStageBackAction.EXIT_FULLSCREEN else PlayerStageBackAction.RETURN_TO_ARTWORK
}
