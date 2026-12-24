package com.example.tsuki.ui.player.canvas

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ArtistEditorialMedia(
    val logoUrl: String?,
    val logoAspectRatio: Float?,
    val motionVideoUrl: String?,
    val motionFallbackUrl: String?,
    val heroImageUrl: String?,
    val accentColorHex: String?
)

private val artistMotionKeys = listOf(
    "motionArtistSquare1x1",
    "motionArtistFullscreen16x9",
    "motionArtistWide16x9"
)

private val jpgSuffixRegex = Regex("\\.jpe?g$")
private val flatBackgrounds = setOf("ffffff", "000000")

private fun JsonObject.text(key: String): String? =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun String.fillArtworkTemplate(width: Int, height: Int, format: String): String =
    replace("{w}", width.toString()).replace("{h}", height.toString()).replace("{f}", format)

fun parseArtistEditorialJson(attributes: JsonObject): ArtistEditorialMedia {
    val artwork = attributes["editorialArtwork"] as? JsonObject
    val logo = artwork?.get("musicContentColorLogoTrimmed") as? JsonObject
    val logoWidth = (logo?.get("width") as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull ?: 0
    val logoHeight = (logo?.get("height") as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull ?: 0
    val hero = (artwork?.get("subscriptionHero") as? JsonObject)?.text("url")
        ?: (artwork?.get("bannerUber") as? JsonObject)?.text("url")

    val video = attributes["editorialVideo"] as? JsonObject
    val preferred = artistMotionKeys.mapNotNull { (video?.get(it) as? JsonObject)?.text("video") }.distinct()
    val generic = if (preferred.isEmpty() && video != null) {
        AppleEditorialParser.extractEditorialVideoUrls(video)
    } else {
        null
    }

    return ArtistEditorialMedia(
        logoUrl = logo?.text("url")?.fillArtworkTemplate(800, 400, "png")?.replace(jpgSuffixRegex, ".png"),
        logoAspectRatio = if (logoWidth > 0 && logoHeight > 0) logoWidth.toFloat() / logoHeight else null,
        motionVideoUrl = preferred.getOrNull(0) ?: generic?.first,
        motionFallbackUrl = preferred.getOrNull(1) ?: generic?.second,
        heroImageUrl = hero?.fillArtworkTemplate(1080, 1080, "webp"),
        accentColorHex = attributes.text("keyColor")
            ?: logo?.text("bgColor")?.takeUnless { it.lowercase(Locale.ROOT) in flatBackgrounds }
    )
}

object ArtistEditorialFetcher {

    private const val BASE_URL = "https://amp-api.music.apple.com"
    private const val PREFS = "artist_editorial_cache"
    private const val TTL_MS = 7L * 24L * 60L * 60L * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val memory = ConcurrentHashMap<String, Pair<Long, ArtistEditorialMedia>>()
    private val empty = ArtistEditorialMedia(null, null, null, null, null, null)

    suspend fun fetch(context: Context, artistName: String): ArtistEditorialMedia? = withContext(Dispatchers.IO) {
        val key = CanvasIdentityMatcher.normalize(artistName)
        if (key.isBlank()) return@withContext null
        val now = System.currentTimeMillis()
        memory[key]?.let { (savedAt, media) -> if (now - savedAt < TTL_MS) return@withContext media }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(key, null)?.let { decode(it) }?.let { entry ->
            if (now - entry.first < TTL_MS) {
                memory[key] = entry
                return@withContext entry.second
            }
        }
        val media = try {
            fetchRemote(artistName, key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ArtistEditorial", "fetch failed: ${e.message}")
            null
        } ?: return@withContext null
        memory[key] = now to media
        prefs.edit().putString(key, encode(now, media)).apply()
        media
    }

    private suspend fun fetchRemote(artistName: String, key: String): ArtistEditorialMedia? {
        val local = Locale.getDefault().country.lowercase(Locale.ROOT).takeIf { it.length == 2 }
        for (storefront in listOfNotNull(local, "us").distinct()) {
            val search = getJson("$BASE_URL/v1/catalog/$storefront/search") {
                parameter("term", artistName)
                parameter("types", "artists")
                parameter("limit", "5")
            } ?: return null
            val id = search["results"]?.jsonObject?.get("artists")?.jsonObject?.get("data")?.jsonArray
                ?.map { it.jsonObject }
                ?.firstOrNull { item ->
                    val name = (item["attributes"] as? JsonObject)?.text("name")
                    name != null && CanvasIdentityMatcher.normalize(name) == key
                }
                ?.text("id")
                ?: continue
            val detail = getJson("$BASE_URL/v1/catalog/$storefront/artists/$id") {
                parameter("extend", "editorialArtwork,editorialVideo")
            } ?: return null
            val attributes = detail["data"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("attributes")?.jsonObject ?: return null
            return parseArtistEditorialJson(attributes)
        }
        return empty
    }

    private suspend fun getJson(
        url: String,
        configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit
    ): JsonObject? {
        val response = AppleMusicCanvas.executeAmpGet(url, configure) ?: return null
        if (response.status.value !in 200..299) return null
        return json.parseToJsonElement(response.bodyAsText()) as? JsonObject
    }

    private fun encode(savedAt: Long, media: ArtistEditorialMedia): String = buildJsonObject {
        put("savedAt", savedAt)
        put("logoUrl", media.logoUrl)
        put("logoAspectRatio", media.logoAspectRatio)
        put("motionVideoUrl", media.motionVideoUrl)
        put("motionFallbackUrl", media.motionFallbackUrl)
        put("heroImageUrl", media.heroImageUrl)
        put("accentColorHex", media.accentColorHex)
    }.toString()

    private fun decode(raw: String): Pair<Long, ArtistEditorialMedia>? = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        val savedAt = root["savedAt"]?.jsonPrimitive?.longOrNull ?: return null
        savedAt to ArtistEditorialMedia(
            logoUrl = root.text("logoUrl"),
            logoAspectRatio = root.text("logoAspectRatio")?.toFloatOrNull(),
            motionVideoUrl = root.text("motionVideoUrl"),
            motionFallbackUrl = root.text("motionFallbackUrl"),
            heroImageUrl = root.text("heroImageUrl"),
            accentColorHex = root.text("accentColorHex")
        )
    }.getOrNull()
}
