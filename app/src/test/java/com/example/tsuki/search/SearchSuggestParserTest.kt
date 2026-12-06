package com.example.tsuki.search

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSuggestParserTest {

    @Test
    fun parsesGoogleSuggestArray() {
        val raw = """["daft punk",["daft punk","daft punk get lucky","daft punk instant crush"]]"""
        val parsed = SearchSuggestClient.parseGoogleSuggestResponse(raw)
        assertEquals(listOf("daft punk", "daft punk get lucky", "daft punk instant crush"), parsed)
    }

    @Test
    fun invalidGoogleSuggestReturnsEmpty() {
        assertTrue(SearchSuggestClient.parseGoogleSuggestResponse("<html>error</html>").isEmpty())
        assertTrue(SearchSuggestClient.parseGoogleSuggestResponse("window.google.ac.h([])").isEmpty())
        assertTrue(SearchSuggestClient.parseGoogleSuggestResponse("{}").isEmpty())
    }

    @Test
    fun parsesMusicSuggestRendererVariants() {
        val json = Json.parseToJsonElement(
            """
            {
              "contents": [
                {
                  "searchSuggestionsSectionRenderer": {
                    "contents": [
                      {
                        "searchSuggestionRenderer": {
                          "suggestion": {
                            "runs": [{"text": "daft punk", "bold": true}, {"text": " get lucky"}]
                          }
                        }
                      },
                      {
                        "musicSearchSuggestionRenderer": {
                          "suggestion": {
                            "runs": [{"text": "daft punk around the world"}]
                          }
                        }
                      },
                      {
                        "searchSuggestionRenderer": {
                          "navigationEndpoint": {
                            "searchEndpoint": {"query": "daft punk discovery"}
                          }
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {"trackingParams": "abc"}
                      }
                    ]
                  }
                }
              ]
            }
            """.trimIndent()
        )
        val parsed = SearchSuggestClient.parseMusicSuggestResponse(json)
        assertEquals(
            listOf("daft punk get lucky", "daft punk around the world", "daft punk discovery"),
            parsed
        )
    }

    @Test
    fun malformedMusicSuggestReturnsEmpty() {
        assertTrue(SearchSuggestClient.parseMusicSuggestResponse(null).isEmpty())
        val emptyObj = Json.parseToJsonElement("""{"contents":[]}""")
        assertTrue(SearchSuggestClient.parseMusicSuggestResponse(emptyObj).isEmpty())
    }
}
