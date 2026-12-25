package com.example.tsuki.data.backup

import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.data.local.WatchHistoryEntry
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

object ForeignSqliteBackupParser {

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(
        reader: BackupTableReader,
        zipEntryNames: Set<String> = emptySet()
    ): BackupBundle {
        val tables = reader.tableNames()
        val lowerTables = tables.map { it.lowercase() }.toSet()
        val lowerEntries = zipEntryNames.map { it.lowercase() }.toSet()

        if ("song" in tables) {
            val songCols = reader.columnNames("song")
            if ("videoId" in songCols || "local_playlist" in lowerTables || "pair_song_local_playlist" in lowerTables) {
                return parseSimpMusic(reader, tables)
            }
            if ("id" in songCols) {
                val source = when {
                    lowerEntries.any { it.endsWith("settings.xml") } ||
                        "library_top_mix" in lowerTables ||
                        "local_music_alias" in lowerTables ||
                        "lyrics_sync_offset" in lowerTables -> BackupSourceFormat.ARCHIVETUNE
                    lowerEntries.any { it.endsWith("backup.json") } || "history_snapshot" in lowerTables -> BackupSourceFormat.METROLIST
                    "beat_info" in lowerTables || "song_play_stats" in lowerTables ||
                        lowerEntries.any { it.endsWith("settings.preferences_pb") } -> BackupSourceFormat.ECHO_MUSIC
                    else -> BackupSourceFormat.ARCHIVETUNE
                }
                return parseInnerTuneFamily(reader, tables, source)
            }
        }

        if ("Song" in tables && "Playlist" in tables && "SongPlaylistMap" in tables) {
            return parseViMusicFamily(reader, tables)
        }

        return BackupBundle(sourceFormat = BackupSourceFormat.UNKNOWN)
    }

