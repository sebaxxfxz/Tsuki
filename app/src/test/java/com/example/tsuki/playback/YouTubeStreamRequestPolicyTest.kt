package com.example.tsuki.playback

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class YouTubeStreamRequestPolicyTest {

    @Test
    fun resolveUserAgentForClient_usesNativeAgentsForNativeClientsAndFirefoxForWeb() {
        val androidUa = "com.google.android.youtube/21.03.36"
        val iosUa = "com.google.ios.youtube/21.03.2"
        val visionUa = "com.google.visionos.youtube/1.02"

        assertEquals(
            visionUa,
            YouTubeStreamRequestPolicy.resolveUserAgentForClient("VISIONOS", "fb", { androidUa }, { iosUa }, { visionUa })
        )
        assertEquals(
            iosUa,
            YouTubeStreamRequestPolicy.resolveUserAgentForClient("ios", "fb", { androidUa }, { iosUa }, { visionUa })
        )
        assertEquals(
            androidUa,
            YouTubeStreamRequestPolicy.resolveUserAgentForClient("ANDROID", "fb", { androidUa }, { iosUa }, { visionUa })
        )
        assertTrue(
            YouTubeStreamRequestPolicy.resolveUserAgentForClient("WEB", "fb", { androidUa }, { iosUa }, { visionUa })
                .contains("Firefox/140.0")
        )
        assertEquals(
            "fb",
            YouTubeStreamRequestPolicy.resolveUserAgentForClient(null, "fb", { androidUa }, { iosUa }, { visionUa })
        )
    }

    @Test
    fun headersForClient_omitsCorsHeadersForNativeClientsAndIncludesForWeb() {
        for (nativeClient in listOf("VISIONOS", "IOS", "ANDROID", "ANDROID_CREATOR", "ANDROID_VR")) {
            val headers = YouTubeStreamRequestPolicy.headersForClient(nativeClient)
            assertFalse(headers.containsKey("Origin"))
            assertFalse(headers.containsKey("Referer"))
            assertFalse(headers.containsKey("Sec-Fetch-Mode"))
            assertEquals("identity", headers["Accept-Encoding"])
        }

        val webHeaders = YouTubeStreamRequestPolicy.headersForClient("WEB")
        assertEquals("https://www.youtube.com", webHeaders["Origin"])
        assertEquals("https://www.youtube.com/", webHeaders["Referer"])
        assertEquals("cors", webHeaders["Sec-Fetch-Mode"])
    }

    @Test
    fun shouldChunkGooglevideo_matchesOnlyUnboundedOrLargeVodGooglevideo() {
        assertTrue(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/videoplayback",
                sourceParam = "youtube",
                rangeParam = null,
                requestLength = -1L
            )
        )
        assertTrue(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/videoplayback",
                sourceParam = "youtube",
                rangeParam = null,
                requestLength = 10L * 1024L * 1024L
            )
        )
        assertFalse(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "example.com",
                path = "/video.mp4",
                sourceParam = null,
                rangeParam = null,
                requestLength = -1L
            )
        )
        assertFalse(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/videoplayback",
                sourceParam = "yt_live_broadcast",
                rangeParam = null,
                requestLength = -1L
            )
        )
        assertFalse(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/manifest.m3u8",
                sourceParam = null,
                rangeParam = null,
                requestLength = -1L
            )
        )
        assertFalse(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/videoplayback",
                sourceParam = "youtube",
                rangeParam = "0-1048575",
                requestLength = -1L
            )
        )
        assertFalse(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/videoplayback",
                sourceParam = "youtube",
                rangeParam = null,
                requestLength = 512L * 1024L
            )
        )
    }

    @Test
    fun computeNextChunkLength_clampsToInitialRegularAndEof() {
        assertEquals(
            YouTubeStreamRequestPolicy.INITIAL_CHUNK_BYTES,
            YouTubeStreamRequestPolicy.computeNextChunkLength(0L, 10_000_000L, 0)
        )
        assertEquals(
            YouTubeStreamRequestPolicy.REGULAR_CHUNK_BYTES,
            YouTubeStreamRequestPolicy.computeNextChunkLength(1_048_576L, 10_000_000L, 1)
        )
        assertEquals(
            500_000L,
            YouTubeStreamRequestPolicy.computeNextChunkLength(9_500_000L, 10_000_000L, 3)
        )
        assertEquals(
            0L,
            YouTubeStreamRequestPolicy.computeNextChunkLength(10_000_000L, 10_000_000L, 4)
        )
        assertEquals(
            YouTubeStreamRequestPolicy.INITIAL_CHUNK_BYTES,
            YouTubeStreamRequestPolicy.computeNextChunkLength(0L, -1L, 0)
        )
    }

    @Test
    fun dataSaverAudio_usesCompactChunksAndThreshold() {
        assertTrue(
            YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
                host = "rr3---sn-abc.googlevideo.com",
                path = "/videoplayback",
                sourceParam = "youtube",
                rangeParam = null,
                requestLength = 512L * 1024L,
                isDataSaverAudio = true
            )
        )
        assertEquals(
            YouTubeStreamRequestPolicy.DATA_SAVER_AUDIO_INITIAL_CHUNK_BYTES,
            YouTubeStreamRequestPolicy.computeNextChunkLength(0L, 2_000_000L, 0, isDataSaverAudio = true)
        )
        assertEquals(
            YouTubeStreamRequestPolicy.DATA_SAVER_AUDIO_REGULAR_CHUNK_BYTES,
            YouTubeStreamRequestPolicy.computeNextChunkLength(262_144L, 2_000_000L, 1, isDataSaverAudio = true)
        )
    }

    @Test
    fun parseTotalLengthFromContentRange_parsesValidAndRejectsInvalid() {
        assertEquals(
            166_569_535L,
            YouTubeStreamRequestPolicy.parseTotalLengthFromContentRange("bytes 0-1048575/166569535")
        )
        assertNull(YouTubeStreamRequestPolicy.parseTotalLengthFromContentRange("bytes 0-1048575/*"))
        assertNull(YouTubeStreamRequestPolicy.parseTotalLengthFromContentRange(null))
        assertNull(YouTubeStreamRequestPolicy.parseTotalLengthFromContentRange("invalid"))
    }

    @Test
    fun isStreamUrlNearExpiry_detectsExpiredAndAcceptsFresh() {
        val now = 1_800_000_000L
        assertTrue(YouTubeStreamRequestPolicy.isStreamUrlNearExpiry("https://rr1.googlevideo.com/videoplayback?expire=${now - 10}&itag=137", now))
        assertTrue(YouTubeStreamRequestPolicy.isStreamUrlNearExpiry("https://rr1.googlevideo.com/videoplayback?expire=${now + 120}&itag=137", now))
        assertFalse(YouTubeStreamRequestPolicy.isStreamUrlNearExpiry("https://rr1.googlevideo.com/videoplayback?expire=${now + 3600}&itag=137", now))
        assertFalse(YouTubeStreamRequestPolicy.isStreamUrlNearExpiry("https://rr1.googlevideo.com/videoplayback?itag=137", now))
    }

    @Test
    fun loadErrorPolicy_failsFastOn403And410AndCapsTransientRetryDelay() {
        assertTrue(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(403))
        assertTrue(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(410))
        assertFalse(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(503))
        assertFalse(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(429))
        assertFalse(YouTubeLoadErrorHandlingPolicy.shouldFailFast(IOException("timeout")))
        assertEquals(C.TIME_UNSET, YouTubeLoadErrorHandlingPolicy.capRetryDelayMs(C.TIME_UNSET))
        assertEquals(1_000L, YouTubeLoadErrorHandlingPolicy.capRetryDelayMs(1_000L))
        assertEquals(2_000L, YouTubeLoadErrorHandlingPolicy.capRetryDelayMs(5_000L))
    }
}
