package com.example.tsuki.spotify

import com.example.tsuki.playlistimport.ImportedSong
import com.example.tsuki.playlistimport.SpotifyParsedResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

object SpotifyPublicEmbedClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val NEXT_DATA_REGEX = Regex(
        """<script\s+id="__NEXT_DATA__"\s+type="application/json"[^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val httpClient: OkHttpClient by lazy {
        com.example.tsuki.network.SharedHttpClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun resolveShortLink(url: String): String? = withContext(Dispatchers.IO) {
        var currentUrl = url.trim()
        var hops = 0
        val noRedirectClient = httpClient.newBuilder().followRedirects(false).build()
        while (hops < 5) {
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .build()
            val location = runCatching {
                noRedirectClient.newCall(req).execute().use { resp ->
                    if (resp.code in 300..399) resp.header("Location") else null
                }
            }.getOrNull()
            if (location.isNullOrBlank()) {
                return@withContext if (SpotifyUrlParser.parse(currentUrl) != null) currentUrl else null
            }
            val nextUrl = if (location.startsWith("/")) "https://open.spotify.com$location" else location
            if (SpotifyUrlParser.parse(nextUrl) != null) {
                return@withContext nextUrl
            }
            currentUrl = nextUrl
            hops++
        }
        null
    }

    suspend fun fetchPublicResource(resource: SpotifyResource): SpotifyParsedResult = withContext(Dispatchers.IO) {
        val embedUrl = "https://open.spotify.com/embed/${resource.type.pathSegment}/${resource.id}"
        val req = Request.Builder()
            .url(embedUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept-Language", "en-US,en;q=0.9,es;q=0.8")
            .build()
        val html = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} al leer enlace público de Spotify")
            }
            resp.body?.string().orEmpty()
        }
        parseEmbedHtml(html, resource.type)
            ?: throw IllegalStateException("No se encontraron pistas públicas en este enlace (puede ser privado)")
    }

    fun parseEmbedHtml(html: String, type: SpotifyResourceType): SpotifyParsedResult? {
        val match = NEXT_DATA_REGEX.find(html) ?: return null
        val payload = match.groupValues.getOrNull(1)?.trim().orEmpty()
        if (payload.isEmpty()) return null

        return runCatching {
            val root = json.parseToJsonElement(payload).jsonObject
            val entity = root["props"]?.jsonObject
                ?.get("pageProps")?.jsonObject
                ?.get("state")?.jsonObject
                ?.get("data")?.jsonObject
                ?.get("entity")?.jsonObject
                ?: return null

            val entityName = entity["name"]?.jsonPrimitive?.content
                ?.replace('\u00A0', ' ')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "Spotify Import"

            if (type == SpotifyResourceType.TRACK) {
                val artists = (entity["artists"] as? JsonArray)?.mapNotNull { elem ->
                    (elem as? JsonObject)?.get("name")?.jsonPrimitive?.content
                        ?.replace('\u00A0', ' ')
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                }.orEmpty()
                val durationMs = entity["duration"]?.jsonPrimitive?.intOrNull
                val song = ImportedSong(
                    title = entityName,
                    artists = artists,
                    album = null,
                    durationMs = durationMs
                )
                return SpotifyParsedResult(entityName, listOf(song))
            }

            val trackList = entity["trackList"] as? JsonArray ?: return null
            val songs = mutableListOf<ImportedSong>()
            val albumName = if (type == SpotifyResourceType.ALBUM) entityName else null
            for (elem in trackList) {
                val item = elem as? JsonObject ?: continue
                val title = item["title"]?.jsonPrimitive?.content
                    ?.replace('\u00A0', ' ')
                    ?.trim()
                    .orEmpty()
                if (title.isBlank()) continue
                val subtitle = item["subtitle"]?.jsonPrimitive?.content
                    ?.replace('\u00A0', ' ')
                    .orEmpty()
                val artists = subtitle.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val durationMs = item["duration"]?.jsonPrimitive?.intOrNull
                songs.add(
                    ImportedSong(
                        title = title,
                        artists = artists,
                        album = albumName,
                        durationMs = durationMs
                    )
                )
            }
            if (songs.isEmpty()) null else SpotifyParsedResult(entityName, songs)
        }.getOrNull()
    }
}
