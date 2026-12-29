package com.example.tsuki.ui.viewmodels

internal fun normalizedPlaylistId(playlistId: String): String = playlistId.removePrefix("VL")

internal fun canSavePlaylist(playlistId: String, isLocalPlaylist: Boolean, hasTracks: Boolean): Boolean =
    hasTracks && !isLocalPlaylist && normalizedPlaylistId(playlistId) != "LM" && !playlistId.startsWith("mood:")

internal fun resolveSavedLocalId(saved: Map<String, *>, remotePlaylistId: String): Long? =
    saved[normalizedPlaylistId(remotePlaylistId)] as? Long
