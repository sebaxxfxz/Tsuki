package com.example.tsuki.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeChannelParserTest {

    @Test
    fun parseChannelMetadata_extractsHeaderTabsHomeShelvesAndAboutToken() {
        val payload = """
            {
              "header": {
                "pageHeaderRenderer": {
                  "content": {
                    "pageHeaderViewModel": {
                      "title": {
                        "dynamicTextViewModel": {
                          "text": { "content": "MrBeast" }
                        }
                      },
                      "metadata": {
                        "contentMetadataViewModel": {
                          "metadataRows": [
                            { "metadataParts": [ { "text": { "content": "@MrBeast" } } ] },
                            { "metadataParts": [ { "text": { "content": "340 M de suscriptores" } }, { "text": { "content": "840 videos" } } ] }
                          ]
                        }
                      },
                      "description": {
                        "descriptionPreviewViewModel": {
                          "description": { "content": "Canal oficial" },
                          "rendererContext": {
                            "commandContext": {
                              "onTap": {
                                "innertubeCommand": {
                                  "showEngagementPanelEndpoint": {
                                    "panelIdentifier": "engagement-panel-searchable-about",
                                    "content": {
                                      "sectionListRenderer": {
                                        "contents": [
                                          {
                                            "itemSectionRenderer": {
                                              "contents": [
                                                {
                                                  "continuationItemRenderer": {
                                                    "continuationEndpoint": {
                                                      "continuationCommand": { "token": "about_cont_token_123" }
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
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "title": "Inicio",
                        "selected": true,
                        "endpoint": {
                          "browseEndpoint": {
                            "browseId": "UCX6OQ3DkcsbYNE6H8uQQuVA",
                            "canonicalBaseUrl": "/@MrBeast/featured"
                          }
                        },
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "shelfRenderer": {
                                        "title": { "runs": [ { "text": "Para ti" } ] },
                                        "content": {
                                          "horizontalListRenderer": {
                                            "items": [
                                              {
                                                "gridVideoRenderer": {
                                                  "videoId": "vid12345678",
                                                  "title": { "simpleText": "Video destacado" },
                                                  "viewCountText": { "simpleText": "10 M de vistas" }
                                                }
                                              }
                                            ]
                                          }
                                        }
                                      }
                                    },
                                    {
                                      "reelShelfRenderer": {
                                        "title": { "simpleText": "Shorts populares" },
                                        "items": [
                                          {
                                            "shortsLockupViewModel": {
                                              "onTap": {
                                                "innertubeCommand": {
                                                  "reelWatchEndpoint": { "videoId": "sht12345678" }
                                                }
                                              },
                                              "overlayMetadata": {
                                                "primaryText": { "content": "Short MrBeast" },
                                                "secondaryText": { "content": "5 M de vistas" }
                                              }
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
                        }
                      }
                    },
                    {
                      "tabRenderer": {
                        "title": "Videos",
                        "endpoint": {
                          "browseEndpoint": {
                            "browseId": "UCX6OQ3DkcsbYNE6H8uQQuVA",
                            "params": "EgZ2aWRlb3PyBgQKAjoA",
                            "canonicalBaseUrl": "/@MrBeast/videos"
                          }
                        }
                      }
                    },
                    {
                      "tabRenderer": {
                        "title": "Shorts",
                        "endpoint": {
                          "browseEndpoint": {
                            "browseId": "UCX6OQ3DkcsbYNE6H8uQQuVA",
                            "canonicalBaseUrl": "/@MrBeast/shorts"
                          }
                        }
                      }
                    },
                    {
                      "tabRenderer": {
                        "title": "En directo",
                        "endpoint": {
                          "browseEndpoint": {
                            "browseId": "UCX6OQ3DkcsbYNE6H8uQQuVA",
                            "canonicalBaseUrl": "/@MrBeast/streams"
                          }
                        }
                      }
                    },
                    {
                      "tabRenderer": {
                        "title": "Listas",
                        "endpoint": {
                          "browseEndpoint": {
                            "browseId": "UCX6OQ3DkcsbYNE6H8uQQuVA",
                            "canonicalBaseUrl": "/@MrBeast/playlists"
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val meta = TSukiInnerTubeClient.getInstance().parseChannelMetadata(Json.parseToJsonElement(payload), "UCX6OQ3DkcsbYNE6H8uQQuVA")
        assertEquals("MrBeast", meta.title)
        assertEquals("@MrBeast", meta.handle)
        assertEquals("340 M de suscriptores", meta.subscriberText)
        assertEquals("840 videos", meta.videoCountText)
        assertEquals("about_cont_token_123", meta.aboutContinuationToken)
        assertEquals(5, meta.availableTabs.size)
        assertEquals(2, meta.homeShelves.size)
        assertEquals("Para ti", meta.homeShelves[0].title)
        assertEquals("vid12345678", meta.homeShelves[0].tracks[0].id)
        assertTrue(meta.homeShelves[1].isShortsShelf)
        assertEquals("sht12345678", meta.homeShelves[1].tracks[0].id)
    }

    @Test
    fun parseChannelAboutResponse_extractsStatsAndLinks() {
        val payload = """
            {
              "onResponseReceivedEndpoints": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "aboutChannelRenderer": {
                          "metadata": {
                            "aboutChannelViewModel": {
                              "description": "Descripción completa del canal.",
                              "viewCountText": "65,000,000,000 vistas",
                              "joinedDateText": { "content": "Se unió el 19 feb 2012" },
                              "country": "Estados Unidos",
                              "links": [
                                {
                                  "channelExternalLinkViewModel": {
                                    "title": { "content": "Tienda" },
                                    "link": { "content": "mrbeast.store" }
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
              ]
            }
        """.trimIndent()

        val about = TSukiInnerTubeClient.getInstance().parseChannelAboutResponse(Json.parseToJsonElement(payload).jsonObject)
        assertEquals("Descripción completa del canal.", about.description)
        assertEquals("65,000,000,000 vistas", about.viewCountText)
        assertEquals("Se unió el 19 feb 2012", about.joinedDateText)
        assertEquals("Estados Unidos", about.country)
        assertEquals(1, about.links.size)
        assertEquals("Tienda", about.links[0].title)
        assertEquals("https://mrbeast.store", about.links[0].url)
    }

    @Test
    fun parseChannelTabResponse_extractsSortChipsReloadAndShorts() {
        val client = TSukiInnerTubeClient.getInstance()
        val initialVideos = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "selected": true,
                        "content": {
                          "richGridRenderer": {
                            "header": {
                              "feedFilterChipBarRenderer": {
                                "contents": [
                                  {
                                    "chipCloudChipRenderer": {
                                      "text": { "simpleText": "Recientes" },
                                      "isSelected": true,
                                      "navigationEndpoint": { "continuationCommand": { "token": "sort_recent" } }
                                    }
                                  },
                                  {
                                    "chipCloudChipRenderer": {
                                      "text": { "simpleText": "Populares" },
                                      "isSelected": false,
                                      "navigationEndpoint": { "continuationCommand": { "token": "sort_popular" } }
                                    }
                                  }
                                ]
                              }
                            },
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "videoRenderer": {
                                      "videoId": "abc12345678",
                                      "title": { "simpleText": "Video Reciente" },
                                      "lengthText": { "simpleText": "10:00" }
                                    }
                                  }
                                }
                              },
                              {
                                "continuationItemRenderer": {
                                  "continuationEndpoint": { "continuationCommand": { "token": "page_2_token" } }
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

        val page1 = client.parseChannelTabResponse(Json.parseToJsonElement(initialVideos).jsonObject, TSukiInnerTubeClient.ChannelTabKind.VIDEOS, false)
        assertEquals(2, page1.sortChips.size)
        assertEquals("Populares", page1.sortChips[1].title)
        assertEquals(1, page1.tracks.size)
        assertEquals("page_2_token", page1.continuation)

        val reloadPopular = """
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
                              "videoId": "pop12345678",
                              "title": { "simpleText": "Video Más Popular" },
                              "lengthText": { "simpleText": "15:20" }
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

        val popPage = client.parseChannelTabResponse(Json.parseToJsonElement(reloadPopular).jsonObject, TSukiInnerTubeClient.ChannelTabKind.VIDEOS, true)
        assertEquals(1, popPage.tracks.size)
        assertEquals("pop12345678", popPage.tracks[0].id)

        val shortsPayload = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "selected": true,
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "shortsLockupViewModel": {
                                      "onTap": {
                                        "innertubeCommand": {
                                          "reelWatchEndpoint": { "videoId": "shr12345678" }
                                        }
                                      },
                                      "overlayMetadata": {
                                        "primaryText": { "content": "Short del canal" }
                                      }
                                    }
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

        val shortsPage = client.parseChannelTabResponse(Json.parseToJsonElement(shortsPayload).jsonObject, TSukiInnerTubeClient.ChannelTabKind.SHORTS, false)
        assertEquals(1, shortsPage.tracks.size)
        assertTrue(shortsPage.tracks[0].isShort)
    }

    private fun channelPlaylists(items: String) =
        TSukiInnerTubeClient.getInstance().parseChannelPlaylists(Json.parseToJsonElement("""{"items":[$items]}"""))

    @Test
    fun parseChannelPlaylists_extractsCollectionThumbnailAndBadgeFromLockupViewModel() {
        val playlist = channelPlaylists(
            """
            {"lockupViewModel": {
              "contentId": "PLmixeo", "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
              "contentImage": {"collectionThumbnailViewModel": {"primaryThumbnail": {"thumbnailViewModel": {
                "image": {"sources": [
                  {"url": "//i.ytimg.com/vi/a/big.jpg", "width": 480},
                  {"url": "//i.ytimg.com/vi/a/small.jpg", "width": 168}
                ]},
                "overlays": [{"thumbnailOverlayBadgeViewModel": {"thumbnailBadges": [
                  {"thumbnailBadgeViewModel": {"text": "18 videos"}}
                ]}}]
              }}}},
              "metadata": {"lockupMetadataViewModel": {
                "title": {"content": "MIXEO"},
                "metadata": {"contentMetadataViewModel": {"metadataRows": [
                  {"metadataParts": [{"text": {"content": "Ver lista de reproducción completa"}}]}
                ]}}
              }}
            }},
            {"lockupViewModel": {
              "contentId": "abcdefghijk", "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
              "metadata": {"lockupMetadataViewModel": {"title": {"content": "Video"}}}
            }}
            """
        ).single()

        assertEquals("https://i.ytimg.com/vi/a/big.jpg", playlist.thumbnailUrl)
        assertEquals("18 videos", playlist.videoCountText)
    }

    @Test
    fun parseChannelPlaylists_fallsBackToWatchEndpointVideoIdWhenContentImageMissing() {
        val playlist = channelPlaylists(
            """
            {"lockupViewModel": {
              "contentId": "PLhouse",
              "metadata": {"lockupMetadataViewModel": {"title": {"content": "HOUSE"}}},
              "rendererContext": {"commandContext": {"onTap": {"innertubeCommand": {"watchEndpoint": {"videoId": "dQw4w9WgXcQ"}}}}}
            }}
            """
        ).single()

        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", playlist.thumbnailUrl)
    }

    @Test
    fun parseChannelPlaylists_extractsGridPlaylistRendererVariants() {
        val playlists = channelPlaylists(
            """
            {"gridPlaylistRenderer": {
              "playlistId": "PL1", "title": {"runs": [{"text": "Uno"}]},
              "thumbnails": [{"thumbnails": [{"url": "//i.ytimg.com/1.jpg"}]}],
              "videoCountText": {"runs": [{"text": "12"}, {"text": " videos"}]}
            }},
            {"gridPlaylistRenderer": {
              "playlistId": "PL2", "title": {"simpleText": "Dos"},
              "thumbnailRenderer": {"playlistVideoThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "//i.ytimg.com/2.jpg"}]}}},
              "videoCountShortText": {"simpleText": "7"}
            }}
            """
        )

        assertEquals(listOf("https://i.ytimg.com/1.jpg", "https://i.ytimg.com/2.jpg"), playlists.map { it.thumbnailUrl })
        assertEquals(listOf("12 videos", "7 videos"), playlists.map { it.videoCountText })
    }

    @Test
    fun parseChannelPlaylists_extractsLegacyPlaylistRendererAndDeduplicatesPreferringThumbnail() {
        val playlist = channelPlaylists(
            """
            {"playlistRenderer": {"playlistId": "PLdup", "title": {"simpleText": "Dup"}}},
            {"compactPlaylistRenderer": {
              "playlistId": "PLdup", "title": {"simpleText": "Dup"},
              "thumbnail": {"thumbnails": [{"url": "https://i.ytimg.com/dup.jpg"}]}
            }}
            """
        ).single()

        assertEquals("https://i.ytimg.com/dup.jpg", playlist.thumbnailUrl)
    }

    @Test
    fun parseChannelPlaylists_findsLockupNestedDirectlyInsideAnotherObject() {
        val playlist = channelPlaylists(
            """
            {"richItemRenderer": {"content": {"lockupViewModel": {
              "contentId": "PLnested",
              "metadata": {"lockupMetadataViewModel": {"title": {"content": "Anidada"}}}
            }}}}
            """
        ).single()

        assertEquals("PLnested", playlist.id)
    }
}
