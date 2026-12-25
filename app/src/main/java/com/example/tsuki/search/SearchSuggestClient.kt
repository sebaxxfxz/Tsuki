package com.example.tsuki.search

import com.example.tsuki.network.TSukiContentLocale
import com.example.tsuki.network.TSukiInnerTubeClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

interface SuggestProvider {
    suspend fun suggestVideo(query: String, hl: String = TSukiContentLocale.hl()): List<SearchSuggestion>
    suspend fun suggestMusic(query: String): List<SearchSuggestion>
}

class SearchSuggestClient(
    private val innerTubeClient: TSukiInnerTubeClient = (com.example.tsuki.di.koinGetOrNull<TSukiInnerTubeClient>() ?: TSukiInnerTubeClient())
) : SuggestProvider {

    private class CacheEntry(val items: List<SearchSuggestion>, val storedAt: Long)

    private val musicCache = object : LinkedHashMap<String, CacheEntry>(MUSIC_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > MUSIC_CACHE_SIZE
    }

    fun cachedMusic(query: String): List<SearchSuggestion>? {
        val key = SearchQueryPolicy.foldForMatch(SearchQueryPolicy.normalize(query))
        return synchronized(musicCache) {
            musicCache[key]?.takeIf { System.currentTimeMillis() - it.storedAt < MUSIC_CACHE_TTL_MS }?.items
        }
    }

    override suspend fun suggestVideo(query: String, hl: String): List<SearchSuggestion> {
        val normalized = SearchQueryPolicy.normalize(query)
        if (!SearchQueryPolicy.canSearch(normalized)) return emptyList()
        val raw = innerTubeClient.fetchGoogleSuggestRaw(normalized, hl) ?: return emptyList()
        val parsed = parseGoogleSuggestResponse(raw)
        return SearchQueryPolicy.normalizeSuggestions(parsed, normalized)
    }

    override suspend fun suggestMusic(query: String): List<SearchSuggestion> {
        val normalized = SearchQueryPolicy.normalize(query)
        if (!SearchQueryPolicy.canSearch(normalized)) return emptyList()
        cachedMusic(normalized)?.let { return it }
        val raw = innerTubeClient.fetchMusicSearchSuggestionsRaw(normalized) ?: return emptyList()
        val entries = parseMusicSuggestEntries(raw)
        if (entries.isEmpty()) return emptyList()
        val result = normalizeMusicSuggestEntries(entries, normalized, MUSIC_REMOTE_LIMIT)
        synchronized(musicCache) {
            musicCache[SearchQueryPolicy.foldForMatch(normalized)] = CacheEntry(result, System.currentTimeMillis())
        }
        return result
    }

    companion object {
        private const val MUSIC_CACHE_SIZE = 30
        private const val MUSIC_CACHE_TTL_MS = 5 * 60_000L
        private const val MUSIC_REMOTE_LIMIT = 20
        private val lenientJson = Json { ignoreUnknownKeys = true }

        internal fun parseGoogleSuggestResponse(raw: String): List<String> {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("[")) return emptyList()
            return try {
                val root = lenientJson.parseToJsonElement(trimmed)
                if (root !is JsonArray || root.size < 2) return emptyList()
                val suggestions = root[1]
                if (suggestions !is JsonArray) return emptyList()
                suggestions.mapNotNull { elem ->
                    runCatching { elem.jsonPrimitive.contentOrNull }
                        .getOrNull()
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        internal fun parseMusicSuggestResponse(root: JsonElement?): List<String> {
            if (root == null) return emptyList()
            return try {
                val sections = root.jsonObject["contents"]?.jsonArray ?: return emptyList()
                val out = mutableListOf<String>()
                for (section in sections) {
                    val items = section.jsonObject["searchSuggestionsSectionRenderer"]?.jsonObject
                        ?.get("contents")?.jsonArray ?: continue
                    for (item in items) {
                        val obj = item.jsonObject
                        val renderer = obj["searchSuggestionRenderer"]?.jsonObject
                            ?: obj["musicSearchSuggestionRenderer"]?.jsonObject
                            ?: continue
                        val text = extractSuggestionText(renderer)
                        if (!text.isNullOrBlank()) {
                            out.add(text)
                        }
                    }
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }

        internal fun parseMusicSuggestEntries(root: JsonElement?): List<SearchSuggestion> {
            if (root == null) return emptyList()
            return try {
                val sections = root.jsonObject["contents"]?.jsonArray ?: return emptyList()
                val out = mutableListOf<SearchSuggestion>()
                for (section in sections) {
                    val items = section.jsonObject["searchSuggestionsSectionRenderer"]?.jsonObject
                        ?.get("contents")?.jsonArray ?: continue
                    for (item in items) {
                        val obj = item.jsonObject
                        val queryRenderer = obj["searchSuggestionRenderer"]?.jsonObject
                            ?: obj["musicSearchSuggestionRenderer"]?.jsonObject
                        if (queryRenderer != null) {
                            val text = extractSuggestionText(queryRenderer)
                            if (!text.isNullOrBlank()) {
                                out.add(SearchSuggestion(text = text))
                            }
                            continue
                        }
                        val listItem = obj["musicResponsiveListItemRenderer"]?.jsonObject
                        if (listItem != null) {
                            parseTypedSuggestionItem(listItem)?.let { out.add(it) }
                            continue
                        }
                        val navBtn = obj["musicNavigationButtonRenderer"]?.jsonObject
                        if (navBtn != null) {
                            parseNavButtonSuggestionItem(navBtn)?.let { out.add(it) }
                        }
                    }
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }

        internal fun normalizeMusicSuggestEntries(
            entries: List<SearchSuggestion>,
            currentQuery: String,
            maxCount: Int = SearchQueryPolicy.MAX_SUGGESTIONS
        ): List<SearchSuggestion> {
            val foldedQuery = SearchQueryPolicy.foldForMatch(SearchQueryPolicy.normalize(currentQuery))
            val seen = LinkedHashSet<String>()
            val result = mutableListOf<SearchSuggestion>()
            for (entry in entries) {
                val cleanText = SearchQueryPolicy.normalize(entry.text)
                if (cleanText.isEmpty()) continue
                val key = if (entry.isTypedItem) {
                    val idPart = entry.videoId ?: entry.browseId ?: entry.playlistId ?: cleanText
                    "${entry.itemType.name}:$idPart"
                } else {
                    val folded = SearchQueryPolicy.foldForMatch(cleanText)
                    if (folded == foldedQuery) continue
                    "Q:$folded"
                }
                if (!seen.add(key)) continue
                result.add(entry.copy(text = cleanText))
                if (result.size >= maxCount) break
            }
            return result
        }

        private fun parseTypedSuggestionItem(renderer: JsonObject): SearchSuggestion? {
            val flexCols = renderer["flexColumns"]?.jsonArray
            val title = flexCols?.firstOrNull()?.jsonObject
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("runs")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    ?.joinToString("")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                ?: return null
            val subtitle = flexCols?.getOrNull(1)?.jsonObject
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("runs")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val thumb = renderer["thumbnail"]?.jsonObject
                ?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull
            val nav = renderer["navigationEndpoint"]?.jsonObject
                ?: renderer["overlay"]?.jsonObject
                    ?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("musicPlayButtonRenderer")?.jsonObject
                    ?.get("playNavigationEndpoint")?.jsonObject
                ?: flexCols?.firstOrNull()?.jsonObject
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                    ?.get("text")?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("navigationEndpoint")?.jsonObject

            val watchEndpoint = nav?.get("watchEndpoint")?.jsonObject
            val videoId = watchEndpoint?.get("videoId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (videoId != null) {
                val videoType = watchEndpoint["watchEndpointMusicSupportedConfigs"]?.jsonObject
                    ?.get("watchEndpointMusicConfig")?.jsonObject
                    ?.get("musicVideoType")?.jsonPrimitive?.contentOrNull
                    .orEmpty()
                val isVideo = videoType.contains("OMV") || videoType.contains("UGC") ||
                    (subtitle?.lowercase()?.contains("video") == true)
                return SearchSuggestion(
                    text = title,
                    itemType = if (isVideo) SearchSuggestionItemType.VIDEO else SearchSuggestionItemType.SONG,
                    subtitle = subtitle,
                    thumbnailUrl = thumb,
                    videoId = videoId
                )
            }
            val browseId = nav?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (browseId != null) {
                val type = when {
                    browseId.startsWith("MPRE") -> SearchSuggestionItemType.ALBUM
                    browseId.startsWith("UC") || browseId.startsWith("MPLA") -> SearchSuggestionItemType.ARTIST
                    browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RDCLAK") -> SearchSuggestionItemType.PLAYLIST
                    else -> SearchSuggestionItemType.QUERY
                }
                if (type != SearchSuggestionItemType.QUERY) {
                    return SearchSuggestion(
                        text = title,
                        itemType = type,
                        subtitle = subtitle,
                        thumbnailUrl = thumb,
                        browseId = browseId,
                        playlistId = if (type == SearchSuggestionItemType.PLAYLIST) browseId.removePrefix("VL") else null
                    )
                }
            }
            val playlistId = nav?.get("watchPlaylistEndpoint")?.jsonObject
                ?.get("playlistId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (playlistId != null) {
                return SearchSuggestion(
                    text = title,
                    itemType = SearchSuggestionItemType.PLAYLIST,
                    subtitle = subtitle,
                    thumbnailUrl = thumb,
                    playlistId = playlistId.removePrefix("VL")
                )
            }
            return SearchSuggestion(text = title)
        }

        private fun parseNavButtonSuggestionItem(renderer: JsonObject): SearchSuggestion? {
            val title = renderer["buttonText"]?.jsonObject
                ?.get("runs")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return null
            val click = renderer["clickCommand"]?.jsonObject
            val browseId = click?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val type = when {
                browseId == null -> SearchSuggestionItemType.QUERY
                browseId.startsWith("MPRE") -> SearchSuggestionItemType.ALBUM
                browseId.startsWith("UC") || browseId.startsWith("MPLA") -> SearchSuggestionItemType.ARTIST
                browseId.startsWith("VL") || browseId.startsWith("PL") -> SearchSuggestionItemType.PLAYLIST
                else -> SearchSuggestionItemType.QUERY
            }
            return SearchSuggestion(
                text = title,
                itemType = type,
                browseId = browseId,
                playlistId = if (type == SearchSuggestionItemType.PLAYLIST) browseId?.removePrefix("VL") else null
            )
        }

        private fun extractSuggestionText(renderer: JsonObject): String? {
            val runs = renderer["suggestion"]?.jsonObject?.get("runs")?.jsonArray
            if (runs != null && runs.isNotEmpty()) {
                val joined = runs.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    .joinToString("")
                    .trim()
                if (joined.isNotEmpty()) return joined
            }
            val simple = renderer["suggestion"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull?.trim()
            if (!simple.isNullOrEmpty()) return simple
            return renderer["navigationEndpoint"]?.jsonObject
                ?.get("searchEndpoint")?.jsonObject
                ?.get("query")?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
        }
    }
}
