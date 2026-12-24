package com.example.tsuki.ui.player.canvas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtistEditorialParserTest {

    private fun parse(raw: String) = parseArtistEditorialJson(Json.parseToJsonElement(raw).jsonObject)

    @Test
    fun logoTemplateIsFilledAndRatioComputed() {
        val media = parse(
            """{"editorialArtwork":{"musicContentColorLogoTrimmed":{"url":"https://a/{w}x{h}.{f}","width":1200,"height":400}}}"""
        )
        assertEquals("https://a/800x400.png", media.logoUrl)
        assertEquals(3f, media.logoAspectRatio!!, 0.001f)
    }

    @Test
    fun jpgLogoIsRequestedAsPngAndFlatBackgroundIsNotAnAccent() {
        val media = parse(
            """{"editorialArtwork":{"musicContentColorLogoTrimmed":{"url":"https://a/x.png/{w}x{h}bb.jpg","bgColor":"ffffff"}}}"""
        )
        assertEquals("https://a/x.png/800x400bb.png", media.logoUrl)
        assertNull(media.accentColorHex)
    }

    @Test
    fun motionUrlsAndKeyColorAreExtracted() {
        val media = parse(
            """{"keyColor":"aa3311","editorialVideo":{"motionArtistWide16x9":{"video":"https://v/wide.m3u8"},"motionArtistSquare1x1":{"video":"https://v/square.m3u8"}}}"""
        )
        assertEquals("https://v/square.m3u8", media.motionVideoUrl)
        assertEquals("https://v/wide.m3u8", media.motionFallbackUrl)
        assertEquals("aa3311", media.accentColorHex)
    }

    @Test
    fun missingEditorialDataIsEmpty() {
        val media = parse("""{"name":"X"}""")
        assertNull(media.logoUrl)
        assertNull(media.logoAspectRatio)
        assertNull(media.motionVideoUrl)
        assertNull(media.motionFallbackUrl)
        assertNull(media.heroImageUrl)
        assertNull(media.accentColorHex)
    }
}
