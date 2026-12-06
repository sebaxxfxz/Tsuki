package com.example.tsuki.playlistimport


data class ImportedSong(
    val title: String,
    val artists: List<String>,
    val album: String? = null,
    val durationMs: Int? = null,
    val videoId: String? = null,
    val thumbnailUrl: String? = null
) {
    val artistsText: String get() = artists.joinToString(", ")
    val searchQuery: String get() = "$title${if (artists.isNotEmpty()) " - ${artists.joinToString(" ")}" else ""}"
}

object PlaylistCsvParser {






    fun parse(content: String): List<ImportedSong> {
        val lines = content.lineSequence()
            .map { it.trim('\uFEFF') }
            .filter { it.isNotBlank() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val header = splitCsvLine(lines.first()).map { normalizeHeaderCell(it) }
        var titleIdx = header.indexOfFirst { it in TITLE_HEADERS }
        var artistIdx = header.indexOfFirst { it in ARTIST_HEADERS }
        val albumIdx = header.indexOfFirst { it in ALBUM_HEADERS }
        val durationIdx = header.indexOfFirst { it in DURATION_HEADERS }
        val hasHeader = titleIdx >= 0 || artistIdx >= 0
        if (!hasHeader) {
            titleIdx = 0
            artistIdx = if (header.size > 1) 1 else -1
        }

        return lines.drop(if (hasHeader) 1 else 0)
            .mapNotNull { line ->
                val cells = splitCsvLine(line)
                val title = cells.getOrNull(titleIdx)?.trim()?.trim('"')?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val rawArtist = artistIdx
                    .takeIf { it >= 0 }
                    ?.let { cells.getOrNull(it) }
                    ?.trim()?.trim('"')
                val artists = if (rawArtist.isNullOrBlank()) emptyList() else {
                    if (rawArtist.contains(';') || rawArtist.contains('|')) {
                        rawArtist.split(';', '|').map { it.trim().trim('"') }.filter { it.isNotBlank() }
                    } else if (rawArtist.contains(", ")) {
                        rawArtist.split(", ").map { it.trim().trim('"') }.filter { it.isNotBlank() }
                    } else {
                        listOf(rawArtist)
                    }
                }
                val album = albumIdx.takeIf { it >= 0 }?.let { cells.getOrNull(it)?.trim()?.trim('"')?.takeIf { a -> a.isNotBlank() } }
                val durationMs = durationIdx.takeIf { it >= 0 }?.let { cells.getOrNull(it)?.trim()?.trim('"') }?.let { dStr ->
                    dStr.toIntOrNull() ?: if (dStr.contains(":")) {
                        val parts = dStr.split(":")
                        if (parts.size == 2) {
                            ((parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)) * 1000
                        } else null
                    } else null
                }
                ImportedSong(title = title, artists = artists, album = album, durationMs = durationMs)
            }
    }

    private val TITLE_HEADERS = setOf("title", "tracktitle", "songtitle", "trackname", "name")
    private val ARTIST_HEADERS = setOf("artist", "artists", "artistname", "artistnames", "trackartist")
    private val ALBUM_HEADERS = setOf("album", "albumname", "trackalbum", "record")
    private val DURATION_HEADERS = setOf("duration", "durationms", "trackduration", "length", "time")

    private fun normalizeHeaderCell(cell: String): String =
        cell.trim().trim('"').lowercase().replace(Regex("""[_\s]"""), "")

    private fun splitCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"'); i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    cells.add(sb.toString()); sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        cells.add(sb.toString())
        return cells.map { it.trim().removeSurrounding("\"").replace("\"\"", "\"") }
    }
}

object PlaylistM3uParser {

    fun parse(content: String): List<ImportedSong> {
        val normalized = content.trimStart('\uFEFF', '\n', '\r', ' ', '\t')
        if (!normalized.contains("#EXTM3U")) {
            val fallback = normalized.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { line ->
                val clean = line.trim()
                if (clean.isBlank()) null else ImportedSong(title = clean.substringAfterLast('/').substringAfterLast('\\'), artists = emptyList())
            }.toList()
            if (fallback.isNotEmpty() && fallback.size >= 2) return fallback
            return emptyList()
        }
        return normalized.lineSequence()
            .filter { it.trimStart().startsWith("#EXTINF:") }
            .mapNotNull { line ->
                val info = line.trim().removePrefix("#EXTINF:")
                val commaIdx = info.indexOf(',')
                val text = if (commaIdx >= 0) info.substring(commaIdx + 1) else info
                val dashIdx = text.indexOf(" - ")
                if (dashIdx > 0) {
                    ImportedSong(
                        title = text.substring(dashIdx + 3).trim(),
                        artists = text.substring(0, dashIdx).split(';', '|', ',').map { it.trim() }.filter { it.isNotBlank() }
                    )
                } else {
                    ImportedSong(title = text.trim(), artists = emptyList())
                }.takeIf { it.title.isNotBlank() }
            }
            .toList()
    }
}

