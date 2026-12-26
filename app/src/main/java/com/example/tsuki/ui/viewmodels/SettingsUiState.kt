package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import com.example.tsuki.data.backup.BackupPreview
import com.example.tsuki.data.backup.ImportSummary
import com.example.tsuki.data.local.AppThemeMode
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.DarkModeSetting
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.ProgressBarStyle
import com.example.tsuki.data.local.RefreshRateMode
import com.example.tsuki.ui.player.NowPlayingStyle
import com.example.tsuki.ui.player.PlayerBackgroundStyle
import com.example.tsuki.ui.player.PlayerCustomizationConfig

@Immutable
data class SettingsUiState(
    val crossfadeEnabled: Boolean = false,
    val crossfadeDuration: Float = PlayerPreferences.CROSSFADE_DEFAULT_DURATION,
    val crossfadeGapless: Boolean = false,
    val autoMixEnabled: Boolean = false,
    val autoMixThreads: Int = com.example.tsuki.data.local.PlayerPreferences.AUTOMIX_THREADS_BALANCED,
    val autoQueueEnabled: Boolean = true,
    val preferredLyricsProvider: String = PlayerPreferences.LYRICS_PROVIDER_AUTO,
    val availableLyricsProviders: List<String> = emptyList(),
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
    val refreshRateMode: RefreshRateMode = RefreshRateMode.SYSTEM,
    val lyricsTextSize: Int = PlayerPreferences.LYRICS_TEXT_SIZE_DEFAULT,
    val lyricsLineBlur: Boolean = true,
    val lyricsRomanization: Boolean = true,
    val lyricsTranslation: Boolean = false,
    val lyricsTargetLanguage: String = PlayerPreferences.LYRICS_TARGET_LANG_AUTO,
    val lyricsTranslationProvider: String = PlayerPreferences.LYRICS_TRANSLATION_GOOGLE,
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.STANDARD,
    val seekExtraSeconds: Boolean = false,
    val volumeKeyTrackSkip: Boolean = false,
    val lyricsSyncOffsetMs: Int = 0,
    val syncLikedEnabled: Boolean = true,
    val syncPlaylistsEnabled: Boolean = true,
    val syncHistoryEnabled: Boolean = true,
    val accentColor: String = AppearancePreferences.ACCENT_AUTO,
    val privateMode: Boolean = false,
    val musicOnly: Boolean = false,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.MODERN,
    val playerBackgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.MESH,
    val playerCustomization: PlayerCustomizationConfig = PlayerCustomizationConfig(),
    val defaultVideoQuality: String = PlayerPreferences.VIDEO_QUALITY_AUTO,
    val preferredVideoAudioLanguage: String = PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL
)

@Immutable
sealed interface SettingsImportState {
    data object Reading : SettingsImportState
    data class Ready(val uri: android.net.Uri, val preview: BackupPreview) : SettingsImportState
    data object Importing : SettingsImportState
}

@Immutable
sealed interface SettingsBackupEvent {
    data object ExportSuccess : SettingsBackupEvent
    data object ExportFailure : SettingsBackupEvent
    data class ImportSuccess(val summary: ImportSummary) : SettingsBackupEvent
    data object ImportFailure : SettingsBackupEvent
}

object SettingsSearchMatcher {
    fun matches(query: String, title: String, subtitle: String? = null): Boolean {
        val q = query.trim().withoutAccents()
        if (q.isEmpty()) return false
        return title.withoutAccents().contains(q, ignoreCase = true) ||
            (subtitle != null && subtitle.withoutAccents().contains(q, ignoreCase = true))
    }

    private fun String.withoutAccents(): String =
        java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD).replace(combiningMarks, "")

    private val combiningMarks = Regex("\\p{Mn}+")

    fun formatCacheLimitMb(sizeMb: Int): String? = when {
        sizeMb <= 0 -> null
        sizeMb >= 1024 && sizeMb % 1024 == 0 -> "${sizeMb / 1024} GB"
        else -> "$sizeMb MB"
    }

    fun formatUsedCacheMb(usedMb: Long): String = when {
        usedMb >= 1024 -> String.format(java.util.Locale.US, "%.1f GB", usedMb / 1024f)
        else -> "$usedMb MB"
    }
}
