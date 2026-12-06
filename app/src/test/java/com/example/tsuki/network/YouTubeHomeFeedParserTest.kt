package com.example.tsuki.network

import com.example.tsuki.ui.screens.parseEvaluateJavascriptJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeHomeFeedParserTest {

    @Test
    fun parseEvaluateJavascriptJson_handlesDoubleEncodedString() {
        val raw = "\"{\\\"visitorData\\\":\\\"CgtBQkMxMjM=\\\",\\\"dataSyncId\\\":\\\"100200300||400500\\\"}\""
        val (visitorData, dataSyncId) = parseEvaluateJavascriptJson(raw)
        assertEquals("CgtBQkMxMjM=", visitorData)
        assertEquals("100200300||400500", dataSyncId)
    }

    @Test
    fun parseEvaluateJavascriptJson_handlesPlainJsonAndNull() {
        val raw = """{"visitorData":"CgtXYZ","dataSyncId":null}"""
        val (visitorData, dataSyncId) = parseEvaluateJavascriptJson(raw)
        assertEquals("CgtXYZ", visitorData)
        assertNull(dataSyncId)

        assertEquals(null to null, parseEvaluateJavascriptJson("null"))
        assertEquals(null to null, parseEvaluateJavascriptJson("{}"))
        assertEquals(null to null, parseEvaluateJavascriptJson(""))
    }

    @Test
    fun parseWebGridFeedResponse_extractsChipsVideosShortsAndFiltersPlaylists() {
        val payload = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "richGridRenderer": {
                            "header": {
                              "feedFilterChipBarRenderer": {
                                "contents": [
                                  {
                                    "chipCloudChipRenderer": {
                                      "text": { "runs": [ { "text": "Todos" } ] },
                                      "isSelected": true
                                    }
                                  },
                                  {
                                    "chipCloudChipRenderer": {
                                      "text": { "simpleText": "Videojuegos" },
                                      "isSelected": false,
                                      "navigationEndpoint": {
                                        "continuationCommand": { "token": "chip_gaming_token" }
                                      }
                                    }
                                  }
                                ]
                              }
                            },
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "lockupViewModel": {
                                      "contentId": "dQw4w9WgXcQ",
                                      "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                      "contentImage": {
                                        "thumbnailViewModel": {
                                          "image": {
                                            "sources": [
                                              { "url": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", "width": 1280 }
                                            ]
                                          },
                                          "overlays": [
                                            {
                                              "thumbnailOverlayBadgeViewModel": {
                                                "thumbnailBadges": [
                                                  {
                                                    "thumbnailBadgeViewModel": {
                                                      "text": "12:34"
                                                    }
                                                  }
                                                ]
                                              }
                                            }
                                          ]
                                        }
                                      },
                                      "metadata": {
                                        "lockupMetadataViewModel": {
                                          "title": { "content": "Video de prueba" },
                                          "metadata": {
                                            "contentMetadataViewModel": {
                                              "metadataRows": [
                                                { "metadataParts": [ { "text": { "content": "Canal Test" } } ] },
                                                { "metadataParts": [ { "text": { "content": "150 K vistas" } }, { "text": { "content": "hace 2 días" } } ] }
                                              ]
                                            }
                                          }
                                        }
                                      }
                                    }
                                  }
                                }
                              },
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "lockupViewModel": {
                                      "contentId": "PL1234567890",
                                      "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                      "metadata": {
                                        "lockupMetadataViewModel": {
                                          "title": { "content": "Mix ignorado" }
                                        }
                                      }
                                    }
                                  }
                                }
                              },
                              {
                                "richSectionRenderer": {
                                  "content": {
                                    "richShelfRenderer": {
                                      "contents": [
                                        {
                                          "richItemRenderer": {
                                            "content": {
                                              "shortsLockupViewModel": {
                                                "onTap": {
                                                  "innertubeCommand": {
                                                    "reelWatchEndpoint": { "videoId": "abcdefghijk" }
                                                  }
                                                },
                                                "overlayMetadata": {
                                                  "primaryText": { "content": "Short épico" },
                                                  "secondaryText": { "content": "1.2 M de vistas" }
                                                },
                                                "thumbnail": {
                                                  "sources": [
                                                    { "url": "https://i.ytimg.com/vi/abcdefghijk/oar2.jpg", "width": 720 }
                                                  ]
                                                }
                                              }
                                            }
                                          }
                                        }
                                      ]
                                    }
                                  }
                                }
                              },
                              {
                                "continuationItemRenderer": {
                                  "continuationEndpoint": {
                                    "continuationCommand": { "token": "next_home_page_token" }
                                  }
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

        val root = Json.parseToJsonElement(payload).jsonObject
        val page = TSukiInnerTubeClient.getInstance().parseWebGridFeedResponse(root, isContinuation = false)

        assertEquals(2, page.chips.size)
        assertEquals("Todos", page.chips[0].title)
        assertTrue(page.chips[0].isSelected)
        assertEquals("Videojuegos", page.chips[1].title)
        assertEquals("chip_gaming_token", page.chips[1].continuationToken)
        assertFalse(page.chips[1].isSelected)

        assertEquals(1, page.tracks.size)
        assertEquals("dQw4w9WgXcQ", page.tracks[0].id)
        assertEquals("Video de prueba", page.tracks[0].title)
        assertEquals(12 * 60 + 34, page.tracks[0].durationSeconds)

        assertEquals(1, page.shorts.size)
        assertEquals("abcdefghijk", page.shorts[0].id)
        assertTrue(page.shorts[0].isShort)
        assertEquals("Short épico", page.shorts[0].title)

        assertEquals("next_home_page_token", page.continuation)
    }

    @Test
    fun parseWebGridFeedResponse_handlesReloadAndAppendContinuations() {
        val reloadPayload = """
            {
              "onResponseReceivedActions": [
                {
                  "reloadContinuationItemsCommand": {
                    "slot": "RELOAD_CONTINUATION_SLOT_BODY",
                    "continuationItems": [
                      {
                        "richItemRenderer": {
                          "content": {
                            "videoRenderer": {
                              "videoId": "12345678901",
                              "title": { "simpleText": "Video de chip" },
                              "ownerText": { "runs": [ { "text": "Gamer" } ] },
                              "lengthText": { "simpleText": "05:00" }
                            }
                          }
                        }
                      },
                      {
                        "continuationItemRenderer": {
                          "continuationEndpoint": {
                            "continuationCommand": { "token": "chip_next_token" }
                          }
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val client = TSukiInnerTubeClient.getInstance()
        val reloadPage = client.parseWebGridFeedResponse(Json.parseToJsonElement(reloadPayload).jsonObject, isContinuation = true)
        assertEquals(1, reloadPage.tracks.size)
        assertEquals("12345678901", reloadPage.tracks[0].id)
        assertEquals("chip_next_token", reloadPage.continuation)

        val appendPayload = """
            {
              "onResponseReceivedActions": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "richItemRenderer": {
                          "content": {
                            "videoRenderer": {
                              "videoId": "98765432109",
                              "title": { "simpleText": "Video siguiente" },
                              "ownerText": { "runs": [ { "text": "Creator" } ] },
                              "lengthText": { "simpleText": "03:20" }
                            }
                          }
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val appendPage = client.parseWebGridFeedResponse(Json.parseToJsonElement(appendPayload).jsonObject, isContinuation = true)
        assertEquals(1, appendPage.tracks.size)
        assertEquals("98765432109", appendPage.tracks[0].id)
        assertNull(appendPage.continuation)
    }
}