object ArchiveTuneBackupParser {
    fun isZip(bytes: ByteArray): Boolean = bytes.size > 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
    fun extractTextFromZip(bytes: ByteArray): String? {
        return try {
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                var best: String? = null
                var bestSize = 0
                while (entry != null) {
                    val name = entry.name.lowercase()
                    if (!entry.isDirectory && (name.endsWith(".json") || name.endsWith(".csv") || name.endsWith(".m3u") || name.endsWith(".m3u8") || name.contains("playlist"))) {
                        val text = zis.readBytes().toString(Charsets.UTF_8)
                        if (text.isNotBlank() && text.length > bestSize) { best = text; bestSize = text.length }
                        if (name.endsWith(".json") && text.trimStart().startsWith("{")) return text
                    }
                    entry = zis.nextEntry
                }
                best
            }
        } catch (_: Exception) { null }
    }

    fun extractArchiveTuneDbPlaylists(context: android.content.Context, bytes: ByteArray): com.example.tsuki.playlistimport.SpotifyParsedResult? {
        return try {
            val tmpDir = java.io.File(context.cacheDir, "archivetune_import_${System.currentTimeMillis()}")
            tmpDir.mkdirs()
            val entryNames = LinkedHashSet<String>()
            var hasDb = false
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && com.example.tsuki.data.backup.UniversalBackupCodec.validateZipEntryPath(entry.name)) {
                        val baseName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                        if (baseName.isNotBlank()) {
                            entryNames.add(baseName)
                            val outFile = java.io.File(tmpDir, baseName)
                            val lower = baseName.lowercase()
                            if (lower.endsWith(".db") || lower.endsWith(".db-wal") || lower.endsWith(".db-shm") || lower.endsWith(".xml") || baseName == "Music Database" || lower.endsWith(".json")) {
                                outFile.outputStream().use { out -> zis.copyTo(out) }
                                if (lower.endsWith(".db") || baseName == "Music Database") hasDb = true
                            }
                        }
                    }
                    entry = zis.nextEntry
                }
            }
            if (!hasDb) {
                tmpDir.deleteRecursively()
                return null
            }
            val files = tmpDir.listFiles()?.toList().orEmpty()
            val dbFile = files.firstOrNull { it.name.equals("song.db", ignoreCase = true) }
                ?: files.firstOrNull { it.name == "Music Database" }
                ?: files.firstOrNull { it.name.lowercase().endsWith(".db") }
                ?: run { tmpDir.deleteRecursively(); return null }
            val db = try {
                android.database.sqlite.SQLiteDatabase.openDatabase(dbFile.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
            } catch (_: Exception) {
                tmpDir.deleteRecursively()
                return null
            }
            try {
                val bundle = com.example.tsuki.data.backup.ForeignSqliteBackupParser.parse(
                    com.example.tsuki.data.backup.AndroidSqliteTableReader(db),
                    entryNames
                )
                val targetPlaylist = bundle.playlists.maxByOrNull { it.tracks.size }
                val tracks = when {
                    targetPlaylist != null && targetPlaylist.tracks.isNotEmpty() -> targetPlaylist.tracks
                    bundle.favorites.isNotEmpty() -> bundle.favorites
                    else -> bundle.watchHistory.map {
                        com.example.tsuki.domain.model.MediaTrack(
                            id = it.videoId,
                            videoId = it.videoId,
                            title = it.title,
                            artist = it.artist,
                            artworkUrl = it.artworkUrl
                        )
                    }
                }
                if (tracks.isEmpty()) return null
                val sourceLabel = bundle.sourceFormat.name
                val name = targetPlaylist?.let { "${it.name} ($sourceLabel) • ${tracks.size}" }
                    ?: if (bundle.favorites.isNotEmpty()) "Tus Me Gusta ($sourceLabel) • ${tracks.size}"
                    else "Respaldo ($sourceLabel) • ${tracks.size}"
                val songs = tracks.map { t ->
                    ImportedSong(
                        title = t.title.trim(),
                        artists = t.artist.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        album = t.album.takeIf { it.isNotBlank() },
                        durationMs = t.durationMs.toInt().takeIf { it > 0 },
                        videoId = (t.videoId ?: t.id).takeIf { it.length == 11 },
                        thumbnailUrl = t.artworkUrl
                    )
                }
                com.example.tsuki.playlistimport.SpotifyParsedResult(name, songs)
            } finally {
                try { db.close() } catch (_: Exception) {}
                try { tmpDir.deleteRecursively() } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            android.util.Log.w("ArchiveTuneParser", "extractArchiveTuneDbPlaylists failed: ${e.message}", e)
            null
        }
    }
}
