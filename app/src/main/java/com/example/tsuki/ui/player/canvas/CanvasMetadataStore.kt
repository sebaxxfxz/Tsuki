package com.example.tsuki.ui.player.canvas

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

interface CanvasMetadataCache {
    fun get(key: String, nowMs: Long): CanvasArtwork?
    fun put(key: String, artwork: CanvasArtwork, expiresAtMs: Long)
    fun clear()
}

@Serializable
private data class PersistedCanvasEntry(
    val key: String,
    val name: String,
    val artist: String,
    val albumId: String,
    val albumName: String? = null,
    val animated: String? = null,
    val animatedVertical: String? = null,
    val expiresAtMs: Long,
    val schemaVersion: Int = 1
)

class FileCanvasMetadataCache(
    private val fileProvider: () -> File?,
    private val maxEntries: Int = 300
) : CanvasMetadataCache {

    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }
    private val entries = LinkedHashMap<String, PersistedCanvasEntry>(maxEntries.coerceAtLeast(16), 0.75f, true)
    private var loaded = false

    private companion object {
        const val SCHEMA_VERSION = 2
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val file = fileProvider() ?: return
        if (!file.exists() || file.length() <= 0L) return
        val parsed = runCatching {
            json.decodeFromString<List<PersistedCanvasEntry>>(file.readText())
        }.getOrNull() ?: return
        parsed.filter { it.schemaVersion >= SCHEMA_VERSION }.forEach { entry ->
            entries[entry.key] = entry
        }
        trimToMaxLocked()
    }

    private fun trimToMaxLocked() {
        val cap = maxEntries.coerceAtLeast(1)
        val iter = entries.entries.iterator()
        while (entries.size > cap && iter.hasNext()) {
            iter.next()
            iter.remove()
        }
    }

    private fun persistLocked() {
        val file = fileProvider() ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val payload = json.encodeToString(entries.values.toList())
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(file)) {
                file.writeText(payload)
                tmp.delete()
            }
        }
    }

    override fun get(key: String, nowMs: Long): CanvasArtwork? = synchronized(lock) {
        ensureLoadedLocked()
        val entry = entries[key] ?: return null
        if (entry.expiresAtMs <= nowMs) {
            entries.remove(key)
            persistLocked()
            return null
        }
        CanvasArtwork(
            name = entry.name,
            artist = entry.artist,
            albumId = entry.albumId,
            albumName = entry.albumName,
            animated = entry.animated,
            animatedVertical = entry.animatedVertical
        )
    }

    override fun put(key: String, artwork: CanvasArtwork, expiresAtMs: Long) = synchronized(lock) {
        ensureLoadedLocked()
        entries[key] = PersistedCanvasEntry(
            key = key,
            name = artwork.name,
            artist = artwork.artist,
            albumId = artwork.albumId,
            albumName = artwork.albumName,
            animated = artwork.animated,
            animatedVertical = artwork.animatedVertical,
            expiresAtMs = expiresAtMs,
            schemaVersion = SCHEMA_VERSION
        )
        trimToMaxLocked()
        persistLocked()
    }

    override fun clear() = synchronized(lock) {
        entries.clear()
        loaded = true
        runCatching { fileProvider()?.delete() }
        Unit
    }
}
