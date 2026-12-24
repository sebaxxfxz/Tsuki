package com.example.tsuki.data.local

import java.util.concurrent.ConcurrentHashMap
import android.content.Context
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.dao.LocalPlaylistSummaryRow
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.AudioQualityPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class LocalPlaylist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val trackCount: Int
)

data class LocalPlaylistWithTracks(
    val id: Long,
    val name: String,
    val tracks: List<MediaTrack>
)

class LocalPlaylistManager(
    private val db: TsukiDatabase,
    private val syncStore: OfflinePlaylistSyncStore,
    private val deleteCovers: (Long) -> Unit = {},
    private val downloadMissing: (List<MediaTrack>) -> Unit
) {

    private val dao = db.localPlaylistDao()
    private val json = Json { ignoreUnknownKeys = true }

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists: StateFlow<List<LocalPlaylist>> = _playlists.asStateFlow()

    suspend fun createPlaylist(name: String, tracks: List<MediaTrack>): Long = withContext(Dispatchers.IO) {
        val trackJsons = tracks.map { json.encodeToString(MediaTrack.serializer(), it) }
        val id = dao.createPlaylistWithSongs(name, System.currentTimeMillis(), trackJsons)
        refresh()
        id
    }

    suspend fun addTracks(playlistId: Long, tracks: List<MediaTrack>) = withContext(Dispatchers.IO) {
        val trackJsons = tracks.map { json.encodeToString(MediaTrack.serializer(), it) }
        dao.appendSongs(playlistId, trackJsons)
        refresh()
        autoSync(playlistId, tracks)
    }

    private suspend fun autoSync(playlistId: Long, added: List<MediaTrack>) {
        if (AudioQualityPolicy.isActive()) return
        runCatching { if (syncStore.isEnabled(playlistId)) downloadMissing(added) }
    }

    suspend fun addTrackIfNotExists(playlistId: Long, track: MediaTrack): Boolean = withContext(Dispatchers.IO) {
        try {
            val trackVideoId = track.videoId ?: track.id
            val existing = dao.getTrackJsons(playlistId)
            val alreadyExists = existing.any { raw ->
                val decoded = runCatching { json.decodeFromString(MediaTrack.serializer(), raw) }.getOrNull()
                decoded != null && (decoded.videoId ?: decoded.id) == trackVideoId
            }
            if (alreadyExists) return@withContext false
            dao.appendSongs(playlistId, listOf(json.encodeToString(MediaTrack.serializer(), track)))
            refresh()
            autoSync(playlistId, listOf(track))
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun removeTrack(playlistId: Long, position: Int) = withContext(Dispatchers.IO) {
        val current = dao.getTrackJsons(playlistId).toMutableList()
        if (position in current.indices) {
            current.removeAt(position)
            dao.replaceSongs(playlistId, current)
        }
        refresh()
    }

    suspend fun moveTrack(playlistId: Long, from: Int, to: Int) = withContext(Dispatchers.IO) {
        val current = getPlaylistTracks(playlistId).toMutableList()
        if (from !in current.indices || to !in current.indices || from == to) return@withContext
        val moved = current.removeAt(from)
        current.add(to, moved)
        dao.replaceSongs(playlistId, current.map { json.encodeToString(MediaTrack.serializer(), it) })
    }

    suspend fun setTrackOrder(playlistId: Long, tracks: List<MediaTrack>) = withContext(Dispatchers.IO) {
        dao.replaceSongs(playlistId, tracks.map { json.encodeToString(MediaTrack.serializer(), it) })
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) = withContext(Dispatchers.IO) {
        dao.renamePlaylist(playlistId, newName)
        refresh()
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.deletePlaylistAndSongs(playlistId)
        runCatching { syncStore.setEnabled(playlistId, false) }
        runCatching { deleteCovers(playlistId) }
        checkpointAndVacuum()
        refresh()
    }

    suspend fun getPlaylistTracks(playlistId: Long): List<MediaTrack> = withContext(Dispatchers.IO) {
        dao.getTrackJsons(playlistId).mapNotNull { raw ->
            runCatching { json.decodeFromString(MediaTrack.serializer(), raw) }.getOrNull()
        }
    }

    data class PlaylistSummary(
        val id: Long,
        val name: String,
        val trackCount: Int,
        val firstTrackThumbnail: String?,
        val previewArtworkUrls: List<String?> = emptyList()
    )

    suspend fun getPlaylistSummaries(): List<PlaylistSummary> = withContext(Dispatchers.IO) {
        dao.getPlaylistSummaries().map { it.toPlaylistSummary(json) }
    }

    suspend fun getAllPlaylists(): List<LocalPlaylistWithTracks> = withContext(Dispatchers.IO) {
        val byPlaylist = mutableMapOf<Long, MutableList<MediaTrack>>()
        for (song in dao.getAllSongs()) {
            runCatching {
                json.decodeFromString(MediaTrack.serializer(), song.trackJson)
            }.getOrNull()?.let { track ->
                byPlaylist.getOrPut(song.playlistId) { mutableListOf() }.add(track)
            }
        }
        dao.getAllPlaylists().map { playlist ->
            LocalPlaylistWithTracks(playlist.id, playlist.name, byPlaylist[playlist.id] ?: emptyList())
        }
    }

    suspend fun getPlaylist(playlistId: Long): LocalPlaylistWithTracks? = withContext(Dispatchers.IO) {
        val playlist = dao.getPlaylistById(playlistId) ?: return@withContext null
        LocalPlaylistWithTracks(playlist.id, playlist.name, getPlaylistTracks(playlist.id))
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        _playlists.value = dao.getPlaylistsWithCount().map { row ->
            LocalPlaylist(row.id, row.name, row.createdAt, row.trackCount)
        }
    }

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        db.checkpointAndVacuum()
    }

}

val playlistPreviewArtworkCache = ConcurrentHashMap<String, List<String?>>()

fun LocalPlaylistSummaryRow.toPlaylistSummary(json: Json): LocalPlaylistManager.PlaylistSummary {
    val artwork = listOf(firstTrackJson, secondTrackJson, thirdTrackJson, fourthTrackJson).map { raw ->
        raw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(MediaTrack.serializer(), it).artworkUrl }.getOrNull()
        }
    }
    playlistPreviewArtworkCache[id.toString()] = artwork
    return LocalPlaylistManager.PlaylistSummary(id, name, trackCount, artwork.first(), artwork)
}
