package com.example.tsuki.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.data.local.AppThemeMode
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.DarkModeSetting
import com.example.tsuki.data.local.HomeLayoutMode
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.ProgressBarStyle
import com.example.tsuki.data.local.RefreshRateMode
import com.example.tsuki.lyrics.LyricsHelper
import com.example.tsuki.playback.PlayerCacheProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.example.tsuki.ui.player.ImmersiveHeroHeight
import com.example.tsuki.ui.player.MiniPlayerStyle
import com.example.tsuki.ui.player.NowPlayingStyle
import com.example.tsuki.ui.player.PlayerArtworkStyle
import com.example.tsuki.ui.player.PlayerBackdropIntensity
import com.example.tsuki.ui.player.PlayerBackgroundStyle
import com.example.tsuki.ui.player.PlayerBottomLayout
import com.example.tsuki.ui.player.PlayerControlsStyle
import com.example.tsuki.ui.player.PlayerCustomizationConfig
import com.example.tsuki.ui.player.PlayerCustomizationPreset
import com.example.tsuki.ui.player.PlayerTitleAlignment
import com.example.tsuki.ui.player.applyPlayerCustomizationPreset
import com.example.tsuki.ui.player.playerCustomizationFlow
import com.example.tsuki.ui.player.presetSpec
import com.example.tsuki.ui.player.resetPlayerCustomization
import com.example.tsuki.ui.player.setImmersiveHeroHeight
import com.example.tsuki.ui.player.MiniPlayerMinimizedMode
import com.example.tsuki.ui.player.setMiniPlayerAutoMinimizeOnScroll
import com.example.tsuki.ui.player.setMiniPlayerMinimizedMode
import com.example.tsuki.ui.player.setMiniPlayerStyle
import com.example.tsuki.ui.player.setNowPlayingStyle
import com.example.tsuki.ui.player.setPlayerAnimatedArtworkEnabled
import com.example.tsuki.ui.player.setPlayerArtworkTransitionEnabled
import com.example.tsuki.ui.player.setPlayerMiniArtworkTransitionEnabled
import com.example.tsuki.ui.player.setPlayerArtworkCornerDp
import com.example.tsuki.ui.player.setPlayerArtworkStyle
import com.example.tsuki.ui.player.setPlayerBackdropIntensity
import com.example.tsuki.ui.player.setPlayerBackgroundMotionEnabled
import com.example.tsuki.ui.player.setPlayerBackgroundStyle
import com.example.tsuki.ui.player.setPlayerBottomLayout
import com.example.tsuki.ui.player.setPlayerControlsStyle
import com.example.tsuki.ui.player.setPlayerShowUtilityRow
import com.example.tsuki.ui.player.setPlayerShowVolumeSlider
import com.example.tsuki.ui.player.setPlayerTitleAlignment

data class SettingsUiState(
    val crossfadeEnabled: Boolean = false,
    val crossfadeDuration: Float = PlayerPreferences.CROSSFADE_DEFAULT_DURATION,
    val crossfadeGapless: Boolean = false,
    val autoQueueEnabled: Boolean = true,
    val preferredLyricsProvider: String = PlayerPreferences.LYRICS_PROVIDER_AUTO,
    val availableLyricsProviders: List<String> = emptyList(),
    val homeLayoutMode: HomeLayoutMode = HomeLayoutMode.IMMERSIVE,
    val appLocaleTag: String = "",
    val contentLanguageTag: String = "es",
    val contentCountry: String = "ES",
    val cacheSizeMb: Int = PlayerPreferences.CACHE_SIZE_DEFAULT_MB,
    val audioQuality: String = PlayerPreferences.AUDIO_QUALITY_AUTO,
    val dataSaver: Boolean = false,
    val appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val darkModeSetting: DarkModeSetting = DarkModeSetting.SYSTEM,
    val pureBlack: Boolean = false,
    val thumbCornerDp: Float = AppearancePreferences.THUMB_CORNER_DEFAULT,
    val refreshRateMode: RefreshRateMode = RefreshRateMode.MAX,
    val lyricsTextSize: Int = PlayerPreferences.LYRICS_TEXT_SIZE_DEFAULT,
    val lyricsLineBlur: Boolean = true,
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.STANDARD,
    val seekExtraSeconds: Boolean = false,
    val lyricsSyncOffsetMs: Int = 0,
    val syncLikedEnabled: Boolean = true,
    val syncPlaylistsEnabled: Boolean = true,
    val syncHistoryEnabled: Boolean = true,
    val recoSource: String = PlayerPreferences.RECO_SOURCE_MIXED,
    val skipSilenceEnabled: Boolean = false,
    val accentColor: String = AppearancePreferences.ACCENT_AUTO,
    val privateMode: Boolean = false,
    val musicOnly: Boolean = false,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.MODERN,
    val playerBackgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.MESH,
    val playerCustomization: PlayerCustomizationConfig = PlayerCustomizationConfig(),
    val defaultVideoQuality: String = PlayerPreferences.VIDEO_QUALITY_AUTO,
    val preferredVideoAudioLanguage: String = PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL
)

