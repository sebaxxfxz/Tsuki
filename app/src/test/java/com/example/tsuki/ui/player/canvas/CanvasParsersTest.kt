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
    fun rankSearchResultsFiltersBlacklistedPlaylistsUnlessRequested() {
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

        val scored = AppleEditorialParser.rankSearchResults(
            results = results,
            term = "Monaco",
            artist = "Bad Bunny",
            album = "Nadie Sabe Lo Que Va a Pasar Mañana",
            isAlbumSearch = false
        )

        assertEquals(1, scored.size)
        assertEquals("103", scored.first()["id"]?.jsonPrimitive?.content)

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

        val sessionScored = AppleEditorialParser.rankSearchResults(
            results = sessionResults,
            term = "BZRP Music Sessions #53",
            artist = "Bizarrap",
            album = null,
            isAlbumSearch = false
        )
        assertEquals(1, sessionScored.size)
        assertEquals("201", sessionScored.first()["id"]?.jsonPrimitive?.content)
    }

    @Test
    fun rankSearchResultsPrioritizesAlbumMatchMultiArtistAndUnicodeAccents() {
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

        val scored = AppleEditorialParser.rankSearchResults(
            results = results,
            term = "Perro Negro",
            artist = "Bad Bunny, Feid",
            album = "Nadie Sabe Lo Que Va a Pasar Manana",
            isAlbumSearch = false
        )

        assertEquals(1, scored.size)
        assertEquals("2", scored.first()["id"]?.jsonPrimitive?.content)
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
        assertFalse(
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

    private fun song(
        id: String,
        name: String,
        album: String,
        durationMs: Long,
        video: Boolean
    ): String {
        val motion = if (video) {
            ""","editorialVideo":{"motionDetailSquare":{"video":"https://cdn.example/$id.m3u8"}}"""
        } else {
            ""
        }
        return """{"id":"$id","type":"songs","attributes":{"name":"$name","artistName":"Artist","albumName":"$album","durationInMillis":$durationMs$motion}}"""
    }

    private fun winners(term: String, album: String?, durationMs: Long?, vararg songs: String): List<String?> {
        return AppleEditorialParser.rankSearchResults(
            results = json.parseToJsonElement(songs.joinToString(",", "[", "]")).jsonArray,
            term = term,
            artist = "Artist",
            album = album,
            isAlbumSearch = false,
            durationMs = durationMs
        ).map { it["id"]?.jsonPrimitive?.content }
    }

    @Test
    fun liveTakeNeverReplacesStudioWithoutVideo() {
        val title = "Everybody Wants To Rule The World"
        assertEquals(
            listOf("studio"),
            winners(
                title, null, 251_000L,
                song("studio", title, "Songs From The Big Chair", 251_000L, false),
                song("live", "$title (Live From Franklin, TN)", "Songs For A Nervous Planet", 278_000L, true)
            )
        )
    }

    @Test
    fun albumHintBeatsOtherAlbumWithVideo() {
        assertEquals(
            listOf("single"),
            winners(
                "Tu Boda", "Tu Boda - Single", null,
                song("lp", "Tu Boda", "Rico o Muerto, Vol. 1", 200_000L, true),
                song("single", "Tu Boda", "Tu Boda - Single", 200_000L, false)
            )
        )
    }

    @Test
    fun withoutAlbumHintTheSameNamedSingleBeatsTheLp() {
        assertEquals(
            listOf("single"),
            winners(
                "Tu Boda", "", 226_000L,
                song("lp", "Tu Boda", "Rico o Muerto, Vol. 1", 225_881L, true),
                song("single", "Tu Boda", "Tu Boda - Single", 226_000L, false)
            )
        )
    }

    @Test
    fun musicalVariantsMustMatchBothWays() {
        val results = arrayOf(
            song("remix", "X (Remix)", "A", 1L, true),
            song("sped", "X (Sped Up)", "A", 1L, true),
            song("live", "X (Live at Wembley)", "A", 1L, true)
        )
        assertEquals(emptyList<String>(), winners("X", null, null, *results))
        assertEquals(listOf("live"), winners("X (Live)", null, null, *results))
    }

    @Test
    fun durationBreaksTieBetweenHomonymousTakes() {
        assertEquals(
            listOf("studio"),
            winners(
                "Song", null, 228_000L,
                song("short", "Song", "A", 188_000L, true),
                song("studio", "Song", "B", 228_000L, false)
            )
        )
    }

    @Test
    fun tidalReturnsNullWhenBestMatchHasNoVideo() {
        val root = json.parseToJsonElement(
            """
            {"items":[
              {"title":"Song","duration":228,"artists":[{"name":"Artist"}],"album":{"title":"A"}},
              {"title":"Song","duration":188,"artists":[{"name":"Artist"}],"album":{"title":"B","videoCover":"11111111-2222-3333-4444-555555555555"}},
              {"title":"Song","version":"Live","duration":228,"artists":[{"name":"Artist"}],"album":{"title":"C","videoCover":"11111111-2222-3333-4444-555555555555"}}
            ]}
            """.trimIndent()
        ).jsonObject

        assertNull(
            TidalArtworkParser.parseSearchResponse(root, "TRACKS", "Song", "Artist", null, durationMs = 228_000L)
        )
    }

    @Test
    fun proxyResponseWithoutNameOrArtistIsRejected() {
        fun parse(body: String) = ProxyArtworkParser.parse(json.parseToJsonElement(body).jsonObject)
        assertNull(parse("""{"animated":"https://cdn.example/a.m3u8"}"""))
        assertNull(parse("""{"name":"Song","artist":null,"animated":"https://cdn.example/a.m3u8"}"""))
        assertNotNull(parse("""{"name":"Song","artist":"Artist","animated":"https://cdn.example/a.m3u8"}"""))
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
