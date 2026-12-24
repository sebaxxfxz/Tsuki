package com.example.tsuki.ui.player.canvas

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object AppleMusicCanvas : AppleCanvasGateway {

    private const val BASE_URL = "https://amp-api.music.apple.com"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    internal val httpClient by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 25_000
                socketTimeoutMillis = 25_000
            }
            expectSuccess = false
        }
    }

    override suspend fun fetchByAlbum(
        album: String,
        artist: String,
        storefront: String
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        searchAndFetchMotion(
            term = album,
            artist = artist,
            album = album,
            storefront = storefront,
            type = "albums",
            durationMs = null
        )
    }

    override suspend fun fetchBySong(
        song: String,
        artist: String,
        album: String?,
        storefront: String,
        durationMs: Long?
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        searchAndFetchMotion(
            term = song,
            artist = artist,
            album = album,
            storefront = storefront,
            type = "songs",
            durationMs = durationMs
        )
    }

    internal suspend fun executeAmpGet(
        url: String,
        configure: HttpRequestBuilder.() -> Unit
    ): HttpResponse? {
        val token = AppleMusicTokenStore.getToken()
        val firstResponse = httpClient.get(url) {
            header("Authorization", "Bearer $token")
            header("Origin", "https://music.apple.com")
            header("Referer", "https://music.apple.com/")
            header("User-Agent", USER_AGENT)
            configure()
        }
        if (firstResponse.status != HttpStatusCode.Unauthorized) {
            return firstResponse
        }
        AppleMusicTokenStore.invalidate()
        val refreshedToken = AppleMusicTokenStore.getToken(forceRefresh = true)
        return httpClient.get(url) {
            header("Authorization", "Bearer $refreshedToken")
            header("Origin", "https://music.apple.com")
            header("Referer", "https://music.apple.com/")
            header("User-Agent", USER_AGENT)
            configure()
        }
    }

    private suspend fun searchAndFetchMotion(
        term: String,
        artist: String,
        album: String?,
        storefront: String,
        type: String,
        durationMs: Long?
    ): CanvasArtwork? {
        return runCatching {
            var query = if (term.contains(artist, ignoreCase = true)) term else "$artist $term"
            if (!album.isNullOrBlank() && !query.contains(album, ignoreCase = true)) {
                query = "$query $album"
            }

            val response = executeAmpGet("$BASE_URL/v1/catalog/$storefront/search") {
                parameter("term", query)
                parameter("types", type)
                parameter("limit", "10")
                parameter("extend", "editorialVideo")
                parameter("include", "albums")
            } ?: return@runCatching null

            if (response.status.value !in 200..299) return@runCatching null

            val root = parseObject(response.bodyAsText()) ?: return@runCatching null
            val results = root["results"]?.jsonObject?.get(type)?.jsonObject?.get("data")?.jsonArray
                ?: return@runCatching null

            val isAlbumSearch = type == "albums"
            val winners = AppleEditorialParser.rankSearchResults(
                results = results,
                term = term,
                artist = artist,
                album = album,
                isAlbumSearch = isAlbumSearch,
                durationMs = durationMs
            )

            for (obj in winners) {
                val attributes = obj["attributes"]?.jsonObject ?: continue
                val resultArtistName = attributes["artistName"]?.jsonPrimitive?.contentOrNull ?: ""
                val resultName = attributes["name"]?.jsonPrimitive?.contentOrNull ?: continue
                val albumId = AppleEditorialParser.extractAlbumId(obj, attributes)
                if (albumId == null || albumId.startsWith("pl.")) continue

                val editorialVideo = AppleEditorialParser.editorialVideoOf(obj, attributes)
                if (editorialVideo != null) {
                    val urls = AppleEditorialParser.extractEditorialVideoUrls(editorialVideo)
                    if (!urls.first.isNullOrBlank() || !urls.second.isNullOrBlank()) {
                        return@runCatching CanvasArtwork(
                            name = resultName,
                            artist = resultArtistName,
                            albumId = albumId,
                            albumName = if (isAlbumSearch) {
                                resultName
                            } else {
                                AppleEditorialParser.albumNameOf(obj, attributes)
                            },
                            animated = urls.first,
                            animatedVertical = urls.second
                        )
                    }
                }

                val fetched = fetchAlbumMotion(
                    albumId = albumId,
                    storefront = storefront,
                    fallbackArtist = resultArtistName,
                    titleOverride = if (isAlbumSearch) null else resultName,
                    artistOverride = if (isAlbumSearch) null else resultArtistName,
                    allowedQuery = listOfNotNull(term, album).joinToString(" ")
                )
                if (fetched != null) return@runCatching fetched
            }
            null
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w("AppleMusicCanvas", "search failed: ${it.message}")
        }.getOrNull()
    }

    internal suspend fun fetchAlbumName(albumId: String, storefront: String): String? {
        if (albumId.isBlank()) return null
        val response = executeAmpGet("$BASE_URL/v1/catalog/$storefront/albums/$albumId") {} ?: return null
        if (response.status.value !in 200..299) return null
        val album = parseObject(response.bodyAsText())?.get("data")?.jsonArray?.firstOrNull()?.jsonObject
        return album?.get("attributes")?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
    }

    private suspend fun fetchAlbumMotion(
        albumId: String,
        storefront: String,
        fallbackArtist: String?,
        titleOverride: String?,
        artistOverride: String?,
        allowedQuery: String
    ): CanvasArtwork? {
        if (albumId.startsWith("pl.")) return null
        return runCatching {
            val response = executeAmpGet("$BASE_URL/v1/catalog/$storefront/albums/$albumId") {
                parameter("extend", "editorialVideo")
                parameter("include", "tracks")
                parameter("platform", "web")
            } ?: return@runCatching null

            if (response.status.value !in 200..299) return@runCatching null

            val root = parseObject(response.bodyAsText()) ?: return@runCatching null
            val albumObj = root["data"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
            val attributes = albumObj["attributes"]?.jsonObject ?: return@runCatching null
            val albumName = attributes["name"]?.jsonPrimitive?.contentOrNull ?: ""
            val artistName = attributes["artistName"]?.jsonPrimitive?.contentOrNull ?: fallbackArtist

            if (AppleEditorialParser.isBlacklistedTitle(albumName, allowedQuery)) {
                return@runCatching null
            }

            val editorialVideo = attributes["editorialVideo"]?.jsonObject ?: return@runCatching null
            val urls = AppleEditorialParser.extractEditorialVideoUrls(editorialVideo)
            if (urls.first.isNullOrBlank() && urls.second.isNullOrBlank()) {
                return@runCatching null
            }

            CanvasArtwork(
                name = titleOverride ?: albumName,
                artist = artistOverride ?: artistName ?: "",
                albumId = albumId,
                albumName = albumName,
                animated = urls.first,
                animatedVertical = urls.second
            )
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w("AppleMusicCanvas", "album fetch failed: ${it.message}")
        }.getOrNull()
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { json.decodeFromString<JsonObject>(text) }.getOrNull()
}

object ProxyCanvasClient : ProxyCanvasGateway {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetchBySong(
        song: String,
        artist: String,
        storefront: String,
        durationMs: Long?
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        runCatching {
            val response = AppleMusicCanvas.httpClient.get("https://artwork.boidu.dev/") {
                parameter("s", song)
                parameter("a", artist)
                parameter("storefront", storefront)
                header("Accept", "application/json")
            }
            if (response.status.value !in 200..299) return@runCatching null
            val root = runCatching {
                json.decodeFromString<JsonObject>(response.bodyAsText())
            }.getOrNull() ?: return@runCatching null

            val artwork = ProxyArtworkParser.parse(root) ?: return@runCatching null
            if (artwork.albumName != null) return@runCatching artwork
            val albumName = AppleMusicCanvas.fetchAlbumName(artwork.albumId, storefront)
                ?: return@runCatching null
            artwork.copy(albumName = albumName)
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w("ProxyCanvasClient", "proxy failed: ${it.message}")
        }.getOrNull()
    }
}
