package com.example.tsuki.ui.player.canvas

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CanvasMetadataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleArtwork(url: String, song: String = "Midnight City", artist: String = "M83") =
        CanvasArtwork(
            name = song,
            artist = artist,
            albumId = "alb1",
            albumName = "Hurry Up",
            animated = url,
            animatedVertical = null
        )

    @Test
    fun fileCache_persistsAndReloadsAcrossInstances() {
        val file = tempFolder.newFile("canvas_meta.json")
        val first = FileCanvasMetadataCache(fileProvider = { file }, maxEntries = 10)
        val artwork = CanvasArtwork(
            name = "Midnight City",
            artist = "M83",
            albumId = "alb1",
            albumName = "Hurry Up",
            animated = "https://cdn.example.com/sq.mp4",
            animatedVertical = "https://cdn.example.com/tall.mp4"
        )
        first.put("track:abc", artwork, expiresAtMs = 10_000L)

        val second = FileCanvasMetadataCache(fileProvider = { file }, maxEntries = 10)
        val loaded = second.get("track:abc", nowMs = 5_000L)

        assertNotNull(loaded)
        assertEquals(artwork, loaded)
    }

    @Test
    fun fileCache_evictsExpiredEntries() {
        val file = tempFolder.newFile("canvas_expired.json")
        val cache = FileCanvasMetadataCache(fileProvider = { file }, maxEntries = 10)
        cache.put(
            key = "track:old",
            artwork = sampleArtwork("https://cdn.example.com/old.mp4"),
            expiresAtMs = 1_000L
        )

        assertNull(cache.get("track:old", nowMs = 1_500L))
    }

    @Test
    fun fileCache_respectsMaxEntriesLru() {
        val file = tempFolder.newFile("canvas_lru.json")
        val cache = FileCanvasMetadataCache(fileProvider = { file }, maxEntries = 2)
        cache.put("k1", sampleArtwork("https://cdn.example.com/1.mp4"), 50_000L)
        cache.put("k2", sampleArtwork("https://cdn.example.com/2.mp4"), 50_000L)
        cache.get("k1", nowMs = 1_000L)
        cache.put("k3", sampleArtwork("https://cdn.example.com/3.mp4"), 50_000L)

        val reloaded = FileCanvasMetadataCache(fileProvider = { file }, maxEntries = 2)
        assertNotNull(reloaded.get("k1", nowMs = 1_000L))
        assertNull(reloaded.get("k2", nowMs = 1_000L))
        assertNotNull(reloaded.get("k3", nowMs = 1_000L))
    }

    @Test
    fun resolutionEngine_usesDiskCacheOnColdStartWithoutCallingNetwork() = runBlocking {
        val file = tempFolder.newFile("canvas_engine.json")
        var calls = 0

        val liveApple = object : AppleCanvasGateway {
            override suspend fun fetchByAlbum(album: String, artist: String, storefront: String): CanvasArtwork? = null
            override suspend fun fetchBySong(song: String, artist: String, album: String?, storefront: String, durationMs: Long?): CanvasArtwork? {
                calls++
                return sampleArtwork("https://cdn.example.com/loop.mp4", song, artist)
            }
        }
        val emptyProxy = object : ProxyCanvasGateway {
            override suspend fun fetchBySong(song: String, artist: String, storefront: String, durationMs: Long?): CanvasArtwork? = null
        }
        val emptyTidal = object : TidalCanvasGateway {
            override suspend fun fetchBySong(song: String, artist: String, album: String?, durationMs: Long?): CanvasArtwork? = null
            override suspend fun fetchByAlbum(album: String, artist: String): CanvasArtwork? = null
        }

        val firstEngine = CanvasResolutionEngine(
            appleGateway = liveApple,
            proxyGateway = emptyProxy,
            tidalGateway = emptyTidal,
            defaultStorefront = { "us" },
            clockMs = { 10_000L },
            diskCache = FileCanvasMetadataCache(fileProvider = { file })
        )
        val firstResult = firstEngine.resolveForTrack("t1", "Blinding Lights", "The Weeknd")
        assertNotNull(firstResult)
        assertEquals(1, calls)

        val coldEngine = CanvasResolutionEngine(
            appleGateway = liveApple,
            proxyGateway = emptyProxy,
            tidalGateway = emptyTidal,
            defaultStorefront = { "us" },
            clockMs = { 20_000L },
            diskCache = FileCanvasMetadataCache(fileProvider = { file })
        )
        val secondResult = coldEngine.resolveForTrack("t1", "Blinding Lights", "The Weeknd")
        assertEquals(firstResult, secondResult)
        assertEquals(1, calls)
    }

    @Test
    fun fileCache_discardsEntriesFromOlderSchema() {
        val file = tempFolder.newFile("canvas_legacy.json")
        file.writeText(
            """[{"key":"track:old","name":"Tu Boda","artist":"Oscar Maydon","albumId":"1814736319","animated":"https://cdn.example.com/old.mp4","expiresAtMs":50000}]"""
        )

        val cache = FileCanvasMetadataCache(fileProvider = { file }, maxEntries = 10)

        assertNull(cache.get("track:old", nowMs = 1_000L))
    }
}
