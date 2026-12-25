package com.example.tsuki.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchSuggestionMergeTest {

    private fun typed(text: String, type: SearchSuggestionItemType) =
        SearchSuggestion(text = text, itemType = type, thumbnailUrl = "u", browseId = text)

    @Test
    fun ordersLibraryEntitiesHistoryThenText() {
        val merged = SearchQueryPolicy.mergeSuggestions(
            query = "bee",
            localLibrary = listOf(SearchSuggestion("Beelzebub", itemType = SearchSuggestionItemType.SONG)),
            history = listOf("bee gees"),
            remote = listOf(SearchSuggestion("beethoven"), typed("Beéle", SearchSuggestionItemType.ARTIST))
        )
        assertEquals(listOf("Beelzebub", "Beéle", "bee gees", "beethoven"), merged.map { it.text })
        assertEquals(true, merged.first().isLocalLibrary)
    }

    @Test
    fun deduplicatesWithoutAccentsAndCapsSize() {
        val merged = SearchQueryPolicy.mergeSuggestions(
            query = "bee",
            localLibrary = emptyList(),
            history = listOf("beele"),
            remote = listOf(SearchSuggestion("Beéle"), SearchSuggestion("bee")) +
                (1..20).map { SearchSuggestion("bee $it") }
        )
        assertEquals(SearchQueryPolicy.MAX_SUGGESTIONS, merged.size)
        assertEquals(1, merged.count { SearchQueryPolicy.foldForMatch(it.text) == "beele" })
        assertEquals(0, merged.count { it.text == "bee" })
    }
}
