package com.example.tsuki.spotify

import com.example.tsuki.playlistimport.ImportedSong
import com.example.tsuki.playlistimport.SpotifyParsedResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class SpotifyUserProfile(
    val id: String,
    val displayName: String,
    val imageUrl: String?
)

data class SpotifyRemotePlaylist(
    val id: String,
    val name: String,
    val description: String,
    val ownerName: String,
    val imageUrl: String?,
    val trackCount: Int,
    val isPublic: Boolean
)

data class SpotifyLinkFetchResult(
    val parsed: SpotifyParsedResult,
    val usedAuthenticatedApi: Boolean,
    val truncatedAtEmbedLimit: Boolean
)

object SpotifyApiClient {
    private const val GQL_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val API_BASE = "https://api.spotify.com/v1"
    private const val WEB_PLAYER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

    private val GQL_HASHES = mapOf(
        "profileAttributes" to "53bcb064f6cd18c23f752bc324a791194d20df612d8e1239c735144ab0399ced",
        "libraryV3" to "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3",
        "fetchPlaylist" to "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763",
        "fetchLibraryTracks" to "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
        "getAlbum" to "b9bfabef66ed756e5e13f68a942deb60bd4125ec1f1be8cc42769dc0259b4b10"
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient: OkHttpClient by lazy {
        com.example.tsuki.network.SharedHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    suspend fun getCurrentUser(accessToken: String): SpotifyUserProfile = withContext(Dispatchers.IO) {
        val gqlAttempt = runCatching {
            val root = rawGqlPost(accessToken, "profileAttributes", buildJsonObject {})
            parseGqlProfile(root)
        }
        gqlAttempt.getOrNull()?.let { return@withContext it }

        val restBody = rawRestGet("$API_BASE/me", accessToken)
        parseUserProfile(restBody)
    }

    suspend fun getAllUserPlaylists(
        authManager: SpotifyAuthManager,
        maxPages: Int = 20
    ): List<SpotifyRemotePlaylist> = withContext(Dispatchers.IO) {
        val all = mutableListOf<SpotifyRemotePlaylist>()
        var offset = 0
        var page = 0
        while (page < maxPages) {
            val vars = buildJsonObject {
                putJsonArray("filters") { add("Playlists") }
                put("order", null as String?)
                put("textFilter", "")
                putJsonArray("features") {
                    add("LIKED_SONGS")
                    add("YOUR_EPISODES_V2")
                    add("PRERELEASES")
                    add("EVENTS")
                }
                put("limit", 50)
                put("offset", offset)
                put("flatten", true)
                putJsonArray("expandedFolders") {}
                put("folderUri", null as String?)
                put("includeFoldersWhenFlattening", false)
            }
            val root = authorizedGqlPost(authManager, "libraryV3", vars)
            val rawCount = root.obj("data")?.obj("me")?.obj("libraryV3")?.arr("items")?.size ?: 0
            val (items, totalCount) = parseGqlLibraryPlaylists(root)
            all.addAll(items)
            if (rawCount == 0) break
            offset += rawCount
            if (offset >= totalCount) break
            page++
        }

        val unique = all.distinctBy { it.id }
        val sem = Semaphore(4)
        coroutineScope {
            unique.map { pl ->
                async {
                    if (pl.trackCount > 0) return@async pl
                    sem.withPermit {
                        val count = runCatching {
                            val vars = buildJsonObject {
                                put("uri", "spotify:playlist:${pl.id}")
                                put("offset", 0)
                                put("limit", 1)
                                put("enableWatchFeedEntrypoint", false)
                            }
                            val root = authorizedGqlPost(authManager, "fetchPlaylist", vars)
                            parseGqlPlaylistPage(root).third
                        }.getOrDefault(0)
                        if (count > 0) pl.copy(trackCount = count) else pl
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun getLikedSongs(
        authManager: SpotifyAuthManager,
        maxPages: Int = 100,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<ImportedSong> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<ImportedSong>()
        var offset = 0
        var page = 0
        while (page < maxPages) {
            val vars = buildJsonObject {
                put("offset", offset)
                put("limit", 50)
            }
            val root = authorizedGqlPost(authManager, "fetchLibraryTracks", vars)
            val (items, totalCount) = parseGqlLibraryTracks(root)
            songs.addAll(items)
            onProgress(songs.size, totalCount)
            if (items.isEmpty()) break
            offset += 50
            if (totalCount > 0 && offset >= totalCount) break
            page++
        }
        songs
    }

    suspend fun getPlaylistWithTracks(
        authManager: SpotifyAuthManager,
        playlistId: String,
        maxPages: Int = 50,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): SpotifyParsedResult = withContext(Dispatchers.IO) {
        val songs = mutableListOf<ImportedSong>()
        var playlistName = "Spotify Playlist"
        var offset = 0
        var page = 0
        while (page < maxPages) {
            val vars = buildJsonObject {
                put("uri", "spotify:playlist:$playlistId")
                put("offset", offset)
                put("limit", 100)
                put("enableWatchFeedEntrypoint", false)
            }
            val root = authorizedGqlPost(authManager, "fetchPlaylist", vars)
            val (name, items, totalCount) = parseGqlPlaylistPage(root)
            if (page == 0 && name.isNotBlank()) playlistName = name
            songs.addAll(items)
            onProgress(songs.size, totalCount)
            if (items.isEmpty()) break
            offset += 100
            if (totalCount > 0 && offset >= totalCount) break
            page++
        }
        SpotifyParsedResult(playlistName, songs)
    }

    suspend fun getAlbumWithTracks(
        authManager: SpotifyAuthManager,
        albumId: String,
        maxPages: Int = 20
    ): SpotifyParsedResult = withContext(Dispatchers.IO) {
        val songs = mutableListOf<ImportedSong>()
        var albumName = "Spotify Album"
        var offset = 0
        var page = 0
        while (page < maxPages) {
            val vars = buildJsonObject {
                put("uri", "spotify:album:$albumId")
                put("locale", "")
                put("offset", offset)
                put("limit", 50)
            }
            val root = authorizedGqlPost(authManager, "getAlbum", vars)
            val (name, items, totalCount) = parseGqlAlbumPage(root)
            if (page == 0 && name.isNotBlank()) albumName = name
            songs.addAll(items)
            if (items.isEmpty()) break
            offset += 50
            if (totalCount > 0 && offset >= totalCount) break
            page++
        }
        SpotifyParsedResult(albumName, songs)
    }

    suspend fun getTrack(
        authManager: SpotifyAuthManager,
        trackId: String
    ): SpotifyParsedResult = withContext(Dispatchers.IO) {
        val restAttempt = runCatching {
            val body = authorizedRestGet(authManager, "$API_BASE/tracks/$trackId")
            val song = parseSingleTrack(body)
                ?: throw IllegalStateException("No se pudo leer la canción")
            SpotifyParsedResult(song.title, listOf(song))
        }
        restAttempt.getOrNull()?.let { return@withContext it }
        SpotifyPublicEmbedClient.fetchPublicResource(SpotifyResource(SpotifyResourceType.TRACK, trackId))
    }

    suspend fun fetchByLink(
        rawInput: String,
        authManager: SpotifyAuthManager,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): SpotifyLinkFetchResult {
        val extracted = SpotifyUrlParser.extractUrlFromText(rawInput) ?: rawInput.trim()
        val resolvedUrl = if (SpotifyUrlParser.isShortSpotifyLink(extracted)) {
            SpotifyPublicEmbedClient.resolveShortLink(extracted) ?: extracted
        } else {
            extracted
        }
        val resource = SpotifyUrlParser.parse(resolvedUrl)
            ?: throw IllegalArgumentException("Enlace de Spotify no válido")

        val token = authManager.getValidAccessToken()
        if (!token.isNullOrBlank()) {
            val gqlAttempt = runCatching {
                when (resource.type) {
                    SpotifyResourceType.PLAYLIST -> getPlaylistWithTracks(authManager, resource.id, onProgress = onProgress)
                    SpotifyResourceType.ALBUM -> getAlbumWithTracks(authManager, resource.id)
                    SpotifyResourceType.TRACK -> getTrack(authManager, resource.id)
                }
            }
            gqlAttempt.getOrNull()?.let { parsed ->
                if (parsed.songs.isNotEmpty()) {
                    return SpotifyLinkFetchResult(
                        parsed = parsed,
                        usedAuthenticatedApi = true,
                        truncatedAtEmbedLimit = false
                    )
                }
            }
        }

        val embedParsed = SpotifyPublicEmbedClient.fetchPublicResource(resource)
        return SpotifyLinkFetchResult(
            parsed = embedParsed,
            usedAuthenticatedApi = false,
            truncatedAtEmbedLimit = resource.type == SpotifyResourceType.PLAYLIST && embedParsed.songs.size >= 100
        )
    }

    private suspend fun authorizedGqlPost(
        authManager: SpotifyAuthManager,
        operationName: String,
        variables: JsonObject
    ): JsonObject {
        var token = authManager.getValidAccessToken()
            ?: throw IllegalStateException("Sesión de Spotify no conectada o expirada")
        var retriedAuth = false
        var rateAttempt = 0
        val hash = GQL_HASHES[operationName]
            ?: throw IllegalArgumentException("Operación GQL desconocida: $operationName")
        val payload = buildJsonObject {
            put("variables", variables)
            put("operationName", operationName)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }.toString()

        while (true) {
            val req = Request.Builder()
                .url(GQL_URL)
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .header("Authorization", "Bearer $token")
                .header("User-Agent", WEB_PLAYER_UA)
                .header("app-platform", "WebPlayer")
                .header("Origin", "https://open.spotify.com")
                .header("Referer", "https://open.spotify.com/")
                .header("Accept", "application/json")
                .build()

            val (code, retryAfter, body) = httpClient.newCall(req).execute().use { resp ->
                Triple(resp.code, resp.header("Retry-After")?.toLongOrNull(), resp.body?.string().orEmpty())
            }

            if (code == 401 && !retriedAuth) {
                retriedAuth = true
                token = authManager.getValidAccessToken(forceRefresh = true)
                    ?: throw IllegalStateException("Sesión de Spotify expirada, inicia sesión de nuevo")
                continue
            }

            if (code == 429 && rateAttempt < 3) {
                rateAttempt++
                delay(((retryAfter ?: 2L).coerceIn(1L, 10L)) * 1000L)
                continue
            }

            if (code !in 200..299) {
                throw IllegalStateException("Spotify GQL HTTP $code: ${body.take(200)}")
            }

            val root = json.parseToJsonElement(body).jsonObject
            val errors = root["errors"] as? JsonArray
            if (errors != null && errors.isNotEmpty()) {
                val msg = (errors[0] as? JsonObject)?.get("message")?.jsonPrimitive?.content ?: "Error GraphQL"
                throw IllegalStateException("Spotify GraphQL: $msg")
            }
            return root
        }
    }

    private fun rawGqlPost(accessToken: String, operationName: String, variables: JsonObject): JsonObject {
        val hash = GQL_HASHES[operationName]
            ?: throw IllegalArgumentException("Operación GQL desconocida: $operationName")
        val payload = buildJsonObject {
            put("variables", variables)
            put("operationName", operationName)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }.toString()
        val req = Request.Builder()
            .url(GQL_URL)
            .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .header("Authorization", "Bearer $accessToken")
            .header("User-Agent", WEB_PLAYER_UA)
            .header("app-platform", "WebPlayer")
            .header("Origin", "https://open.spotify.com")
            .header("Referer", "https://open.spotify.com/")
            .header("Accept", "application/json")
            .build()
        val body = httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Spotify GQL HTTP ${resp.code}: $text")
            text
        }
        return json.parseToJsonElement(body).jsonObject
    }

    private suspend fun authorizedRestGet(authManager: SpotifyAuthManager, url: String): String {
        var token = authManager.getValidAccessToken()
            ?: throw IllegalStateException("Sesión de Spotify no conectada")
        var retriedAuth = false
        while (true) {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", WEB_PLAYER_UA)
                .header("app-platform", "WebPlayer")
                .header("Origin", "https://open.spotify.com")
                .header("Referer", "https://open.spotify.com/")
                .build()
            val (code, text) = httpClient.newCall(req).execute().use { resp ->
                Pair(resp.code, resp.body?.string().orEmpty())
            }
            if (code == 401 && !retriedAuth) {
                retriedAuth = true
                token = authManager.getValidAccessToken(forceRefresh = true)
                    ?: throw IllegalStateException("Sesión expirada")
                continue
            }
            if (code !in 200..299) throw IllegalStateException("Spotify REST HTTP $code")
            return text
        }
    }

    private fun rawRestGet(url: String, accessToken: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("User-Agent", WEB_PLAYER_UA)
            .header("app-platform", "WebPlayer")
            .header("Origin", "https://open.spotify.com")
            .header("Referer", "https://open.spotify.com/")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Spotify API HTTP ${resp.code}: $text")
            text
        }
    }

    fun parseGqlProfile(root: JsonObject): SpotifyUserProfile {
        val profile = root.obj("data")?.obj("me")?.obj("profile")
            ?: throw IllegalStateException("Respuesta profileAttributes inválida")
        val uri = profile.str("uri").orEmpty()
        val id = uri.substringAfterLast(":")
        val displayName = profile.str("name")?.takeIf { it.isNotBlank() } ?: id.ifBlank { "Spotify" }
        val imageUrl = profile.obj("avatar")?.arr("sources")?.firstOrNull()?.let { elem ->
            (elem as? JsonObject)?.str("url")
        }
        return SpotifyUserProfile(id = id, displayName = displayName, imageUrl = imageUrl)
    }

    fun parseGqlLibraryPlaylists(root: JsonObject): Pair<List<SpotifyRemotePlaylist>, Int> {
        val libraryData = root.obj("data")?.obj("me")?.obj("libraryV3")
            ?: throw IllegalStateException("Respuesta libraryV3 inválida")
        val totalCount = libraryData.int("totalCount") ?: 0
        val playlists = libraryData.arr("items")?.mapNotNull { elem ->
            val wrapper = (elem as? JsonObject)?.obj("item") ?: return@mapNotNull null
            if (wrapper.str("__typename") != "PlaylistResponseWrapper") return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            if (data.str("__typename") != "Playlist") return@mapNotNull null
            val playlistUri = wrapper.str("_uri") ?: return@mapNotNull null
            val playlistId = playlistUri.substringAfterLast(":")
            val name = data.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val ownerName = data.obj("ownerV2")?.obj("data")?.str("name").orEmpty()
            val imageUrl = data.obj("images")?.arr("items")?.firstOrNull()?.let { imgGroup ->
                (imgGroup as? JsonObject)?.arr("sources")?.firstOrNull()?.let { src ->
                    (src as? JsonObject)?.str("url")
                }
            }
            val trackCount = data.obj("content")?.int("totalCount")
                ?: data.obj("contents")?.int("totalCount")
                ?: data.obj("tracks")?.int("totalCount")
                ?: data.obj("tracksV2")?.int("totalCount")
                ?: data.int("totalCount")
                ?: data.int("trackCount")
                ?: 0
            SpotifyRemotePlaylist(
                id = playlistId,
                name = name,
                description = data.str("description").orEmpty(),
                ownerName = ownerName,
                imageUrl = imageUrl,
                trackCount = trackCount,
                isPublic = true
            )
        }.orEmpty()
        return Pair(playlists, totalCount)
    }

    fun parseGqlLibraryTracks(root: JsonObject): Pair<List<ImportedSong>, Int> {
        val tracksData = root.obj("data")?.obj("me")?.obj("library")?.obj("tracks")
            ?: throw IllegalStateException("Respuesta fetchLibraryTracks inválida")
        val totalCount = tracksData.int("totalCount") ?: 0
        val songs = tracksData.arr("items")?.mapNotNull { elem ->
            val wrapper = (elem as? JsonObject)?.obj("track") ?: return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            parseGqlTrackData(data)
        }.orEmpty()
        return Pair(songs, totalCount)
    }

    fun parseGqlPlaylistPage(root: JsonObject): Triple<String, List<ImportedSong>, Int> {
        val playlistObj = root.obj("data")?.obj("playlistV2")
            ?: throw IllegalStateException("Respuesta fetchPlaylist inválida")
        val name = playlistObj.str("name").orEmpty()
        val content = playlistObj.obj("content")
        val totalCount = content?.int("totalCount") ?: 0
        val songs = content?.arr("items")?.mapNotNull { elem ->
            val itemWrapper = (elem as? JsonObject)?.obj("itemV2") ?: return@mapNotNull null
            val itemData = itemWrapper.obj("data") ?: return@mapNotNull null
            parseGqlTrackData(itemData)
        }.orEmpty()
        return Triple(name, songs, totalCount)
    }

    fun parseGqlAlbumPage(root: JsonObject): Triple<String, List<ImportedSong>, Int> {
        val albumData = root.obj("data")?.obj("albumUnion")
            ?: throw IllegalStateException("Respuesta getAlbum inválida")
        val albumName = albumData.str("name").orEmpty()
        val tracksV2 = albumData.obj("tracksV2")
        val totalCount = tracksV2?.int("totalCount") ?: 0
        val songs = tracksV2?.arr("items")?.mapNotNull { elem ->
            val trackObj = (elem as? JsonObject)?.obj("track") ?: return@mapNotNull null
            parseGqlTrackData(trackObj, albumOverride = albumName.takeIf { it.isNotBlank() })
        }.orEmpty()
        return Triple(albumName, songs, totalCount)
    }

    private fun parseGqlTrackData(trackData: JsonObject, albumOverride: String? = null): ImportedSong? {
        val title = trackData.str("name")?.trim().orEmpty()
        if (title.isBlank()) return null
        val artists = trackData.obj("artists")?.arr("items")?.mapNotNull { elem ->
            (elem as? JsonObject)?.obj("profile")?.str("name")?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val album = albumOverride ?: trackData.obj("albumOfTrack")?.str("name")?.trim()?.takeIf { it.isNotBlank() }
        val durationMs = trackData.obj("trackDuration")?.int("totalMilliseconds")
            ?: trackData.obj("duration")?.int("totalMilliseconds")
            ?: trackData.int("durationMs")
            ?: trackData.int("duration_ms")
        return ImportedSong(
            title = title,
            artists = artists,
            album = album,
            durationMs = durationMs?.takeIf { it > 0 }
        )
    }

    fun parseUserProfile(jsonString: String): SpotifyUserProfile {
        val obj = json.parseToJsonElement(jsonString).jsonObject
        val id = obj.str("id").orEmpty()
        val displayName = obj.str("display_name")?.takeIf { it.isNotBlank() } ?: id.ifBlank { "Spotify" }
        val imageUrl = obj.arr("images")?.firstOrNull()?.let { elem ->
            (elem as? JsonObject)?.str("url")
        }
        return SpotifyUserProfile(id = id, displayName = displayName, imageUrl = imageUrl)
    }

    fun parseSingleTrack(jsonString: String): ImportedSong? {
        return runCatching {
            val obj = json.parseToJsonElement(jsonString).jsonObject
            val title = obj.str("name")?.trim().orEmpty()
            if (title.isBlank()) return@runCatching null
            val artists = obj.arr("artists")?.mapNotNull { elem ->
                (elem as? JsonObject)?.str("name")?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()
            val album = obj.obj("album")?.str("name")?.trim()?.takeIf { it.isNotBlank() }
            val durationMs = obj.int("duration_ms")
            ImportedSong(title = title, artists = artists, album = album, durationMs = durationMs)
        }.getOrNull()
    }

    private fun JsonObject.obj(key: String): JsonObject? =
        runCatching { this[key]?.takeIf { it !is JsonNull }?.jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content }.getOrNull()

    private fun JsonObject.int(key: String): Int? =
        runCatching { this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull }.getOrNull()

    private fun JsonObject.arr(key: String): JsonArray? =
        runCatching { this[key]?.takeIf { it !is JsonNull }?.jsonArray }.getOrNull()
}
