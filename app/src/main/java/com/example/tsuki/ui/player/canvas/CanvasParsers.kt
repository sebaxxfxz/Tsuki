package com.example.tsuki.ui.player.canvas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import java.util.Locale
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

object CanvasIdentityMatcher {

    private val artistSplitRegex = Regex(
        """(?:\s*,\s*|\s*&\s*|\s+×\s+|\s+x\s+|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)""",
        RegexOption.IGNORE_CASE
    )

    private val combiningMarksRegex = Regex("""\p{Mn}+""")
    private val featParenRegex = Regex("""\((?:feat|ft|featuring|with)\b[^)]*\)""", RegexOption.IGNORE_CASE)
    private val bracketRegex = Regex("""\[[^\]]*]""")
    private val editionParenRegex = Regex(
        """\((?:official\s*)?(?:music\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\)""",
        RegexOption.IGNORE_CASE
    )
    private val trailingDashNoiseRegex = Regex(
        """-\s*(?:feat|ft|featuring|with|(?:official\s*)?(?:music\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)).*$""",
        RegexOption.IGNORE_CASE
    )
    private val nonAlphaNumRegex = Regex("""[^a-z0-9 ]""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFKD)
        val flat = decomposed.replace(combiningMarksRegex, "")
        val stripped = flat
            .replace(featParenRegex, " ")
            .replace(bracketRegex, " ")
            .replace(editionParenRegex, " ")
            .replace(trailingDashNoiseRegex, " ")
        return stripped
            .lowercase(Locale.ROOT)
            .replace(nonAlphaNumRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    fun splitArtists(raw: String): List<String> {
        return raw
            .split(artistSplitRegex)
            .map { normalize(it) }
            .filter { it.isNotBlank() }
    }

    fun artistsMatch(candidate: String, requested: String): Boolean {
        val normCandidate = normalize(candidate)
        val normRequested = normalize(requested)
        if (normCandidate.isBlank() || normRequested.isBlank()) return false
        if (normCandidate == normRequested ||
            normCandidate.contains(normRequested) ||
            normRequested.contains(normCandidate)
        ) {
            return true
        }
        val candidateList = splitArtists(candidate)
        val requestedList = splitArtists(requested)
        return requestedList.any { req ->
            candidateList.any { cand -> cand == req || cand.contains(req) || req.contains(cand) }
        }
    }

    fun titlesMatch(candidate: String, requested: String): Boolean {
        val normCandidate = normalize(candidate)
        val normRequested = normalize(requested)
        if (normCandidate.isBlank() || normRequested.isBlank()) return false
        return normCandidate == normRequested ||
            normCandidate.contains(normRequested) ||
            normRequested.contains(normCandidate)
    }

    fun matchesSongIdentity(
        canvas: CanvasArtwork,
        title: String,
        artist: String,
        album: String? = null
    ): Boolean {
        if (normalize(canvas.name).isBlank() || normalize(title).isBlank()) return false
        val isAlbumMatchedRecord = !album.isNullOrBlank() &&
            !canvas.albumName.isNullOrBlank() &&
            normalize(canvas.name) == normalize(canvas.albumName) &&
            titlesMatch(canvas.name, album)

        val titleOk = titlesMatch(canvas.name, title) || isAlbumMatchedRecord
        if (!titleOk) return false

        val artistOk = canvas.artist.isBlank() || artist.isBlank() || artistsMatch(canvas.artist, artist)
        return artistOk
    }

    fun matchesAlbumIdentity(
        canvas: CanvasArtwork,
        album: String,
        artist: String
    ): Boolean {
        val candidateAlbum = canvas.albumName?.takeIf { it.isNotBlank() } ?: canvas.name
        if (!titlesMatch(candidateAlbum, album)) return false
        return canvas.artist.isBlank() || artist.isBlank() || artistsMatch(canvas.artist, artist)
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

    private val editionWords = listOf(
        "deluxe",
        "expanded",
        "remastered",
        "remix",
        "version",
        "edit",
        "mix",
        "bonus"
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

    fun scoreSearchResults(
        results: JsonArray,
        term: String,
        artist: String,
        album: String?,
        isAlbumSearch: Boolean
    ): List<Pair<Int, JsonObject>> {
        val allowedQuery = listOfNotNull(term, album).joinToString(" ")
        val normTerm = CanvasIdentityMatcher.normalize(term)
        val normRequestedArtist = CanvasIdentityMatcher.normalize(artist)
        val normAlbum = album?.let { CanvasIdentityMatcher.normalize(it) }.orEmpty()

        return results.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val attributes = obj["attributes"] as? JsonObject ?: return@mapNotNull null
            val resultArtist = attributes["artistName"]?.jsonPrimitive?.contentOrNull ?: ""
            val resultName = attributes["name"]?.jsonPrimitive?.contentOrNull ?: ""
            val collectionName = attributes["collectionName"]?.jsonPrimitive?.contentOrNull ?: ""

            if (isBlacklistedTitle(resultName, allowedQuery) ||
                isBlacklistedTitle(collectionName, allowedQuery)
            ) {
                return@mapNotNull null
            }

            if (artist.isNotBlank() && !CanvasIdentityMatcher.artistsMatch(resultArtist, artist)) {
                return@mapNotNull null
            }

            val normResultArtist = CanvasIdentityMatcher.normalize(resultArtist)
            var score = if (normResultArtist == normRequestedArtist) 10 else 5

            val normResultName = CanvasIdentityMatcher.normalize(resultName)
            score += when {
                normResultName.isNotBlank() && normResultName == normTerm -> 15
                normResultName.isNotBlank() &&
                    normTerm.isNotBlank() &&
                    (normResultName.contains(normTerm) || normTerm.contains(normResultName)) -> 7
                else -> -10
            }

            for (word in editionWords) {
                val inTerm = term.contains(word, ignoreCase = true)
                val inResult = resultName.contains(word, ignoreCase = true)
                score += when {
                    inTerm && inResult -> 5
                    inTerm != inResult && inResult -> -3
                    else -> 0
                }
            }

            val albumToCompare = if (isAlbumSearch) resultName else collectionName
            if (normAlbum.isNotBlank() && albumToCompare.isNotBlank()) {
                val normTargetAlbum = CanvasIdentityMatcher.normalize(albumToCompare)
                score += when {
                    normTargetAlbum == normAlbum -> 20
                    normTargetAlbum.isNotBlank() &&
                        (normTargetAlbum.contains(normAlbum) || normAlbum.contains(normTargetAlbum)) -> 10
                    else -> 0
                }
            }

            score to obj
        }.sortedByDescending { it.first }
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
        albumValidation: String?
    ): CanvasArtwork? {
        val key = types.lowercase(Locale.ROOT)
        val section = findSearchSection(root, key) ?: return null
        val items = section["items"] as? JsonArray ?: return null

        for (element in items) {
            val obj = element as? JsonObject ?: continue
            val resultTitle = obj["title"]?.jsonPrimitive?.contentOrNull ?: continue

            if (!songValidation.isNullOrBlank() &&
                !CanvasIdentityMatcher.titlesMatch(resultTitle, songValidation)
            ) {
                continue
            }

            if (!albumValidation.isNullOrBlank() &&
                !CanvasIdentityMatcher.titlesMatch(resultTitle, albumValidation)
            ) {
                continue
            }

            val artistNames = collectArtists(obj)
            val combinedArtists = artistNames.joinToString(", ")
            if (!artistValidation.isNullOrBlank() &&
                combinedArtists.isNotBlank() &&
                !CanvasIdentityMatcher.artistsMatch(combinedArtists, artistValidation)
            ) {
                continue
            }

            val albumObj = if (types.equals("TRACKS", ignoreCase = true)) {
                obj["album"] as? JsonObject
            } else {
                obj
            }
            val videoCoverId = albumObj?.get("videoCover")?.jsonPrimitive?.contentOrNull
            if (videoCoverId.isNullOrBlank()) continue

            val videoUrl = formatVideoUrl(videoCoverId) ?: continue
            val albumName = if (types.equals("TRACKS", ignoreCase = true)) {
                albumObj["title"]?.jsonPrimitive?.contentOrNull
            } else {
                resultTitle
            }
            val resolvedArtist = artistNames.firstOrNull().orEmpty().ifBlank { artistValidation.orEmpty() }

            return CanvasArtwork(
                name = resultTitle,
                artist = resolvedArtist,
                albumId = albumObj["id"]?.jsonPrimitive?.contentOrNull ?: "",
                albumName = albumName,
                animated = videoUrl,
                animatedVertical = null
            )
        }
        return null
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
