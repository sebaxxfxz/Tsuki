package com.example.tsuki.playback.cast

import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LanCastProtocolTest {
    private val location = "http://192.168.1.40:8060/dial/desc.xml"
    private val media = LanMedia("http://192.168.1.2:5000/t/1.m4a", "audio/mp4", "A & B <Live>", "Ñandú")

    private fun description(control: String) = """
        <?xml version="1.0"?>
        <root xmlns="urn:schemas-upnp-org:device-1-0"><device>
        <friendlyName>Sala &amp; TV</friendlyName><UDN>uuid:123</UDN><serviceList>
        <service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType><controlURL>rc/control</controlURL></service>
        <service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>$control</controlURL></service>
        </serviceList></device></root>
    """.trimIndent()

    @Test
    fun ssdpLocationIsCaseInsensitive() {
        assertEquals(location, parseSsdpLocation("HTTP/1.1 200 OK\r\nST: x\r\nLocation: $location\r\n\r\n"))
        assertNull(parseSsdpLocation("NOTIFY * HTTP/1.1\r\nLOCATION: $location\r\n\r\n"))
        assertNull(parseSsdpLocation("HTTP/1.1 200 OK\r\nLOCATION: file:///etc/hosts\r\n\r\n"))
    }

    @Test
    fun relativeAndAbsoluteControlUrlsResolve() {
        val relative = requireNotNull(parseDlnaDevice(description("/av/control"), location))
        assertEquals("http://192.168.1.40:8060/av/control", relative.controlUrl)
        assertEquals("http://192.168.1.40:8060/dial/rc/control", relative.renderingControlUrl)
        assertEquals("Sala & TV", relative.name)
        assertEquals("dlna:uuid:123", relative.id)
        val absolute = "http://192.168.1.40:9000/control"
        assertEquals(absolute, parseDlnaDevice(description(absolute), location)?.controlUrl)
    }

    @Test
    fun foreignHostAndDoctypeAreRejected() {
        assertNull(parseDlnaDevice(description("http://evil.example/control"), location))
        assertNull(parseXml("<!DOCTYPE a [<!ENTITY b \"c\">]><a>&b;</a>"))
    }

    @Test
    fun soapEnvelopeKeepsNestedMetadataEscaped() {
        val didl = buildDidl(media)
        val envelope = buildSoapEnvelope("urn:x", "SetAVTransportURI", listOf("CurrentURIMetaData" to didl))
        val metadata = requireNotNull(parseXml(envelope)?.childText("CurrentURIMetaData"))
        assertEquals(didl, metadata)
        assertEquals(media.title, parseXml(metadata)?.childText("title"))
        assertEquals(media.url, parseXml(metadata)?.childText("res"))
    }

    @Test
    fun upnpTimeRoundTrips() {
        assertEquals("01:02:03", formatUpnpTime(3_723_900L))
        assertEquals(3_723_000L, parseUpnpTime("1:02:03.500"))
        assertNull(parseUpnpTime("NOT_IMPLEMENTED"))
    }

    @Test
    fun fcastPacketsUseLittleEndianSize() {
        assertArrayEquals(byteArrayOf(1, 0, 0, 0, 2), encodeFcastPacket(FcastOpcode.PAUSE))
        val seek = readFcastPacket(encodeFcastPacket(FcastOpcode.SEEK, JSONObject().put("time", 12.5)).inputStream())
        assertEquals(5, seek.opcode)
        assertEquals(12.5, JSONObject(seek.body).getDouble("time"), 0.0)
        val volume = readFcastPacket(encodeFcastPacket(FcastOpcode.SET_VOLUME, JSONObject().put("volume", 0.4)).inputStream())
        assertEquals(8, volume.opcode)
        val play = readFcastPacket(encodeFcastPacket(FcastOpcode.PLAY, buildFcastPlay(media, 1_500L)).inputStream())
        assertEquals(1, play.opcode)
        assertEquals(media.url, JSONObject(play.body).getString("url"))
        assertEquals("audio/mp4", JSONObject(play.body).getString("container"))
        assertEquals(1.5, JSONObject(play.body).getDouble("time"), 0.0)
    }

    @Test
    fun oversizedFcastPacketIsRejected() {
        val header = byteArrayOf(-1, -1, -1, 127, 1)
        assertThrows(IOException::class.java) { readFcastPacket(header.inputStream()) }
    }

    @Test
    fun playbackUpdateIsParsed() {
        val status = parseFcastPlaybackUpdate("{\"generationTime\":1,\"time\":2.5,\"duration\":180,\"state\":1,\"speed\":1}")
        assertEquals(LanStatus(LanPlaybackState.PLAYING, 2_500L, 180_000L), status)
        assertEquals(LanPlaybackState.STOPPED, parseFcastPlaybackUpdate("{\"state\":0}").state)
    }

    @Test
    fun proxyUrlEncodesSegmentsAndIpv6() {
        assertEquals("http://10.0.0.2:4000/a%2Fb/k%20%3F.m4a", buildProxyUrl("10.0.0.2", 4000, "a/b", "k ?", "audio/mp4"))
        assertEquals("http://[fe80::1]:80/t/1.webm", buildProxyUrl("fe80::1%wlan0", 80, "t", "1", "audio/webm"))
    }

    @Test
    fun rangeHeaderIsParsed() {
        assertEquals(ByteRange(0L, null), parseRangeHeader("bytes=0-"))
        assertEquals(ByteRange(10L, 19L), parseRangeHeader("bytes=10-19"))
        assertEquals(ByteRange(-500L, null), parseRangeHeader("bytes=-500"))
        listOf(null, "bytes=", "bytes=5-1", "bytes=0-1,4-5", "items=0-1", "bytes=a-b").forEach { assertNull(parseRangeHeader(it)) }
    }

    @Test
    fun receiverStopOnlyAdvancesNearTheEnd() {
        assertTrue(isNaturalEnd(178_000L, 180_000L))
        assertTrue(isNaturalEnd(5_000L, null))
        assertFalse(isNaturalEnd(60_000L, 180_000L))
    }
}
