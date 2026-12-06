package com.example.tsuki.ui.player.canvas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class CanvasParsersTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun extractsSquare1x1AndTall3x4EditorialVideoUrls() {
        val editorial = json.parseToJsonElement(
            """
            {
              "motionSquareVideo1x1": { "video": "https://cdn.example/square1x1.m3u8" },
              "motionTallVideo3x4": { "video": "https://cdn.example/tall3x4.m3u8" }
            }
            """.trimIndent()
        ).jsonObject

        val urls = AppleEditorialParser.extractEditorialVideoUrls(editorial)
        assertEquals("https://cdn.example/square1x1.m3u8", urls.first)
        assertEquals("https://cdn.example/tall3x4.m3u8", urls.second)
    }

    @Test
    fun extractsDetailSquareRawAndTallEditorialVideoUrls() {
        val editorial = json.parseToJsonElement(
            """
            {
              "motionDetailRaw": { "videoUrl": "https://cdn.example/raw.m3u8" },
              "motionDetailSquare": { "hlsUrl": "https://cdn.example/detailSquare.m3u8" },
              "motionDetailTall": { "url": "https://cdn.example/detailTall.m3u8" }
            }
            """.trimIndent()
        ).jsonObject

        val urls = AppleEditorialParser.extractEditorialVideoUrls(editorial)
        assertEquals("https://cdn.example/detailSquare.m3u8", urls.first)
        assertEquals("https://cdn.example/detailTall.m3u8", urls.second)
    }

    @Test
    fun extractsGenericFallbackEditorialVideoUrlForUnknownKey() {
        val editorial = json.parseToJsonElement(
            """
            {
              "motionFutureVariant": { "hlsUrl": "https://cdn.example/future.m3u8" }
            }
            """.trimIndent()
        ).jsonObject

        val urls = AppleEditorialParser.extractEditorialVideoUrls(editorial)
        assertEquals("https://cdn.example/future.m3u8", urls.first)
        assertNull(urls.second)
    }

    @Test
    fun scoreSearchResultsFiltersBlacklistedPlaylistsUnlessRequested() {
        val results: JsonArray = json.parseToJsonElement(
            """
            [
              {
                "id": "101",
                "type": "songs",
                "attributes": {
                  "name": "Monaco",
                  "artistName": "Bad Bunny",
                  "collectionName": "Apple Music Essentials"
                }
              },
              {
                "id": "102",
                "type": "songs",
                "attributes": {
                  "name": "Monaco",
                  "artistName": "Bad Bunny",
                  "collectionName": "Today's Hits"
                }
              },
              {
                "id": "103",
                "type": "songs",
                "attributes": {
                  "name": "Monaco",
                  "artistName": "Bad Bunny",
                  "collectionName": "Nadie Sabe Lo Que Va a Pasar Mañana"
                }
              }
            ]
            """.trimIndent()
        ).jsonArray

        val scored = AppleEditorialParser.scoreSearchResults(
            results = results,
            term = "Monaco",
            artist = "Bad Bunny",
            album = "Nadie Sabe Lo Que Va a Pasar Mañana",
            isAlbumSearch = false
        )

        assertEquals(1, scored.size)
        assertEquals("103", scored.first().second["id"]?.jsonPrimitive?.content)

        val sessionResults: JsonArray = json.parseToJsonElement(
            """
            [
              {
                "id": "201",
                "type": "songs",
                "attributes": {
                  "name": "BZRP Music Sessions #53",
                  "artistName": "Bizarrap & Shakira",
                  "collectionName": "BZRP Music Sessions"
                }
              }
            ]
            """.trimIndent()
        ).jsonArray

        val sessionScored = AppleEditorialParser.scoreSearchResults(
            results = sessionResults,
            term = "BZRP Music Sessions #53",
            artist = "Bizarrap",
            album = null,
            isAlbumSearch = false
        )
        assertEquals(1, sessionScored.size)
        assertEquals("201", sessionScored.first().second["id"]?.jsonPrimitive?.content)
    }

    @Test
    fun scoreSearchResultsPrioritizesAlbumMatchMultiArtistAndUnicodeAccents() {
        val results: JsonArray = json.parseToJsonElement(
            """
            [
              {
                "id": "1",
                "type": "songs",
                "attributes": {
                  "name": "Perro Negro",
                  "artistName": "Bad Bunny",
                  "collectionName": "Otro Disco"
                }
              },
              {
                "id": "2",
                "type": "songs",
                "attributes": {
                  "name": "Perro Negro",
                  "artistName": "Bad Bunny & Feid",
                  "collectionName": "Nadie Sabe Lo Que Va a Pasar Mañana"
                }
              }
            ]
            """.trimIndent()
        ).jsonArray

        val scored = AppleEditorialParser.scoreSearchResults(
            results = results,
            term = "Perro Negro",
            artist = "Bad Bunny, Feid",
            album = "Nadie Sabe Lo Que Va a Pasar Manana",
            isAlbumSearch = false
        )

        assertEquals(2, scored.size)
        assertEquals("2", scored.first().second["id"]?.jsonPrimitive?.content)
        assertTrue(scored.first().first > scored.last().first)
    }

    @Test
    fun extractJwtFromBundleSelectsFutureAmpWebPlayWithHighestExpiry() {
        val nowMs = 1_700_000_000_000L
        val expiredJwt = buildTestJwt("AMPWebPlay", 1_699_000_000L)
        val otherIssuerJwt = buildTestJwt("OtherService", 1_900_000_000L)
        val validEarlierJwt = buildTestJwt("AMPWebPlay", 1_750_000_000L)
        val validLatestJwt = buildTestJwt("AMPWebPlay", 1_800_000_000L)

        val bundle = """
            const a = "$expiredJwt";
            const b = "$otherIssuerJwt";
            const c = "$validEarlierJwt";
            const d = "$validLatestJwt";
        """.trimIndent()

        val extracted = AppleEditorialParser.extractJwtFromBundle(bundle, nowMs)
        assertNotNull(extracted)
        assertEquals(validLatestJwt, extracted?.first)
        assertEquals(1_800_000_000_000L, extracted?.second)
    }

    @Test
    fun tidalFormatVideoUrlTransformsUuidAndRejectsInvalidInput() {
        assertEquals(
            "https://resources.tidal.com/videos/a1b2c3d4/e5f6/7890/abcd/ef1234567890/1280x1280.mp4",
            TidalArtworkParser.formatVideoUrl("a1b2c3d4-e5f6-7890-abcd-ef1234567890")
        )
        assertNull(TidalArtworkParser.formatVideoUrl("invalid"))
    }

    @Test
    fun tidalParseSearchResponseExtractsTrackAndAlbumVideoCover() {
        val trackResponse = json.parseToJsonElement(
            """
            {
              "tracks": {
                "items": [
                  {
                    "title": "La Cancion",
                    "artists": [
                      { "name": "J Balvin" },
                      { "name": "Bad Bunny" }
                    ],
                    "album": {
                      "title": "OASIS",
                      "videoCover": "11111111-2222-3333-4444-555555555555"
                    }
                  }
                ]
              }
            }
            """.trimIndent()
        ).jsonObject

        val trackArtwork = TidalArtworkParser.parseSearchResponse(
            root = trackResponse,
            types = "TRACKS",
            songValidation = "La Canción",
            artistValidation = "Bad Bunny",
            albumValidation = null
        )
        assertNotNull(trackArtwork)
        assertEquals(
            "https://resources.tidal.com/videos/11111111/2222/3333/4444/555555555555/1280x1280.mp4",
            trackArtwork?.animated
        )
        assertEquals("OASIS", trackArtwork?.albumName)

        val albumResponse = json.parseToJsonElement(
            """
            {
              "albums": {
                "items": [
                  {
                    "title": "Un Verano Sin Ti",
                    "artist": { "name": "Bad Bunny" },
                    "videoCover": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
                  }
                ]
              }
            }
            """.trimIndent()
        ).jsonObject

        val albumArtwork = TidalArtworkParser.parseSearchResponse(
            root = albumResponse,
            types = "ALBUMS",
            songValidation = null,
            artistValidation = "Bad Bunny",
            albumValidation = "Un Verano Sin Ti"
        )
        assertNotNull(albumArtwork)
        assertEquals(
            "https://resources.tidal.com/videos/aaaaaaaa/bbbb/cccc/dddd/eeeeeeeeeeee/1280x1280.mp4",
            albumArtwork?.animated
        )
    }

    @Test
    fun identityMatcherAcceptsNormalizedAccentsAndNoiseAndRejectsMismatches() {
        val canvas = CanvasArtwork(
            name = "Tití Me Preguntó",
            artist = "Bad Bunny",
            albumId = "123",
            albumName = "Un Verano Sin Ti",
            animated = "https://cdn.example/video.m3u8",
            animatedVertical = null
        )

        assertTrue(
            CanvasIdentityMatcher.matchesSongIdentity(
                canvas = canvas,
                title = "Titi Me Pregunto (Official Video) [feat. Someone]",
                artist = "Bad Bunny, Dj Test",
                album = "Un Verano Sin Ti"
            )
        )
        assertFalse(
            CanvasIdentityMatcher.matchesSongIdentity(
                canvas = canvas,
                title = "Completely Different Song",
                artist = "Bad Bunny"
            )
        )
        assertFalse(
            CanvasIdentityMatcher.matchesSongIdentity(
                canvas = canvas,
                title = "Titi Me Pregunto",
                artist = "Other Artist"
            )
        )
        assertTrue(
            CanvasIdentityMatcher.matchesAlbumIdentity(
                canvas = canvas,
                album = "Un Verano Sin Ti (Deluxe)",
                artist = "Bad Bunny"
            )
        )
        assertFalse(
            CanvasIdentityMatcher.matchesAlbumIdentity(
                canvas = canvas,
                album = "Another Album",
                artist = "Bad Bunny"
            )
        )
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun buildTestJwt(issuer: String, expSec: Long): String {
        val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val header = base64.encode("""{"alg":"ES256","typ":"JWT"}""".encodeToByteArray())
        val payload = base64.encode("""{"iss":"$issuer","exp":$expSec}""".encodeToByteArray())
        val sig = "testsignature1234567890"
        return "$header.$payload.$sig"
    }
}
