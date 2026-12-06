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
    private val innerTubeClient: TSukiInnerTubeClient = TSukiInnerTubeClient.getInstance()
) : SuggestProvider {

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
        val raw = innerTubeClient.fetchMusicSearchSuggestionsRaw(normalized) ?: return emptyList()
        val parsed = parseMusicSuggestResponse(raw)
        return SearchQueryPolicy.normalizeSuggestions(parsed, normalized)
    }

    companion object {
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
