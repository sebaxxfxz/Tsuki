package com.example.tsuki.data.backup

import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.data.local.TrackTagEntry
import com.example.tsuki.data.local.WatchHistoryEntry
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.serialization.json.JsonObject

enum class BackupSourceFormat {
    TSUKI_ZIP,
    TSUKI_JSON,
    TSUKI_MASTER_JSON,
    ARCHIVETUNE,
    ECHO_MUSIC,
    METROLIST,
    SIMPMUSIC,
    SIMPMUSIC_JSON,
    BITCHORD,
    VIMUSIC_RIMUSIC,
    UNKNOWN
}

enum class BackupExportFormat {
    TSUKI_UNIVERSAL_ZIP,
    TSUKI_JSON
}

data class BackupExportOptions(
    val playlists: Boolean = true,
    val favorites: Boolean = true,
    val history: Boolean = true,
    val lyrics: Boolean = true,
    val tags: Boolean = true,
    val recognitions: Boolean = true,
    val searchHistory: Boolean = true,
    val subscriptions: Boolean = true,
    val settings: Boolean = true,
    val credentials: Boolean = true
) {
    val hasAnySelection: Boolean
        get() = playlists || favorites || history || lyrics || tags ||
            recognitions || searchHistory || subscriptions || settings || credentials
}

data class BackupPlaylist(
    val name: String,
    val tracks: List<MediaTrack>
)

data class BackupPlayEvent(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val timestamp: Long,
    val playTimeMs: Long
)

data class BackupLyricsEntry(
    val videoId: String,
    val title: String,
    val artist: String,
    val lyricsRaw: String,
    val source: String,
    val offsetMs: Int = 0
)

data class BackupSubscription(
    val channelId: String,
    val channelName: String,
    val channelThumbnail: String? = null
)

data class BackupBundle(
    val sourceFormat: BackupSourceFormat,
    val exportedAt: Long = System.currentTimeMillis(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val favorites: List<MediaTrack> = emptyList(),
    val watchHistory: List<WatchHistoryEntry> = emptyList(),
    val playEvents: List<BackupPlayEvent> = emptyList(),
    val recognitions: List<RecognitionEntry> = emptyList(),
    val trackTags: List<TrackTagEntry> = emptyList(),
    val lyrics: List<BackupLyricsEntry> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val subscriptions: List<BackupSubscription> = emptyList(),
    val settings: JsonObject? = null
)

data class BackupPreview(
    val sourceFormat: BackupSourceFormat,
    val exportedAt: Long,
    val playlistsCount: Int,
    val tracksCount: Int,
    val favoritesCount: Int,
    val historyCount: Int,
    val playEventsCount: Int,
    val lyricsCount: Int,
    val tagsCount: Int,
    val recognitionsCount: Int,
    val subscriptionsCount: Int,
    val searchHistoryCount: Int,
    val hasSettings: Boolean,
    val hasCredentials: Boolean = false
)

data class ImportSummary(
    val playlistsImported: Int,
    val tracksImported: Int,
    val favoritesImported: Int,
    val watchHistoryImported: Int,
    val recognitionsImported: Int,
    val tagsImported: Int = 0,
    val settingsImported: Boolean = false,
    val sourceFormat: BackupSourceFormat = BackupSourceFormat.TSUKI_JSON,
    val playEventsImported: Int = 0,
    val lyricsImported: Int = 0,
    val subscriptionsImported: Int = 0,
    val searchHistoryImported: Int = 0
)
