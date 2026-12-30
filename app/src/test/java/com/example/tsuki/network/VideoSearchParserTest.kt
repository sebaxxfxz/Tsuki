package com.example.tsuki.network

import com.example.tsuki.search.VideoSearchItem
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSearchParserTest {

    private val client = TSukiInnerTubeClient.getInstance()

    @Test
    fun parsesInitialVideoChannelPlaylistLockupDidYouMeanAndContinuation() {
        val fixture = Json.parseToJsonElement(
            """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "showingResultsForRenderer": {
                                  "correctedQuery": {
                                    "runs": [{"text": "daft"}, {"text": " "}, {"text": "punk"}]
                                  }
                                }
                              },
                              {
                                "channelRenderer": {
                                  "channelId": "UC_kRDKYrUlrbtrSiyu5Tflg",
                                  "title": {"simpleText": "Daft Punk"},
                                  "thumbnail": {"thumbnails": [{"url": "//yt3.ggpht.com/avatar.jpg"}]},
                                  "subscriberCountText": {"simpleText": "4.5M subscribers"},
                                  "videoCountText": {"simpleText": "120 videos"},
                                  "descriptionSnippet": {"runs": [{"text": "Official channel"}]}
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "FGBhQbmPwH8",
                                  "title": {"runs": [{"text": "One More Time"}]},
                                  "ownerText": {
                                    "runs": [
                                      {
                                        "text": "Daft Punk",
                                        "navigationEndpoint": {"browseEndpoint": {"browseId": "UC_kRDKYrUlrbtrSiyu5Tflg"}}
                                      }
                                    ]
                                  },
                                  "lengthText": {"simpleText": "5:21"},
                                  "viewCountText": {"simpleText": "500M views"},
                                  "publishedTimeText": {"simpleText": "10 years ago"},
                                  "thumbnail": {"thumbnails": [{"url": "https://i.ytimg.com/vi/FGBhQbmPwH8/hqdefault.jpg"}]}
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "FGBhQbmPwH8",
                                  "title": {"runs": [{"text": "One More Time Duplicate"}]},
                                  "ownerText": {"runs": [{"text": "Daft Punk"}]}
                                }
                              },
                              {
                                "playlistRenderer": {
                                  "playlistId": "PL1234567890",
                                  "title": {"simpleText": "Discovery Full"},
                                  "shortBylineText": {"runs": [{"text": "Daft Punk"}]},
                                  "videoCount": "14",
                                  "thumbnails": [{"thumbnails": [{"url": "https://i.ytimg.com/vi/pl/hq.jpg"}]}]
                                }
                              },
                              {
                                "lockupViewModel": {
                                  "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                  "contentId": "PLSdoVPM5WnndLX6Ngmb8wktMF61dJirKl",
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": {"content": "Daft Punk Official Videos"},
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            {"metadataParts": [{"text": {"content": "Daft Punk"}}]}
                                          ]
                                        }
                                      }
                                    }
                                  },
                                  "contentImage": {
                                    "collectionThumbnailViewModel": {
                                      "primaryThumbnail": {
                                        "thumbnailViewModel": {
                                          "image": {
                                            "sources": [{"url": "https://i.ytimg.com/vi/lockup/hq.jpg", "width": 480}]
                                          }
                                        }
                                      }
                                    }
                                  }
                                }
                              },
                              {
                                "lockupViewModel": {
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "contentId": "a5uQMwRMHcs",
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": {"content": "Instant Crush"},
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            {"metadataParts": [{"text": {"content": "Daft Punk"}}, {"text": {"content": "600M views"}}]}
                                          ]
                                        }
                                      }
                                    }
                                  },
                                  "contentImage": {
                                    "thumbnailViewModel": {
                                      "image": {
                                        "sources": [{"url": "https://i.ytimg.com/vi/a5uQMwRMHcs/hq.jpg", "width": 480}]
                                      }
                                    }
                                  }
                                }
                              }
                            ]
                          }
                        },
                        {
                          "continuationItemRenderer": {
                            "continuationEndpoint": {
                              "continuationCommand": {"token": "CONT_TOKEN_PAGE_2"}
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
        )

        val page = client.parseVideoSearchPage(fixture)
        assertEquals("daft punk", page.didYouMean)
        assertEquals("CONT_TOKEN_PAGE_2", page.continuation)
        assertEquals(5, page.items.size)

        val channel = page.items[0] as VideoSearchItem.Channel
        assertEquals("UC_kRDKYrUlrbtrSiyu5Tflg", channel.channel.channelId)
        assertEquals("Daft Punk", channel.channel.name)
        assertEquals("https://yt3.ggpht.com/avatar.jpg", channel.channel.avatarUrl)

        val video1 = page.items[1] as VideoSearchItem.Video
        assertEquals("FGBhQbmPwH8", video1.track.videoId)
        assertEquals("One More Time", video1.track.title)
        assertEquals(321, video1.track.durationSeconds)
        assertTrue(video1.track.isVideoItem)

        val playlist1 = page.items[2] as VideoSearchItem.Playlist
        assertEquals("PL1234567890", playlist1.playlist.id)
        assertEquals("Discovery Full", playlist1.playlist.title)

        val playlist2 = page.items[3] as VideoSearchItem.Playlist
        assertEquals("PLSdoVPM5WnndLX6Ngmb8wktMF61dJirKl", playlist2.playlist.id)
        assertEquals("Daft Punk Official Videos", playlist2.playlist.title)

        val video2 = page.items[4] as VideoSearchItem.Video
        assertEquals("a5uQMwRMHcs", video2.track.videoId)
        assertEquals("Instant Crush", video2.track.title)
    }

    @Test
    fun parsesContinuationAppendItemsAndEndsWithoutToken() {
        val contFixture = Json.parseToJsonElement(
            """
            {
              "onResponseReceivedCommands": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "itemSectionRenderer": {
                          "contents": [
                            {
                              "videoRenderer": {
                                "videoId": "ymei0DFQZMU",
                                "title": {"runs": [{"text": "Around the World"}]},
                                "ownerText": {"runs": [{"text": "Daft Punk"}]},
                                "lengthText": {"simpleText": "4:02"}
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
        )

        val page = client.parseVideoSearchPage(contFixture)
        assertEquals(1, page.items.size)
        assertEquals("ymei0DFQZMU", (page.items.first() as VideoSearchItem.Video).track.videoId)
        assertNull(page.continuation)
    }

    @Test
    fun playlistParsersNormalizeThumbnailsAndReadThumbnailRenderer() {
        val page = client.parseVideoSearchPage(
            Json.parseToJsonElement(
                """
                {"contents": {"twoColumnSearchResultsRenderer": {"primaryContents": {"sectionListRenderer": {"contents": [
                  {"itemSectionRenderer": {"contents": [
                    {"lockupViewModel": {
                      "contentId": "PL1", "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                      "metadata": {"lockupMetadataViewModel": {"title": {"content": "Uno"}}},
                      "contentImage": {"collectionThumbnailViewModel": {"primaryThumbnail": {"thumbnailViewModel": {
                        "image": {"sources": [{"url": "//i.ytimg.com/1.jpg", "width": 480}]}
                      }}}}
                    }},
                    {"playlistRenderer": {
                      "playlistId": "PL2", "title": {"simpleText": "Dos"},
                      "thumbnailRenderer": {"playlistVideoThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "//i.ytimg.com/2.jpg"}]}}}
                    }}
                  ]}}
                ]}}}}}
                """
            )
        )

        assertEquals(
            listOf("https://i.ytimg.com/1.jpg", "https://i.ytimg.com/2.jpg"),
            page.items.map { (it as VideoSearchItem.Playlist).playlist.thumbnailUrl }
        )
    }
}
