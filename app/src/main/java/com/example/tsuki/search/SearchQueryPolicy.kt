package com.example.tsuki.search

import com.example.tsuki.network.SearchResultPolicy
import java.text.Normalizer
import java.util.Locale

object SearchQueryPolicy {
    const val MIN_QUERY_LENGTH = 2
    const val MAX_SUGGESTIONS = 8

    private const val MAX_LOCAL_SUGGESTIONS = 2
    private const val MAX_ENTITY_SUGGESTIONS = 3
    private const val MAX_HISTORY_SUGGESTIONS = 2

    private val ENTITY_TYPES = setOf(
        SearchSuggestionItemType.ARTIST,
        SearchSuggestionItemType.SONG,
        SearchSuggestionItemType.ALBUM,
        SearchSuggestionItemType.PLAYLIST
    )
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalize(query: String): String = SearchResultPolicy.normalizeQuery(query)

    fun canSearch(query: String): Boolean = normalize(query).length >= MIN_QUERY_LENGTH

    fun shouldShowHistory(query: String, isActive: Boolean): Boolean =
        isActive && !canSearch(query)

    fun sanitizeHistoryEntry(query: String): String? =
        normalize(query).takeIf { it.isNotEmpty() }

    fun foldForMatch(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT)
    }

    fun filterHistorySuggestions(
        history: List<String>,
        query: String,
        maxCount: Int = MAX_SUGGESTIONS
    ): List<SearchSuggestion> {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.length < MIN_QUERY_LENGTH) return emptyList()
        val foldedQuery = foldForMatch(normalizedQuery)
        val seen = LinkedHashSet<String>()
        val prefixMatches = mutableListOf<SearchSuggestion>()
        val containsMatches = mutableListOf<SearchSuggestion>()
        for (entry in history) {
            val clean = normalize(entry)
            if (clean.isEmpty()) continue
            val foldedEntry = foldForMatch(clean)
            if (foldedEntry == foldedQuery) continue
            if (!seen.add(foldedEntry)) continue
            if (foldedEntry.startsWith(foldedQuery)) {
                prefixMatches.add(SearchSuggestion(text = clean, isFromHistory = true))
            } else if (foldedEntry.contains(foldedQuery)) {
                containsMatches.add(SearchSuggestion(text = clean, isFromHistory = true))
            }
        }
        return (prefixMatches + containsMatches).take(maxCount)
    }

    fun mergeSuggestions(
        query: String,
        localLibrary: List<SearchSuggestion>,
        history: List<String>,
        remote: List<SearchSuggestion>,
        maxCount: Int = MAX_SUGGESTIONS
    ): List<SearchSuggestion> {
        val foldedQuery = foldForMatch(normalize(query))
        if (foldedQuery.length < MIN_QUERY_LENGTH) return emptyList()
        fun fold(text: String) = foldForMatch(normalize(text))
        fun entityKey(item: SearchSuggestion) = "${item.itemType}:${fold(item.text)}"

        val local = localLibrary
            .filter { fold(it.text).contains(foldedQuery) || fold(it.subtitle.orEmpty()).contains(foldedQuery) }
            .sortedByDescending { fold(it.text).startsWith(foldedQuery) }
            .distinctBy(::entityKey)
            .take(MAX_LOCAL_SUGGESTIONS)
            .map { it.copy(isLocalLibrary = true) }
        val localKeys = local.mapTo(HashSet(), ::entityKey)
        val entities = remote
            .filter { it.itemType in ENTITY_TYPES && !it.thumbnailUrl.isNullOrBlank() }
            .filter { entityKey(it) !in localKeys }
            .distinctBy { "${it.itemType}:${it.videoId ?: it.browseId ?: it.playlistId ?: fold(it.text)}" }
            .take(MAX_ENTITY_SUGGESTIONS)

        val result = (local + entities).toMutableList()
        val seenTexts = result.mapTo(HashSet()) { fold(it.text) }
        seenTexts.add(foldedQuery)
        val recent = filterHistorySuggestions(history, query, history.size)
            .filter { seenTexts.add(fold(it.text)) }
            .take(MAX_HISTORY_SUGGESTIONS)
        result.addAll(recent)
        result.addAll(remote.filter { !it.isTypedItem && seenTexts.add(fold(it.text)) })
        return result.take(maxCount)
    }

    fun normalizeSuggestions(
        raw: List<String>,
        currentQuery: String,
        maxCount: Int = MAX_SUGGESTIONS
    ): List<SearchSuggestion> {
        val normalizedQuery = normalize(currentQuery)
        val foldedQuery = foldForMatch(normalizedQuery)
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<SearchSuggestion>()
        for (item in raw) {
            val clean = normalize(item)
            if (clean.isEmpty()) continue
            val folded = foldForMatch(clean)
            if (folded == foldedQuery) continue
            if (!seen.add(folded)) continue
            result.add(SearchSuggestion(text = clean, isFromHistory = false))
            if (result.size >= maxCount) break
        }
        return result
    }
}
