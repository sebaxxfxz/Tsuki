package com.example.tsuki.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryPolicyTest {

    @Test
    fun requiresAtLeastTwoNormalizedCharacters() {
        assertFalse(SearchQueryPolicy.canSearch(""))
        assertFalse(SearchQueryPolicy.canSearch("   "))
        assertFalse(SearchQueryPolicy.canSearch("a"))
        assertFalse(SearchQueryPolicy.canSearch(" a "))
        assertTrue(SearchQueryPolicy.canSearch("ab"))
        assertTrue(SearchQueryPolicy.canSearch("  daft   punk  "))
    }

    @Test
    fun normalizeTrimsAndCollapsesSpaces() {
        assertEquals("daft punk", SearchQueryPolicy.normalize("   daft    punk  "))
        assertEquals("", SearchQueryPolicy.normalize("   "))
    }

    @Test
    fun showsHistoryOnlyWhenActiveAndQueryTooShort() {
        assertTrue(SearchQueryPolicy.shouldShowHistory("", isActive = true))
        assertTrue(SearchQueryPolicy.shouldShowHistory("a", isActive = true))
        assertFalse(SearchQueryPolicy.shouldShowHistory("ab", isActive = true))
        assertFalse(SearchQueryPolicy.shouldShowHistory("", isActive = false))
    }

    @Test
    fun sanitizeHistoryEntryRejectsBlank() {
        assertNull(SearchQueryPolicy.sanitizeHistoryEntry(""))
        assertNull(SearchQueryPolicy.sanitizeHistoryEntry("   "))
        assertEquals("radiohead", SearchQueryPolicy.sanitizeHistoryEntry("  radiohead  "))
    }

    @Test
    fun filterHistorySuggestionsMatchesIgnoringCaseAndDiacritics() {
        val history = listOf("Canción animal", "cancion", "Daft Punk", "Café Tacvba", "La canción")
        val results = SearchQueryPolicy.filterHistorySuggestions(history, "cancion")
        assertEquals(listOf("Canción animal", "La canción"), results.map { it.text })
        assertTrue(results.all { it.isFromHistory })
    }

    @Test
    fun normalizeSuggestionsCapsAtMaxAndRemovesDuplicatesAndExactMatch() {
        val raw = listOf("daft", "daft punk", "DAFT PUNK", "daft 1", "daft 2", "daft 3", "daft 4", "daft 5", "daft 6", "daft 7", "daft 8")
        val results = SearchQueryPolicy.normalizeSuggestions(raw, "daft")
        assertEquals(SearchQueryPolicy.MAX_SUGGESTIONS, results.size)
        assertFalse(results.any { it.text.equals("daft", ignoreCase = true) })
        assertEquals("daft punk", results.first().text)
    }
}
