package com.example.tsuki.playback

import android.content.Context
import android.os.PowerManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.tsuki.data.local.AutomationPreferences
import com.example.tsuki.data.local.AutomationSettings
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.OfflinePlaylistSyncStore
import com.example.tsuki.data.local.QueuePersistenceManager
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.di.koinGet
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.util.isActiveNetworkMetered
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object SmartDownloadsPolicy {
    private const val VIDEO_ID_LENGTH = 11
    private const val MIN_TRACK_BYTES = 10L * 1024L * 1024L
    private const val BYTES_PER_MS = 20L

    data class Plan(val download: List<MediaTrack>, val prune: Set<String>)

    fun trackId(track: MediaTrack): String = track.videoId ?: track.id

    fun candidates(recent: List<MediaTrack>, favorites: List<MediaTrack>): List<MediaTrack> =
        (0 until maxOf(recent.size, favorites.size))
            .flatMap { listOfNotNull(recent.getOrNull(it), favorites.getOrNull(it)) }
            .filter { !it.isVideoItem && !it.isLive && trackId(it).length == VIDEO_ID_LENGTH }
            .distinctBy(::trackId)

    fun plan(
        candidates: List<MediaTrack>,
        downloaded: Set<String>,
        smartSizes: Map<String, Long>,
        protectedIds: Set<String>,
        maxTracks: Int,
        maxBytes: Long
    ): Plan {
        if (candidates.isEmpty()) return Plan(emptyList(), emptySet())
        val pinned = smartSizes.keys intersect protectedIds
        var usedBytes = pinned.sumOf { smartSizes.getValue(it) }
        val wanted = candidates
            .filter { trackId(it) !in pinned && (trackId(it) in smartSizes || trackId(it) !in downloaded) }
            .take((maxTracks - pinned.size).coerceAtLeast(0))
        val keep = wanted.map(::trackId).filter { it in smartSizes }.filter { id ->
            val size = smartSizes.getValue(id)
            (maxBytes <= 0L || usedBytes + size <= maxBytes).also { if (it) usedBytes += size }
        }.toSet()
        return Plan(
            download = wanted.filter { trackId(it) !in smartSizes },
            prune = smartSizes.keys - keep - pinned
        )
    }

    fun fits(track: MediaTrack, usedBytes: Long, maxBytes: Long): Boolean =
        maxBytes <= 0L || usedBytes + maxOf(MIN_TRACK_BYTES, track.durationMs * BYTES_PER_MS) <= maxBytes
}

class SmartDownloadsWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = koinGet<AutomationPreferences>()
        val settings = prefs.settings.first()
        if (!settings.smartEnabled) return Result.success()
        if (!canRun()) return Result.retry()

        val engine = koinGet<DownloadEngine>()
        val favorites = koinGet<FavoritesManager>().getFavoriteTracks()
        val candidates = SmartDownloadsPolicy.candidates(
            recent = koinGet<WatchHistoryManager>().getSustainedAudioTracks(settings.smartMaxTracks),
            favorites = favorites
        )
        if (candidates.isEmpty()) return Result.success()

        val owned = prefs.smartDownloads()
            .filter { (id, stamp) -> engine.downloadedAudioFile(id)?.lastModified() == stamp }
            .toMutableMap()
        prefs.setSmartDownloads(owned)
        val sizes = owned.keys.associateWith { engine.downloadedAudioFile(it)?.length() ?: 0L }
        val maxBytes = settings.smartMaxMb * 1024L * 1024L
        val plan = SmartDownloadsPolicy.plan(
            candidates = candidates,
            downloaded = candidates.map(SmartDownloadsPolicy::trackId).filter(engine::isDownloaded).toSet(),
            smartSizes = sizes,
            protectedIds = protectedIds(favorites),
            maxTracks = settings.smartMaxTracks,
            maxBytes = maxBytes
        )
        plan.prune.forEach { id ->
            engine.deleteDownloadedTrack(id, onlyVideo = false)
            owned.remove(id)
        }
        prefs.setSmartDownloads(owned)

        var usedBytes = owned.keys.sumOf { sizes[it] ?: 0L }
        for (track in plan.download) {
            if (!canRun()) return Result.retry()
            if (!SmartDownloadsPolicy.fits(track, usedBytes, maxBytes)) break
            val id = SmartDownloadsPolicy.trackId(track)
            if (engine.isDownloaded(id) || engine.downloadQueue.value.any { it.videoId == id }) continue
            val remote = track.copy(id = id, videoId = id, isLocal = false, streamUrl = null, mediaType = MediaType.STREAM_AUDIO)
            try {
                engine.downloadTrack(remote, persistPending = false)
            } finally {
                engine.downloadedAudioFile(id)?.let { file ->
                    owned[id] = file.lastModified()
                    usedBytes += file.length()
                    withContext(NonCancellable) { prefs.setSmartDownloads(owned) }
                }
            }
        }
        return Result.success()
    }

    private fun canRun(): Boolean {
        val power = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return power?.isPowerSaveMode != true && !applicationContext.isActiveNetworkMetered()
    }

    private suspend fun protectedIds(favorites: List<MediaTrack>): Set<String> {
        val synced = koinGet<OfflinePlaylistSyncStore>().syncedIds.first()
        val playlists = koinGet<LocalPlaylistManager>().getAllPlaylists()
        val queue = koinGet<QueuePersistenceManager>().load()?.tracks.orEmpty()
        val playlistTracks = playlists.flatMap { playlist ->
            if (playlist.id.toString() in synced) playlist.tracks else playlist.tracks.filter { it.isLocal }
        }
        return (queue + playlistTracks + favorites.filter { it.isLocal }).map(SmartDownloadsPolicy::trackId).toSet()
    }
}

object SmartDownloadsScheduler {
    private const val UNIQUE_NAME = "tsuki_smart_downloads"

    fun apply(
        context: Context,
        settings: AutomationSettings,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!settings.smartEnabled) {
            workManager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<SmartDownloadsWorker>(1, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresBatteryNotLow(true)
                    .setRequiresCharging(settings.smartRequiresCharging)
                    .build()
            )
            .build()
        workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, policy, request)
    }
}