    private fun parseSimpMusic(reader: BackupTableReader, tables: Set<String>): BackupBundle {
        val songCols = reader.columnNames("song")
        val tracksById = LinkedHashMap<String, MediaTrack>()
        val favorites = ArrayList<MediaTrack>()
        val watchHistory = ArrayList<WatchHistoryEntry>()
        val playEvents = ArrayList<BackupPlayEvent>()

        val selectCols = listOfNotNull(
            "videoId".takeIf { it in songCols },
            "title".takeIf { it in songCols },
            "artistName".takeIf { it in songCols },
            "albumName".takeIf { it in songCols },
            "durationSeconds".takeIf { it in songCols },
            "thumbnails".takeIf { it in songCols },
            "liked".takeIf { it in songCols },
            "totalPlayTime".takeIf { it in songCols },
            "videoType".takeIf { it in songCols }
        )

        if (selectCols.isNotEmpty() && "videoId" in songCols) {
            for (row in reader.queryRows("SELECT ${selectCols.joinToString(", ")} FROM song")) {
                val vid = row.str("videoId")?.takeIf { it.isNotBlank() } ?: continue
                val title = row.str("title").orEmpty().ifBlank { vid }
                val artist = parseSimpArtistList(row.str("artistName"))
                val album = row.str("albumName").orEmpty()
                val durationMs = (row.long("durationSeconds") ?: 0L).coerceAtLeast(0L) * 1000L
                val thumb = row.str("thumbnails")?.takeIf { it.isNotBlank() }
                val isVideo = row.str("videoType")?.contains("VIDEO", ignoreCase = true) == true
                val track = MediaTrack(
                    id = vid,
                    videoId = vid.takeIf { it.length == 11 },
                    title = title,
                    artist = artist.ifBlank { "Desconocido" },
                    album = album,
                    durationMs = durationMs,
                    artworkUrl = thumb,
                    isVideoItem = isVideo,
                    mediaType = if (isVideo) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO
                )
                tracksById[vid] = track
                if ((row.long("liked") ?: 0L) == 1L) {
                    favorites.add(track)
                }
                val totalPlay = (row.long("totalPlayTime") ?: 0L).coerceAtLeast(0L)
                if (totalPlay > 0L) {
                    watchHistory.add(
                        WatchHistoryEntry(
                            videoId = vid,
                            title = track.title,
                            artist = track.artist,
                            artworkUrl = track.artworkUrl,
                            isVideoItem = isVideo,
                            playCount = 0,
                            lastPlayedTimestamp = 0L,
                            watchDurationMs = totalPlay * 1000L
                        )
                    )
                }
            }
        }

        val playlists = ArrayList<BackupPlaylist>()
        if ("local_playlist" in tables) {
            val lpCols = reader.columnNames("local_playlist")
            val hasPair = "pair_song_local_playlist" in tables
            val pairCols = if (hasPair) reader.columnNames("pair_song_local_playlist") else emptySet()
            val pairByPl = LinkedHashMap<Long, MutableList<Pair<Int, String>>>()

            if (hasPair && "playlistId" in pairCols && "songId" in pairCols) {
                val orderCol = if ("position" in pairCols) "ORDER BY position ASC" else ""
                for (row in reader.queryRows("SELECT playlistId, songId${if ("position" in pairCols) ", position" else ""} FROM pair_song_local_playlist $orderCol")) {
                    val plId = row.long("playlistId") ?: continue
                    val songId = row.str("songId")?.takeIf { it.isNotBlank() } ?: continue
                    val pos = (row.long("position") ?: 0L).toInt()
                    pairByPl.getOrPut(plId) { ArrayList() }.add(pos to songId)
                }
            }

            val lpSelect = listOfNotNull(
                "id".takeIf { it in lpCols },
                "title".takeIf { it in lpCols },
                "tracks".takeIf { it in lpCols }
            )
            if ("id" in lpCols && "title" in lpCols) {
                for (row in reader.queryRows("SELECT ${lpSelect.joinToString(", ")} FROM local_playlist")) {
                    val plId = row.long("id") ?: continue
                    val name = row.str("title")?.takeIf { it.isNotBlank() } ?: continue
                    val orderedIds = pairByPl[plId]?.sortedBy { it.first }?.map { it.second }.orEmpty()
                    val resolvedTracks = if (orderedIds.isNotEmpty()) {
                        orderedIds.mapNotNull { tracksById[it] }
                    } else {
                        parseStringArray(row.str("tracks")).mapNotNull { tracksById[it] }
                    }
                    if (resolvedTracks.isNotEmpty()) {
                        playlists.add(BackupPlaylist(name = name, tracks = resolvedTracks))
                    }
                }
            }
        }

        val historyById = LinkedHashMap<String, WatchHistoryEntry>()
        watchHistory.forEach { historyById[it.videoId] = it }

        if ("playback_event" in tables) {
            val peCols = reader.columnNames("playback_event")
            if ("videoId" in peCols && "timestamp" in peCols) {
                val listenedCol = if ("listenedSecond" in peCols) ", listenedSecond" else ""
                for (row in reader.queryRows("SELECT videoId, timestamp$listenedCol FROM playback_event")) {
                    val vid = row.str("videoId")?.takeIf { it.isNotBlank() } ?: continue
                    val ts = row.long("timestamp") ?: continue
                    val listenedMs = (row.long("listenedSecond") ?: 0L).coerceAtLeast(0L) * 1000L
                    val t = tracksById[vid]
                    playEvents.add(
                        BackupPlayEvent(
                            videoId = vid,
                            title = t?.title ?: vid,
                            artist = t?.artist ?: "Desconocido",
                            artworkUrl = t?.artworkUrl,
                            timestamp = ts,
                            playTimeMs = listenedMs
                        )
                    )
                    val prev = historyById[vid]
                    historyById[vid] = prev?.copy(
                        playCount = prev.playCount + 1,
                        lastPlayedTimestamp = maxOf(prev.lastPlayedTimestamp, ts)
                    ) ?: WatchHistoryEntry(
                        videoId = vid,
                        title = t?.title ?: vid,
                        artist = t?.artist ?: "Desconocido",
                        artworkUrl = t?.artworkUrl,
                        isVideoItem = t?.isVideoItem ?: false,
                        playCount = 1,
                        lastPlayedTimestamp = ts,
                        watchDurationMs = listenedMs
                    )
                }
            }
        }

        val searchHistory = ArrayList<String>()
        if ("search_history" in tables) {
            val shCols = reader.columnNames("search_history")
            if ("query" in shCols) {
                for (row in reader.queryRows("SELECT query FROM search_history ORDER BY rowid DESC")) {
                    row.str("query")?.takeIf { it.isNotBlank() }?.let { searchHistory.add(it) }
                }
            }
        }

        val lyrics = ArrayList<BackupLyricsEntry>()
        if ("lyrics" in tables) {
            val lCols = reader.columnNames("lyrics")
            if ("videoId" in lCols && "lines" in lCols) {
                for (row in reader.queryRows("SELECT videoId, lines FROM lyrics")) {
                    val vid = row.str("videoId")?.takeIf { it.isNotBlank() } ?: continue
                    val raw = row.str("lines")?.takeIf { it.isNotBlank() } ?: continue
                    val t = tracksById[vid]
                    lyrics.add(
                        BackupLyricsEntry(
                            videoId = vid,
                            title = t?.title ?: vid,
                            artist = t?.artist ?: "Desconocido",
                            lyricsRaw = simpLinesToLrc(raw),
                            source = "SimpMusic"
                        )
                    )
                }
            }
        }

        val subscriptions = if ("artist" in tables) {
            reader.rows("artist", "channelId", "name", "thumbnails", "followed").mapNotNull { row ->
                val channelId = row.str("channelId")?.takeIf { it.isNotBlank() && row.long("followed") == 1L }
                    ?: return@mapNotNull null
                BackupSubscription(
                    channelId = channelId,
                    channelName = row.str("name").orEmpty().ifBlank { channelId },
                    channelThumbnail = row.str("thumbnails")?.takeIf { it.isNotBlank() }
                )
            }
        } else {
            emptyList()
        }

        return BackupBundle(
            sourceFormat = BackupSourceFormat.SIMPMUSIC,
            playlists = playlists,
            favorites = favorites,
            watchHistory = finishHistory(historyById.values),
            playEvents = playEvents,
            lyrics = lyrics,
            subscriptions = subscriptions,
            searchHistory = searchHistory.distinct()
        )
    }

