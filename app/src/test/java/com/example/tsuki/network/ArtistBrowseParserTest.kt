package com.example.tsuki.network

import com.example.tsuki.artist.ArtistReleaseKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistBrowseParserTest {

    private val client = TSukiInnerTubeClient.getInstance()

    private fun songItem(title: String, artist: String, videoId: String): String = """
        {"musicResponsiveListItemRenderer": {
            "flexColumns": [
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "$title"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "$artist"}]}}}
            ],
            "navigationEndpoint": {"watchEndpoint": {"videoId": "$videoId"}},
            "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"}]}}}
        }}
    """.trimIndent()

    private fun releaseItem(title: String, browseId: String, subtitle: String): String = """
        {"musicTwoRowItemRenderer": {
            "title": {"runs": [{"text": "$title"}]},
            "subtitle": {"runs": [{"text": "$subtitle"}]},
            "navigationEndpoint": {"browseEndpoint": {"browseId": "$browseId"}},
            "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://example.com/$browseId.jpg"}]}}}
        }}
    """.trimIndent()

    private fun relatedArtistItem(name: String, channelId: String): String = """
        {"musicTwoRowItemRenderer": {
            "title": {"runs": [{"text": "$name"}]},
            "subtitle": {"runs": [{"text": "1M subscribers"}]},
            "navigationEndpoint": {"browseEndpoint": {"browseId": "$channelId"}},
            "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://example.com/$channelId.jpg"}]}}}
        }}
    """.trimIndent()

    private fun videoItem(title: String, videoId: String): String = """
        {"musicTwoRowItemRenderer": {
            "title": {"runs": [{"text": "$title"}]},
            "subtitle": {"runs": [{"text": "Official Video"}]},
            "navigationEndpoint": {"watchEndpoint": {"videoId": "$videoId"}},
            "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://example.com/$videoId.jpg"}]}}}
        }}
    """.trimIndent()

    private fun playlistItem(title: String, playlistBrowseId: String): String = """
        {"musicTwoRowItemRenderer": {
            "title": {"runs": [{"text": "$title"}]},
            "subtitle": {"runs": [{"text": "Playlist"}]},
            "navigationEndpoint": {"browseEndpoint": {"browseId": "$playlistBrowseId"}},
            "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://example.com/$playlistBrowseId.jpg"}]}}}
        }}
    """.trimIndent()

    @Test
    fun parsesImmersiveHeaderDiscographyAndIgnoresNonMusicShelves() {
        val raw = """
            {
                "header": {"musicImmersiveHeaderRenderer": {
                    "title": {"runs": [{"text": "Daft Punk"}]},
                    "subtitle": {"runs": [{"text": "24.8M monthly listeners"}]},
                    "subscriptionButton": {"subscribeButtonRenderer": {
                        "channelId": "UC_kRDKYrUlrbtrSiyu5Tflg",
                        "longSubscriberCountText": {"runs": [{"text": "4.2M subscribers"}]}
                    }},
                    "startRadioButton": {"buttonRenderer": {
                        "navigationEndpoint": {"watchPlaylistEndpoint": {"playlistId": "RDEM_daft_radio"}}
                    }},
                    "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [
                        {"url": "https://example.com/small.jpg"},
                        {"url": "https://example.com/large.jpg"}
                    ]}}}
                }},
                "contents": {"singleColumnBrowseResultsRenderer": {"tabs": [{"tabRenderer": {"content": {
                    "sectionListRenderer": {"contents": [
                        {"musicShelfRenderer": {
                            "title": {"runs": [{"text": "Songs"}]},
                            "bottomEndpoint": {"browseEndpoint": {"browseId": "VLOLAK5uy_songs"}},
                            "contents": [
                                ${songItem("One More Time", "Daft Punk", "FGBhQbmPwH8")},
                                ${songItem("Get Lucky", "Daft Punk", "5NV6Rdv1a3I")},
                                {"continuationItemRenderer": {"trigger": "CONTINUATION_TRIGGER_ON_ITEM_SHOWN"}}
                            ]
                        }},
                        {"musicCarouselShelfRenderer": {
                            "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Albums"}]}}},
                            "contents": [
                                ${releaseItem("Discovery", "MPREb_discovery1", "Album • 2001")},
                                ${releaseItem("Random Access Memories", "MPREb_ram000002", "2013")}
                            ]
                        }},
                        {"musicCarouselShelfRenderer": {
                            "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Singles & EPs"}]}}},
                            "contents": [
                                ${releaseItem("Instant Crush", "MPREb_single001", "Single • 2013")},
                                ${releaseItem("Tron Legacy EP", "MPREb_ep0000001", "EP • 2011")}
                            ]
                        }},
                        {"musicCarouselShelfRenderer": {
                            "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Recopilatorios"}]}}},
                            "contents": [
                                ${releaseItem("Musique Vol. 1", "MPREb_comp00001", "2006")}
                            ]
                        }},
                        {"musicCarouselShelfRenderer": {
                            "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Videos"}]}}},
                            "contents": [
                                ${videoItem("Around The World", "K0HSD_i2DvA")}
                            ]
                        }},
                        {"musicCarouselShelfRenderer": {
                            "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Featured on"}]}}},
                            "contents": [
                                ${playlistItem("French Touch Essentials", "VLPL_featured_1")}
                            ]
                        }},
                        {"musicCarouselShelfRenderer": {
                            "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Fans might also like"}]}}},
                            "contents": [
                                ${relatedArtistItem("Justice", "UC_justice_12345")}
                            ]
                        }}
                    ]}
                }}}]}}
            }
        """.trimIndent()

        val page = client.parseArtistBrowse(Json.parseToJsonElement(raw).jsonObject, "UC_kRDKYrUlrbtrSiyu5Tflg")
        assertNotNull(page)
        page!!
        assertEquals("Daft Punk", page.name)
        assertEquals("https://example.com/large.jpg", page.avatarUrl)
        assertEquals("24.8M monthly listeners", page.monthlyListenersText)
        assertEquals("4.2M subscribers", page.subscriberText)
        assertEquals("UC_kRDKYrUlrbtrSiyu5Tflg", page.channelId)
        assertEquals("RDEM_daft_radio", page.radioPlaylistId)
        assertEquals("VLOLAK5uy_songs", page.topSongsPlaylistId)
        assertEquals("Songs", page.topSongsSectionTitle)
        assertEquals(2, page.topSongs.size)

        val albums = page.releases.filter { it.kind == ArtistReleaseKind.ALBUM }
        val singles = page.releases.filter { it.kind == ArtistReleaseKind.SINGLE }
        val eps = page.releases.filter { it.kind == ArtistReleaseKind.EP }
        val compilations = page.releases.filter { it.kind == ArtistReleaseKind.COMPILATION }

        assertEquals(listOf("MPREb_discovery1", "MPREb_ram000002"), albums.map { it.album.browseId })
        assertEquals(listOf("MPREb_single001"), singles.map { it.album.browseId })
        assertEquals(listOf("MPREb_ep0000001"), eps.map { it.album.browseId })
        assertEquals(listOf("MPREb_comp00001"), compilations.map { it.album.browseId })
        assertEquals(5, page.releases.size)
        assertTrue(page.releases.none { it.album.browseId.startsWith("UC") || it.album.browseId.startsWith("VL") })
    }

    @Test
    fun parsesDetailHeaderAndOmitsUnverifiedStats() {
        val raw = """
            {
                "header": {"musicDetailHeaderRenderer": {
                    "title": {"simpleText": "Indie Band"},
                    "subtitle": {"runs": [{"text": "Artist"}]},
                    "thumbnails": [{"url": "https://example.com/detail.jpg"}]
                }},
                "contents": {"sectionListRenderer": {"contents": [
                    {"musicShelfRenderer": {
                        "title": {"runs": [{"text": "Canciones"}]},
                        "contents": [${songItem("Track 1", "Indie Band", "11111111111")}]
                    }}
                ]}}
            }
        """.trimIndent()

        val page = client.parseArtistBrowse(Json.parseToJsonElement(raw).jsonObject, "UC_indie_band_01")
        assertNotNull(page)
        page!!
        assertEquals("Indie Band", page.name)
        assertEquals("https://example.com/detail.jpg", page.avatarUrl)
        assertNull(page.subscriberText)
        assertNull(page.monthlyListenersText)
        assertEquals("UC_indie_band_01", page.channelId)
        assertNull(page.radioPlaylistId)
        assertEquals("Canciones", page.topSongsSectionTitle)
    }

    @Test
    fun ignoresNonUcBrowseIdWhenHeaderHasNoChannelId() {
        val raw = """
            {
                "header": {"musicVisualHeaderRenderer": {
                    "title": {"runs": [{"text": "Topic Artist"}]}
                }},
                "contents": {"sectionListRenderer": {"contents": []}}
            }
        """.trimIndent()

        val page = client.parseArtistBrowse(Json.parseToJsonElement(raw).jsonObject, "MPLA_non_uc")
        assertNotNull(page)
        assertNull(page!!.channelId)
        assertTrue(page.topSongs.isEmpty())
        assertTrue(page.releases.isEmpty())
    }
}
