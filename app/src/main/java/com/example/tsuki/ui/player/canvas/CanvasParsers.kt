package com.example.tsuki.ui.player.canvas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.text.Normalizer
import java.util.Locale
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs

object CanvasIdentityMatcher {

    private const val NOISE_WORDS =
        """(?:(?:official|oficial|music|video|mv|m/v|lyrics?|letra|audio|visualizer|hd|hq|4k|remaster(?:ed)?|\d{4})\b\s*)+"""

    private val artistSplitRegex = Regex(
        """(?:\s*,\s*|\s*&\s*|\s+×\s+|\s+x\s+|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)""",
        RegexOption.IGNORE_CASE
    )

    private val noiseRegexes = listOf(
        Regex("""[(\[]\s*$NOISE_WORDS[)\]]""", RegexOption.IGNORE_CASE),
        Regex("""[(\[]\s*(?:feat|ft|featuring|with)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE),
        Regex("""\s(?:feat|ft|featuring)\b\.?\s[^(\[\-]*""", RegexOption.IGNORE_CASE),
        Regex("""\s*[-|–—]\s*$NOISE_WORDS$""", RegexOption.IGNORE_CASE)
    )

    private val variantRegex = Regex(
        """\b(live|en vivo|remix|acoustic|acustic[oa]|unplugged|instrumental|karaoke|sped up|slowed|cover|tribute|radio edit|extended|sessions?)\b"""
    )

    private val releaseSuffixRegex = Regex("""\s*-\s*(?:single|ep)\s*$""", RegexOption.IGNORE_CASE)
    private val topicSuffixRegex = Regex("""\s*-\s*topic\s*$""", RegexOption.IGNORE_CASE)
    private val combiningMarksRegex = Regex("""\p{Mn}+""")
    private val nonAlphaNumRegex = Regex("""[^a-z0-9 ]""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun stripNoise(value: String): String {
        return noiseRegexes
            .fold(value) { acc, regex -> regex.replace(acc, " ") }
            .replace(multiSpaceRegex, " ")
            .trim()
            .ifBlank { value.trim() }
    }

    fun normalizeForStrictMatch(value: String): String {
        return Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(combiningMarksRegex, "")
            .lowercase(Locale.ROOT)
            .replace(nonAlphaNumRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    fun normalize(value: String): String = normalizeForStrictMatch(stripNoise(value))

    fun albumKey(value: String): String = normalize(value.replace(releaseSuffixRegex, ""))

    private fun variants(value: String): Set<String> {
        return variantRegex.findAll(normalize(value)).map { match ->
            when (val word = match.value) {
                "en vivo" -> "live"
                "acustico", "acustica", "unplugged" -> "acoustic"
                "sessions" -> "session"
                else -> word
            }
        }.toSet()
    }

    fun hasIncompatibleVariant(requested: String, candidate: String): Boolean =
        variants(requested) != variants(candidate)

    fun matchScore(candidate: String, subject: String): Pair<Int, Int>? {
        val normCandidate = normalize(candidate)
        val normSubject = normalize(subject)
        if (normCandidate.isBlank() || normSubject.isBlank()) return null
        val extra = normCandidate.length - normSubject.length
        return when {
            normCandidate == normSubject -> 0 to 0
            normCandidate.startsWith("$normSubject ") -> 1 to extra
            normSubject.length >= 3 && " $normCandidate ".contains(" $normSubject ") -> 2 to extra
            else -> null
        }
    }

    fun splitArtists(raw: String): List<String> {
        return raw
            .replace(topicSuffixRegex, "")
            .split(artistSplitRegex)
            .map { normalizeForStrictMatch(it) }
            .filter { it.isNotBlank() }
    }

    fun artistsMatch(candidate: String, requested: String): Boolean {
        val primary = splitArtists(requested).firstOrNull() ?: return false
        return primary in splitArtists(candidate) ||
            normalizeForStrictMatch(candidate) == normalizeForStrictMatch(requested)
    }

    fun matchesSongIdentity(
        canvas: CanvasArtwork,
        title: String,
        artist: String,
        album: String? = null
    ): Boolean {
        if (hasIncompatibleVariant(title, canvas.name)) return false
        if (matchScore(canvas.name, title) == null) return false
        val canvasAlbum = canvas.albumName
        if (!album.isNullOrBlank() && !canvasAlbum.isNullOrBlank() && albumKey(canvasAlbum) != albumKey(album)) {
            return false
        }
        return canvas.artist.isBlank() || artist.isBlank() || artistsMatch(canvas.artist, artist)
    }

    fun matchesAlbumIdentity(
        canvas: CanvasArtwork,
        album: String,
        artist: String
    ): Boolean {
        val candidateAlbum = canvas.albumName?.takeIf { it.isNotBlank() } ?: canvas.name
        val key = albumKey(album)
        if (key.isBlank() || albumKey(candidateAlbum) != key) return false
        return canvas.artist.isBlank() || artist.isBlank() || artistsMatch(canvas.artist, artist)
    }
}

internal data class CanvasMatchRank(
    val tier: Int,
    val extraLength: Int,
    val durationMiss: Boolean,
    val albumMiss: Boolean
) : Comparable<CanvasMatchRank> {
    override fun compareTo(other: CanvasMatchRank): Int =
        compareValuesBy(this, other, { it.tier }, { it.extraLength }, { it.durationMiss }, { it.albumMiss })

    companion object {
        fun of(
            score: Pair<Int, Int>,
            candidateDurationMs: Long?,
            requestedDurationMs: Long?,
            candidateAlbum: String?,
            albumHint: String?
        ) = CanvasMatchRank(
            tier = score.first,
            extraLength = score.second,
            durationMiss = candidateDurationMs != null && requestedDurationMs != null &&
                candidateDurationMs > 0L && requestedDurationMs > 0L &&
                abs(candidateDurationMs - requestedDurationMs) > 5_000L,
            albumMiss = !albumHint.isNullOrBlank() &&
                CanvasIdentityMatcher.albumKey(candidateAlbum.orEmpty()) != CanvasIdentityMatcher.albumKey(albumHint)
        )
    }
}

object AppleEditorialParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val squareKeys = listOf(
        "motionSquareVideo1x1",
        "motionDetailSquare",
        "motionDetailRaw",
        "motionDetailStatic"
    )

    private val tallKeys = listOf(
        "motionTallVideo3x4",
        "motionDetailTall"
    )

    private val knownKeys = (squareKeys + tallKeys).toSet()

    private val blacklistedWords = listOf(
        "playlist",
        "set list",
        "essentials",
        "dj mix",
        "mixed",
        "apple music",
        "today's hits",
        "session"
    )

    private val jwtRegex = Regex("""eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")

    private fun extractVideoLink(obj: JsonObject?): String? {
        if (obj == null) return null
        return obj["video"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: obj["videoUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: obj["hlsUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    fun extractEditorialVideoUrls(editorialVideo: JsonObject): Pair<String?, String?> {
        val square = squareKeys.firstNotNullOfOrNull { key ->
            extractVideoLink(editorialVideo[key] as? JsonObject)
        }
        val tall = tallKeys.firstNotNullOfOrNull { key ->
            extractVideoLink(editorialVideo[key] as? JsonObject)
        }
        val generic = editorialVideo.entries
            .asSequence()
            .filter { it.key !in knownKeys }
            .mapNotNull { extractVideoLink(it.value as? JsonObject) }
            .firstOrNull()

        val primary = square ?: generic ?: tall
        val vertical = tall ?: generic?.takeIf { it != primary }
        return Pair(primary, vertical)
    }

    fun isBlacklistedTitle(text: String, allowedByQuery: String): Boolean {
        val lowerText = text.lowercase(Locale.ROOT)
        val lowerAllowed = allowedByQuery.lowercase(Locale.ROOT)
        return blacklistedWords.any { word ->
            lowerText.contains(word) && !lowerAllowed.contains(word)
        }
    }

    fun embeddedAlbum(obj: JsonObject): JsonObject? {
        val albums = (obj["relationships"] as? JsonObject)?.get("albums") as? JsonObject
        val first = (albums?.get("data") as? JsonArray)?.firstOrNull() as? JsonObject
        return first?.get("attributes") as? JsonObject
    }

    fun albumNameOf(obj: JsonObject, attributes: JsonObject): String? {
        return attributes["albumName"]?.jsonPrimitive?.contentOrNull
            ?: attributes["collectionName"]?.jsonPrimitive?.contentOrNull
            ?: embeddedAlbum(obj)?.get("name")?.jsonPrimitive?.contentOrNull
    }

    fun editorialVideoOf(obj: JsonObject, attributes: JsonObject): JsonObject? {
        return attributes["editorialVideo"] as? JsonObject
            ?: embeddedAlbum(obj)?.get("editorialVideo") as? JsonObject
    }

    fun rankSearchResults(
        results: JsonArray,
        term: String,
        artist: String,
        album: String?,
        isAlbumSearch: Boolean,
        durationMs: Long? = null
    ): List<JsonObject> {
        val allowedQuery = listOfNotNull(term, album).joinToString(" ")

        val ranked = results.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val attributes = obj["attributes"] as? JsonObject ?: return@mapNotNull null
            val resultArtist = attributes["artistName"]?.jsonPrimitive?.contentOrNull ?: ""
            val resultName = attributes["name"]?.jsonPrimitive?.contentOrNull ?: ""
            val albumName = albumNameOf(obj, attributes).orEmpty()

            if (isBlacklistedTitle(resultName, allowedQuery) ||
                isBlacklistedTitle(albumName, allowedQuery) ||
                (artist.isNotBlank() && !CanvasIdentityMatcher.artistsMatch(resultArtist, artist)) ||
                CanvasIdentityMatcher.hasIncompatibleVariant(term, resultName)
            ) {
                return@mapNotNull null
            }

            val score = if (isAlbumSearch) {
                val key = CanvasIdentityMatcher.albumKey(term)
                (0 to 0).takeIf { key.isNotBlank() && CanvasIdentityMatcher.albumKey(resultName) == key }
            } else {
                CanvasIdentityMatcher.matchScore(resultName, term)
            } ?: return@mapNotNull null

            val rank = CanvasMatchRank.of(
                score = score,
                candidateDurationMs = attributes["durationInMillis"]?.jsonPrimitive?.longOrNull,
                requestedDurationMs = durationMs,
                candidateAlbum = albumName,
                albumHint = if (isAlbumSearch) null else album?.takeIf { it.isNotBlank() } ?: term
            )
            rank to obj
        }

        val best = ranked.minOfOrNull { it.first } ?: return emptyList()
        return ranked
            .filter { it.first == best }
            .map { it.second }
            .sortedBy { obj ->
                val attributes = obj["attributes"] as? JsonObject
                if (attributes != null && editorialVideoOf(obj, attributes) != null) 0 else 1
            }
    }

    fun extractAlbumId(obj: JsonObject, attributes: JsonObject): String? {
        val itemType = obj["type"]?.jsonPrimitive?.contentOrNull ?: return null
        if (itemType == "albums") return obj["id"]?.jsonPrimitive?.contentOrNull
        if (itemType != "songs") return null

        val fromRelationship = obj["relationships"]?.jsonObject
            ?.get("albums")?.jsonObject
            ?.get("data")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("id")?.jsonPrimitive?.contentOrNull
        val fromCollection = attributes["collectionId"]?.jsonPrimitive?.contentOrNull
        var albumId = fromRelationship ?: fromCollection

        if (albumId == null) {
            val url = attributes["url"]?.jsonPrimitive?.contentOrNull
            if (url != null) {
                val albumPart = url.substringAfter("/album/", "").substringBefore("?")
                val id = albumPart.substringAfterLast("/", "")
                if (id.isNotBlank() && id.all { it.isDigit() }) {
                    albumId = id
                }
            }
        }
        return albumId
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun extractJwtFromBundle(jsBody: String, nowMs: Long): Pair<String, Long>? {
        val urlSafeBase64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
        return jwtRegex
            .findAll(jsBody)
            .mapNotNull { match ->
                val token = match.value
                runCatching {
                    val parts = token.split('.')
                    if (parts.size != 3) return@runCatching null
                    val payloadBytes = urlSafeBase64.decode(parts[1])
                    val payloadObj = json.parseToJsonElement(payloadBytes.decodeToString()).jsonObject
                    val issuer = payloadObj["iss"]?.jsonPrimitive?.contentOrNull
                    val expMs = payloadObj["exp"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()?.times(1000L)
                        ?: return@runCatching null
                    if (issuer == "AMPWebPlay" && expMs > nowMs + 300_000L) {
                        token to expMs
                    } else {
                        null
                    }
                }.getOrNull()
            }
            .maxByOrNull { it.second }
    }
}

object TidalArtworkParser {

    fun formatVideoUrl(id: String): String? {
        val parts = id.trim().split("-")
        if (parts.size != 5 || parts.any { it.isBlank() }) return null
        return "https://resources.tidal.com/videos/${parts[0]}/${parts[1]}/${parts[2]}/${parts[3]}/${parts[4]}/1280x1280.mp4"
    }

    fun parseSearchResponse(
        root: JsonObject,
        types: String,
        songValidation: String?,
        artistValidation: String?,
        albumValidation: String?,
        durationMs: Long? = null,
        albumHint: String? = null
    ): CanvasArtwork? {
        val key = types.lowercase(Locale.ROOT)
        val section = findSearchSection(root, key) ?: return null
        val items = section["items"] as? JsonArray ?: return null
        val isTrackSearch = types.equals("TRACKS", ignoreCase = true)

        val ranked = items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val baseTitle = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val version = obj["version"]?.jsonPrimitive?.contentOrNull
            val resultTitle = if (version.isNullOrBlank()) baseTitle else "$baseTitle ($version)"

            val subject = songValidation ?: albumValidation
            if (!subject.isNullOrBlank() && CanvasIdentityMatcher.hasIncompatibleVariant(subject, resultTitle)) {
                return@mapNotNull null
            }

            val artists = collectArtists(obj).joinToString(", ")
            if (!artistValidation.isNullOrBlank() &&
                artists.isNotBlank() &&
                !CanvasIdentityMatcher.artistsMatch(artists, artistValidation)
            ) {
                return@mapNotNull null
            }

            val albumObj = if (isTrackSearch) obj["album"] as? JsonObject else obj
            val albumName = if (isTrackSearch) {
                albumObj?.get("title")?.jsonPrimitive?.contentOrNull
            } else {
                resultTitle
            }

            val score = when {
                !songValidation.isNullOrBlank() -> CanvasIdentityMatcher.matchScore(resultTitle, songValidation)
                !albumValidation.isNullOrBlank() -> (0 to 0).takeIf {
                    CanvasIdentityMatcher.albumKey(resultTitle) == CanvasIdentityMatcher.albumKey(albumValidation)
                }
                else -> 0 to 0
            } ?: return@mapNotNull null

            val rank = CanvasMatchRank.of(
                score = score,
                candidateDurationMs = obj["duration"]?.jsonPrimitive?.longOrNull?.times(1000L),
                requestedDurationMs = durationMs,
                candidateAlbum = albumName,
                albumHint = albumHint?.takeIf { it.isNotBlank() } ?: songValidation
            )
            val videoUrl = albumObj?.get("videoCover")?.jsonPrimitive?.contentOrNull?.let { formatVideoUrl(it) }
            val artwork = videoUrl?.let {
                CanvasArtwork(
                    name = resultTitle,
                    artist = artists.ifBlank { artistValidation.orEmpty() },
                    albumId = albumObj["id"]?.jsonPrimitive?.contentOrNull ?: "",
                    albumName = albumName,
                    animated = it,
                    animatedVertical = null
                )
            }
            rank to artwork
        }

        return ranked.minWithOrNull(
            compareBy<Pair<CanvasMatchRank, CanvasArtwork?>> { it.first }.thenBy { it.second == null }
        )?.second
    }

    private fun collectArtists(obj: JsonObject): List<String> {
        val list = mutableListOf<String>()
        (obj["artists"] as? JsonArray)?.forEach { item ->
            val name = (item as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
            if (!name.isNullOrBlank()) list.add(name)
        }
        val single = (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
        if (!single.isNullOrBlank() && single !in list) list.add(0, single)
        return list
    }

    private fun findSearchSection(source: JsonElement, key: String): JsonObject? {
        if (source is JsonObject) {
            if (source.containsKey("items") && source["items"] is JsonArray) return source
            source[key]?.let { target ->
                findSearchSection(target, key)?.let { return it }
            }
            for (value in source.values) {
                findSearchSection(value, key)?.let { return it }
            }
        } else if (source is JsonArray) {
            for (element in source) {
                findSearchSection(element, key)?.let { return it }
            }
        }
        return null
    }
}

object ProxyArtworkParser {

    fun parse(root: JsonObject): CanvasArtwork? {
        fun field(key: String) = root[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val animated = field("animated")
        val vertical = field("animatedVertical")
        if (animated == null && vertical == null) return null
        return CanvasArtwork(
            name = field("name") ?: return null,
            artist = field("artist") ?: return null,
            albumId = field("albumId").orEmpty(),
            albumName = field("albumName"),
            animated = animated,
            animatedVertical = vertical
        )
    }
}
