package com.example.tsuki.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.tsuki.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {

    override val audioQuality: Flow<String> = dataStore.data.map {
        it[KEY_AUDIO_QUALITY] ?: DEFAULT_AUDIO_QUALITY
    }

    override val dataSaverEnabled: Flow<Boolean> = dataStore.data.map {
        it[KEY_DATA_SAVER] ?: false
    }

    override val crossfadeDurationSec: Flow<Int> = dataStore.data.map {
        (it[KEY_CROSSFADE_DURATION] ?: DEFAULT_CROSSFADE_SEC)
            .coerceIn(MIN_CROSSFADE_SEC, MAX_CROSSFADE_SEC)
            .roundToInt()
    }

    override suspend fun setAudioQuality(quality: String) {
        dataStore.edit { it[KEY_AUDIO_QUALITY] = quality }
    }

    override suspend fun setDataSaverEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DATA_SAVER] = enabled }
    }

    override suspend fun setCrossfadeDurationSec(seconds: Int) {
        val clamped = seconds.toFloat().coerceIn(MIN_CROSSFADE_SEC, MAX_CROSSFADE_SEC)
        dataStore.edit { it[KEY_CROSSFADE_DURATION] = clamped }
    }

    companion object {
        private val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        private val KEY_DATA_SAVER = booleanPreferencesKey("data_saver")
        private val KEY_CROSSFADE_DURATION = floatPreferencesKey("crossfade_duration")
        private const val DEFAULT_AUDIO_QUALITY = "AUTO"
        private const val DEFAULT_CROSSFADE_SEC = 5f
        private const val MIN_CROSSFADE_SEC = 0.5f
        private const val MAX_CROSSFADE_SEC = 12f
    }
}
