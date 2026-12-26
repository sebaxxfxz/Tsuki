package com.example.tsuki.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.data.local.AppThemeMode
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.AutomationPreferences
import com.example.tsuki.data.local.AutomationSettings
import com.example.tsuki.data.local.AiContentFilter
import com.example.tsuki.data.local.AiFilterConfig
import com.example.tsuki.data.local.DarkModeSetting
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.ProgressBarStyle
import com.example.tsuki.data.local.RefreshRateMode
import com.example.tsuki.lyrics.LyricsHelper
import com.example.tsuki.playback.PlayerCacheProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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

private data class PlayerSettingsData(
    val crossfadeEnabled: Boolean,
    val crossfadeDuration: Float,
    val crossfadeGapless: Boolean,
    val autoMixEnabled: Boolean,
    val autoMixThreads: Int = PlayerPreferences.AUTOMIX_THREADS_BALANCED,
    val autoQueueEnabled: Boolean,
    val preferredLyricsProvider: String,
    val privateMode: Boolean
)

private data class AudioDataSettingsData(
    val cacheSizeMb: Int,
    val audioQuality: String,
    val dataSaver: Boolean
)

private data class HomeSettingsData(
    val appLocaleTag: String,
    val contentLanguageTag: String,
    val contentCountry: String,
    val contentMode: String
)

