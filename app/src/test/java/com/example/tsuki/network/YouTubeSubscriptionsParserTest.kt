package com.example.tsuki.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeSubscriptionsParserTest {

    @Test
    fun parseAccountChannels_parsesDirectAndCollapsibleGuideEntries() {
        val payload = """
            {
              "items": [
                {
                  "guideSubscriptionsSectionRenderer": {
                    "items": [
                      {
                        "guideEntryRenderer": {
                          "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_CHANNEL_1" } },
                          "formattedTitle": { "simpleText": "Canal Uno" },
                          "thumbnail": { "thumbnails": [ { "url": "//yt3.ggpht.com/avatar1.jpg" } ] }
                        }
                      },
                      {
                        "guideEntryRenderer": {
                          "navigationEndpoint": { "browseEndpoint": { "browseId": "FEwhat_to_watch" } },
                          "formattedTitle": { "simpleText": "Inicio" }
                        }
                      },
                      {
                        "guideCollapsibleEntryRenderer": {
                          "expandableItems": [
                            {
                              "guideEntryRenderer": {
                                "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_CHANNEL_2" } },
                                "formattedTitle": { "simpleText": "Canal Dos" },
                                "thumbnail": { "thumbnails": [ { "url": "https://yt3.ggpht.com/avatar2.jpg" } ] }
                              }
                            },
                            {
                              "guideEntryRenderer": {
                                "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_CHANNEL_3" } },
                                "title": { "runs": [ { "text": "Canal Tres" } ] },
                                "thumbnail": { "thumbnails": [ { "url": "https://yt3.ggpht.com/avatar3.jpg" } ] }
                              }
                            }
                          ]
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val channels = TSukiInnerTubeClient.getInstance().parseAccountChannels(Json.parseToJsonElement(payload))
        assertEquals(3, channels.size)
        assertEquals("UC_CHANNEL_1", channels[0].channelId)
        assertEquals("https://yt3.ggpht.com/avatar1.jpg", channels[0].avatarUrl)
        assertEquals("UC_CHANNEL_2", channels[1].channelId)
        assertEquals("Canal Dos", channels[1].channelName)
        assertEquals("UC_CHANNEL_3", channels[2].channelId)
        assertEquals("Canal Tres", channels[2].channelName)
    }

    @Test
    fun parseFEChannelsResponse_parsesInitialAndContinuation() {
        val initialPayload = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "shelfRenderer": {
                                        "content": {
                                          "expandedShelfContentsRenderer": {
                                            "items": [
                                              {
                                                "channelRenderer": {
                                                  "channelId": "UC_ALPHA_001",
                                                  "title": { "simpleText": "MrBeast" },
                                                  "thumbnail": { "thumbnails": [ { "url": "//yt3.ggpht.com/mrbeast.jpg" } ] }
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
                                          "continuationCommand": { "token": "fe_channels_next_2" }
                                        }
                                      }
                                    }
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

        val client = TSukiInnerTubeClient.getInstance()
        val (firstList, nextToken) = client.parseFEChannelsResponse(Json.parseToJsonElement(initialPayload).jsonObject)
        assertEquals(1, firstList.size)
        assertEquals("UC_ALPHA_001", firstList[0].channelId)
        assertEquals("MrBeast", firstList[0].channelName)
        assertEquals("https://yt3.ggpht.com/mrbeast.jpg", firstList[0].avatarUrl)
        assertEquals("fe_channels_next_2", nextToken)

        val contPayload = """
            {
              "onResponseReceivedActions": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "channelRenderer": {
                          "channelId": "UC_BETA_002",
                          "title": { "simpleText": "Veritasium" },
                          "thumbnail": { "thumbnails": [ { "url": "https://yt3.ggpht.com/veritasium.jpg" } ] }
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val (secondList, secondToken) = client.parseFEChannelsResponse(Json.parseToJsonElement(contPayload).jsonObject)
        assertEquals(1, secondList.size)
        assertEquals("UC_BETA_002", secondList[0].channelId)
        assertNull(secondToken)
    }
}
