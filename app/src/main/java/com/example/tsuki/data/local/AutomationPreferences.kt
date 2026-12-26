package com.example.tsuki.data.local

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.automationDataStore by preferencesDataStore(
    name = "tsuki_automation",
    corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() })
)

data class AutomationSettings(
    val smartEnabled: Boolean = false,
    val smartMaxTracks: Int = 50,
    val smartMaxMb: Int = 0,
    val smartRequiresCharging: Boolean = false,
    val backupEnabled: Boolean = false,
    val backupIntervalDays: Int = 7,
    val backupFolderUri: String? = null,
    val lastBackupAt: Long = 0L,
    val lastBackupInternal: Boolean = false
)

class AutomationPreferences(private val context: Context) {

    companion object {
        private val KEY_SMART_ENABLED = booleanPreferencesKey("smart_downloads_enabled")
        private val KEY_SMART_MAX_TRACKS = intPreferencesKey("smart_downloads_max_tracks")
        private val KEY_SMART_MAX_MB = intPreferencesKey("smart_downloads_max_mb")
        private val KEY_SMART_CHARGING = booleanPreferencesKey("smart_downloads_charging")
        private val KEY_SMART_IDS = stringSetPreferencesKey("smart_downloaded_ids")
        private val KEY_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        private val KEY_BACKUP_DAYS = intPreferencesKey("auto_backup_days")
        private val KEY_BACKUP_FOLDER = stringPreferencesKey("auto_backup_folder")
        private val KEY_BACKUP_LAST = longPreferencesKey("auto_backup_last")
        private val KEY_BACKUP_LAST_INTERNAL = booleanPreferencesKey("auto_backup_last_internal")
    }

    val settings: Flow<AutomationSettings> = context.automationDataStore.data.map {
        AutomationSettings(
            smartEnabled = it[KEY_SMART_ENABLED] ?: false,
            smartMaxTracks = it[KEY_SMART_MAX_TRACKS] ?: 50,
            smartMaxMb = it[KEY_SMART_MAX_MB] ?: 0,
            smartRequiresCharging = it[KEY_SMART_CHARGING] ?: false,
            backupEnabled = it[KEY_BACKUP_ENABLED] ?: false,
            backupIntervalDays = it[KEY_BACKUP_DAYS] ?: 7,
            backupFolderUri = it[KEY_BACKUP_FOLDER],
            lastBackupAt = it[KEY_BACKUP_LAST] ?: 0L,
            lastBackupInternal = it[KEY_BACKUP_LAST_INTERNAL] ?: false
        )
    }

    suspend fun setSmartEnabled(value: Boolean) {
        context.automationDataStore.edit { it[KEY_SMART_ENABLED] = value }
    }

    suspend fun setSmartMaxTracks(value: Int) {
        context.automationDataStore.edit { it[KEY_SMART_MAX_TRACKS] = value }
    }

    suspend fun setSmartMaxMb(value: Int) {
        context.automationDataStore.edit { it[KEY_SMART_MAX_MB] = value }
    }

    suspend fun setSmartRequiresCharging(value: Boolean) {
        context.automationDataStore.edit { it[KEY_SMART_CHARGING] = value }
    }

    suspend fun setBackupEnabled(value: Boolean) {
        context.automationDataStore.edit { it[KEY_BACKUP_ENABLED] = value }
    }

    suspend fun setBackupIntervalDays(value: Int) {
        context.automationDataStore.edit { it[KEY_BACKUP_DAYS] = value }
    }

    suspend fun setBackupFolder(uri: String) {
        context.automationDataStore.edit { it[KEY_BACKUP_FOLDER] = uri }
    }

    suspend fun markBackup(timestampMs: Long, internal: Boolean) {
        context.automationDataStore.edit {
            it[KEY_BACKUP_LAST] = timestampMs
            it[KEY_BACKUP_LAST_INTERNAL] = internal
        }
    }

    suspend fun smartDownloads(): Map<String, Long> =
        context.automationDataStore.data.first()[KEY_SMART_IDS].orEmpty().mapNotNull { entry ->
            val stamp = entry.substringAfter('|', "").toLongOrNull() ?: return@mapNotNull null
            entry.substringBefore('|') to stamp
        }.toMap()

    suspend fun setSmartDownloads(entries: Map<String, Long>) {
        context.automationDataStore.edit { prefs ->
            prefs[KEY_SMART_IDS] = entries.map { (id, stamp) -> "$id|$stamp" }.toSet()
        }
    }
}
