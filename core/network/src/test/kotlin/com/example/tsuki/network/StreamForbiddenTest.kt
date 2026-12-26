package com.example.tsuki.network

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamForbiddenTest {

    private val minuteMs = 60_000L

    @Test
    fun forbiddenVisionOsStream_pausesFastExtractAndEscalates() {
        val start = 1_000_000_000L
        val visionOs = "https://rr1.googlevideo.com/videoplayback?c=VISIONOS&itag=251"
        val android = "https://rr1.googlevideo.com/videoplayback?c=ANDROID&itag=251"

        YouTubeExtractor.notifyStreamForbidden(android, "abc", start)
        YouTubeExtractor.notifyStreamForbidden("$visionOs&expire=999999", "abc", start)
        assertFalse(YouTubeExtractor.isFastExtractBackedOff(start))
        assertFalse(YouTubeExtractor.isStreamResultStale(StreamResult(null, visionOs), start / 1000L))

        YouTubeExtractor.notifyStreamForbidden(visionOs, "abc", start)
        YouTubeExtractor.notifyStreamForbidden(visionOs, "abc", start + minuteMs)
        assertTrue(YouTubeExtractor.isFastExtractBackedOff(start + 4 * minuteMs))
        assertFalse(YouTubeExtractor.isFastExtractBackedOff(start + 5 * minuteMs))
        assertTrue(YouTubeExtractor.isStreamResultStale(StreamResult(null, visionOs), start / 1000L))
        assertFalse(YouTubeExtractor.isStreamResultStale(StreamResult(null, android), start / 1000L))

        val second = start + 6 * minuteMs
        YouTubeExtractor.notifyStreamForbidden(visionOs, "abc", second)
        assertTrue(YouTubeExtractor.isFastExtractBackedOff(second + 19 * minuteMs))
        assertFalse(YouTubeExtractor.isFastExtractBackedOff(second + 20 * minuteMs))
    }

    @Test
    fun forbiddenAndroidVrStream_pausesOnlyAndroidVr() {
        val now = 500_000_000L
        YouTubeExtractor.notifyStreamForbidden("https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR&itag=251", "abc", now)
        assertTrue(YouTubeExtractor.isAndroidVrBackedOff(now + 4 * minuteMs))
        assertFalse(YouTubeExtractor.isAndroidVrBackedOff(now + 5 * minuteMs))
    }

    @Test
    fun streamProbe_rejectsOnlyForbiddenAndGone() {
        assertFalse(probeStatus(403))
        assertFalse(probeStatus(410))
        assertTrue(probeStatus(200))
        assertTrue(probeStatus(206))
        assertTrue(probeStatus(503))
        val closedPort = ServerSocket(0).use { it.localPort }
        assertTrue(YouTubeExtractor.isStreamUrlReachable("http://127.0.0.1:$closedPort/videoplayback", "test"))
    }

    private fun probeStatus(status: Int): Boolean =
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            var requestLine = ""
            val responder = thread {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    requestLine = reader.readLine()
                    while (reader.readLine().isNotEmpty()) Unit
                    socket.getOutputStream().write("HTTP/1.1 $status X\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
            val reachable = YouTubeExtractor.isStreamUrlReachable("http://127.0.0.1:${server.localPort}/videoplayback", "test")
            responder.join(3_000)
            assertTrue(requestLine.startsWith("HEAD "))
            reachable
        }

    @Test
    fun sessionCookie_isNotAttachedToPlayerRequests() {
        assertFalse(NewPipeDownloader.shouldAttachSessionCookie("https://www.youtube.com/youtubei/v1/player?prettyPrint=false"))
        assertFalse(NewPipeDownloader.shouldAttachSessionCookie("https://youtubei.googleapis.com/youtubei/v1/player"))
        assertTrue(NewPipeDownloader.shouldAttachSessionCookie("https://www.youtube.com/youtubei/v1/browse"))
        assertTrue(NewPipeDownloader.shouldAttachSessionCookie("https://www.youtube.com/watch?v=abc"))
    }
}