class SettingsViewModel(
    application: Application,
    private val playerPrefs: PlayerPreferences,
    private val homePrefs: HomePreferences,
    private val appearancePrefs: AppearancePreferences,
    private val lyricsHelper: LyricsHelper,
    private val scanner: com.example.tsuki.data.local.LocalAudioScanner,
    private val watchHistoryManager: com.example.tsuki.data.local.WatchHistoryManager,
    discordAuthStore: com.example.tsuki.discord.DiscordAuthStore,
    private val automationPrefs: AutomationPreferences
) : AndroidViewModel(application) {

    private val spotifyAuthManager = com.example.tsuki.spotify.SpotifyAuthManager(application)

    val spotifyAuthState: StateFlow<com.example.tsuki.spotify.SpotifyAuthState> =
        spotifyAuthManager.authState.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            com.example.tsuki.spotify.SpotifyAuthState()
        )

    val discordSettings: StateFlow<com.example.tsuki.discord.DiscordSettingsState> =
        discordAuthStore.settingsFlow.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            com.example.tsuki.discord.DiscordSettingsState()
        )

    private val _backupEvents = MutableSharedFlow<SettingsBackupEvent>(extraBufferCapacity = 4)
    val backupEvents: SharedFlow<SettingsBackupEvent> = _backupEvents.asSharedFlow()

    fun exportBackup(
        uri: android.net.Uri,
        format: com.example.tsuki.data.backup.BackupExportFormat,
        options: com.example.tsuki.data.backup.BackupExportOptions
    ) {
        viewModelScope.launch {
            val success = com.example.tsuki.data.backup.BackupManager
                .exportAll(getApplication(), uri, format, options)
                .isSuccess
            _backupEvents.emit(
                if (success) SettingsBackupEvent.ExportSuccess else SettingsBackupEvent.ExportFailure
            )
        }
    }

    val automation: StateFlow<AutomationSettings> =
        automationPrefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutomationSettings())

    val aiFilter: StateFlow<AiFilterConfig> =
        homePrefs.aiFilterConfig.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiFilterConfig())

    private val _backupRunning = MutableStateFlow(false)
    val backupRunning: StateFlow<Boolean> = _backupRunning

    fun setFilterAiMusic(enabled: Boolean) {
        viewModelScope.launch { homePrefs.setFilterAiMusic(enabled) }
    }

    fun hideAiArtist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { homePrefs.hideAiArtist(AiContentFilter.hiddenEntry(name)) }
    }

    fun unhideAiArtist(entry: String) {
        viewModelScope.launch { homePrefs.unhideAiArtist(entry) }
    }

    fun setSmartDownloadsEnabled(enabled: Boolean) = updateSmartDownloads { setSmartEnabled(enabled) }

    fun setSmartDownloadsMaxTracks(count: Int) = updateSmartDownloads { setSmartMaxTracks(count) }

    fun setSmartDownloadsMaxMb(megabytes: Int) = updateSmartDownloads { setSmartMaxMb(megabytes) }

    fun setSmartDownloadsCharging(required: Boolean) = updateSmartDownloads { setSmartRequiresCharging(required) }

    fun setAutoBackupEnabled(enabled: Boolean) = updateAutoBackup { setBackupEnabled(enabled) }

    fun setAutoBackupDays(days: Int) = updateAutoBackup { setBackupIntervalDays(days) }

    private fun updateSmartDownloads(change: suspend AutomationPreferences.() -> Unit) {
        viewModelScope.launch {
            automationPrefs.change()
            com.example.tsuki.playback.SmartDownloadsScheduler.apply(
                getApplication(),
                automationPrefs.settings.first(),
                androidx.work.ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
            )
        }
    }

    private fun updateAutoBackup(change: suspend AutomationPreferences.() -> Unit) {
        viewModelScope.launch {
            automationPrefs.change()
            com.example.tsuki.data.backup.ScheduledBackupScheduler.apply(
                getApplication(),
                automationPrefs.settings.first(),
                androidx.work.ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
            )
        }
    }

    fun setAutoBackupFolder(uri: android.net.Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if (runCatching { resolver.takePersistableUriPermission(uri, flags) }.isFailure) {
                _backupEvents.emit(SettingsBackupEvent.ExportFailure)
                return@launch
            }
            val previous = automationPrefs.settings.first().backupFolderUri
            automationPrefs.setBackupFolder(uri.toString())
            if (previous != null && previous != uri.toString()) {
                runCatching { resolver.releasePersistableUriPermission(android.net.Uri.parse(previous), flags) }
            }
        }
    }

    fun backupNow() {
        if (_backupRunning.value) return
        _backupRunning.value = true
        viewModelScope.launch {
            try {
                val saved = com.example.tsuki.data.backup.ScheduledBackup.run(getApplication())
                _backupEvents.emit(if (saved) SettingsBackupEvent.ExportSuccess else SettingsBackupEvent.ExportFailure)
            } finally {
                _backupRunning.value = false
            }
        }
    }

    private val _importState = MutableStateFlow<SettingsImportState?>(null)
    val importState: StateFlow<SettingsImportState?> = _importState

    fun inspectBackup(uri: android.net.Uri) {
        if (_importState.value != null) return
        _importState.value = SettingsImportState.Reading
        viewModelScope.launch {
            com.example.tsuki.data.backup.BackupManager
                .inspectBackup(getApplication(), uri)
                .fold(
                    onSuccess = { _importState.value = SettingsImportState.Ready(uri, it) },
                    onFailure = {
                        _importState.value = null
                        _backupEvents.emit(SettingsBackupEvent.ImportFailure)
                    }
                )
        }
    }

    fun dismissImport() {
        if (_importState.value is SettingsImportState.Ready) _importState.value = null
    }

    fun importBackup(options: com.example.tsuki.data.backup.BackupExportOptions) {
        val ready = _importState.value as? SettingsImportState.Ready ?: return
        _importState.value = SettingsImportState.Importing
        viewModelScope.launch {
            val result = com.example.tsuki.data.backup.BackupManager
                .importBackup(getApplication(), ready.uri, options)
            _importState.value = null
            result.fold(
                onSuccess = { _backupEvents.emit(SettingsBackupEvent.ImportSuccess(it)) },
                onFailure = { _backupEvents.emit(SettingsBackupEvent.ImportFailure) }
            )
        }
    }

    private val cacheUsedBytes = MutableStateFlow(0L)

    val audioCacheUsedBytes: StateFlow<Long> = cacheUsedBytes

    val autoMixModelsState: StateFlow<com.example.tsuki.playback.automix.AutoMixModelsState> =
        com.example.tsuki.playback.automix.AutoMixModelManager.state

    fun downloadAutoMixModels() {
        com.example.tsuki.playback.automix.AutoMixModelManager.downloadModels(getApplication())
    }

    fun deleteAutoMixModels() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.example.tsuki.playback.automix.AutoMixModelManager.deleteModels(getApplication())
        }
    }

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.example.tsuki.playback.automix.AutoMixModelManager.refresh(application)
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
            playerPrefs.preferredLyricsProvider
        ) { autoQueue, lyrics -> Pair(autoQueue, lyrics) },
        combine(playerPrefs.privateMode, playerPrefs.autoMixEnabled, playerPrefs.autoMixThreads) { private, autoMix, threads -> Triple(private, autoMix, threads) }
    ) { (crossfadeEnabled, crossfadeDuration, crossfadeGapless), (autoQueueEnabled, preferredLyricsProvider), (privateMode, autoMixEnabled, autoMixThreads) ->
        PlayerSettingsData(
            crossfadeEnabled = crossfadeEnabled,
            crossfadeDuration = crossfadeDuration,
            crossfadeGapless = crossfadeGapless,
            autoMixEnabled = autoMixEnabled,
            autoMixThreads = autoMixThreads,
            autoQueueEnabled = autoQueueEnabled,
            preferredLyricsProvider = preferredLyricsProvider,
            privateMode = privateMode
        )
    }

    private val homeSettings = combine(
        homePrefs.appLocaleTag,
        homePrefs.contentLanguageTag,
        homePrefs.contentCountry,
        homePrefs.contentMode
    ) { appLocaleTag, contentLanguageTag, contentCountry, contentMode ->
        HomeSettingsData(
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
        val syncOffset: Int,
        val language: LyricsLanguageData = LyricsLanguageData()
    )

    private data class LyricsLanguageData(
        val romanization: Boolean = true,
        val translation: Boolean = false,
        val targetLanguage: String = PlayerPreferences.LYRICS_TARGET_LANG_AUTO,
        val provider: String = PlayerPreferences.LYRICS_TRANSLATION_GOOGLE
    )

    private data class SyncSettingsData(
        val liked: Boolean,
        val playlists: Boolean,
        val history: Boolean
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

    private val lyricsLanguage = combine(
        playerPrefs.lyricsRomanizationEnabled,
        playerPrefs.lyricsTranslationEnabled,
        playerPrefs.lyricsTargetLanguage,
        playerPrefs.lyricsTranslationProvider
    ) { romanization, translation, target, provider ->
        LyricsLanguageData(romanization, translation, target, provider)
    }

    private val lyricsDisplay = combine(
        playerPrefs.lyricsTextSize,
        playerPrefs.lyricsLineBlur,
        playerPrefs.progressBarStyle,
        playerPrefs.seekExtraSeconds,
        playerPrefs.lyricsSyncOffsetMs
    ) { textSize, lineBlur, barStyle, seekExtra, syncOffset ->
        LyricsDisplayData(textSize, lineBlur, barStyle, seekExtra, syncOffset)
    }.combine(lyricsLanguage) { display, language -> display.copy(language = language) }

    private val syncSettings = combine(
        playerPrefs.syncLikedEnabled,
        playerPrefs.syncPlaylistsEnabled,
        playerPrefs.syncHistoryEnabled
    ) { liked, playlists, history -> SyncSettingsData(liked, playlists, history) }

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
            autoMixEnabled = p.autoMixEnabled,
            autoMixThreads = p.autoMixThreads,
            autoQueueEnabled = p.autoQueueEnabled,
            preferredLyricsProvider = p.preferredLyricsProvider,
            availableLyricsProviders = listOf(PlayerPreferences.LYRICS_PROVIDER_AUTO) + lyricsHelper.availableProviderNames,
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
            lyricsRomanization = l.language.romanization,
            lyricsTranslation = l.language.translation,
            lyricsTargetLanguage = l.language.targetLanguage,
            lyricsTranslationProvider = l.language.provider,
            progressBarStyle = l.progressBarStyle,
            seekExtraSeconds = l.seekExtra,
            lyricsSyncOffsetMs = l.syncOffset,
            accentColor = ap.accentColor,
            privateMode = p.privateMode,
            musicOnly = h.contentMode == HomePreferences.CONTENT_MODE_MUSIC_ONLY
        )
    }

    private val videoPlaybackPrefs = combine(
        playerPrefs.defaultVideoQuality,
        playerPrefs.preferredVideoAudioLanguage,
        playerPrefs.volumeKeyTrackSkip
    ) { quality, audioLang, volumeKeySkip -> Triple(quality, audioLang, volumeKeySkip) }

    val uiState: StateFlow<SettingsUiState> = combine(
        baseState,
        syncSettings,
        getApplication<Application>().playerCustomizationFlow,
        videoPlaybackPrefs
    ) { base, s, custom, (videoQuality, videoAudioLang, volumeKeySkip) ->
        base.copy(
            syncLikedEnabled = s.liked,
            syncPlaylistsEnabled = s.playlists,
            syncHistoryEnabled = s.history,
            nowPlayingStyle = custom.nowPlayingStyle,
            playerBackgroundStyle = custom.backgroundStyle,
            playerCustomization = custom,
            defaultVideoQuality = videoQuality,
            preferredVideoAudioLanguage = videoAudioLang,
            volumeKeyTrackSkip = volumeKeySkip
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

    fun setAccentColor(value: String) {
        viewModelScope.launch {
            appearancePrefs.setAccentColor(value)
        }
    }

    fun setPrivateMode(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setPrivateMode(enabled)
            watchHistoryManager.setPrivateMode(enabled)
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
            val count = watchHistoryManager.getAllHistory().size
            watchHistoryManager.clearHistory()
            onDone(count)
        }
    }

    fun setAutoQueueEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setAutoQueueEnabled(enabled)
        }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setCrossfadeEnabled(enabled)
        }
    }

    fun setCrossfadeDuration(seconds: Float) {
        val rounded = kotlin.math.round(seconds * 2f) / 2f
        viewModelScope.launch {
            playerPrefs.setCrossfadeDuration(rounded)
        }
    }

    fun setAutoMixThreads(threads: Int) {
        viewModelScope.launch { playerPrefs.setAutoMixThreads(threads) }
    }

    fun setAutoMixEnabled(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setAutoMixEnabled(enabled)
            if (enabled && !playerPrefs.crossfadeEnabled.first()) {
                playerPrefs.setCrossfadeDuration(6f)
                playerPrefs.setCrossfadeEnabled(true)
            }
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

    fun setAppLocale(tag: String) {
        viewModelScope.launch {
            homePrefs.setAppLocale(tag)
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

    fun setLyricsRomanization(enabled: Boolean) {
        viewModelScope.launch { playerPrefs.setLyricsRomanizationEnabled(enabled) }
    }

    fun setLyricsTranslation(enabled: Boolean) {
        viewModelScope.launch { playerPrefs.setLyricsTranslationEnabled(enabled) }
    }

    fun setLyricsTargetLanguage(tag: String) {
        viewModelScope.launch { playerPrefs.setLyricsTargetLanguage(tag) }
    }

    fun setLyricsTranslationProvider(provider: String) {
        viewModelScope.launch { playerPrefs.setLyricsTranslationProvider(provider) }
    }

    fun setLyricsSyncOffsetMs(offset: Int) {
        viewModelScope.launch {
            playerPrefs.setLyricsSyncOffsetMs(offset)
        }
    }

    fun setVolumeKeyTrackSkip(enabled: Boolean) {
        viewModelScope.launch {
            playerPrefs.setVolumeKeyTrackSkip(enabled)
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
