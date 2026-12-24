package com.example.tsuki.ui.player.canvas

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.Locale

object TidalCanvasClient : TidalCanvasGateway {

    private const val BASE_URL = "https://api.tidal.com/v1/search"
    private const val TIDAL_TOKEN = "vNVdglQOjFJJGG2U"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 20_000
            }
            expectSuccess = false
        }
    }

    private val countryCode: String
        get() {
            val country = Locale.getDefault().country
            return if (country.length == 2) country.uppercase(Locale.ROOT) else "US"
        }

    override suspend fun fetchBySong(
        song: String,
        artist: String,
        album: String?,
        durationMs: Long?
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        val query = buildString {
            if (!album.isNullOrBlank()) {
                append(album)
                append(' ')
            }
            if (!song.contains(artist, ignoreCase = true)) {
                append(artist)
                append(' ')
            }
            append(song)
        }.trim()

        searchOnTidal(
            query = query,
            types = "TRACKS",
            songValidation = song,
            artistValidation = artist,
            albumValidation = null,
            durationMs = durationMs,
            albumHint = album
        )
    }

    override suspend fun fetchByAlbum(
        album: String,
        artist: String
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        val query = if (album.contains(artist, ignoreCase = true)) album else "$artist $album"
        searchOnTidal(
            query = query,
            types = "ALBUMS",
            songValidation = null,
            artistValidation = artist,
            albumValidation = album
        )
    }

    private suspend fun searchOnTidal(
        query: String,
        types: String,
        songValidation: String?,
        artistValidation: String?,
        albumValidation: String?,
        durationMs: Long? = null,
        albumHint: String? = null
    ): CanvasArtwork? {
        return runCatching {
            val response = httpClient.get(BASE_URL) {
                header("X-Tidal-Token", TIDAL_TOKEN)
                parameter("query", query)
                parameter("limit", "10")
                parameter("types", types)
                parameter("countryCode", countryCode)
            }
            if (response.status.value !in 200..299) return@runCatching null
            val root = json.decodeFromString<JsonObject>(response.bodyAsText())
            TidalArtworkParser.parseSearchResponse(
                root = root,
                types = types,
                songValidation = songValidation,
                artistValidation = artistValidation,
                albumValidation = albumValidation,
                durationMs = durationMs,
                albumHint = albumHint
            )
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w("TidalCanvasClient", "tidal search failed: ${it.message}")
        }.getOrNull()
    }
}
