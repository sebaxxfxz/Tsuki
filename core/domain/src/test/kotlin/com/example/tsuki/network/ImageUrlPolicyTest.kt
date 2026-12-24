package com.example.tsuki.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageUrlPolicyTest {

    @Test
    fun normalizeImageUrl_prependsHttpsForProtocolRelativeAndRejectsBlank() {
        assertEquals(
            "https://yt3.ggpht.com/abc=s176-c-k-c0x00ffffff-no-rj",
            ImageUrlPolicy.normalizeImageUrl("//yt3.ggpht.com/abc=s176-c-k-c0x00ffffff-no-rj")
        )
        assertEquals(
            "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
            ImageUrlPolicy.normalizeImageUrl("  https://i.ytimg.com/vi/abc12345678/hqdefault.jpg  ")
        )
        assertNull(ImageUrlPolicy.normalizeImageUrl(null))
        assertNull(ImageUrlPolicy.normalizeImageUrl("   "))
    }

    @Test
    fun isValidChannelAvatarUrl_acceptsChannelPhotosAndRejectsVideoThumbnails() {
        assertTrue(ImageUrlPolicy.isValidChannelAvatarUrl("//yt3.ggpht.com/avatar=s88-c-k"))
        assertTrue(ImageUrlPolicy.isValidChannelAvatarUrl("https://yt3.googleusercontent.com/xyz=s176"))
        assertFalse(ImageUrlPolicy.isValidChannelAvatarUrl(null))
        assertFalse(ImageUrlPolicy.isValidChannelAvatarUrl(""))
        assertFalse(ImageUrlPolicy.isValidChannelAvatarUrl("https://i.ytimg.com/vi/abc12345678/hqdefault.jpg"))
        assertFalse(ImageUrlPolicy.isValidChannelAvatarUrl("https://i.ytimg.com/vi_webp/abc12345678/maxresdefault.webp"))
        assertFalse(
            ImageUrlPolicy.isValidChannelAvatarUrl(
                "https://yt3.ggpht.com/same",
                artworkUrl = "//yt3.ggpht.com/same"
            )
        )
    }

    @Test
    fun optimizeVideoCardThumbnail_preservesQualityWhenSaverOffAndDowngradesWhenOn() {
        val hq = "//i.ytimg.com/vi/abc12345678/hqdefault.jpg"
        assertEquals(
            "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
            ImageUrlPolicy.optimizeVideoCardThumbnail(hq, dataSaver = false)
        )
        assertEquals(
            "https://i.ytimg.com/vi/abc12345678/mqdefault.jpg",
            ImageUrlPolicy.optimizeVideoCardThumbnail(hq, dataSaver = true)
        )
        assertEquals(
            "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
            ImageUrlPolicy.optimizeVideoCardThumbnail("https://i.ytimg.com/vi/abc12345678/mqdefault.jpg", dataSaver = false)
        )
    }

    @Test
    fun optimizeBannerUrl_preservesPanoramicDimensions() {
        val raw = "//yt3.googleusercontent.com/banner=w1060-h175-fcrop64=1,00005a57ffffa5a8"
        assertEquals(
            "https://yt3.googleusercontent.com/banner=w1060-h175-fcrop64=1,00005a57ffffa5a8",
            ImageUrlPolicy.optimizeBannerUrl(raw)
        )
    }

    @Test
    fun subscriptionFieldEscape_roundTripsPipeCharacter() {
        val name = "Canal | Noticias | 24/7"
        val escaped = ImageUrlPolicy.escapeSubscriptionField(name)
        assertFalse(escaped.contains("|"))
        assertEquals(name, ImageUrlPolicy.unescapeSubscriptionField(escaped))
    }
}
