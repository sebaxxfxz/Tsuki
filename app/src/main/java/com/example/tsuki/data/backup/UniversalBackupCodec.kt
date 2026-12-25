package com.example.tsuki.data.backup

import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.data.local.TrackTagEntry
import com.example.tsuki.data.local.WatchHistoryEntry
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object UniversalBackupCodec {

    private const val MAX_EVENTS_PER_SPAN = 1000

    private val json = Json { ignoreUnknownKeys = true }

    fun validateZipEntryPath(entryName: String): Boolean {
        if (entryName.isBlank()) return false
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
        if (entryName.contains("..")) return false
        if (entryName.contains('\u0000')) return false
        return true
    }

    fun isZipMagic(header: ByteArray): Boolean =
        header.size >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            (header[2] == 0x03.toByte() || header[2] == 0x05.toByte())

    fun isGzipMagic(header: ByteArray): Boolean =
        header.size >= 2 && header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()

    fun looksLikeJsonObject(header: ByteArray): Boolean =
        header.firstOrNull { !it.toInt().toChar().isWhitespace() } == '{'.code.toByte()

    fun isSqliteMagic(header: ByteArray): Boolean {
        if (header.size < 16) return false
        val prefix = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        for (i in prefix.indices) {
            if (header[i] != prefix[i]) return false
        }
        return true
    }

    fun encodeTsukiJson(bundle: BackupBundle): String {
        val root = buildJsonObject {
            put("version", 2)
            put("exportedAt", bundle.exportedAt)
            put("playlists", buildJsonArray {
                bundle.playlists.forEach { playlist ->
                    add(buildJsonObject {
                        put("name", playlist.name)
                        put("tracks", buildJsonArray {
                            playlist.tracks.forEach { add(trackToJson(it)) }
                        })
                    })
                }
            })
            put("favorites", buildJsonArray {
                bundle.favorites.forEach { add(trackToJson(it)) }
            })
            put("watchHistory", buildJsonArray {
                bundle.watchHistory.forEach { entry ->
                    add(buildJsonObject {
                        put("videoId", entry.videoId)
                        put("title", entry.title)
                        put("artist", entry.artist)
                        put("thumbnailUrl", entry.artworkUrl ?: "")
                        put("isVideo", entry.isVideoItem)
                        put("playCount", entry.playCount)
                        put("lastPlayedAt", entry.lastPlayedTimestamp)
                        put("watchDurationMs", entry.watchDurationMs)
                    })
                }
            })
            put("playEvents", buildJsonArray {
                bundle.playEvents.forEach { ev ->
                    add(buildJsonObject {
                        put("videoId", ev.videoId)
                        put("title", ev.title)
                        put("artist", ev.artist)
                        put("thumbnailUrl", ev.artworkUrl ?: "")
                        put("timestamp", ev.timestamp)
                        put("playTimeMs", ev.playTimeMs)
                    })
                }
            })
            put("recognitionHistory", buildJsonArray {
                bundle.recognitions.forEach { entry ->
                    add(buildJsonObject {
                        put("title", entry.title)
                        put("artist", entry.artist)
                        put("album", entry.album ?: "")
                        put("coverUrl", entry.coverUrl ?: "")
                        put("shazamUrl", entry.shazamUrl ?: "")
                        put("createdAt", entry.createdAt)
                    })
                }
            })
            put("trackTags", buildJsonArray {
                bundle.trackTags.forEach { entry ->
                    add(buildJsonObject {
                        put("videoId", entry.videoId)
                        put("title", entry.title)
                        put("artist", entry.artist)
                        put("mood", entry.mood)
                        put("updatedAt", entry.updated)
                    })
                }
            })
            put("lyrics", buildJsonArray {
                bundle.lyrics.forEach { l ->
                    add(buildJsonObject {
                        put("videoId", l.videoId)
                        put("title", l.title)
                        put("artist", l.artist)
                        put("lyricsRaw", l.lyricsRaw)
                        put("source", l.source)
                        put("offsetMs", l.offsetMs)
                    })
                }
            })
            put("searchHistory", buildJsonArray {
                bundle.searchHistory.forEach { add(JsonPrimitive(it)) }
            })
            put("subscriptions", buildJsonArray {
                bundle.subscriptions.forEach { sub ->
                    add(buildJsonObject {
                        put("channelId", sub.channelId)
                        put("channelName", sub.channelName)
                        put("channelThumbnail", sub.channelThumbnail ?: "")
                    })
                }
            })
            bundle.settings?.let { put("settings", it) }
        }
        return json.encodeToString(JsonElement.serializer(), root)
    }

    fun parseJson(text: String): BackupBundle? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null

        if (root.optString("app") == "bitchord") {
            return parseBitChordJson(root)
        }

        if (root.containsKey("songs") && root["songs"] is JsonArray && root.containsKey("playlists")) {
            return parseSimpMusicJson(root)
        }

        if (root.containsKey("subscriptions") && !root.containsKey("playlists") && !root.containsKey("favorites")) {
            val subs = root.arr("subscriptions").mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj.optString("channelId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                BackupSubscription(
                    channelId = id,
                    channelName = obj.optString("channelName") ?: id,
                    channelThumbnail = obj.optString("channelThumbnail")?.takeIf { it.isNotBlank() }
                )
            }
            return BackupBundle(
                sourceFormat = BackupSourceFormat.TSUKI_MASTER_JSON,
                subscriptions = subs,
                settings = root["settings"] as? JsonObject
            )
        }

        val playlists = root.arr("playlists").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj.optString("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tracks = obj.arr("tracks").mapNotNull { jsonToTrack(it as? JsonObject) }
            BackupPlaylist(name = name, tracks = tracks)
        }

        val favorites = root.arr("favorites").mapNotNull { jsonToTrack(it as? JsonObject) }

        val watchHistory = root.arr("watchHistory").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val videoId = obj.optString("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            WatchHistoryEntry(
                videoId = videoId,
                title = obj.optString("title") ?: "Desconocido",
                artist = obj.optString("artist") ?: "Desconocido",
                artworkUrl = obj.optString("thumbnailUrl")?.takeIf { it.isNotBlank() },
                isVideoItem = obj.optBoolean("isVideo"),
                playCount = (obj.optLong("playCount") ?: 1L).toInt().coerceAtLeast(1),
                lastPlayedTimestamp = obj.optLong("lastPlayedAt") ?: System.currentTimeMillis(),
                watchDurationMs = obj.optLong("watchDurationMs") ?: 0L
            )
        }

        val playEvents = root.arr("playEvents").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val vid = obj.optString("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            BackupPlayEvent(
                videoId = vid,
                title = obj.optString("title") ?: vid,
                artist = obj.optString("artist") ?: "Desconocido",
                artworkUrl = obj.optString("thumbnailUrl")?.takeIf { it.isNotBlank() },
                timestamp = obj.optLong("timestamp") ?: System.currentTimeMillis(),
                playTimeMs = obj.optLong("playTimeMs") ?: 0L
            )
        }

        val recognitions = root.arr("recognitionHistory").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val title = obj.optString("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            RecognitionEntry(
                title = title,
                artist = obj.optString("artist") ?: "",
                album = obj.optString("album")?.takeIf { it.isNotBlank() },
                coverUrl = obj.optString("coverUrl")?.takeIf { it.isNotBlank() },
                shazamUrl = obj.optString("shazamUrl")?.takeIf { it.isNotBlank() },
                createdAt = obj.optLong("createdAt") ?: System.currentTimeMillis()
            )
        }

        val trackTags = root.arr("trackTags").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val vid = obj.optString("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val mood = obj.optString("mood")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TrackTagEntry(
                videoId = vid,
                title = obj.optString("title") ?: "",
                artist = obj.optString("artist") ?: "",
                mood = mood,
                updated = obj.optLong("updatedAt") ?: System.currentTimeMillis()
            )
        }

        val lyrics = root.arr("lyrics").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val vid = obj.optString("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val raw = obj.optString("lyricsRaw")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            BackupLyricsEntry(
                videoId = vid,
                title = obj.optString("title") ?: vid,
                artist = obj.optString("artist") ?: "Desconocido",
                lyricsRaw = raw,
                source = obj.optString("source") ?: "REMOTE",
                offsetMs = obj.optInt("offsetMs") ?: 0
            )
        }

        val searchHistory = root.arr("searchHistory").mapNotNull { el ->
            (el as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
        }

        val subs = root.arr("subscriptions").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.optString("channelId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            BackupSubscription(
                channelId = id,
                channelName = obj.optString("channelName") ?: id,
                channelThumbnail = obj.optString("channelThumbnail")?.takeIf { it.isNotBlank() }
            )
        }

        return BackupBundle(
            sourceFormat = BackupSourceFormat.TSUKI_JSON,
            exportedAt = root.optLong("exportedAt") ?: System.currentTimeMillis(),
            playlists = playlists,
            favorites = favorites,
            watchHistory = watchHistory,
            playEvents = playEvents,
            recognitions = recognitions,
            trackTags = trackTags,
            lyrics = lyrics,
            searchHistory = searchHistory,
            subscriptions = subs,
            settings = root["settings"] as? JsonObject
        )
    }

    private fun parseSimpMusicJson(root: JsonObject): BackupBundle {
        val songsById = LinkedHashMap<String, MediaTrack>()
        root.arr("songs").forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val vid = obj.optString("videoId")?.takeIf { it.isNotBlank() } ?: return@forEach
            val artists = when (val a = obj["artistName"]) {
                is JsonArray -> a.mapNotNull { (it as? JsonPrimitive)?.content }.joinToString(", ")
                is JsonPrimitive -> a.content
                else -> ""
            }.ifBlank { "Desconocido" }
            val durSec = obj.optLong("durationSeconds") ?: 0L
            val isVid = obj.optString("videoType")?.contains("VIDEO", ignoreCase = true) == true
            songsById[vid] = MediaTrack(
                id = vid,
                videoId = vid.takeIf { it.length == 11 },
                title = obj.optString("title") ?: vid,
                artist = artists,
                album = obj.optString("albumName").orEmpty(),
                durationMs = durSec * 1000L,
                artworkUrl = obj.optString("thumbnails")?.takeIf { it.isNotBlank() },
                isVideoItem = isVid,
                mediaType = if (isVid) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO
            )
        }

        val playlists = root.arr("playlists").mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val title = obj.optString("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tracks = obj.arr("videoIds").mapNotNull { idEl ->
                val id = (idEl as? JsonPrimitive)?.content ?: return@mapNotNull null
                songsById[id] ?: MediaTrack(id = id, videoId = id.takeIf { it.length == 11 }, title = id, artist = "Desconocido")
            }
            if (tracks.isEmpty()) null else BackupPlaylist(name = title, tracks = tracks)
        }

        return BackupBundle(
            sourceFormat = BackupSourceFormat.SIMPMUSIC_JSON,
            playlists = playlists
        )
    }

    private fun parseBitChordJson(root: JsonObject): BackupBundle {
        val exportedAt = parseDateMs("yyyy-MM-dd'T'HH:mm:ss", root.optString("exportedAt"), TimeZone.getTimeZone("UTC"))
            ?: System.currentTimeMillis()
        val history = LinkedHashMap<String, WatchHistoryEntry>()
        val playEvents = ArrayList<BackupPlayEvent>()

        root.arr("listening").forEach { bucket ->
            (bucket as? JsonObject)?.arr("tracks")?.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj.optString("id")?.takeIf { it.isNotBlank() } ?: return@forEach
                val ms = (obj.optLong("ms") ?: 0L).coerceAtLeast(0L)
                val plays = (obj.optInt("plays") ?: 0).coerceAtLeast(0)
                val last = (obj.optLong("last") ?: 0L).coerceAtLeast(0L)
                val prev = history[id]
                val entry = WatchHistoryEntry(
                    videoId = id,
                    title = obj.optString("title").orEmpty().ifBlank { prev?.title ?: id },
                    artist = obj.optString("artist").orEmpty().ifBlank { prev?.artist ?: "Desconocido" },
                    artworkUrl = obj.optString("art")?.takeIf { it.isNotBlank() } ?: prev?.artworkUrl,
                    isVideoItem = false,
                    playCount = (prev?.playCount ?: 0) + plays,
                    lastPlayedTimestamp = maxOf(prev?.lastPlayedTimestamp ?: 0L, last),
                    watchDurationMs = (prev?.watchDurationMs ?: 0L) + ms
                )
                history[id] = entry
                if (obj.optBoolean("podcast")) return@forEach

                var pendingMs = ms
                var pendingPlays = plays
                (obj["days"] as? JsonObject)?.forEach { (date, value) ->
                    val day = value as? JsonObject ?: return@forEach
                    val start = parseDateMs("yyyy-MM-dd", date, TimeZone.getDefault()) ?: return@forEach
                    val dayMs = (day.optLong("ms") ?: 0L).coerceIn(0L, pendingMs)
                    val dayPlays = (day.optInt("plays") ?: 0).coerceIn(0, pendingPlays)
                    playEvents.addAll(spreadPlays(entry, start, dayMs, dayPlays))
                    pendingMs -= dayMs
                    pendingPlays -= dayPlays
                }
                if (last > 0L) {
                    playEvents.addAll(spreadPlays(entry, (last - pendingMs).coerceAtLeast(0L), pendingMs, pendingPlays))
                }
            }
        }

        val searches = ((root["settings"] as? JsonObject)?.get("search_history") as? JsonObject)
            ?.optString("value")
            ?.let { raw -> runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonArray }
            .orEmpty()
            .mapNotNull { (it as? JsonObject)?.optString("title")?.takeIf { title -> title.isNotBlank() } }

        return BackupBundle(
            sourceFormat = BackupSourceFormat.BITCHORD,
            exportedAt = exportedAt,
            watchHistory = history.values.map {
                it.copy(
                    playCount = it.playCount.coerceAtLeast(1),
                    lastPlayedTimestamp = if (it.lastPlayedTimestamp > 0L) it.lastPlayedTimestamp else exportedAt
                )
            },
            playEvents = playEvents,
            searchHistory = searches.distinct()
        )
    }

    private fun spreadPlays(entry: WatchHistoryEntry, startMs: Long, totalMs: Long, plays: Int): List<BackupPlayEvent> {
        if (totalMs <= 0L) return emptyList()
        val count = plays.coerceIn(1, MAX_EVENTS_PER_SPAN)
        val average = totalMs / count
        if (average <= 0L) return emptyList()
        return List(count) { index ->
            BackupPlayEvent(
                videoId = entry.videoId,
                title = entry.title,
                artist = entry.artist,
                artworkUrl = entry.artworkUrl,
                timestamp = startMs + index * average,
                playTimeMs = average
            )
        }
    }

    private fun parseDateMs(pattern: String, text: String?, zone: TimeZone): Long? {
        if (text == null) return null
        val format = SimpleDateFormat(pattern, Locale.US).apply { timeZone = zone }
        return format.parse(text, ParsePosition(0))?.time
    }

    private fun trackToJson(track: MediaTrack): JsonObject = buildJsonObject {
        put("videoId", track.videoId ?: track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("album", track.album)
        put("thumbnailUrl", track.artworkUrl ?: "")
        put("durationMs", track.durationMs)
        put("isVideo", track.isVideoItem)
    }

    private fun jsonToTrack(obj: JsonObject?): MediaTrack? {
        if (obj == null) return null
        val videoId = obj.optString("videoId") ?: obj.optString("id") ?: return null
        if (videoId.isBlank()) return null
        val isVideo = obj.optBoolean("isVideo")
        return MediaTrack(
            id = videoId,
            videoId = videoId.takeIf { it.length == 11 },
            title = obj.optString("title") ?: "Desconocido",
            artist = obj.optString("artist") ?: "Desconocido",
            album = obj.optString("album") ?: "",
            artworkUrl = (obj.optString("thumbnailUrl") ?: obj.optString("artworkUrl"))?.takeIf { it.isNotBlank() },
            durationMs = obj.optLong("durationMs") ?: 0L,
            isVideoItem = isVideo,
            mediaType = if (isVideo) MediaType.STREAM_VIDEO else MediaType.STREAM_AUDIO
        )
    }

    private fun JsonObject.arr(key: String): JsonArray = (this[key] as? JsonArray) ?: JsonArray(emptyList())

    private fun JsonObject.optString(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        return if (p is JsonNull) null else p.content
    }

    private fun JsonObject.optLong(key: String): Long? {
        val p = this[key] as? JsonPrimitive ?: return null
        return if (p is JsonNull) null else p.longOrNull
    }

    private fun JsonObject.optInt(key: String): Int? {
        val p = this[key] as? JsonPrimitive ?: return null
        return if (p is JsonNull) null else p.intOrNull
    }

    private fun JsonObject.optBoolean(key: String): Boolean {
        val p = this[key] as? JsonPrimitive ?: return false
        return if (p is JsonNull) false else p.booleanOrNull ?: false
    }
}