    private fun parseInnerTuneFamily(
        reader: BackupTableReader,
        tables: Set<String>,
        source: BackupSourceFormat
    ): BackupBundle {
        val artistNamesById = HashMap<String, String>()
        if ("artist" in tables) {
            val aCols = reader.columnNames("artist")
            if ("id" in aCols && "name" in aCols) {
                for (row in reader.queryRows("SELECT id, name FROM artist")) {
                    val id = row.str("id") ?: continue
                    val name = row.str("name") ?: continue
                    artistNamesById[id] = name
                }
            }
        }

        val songArtists = HashMap<String, MutableList<Pair<Int, String>>>()
        if ("song_artist_map" in tables) {
            val samCols = reader.columnNames("song_artist_map")
            if ("songId" in samCols && "artistId" in samCols) {
                val posSql = if ("position" in samCols) ", position" else ""
                for (row in reader.queryRows("SELECT songId, artistId$posSql FROM song_artist_map")) {
                    val sid = row.str("songId") ?: continue
                    val aid = row.str("artistId") ?: continue
                    val name = artistNamesById[aid] ?: continue
                    val pos = (row.long("position") ?: 0L).toInt()
                    songArtists.getOrPut(sid) { ArrayList() }.add(pos to name)
                }
            }
        }

        val songCols = reader.columnNames("song")
        val tracksById = LinkedHashMap<String, MediaTrack>()
        val favorites = ArrayList<MediaTrack>()
        val watchHistory = ArrayList<WatchHistoryEntry>()
        val offsetBySongId = HashMap<String, Int>()

        val selectSongCols = listOfNotNull(
            "id".takeIf { it in songCols },
            "title".takeIf { it in songCols },
            "duration".takeIf { it in songCols },
            "thumbnailUrl".takeIf { it in songCols },
            "albumName".takeIf { it in songCols },
            "liked".takeIf { it in songCols },
            "totalPlayTime".takeIf { it in songCols },
            "isMusicVideo".takeIf { it in songCols },
            "isVideo".takeIf { it in songCols },
            "lyricsOffset".takeIf { it in songCols }
        )

        for (row in reader.queryRows("SELECT ${selectSongCols.joinToString(", ")} FROM song")) {
            val sid = row.str("id")?.takeIf { it.isNotBlank() } ?: continue
            val title = row.str("title").orEmpty().ifBlank { sid }
            val artists = songArtists[sid]
                ?.sortedBy { it.first }
                ?.joinToString(", ") { it.second }
                ?.takeIf { it.isNotBlank() }
                ?: "Desconocido"
            val durationMs = (row.long("duration") ?: 0L).coerceAtLeast(0L) * 1000L
            val thumb = row.str("thumbnailUrl")?.takeIf { it.isNotBlank() }
            val album = row.str("albumName").orEmpty()
            val isVideo = (row.long("isVideo") ?: row.long("isMusicVideo") ?: 0L) == 1L
            val track = MediaTrack(
                id = sid,
                videoId = sid.takeIf { it.length == 11 },
                title = title,
                artist = artists,
                album = album,
                durationMs = durationMs,
                artworkUrl = thumb,
                isVideoItem = isVideo,
                mediaType = if (isVideo) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO
            )
            tracksById[sid] = track
            if ((row.long("liked") ?: 0L) == 1L) {
                favorites.add(track)
            }
            val totalPlayMs = (row.long("totalPlayTime") ?: 0L).coerceAtLeast(0L)
            if (totalPlayMs > 0L) {
                watchHistory.add(
                    WatchHistoryEntry(
                        videoId = sid,
                        title = title,
                        artist = artists,
                        artworkUrl = thumb,
                        isVideoItem = isVideo,
                        playCount = 0,
                        lastPlayedTimestamp = 0L,
                        watchDurationMs = totalPlayMs
                    )
                )
            }
            row.long("lyricsOffset")?.toInt()?.let { if (it != 0) offsetBySongId[sid] = it }
        }

        val playlists = ArrayList<BackupPlaylist>()
        if ("playlist" in tables && "playlist_song_map" in tables) {
            val plCols = reader.columnNames("playlist")
            val psmCols = reader.columnNames("playlist_song_map")
            if ("id" in plCols && "name" in plCols && "playlistId" in psmCols && "songId" in psmCols) {
                val mapByPl = LinkedHashMap<String, MutableList<Pair<Int, String>>>()
                val posSql = if ("position" in psmCols) ", position" else ""
                val orderSql = if ("position" in psmCols) "ORDER BY position ASC" else ""
                for (row in reader.queryRows("SELECT playlistId, songId$posSql FROM playlist_song_map $orderSql")) {
                    val plId = row.str("playlistId") ?: continue
                    val songId = row.str("songId") ?: continue
                    val pos = (row.long("position") ?: 0L).toInt()
                    mapByPl.getOrPut(plId) { ArrayList() }.add(pos to songId)
                }
                for (row in reader.queryRows("SELECT id, name FROM playlist")) {
                    val plId = row.str("id") ?: continue
                    val name = row.str("name")?.takeIf { it.isNotBlank() } ?: continue
                    val tracks = mapByPl[plId]
                        ?.sortedBy { it.first }
                        ?.mapNotNull { tracksById[it.second] }
                        .orEmpty()
                    if (tracks.isNotEmpty()) {
                        playlists.add(BackupPlaylist(name = name, tracks = tracks))
                    }
                }
            }
        }

        val playEvents = ArrayList<BackupPlayEvent>()
        val historyAgg = LinkedHashMap<String, WatchHistoryEntry>()
        watchHistory.forEach { historyAgg[it.videoId] = it }

        if ("event" in tables) {
            val eCols = reader.columnNames("event")
            if ("songId" in eCols && "timestamp" in eCols) {
                val ptSql = if ("playTime" in eCols) ", playTime" else ""
                for (row in reader.queryRows("SELECT songId, timestamp$ptSql FROM event")) {
                    val sid = row.str("songId")?.takeIf { it.isNotBlank() } ?: continue
                    val ts = row.long("timestamp") ?: continue
                    val pt = (row.long("playTime") ?: 0L).coerceAtLeast(0L)
                    val t = tracksById[sid]
                    playEvents.add(
                        BackupPlayEvent(
                            videoId = sid,
                            title = t?.title ?: sid,
                            artist = t?.artist ?: "Desconocido",
                            artworkUrl = t?.artworkUrl,
                            timestamp = ts,
                            playTimeMs = pt
                        )
                    )
                    val prev = historyAgg[sid]
                    if (prev == null) {
                        historyAgg[sid] = WatchHistoryEntry(
                            videoId = sid,
                            title = t?.title ?: sid,
                            artist = t?.artist ?: "Desconocido",
                            artworkUrl = t?.artworkUrl,
                            isVideoItem = t?.isVideoItem ?: false,
                            playCount = 1,
                            lastPlayedTimestamp = ts,
                            watchDurationMs = pt
                        )
                    } else {
                        historyAgg[sid] = prev.copy(
                            playCount = prev.playCount + 1,
                            lastPlayedTimestamp = maxOf(prev.lastPlayedTimestamp, ts),
                            watchDurationMs = maxOf(prev.watchDurationMs, pt)
                        )
                    }
                }
            }
        }

        if ("song_play_stats" in tables) {
            val spsCols = reader.columnNames("song_play_stats")
            if ("videoId" in spsCols && "title" in spsCols) {
                for (row in reader.rows("song_play_stats", "videoId", "title", "artist", "artworkUrl", "totalPlayTimeMs", "playCount", "lastPlayedAtMillis")) {
                    val vid = row.str("videoId")?.takeIf { it.isNotBlank() } ?: continue
                    val prev = historyAgg[vid]
                    val pc = (row.long("playCount") ?: 1L).toInt().coerceAtLeast(1)
                    val totalMs = (row.long("totalPlayTimeMs") ?: 0L).coerceAtLeast(0L)
                    val lastTs = (row.long("lastPlayedAtMillis") ?: 0L)
                    historyAgg[vid] = WatchHistoryEntry(
                        videoId = vid,
                        title = row.str("title").orEmpty().ifBlank { prev?.title ?: vid },
                        artist = row.str("artist").orEmpty().ifBlank { prev?.artist ?: "Desconocido" },
                        artworkUrl = row.str("artworkUrl")?.takeIf { it.isNotBlank() } ?: prev?.artworkUrl,
                        isVideoItem = prev?.isVideoItem ?: false,
                        playCount = maxOf(prev?.playCount ?: 0, pc),
                        lastPlayedTimestamp = maxOf(prev?.lastPlayedTimestamp ?: 0L, lastTs),
                        watchDurationMs = maxOf(prev?.watchDurationMs ?: 0L, totalMs)
                    )
                }
            }
        }

        val recognitions = ArrayList<RecognitionEntry>()
        if ("recognition_history" in tables) {
            val rCols = reader.columnNames("recognition_history")
            if ("title" in rCols && "artist" in rCols) {
                val cols = listOfNotNull(
                    "title",
                    "artist",
                    "album".takeIf { it in rCols },
                    "coverArtUrl".takeIf { it in rCols },
                    "shazamUrl".takeIf { it in rCols },
                    "recognizedAt".takeIf { it in rCols }
                )
                for (row in reader.queryRows("SELECT ${cols.joinToString(", ")} FROM recognition_history")) {
                    val title = row.str("title")?.takeIf { it.isNotBlank() } ?: continue
                    val artist = row.str("artist").orEmpty()
                    recognitions.add(
                        RecognitionEntry(
                            title = title,
                            artist = artist,
                            album = row.str("album")?.takeIf { it.isNotBlank() },
                            coverUrl = row.str("coverArtUrl")?.takeIf { it.isNotBlank() },
                            shazamUrl = row.str("shazamUrl")?.takeIf { it.isNotBlank() },
                            createdAt = row.long("recognizedAt") ?: System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        if ("lyrics_sync_offset" in tables) {
            val lsoCols = reader.columnNames("lyrics_sync_offset")
            if ("songId" in lsoCols && "offsetMs" in lsoCols) {
                for (row in reader.queryRows("SELECT songId, offsetMs FROM lyrics_sync_offset")) {
                    val sid = row.str("songId") ?: continue
                    val off = (row.long("offsetMs") ?: 0L).toInt()
                    if (off != 0) offsetBySongId[sid] = off
                }
            }
        }

        val lyrics = ArrayList<BackupLyricsEntry>()
        if ("lyrics" in tables) {
            val lCols = reader.columnNames("lyrics")
            if ("id" in lCols && "lyrics" in lCols) {
                val extra = listOfNotNull(
                    "id",
                    "lyrics",
                    "provider".takeIf { it in lCols },
                    "source".takeIf { it in lCols },
                    "offsetMs".takeIf { it in lCols }
                )
                for (row in reader.queryRows("SELECT ${extra.joinToString(", ")} FROM lyrics")) {
                    val id = row.str("id")?.takeIf { it.isNotBlank() } ?: continue
                    val raw = row.str("lyrics")?.takeIf { it.isNotBlank() } ?: continue
                    val t = tracksById[id]
                    val src = row.str("provider") ?: row.str("source") ?: source.name
                    val offset = (row.long("offsetMs")?.toInt()) ?: offsetBySongId[id] ?: 0
                    lyrics.add(
                        BackupLyricsEntry(
                            videoId = id,
                            title = t?.title ?: id,
                            artist = t?.artist ?: "Desconocido",
                            lyricsRaw = raw,
                            source = src,
                            offsetMs = offset
                        )
                    )
                }
            }
        }

        val searchHistory = ArrayList<String>()
        if ("search_history" in tables) {
            val shCols = reader.columnNames("search_history")
            if ("query" in shCols) {
                for (row in reader.queryRows("SELECT query FROM search_history ORDER BY rowid DESC")) {
                    row.str("query")?.takeIf { it.isNotBlank() }?.let { searchHistory.add(it) }
                }
            }
        }

        return BackupBundle(
            sourceFormat = source,
            playlists = playlists,
            favorites = favorites,
            watchHistory = finishHistory(historyAgg.values),
            playEvents = playEvents,
            recognitions = recognitions,
            lyrics = lyrics,
            searchHistory = searchHistory.distinct()
        )
    }

    private fun parseViMusicFamily(reader: BackupTableReader, tables: Set<String>): BackupBundle {
        val songCols = reader.columnNames("Song")
        val tracksById = LinkedHashMap<String, MediaTrack>()
        val favorites = ArrayList<MediaTrack>()
        val cols = listOfNotNull(
            "id".takeIf { it in songCols },
            "title".takeIf { it in songCols },
            "artistsText".takeIf { it in songCols },
            "thumbnailUrl".takeIf { it in songCols },
            "likedAt".takeIf { it in songCols }
        )
        if ("id" in songCols && "title" in songCols) {
            for (row in reader.queryRows("SELECT ${cols.joinToString(", ")} FROM Song")) {
                val id = row.str("id")?.takeIf { it.isNotBlank() } ?: continue
                val track = MediaTrack(
                    id = id,
                    videoId = id.takeIf { it.length == 11 },
                    title = row.str("title").orEmpty().ifBlank { id },
                    artist = row.str("artistsText").orEmpty().ifBlank { "Desconocido" },
                    artworkUrl = row.str("thumbnailUrl")?.takeIf { it.isNotBlank() }
                )
                tracksById[id] = track
                if (row.long("likedAt") != null) {
                    favorites.add(track)
                }
            }
        }
        val playlists = ArrayList<BackupPlaylist>()
        val psm = LinkedHashMap<Long, MutableList<Pair<Int, String>>>()
        for (row in reader.rows("SongPlaylistMap", "playlistId", "songId", "position")) {
            val plId = row.long("playlistId") ?: continue
            val sid = row.str("songId") ?: continue
            val pos = (row.long("position") ?: 0L).toInt()
            psm.getOrPut(plId) { ArrayList() }.add(pos to sid)
        }
        for (row in reader.rows("Playlist", "id", "name")) {
            val plId = row.long("id") ?: continue
            val name = row.str("name")?.takeIf { it.isNotBlank() } ?: continue
            val tracks = psm[plId]?.sortedBy { it.first }?.mapNotNull { tracksById[it.second] }.orEmpty()
            if (tracks.isNotEmpty()) playlists.add(BackupPlaylist(name = name, tracks = tracks))
        }
        return BackupBundle(
            sourceFormat = BackupSourceFormat.VIMUSIC_RIMUSIC,
            playlists = playlists,
            favorites = favorites
        )
    }

    private fun parseSimpArtistList(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val parsed = parseStringArray(trimmed)
            if (parsed.isNotEmpty()) return parsed.joinToString(", ")
        }
        return trimmed
    }

    private fun parseStringArray(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val el = json.parseToJsonElement(raw) as? JsonArray ?: return emptyList()
            el.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    private fun BackupTableReader.rows(table: String, vararg wanted: String): List<Map<String, Any?>> {
        val available = columnNames(table)
        val present = wanted.filter { it in available }
        return if (present.isEmpty()) emptyList() else queryRows("SELECT ${present.joinToString(", ")} FROM $table")
    }

    private fun finishHistory(entries: Collection<WatchHistoryEntry>): List<WatchHistoryEntry> {
        val now = System.currentTimeMillis()
        return entries.map {
            it.copy(
                playCount = it.playCount.coerceAtLeast(1),
                lastPlayedTimestamp = if (it.lastPlayedTimestamp > 0L) it.lastPlayedTimestamp else now
            )
        }
    }

    private fun simpLinesToLrc(raw: String): String {
        val lines = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return raw
        val lrc = lines.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val start = (obj["startTimeMs"] as? JsonPrimitive)?.content?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val words = (obj["words"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            start to words
        }
        if (lrc.isEmpty()) return raw
        if (lrc.all { it.first == 0L }) return lrc.joinToString("\n") { it.second }
        return lrc.joinToString("\n") { (start, words) ->
            String.format(Locale.US, "[%02d:%02d.%02d]%s", start / 60_000L, start / 1000L % 60L, start % 1000L / 10L, words)
        }
    }

    private fun Map<String, Any?>.str(key: String): String? = this[key]?.toString()

    private fun Map<String, Any?>.long(key: String): Long? = when (val v = this[key]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }
}
