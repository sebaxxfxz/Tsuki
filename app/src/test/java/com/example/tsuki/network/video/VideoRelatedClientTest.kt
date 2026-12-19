package com.example.tsuki.network.video

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRelatedClientTest {

    @Test
    fun parseRelatedPageFromWatchNext_extractsChannelIdAndNormalizedAvatarForLockupAndCompact() {
        val raw = """
        {
          "contents": {
            "twoColumnWatchNextResults": {
              "secondaryResults": {
                "secondaryResults": {
                  "results": [
                    {
                      "lockupViewModel": {
                        "contentId": "vidLockup01",
                        "contentImage": {
                          "thumbnailViewModel": {
                            "image": {
                              "sources": [
                                { "url": "//i.ytimg.com/vi/vidLockup01/hqdefault.jpg", "width": 480 }
                              ]
                            }
                          }
                        },
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "Lockup Title" },
                            "image": {
                              "decoratedAvatarViewModel": {
                                "avatar": {
                                  "avatarViewModel": {
                                    "image": {
                                      "sources": [
                                        { "url": "//yt3.ggpht.com/lockup_avatar=s88", "width": 88 }
                                      ]
                                    }
                                  }
                                },
                                "rendererContext": {
                                  "commandContext": {
                                    "onTap": {
                                      "innertubeCommand": {
                                        "browseEndpoint": { "browseId": "UClockupChannel1234567890" }
                                      }
                                    }
                                  }
                                }
                              }
                            },
                            "metadata": {
                              "contentMetadataViewModel": {
                                "metadataRows": [
                                  { "metadataParts": [ { "text": { "content": "Canal Lockup" } } ] }
                                ]
                              }
                            }
                          }
                        }
                      }
                    },
                    {
                      "compactVideoRenderer": {
                        "videoId": "vidCompact2",
                        "title": { "simpleText": "Compact Title" },
                        "shortBylineText": {
                          "runs": [
                            {
                              "text": "Canal Compact",
                              "navigationEndpoint": {
                                "browseEndpoint": { "browseId": "UCcompactChannel123456789" }
                              }
                            }
                          ]
                        },
                        "thumbnail": {
                          "thumbnails": [
                            { "url": "//i.ytimg.com/vi/vidCompact2/hqdefault.jpg", "width": 480 }
                          ]
                        },
                        "channelThumbnail": {
                          "thumbnails": [
                            { "url": "//yt3.ggpht.com/compact_avatar=s68", "width": 68 }
                          ]
                        }
                      }
                    }
                  ]
                }
              }
            }
          }
        }
        """.trimIndent()

        val page = parseRelatedPageFromWatchNext(Json.parseToJsonElement(raw))
        assertEquals(2, page.videos.size)

        val lockup = page.videos[0]
        assertEquals("vidLockup01", lockup.id)
        assertEquals("UClockupChannel1234567890", lockup.channelId)
        assertEquals("https://yt3.ggpht.com/lockup_avatar=s88", lockup.channelAvatarUrl)
        assertEquals("https://i.ytimg.com/vi/vidLockup01/hqdefault.jpg", lockup.thumbnailUrl)

        val compact = page.videos[1]
        assertEquals("vidCompact2", compact.id)
        assertEquals("UCcompactChannel123456789", compact.channelId)
        assertEquals("https://yt3.ggpht.com/compact_avatar=s68", compact.channelAvatarUrl)
        assertEquals("https://i.ytimg.com/vi/vidCompact2/hqdefault.jpg", compact.thumbnailUrl)
    }

    @Test
    fun parseRelatedPageFromWatchNext_extractsDurationViewsPublishedAndContinuation() {
        val raw = """
        {
          "contents": {
            "twoColumnWatchNextResults": {
              "secondaryResults": {
                "secondaryResults": {
                  "results": [
                    {
                      "lockupViewModel": {
                        "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                        "contentId": "hUYP14z7zOQ",
                        "contentImage": {
                          "thumbnailViewModel": {
                            "image": {
                              "sources": [
                                { "url": "https://i.ytimg.com/vi/hUYP14z7zOQ/hq720.jpg", "width": 720 }
                              ]
                            },
                            "overlays": [
                              {
                                "thumbnailBottomOverlayViewModel": {
                                  "badges": [
                                    { "thumbnailBadgeViewModel": { "text": "12:34" } }
                                  ]
                                }
                              }
                            ]
                          }
                        },
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "Video Bottom Badge" },
                            "image": {
                              "decoratedAvatarViewModel": {
                                "avatar": {
                                  "avatarViewModel": {
                                    "image": {
                                      "sources": [
                                        { "url": "//yt3.ggpht.com/mrbeast=s88", "width": 88 }
                                      ]
                                    }
                                  }
                                },
                                "rendererContext": {
                                  "commandContext": {
                                    "onTap": {
                                      "innertubeCommand": {
                                        "browseEndpoint": { "browseId": "UCX6OQ3DkcsbYNE6H8uQQuVA" }
                                      }
                                    }
                                  }
                                }
                              }
                            },
                            "metadata": {
                              "contentMetadataViewModel": {
                                "metadataRows": [
                                  { "metadataParts": [ { "text": { "content": "MrBeast" } } ] },
                                  { "metadataParts": [
                                      { "text": { "content": "47 M" } },
                                      { "text": { "content": "hace 2 d" } }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                      }
                    },
                    {
                      "lockupViewModel": {
                        "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                        "contentId": "ZstUEDStr44",
                        "contentImage": {
                          "thumbnailViewModel": {
                            "image": {
                              "sources": [
                                { "url": "https://i.ytimg.com/vi/ZstUEDStr44/hq720.jpg", "width": 720 }
                              ]
                            },
                            "overlays": [
                              {
                                "thumbnailOverlayBadgeViewModel": {
                                  "thumbnailBadges": [
                                    { "thumbnailBadgeViewModel": { "text": "1:02:03" } }
                                  ]
                                }
                              }
                            ]
                          }
                        },
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "Video Overlay Badge" },
                            "metadata": {
                              "contentMetadataViewModel": {
                                "metadataRows": [
                                  { "metadataParts": [ { "text": { "content": "Canal Dos" } } ] },
                                  { "metadataParts": [
                                      { "text": { "content": "2,2 M" } },
                                      { "text": { "content": "hace 6 d" } }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                      }
                    },
                    {
                      "continuationItemRenderer": {
                        "continuationEndpoint": {
                          "continuationCommand": { "token": "CONT_TOKEN_ABC" }
                        }
                      }
                    }
                  ]
                }
              }
            }
          }
        }
        """.trimIndent()

        val page = parseRelatedPageFromWatchNext(Json.parseToJsonElement(raw))
        assertEquals(2, page.videos.size)
        assertEquals("CONT_TOKEN_ABC", page.continuation)

        val first = page.videos[0]
        assertEquals("hUYP14z7zOQ", first.id)
        assertEquals("Video Bottom Badge", first.title)
        assertEquals("MrBeast", first.author)
        assertEquals("12:34", first.durationText)
        assertEquals(754, first.durationSeconds)
        assertEquals("47 M", first.viewCountText)
        assertEquals("hace 2 d", first.publishedTimeText)
        assertEquals("UCX6OQ3DkcsbYNE6H8uQQuVA", first.channelId)
        assertEquals("https://yt3.ggpht.com/mrbeast=s88", first.channelAvatarUrl)

        val second = page.videos[1]
        assertEquals("ZstUEDStr44", second.id)
        assertEquals("1:02:03", second.durationText)
        assertEquals(3723, second.durationSeconds)
        assertEquals("2,2 M", second.viewCountText)
        assertEquals("hace 6 d", second.publishedTimeText)
    }

    @Test
    fun parseRelatedPageFromWatchNext_filtersNonVideosAndSupportsCompactAutoplay() {
        val raw = """
        {
          "contents": {
            "twoColumnWatchNextResults": {
              "secondaryResults": {
                "secondaryResults": {
                  "results": [
                    {
                      "lockupViewModel": {
                        "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                        "contentId": "PL1234567890",
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "Playlist Skip" }
                          }
                        }
                      }
                    },
                    {
                      "lockupViewModel": {
                        "contentType": "LOCKUP_CONTENT_TYPE_RADIO",
                        "contentId": "RDdQw4w9WgXcQ",
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "Radio Skip" }
                          }
                        }
                      }
                    },
                    {
                      "lockupViewModel": {
                        "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                        "contentId": "blankTitle1",
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "   " }
                          }
                        }
                      }
                    },
                    {
                      "compactAutoplayRenderer": {
                        "contents": [
                          {
                            "compactVideoRenderer": {
                              "videoId": "autoPlayV11",
                              "title": { "simpleText": "Autoplay Video" },
                              "shortBylineText": { "simpleText": "Canal Auto" },
                              "lengthText": { "simpleText": "4:20" },
                              "viewCountText": { "simpleText": "10 K" },
                              "publishedTimeText": { "simpleText": "hace 1 h" }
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
        """.trimIndent()

        val page = parseRelatedPageFromWatchNext(Json.parseToJsonElement(raw))
        assertEquals(1, page.videos.size)
        assertEquals("autoPlayV11", page.videos[0].id)
        assertEquals("Autoplay Video", page.videos[0].title)
        assertEquals(260, page.videos[0].durationSeconds)
    }

    @Test
    fun videoItemLiteToMediaTrack_preservesMetadataAndVideoFlag() {
        val item = VideoItemLite(
            id = "dQw4w9WgXcQ",
            title = "Sample Video",
            author = "Sample Channel",
            durationText = "3:33",
            durationSeconds = 213,
            viewCountText = "1 M",
            publishedTimeText = "hace 3 a",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
            channelId = "UCuAXFkgsw1L7xaCfnd5JJOw",
            channelAvatarUrl = "https://yt3.ggpht.com/avatar=s88"
        )

        val track = item.toMediaTrack()
        assertEquals("dQw4w9WgXcQ", track.id)
        assertEquals("dQw4w9WgXcQ", track.videoId)
        assertEquals("Sample Video", track.title)
        assertEquals("Sample Channel", track.artist)
        assertEquals(213_000L, track.durationMs)
        assertEquals("1 M", track.viewCountText)
        assertEquals("hace 3 a", track.publishedTimeText)
        assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", track.channelId)
        assertEquals("https://yt3.ggpht.com/avatar=s88", track.channelThumbnailUrl)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", track.artworkUrl)
        assertTrue(track.isVideoItem)
    }
}
