package com.example.tsuki.ui.components

import com.example.tsuki.network.AudioQualityPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkQualityTest {

    @After
    fun reset() {
        AudioQualityPolicy.setDataSaverActive(false)
    }

    @Test
    fun upgradeImageUrlPromotesGoogleUserContentDimensionsToHiRes() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj",
            upgradeImageUrl("https://lh3.googleusercontent.com/abc=w60-h60-l90-rj")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj",
            upgradeImageUrl("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=s1200-c-k-c0x00ffffff-no-rj",
            upgradeImageUrl("https://lh3.googleusercontent.com/abc=s120-c-k-c0x00ffffff-no-rj")
        )
    }

    @Test
    fun artworkCandidateUrlsOrdersYtimgFromHighestToOriginal() {
        val original = "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg?sqp=-oaymwEc&rs=ABC"
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/4NRXx6U8ABQ/maxresdefault.jpg",
                "https://i.ytimg.com/vi/4NRXx6U8ABQ/sddefault.jpg",
                "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg",
                original
            ),
            artworkCandidateUrls(original)
        )
    }

    @Test
    fun artworkCandidateUrlsStartsWithHiResAndKeepsFallbackForGoogleUserContent() {
        val original = "https://lh3.googleusercontent.com/abc=w120-h120-l90-rj"
        val candidates = artworkCandidateUrls(original)
        assertEquals("https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj", candidates.first())
        assertTrue(candidates.contains(original))
    }

    @Test
    fun listImageDiskCacheKeyDoesNotPoisonOriginalHighResUrl() {
        assertEquals(
            "https://i.ytimg.com/vi/4NRXx6U8ABQ/mqdefault.jpg",
            listImageDiskCacheKey("https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w320-h320-l90-rj",
            listImageDiskCacheKey("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj")
        )
    }

    @Test
    fun artworkCandidateUrlsKeepsHiResCandidatesEvenWhenDataSaverActive() {
        AudioQualityPolicy.setDataSaverActive(true)
        val ytOriginal = "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg?sqp=-oaymwEc&rs=ABC"
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/4NRXx6U8ABQ/maxresdefault.jpg",
                "https://i.ytimg.com/vi/4NRXx6U8ABQ/sddefault.jpg",
                "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg",
                ytOriginal
            ),
            artworkCandidateUrls(ytOriginal)
        )

        val gcuSmall = "https://lh3.googleusercontent.com/abc=w120-h120-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj",
            artworkCandidateUrls(gcuSmall).first()
        )
    }

    @Test
    fun optimizeAvatarThumbnailCapsDimensionsTo160() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w160-h160-l90-rj",
            optimizeAvatarThumbnail("https://lh3.googleusercontent.com/abc=w800-h800-l90-rj")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=s160-c-k",
            optimizeAvatarThumbnail("https://lh3.googleusercontent.com/abc=s800-c-k")
        )
        assertEquals(
            "https://i.ytimg.com/vi/4NRXx6U8ABQ/mqdefault.jpg",
            optimizeAvatarThumbnail("https://i.ytimg.com/vi/4NRXx6U8ABQ/maxresdefault.jpg")
        )
    }
}
