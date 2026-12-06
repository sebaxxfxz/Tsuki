package com.example.tsuki.ui.player.canvas

import com.example.tsuki.lyrics.LyricsSanitizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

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

    suspend fun resolveForTrack(
        trackId: String,
        title: String,
        artist: String,
        album: String? = null
    ): CanvasArtwork? {
        if (trackId.isBlank() || title.isBlank() || artist.isBlank()) return null

        val cacheKey = "track:$trackId"
        val now = clockMs()
        positiveCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return it.artwork }
        diskCache?.get(cacheKey, now)?.let { cached ->
            positiveCache[cacheKey] = PositiveEntry(cached, now + positiveTtlMs)
            return cached
        }
        failureCooldowns[cacheKey]?.takeIf { it > now }?.let { return null }

        val cleanArtist = LyricsSanitizer.cleanArtist(artist).ifBlank { artist.trim() }
        val cleanAlbum = album
            ?.let { LyricsSanitizer.cleanTitle(it).ifBlank { it.trim() } }
            ?.takeIf { it.isNotBlank() }
        val sfList = storefronts()
        val variants = buildSongVariants(title, cleanArtist)

        var resolved: CanvasArtwork? = null

        if (cleanAlbum != null) {
            for (sf in sfList) {
                val candidate = appleGateway.fetchByAlbum(cleanAlbum, cleanArtist, sf)
                if (hasMedia(candidate) &&
                    candidate != null &&
                    (CanvasIdentityMatcher.matchesAlbumIdentity(candidate, cleanAlbum, artist) ||
                        CanvasIdentityMatcher.matchesSongIdentity(candidate, title, artist, cleanAlbum))
                ) {
                    resolved = candidate
                    break
                }
            }
        }

        if (resolved == null) {
            loop@ for ((songVariant, artistVariant) in variants) {
                for (sf in sfList) {
                    val candidate = appleGateway.fetchBySong(songVariant, artistVariant, cleanAlbum, sf)
                    if (hasMedia(candidate) &&
                        candidate != null &&
                        CanvasIdentityMatcher.matchesSongIdentity(candidate, title, artist, cleanAlbum)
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
                    val candidate = proxyGateway.fetchBySong(songVariant, artistVariant, sf)
                    if (hasMedia(candidate) &&
                        candidate != null &&
                        CanvasIdentityMatcher.matchesSongIdentity(candidate, title, artist, cleanAlbum)
                    ) {
                        resolved = candidate
                        break@loop
                    }
                }
            }
        }

        if (resolved == null) {
            for ((songVariant, artistVariant) in variants) {
                val candidate = tidalGateway.fetchBySong(songVariant, artistVariant, cleanAlbum)
                if (hasMedia(candidate) &&
                    candidate != null &&
                    CanvasIdentityMatcher.matchesSongIdentity(candidate, title, artist, cleanAlbum)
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

        return recordOutcome(cacheKey, resolved)
    }

    suspend fun resolveForAlbum(
        albumKey: String,
        albumTitle: String,
        artist: String
    ): CanvasArtwork? {
        if (albumKey.isBlank() || albumTitle.isBlank() || artist.isBlank()) return null

        val cacheKey = "album:$albumKey"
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

    private fun recordOutcome(cacheKey: String, resolved: CanvasArtwork?): CanvasArtwork? {
        val now = clockMs()
        if (resolved != null) {
            failureCooldowns.remove(cacheKey)
            positiveCache[cacheKey] = PositiveEntry(resolved, now + positiveTtlMs)
            diskCache?.put(cacheKey, resolved, now + positiveTtlMs)
        } else {
            failureCooldowns[cacheKey] = now + negativeCooldownMs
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

    private fun buildSongVariants(title: String, cleanArtist: String): List<Pair<String, String>> {
        val cleanTitle = LyricsSanitizer.cleanTitle(title).ifBlank { title.trim() }
        val normalizedTitle = CanvasIdentityMatcher.normalize(title)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        val raw = listOf(
            cleanTitle to cleanArtist,
            title.trim() to cleanArtist,
            normalizedTitle to cleanArtist
        )
        val seen = HashSet<Pair<String, String>>()
        return raw.filter { (t, a) ->
            t.isNotBlank() && a.isNotBlank() && seen.add(t.lowercase(Locale.ROOT) to a.lowercase(Locale.ROOT))
        }
    }

    private fun buildAlbumVariants(albumTitle: String): List<String> {
        val clean = LyricsSanitizer.cleanTitle(albumTitle).ifBlank { albumTitle.trim() }
        val seen = HashSet<String>()
        return listOf(clean, albumTitle.trim()).filter {
            it.isNotBlank() && seen.add(it.lowercase(Locale.ROOT))
        }
    }
}
