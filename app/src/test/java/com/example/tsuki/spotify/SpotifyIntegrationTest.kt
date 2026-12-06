package com.example.tsuki.spotify

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun urlParserHandlesUrlsUrisShortLinksAndBarePlaylistIds() {
        val pl = SpotifyUrlParser.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        assertEquals(SpotifyResource(SpotifyResourceType.PLAYLIST, "37i9dQZF1DXcBWIGoYBM5M"), pl)

        val localized = SpotifyUrlParser.parse("https://open.spotify.com/intl-es/album/4yP0hdKOZPNshxUOjY0cZj")
        assertEquals(SpotifyResource(SpotifyResourceType.ALBUM, "4yP0hdKOZPNshxUOjY0cZj"), localized)

        val uri = SpotifyUrlParser.parse("spotify:track:1o9mAOmNm3wT2NdyGV1Ard")
        assertEquals(SpotifyResource(SpotifyResourceType.TRACK, "1o9mAOmNm3wT2NdyGV1Ard"), uri)

        val shared = SpotifyUrlParser.parse("Escucha esto: https://open.spotify.com/track/1o9mAOmNm3wT2NdyGV1Ard.")
        assertEquals(SpotifyResource(SpotifyResourceType.TRACK, "1o9mAOmNm3wT2NdyGV1Ard"), shared)

        val bareId = SpotifyUrlParser.parse("37i9dQZF1DXcBWIGoYBM5M")
        assertEquals(SpotifyResource(SpotifyResourceType.PLAYLIST, "37i9dQZF1DXcBWIGoYBM5M"), bareId)

        assertTrue(SpotifyUrlParser.isShortSpotifyLink("https://spotify.link/AbCdEf"))
        assertFalse(SpotifyUrlParser.isShortSpotifyLink("https://open.spotify.com/playlist/123"))
        assertNull(SpotifyUrlParser.parse("https://example.com/not-spotify"))
    }

    @Test
    fun totpMatchesRfc6238Sha1VectorsAndDecodesBase32() {
        val rfcSecretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        assertEquals("12345678901234567890", String(SpotifyTotp.base32Decode(rfcSecretBase32)))
        assertEquals("287082", SpotifyTotp.generateTotp(rfcSecretBase32, 59L))
        assertEquals("081804", SpotifyTotp.generateTotp(rfcSecretBase32, 1111111109L))

        val nuanceOtp = SpotifyTotp.generateTotp(SpotifyAuthManager.FALLBACK_TOTP_SECRET, 1795933354L)
        assertEquals(6, nuanceOtp.length)
        assertTrue(nuanceOtp.all { it.isDigit() })
    }

    @Test
    fun publicEmbedParserParsesPlaylistAndTrackAndRejectsInvalidHtml() {
        val playlistHtml = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {"props":{"pageProps":{"state":{"data":{"entity":{"type":"playlist","name":"Top Hits","trackList":[{"title":"Babydoll","subtitle":"Jamie Miller","duration":178822},{"title":"Duo Song","subtitle":"Artist A,\u00A0Artist B","duration":200000}]}}}}}}
            </script>
            </body></html>
        """.trimIndent()
        val parsedPl = SpotifyPublicEmbedClient.parseEmbedHtml(playlistHtml, SpotifyResourceType.PLAYLIST)
        assertNotNull(parsedPl)
        assertEquals("Top Hits", parsedPl!!.playlistName)
        assertEquals(2, parsedPl.songs.size)
        assertEquals(listOf("Artist A", "Artist B"), parsedPl.songs[1].artists)
        assertEquals(178822, parsedPl.songs[0].durationMs)

        val trackHtml = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {"props":{"pageProps":{"state":{"data":{"entity":{"type":"track","name":"After Hours","artists":[{"name":"The Weeknd"}],"duration":361000}}}}}}
            </script>
            </body></html>
        """.trimIndent()
        val parsedTrack = SpotifyPublicEmbedClient.parseEmbedHtml(trackHtml, SpotifyResourceType.TRACK)
        assertNotNull(parsedTrack)
        assertEquals(1, parsedTrack!!.songs.size)
        assertEquals("After Hours", parsedTrack.songs[0].title)
        assertEquals(listOf("The Weeknd"), parsedTrack.songs[0].artists)

        assertNull(SpotifyPublicEmbedClient.parseEmbedHtml("<html><body>no data</body></html>", SpotifyResourceType.PLAYLIST))
    }

    @Test
    fun gqlParsersHandleProfilePlaylistsLikedTracksPlaylistAndAlbum() {
        val profileRoot = json.parseToJsonElement(
            """{"data":{"me":{"profile":{"uri":"spotify:user:u1","name":"Seba","avatar":{"sources":[{"url":"https://img/u1.jpg"}]}}}}}"""
        ).jsonObject
        val profile = SpotifyApiClient.parseGqlProfile(profileRoot)
        assertEquals("u1", profile.id)
        assertEquals("Seba", profile.displayName)
        assertEquals("https://img/u1.jpg", profile.imageUrl)

        val libraryRoot = json.parseToJsonElement(
            """
            {
              "data":{
                "me":{
                  "libraryV3":{
                    "totalCount":1,
                    "items":[
                      {
                        "item":{
                          "__typename":"PlaylistResponseWrapper",
                          "_uri":"spotify:playlist:p1",
                          "data":{
                            "__typename":"Playlist",
                            "name":"Chill Mix",
                            "description":"desc",
                            "ownerV2":{"data":{"name":"Seba"}},
                            "images":{"items":[{"sources":[{"url":"https://img/p1.jpg"}]}]},
                            "content":{"totalCount":42}
                          }
                        }
                      }
                    ]
                  }
                }
              }
            }
            """.trimIndent()
        ).jsonObject
        val (playlists, plTotal) = SpotifyApiClient.parseGqlLibraryPlaylists(libraryRoot)
        assertEquals(1, plTotal)
        assertEquals(1, playlists.size)
        assertEquals("p1", playlists[0].id)
        assertEquals("Chill Mix", playlists[0].name)
        assertEquals(42, playlists[0].trackCount)

        val likedRoot = json.parseToJsonElement(
            """
            {
              "data":{
                "me":{
                  "library":{
                    "tracks":{
                      "totalCount":1,
                      "items":[
                        {
                          "track":{
                            "data":{
                              "name":"Song 1",
                              "artists":{"items":[{"profile":{"name":"A1"}}]},
                              "albumOfTrack":{"name":"Alb1"},
                              "duration":{"totalMilliseconds":180000}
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
        ).jsonObject
        val (liked, likedTotal) = SpotifyApiClient.parseGqlLibraryTracks(likedRoot)
        assertEquals(1, likedTotal)
        assertEquals("Song 1", liked[0].title)
        assertEquals(listOf("A1"), liked[0].artists)
        assertEquals("Alb1", liked[0].album)
        assertEquals(180000, liked[0].durationMs)

        val playlistRoot = json.parseToJsonElement(
            """
            {
              "data":{
                "playlistV2":{
                  "name":"My Pl",
                  "content":{
                    "totalCount":1,
                    "items":[
                      {
                        "itemV2":{
                          "data":{
                            "name":"Track X",
                            "artists":{"items":[{"profile":{"name":"Artist X"}}]},
                            "albumOfTrack":{"name":"Album X"},
                            "trackDuration":{"totalMilliseconds":210000}
                          }
                        }
                      }
                    ]
                  }
                }
              }
            }
            """.trimIndent()
        ).jsonObject
        val (plName, plTracks, plCount) = SpotifyApiClient.parseGqlPlaylistPage(playlistRoot)
        assertEquals("My Pl", plName)
        assertEquals(1, plCount)
        assertEquals("Track X", plTracks[0].title)

        val albumRoot = json.parseToJsonElement(
            """
            {
              "data":{
                "albumUnion":{
                  "name":"After Hours",
                  "tracksV2":{
                    "totalCount":1,
                    "items":[
                      {
                        "track":{
                          "name":"Alone Again",
                          "artists":{"items":[{"profile":{"name":"The Weeknd"}}]},
                          "duration":{"totalMilliseconds":250053}
                        }
                      }
                    ]
                  }
                }
              }
            }
            """.trimIndent()
        ).jsonObject
        val (albName, albTracks, albCount) = SpotifyApiClient.parseGqlAlbumPage(albumRoot)
        assertEquals("After Hours", albName)
        assertEquals(1, albCount)
        assertEquals("After Hours", albTracks[0].album)
        assertEquals("Alone Again", albTracks[0].title)
        assertNull(SpotifyApiClient.parseSingleTrack("{invalid"))
    }
}
