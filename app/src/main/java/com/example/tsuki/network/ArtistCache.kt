package com.example.tsuki.network

import com.example.tsuki.artist.ArtistPage
import java.security.MessageDigest

class ArtistCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class CacheKey(val browseId: String, val accountKey: String)
    private data class CacheEntry(val page: ArtistPage, val savedAtMs: Long)

    private val lock = Any()
    private val store = LinkedHashMap<CacheKey, CacheEntry>(maxEntries + 2, 0.75f, true)

    fun get(browseId: String, accountKey: String): ArtistPage? {
        if (browseId.isBlank()) return null
        val key = CacheKey(browseId, accountKey)
        val now = clockMs()
        synchronized(lock) {
            val entry = store[key] ?: return null
            if (now - entry.savedAtMs >= ttlMs) {
                store.remove(key)
                return null
            }
            return entry.page
        }
    }

    fun put(browseId: String, accountKey: String, page: ArtistPage) {
        if (browseId.isBlank()) return
        if (page.topSongs.isEmpty() && page.releases.isEmpty()) return
        val key = CacheKey(browseId, accountKey)
        val now = clockMs()
        synchronized(lock) {
            store[key] = CacheEntry(page, now)
            while (store.size > maxEntries) {
                val eldestKey = store.entries.firstOrNull()?.key ?: break
                store.remove(eldestKey)
            }
        }
    }

    fun invalidate(browseId: String) {
        if (browseId.isBlank()) return
        synchronized(lock) {
            val iterator = store.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().key.browseId == browseId) {
                    iterator.remove()
                }
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            store.clear()
        }
    }

    fun size(): Int = synchronized(lock) { store.size }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 30
        const val DEFAULT_TTL_MS = 30L * 60L * 1000L

        fun accountKeyFor(accountId: String?, cookie: String?, dataSyncId: String?): String {
            val raw = accountId?.takeIf { it.isNotBlank() }
                ?: dataSyncId?.takeIf { it.isNotBlank() }
                ?: cookie?.takeIf { it.isNotBlank() }
                ?: return "anon"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(16)
            for (i in 0 until 8) {
                sb.append((digest[i].toInt() and 0xFF).toString(16).padStart(2, '0'))
            }
            return sb.toString()
        }
    }
}
