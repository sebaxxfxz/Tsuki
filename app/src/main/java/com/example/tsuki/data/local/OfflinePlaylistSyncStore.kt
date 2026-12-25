package com.example.tsuki.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.offlineSyncDataStore by preferencesDataStore(name = "tsuki_offline_sync")

fun computeMissingTracksForSync(playlistTracks: List<MediaTrack>, downloadedIds: Set<String>): List<MediaTrack> =
    playlistTracks
        .filter { track ->
            val key = track.videoId ?: track.id
            !track.isLocal && key.isNotBlank() && key !in downloadedIds
        }
        .distinctBy { it.videoId ?: it.id }

class OfflinePlaylistSyncStore(private val context: Context) {

    private val key = stringSetPreferencesKey("offline_synced_playlists")

    val syncedIds: Flow<Set<String>> = context.offlineSyncDataStore.data.map { it[key].orEmpty() }

    suspend fun isEnabled(playlistId: Long): Boolean = playlistId.toString() in syncedIds.first()

    suspend fun setEnabled(playlistId: Long, enabled: Boolean) {
        context.offlineSyncDataStore.edit {
            val current = it[key].orEmpty()
            it[key] = if (enabled) current + playlistId.toString() else current - playlistId.toString()
        }
    }
}
