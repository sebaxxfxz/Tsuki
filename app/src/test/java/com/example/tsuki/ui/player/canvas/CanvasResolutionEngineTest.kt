package com.example.tsuki.ui.player.canvas

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasResolutionEngineTest {

    private class FakeAppleGateway(
        private val onAlbum: suspend (album: String, artist: String, storefront: String) -> CanvasArtwork? = { _, _, _ -> null },
        private val onSong: suspend (song: String, artist: String, album: String?, storefront: String) -> CanvasArtwork? = { _, _, _, _ -> null }
    ) : AppleCanvasGateway {
        val albumCalls = mutableListOf<Triple<String, String, String>>()
        val songCalls = mutableListOf<List<String?>>()

        override suspend fun fetchByAlbum(album: String, artist: String, storefront: String): CanvasArtwork? {
            albumCalls.add(Triple(album, artist, storefront))
            return onAlbum(album, artist, storefront)
        }

        override suspend fun fetchBySong(
            song: String,
            artist: String,
            album: String?,
            storefront: String,
            durationMs: Long?
        ): CanvasArtwork? {
            songCalls.add(listOf(song, artist, album, storefront))
            return onSong(song, artist, album, storefront)
        }
    }

    private class FakeProxyGateway(
        private val onSong: suspend (song: String, artist: String, storefront: String) -> CanvasArtwork? = { _, _, _ -> null }
    ) : ProxyCanvasGateway {
        val songCalls = mutableListOf<Triple<String, String, String>>()

        override suspend fun fetchBySong(song: String, artist: String, storefront: String, durationMs: Long?): CanvasArtwork? {
            songCalls.add(Triple(song, artist, storefront))
            return onSong(song, artist, storefront)
        }
    }

    private class FakeTidalGateway(
        private val onSong: suspend (song: String, artist: String, album: String?) -> CanvasArtwork? = { _, _, _ -> null },
        private val onAlbum: suspend (album: String, artist: String) -> CanvasArtwork? = { _, _ -> null }
    ) : TidalCanvasGateway {
        val songCalls = mutableListOf<Triple<String, String, String?>>()
        val albumCalls = mutableListOf<Pair<String, String>>()

        override suspend fun fetchBySong(song: String, artist: String, album: String?, durationMs: Long?): CanvasArtwork? {
            songCalls.add(Triple(song, artist, album))
            return onSong(song, artist, album)
        }

        override suspend fun fetchByAlbum(album: String, artist: String): CanvasArtwork? {
            albumCalls.add(Pair(album, artist))
            return onAlbum(album, artist)
        }
    }

    @Test
    fun songCascadeShortCircuitsOnAppleAlbumMatch() = runBlocking {
        val albumArt = CanvasArtwork(
            name = "Un Verano Sin Ti",
            artist = "Bad Bunny",
            albumId = "10",
            albumName = "Un Verano Sin Ti",
            animated = "https://cdn.example/album.m3u8",
            animatedVertical = null
        )
        val apple = FakeAppleGateway(onAlbum = { _, _, _ -> albumArt })
        val proxy = FakeProxyGateway()
        val tidal = FakeTidalGateway()

        val engine = CanvasResolutionEngine(
            appleGateway = apple,
            proxyGateway = proxy,
            tidalGateway = tidal,
            defaultStorefront = { "us" }
        )

        val result = engine.resolveForTrack(
            trackId = "t1",
            title = "Moscow Mule",
            artist = "Bad Bunny",
            album = "Un Verano Sin Ti"
        )

        assertEquals(albumArt, result)
        assertEquals(1, apple.albumCalls.size)
        assertEquals(0, apple.songCalls.size)
        assertEquals(0, proxy.songCalls.size)
        assertEquals(0, tidal.songCalls.size)
    }

    @Test
    fun songCascadeFallsThroughAppleToProxyToTidalSongAndTidalAlbum() = runBlocking {
        val tidalSongArt = CanvasArtwork(
            name = "Ojitos Lindos",
            artist = "Bad Bunny",
            albumId = "20",
            albumName = "Un Verano Sin Ti",
            animated = "https://resources.tidal.com/videos/1/2/3/4/5/1280x1280.mp4",
            animatedVertical = null
        )
        val apple = FakeAppleGateway()
        val proxy = FakeProxyGateway()
        val tidal = FakeTidalGateway(onSong = { _, _, _ -> tidalSongArt })

        val engine = CanvasResolutionEngine(
            appleGateway = apple,
            proxyGateway = proxy,
            tidalGateway = tidal,
            defaultStorefront = { "us" }
        )

        val result = engine.resolveForTrack(
            trackId = "t2",
            title = "Ojitos Lindos",
            artist = "Bad Bunny",
            album = "Un Verano Sin Ti"
        )

        assertEquals(tidalSongArt, result)
        assertEquals(1, apple.albumCalls.size)
        assertEquals(1, apple.songCalls.size)
        assertEquals(1, proxy.songCalls.size)
        assertEquals(1, tidal.songCalls.size)
        assertEquals(0, tidal.albumCalls.size)

        val tidalAlbumArt = CanvasArtwork(
            name = "Un Verano Sin Ti",
            artist = "Bad Bunny",
            albumId = "21",
            albumName = "Un Verano Sin Ti",
            animated = "https://resources.tidal.com/videos/a/b/c/d/e/1280x1280.mp4",
            animatedVertical = null
        )
        val tidalFallbackAlbum = FakeTidalGateway(
            onSong = { _, _, _ -> null },
            onAlbum = { _, _ -> tidalAlbumArt }
        )
        val engine2 = CanvasResolutionEngine(
            appleGateway = FakeAppleGateway(),
            proxyGateway = FakeProxyGateway(),
            tidalGateway = tidalFallbackAlbum,
            defaultStorefront = { "us" }
        )

        val result2 = engine2.resolveForTrack(
            trackId = "t3",
            title = "Moscow Mule",
            artist = "Bad Bunny",
            album = "Un Verano Sin Ti"
        )
        assertEquals(tidalAlbumArt, result2)
        assertEquals(1, tidalFallbackAlbum.albumCalls.size)
    }

    @Test
    fun storefrontFallsBackFromLocalToUsWithoutDuplicatingUs() = runBlocking {
        val usArt = CanvasArtwork(
            name = "Song One",
            artist = "Artist One",
            albumId = "30",
            albumName = "Album One",
            animated = "https://cdn.example/us.m3u8",
            animatedVertical = null
        )
        val appleCo = FakeAppleGateway(
            onSong = { _, _, _, sf -> if (sf == "us") usArt else null }
        )
        val engineCo = CanvasResolutionEngine(
            appleGateway = appleCo,
            proxyGateway = FakeProxyGateway(),
            tidalGateway = FakeTidalGateway(),
            defaultStorefront = { "co" }
        )

        val coResult = engineCo.resolveForTrack("t4", "Song One", "Artist One", null)
        assertEquals(usArt, coResult)
        assertEquals(listOf("co", "us"), appleCo.songCalls.map { it[3] })

        val appleUs = FakeAppleGateway(onSong = { _, _, _, _ -> null })
        val engineUs = CanvasResolutionEngine(
            appleGateway = appleUs,
            proxyGateway = FakeProxyGateway(),
            tidalGateway = FakeTidalGateway(),
            defaultStorefront = { "us" }
        )

        val usResult = engineUs.resolveForTrack("t5", "Song One", "Artist One", null)
        assertNull(usResult)
        assertEquals(listOf("us"), appleUs.songCalls.map { it[3] })
    }

    @Test
    fun rejectsMismatchedIdentityAndContinuesCascade() = runBlocking {
        val wrongArtistArt = CanvasArtwork(
            name = "Song One",
            artist = "Completely Wrong Artist",
            albumId = "40",
            albumName = "Other",
            animated = "https://cdn.example/wrong.m3u8",
            animatedVertical = null
        )
        val validProxyArt = CanvasArtwork(
            name = "Song One",
            artist = "Real Artist",
            albumId = "41",
            albumName = "Real Album",
            animated = "https://cdn.example/real.m3u8",
            animatedVertical = null
        )

        val engine = CanvasResolutionEngine(
            appleGateway = FakeAppleGateway(onSong = { _, _, _, _ -> wrongArtistArt }),
            proxyGateway = FakeProxyGateway(onSong = { _, _, _ -> validProxyArt }),
            tidalGateway = FakeTidalGateway(),
            defaultStorefront = { "us" }
        )

        val result = engine.resolveForTrack("t6", "Song One", "Real Artist", null)
        assertEquals(validProxyArt, result)
    }

    @Test
    fun positiveResultsCached24hWhileFailuresExpireAfterShortCooldown() = runBlocking {
        var now = 1_000_000L
        var returnArt: CanvasArtwork? = null
        val apple = FakeAppleGateway(onSong = { _, _, _, _ -> returnArt })
        val engine = CanvasResolutionEngine(
            appleGateway = apple,
            proxyGateway = FakeProxyGateway(),
            tidalGateway = FakeTidalGateway(),
            defaultStorefront = { "us" },
            clockMs = { now }
        )

        assertNull(engine.resolveForTrack("t7", "Track X", "Artist X", null))
        assertEquals(1, apple.songCalls.size)

        now += 30_000L
        assertNull(engine.resolveForTrack("t7", "Track X", "Artist X", null))
        assertEquals(1, apple.songCalls.size)

        now += 40_000L
        val recovered = CanvasArtwork(
            name = "Track X",
            artist = "Artist X",
            albumId = "50",
            albumName = null,
            animated = "https://cdn.example/recovered.m3u8",
            animatedVertical = null
        )
        returnArt = recovered
        val secondTry = engine.resolveForTrack("t7", "Track X", "Artist X", null)
        assertEquals(recovered, secondTry)
        assertEquals(2, apple.songCalls.size)

        now += 3_600_000L
        val cachedTry = engine.resolveForTrack("t7", "Track X", "Artist X", null)
        assertEquals(recovered, cachedTry)
        assertEquals(2, apple.songCalls.size)
    }

    @Test
    fun resolveForAlbumUsesStorefrontFallbackThenTidalAlbumAndValidatesIdentity() = runBlocking {
        val wrongAlbum = CanvasArtwork(
            name = "Wrong Album",
            artist = "Artist A",
            albumId = "60",
            albumName = "Wrong Album",
            animated = "https://cdn.example/wrong.m3u8",
            animatedVertical = null
        )
        val tidalAlbum = CanvasArtwork(
            name = "Target Album",
            artist = "Artist A",
            albumId = "61",
            albumName = "Target Album",
            animated = "https://resources.tidal.com/videos/1/2/3/4/5/1280x1280.mp4",
            animatedVertical = null
        )
        val apple = FakeAppleGateway(onAlbum = { _, _, _ -> wrongAlbum })
        val tidal = FakeTidalGateway(onAlbum = { _, _ -> tidalAlbum })
        val engine = CanvasResolutionEngine(
            appleGateway = apple,
            proxyGateway = FakeProxyGateway(),
            tidalGateway = tidal,
            defaultStorefront = { "mx" }
        )

        val result = engine.resolveForAlbum("alb1", "Target Album", "Artist A")
        assertNotNull(result)
        assertEquals(tidalAlbum, result)
        assertEquals(listOf("mx", "us"), apple.albumCalls.map { it.third })
        assertEquals(1, tidal.albumCalls.size)
    }

    @Test
    fun tierOneRejectsNonExactAlbumAndFallsBackToSong() = runBlocking {
        val liveEp = CanvasArtwork(
            name = "Foo (Studio Live Session) - EP",
            artist = "Artist A",
            albumId = "70",
            albumName = "Foo (Studio Live Session) - EP",
            animated = "https://cdn.example/live.m3u8",
            animatedVertical = null
        )
        val apple = FakeAppleGateway(onAlbum = { _, _, _ -> liveEp })
        val engine = CanvasResolutionEngine(
            appleGateway = apple,
            proxyGateway = FakeProxyGateway(),
            tidalGateway = FakeTidalGateway(),
            defaultStorefront = { "us" }
        )

        assertNull(engine.resolveForTrack("t8", "Bar", "Artist A", "Foo"))
        assertEquals(1, apple.songCalls.size)
    }
}
