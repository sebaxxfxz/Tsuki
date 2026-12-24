package com.example.tsuki.ui.player.canvas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.Locale

private val resolutionEngine = CanvasResolutionEngine(
    appleGateway = AppleMusicCanvas,
    proxyGateway = ProxyCanvasClient,
    tidalGateway = TidalCanvasClient,
    defaultStorefront = {
        val country = Locale.getDefault().country
        if (country.length == 2) country.lowercase(Locale.ROOT) else "us"
    },
    positiveTtlMs = 7L * 86_400_000L,
    diskCache = CanvasDiskCache.metadataCache
)

suspend fun resolveCanvasUrls(
    trackId: String,
    title: String,
    artist: String,
    album: String? = null,
    preferVertical: Boolean = false,
    durationMs: Long? = null
): Pair<String?, String?>? {
    if (com.example.tsuki.network.AudioQualityPolicy.isActive()) return null
    val artwork = resolutionEngine.resolveForTrack(trackId, title, artist, album, durationMs) ?: return null
    return preparePlaybackUrls(cacheKey = trackId, artwork = artwork, preferVertical = preferVertical)
}

suspend fun resolveAlbumCanvasUrls(
    albumKey: String,
    albumTitle: String,
    artist: String
): Pair<String?, String?>? {
    if (com.example.tsuki.network.AudioQualityPolicy.isActive()) return null
    val artwork = resolutionEngine.resolveForAlbum(albumKey, albumTitle, artist) ?: return null
    return preparePlaybackUrls(cacheKey = "album_$albumKey", artwork = artwork, preferVertical = false)
}

private suspend fun preparePlaybackUrls(
    cacheKey: String,
    artwork: CanvasArtwork,
    preferVertical: Boolean
): Pair<String?, String?>? {
    var primary = artwork.primaryUrl(preferVertical)
    val fallback = artwork.fallbackUrl(preferVertical)
    if (primary != null && !primary.contains(".m3u8")) {
        CanvasDiskCache.ensureDownloaded(cacheKey, primary)?.let { primary = it.toURI().toString() }
    }
    return if (primary != null || fallback != null) Pair(primary, fallback) else null
}

@Composable
fun rememberCanvasUrls(
    trackId: String?,
    title: String?,
    artist: String?,
    album: String? = null,
    preferVertical: Boolean = false,
    durationMs: Long? = null
): Pair<String?, String?>? {
    var urls by remember(trackId, preferVertical) { mutableStateOf<Pair<String?, String?>?>(null) }
    val hasDuration = (durationMs ?: 0L) > 0L
    LaunchedEffect(trackId, title, artist, album, preferVertical, hasDuration) {
        if (trackId.isNullOrBlank() || title.isNullOrBlank() || artist.isNullOrBlank()) {
            urls = null
            return@LaunchedEffect
        }
        urls = resolveCanvasUrls(trackId, title, artist, album, preferVertical, durationMs)
    }
    return urls
}

@Composable
fun rememberAlbumCanvasUrls(
    albumKey: String?,
    albumTitle: String?,
    artist: String?
): Pair<String?, String?>? {
    var urls by remember(albumKey) { mutableStateOf<Pair<String?, String?>?>(null) }
    LaunchedEffect(albumKey, albumTitle, artist) {
        if (albumKey.isNullOrBlank() || albumTitle.isNullOrBlank() || artist.isNullOrBlank()) {
            urls = null
            return@LaunchedEffect
        }
        urls = resolveAlbumCanvasUrls(albumKey, albumTitle, artist)
    }
    return urls
}
