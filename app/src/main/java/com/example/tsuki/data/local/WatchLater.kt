package com.example.tsuki.data.local

import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val watchLaterMutex = Mutex()

private val MediaTrack.watchLaterKey: String get() = videoId ?: id

fun watchLaterTracks(preferences: HomePreferences, manager: LocalPlaylistManager): Flow<List<MediaTrack>> =
    combine(preferences.watchLaterPlaylistId, manager.playlists) { id, _ -> id }
        .map { manager.getPlaylistTracks(it) }

fun List<MediaTrack>.containsVideo(track: MediaTrack): Boolean = any { it.watchLaterKey == track.watchLaterKey }

suspend fun toggleWatchLater(
    preferences: HomePreferences,
    manager: LocalPlaylistManager,
    track: MediaTrack,
    playlistName: String
): Boolean = watchLaterMutex.withLock {
    val id = preferences.watchLaterPlaylistId.first()
    if (manager.getPlaylist(id) == null) {
        preferences.setWatchLaterPlaylistId(manager.createPlaylist(playlistName, listOf(track)))
        return@withLock true
    }
    val position = manager.getPlaylistTracks(id).indexOfFirst { it.watchLaterKey == track.watchLaterKey }
    if (position >= 0) manager.removeTrack(id, position) else manager.addTracks(id, listOf(track))
    position < 0
}
