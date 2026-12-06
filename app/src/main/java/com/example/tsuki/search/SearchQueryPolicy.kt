package com.example.tsuki.search

import com.example.tsuki.network.SearchResultPolicy
import java.text.Normalizer
import java.util.Locale

object SearchQueryPolicy {
    const val MIN_QUERY_LENGTH = 2
    const val MAX_SUGGESTIONS = 6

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
