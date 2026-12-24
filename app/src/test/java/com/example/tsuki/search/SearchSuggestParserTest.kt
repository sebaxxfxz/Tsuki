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

    @Test
    fun parsesTypedMusicSuggestItemsAndFallsBackToText() {
        val json = Json.parseToJsonElement(
            """
            {
              "contents": [
                {
                  "searchSuggestionsSectionRenderer": {
                    "contents": [
                      {
                        "searchSuggestionRenderer": {
                          "suggestion": { "runs": [{"text": "daft punk mix"}] }
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Get Lucky"}]}}},
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Daft Punk"}]}}}
                          ],
                          "navigationEndpoint": {"watchEndpoint": {"videoId": "5NV6Rdv1a3I"}},
                          "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://img/song.jpg"}]}}}
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Daft Punk"}]}}},
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Artista"}]}}}
                          ],
                          "navigationEndpoint": {"browseEndpoint": {"browseId": "UC_artist123"}}
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Discovery"}]}}}
                          ],
                          "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREb_album1"}}
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Fallback Title"}]}}}
                          ]
                        }
                      }
                    ]
                  }
                }
              ]
            }
            """.trimIndent()
        )
        val entries = SearchSuggestClient.parseMusicSuggestEntries(json)
        assertEquals(5, entries.size)
        assertEquals(SearchSuggestionItemType.QUERY, entries[0].itemType)
        assertEquals("daft punk mix", entries[0].text)
        assertEquals(SearchSuggestionItemType.SONG, entries[1].itemType)
        assertEquals("5NV6Rdv1a3I", entries[1].videoId)
        assertEquals("Daft Punk", entries[1].subtitle)
        assertEquals("https://img/song.jpg", entries[1].thumbnailUrl)
        assertEquals(SearchSuggestionItemType.ARTIST, entries[2].itemType)
        assertEquals("UC_artist123", entries[2].browseId)
        assertEquals(SearchSuggestionItemType.ALBUM, entries[3].itemType)
        assertEquals("MPREb_album1", entries[3].browseId)
        assertEquals(SearchSuggestionItemType.QUERY, entries[4].itemType)
        assertEquals("Fallback Title", entries[4].text)
    }
}
