package com.example.tsuki.data.local

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.DeviceEqProfile
import com.example.tsuki.playback.audio.SpatialDspConfig
import com.example.tsuki.playback.audio.decodeDeviceEqProfiles
import com.example.tsuki.playback.audio.encodeDeviceEqProfiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

enum class ProgressBarStyle {
    STANDARD,
    WAVY,
    THICK,
    MINIMAL
}

internal val Context.playerDataStore by preferencesDataStore(
    name = "player_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() })
)

class PlayerPreferences(private val context: Context) {

    companion object {
        private val KEY_PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        private val KEY_CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
        private val KEY_CROSSFADE_DURATION = floatPreferencesKey("crossfade_duration")
        private val KEY_CROSSFADE_GAPLESS = booleanPreferencesKey("crossfade_gapless")
        private val KEY_AUTOMIX_ENABLED = booleanPreferencesKey("automix_enabled")
        private val KEY_AUTOMIX_THREADS = intPreferencesKey("automix_threads")
        const val AUTOMIX_THREADS_EFFICIENT = 1
        const val AUTOMIX_THREADS_BALANCED = 2
        const val AUTOMIX_THREADS_PERFORMANCE = 4
        private val KEY_PREFERRED_LYRICS_PROVIDER = stringPreferencesKey("preferred_lyrics_provider")
        private val KEY_AUTO_QUEUE_ENABLED = booleanPreferencesKey("auto_queue_enabled")
        private val KEY_BATTERY_EXEMPTION_ASKED = booleanPreferencesKey("battery_exemption_asked")
        private val KEY_SKIP_SILENCE_ENABLED = booleanPreferencesKey("skip_silence_enabled")
        private val KEY_PLAYBACK_PITCH = intPreferencesKey("playback_pitch_semitones")
        private val KEY_LOUDNESS_NORMALIZER_LEVEL = intPreferencesKey("loudness_normalizer_level")
        private val KEY_CACHE_SIZE_MB = intPreferencesKey("cache_size_mb")
        private val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        private val KEY_DATA_SAVER = booleanPreferencesKey("data_saver")
        private val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        private val KEY_EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        private val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        private val KEY_EQ_BASS_BOOST = intPreferencesKey("eq_bass_boost")
        private val KEY_EQ_VIRTUALIZER = intPreferencesKey("eq_virtualizer")
        private val KEY_EQ_OUTPUT_GAIN = intPreferencesKey("eq_output_gain")
        private val KEY_DSP_CROSSFEED_LEVEL = floatPreferencesKey("dsp_crossfeed_level")
        private val KEY_DSP_STEREO_WIDTH = floatPreferencesKey("dsp_stereo_width")
        private val KEY_DSP_REVERB_LEVEL = floatPreferencesKey("dsp_reverb_level")
        private val KEY_DSP_EIGHT_D_ENABLED = booleanPreferencesKey("dsp_eight_d_enabled")
        private val KEY_DSP_VOCAL_REDUCE_LEVEL = floatPreferencesKey("dsp_vocal_reduce_level")
        private val KEY_AUTO_EQ_PER_DEVICE = booleanPreferencesKey("auto_eq_per_device_enabled")
        private val KEY_DEVICE_EQ_PROFILES = stringPreferencesKey("device_eq_profiles_json")
        private val KEY_LYRICS_TEXT_SIZE = intPreferencesKey("lyrics_text_size")
        private val KEY_LYRICS_LINE_BLUR = stringPreferencesKey("lyrics_line_blur")
        private val KEY_PROGRESS_BAR_STYLE = stringPreferencesKey("progress_bar_style")
        private val KEY_SEEK_EXTRA = stringPreferencesKey("seek_extra_seconds")
        private val KEY_LYRICS_SYNC_OFFSET = intPreferencesKey("lyrics_sync_offset_ms")
        private val KEY_LYRICS_ROMANIZATION_ENABLED = booleanPreferencesKey("lyrics_romanization_enabled")
        private val KEY_LYRICS_TRANSLATION_ENABLED = booleanPreferencesKey("lyrics_translation_enabled")
        private val KEY_LYRICS_TARGET_LANG = stringPreferencesKey("lyrics_target_lang")
        private val KEY_LYRICS_TRANSLATION_PROVIDER = stringPreferencesKey("lyrics_translation_provider")
        private val KEY_SYNC_LIKED = booleanPreferencesKey("sync_liked_enabled")
        private val KEY_SYNC_PLAYLISTS = booleanPreferencesKey("sync_playlists_enabled")
        private val KEY_SYNC_HISTORY = booleanPreferencesKey("sync_history_enabled")
        private val KEY_PRIVATE_MODE = booleanPreferencesKey("private_mode")
        private val KEY_QUEUE_RESTORE_ENABLED = booleanPreferencesKey("queue_restore_enabled")
        private val KEY_PAUSE_ON_MUTE = booleanPreferencesKey("pauseOnMute")
        private val KEY_VOLUME_KEY_TRACK_SKIP = booleanPreferencesKey("volume_key_track_skip")
        private val KEY_DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        private val KEY_PREFERRED_VIDEO_AUDIO_LANG = stringPreferencesKey("preferred_video_audio_lang")
        private val KEY_BIT_PERFECT_MODE = booleanPreferencesKey("bit_perfect_mode")
        private val KEY_PREFERRED_AUDIO_OUTPUT_TYPE = intPreferencesKey("preferred_audio_output_type")
        private val KEY_PREFERRED_AUDIO_OUTPUT_NAME = stringPreferencesKey("preferred_audio_output_name")
        private val KEY_PREFERRED_AUDIO_OUTPUT_ADDRESS = stringPreferencesKey("preferred_audio_output_address")

        const val LYRICS_SYNC_OFFSET_MIN = -2000
        const val LYRICS_SYNC_OFFSET_MAX = 2000
        const val LYRICS_SYNC_OFFSET_DEFAULT = 0

        const val LYRICS_TEXT_SIZE_MIN = 18
        const val LYRICS_TEXT_SIZE_MAX = 44
        const val LYRICS_TEXT_SIZE_DEFAULT = 30

        const val CROSSFADE_MIN_DURATION = 0.5f
        const val CROSSFADE_MAX_DURATION = 12f
        const val CROSSFADE_DEFAULT_DURATION = 5f

        const val CACHE_SIZE_DEFAULT_MB = 1024

        const val AUDIO_QUALITY_AUTO = "AUTO"
        const val AUDIO_QUALITY_HIGH = "HIGH"
        const val AUDIO_QUALITY_MEDIUM = "MEDIUM"
        const val AUDIO_QUALITY_LOW = "LOW"

        const val LYRICS_PROVIDER_AUTO = "Auto"
        const val LYRICS_TARGET_LANG_AUTO = "auto"
        const val LYRICS_TRANSLATION_GOOGLE = "google"
        const val LYRICS_TRANSLATION_GEMINI = "gemini"
        const val VIDEO_QUALITY_AUTO = "Auto"
        const val VIDEO_AUDIO_LANG_ORIGINAL = "original"
        const val VIDEO_AUDIO_LANG_DEVICE = "device"
    }

