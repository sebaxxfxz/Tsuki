package com.example.tsuki.ui.player.canvas

import com.example.tsuki.lyrics.LyricsSanitizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CanvasResolutionEngine(
    private val appleGateway: AppleCanvasGateway,
    private val proxyGateway: ProxyCanvasGateway,
    private val tidalGateway: TidalCanvasGateway,
    private val defaultStorefront: () -> String,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val positiveTtlMs: Long = 86_400_000L,
    private val negativeCooldownMs: Long = 60_000L,
    private val diskCache: CanvasMetadataCache? = null
) {

    private data class PositiveEntry(
        val artwork: CanvasArtwork,
        val expiresAtMs: Long
    )

    private val positiveCache = ConcurrentHashMap<String, PositiveEntry>()
    private val failureCooldowns = ConcurrentHashMap<String, Long>()

    private val inFlight = ConcurrentHashMap<String, Mutex>()

    suspend fun resolveForTrack(
        trackId: String,
        title: String,
        artist: String,
        album: String? = null,
        durationMs: Long? = null
    ): CanvasArtwork? {
        if (trackId.isBlank() || title.isBlank() || artist.isBlank()) return null

        val cacheKey = "track:$trackId"
        trimCaches()
        return inFlight.getOrPut(cacheKey) { Mutex() }.withLock {
            resolveTrackLocked(cacheKey, title, artist, album, durationMs)
        }
    }

    private suspend fun resolveTrackLocked(
        cacheKey: String,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long?
    ): CanvasArtwork? {
        val failureKey = if ((durationMs ?: 0L) > 0L) "$cacheKey:timed" else cacheKey
        val now = clockMs()
        positiveCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return it.artwork }
        diskCache?.get(cacheKey, now)?.let { cached ->
            positiveCache[cacheKey] = PositiveEntry(cached, now + positiveTtlMs)
            return cached
        }
        failureCooldowns[failureKey]?.takeIf { it > now }?.let { return null }

        val cleanArtist = LyricsSanitizer.cleanArtist(artist).ifBlank { artist.trim() }
        val cleanAlbum = album
            ?.let { CanvasIdentityMatcher.stripNoise(it) }
            ?.takeIf { it.isNotBlank() && it.lowercase(Locale.ROOT) !in placeholderAlbums }
        val cleanTitle = cleanSongTitle(title, cleanArtist)
        val sfList = storefronts()
        val variants = buildSongVariants(title, cleanTitle, cleanArtist)

        var resolved: CanvasArtwork? = null

        if (cleanAlbum != null) {
            for (sf in sfList) {
                val candidate = appleGateway.fetchByAlbum(cleanAlbum, cleanArtist, sf)
                if (hasMedia(candidate) &&
                    candidate != null &&
                    CanvasIdentityMatcher.matchesAlbumIdentity(candidate, cleanAlbum, artist)
                ) {
                    resolved = candidate
                    break
                }
            }
        }

        if (resolved == null) {
            loop@ for ((songVariant, artistVariant) in variants) {
                for (sf in sfList) {
                    val candidate = appleGateway.fetchBySong(songVariant, artistVariant, cleanAlbum, sf, durationMs)
                    if (hasMedia(candidate) &&
                        candidate != null &&
                        CanvasIdentityMatcher.matchesSongIdentity(candidate, cleanTitle, artist, cleanAlbum)
                    ) {
                        resolved = candidate
                        break@loop
                    }
                }
            }
        }

        if (resolved == null) {
            loop@ for ((songVariant, artistVariant) in variants) {
                for (sf in sfList) {
                    val candidate = proxyGateway.fetchBySong(songVariant, artistVariant, sf, durationMs)
                    if (hasMedia(candidate) &&
                        candidate != null &&
                        CanvasIdentityMatcher.matchesSongIdentity(candidate, cleanTitle, artist, cleanAlbum)
                    ) {
                        resolved = candidate
                        break@loop
                    }
                }
            }
        }

        if (resolved == null) {
            for ((songVariant, artistVariant) in variants) {
                val candidate = tidalGateway.fetchBySong(songVariant, artistVariant, cleanAlbum, durationMs)
                if (hasMedia(candidate) &&
                    candidate != null &&
                    CanvasIdentityMatcher.matchesSongIdentity(candidate, cleanTitle, artist, cleanAlbum)
                ) {
                    resolved = candidate
                    break
                }
            }
        }

        if (resolved == null && cleanAlbum != null) {
            val candidate = tidalGateway.fetchByAlbum(cleanAlbum, cleanArtist)
            if (hasMedia(candidate) &&
                candidate != null &&
                CanvasIdentityMatcher.matchesAlbumIdentity(candidate, cleanAlbum, artist)
            ) {
                resolved = candidate
            }
        }

        return recordOutcome(cacheKey, resolved, failureKey)
    }

    suspend fun resolveForAlbum(
        albumKey: String,
        albumTitle: String,
        artist: String
    ): CanvasArtwork? {
        if (albumKey.isBlank() || albumTitle.isBlank() || artist.isBlank()) return null

        val cacheKey = "album:$albumKey"
        trimCaches()
        val now = clockMs()
        positiveCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return it.artwork }
        diskCache?.get(cacheKey, now)?.let { cached ->
            positiveCache[cacheKey] = PositiveEntry(cached, now + positiveTtlMs)
            return cached
        }
        failureCooldowns[cacheKey]?.takeIf { it > now }?.let { return null }

        val cleanArtist = LyricsSanitizer.cleanArtist(artist).ifBlank { artist.trim() }
        val albumVariants = buildAlbumVariants(albumTitle)
        val sfList = storefronts()

        var resolved: CanvasArtwork? = null

        loop@ for (albumVariant in albumVariants) {
            for (sf in sfList) {
                val candidate = appleGateway.fetchByAlbum(albumVariant, cleanArtist, sf)
                if (hasMedia(candidate) &&
                    candidate != null &&
                    CanvasIdentityMatcher.matchesAlbumIdentity(candidate, albumTitle, artist)
                ) {
                    resolved = candidate
                    break@loop
                }
            }
        }

        if (resolved == null) {
            for (albumVariant in albumVariants) {
                val candidate = tidalGateway.fetchByAlbum(albumVariant, cleanArtist)
                if (hasMedia(candidate) &&
                    candidate != null &&
                    CanvasIdentityMatcher.matchesAlbumIdentity(candidate, albumTitle, artist)
                ) {
                    resolved = candidate
                    break
                }
            }
        }

        return recordOutcome(cacheKey, resolved)
    }

    private fun trimCaches() {
        if (positiveCache.size >= MAX_CACHE_ENTRIES) positiveCache.clear()
        if (failureCooldowns.size >= MAX_CACHE_ENTRIES) failureCooldowns.clear()
        if (inFlight.size >= MAX_CACHE_ENTRIES) inFlight.clear()
    }

    private fun recordOutcome(
        cacheKey: String,
        resolved: CanvasArtwork?,
        failureKey: String = cacheKey
    ): CanvasArtwork? {
        val now = clockMs()
        if (resolved != null) {
            failureCooldowns.remove(failureKey)
            positiveCache[cacheKey] = PositiveEntry(resolved, now + positiveTtlMs)
            diskCache?.put(cacheKey, resolved, now + positiveTtlMs)
        } else {
            failureCooldowns[failureKey] = now + negativeCooldownMs
        }
        return resolved
    }

    private fun hasMedia(artwork: CanvasArtwork?): Boolean {
        if (artwork == null) return false
        return !artwork.animated.isNullOrBlank() || !artwork.animatedVertical.isNullOrBlank()
    }

    private fun storefronts(): List<String> {
        val local = defaultStorefront()
            .trim()
            .lowercase(Locale.ROOT)
            .takeIf { it.length == 2 && it.all { ch -> ch in 'a'..'z' } }
        return listOfNotNull(local, "us").distinct()
    }

    private fun cleanSongTitle(title: String, cleanArtist: String): String {
        val stripped = CanvasIdentityMatcher.stripNoise(title)
        val prefix = "$cleanArtist - "
        return if (stripped.startsWith(prefix, ignoreCase = true)) stripped.substring(prefix.length) else stripped
    }

    private fun buildSongVariants(title: String, cleanTitle: String, cleanArtist: String): List<Pair<String, String>> {
        return listOf(cleanTitle, title.trim())
            .filter { it.isNotBlank() && cleanArtist.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .map { it to cleanArtist }
    }

    private fun buildAlbumVariants(albumTitle: String): List<String> {
        return listOf(CanvasIdentityMatcher.stripNoise(albumTitle), albumTitle.trim())
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    private companion object {
        private const val MAX_CACHE_ENTRIES = 200

        val placeholderAlbums = setOf("album", "unknown album", "single")
    }
}
