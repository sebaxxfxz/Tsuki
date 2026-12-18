package com.example.tsuki.playlistimport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

data class SpotifyParsedResult(
    val playlistName: String,
    val songs: List<ImportedSong>
)

object SpotifyPlaylistParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun JsonElement?.asNonBlankString(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

    private fun JsonElement?.asIntOrNull(): Int? =
        (this as? JsonPrimitive)?.intOrNull

    private fun JsonElement?.asDoubleOrNull(): Double? =
        (this as? JsonPrimitive)?.doubleOrNull

    fun parse(jsonContent: String, defaultName: String = "Spotify Playlist"): SpotifyParsedResult {
        val trimmed = jsonContent.trim()
        if (trimmed.isEmpty()) return SpotifyParsedResult(defaultName, emptyList())

        return runCatching {
            val root = json.parseToJsonElement(trimmed)
            when (root) {
                is JsonArray -> {
                    val songs = parseSongArray(root)
                    SpotifyParsedResult(defaultName, songs)
                }
                is JsonObject -> {

                    val playlistsArr = root["playlists"] as? JsonArray
                    if (playlistsArr != null && playlistsArr.isNotEmpty()) {
                        val firstPl = playlistsArr[0].jsonObject
                        val name = firstPl["name"].asNonBlankString() ?: defaultName
                        val items = (firstPl["items"] as? JsonArray) ?: JsonArray(emptyList())
                        val songs = parseOfficialPlaylistItems(items)
                        return@runCatching SpotifyParsedResult(name, songs)
                    }


                    val name = root["name"].asNonBlankString()
                        ?: root["title"].asNonBlankString() ?: defaultName
                    val tracksObj = root["tracks"] as? JsonObject
                    val items = (tracksObj?.get("items") as? JsonArray)
                        ?: (root["items"] as? JsonArray)
                        ?: (root["tracks"] as? JsonArray)
                        ?: (root["songs"] as? JsonArray)
                        ?: (root["data"] as? JsonArray)
                        ?: JsonArray(emptyList())

                    var songs = parseWebPlaylistItems(items)
                    if (songs.isEmpty() && items.size == 0) {
                        val singleTrack = root["track"] as? JsonObject
                        if (singleTrack != null) songs = parseWebPlaylistItems(JsonArray(listOf(singleTrack)))
                    }
                    if (songs.isEmpty()) {
                        val generic = parseGenericJsonArray(root)
                        if (generic.isNotEmpty()) songs = generic
                    }
                    SpotifyParsedResult(name, songs)
                }
                else -> SpotifyParsedResult(defaultName, emptyList())
            }
        }.getOrElse {
            SpotifyParsedResult(defaultName, emptyList())
        }
    }

    private fun parseGenericJsonArray(root: JsonObject): List<ImportedSong> {
        val candidates = listOfNotNull(
            root["songs"] as? JsonArray,
            root["data"] as? JsonArray,
            root["tracks"] as? JsonArray,
            root["items"] as? JsonArray
        ).firstOrNull() ?: return emptyList()
        return parseSongArray(candidates)
    }

    private fun parseSongArray(array: JsonArray): List<ImportedSong> {
        val songs = mutableListOf<ImportedSong>()
        for (elem in array) {
            val item = elem as? JsonObject ?: continue
            val trackObj = (item["track"] as? JsonObject) ?: item
            val title = trackObj["Track Name"].asNonBlankString()
                ?: trackObj["trackName"].asNonBlankString()
                ?: item["track"].asNonBlankString()
                ?: trackObj["name"].asNonBlankString()
                ?: trackObj["title"].asNonBlankString()
                ?: trackObj["song"].asNonBlankString()
                ?: ""

            if (title.isBlank()) continue

            val artistsArray = (trackObj["artists"] as? JsonArray)?.mapNotNull {
                (it as? JsonObject)?.get("name").asNonBlankString()
                    ?: it.asNonBlankString()
            }

            val artists = if (!artistsArray.isNullOrEmpty()) {
                artistsArray
            } else {
                val artistStr = trackObj["Artist Name(s)"].asNonBlankString()
                    ?: trackObj["artistName"].asNonBlankString()
                    ?: (trackObj["artist"] as? JsonObject)?.get("name").asNonBlankString()
                    ?: trackObj["artist"].asNonBlankString()
                    ?: ""
                if (artistStr.isNotBlank()) {
                    artistStr.split(",", ";", "|").map { it.trim() }.filter { it.isNotEmpty() }
                } else emptyList()
            }

            val album = trackObj["Album Name"].asNonBlankString()
                ?: trackObj["albumName"].asNonBlankString()
                ?: (trackObj["album"] as? JsonObject)?.get("name").asNonBlankString()
                ?: trackObj["album"].asNonBlankString()

            val durationMs = trackObj["Duration (ms)"].asIntOrNull()
                ?: trackObj["duration_ms"].asIntOrNull()
                ?: trackObj["msPlayed"].asIntOrNull()
                ?: trackObj["duration"].asDoubleOrNull()?.let { (it * 1000).toInt() }

            songs.add(ImportedSong(title = title.trim(), artists = artists, album = album, durationMs = durationMs))
        }
        return songs
    }

    private fun parseOfficialPlaylistItems(items: JsonArray): List<ImportedSong> {
        val songs = mutableListOf<ImportedSong>()
        for (elem in items) {
            val item = elem as? JsonObject ?: continue
            val trackObj = (item["track"] as? JsonObject) ?: item
            val title = trackObj["trackName"].asNonBlankString()
                ?: trackObj["name"].asNonBlankString()
                ?: ""
            if (title.isBlank()) continue

            val artistsArray = (trackObj["artists"] as? JsonArray)?.mapNotNull {
                (it as? JsonObject)?.get("name").asNonBlankString()
                    ?: it.asNonBlankString()
            }

            val artists = if (!artistsArray.isNullOrEmpty()) {
                artistsArray
            } else {
                val artistStr = trackObj["artistName"].asNonBlankString()
                    ?: (trackObj["artist"] as? JsonObject)?.get("name").asNonBlankString()
                    ?: trackObj["artist"].asNonBlankString()
                    ?: ""
                if (artistStr.isNotBlank()) {
                    artistStr.split(";", "|").map { it.trim() }.filter { it.isNotEmpty() }
                } else emptyList()
            }

            val album = trackObj["albumName"].asNonBlankString()
                ?: (trackObj["album"] as? JsonObject)?.get("name").asNonBlankString()
                ?: trackObj["album"].asNonBlankString()

            songs.add(ImportedSong(title = title.trim(), artists = artists, album = album))
        }
        return songs
    }

    private fun parseWebPlaylistItems(items: JsonArray): List<ImportedSong> {
        val songs = mutableListOf<ImportedSong>()
        for (elem in items) {
            val item = elem as? JsonObject ?: continue
            val trackObj = (item["track"] as? JsonObject) ?: item
            val title = trackObj["name"].asNonBlankString()
                ?: trackObj["title"].asNonBlankString()
                ?: ""
            if (title.isBlank()) continue

            val artistsList = mutableListOf<String>()
            val artistsArr = trackObj["artists"] as? JsonArray
            if (artistsArr != null) {
                for (aElem in artistsArr) {
                    val aObj = aElem as? JsonObject
                    val aName = aObj?.get("name").asNonBlankString()
                    if (!aName.isNullOrEmpty()) artistsList.add(aName)
                }
            } else {
                val aStr = (trackObj["artist"] as? JsonObject)?.get("name").asNonBlankString()
                    ?: trackObj["artist"].asNonBlankString()
                if (!aStr.isNullOrEmpty()) artistsList.add(aStr)
            }

            val albumObj = trackObj["album"] as? JsonObject
            val album = albumObj?.get("name").asNonBlankString()
                ?: trackObj["album"].asNonBlankString()

            val durationMs = trackObj["duration_ms"].asIntOrNull()

            songs.add(ImportedSong(title = title.trim(), artists = artistsList, album = album, durationMs = durationMs))
        }
        return songs
    }
}
