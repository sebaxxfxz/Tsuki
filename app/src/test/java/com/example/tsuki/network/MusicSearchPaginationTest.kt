package com.example.tsuki.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSearchPaginationTest {

    private val client = TSukiInnerTubeClient.getInstance()

    @Test
    fun parsesInitialSongsPageAndContinuationToken() {
        val initial = Json.parseToJsonElement(
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "flexColumns": [
                                          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Get Lucky"}]}}},
                                          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Daft Punk"}]}}}
                                        ],
                                        "navigationEndpoint": {"watchEndpoint": {"videoId": "5NV6Rdv1a3I"}}
                                      }
                                    }
                                  ],
                                  "continuations": [
                                    {"nextContinuationData": {"continuation": "YTM_SONGS_CONT_2"}}
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val page1 = client.parseMusicSearchPage(initial, MusicSearchFilter.SONGS)
        assertEquals(MusicSearchFilter.SONGS, page1.filter)
        assertEquals(1, page1.songs.size)
        assertEquals("5NV6Rdv1a3I", page1.songs.first().videoId)
        assertEquals("YTM_SONGS_CONT_2", page1.continuation)
        assertTrue(page1.albums.isEmpty())
    }

    @Test
    fun parsesMusicShelfContinuationDeduplicatesAcrossPagesAndEndsWithoutToken() {
        val contJson = Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "musicShelfContinuation": {
                  "contents": [
                    {
                      "musicResponsiveListItemRenderer": {
                        "flexColumns": [
                          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Get Lucky"}]}}},
                          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Daft Punk"}]}}}
                        ],
                        "navigationEndpoint": {"watchEndpoint": {"videoId": "5NV6Rdv1a3I"}}
                      }
                    },
                    {
                      "musicResponsiveListItemRenderer": {
                        "flexColumns": [
                          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Instant Crush"}]}}},
                          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Daft Punk"}]}}}
                        ],
                        "navigationEndpoint": {"watchEndpoint": {"videoId": "a5uQMwRMHcs"}}
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val page2 = client.parseMusicSearchPage(contJson, MusicSearchFilter.SONGS)
        assertEquals(2, page2.songs.size)
        assertNull(page2.continuation)

        val combined = SearchResultPolicy.deduplicateById(
            listOf(page2.songs.first()) + page2.songs
        ) { it.videoId ?: it.id }
        assertEquals(listOf("5NV6Rdv1a3I", "a5uQMwRMHcs"), combined.map { it.videoId })
    }

    @Test
    fun keepsAlbumFilterSeparateFromSongsFilter() {
        val albumsJson = Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "musicShelfContinuation": {
                  "contents": [
                    {
                      "musicTwoRowItemRenderer": {
                        "title": {"runs": [{"text": "Random Access Memories"}]},
                        "subtitle": {"runs": [{"text": "Album"}, {"text": " • "}, {"text": "Daft Punk"}, {"text": " • "}, {"text": "2013"}]},
                        "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREb_ram123"}}
                      }
                    }
                  ],
                  "continuations": [
                    {"nextContinuationData": {"continuation": "YTM_ALBUMS_CONT_2"}}
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val albumPage = client.parseMusicSearchPage(albumsJson, MusicSearchFilter.ALBUMS)
        assertEquals(MusicSearchFilter.ALBUMS, albumPage.filter)
        assertEquals(1, albumPage.albums.size)
        assertEquals("MPREb_ram123", albumPage.albums.first().browseId)
        assertEquals("YTM_ALBUMS_CONT_2", albumPage.continuation)
        assertTrue(albumPage.songs.isEmpty())
    }
}