    val crossfadeEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_CROSSFADE_ENABLED] ?: false }

    val crossfadeDurationSeconds: Flow<Float> = context.playerDataStore.data.map {
        val raw = it[KEY_CROSSFADE_DURATION] ?: CROSSFADE_DEFAULT_DURATION
        (kotlin.math.round(raw * 2f) / 2f).coerceIn(CROSSFADE_MIN_DURATION, CROSSFADE_MAX_DURATION)
    }

    val crossfadeGapless: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_CROSSFADE_GAPLESS] ?: false }

    val autoMixEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_AUTOMIX_ENABLED] ?: false }

    val autoMixThreads: Flow<Int> = context.playerDataStore.data.map {
        (it[KEY_AUTOMIX_THREADS] ?: AUTOMIX_THREADS_BALANCED).coerceIn(AUTOMIX_THREADS_EFFICIENT, AUTOMIX_THREADS_PERFORMANCE)
    }

    val preferredLyricsProvider: Flow<String> = context.playerDataStore.data.map {
        it[KEY_PREFERRED_LYRICS_PROVIDER] ?: LYRICS_PROVIDER_AUTO
    }

    val autoQueueEnabled: Flow<Boolean> = context.playerDataStore.data.map {
        it[KEY_AUTO_QUEUE_ENABLED] ?: true
    }

    val batteryExemptionAsked: Flow<Boolean> = context.playerDataStore.data.map {
        it[KEY_BATTERY_EXEMPTION_ASKED] ?: false
    }

    val cacheSizeMb: Flow<Int> = context.playerDataStore.data.map {
        it[KEY_CACHE_SIZE_MB] ?: CACHE_SIZE_DEFAULT_MB
    }

    val audioQuality: Flow<String> = context.playerDataStore.data.map {
        it[KEY_AUDIO_QUALITY] ?: AUDIO_QUALITY_AUTO
    }

    val dataSaver: Flow<Boolean> = context.playerDataStore.data.map {
        it[KEY_DATA_SAVER] ?: false
    }

    val defaultVideoQuality: Flow<String> = context.playerDataStore.data.map {
        it[KEY_DEFAULT_VIDEO_QUALITY] ?: VIDEO_QUALITY_AUTO
    }

    val preferredVideoAudioLanguage: Flow<String> = context.playerDataStore.data.map {
        it[KEY_PREFERRED_VIDEO_AUDIO_LANG] ?: VIDEO_AUDIO_LANG_ORIGINAL
    }

    val eqEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_EQ_ENABLED] ?: false }

    val eqBandLevels: Flow<List<Int>> = context.playerDataStore.data.map { prefs ->
        prefs[KEY_EQ_BAND_LEVELS]?.let { json ->
            try {
                org.json.JSONArray(json).let { arr ->
                    (0 until arr.length()).map { arr.optInt(it, 0) }
                }
            } catch (_: Exception) { null }
        } ?: emptyList()
    }

    val eqPreset: Flow<String> = context.playerDataStore.data.map { it[KEY_EQ_PRESET] ?: "custom" }

    val eqBassBoost: Flow<Int> = context.playerDataStore.data.map { it[KEY_EQ_BASS_BOOST] ?: 0 }

    val eqVirtualizer: Flow<Int> = context.playerDataStore.data.map { it[KEY_EQ_VIRTUALIZER] ?: 0 }

    val eqOutputGainMb: Flow<Int> = context.playerDataStore.data.map { it[KEY_EQ_OUTPUT_GAIN] ?: 0 }

    val globalEqProfile: Flow<DeviceEqProfile> = combine(
        combine(eqEnabled, eqPreset, ::Pair),
        eqBandLevels,
        eqBassBoost,
        eqVirtualizer,
        eqOutputGainMb
    ) { (enabled, preset), bands, bass, virt, gain ->
        DeviceEqProfile("", "", "", enabled, preset, bands, bass, virt, gain)
    }

    val spatialDsp: Flow<SpatialDspConfig> = context.playerDataStore.data.map {
        SpatialDspConfig(
            crossfeed = it[KEY_DSP_CROSSFEED_LEVEL] ?: 0f,
            stereoWidth = it[KEY_DSP_STEREO_WIDTH] ?: SpatialDspConfig.NEUTRAL_WIDTH,
            reverb = it[KEY_DSP_REVERB_LEVEL] ?: 0f,
            eightD = it[KEY_DSP_EIGHT_D_ENABLED] ?: false,
            vocalReduce = it[KEY_DSP_VOCAL_REDUCE_LEVEL] ?: 0f
        ).sanitized()
    }.distinctUntilChanged()

    val autoEqPerDeviceEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_AUTO_EQ_PER_DEVICE] ?: true }

    val deviceEqProfiles: Flow<Map<String, DeviceEqProfile>> = context.playerDataStore.data.map {
        decodeDeviceEqProfiles(it[KEY_DEVICE_EQ_PROFILES])
    }

    val lyricsTextSize: Flow<Int> = context.playerDataStore.data.map {
        (it[KEY_LYRICS_TEXT_SIZE] ?: LYRICS_TEXT_SIZE_DEFAULT).coerceIn(LYRICS_TEXT_SIZE_MIN, LYRICS_TEXT_SIZE_MAX)
    }

    val lyricsLineBlur: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_LYRICS_LINE_BLUR] != "false" }

    val progressBarStyle: Flow<ProgressBarStyle> = context.playerDataStore.data.map { prefs ->
        when (prefs[KEY_PROGRESS_BAR_STYLE]) {
            "WAVY" -> ProgressBarStyle.WAVY
            "THICK" -> ProgressBarStyle.THICK
            "MINIMAL" -> ProgressBarStyle.MINIMAL
            else -> ProgressBarStyle.STANDARD
        }
    }

    val lyricsSyncOffsetMs: Flow<Int> = context.playerDataStore.data.map {
        (it[KEY_LYRICS_SYNC_OFFSET] ?: LYRICS_SYNC_OFFSET_DEFAULT).coerceIn(LYRICS_SYNC_OFFSET_MIN, LYRICS_SYNC_OFFSET_MAX)
    }

    val lyricsRomanizationEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_LYRICS_ROMANIZATION_ENABLED] ?: true }

    val lyricsTranslationEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_LYRICS_TRANSLATION_ENABLED] ?: false }

    val lyricsTargetLanguage: Flow<String> = context.playerDataStore.data.map { it[KEY_LYRICS_TARGET_LANG] ?: LYRICS_TARGET_LANG_AUTO }

    val lyricsTranslationProvider: Flow<String> = context.playerDataStore.data.map {
        it[KEY_LYRICS_TRANSLATION_PROVIDER] ?: LYRICS_TRANSLATION_GOOGLE
    }

    val seekExtraSeconds: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_SEEK_EXTRA] == "true" }

    val volumeKeyTrackSkip: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_VOLUME_KEY_TRACK_SKIP] ?: false }

    suspend fun setVolumeKeyTrackSkip(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_VOLUME_KEY_TRACK_SKIP] = enabled }
    }

    val syncLikedEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_SYNC_LIKED] ?: true }
    val syncPlaylistsEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_SYNC_PLAYLISTS] ?: true }
    val syncHistoryEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_SYNC_HISTORY] ?: true }

    val privateMode: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_PRIVATE_MODE] ?: false }
    val precacheLyrics: Flow<Boolean> = kotlinx.coroutines.flow.flowOf(true)

    suspend fun setPrivateMode(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_PRIVATE_MODE] = enabled }
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_CROSSFADE_ENABLED] = enabled }
    }

    suspend fun setCrossfadeDuration(seconds: Float) {
        val rounded = (kotlin.math.round(seconds * 2f) / 2f).coerceIn(CROSSFADE_MIN_DURATION, CROSSFADE_MAX_DURATION)
        context.playerDataStore.edit { it[KEY_CROSSFADE_DURATION] = rounded }
    }

    suspend fun setAutoMixThreads(threads: Int) {
        context.playerDataStore.edit {
            it[KEY_AUTOMIX_THREADS] = threads.coerceIn(AUTOMIX_THREADS_EFFICIENT, AUTOMIX_THREADS_PERFORMANCE)
        }
    }

    suspend fun setAutoMixEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_AUTOMIX_ENABLED] = enabled }
    }

    suspend fun setCrossfadeGapless(gapless: Boolean) {
        context.playerDataStore.edit { it[KEY_CROSSFADE_GAPLESS] = gapless }
    }

    suspend fun setPreferredLyricsProvider(name: String) {
        context.playerDataStore.edit { it[KEY_PREFERRED_LYRICS_PROVIDER] = name }
    }

    val skipSilenceEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_SKIP_SILENCE_ENABLED] ?: false }
    val playbackPitchSemitones: Flow<Int> = context.playerDataStore.data.map { it[KEY_PLAYBACK_PITCH] ?: 0 }
    val loudnessNormalizerLevel: Flow<Int> = context.playerDataStore.data.map { it[KEY_LOUDNESS_NORMALIZER_LEVEL] ?: 0 }
    val playbackSpeed: Flow<Float> = context.playerDataStore.data.map { it[KEY_PLAYBACK_SPEED] ?: 1.0f }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.playerDataStore.edit { it[KEY_PLAYBACK_SPEED] = speed.coerceIn(0.25f, 3f) }
    }

    suspend fun setPlaybackPitchSemitones(semitones: Int) {
        context.playerDataStore.edit { it[KEY_PLAYBACK_PITCH] = semitones.coerceIn(-6, 6) }
    }

    suspend fun setLoudnessNormalizerLevel(level: Int) {
        context.playerDataStore.edit { it[KEY_LOUDNESS_NORMALIZER_LEVEL] = level.coerceIn(0, 3) }
    }

    suspend fun setAutoQueueEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_AUTO_QUEUE_ENABLED] = enabled }
    }

    suspend fun setBatteryExemptionAsked() {
        context.playerDataStore.edit { it[KEY_BATTERY_EXEMPTION_ASKED] = true }
    }

    val bitPerfectEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_BIT_PERFECT_MODE] ?: false }.distinctUntilChanged()

    suspend fun setBitPerfectEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_BIT_PERFECT_MODE] = enabled }
    }

    suspend fun setSkipSilenceEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_SKIP_SILENCE_ENABLED] = enabled }
    }

    suspend fun setCacheSizeMb(sizeMb: Int) {
        context.playerDataStore.edit { it[KEY_CACHE_SIZE_MB] = sizeMb }
    }

    suspend fun setAudioQuality(quality: String) {
        context.playerDataStore.edit { it[KEY_AUDIO_QUALITY] = quality }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_DATA_SAVER] = enabled }
    }

    suspend fun setDefaultVideoQuality(quality: String) {
        context.playerDataStore.edit { it[KEY_DEFAULT_VIDEO_QUALITY] = quality }
    }

    suspend fun setPreferredVideoAudioLanguage(lang: String) {
        context.playerDataStore.edit { it[KEY_PREFERRED_VIDEO_AUDIO_LANG] = lang }
    }

    suspend fun setSpatialDsp(config: SpatialDspConfig) {
        val safe = config.sanitized()
        context.playerDataStore.edit {
            it[KEY_DSP_CROSSFEED_LEVEL] = safe.crossfeed
            it[KEY_DSP_STEREO_WIDTH] = safe.stereoWidth
            it[KEY_DSP_REVERB_LEVEL] = safe.reverb
            it[KEY_DSP_EIGHT_D_ENABLED] = safe.eightD
            it[KEY_DSP_VOCAL_REDUCE_LEVEL] = safe.vocalReduce
        }
    }

    suspend fun setAutoEqPerDeviceEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_AUTO_EQ_PER_DEVICE] = enabled }
    }

    suspend fun saveDeviceEqProfile(profile: DeviceEqProfile) {
        context.playerDataStore.edit {
            it[KEY_DEVICE_EQ_PROFILES] =
                encodeDeviceEqProfiles(decodeDeviceEqProfiles(it[KEY_DEVICE_EQ_PROFILES]) + (profile.deviceKey to profile))
        }
    }

    suspend fun removeDeviceEqProfile(deviceKey: String) {
        context.playerDataStore.edit {
            it[KEY_DEVICE_EQ_PROFILES] =
                encodeDeviceEqProfiles(decodeDeviceEqProfiles(it[KEY_DEVICE_EQ_PROFILES]) - deviceKey)
        }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_EQ_ENABLED] = enabled }
    }

    suspend fun setEqBandLevels(levels: List<Int>) {
        val arr = org.json.JSONArray()
        levels.forEach { arr.put(it) }
        context.playerDataStore.edit { it[KEY_EQ_BAND_LEVELS] = arr.toString() }
    }

    suspend fun setEqPreset(preset: String) {
        context.playerDataStore.edit { it[KEY_EQ_PRESET] = preset }
    }

    suspend fun setEqBassBoost(strength: Int) {
        context.playerDataStore.edit { it[KEY_EQ_BASS_BOOST] = strength.coerceIn(0, 1000) }
    }

    suspend fun setEqVirtualizer(strength: Int) {
        context.playerDataStore.edit { it[KEY_EQ_VIRTUALIZER] = strength.coerceIn(0, 1000) }
    }

    suspend fun setEqOutputGainMb(gainMb: Int) {
        context.playerDataStore.edit { it[KEY_EQ_OUTPUT_GAIN] = gainMb.coerceIn(-1500, 1500) }
    }

    suspend fun setLyricsTextSize(size: Int) {
        context.playerDataStore.edit { it[KEY_LYRICS_TEXT_SIZE] = size.coerceIn(LYRICS_TEXT_SIZE_MIN, LYRICS_TEXT_SIZE_MAX) }
    }

    suspend fun setLyricsLineBlur(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_LYRICS_LINE_BLUR] = enabled.toString() }
    }

    suspend fun setProgressBarStyle(style: ProgressBarStyle) {
        context.playerDataStore.edit { it[KEY_PROGRESS_BAR_STYLE] = style.name }
    }

    suspend fun setLyricsRomanizationEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_LYRICS_ROMANIZATION_ENABLED] = enabled }
    }

    suspend fun setLyricsTranslationEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_LYRICS_TRANSLATION_ENABLED] = enabled }
    }

    suspend fun setLyricsTargetLanguage(tag: String) {
        context.playerDataStore.edit { it[KEY_LYRICS_TARGET_LANG] = tag }
    }

    suspend fun setLyricsTranslationProvider(provider: String) {
        context.playerDataStore.edit { it[KEY_LYRICS_TRANSLATION_PROVIDER] = provider }
    }

    suspend fun setLyricsSyncOffsetMs(offsetMs: Int) {
        context.playerDataStore.edit {
            it[KEY_LYRICS_SYNC_OFFSET] = offsetMs.coerceIn(LYRICS_SYNC_OFFSET_MIN, LYRICS_SYNC_OFFSET_MAX)
        }
    }

    suspend fun setSeekExtraSeconds(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_SEEK_EXTRA] = enabled.toString() }
    }

    suspend fun setSyncLikedEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_SYNC_LIKED] = enabled }
    }

    suspend fun setSyncPlaylistsEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_SYNC_PLAYLISTS] = enabled }
    }

    suspend fun setSyncHistoryEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_SYNC_HISTORY] = enabled }
    }

    val queueRestoreEnabled: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_QUEUE_RESTORE_ENABLED] ?: true }

    suspend fun setQueueRestoreEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_QUEUE_RESTORE_ENABLED] = enabled }
    }

    val pauseOnMute: Flow<Boolean> = context.playerDataStore.data.map { it[KEY_PAUSE_ON_MUTE] ?: true }

    suspend fun setPauseOnMute(enabled: Boolean) {
        context.playerDataStore.edit { it[KEY_PAUSE_ON_MUTE] = enabled }
    }

    val preferredAudioOutput: Flow<AudioOutputPreference?> = context.playerDataStore.data.map { prefs ->
        val type = prefs[KEY_PREFERRED_AUDIO_OUTPUT_TYPE] ?: -1
        if (type < 0) {
            null
        } else {
            AudioOutputPreference(
                deviceType = type,
                productName = prefs[KEY_PREFERRED_AUDIO_OUTPUT_NAME].orEmpty(),
                address = prefs[KEY_PREFERRED_AUDIO_OUTPUT_ADDRESS].orEmpty()
            )
        }
    }

    suspend fun setPreferredAudioOutput(preference: AudioOutputPreference?) {
        context.playerDataStore.edit { prefs ->
            if (preference == null) {
                prefs.remove(KEY_PREFERRED_AUDIO_OUTPUT_TYPE)
                prefs.remove(KEY_PREFERRED_AUDIO_OUTPUT_NAME)
                prefs.remove(KEY_PREFERRED_AUDIO_OUTPUT_ADDRESS)
            } else {
                prefs[KEY_PREFERRED_AUDIO_OUTPUT_TYPE] = preference.deviceType
                prefs[KEY_PREFERRED_AUDIO_OUTPUT_NAME] = preference.productName
                prefs[KEY_PREFERRED_AUDIO_OUTPUT_ADDRESS] = preference.address
            }
        }
    }
}
