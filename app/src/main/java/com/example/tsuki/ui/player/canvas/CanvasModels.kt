package com.example.tsuki.ui.player.canvas

data class CanvasArtwork(
    val name: String,
    val artist: String,
    val albumId: String,
    val albumName: String?,
    val animated: String?,
    val animatedVertical: String?
) {
    fun primaryUrl(preferVertical: Boolean): String? {
        val square = animated?.trim()?.takeIf { it.isNotEmpty() }
        val vertical = animatedVertical?.trim()?.takeIf { it.isNotEmpty() }
        return if (preferVertical) vertical ?: square else square ?: vertical
    }

    fun fallbackUrl(preferVertical: Boolean): String? {
        val primary = primaryUrl(preferVertical)
        val candidate = if (preferVertical) animated else animatedVertical
        return candidate?.trim()?.takeIf { it.isNotEmpty() && it != primary }
    }
}

interface AppleCanvasGateway {
    suspend fun fetchByAlbum(album: String, artist: String, storefront: String): CanvasArtwork?
    suspend fun fetchBySong(song: String, artist: String, album: String?, storefront: String, durationMs: Long? = null): CanvasArtwork?
}

interface ProxyCanvasGateway {
    suspend fun fetchBySong(song: String, artist: String, storefront: String, durationMs: Long? = null): CanvasArtwork?
}

interface TidalCanvasGateway {
    suspend fun fetchBySong(song: String, artist: String, album: String?, durationMs: Long? = null): CanvasArtwork?
    suspend fun fetchByAlbum(album: String, artist: String): CanvasArtwork?
}
