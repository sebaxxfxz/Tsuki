package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SavedRemotePlaylistStore(
    context: Context,
    private val localManager: LocalPlaylistManager,
    private val innerTubeClient: TSukiInnerTubeClient
) {
    private val prefs = context.getSharedPreferences("saved_remote_playlists", Context.MODE_PRIVATE)

    suspend fun findSavedLocalId(remoteId: String): Long? = withContext(Dispatchers.IO) {
        resolveSavedLocalId(prefs.all, remoteId)?.takeIf { localManager.getPlaylist(it) != null }
    }

    suspend fun toggleSave(remoteId: String, title: String, tracks: List<MediaTrack>): Long? {
        val key = normalizedPlaylistId(remoteId)
        val existingId = findSavedLocalId(remoteId)
        if (existingId == null) {
            return localManager.createPlaylist(title, tracks).also { prefs.edit().putLong(key, it).apply() }
        }
        localManager.deletePlaylist(existingId)
        prefs.edit().remove(key).apply()
        return null
    }

    suspend fun syncRating(remoteId: String, saved: Boolean, cookie: String?, visitorData: String?, dataSyncId: String?) {
        val key = normalizedPlaylistId(remoteId)
        if (!cookie.isNullOrBlank() && !key.startsWith("MPRE")) {
            innerTubeClient.setPlaylistRating(key, saved, cookie, visitorData, dataSyncId)
        }
    }
}
