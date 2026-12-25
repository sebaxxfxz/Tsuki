package com.example.tsuki.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.LyricsDatabase
import com.example.tsuki.data.local.RecognitionHistoryManager
import com.example.tsuki.data.local.SearchHistoryPolicy
import com.example.tsuki.data.local.SearchHistoryStore
import com.example.tsuki.data.local.TSukiChannelSubscription
import com.example.tsuki.data.local.TSukiSubscriptionRepository
import com.example.tsuki.data.local.TrackTagsManager
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupManager {

    private const val MAX_ZIP_ENTRIES = 100_000
    private const val MAX_PLAY_EVENTS = 20_000
    private const val MAX_UNPACKED_BYTES = 512L * 1024L * 1024L

    private val DATA_FILE = Regex(
        "(.+\\.(json|db|sqlite3?)|music database)(-wal|-shm|-journal)?",
        RegexOption.IGNORE_CASE
    )

    fun filterBundle(
        bundle: BackupBundle,
        options: BackupExportOptions
    ): BackupBundle = bundle.copy(
        playlists = if (options.playlists) bundle.playlists else emptyList(),
        favorites = if (options.favorites) bundle.favorites else emptyList(),
        watchHistory = if (options.history) bundle.watchHistory else emptyList(),
        playEvents = if (options.history) bundle.playEvents else emptyList(),
        lyrics = if (options.lyrics) bundle.lyrics else emptyList(),
        trackTags = if (options.tags) bundle.trackTags else emptyList(),
        recognitions = if (options.recognitions) bundle.recognitions else emptyList(),
        searchHistory = if (options.searchHistory) bundle.searchHistory else emptyList(),
        subscriptions = if (options.subscriptions) bundle.subscriptions else emptyList(),
        settings = if (options.settings || options.credentials) {
            bundle.settings?.let { DataStoreBackupHelper.filterSettings(it, options.settings, options.credentials) }
        } else {
            null
        }
    )

    fun writeTsukiZip(bundle: BackupBundle, outputStream: OutputStream) {
        val jsonText = UniversalBackupCodec.encodeTsukiJson(bundle)
        ZipOutputStream(outputStream.buffered()).use { zos ->
            zos.putNextEntry(ZipEntry("tsuki_backup.json"))
            zos.write(jsonText.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    suspend fun exportAll(
        context: Context,
        uri: Uri,
        format: BackupExportFormat = BackupExportFormat.TSUKI_JSON,
        options: BackupExportOptions = BackupExportOptions()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bundle = filterBundle(collectBundle(context, options), options)
            val tmpDir = newTempDir(context)
            try {
                val staged = File(tmpDir, "export.bin")
                when (format) {
                    BackupExportFormat.TSUKI_JSON ->
                        staged.writeText(UniversalBackupCodec.encodeTsukiJson(bundle), Charsets.UTF_8)
                    BackupExportFormat.TSUKI_UNIVERSAL_ZIP -> writeTsukiZip(bundle, staged.outputStream())
                }
                val output = context.contentResolver.openOutputStream(uri, "wt")
                    ?: error("No se pudo abrir el archivo de destino")
                output.use { out -> staged.inputStream().use { it.copyTo(out) } }
                Unit
            } finally {
                tmpDir.deleteRecursively()
            }
        }
    }

    private suspend fun collectBundle(
        context: Context,
        options: BackupExportOptions = BackupExportOptions()
    ): BackupBundle {
        val playlists = if (options.playlists) {
            com.example.tsuki.di.koinGet<LocalPlaylistManager>().getAllPlaylists().map { BackupPlaylist(it.name, it.tracks) }
        } else {
            emptyList()
        }
        val favorites = if (options.favorites) {
            com.example.tsuki.di.koinGet<FavoritesManager>().getFavoriteTracks()
        } else {
            emptyList()
        }
        val history = if (options.history) {
            com.example.tsuki.di.koinGet<WatchHistoryManager>().getAllHistory()
        } else {
            emptyList()
        }
        val playEvents = if (options.history) {
            com.example.tsuki.di.koinGet<WatchHistoryManager>().getAllPlayEvents(MAX_PLAY_EVENTS)
        } else {
            emptyList()
        }
        val lyrics = if (options.lyrics) {
            com.example.tsuki.di.koinGet<LyricsDatabase>().getAllCachedLyrics().map { rec ->
                BackupLyricsEntry(
                    videoId = rec.videoId,
                    title = rec.title,
                    artist = rec.artist,
                    lyricsRaw = rec.lyricsRaw,
                    source = rec.source,
                    offsetMs = rec.offsetMs
                )
            }
        } else {
            emptyList()
        }
        val trackTags = if (options.tags) {
            com.example.tsuki.di.koinGet<TrackTagsManager>().getAllTags()
        } else {
            emptyList()
        }
        val recognitions = if (options.recognitions) {
            com.example.tsuki.di.koinGet<RecognitionHistoryManager>().getAllEntries()
        } else {
            emptyList()
        }
        val searchHistory = if (options.searchHistory) {
            SearchHistoryStore(context).history.first()
        } else {
            emptyList()
        }
        val subscriptions = if (options.subscriptions) {
            com.example.tsuki.di.koinGet<TSukiSubscriptionRepository>().getAllSubscriptions().first()
                .map { BackupSubscription(it.channelId, it.channelName, it.channelThumbnail) }
        } else {
            emptyList()
        }
        val settings = if (options.settings || options.credentials) {
            DataStoreBackupHelper.exportSettings(
                context = context,
                includeSensitive = options.credentials,
                includeGeneralSettings = options.settings
            )
        } else {
            null
        }

        return BackupBundle(
            sourceFormat = BackupSourceFormat.TSUKI_ZIP,
            exportedAt = System.currentTimeMillis(),
            playlists = playlists,
            favorites = favorites,
            watchHistory = history,
            playEvents = playEvents,
            recognitions = recognitions,
            trackTags = trackTags,
            lyrics = lyrics,
            searchHistory = searchHistory,
            subscriptions = subscriptions,
            settings = settings
        )
    }

    suspend fun inspectBackup(context: Context, uri: Uri): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching { previewOf(loadBundle(context, uri)) }
    }

    suspend fun importBackup(
        context: Context,
        uri: Uri,
        options: BackupExportOptions = BackupExportOptions()
    ): Result<ImportSummary> = withContext(Dispatchers.IO) {
        runCatching { applyBundle(context, filterBundle(loadBundle(context, uri), options)) }
    }

    internal fun previewOf(bundle: BackupBundle): BackupPreview {
        val settings = bundle.settings ?: JsonObject(emptyMap())
        return BackupPreview(
            sourceFormat = bundle.sourceFormat,
            exportedAt = bundle.exportedAt,
            playlistsCount = bundle.playlists.size,
            tracksCount = bundle.playlists.sumOf { it.tracks.size },
            favoritesCount = bundle.favorites.size,
            historyCount = bundle.watchHistory.size,
            playEventsCount = bundle.playEvents.size,
            lyricsCount = bundle.lyrics.size,
            tagsCount = bundle.trackTags.size,
            recognitionsCount = bundle.recognitions.size,
            subscriptionsCount = bundle.subscriptions.size,
            searchHistoryCount = bundle.searchHistory.size,
            hasSettings = DataStoreBackupHelper.filterSettings(settings, general = true, credentials = false).isNotEmpty(),
            hasCredentials = DataStoreBackupHelper.filterSettings(settings, general = false, credentials = true).isNotEmpty()
        )
    }

    private fun loadBundle(context: Context, uri: Uri): BackupBundle {
        val tmpDir = newTempDir(context)
        try {
            val inputFile = File(tmpDir, "incoming.bin")
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: error("No se pudo abrir el archivo de origen")
            inputStream.use { inp ->
                inputFile.outputStream().use { out -> inp.copyTo(out) }
            }
            return parseBackupFile(tmpDir, inputFile)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    private fun newTempDir(context: Context): File =
        File(context.cacheDir, "backup_tmp_${UUID.randomUUID()}").apply { mkdirs() }

    internal fun parseBackupFile(tmpDir: File, inputFile: File): BackupBundle {
        val header = readHeader(inputFile)
        val source = if (UniversalBackupCodec.isGzipMagic(header)) {
            File(tmpDir, "gunzipped.bin").also { target ->
                GZIPInputStream(inputFile.inputStream().buffered()).use { inp ->
                    target.outputStream().use { out -> copyLimited(inp, out, 0L) }
                }
            }
        } else {
            inputFile
        }
        val sourceHeader = readHeader(source)
        val bundle = when {
            UniversalBackupCodec.isZipMagic(sourceHeader) -> parseZipBackup(tmpDir, source)
            UniversalBackupCodec.isSqliteMagic(sourceHeader) -> parseSqliteFile(source, emptySet())
            UniversalBackupCodec.looksLikeJsonObject(sourceHeader) ->
                UniversalBackupCodec.parseJson(source.readText(Charsets.UTF_8))
            else -> null
        } ?: error("El archivo no contiene un backup válido")

        val isEmpty = bundle.playlists.isEmpty() &&
            bundle.favorites.isEmpty() &&
            bundle.watchHistory.isEmpty() &&
            bundle.playEvents.isEmpty() &&
            bundle.lyrics.isEmpty() &&
            bundle.trackTags.isEmpty() &&
            bundle.recognitions.isEmpty() &&
            bundle.searchHistory.isEmpty() &&
            bundle.subscriptions.isEmpty() &&
            bundle.settings.isNullOrEmpty()
        if (isEmpty) error("El backup no contenía datos reconocibles")
        return bundle
    }

    private fun readHeader(file: File): ByteArray {
        val header = ByteArray(16)
        val read = file.inputStream().use { it.read(header) }
        return header.copyOf(read.coerceAtLeast(0))
    }

    private fun copyLimited(input: InputStream, output: OutputStream, alreadyRead: Long): Long {
        var total = alreadyRead
        val buf = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_UNPACKED_BYTES) error("El archivo excede el tamaño máximo permitido")
            output.write(buf, 0, read)
        }
        return total
    }

    private fun parseZipBackup(tmpDir: File, zipFile: File): BackupBundle {
        val extractDir = File(tmpDir, "unzipped").apply { mkdirs() }
        val entryNames = LinkedHashSet<String>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) error("El archivo ZIP excede el límite de entradas")
                val name = entry.name
                if (!UniversalBackupCodec.validateZipEntryPath(name)) {
                    error("Entrada ZIP inválida: $name")
                }
                if (!entry.isDirectory) {
                    val baseName = name.substringAfterLast('/').substringAfterLast('\\')
                    val target = File(extractDir, baseName)
                    val nested = '/' in name || '\\' in name
                    if (baseName.isNotBlank() && (!nested || DATA_FILE.matches(baseName) && !target.exists())) {
                        entryNames.add(baseName)
                        target.outputStream().use { out -> totalBytes = copyLimited(zis, out, totalBytes) }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val tsukiJson = File(extractDir, "tsuki_backup.json")
        if (tsukiJson.exists()) {
            UniversalBackupCodec.parseJson(tsukiJson.readText(Charsets.UTF_8))?.let { parsed ->
                return parsed.copy(sourceFormat = BackupSourceFormat.TSUKI_ZIP)
            }
        }

        val files = extractDir.listFiles()?.toList().orEmpty()
        val sqliteCandidate = files.firstOrNull { it.name.equals("song.db", ignoreCase = true) }
            ?: files.firstOrNull { it.name.equals("Music Database", ignoreCase = true) }
            ?: files.firstOrNull { it.name.lowercase().endsWith(".db") }
            ?: files.firstOrNull { f ->
                val h = ByteArray(16)
                val n = runCatching { f.inputStream().use { it.read(h) } }.getOrDefault(0)
                n >= 16 && UniversalBackupCodec.isSqliteMagic(h)
            }

        if (sqliteCandidate != null) {
            return parseSqliteFile(sqliteCandidate, entryNames)
        }

        val jsonCandidate = files.firstOrNull { it.name.lowercase().endsWith(".json") && !it.name.equals("backup.json", ignoreCase = true) }
        if (jsonCandidate != null) {
            UniversalBackupCodec.parseJson(jsonCandidate.readText(Charsets.UTF_8))?.let { return it }
        }

        error("No se encontró una base de datos ni JSON compatible dentro del archivo")
    }

    private fun parseSqliteFile(dbFile: File, zipEntryNames: Set<String>): BackupBundle {
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        return try {
            ForeignSqliteBackupParser.parse(AndroidSqliteTableReader(db), zipEntryNames)
        } finally {
            runCatching { db.close() }
        }
    }

    private suspend fun applyBundle(context: Context, bundle: BackupBundle): ImportSummary {
        val playlistManager = com.example.tsuki.di.koinGet<LocalPlaylistManager>()
        val favoritesManager = com.example.tsuki.di.koinGet<FavoritesManager>()
        val watchManager = com.example.tsuki.di.koinGet<WatchHistoryManager>()
        val recognitionManager = com.example.tsuki.di.koinGet<RecognitionHistoryManager>()
        val tagsManager = com.example.tsuki.di.koinGet<TrackTagsManager>()
        val lyricsDb = com.example.tsuki.di.koinGet<LyricsDatabase>()
        val searchStore = SearchHistoryStore(context)
        val subRepo = com.example.tsuki.di.koinGet<TSukiSubscriptionRepository>()

        var playlistsImported = 0
        var tracksImported = 0
        val existingPlaylists = playlistManager.getAllPlaylists()
        val existingNames = existingPlaylists.map { it.name }.toMutableSet()
        val existingSignatures = existingPlaylists.associate { pl ->
            pl.name.lowercase() to pl.tracks.map { it.videoId ?: it.id }
        }

        for (pl in bundle.playlists) {
            val cleanName = pl.name.trim()
            if (cleanName.isBlank()) continue
            val incomingIds = pl.tracks.map { it.videoId ?: it.id }
            val existingIds = existingSignatures[cleanName.lowercase()]
            if (existingIds != null && existingIds == incomingIds) {
                continue
            }
            var candidate = cleanName
            var suffix = 1
            while (candidate in existingNames) {
                candidate = "$cleanName (importada${if (suffix > 1) " $suffix" else ""})"
                suffix++
            }
            playlistManager.createPlaylist(candidate, pl.tracks)
            existingNames.add(candidate)
            playlistsImported++
            tracksImported += pl.tracks.size
        }

        var favoritesImported = 0
        val favoritesToAdd = mutableListOf<MediaTrack>()
        for (track in bundle.favorites) {
            val key = track.videoId ?: track.id
            if (key.isNotBlank() && !favoritesManager.isFavorite(key)) {
                favoritesToAdd.add(track)
            }
        }
        if (favoritesToAdd.isNotEmpty()) {
            favoritesManager.addFavorites(favoritesToAdd)
            favoritesImported = favoritesToAdd.size
        }

        var watchImported = 0
        for (entry in bundle.watchHistory) {
            watchManager.insertEntry(entry)
            watchImported++
        }

        var playEventsImported = 0
        if (bundle.playEvents.isNotEmpty()) {
            val freeSlots = (MAX_PLAY_EVENTS - watchManager.getAllPlayEvents(MAX_PLAY_EVENTS).size).coerceAtLeast(0)
            val incoming = bundle.playEvents
                .filter { it.playTimeMs > 0L }
                .sortedByDescending { it.timestamp }
                .take(freeSlots)
                .asReversed()
            for (ev in incoming) {
                val inserted = watchManager.importPlayEventIfAbsent(
                    videoId = ev.videoId,
                    title = ev.title,
                    artist = ev.artist,
                    artworkUrl = ev.artworkUrl,
                    playTimeMs = ev.playTimeMs,
                    timestamp = ev.timestamp
                )
                if (inserted) playEventsImported++
            }
        }

        var recognitionsImported = 0
        val seenRecognitions = recognitionManager.getAllEntries()
            .map { recognitionKey(it.title, it.artist) }
            .toMutableSet()
        for (entry in bundle.recognitions) {
            val key = recognitionKey(entry.title, entry.artist)
            if (key in seenRecognitions) continue
            recognitionManager.add(entry)
            seenRecognitions.add(key)
            recognitionsImported++
        }

        var tagsImported = 0
        val existingTags = tagsManager.getAllTags().associate { it.videoId to it.mood }
        for (entry in bundle.trackTags) {
            if (existingTags[entry.videoId] == entry.mood) continue
            tagsManager.setMood(entry.videoId, entry.title, entry.artist, entry.mood)
            tagsImported++
        }

        var lyricsImported = 0
        for (l in bundle.lyrics) {
            if (lyricsDb.getLyrics(l.videoId) == null) {
                lyricsDb.saveLyrics(l.videoId, l.title, l.artist, l.lyricsRaw, l.source)
                lyricsImported++
            }
            if (l.offsetMs != 0 && lyricsDb.getSyncOffset(l.videoId) == 0L) {
                lyricsDb.saveSyncOffset(l.videoId, l.offsetMs.toLong())
            }
        }

        var searchHistoryImported = 0
        val existingQueries = runCatching { searchStore.history.first().toSet() }.getOrDefault(emptySet())
        for (q in bundle.searchHistory.take(SearchHistoryPolicy.MAX_ENTRIES).reversed()) {
            if (q !in existingQueries) {
                searchStore.add(q)
                searchHistoryImported++
            }
        }

        var subscriptionsImported = 0
        if (bundle.subscriptions.isNotEmpty()) {
            val existingSubs = subRepo.getAllIds()
            val newSubs = bundle.subscriptions
                .filter { it.channelId !in existingSubs }
                .map { TSukiChannelSubscription(it.channelId, it.channelName, it.channelThumbnail.orEmpty()) }
            if (newSubs.isNotEmpty()) {
                subRepo.subscribeAll(newSubs)
                subscriptionsImported = newSubs.size
            }
        }

        var settingsImported = false
        bundle.settings?.takeIf { it.isNotEmpty() }?.let { settingsObj ->
            DataStoreBackupHelper.restoreSettings(context, settingsObj, includeSensitive = true)
            settingsImported = true
        }

        return ImportSummary(
            playlistsImported = playlistsImported,
            tracksImported = tracksImported,
            favoritesImported = favoritesImported,
            watchHistoryImported = watchImported,
            recognitionsImported = recognitionsImported,
            tagsImported = tagsImported,
            settingsImported = settingsImported,
            sourceFormat = bundle.sourceFormat,
            playEventsImported = playEventsImported,
            lyricsImported = lyricsImported,
            subscriptionsImported = subscriptionsImported,
            searchHistoryImported = searchHistoryImported
        )
    }

    private fun recognitionKey(title: String, artist: String): String =
        "${title.trim()}|${artist.trim()}".lowercase()

    fun restoreDatabaseSafely(
        context: Context,
        incomingDbFile: File,
        targetDatabaseName: String,
        maxSupportedVersion: Int? = null
    ) {
        PendingDatabaseRestore.restoreDatabase(context, incomingDbFile, targetDatabaseName, maxSupportedVersion)
    }
}