private data class PlayerSettingsData(
    val crossfadeEnabled: Boolean,
    val crossfadeDuration: Float,
    val crossfadeGapless: Boolean,
    val autoQueueEnabled: Boolean,
    val preferredLyricsProvider: String,
    val skipSilenceEnabled: Boolean,
    val privateMode: Boolean
)

private data class AudioDataSettingsData(
    val cacheSizeMb: Int,
    val audioQuality: String,
    val dataSaver: Boolean
)

private data class HomeSettingsData(
    val homeLayoutMode: HomeLayoutMode,
    val appLocaleTag: String,
    val contentLanguageTag: String,
    val contentCountry: String,
    val contentMode: String
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val playerPrefs = PlayerPreferences(application)
    private val homePrefs = HomePreferences(application)
    private val appearancePrefs = AppearancePreferences(application)
    private val lyricsHelper = LyricsHelper.getInstance(application)
    private val scanner = com.example.tsuki.data.local.LocalAudioScanner(application)
    private val cacheUsedBytes = MutableStateFlow(0L)

    val audioCacheUsedBytes: StateFlow<Long> = cacheUsedBytes

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            cacheUsedBytes.value = PlayerCacheProvider.usedBytes(application)
        }
    }

    val excludedFolders: StateFlow<Set<String>> = homePrefs.excludedFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _audioFolders = MutableStateFlow<List<com.example.tsuki.data.local.LocalAudioScanner.AudioFolder>>(emptyList())
    val audioFolders: StateFlow<List<com.example.tsuki.data.local.LocalAudioScanner.AudioFolder>> = _audioFolders

    fun loadAudioFolders() {
        viewModelScope.launch {
            _audioFolders.value = scanner.listAudioFolders()
        }
    }

    fun setFolderExcluded(folder: String, excluded: Boolean) {
        viewModelScope.launch {
            homePrefs.setFolderExcluded(folder, excluded)
        }
    }

    private val playerSettings = combine(
        combine(
            playerPrefs.crossfadeEnabled,
            playerPrefs.crossfadeDurationSeconds,
            playerPrefs.crossfadeGapless
        ) { enabled, dur, gapless -> Triple(enabled, dur, gapless) },
        combine(
            playerPrefs.autoQueueEnabled,
            playerPrefs.preferredLyricsProvider,
            playerPrefs.skipSilenceEnabled
        ) { autoQueue, lyrics, skipSilence -> Triple(autoQueue, lyrics, skipSilence) },
        playerPrefs.privateMode
    ) { (crossfadeEnabled, crossfadeDuration, crossfadeGapless), (autoQueueEnabled, preferredLyricsProvider, skipSilenceEnabled), privateMode ->
        PlayerSettingsData(
            crossfadeEnabled = crossfadeEnabled,
            crossfadeDuration = crossfadeDuration,
            crossfadeGapless = crossfadeGapless,
            autoQueueEnabled = autoQueueEnabled,
            preferredLyricsProvider = preferredLyricsProvider,
            skipSilenceEnabled = skipSilenceEnabled,
            privateMode = privateMode
        )
    }

    private val homeSettings = combine(
        homePrefs.homeLayoutMode,
        homePrefs.appLocaleTag,
        homePrefs.contentLanguageTag,
        homePrefs.contentCountry,
        homePrefs.contentMode
    ) { homeLayoutMode, appLocaleTag, contentLanguageTag, contentCountry, contentMode ->
        HomeSettingsData(
            homeLayoutMode = homeLayoutMode,
            appLocaleTag = appLocaleTag,
            contentLanguageTag = contentLanguageTag,
            contentCountry = contentCountry,
            contentMode = contentMode
        )
    }

    private val audioDataSettings = combine(
        playerPrefs.cacheSizeMb,
        playerPrefs.audioQuality,
        playerPrefs.dataSaver
    ) { cacheSizeMb, audioQuality, dataSaver ->
        AudioDataSettingsData(
            cacheSizeMb = cacheSizeMb,
            audioQuality = audioQuality,
            dataSaver = dataSaver
        )
    }

    private data class AppearanceSettingsData(
        val themeMode: AppThemeMode,
        val darkMode: DarkModeSetting,
        val pureBlack: Boolean,
        val thumbCornerDp: Float,
        val accentColor: String,
        val refreshRateMode: RefreshRateMode
    )

    private data class LyricsDisplayData(
        val textSize: Int,
        val lineBlur: Boolean,
        val progressBarStyle: ProgressBarStyle,
        val seekExtra: Boolean,
        val syncOffset: Int
    )

    private data class SyncSettingsData(
        val liked: Boolean,
        val playlists: Boolean,
        val history: Boolean,
        val recoSource: String
    )

    private val appearanceSettings = combine(
        appearancePrefs.appThemeMode,
        appearancePrefs.darkMode,
        appearancePrefs.pureBlack,
        appearancePrefs.thumbCornerDp,
        appearancePrefs.refreshRateMode
    ) { themeMode, darkMode, pureBlack, thumbCornerDp, refreshRateMode ->
        listOf(themeMode, darkMode, pureBlack, thumbCornerDp, refreshRateMode)
    }.combine(appearancePrefs.accentColor) { values, accent ->
        AppearanceSettingsData(
            themeMode = values[0] as AppThemeMode,
            darkMode = values[1] as DarkModeSetting,
            pureBlack = values[2] as Boolean,
            thumbCornerDp = values[3] as Float,
            refreshRateMode = values[4] as RefreshRateMode,
            accentColor = accent
        )
    }

    private val lyricsDisplay = combine(
        playerPrefs.lyricsTextSize,
        playerPrefs.lyricsLineBlur,
        playerPrefs.progressBarStyle,
        playerPrefs.seekExtraSeconds,
        playerPrefs.lyricsSyncOffsetMs
    ) { textSize, lineBlur, barStyle, seekExtra, syncOffset ->
        LyricsDisplayData(textSize, lineBlur, barStyle, seekExtra, syncOffset)
    }

    private val syncSettings = combine(
        playerPrefs.syncLikedEnabled,
        playerPrefs.syncPlaylistsEnabled,
        playerPrefs.syncHistoryEnabled,
        playerPrefs.recoSource
    ) { liked, playlists, history, recoSource -> SyncSettingsData(liked, playlists, history, recoSource) }

    private val baseState = combine(
        playerSettings,
        homeSettings,
        audioDataSettings,
        appearanceSettings,
        lyricsDisplay
    ) { p, h, a, ap, l ->
        SettingsUiState(
            crossfadeEnabled = p.crossfadeEnabled,
            crossfadeDuration = p.crossfadeDuration,
            crossfadeGapless = p.crossfadeGapless,
            autoQueueEnabled = p.autoQueueEnabled,
            preferredLyricsProvider = p.preferredLyricsProvider,
            availableLyricsProviders = listOf(PlayerPreferences.LYRICS_PROVIDER_AUTO) + lyricsHelper.availableProviderNames,
            homeLayoutMode = h.homeLayoutMode,
            appLocaleTag = h.appLocaleTag,
            contentLanguageTag = h.contentLanguageTag,
            contentCountry = h.contentCountry,
            cacheSizeMb = a.cacheSizeMb,
            audioQuality = a.audioQuality,
            dataSaver = a.dataSaver,
            appThemeMode = ap.themeMode,
            darkModeSetting = ap.darkMode,
            pureBlack = ap.pureBlack,
            thumbCornerDp = ap.thumbCornerDp,
            refreshRateMode = ap.refreshRateMode,
            lyricsTextSize = l.textSize,
            lyricsLineBlur = l.lineBlur,
            progressBarStyle = l.progressBarStyle,
            seekExtraSeconds = l.seekExtra,
            lyricsSyncOffsetMs = l.syncOffset,
            skipSilenceEnabled = p.skipSilenceEnabled,
            accentColor = ap.accentColor,
            privateMode = p.privateMode,
            musicOnly = h.contentMode == HomePreferences.CONTENT_MODE_MUSIC_ONLY
        )
    }

    private val videoPlaybackPrefs = combine(
        playerPrefs.defaultVideoQuality,
        playerPrefs.preferredVideoAudioLanguage
    ) { quality, audioLang -> quality to audioLang }

    val uiState: StateFlow<SettingsUiState> = combine(
        baseState,
        syncSettings,
        getApplication<Application>().playerCustomizationFlow,
        videoPlaybackPrefs
    ) { base, s, custom, (videoQuality, videoAudioLang) ->
        base.copy(
            syncLikedEnabled = s.liked,
            syncPlaylistsEnabled = s.playlists,
            syncHistoryEnabled = s.history,
            recoSource = s.recoSource,
            nowPlayingStyle = custom.nowPlayingStyle,
            playerBackgroundStyle = custom.backgroundStyle,
            playerCustomization = custom,
            defaultVideoQuality = videoQuality,
            preferredVideoAudioLanguage = videoAudioLang
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(
            availableLyricsProviders = listOf(PlayerPreferences.LYRICS_PROVIDER_AUTO) + lyricsHelper.availableProviderNames
        )
    )

    fun setNowPlayingStyle(styleStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setNowPlayingStyle(NowPlayingStyle.fromString(styleStr))
        }
    }

    fun setPlayerBackgroundStyle(styleStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerBackgroundStyle(PlayerBackgroundStyle.fromString(styleStr))
        }
    }

    fun setPlayerArtworkStyle(styleStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerArtworkStyle(PlayerArtworkStyle.fromString(styleStr))
        }
    }

    fun setPlayerArtworkCornerDp(cornerDp: Float) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerArtworkCornerDp(cornerDp)
        }
    }

    fun setPlayerAnimatedArtworkEnabled(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerAnimatedArtworkEnabled(enabled)
        }
    }

    fun setPlayerArtworkTransitionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerArtworkTransitionEnabled(enabled)
        }
    }

    fun setPlayerMiniArtworkTransitionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerMiniArtworkTransitionEnabled(enabled)
        }
    }

    fun setPlayerShowVolumeSlider(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerShowVolumeSlider(enabled)
        }
    }

    fun resetPlayerCustomization() {
        viewModelScope.launch {
            getApplication<Application>().resetPlayerCustomization()
            playerPrefs.setProgressBarStyle(ProgressBarStyle.STANDARD)
        }
    }

    fun setPlayerControlsStyle(styleStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerControlsStyle(PlayerControlsStyle.fromString(styleStr))
        }
    }

    fun setPlayerTitleAlignment(alignStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerTitleAlignment(PlayerTitleAlignment.fromString(alignStr))
        }
    }

    fun setPlayerBackdropIntensity(intensityStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerBackdropIntensity(PlayerBackdropIntensity.fromString(intensityStr))
        }
    }

    fun setPlayerBackgroundMotionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerBackgroundMotionEnabled(enabled)
        }
    }

    fun setPlayerShowUtilityRow(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerShowUtilityRow(enabled)
        }
    }

    fun setImmersiveHeroHeight(heightStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setImmersiveHeroHeight(ImmersiveHeroHeight.fromString(heightStr))
        }
    }

    fun setMiniPlayerStyle(styleStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setMiniPlayerStyle(MiniPlayerStyle.fromString(styleStr))
        }
    }

    fun setMiniPlayerMinimizedMode(modeStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setMiniPlayerMinimizedMode(MiniPlayerMinimizedMode.fromString(modeStr))
        }
    }

    fun setMiniPlayerAutoMinimizeOnScroll(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setMiniPlayerAutoMinimizeOnScroll(enabled)
        }
    }

    fun setPlayerBottomLayout(layoutStr: String) {
        viewModelScope.launch {
            getApplication<Application>().setPlayerBottomLayout(PlayerBottomLayout.fromString(layoutStr))
        }
    }

    fun applyPlayerCustomizationPreset(preset: PlayerCustomizationPreset) {
        viewModelScope.launch {
            getApplication<Application>().applyPlayerCustomizationPreset(preset)
            playerPrefs.setProgressBarStyle(presetSpec(preset).second)
        }
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setSkipSilenceEnabled(enabled)
        }
    }

    fun setAccentColor(value: String) {
        viewModelScope.launch {
            appearancePrefs.setAccentColor(value)
        }
    }

    fun setPrivateMode(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setPrivateMode(enabled)
            com.example.tsuki.data.local.WatchHistoryManager.getInstance(getApplication()).setPrivateMode(enabled)
        }
    }

    fun setMusicOnly(enabled: Boolean) {
        viewModelScope.launch {
            homePrefs.setContentMode(
                if (enabled) HomePreferences.CONTENT_MODE_MUSIC_ONLY else HomePreferences.CONTENT_MODE_ALL
            )
        }
    }

    fun clearWatchHistory(onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val manager = com.example.tsuki.data.local.WatchHistoryManager.getInstance(getApplication())
            val count = manager.getAllHistory().size
            manager.clearHistory()
            onDone(count)
        }
    }

    fun setAutoQueueEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setAutoQueueEnabled(enabled)
        }
    }

    fun setCrossfadeDuration(seconds: Float) {
        val rounded = kotlin.math.round(seconds * 2f) / 2f
        viewModelScope.launch {
            playerPrefs.setCrossfadeDuration(rounded)
        }
    }

    fun setCrossfadeGapless(gapless: Boolean) {
        viewModelScope.launch {
            playerPrefs.setCrossfadeGapless(gapless)
        }
    }

    fun setPreferredLyricsProvider(provider: String) {
        viewModelScope.launch {
            playerPrefs.setPreferredLyricsProvider(provider)
        }
    }

    fun setCacheSizeMb(sizeMb: Int) {
        PlayerCacheProvider.persistSizeMb(getApplication(), sizeMb)
        viewModelScope.launch {
            playerPrefs.setCacheSizeMb(sizeMb)
        }
    }

    fun setAudioQuality(quality: String) {
        viewModelScope.launch {
            playerPrefs.setAudioQuality(quality)
        }
    }

    fun setDefaultVideoQuality(quality: String) {
        viewModelScope.launch {
            playerPrefs.setDefaultVideoQuality(quality)
        }
    }

    fun setPreferredVideoAudioLanguage(lang: String) {
        viewModelScope.launch {
            playerPrefs.setPreferredVideoAudioLanguage(lang)
        }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setDataSaver(enabled)
            com.example.tsuki.network.AudioQualityPolicy.setDataSaverActive(enabled)
            if (enabled) {
                com.example.tsuki.data.subscriptions.SubNotifyScheduler.setEnabled(getApplication(), false)
            } else if (runCatching { homePrefs.subNotifyEnabled.first() }.getOrDefault(false)) {
                com.example.tsuki.data.subscriptions.SubNotifyScheduler.setEnabled(getApplication(), true)
            }
        }
    }

    fun clearAudioCache() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            PlayerCacheProvider.clear(getApplication())
            cacheUsedBytes.value = PlayerCacheProvider.usedBytes(getApplication())
        }
    }

    fun setHomeLayoutMode(mode: HomeLayoutMode) {
        viewModelScope.launch {
            homePrefs.setHomeLayoutMode(mode)
        }
    }

    fun setAppLocale(tag: String) {
        viewModelScope.launch {
            homePrefs.setAppLocale(tag)
            val resolved = com.example.tsuki.util.AppLocale.resolveTag(tag)
            val contentLang = if (resolved == com.example.tsuki.util.AppLocale.ENGLISH) "en" else "es"
            val contentCountry = if (resolved == com.example.tsuki.util.AppLocale.ENGLISH) "US" else "ES"
            com.example.tsuki.network.TSukiContentLocale.languageTag = contentLang
            com.example.tsuki.network.TSukiContentLocale.countryCode = contentCountry
            try {
                java.io.File(getApplication<Application>().cacheDir, "tsuki_home_feed_cache.json").delete()
            } catch (_: Exception) {}
        }
    }

    fun setContentLanguage(tag: String) {
        viewModelScope.launch {
            homePrefs.setContentLanguage(tag)
        }
    }

    fun setContentCountry(country: String) {
        viewModelScope.launch {
            homePrefs.setContentCountry(country)
        }
    }

    fun setAppThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            appearancePrefs.setAppThemeMode(mode)
        }
    }

    fun setDarkMode(mode: String) {
        viewModelScope.launch {
            appearancePrefs.setDarkMode(
                when (mode) {
                    "LIGHT" -> DarkModeSetting.LIGHT
                    "DARK" -> DarkModeSetting.DARK
                    else -> DarkModeSetting.SYSTEM
                }
            )
        }
    }

    fun setPureBlack(enabled: Boolean) {
        viewModelScope.launch {
            appearancePrefs.setPureBlack(enabled)
        }
    }

    fun setThumbCornerDp(dp: Float) {
        viewModelScope.launch {
            appearancePrefs.setThumbCornerDp(dp)
        }
    }

    fun setRefreshRateMode(mode: RefreshRateMode) {
        viewModelScope.launch {
            appearancePrefs.setRefreshRateMode(mode)
        }
    }

    fun setLyricsTextSize(size: Int) {
        viewModelScope.launch {
            playerPrefs.setLyricsTextSize(size)
        }
    }

    fun setLyricsLineBlur(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setLyricsLineBlur(enabled)
        }
    }

    fun setLyricsSyncOffsetMs(offset: Int) {
        viewModelScope.launch {
            playerPrefs.setLyricsSyncOffsetMs(offset)
        }
    }

    fun setSeekExtraSeconds(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setSeekExtraSeconds(enabled)
        }
    }

    fun setProgressBarStyle(style: String) {
        viewModelScope.launch {
            playerPrefs.setProgressBarStyle(
                when (style) {
                    "WAVY" -> ProgressBarStyle.WAVY
                    "THICK" -> ProgressBarStyle.THICK
                    "MINIMAL" -> ProgressBarStyle.MINIMAL
                    else -> ProgressBarStyle.STANDARD
                }
            )
        }
    }

    fun setRecoSource(value: String) {
        viewModelScope.launch {
            playerPrefs.setRecoSource(value)
            try { com.example.tsuki.ui.screens.MusicHomeMemory.invalidate() } catch (_: Exception) {}
            try { com.example.tsuki.ui.screens.MusicRefreshBus.trigger() } catch (_: Exception) {}
        }
    }

    fun setSyncLikedEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setSyncLikedEnabled(enabled)
            try { com.example.tsuki.ui.screens.MusicHomeMemory.invalidate() } catch (_: Exception) {}
            try { com.example.tsuki.ui.screens.MusicRefreshBus.trigger() } catch (_: Exception) {}
        }
    }

    fun setSyncPlaylistsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setSyncPlaylistsEnabled(enabled)
            try { com.example.tsuki.ui.screens.MusicHomeMemory.invalidate() } catch (_: Exception) {}
            try { com.example.tsuki.ui.screens.MusicRefreshBus.trigger() } catch (_: Exception) {}
        }
    }

    fun setSyncHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setSyncHistoryEnabled(enabled)
            try { com.example.tsuki.ui.screens.MusicHomeMemory.invalidate() } catch (_: Exception) {}
            try { com.example.tsuki.ui.screens.MusicRefreshBus.trigger() } catch (_: Exception) {}
        }
    }
}
