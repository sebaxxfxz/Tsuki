package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toAudioMediaTrack
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toMediaTrack
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Random

class TsukiQuickPicksProvider(
    private val context: Context,
    private val innerTubeClient: TSukiInnerTubeClient? = null
) {
    private val watchHistoryDao: WatchHistoryDao
        get() = com.example.tsuki.di.koinGet<WatchHistoryManager>().dao

    suspend fun getQuickPicks(
        likedTrackIds: Set<String> = emptySet(),
        visitorData: String? = null,
        targetCount: Int = 20,
        maxPerArtist: Int = 2,
        seed: Long = currentDailySeed(),
        extraCandidates: List<MediaTrack> = emptyList()
    ): List<MediaTrack> = withContext(Dispatchers.IO) {
        val localCandidates = queryLocalCandidates()
        val ytCandidates = extraCandidates.filter { !it.isVideoItem }.distinctBy { it.videoId ?: it.id }
        val candidates = (localCandidates + ytCandidates).distinctBy { it.videoId ?: it.id }
        if (candidates.isEmpty()) return@withContext emptyList()

        val rng = Random(seed)
        val topSeeds = selectQuickPickSeeds(
            sustainedLocal = localCandidates,
            youtubeCandidates = ytCandidates,
            rng = rng,
            maxSeeds = 3
        )
        val relatedCandidates = mutableListOf<MediaTrack>()
        if (innerTubeClient != null &&
            !com.example.tsuki.network.AudioQualityPolicy.isActive() &&
            topSeeds.isNotEmpty()
        ) {
            try {
                coroutineScope {
                    val deferreds: List<Deferred<List<MediaTrack>>> = topSeeds.map { seedTrack ->
                        async {
                            val seedVideoId = seedTrack.videoId ?: seedTrack.id
                            if (seedVideoId.isNotBlank()) {
                                fetchRelatedSafely(seedVideoId, visitorData).filter { !it.isVideoItem }.take(6)
                            } else {
                                emptyList()
                            }
                        }
                    }
                    relatedCandidates.addAll(deferreds.awaitAll().flatten())
                }
            } catch (_: Exception) {}
        }

        val combined = (candidates + relatedCandidates).distinctBy { it.videoId ?: it.id }
        curateQuickPicks(
            candidates = combined,
            likedIds = likedTrackIds,
            targetCount = targetCount,
            maxPerArtist = maxPerArtist,
            seed = seed
        )
    }

    private suspend fun fetchRelatedSafely(videoId: String, visitorData: String?): List<MediaTrack> {
        return try {
            withTimeoutOrNull(2500L) {
                innerTubeClient?.fetchRelatedTracks(videoId, visitorData)
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun queryLocalCandidates(): List<MediaTrack> {
        val results = mutableListOf<MediaTrack>()
        try {
            results.addAll(queryTopListeningTime(25))
            results.addAll(queryTopPlays(30))
            if (results.size < 6) {
                results.addAll(queryRecentHistory(15))
            }
        } catch (_: Exception) {}
        return results.filter { !it.isVideoItem }.distinctBy { it.videoId ?: it.id }
    }

    private suspend fun queryRecentHistory(limit: Int): List<MediaTrack> {
        return try {
            watchHistoryDao.getRecentAudioHistory(limit).map { it.toMediaTrack() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun queryTopListeningTime(limit: Int): List<MediaTrack> {
        val list = mutableListOf<MediaTrack>()
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000L
        try {
            list.addAll(watchHistoryDao.getTopListeningTimeAudio(sevenDaysAgo, limit).map { it.toAudioMediaTrack() })
        } catch (_: Exception) {}

        if (list.size < limit) {
            try {
                val remaining = limit - list.size
                list.addAll(watchHistoryDao.getTopWatchDurationAudio(remaining).map { it.toMediaTrack() })
            } catch (_: Exception) {}
        }
        return list.distinctBy { it.videoId ?: it.id }
    }

    private suspend fun queryTopPlays(limit: Int): List<MediaTrack> {
        return try {
            watchHistoryDao.getTopPlayedAudio(limit).map { it.toMediaTrack() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val ANCHOR_MS = 1_700_000_000_000L
        private const val DAY_MS = 86_400_000L

        fun currentDailySeed(nowEpochMs: Long = System.currentTimeMillis()): Long =
            Math.floorDiv(nowEpochMs - ANCHOR_MS, DAY_MS)

        fun selectQuickPickSeeds(
            sustainedLocal: List<MediaTrack>,
            youtubeCandidates: List<MediaTrack>,
            rng: Random,
            maxSeeds: Int = 3
        ): List<MediaTrack> {
            val localPool = sustainedLocal.filter { !it.isVideoItem }.distinctBy { it.videoId ?: it.id }
            val ytPool = youtubeCandidates.filter { !it.isVideoItem }.distinctBy { it.videoId ?: it.id }
            val pickedLocal = localPool.take(15).shuffled(rng).take(2)
            val pickedIds = pickedLocal.mapTo(mutableSetOf()) { it.videoId ?: it.id }
            val pickedYt = ytPool.take(20).filterNot { (it.videoId ?: it.id) in pickedIds }.shuffled(rng).take(1)
            pickedYt.forEach { pickedIds.add(it.videoId ?: it.id) }
            val combined = (pickedLocal + pickedYt).toMutableList()
            if (combined.size < maxSeeds) {
                val remainder = (localPool + ytPool).filterNot { (it.videoId ?: it.id) in pickedIds }.shuffled(rng)
                for (track in remainder) {
                    if (combined.size >= maxSeeds) break
                    if (pickedIds.add(track.videoId ?: track.id)) {
                        combined.add(track)
                    }
                }
            }
            return combined.take(maxSeeds)
        }

        fun curateQuickPicks(
            candidates: List<MediaTrack>,
            likedIds: Set<String> = emptySet(),
            targetCount: Int = 20,
            maxPerArtist: Int = 2,
            seed: Long = currentDailySeed()
        ): List<MediaTrack> {
            val valid = candidates.filter { !it.isVideoItem }.distinctBy { it.videoId ?: it.id }
            if (valid.isEmpty()) return emptyList()

            val rng = Random(seed)
            val rotated = valid.shuffled(rng)

            val (unliked, liked) = rotated.partition { (it.videoId ?: it.id) !in likedIds }
            val pool = if (unliked.size >= targetCount) {
                unliked
            } else {
                unliked + liked
            }

            val artistCounts = mutableMapOf<String, Int>()
            val selected = mutableListOf<MediaTrack>()
            val overflow = mutableListOf<MediaTrack>()

            for (track in pool) {
                val key = track.artist.trim().lowercase().ifEmpty { track.videoId ?: track.id }
                val count = artistCounts.getOrDefault(key, 0)
                if (count < maxPerArtist) {
                    selected.add(track)
                    artistCounts[key] = count + 1
                } else {
                    overflow.add(track)
                }
            }

            if (selected.size < targetCount && overflow.isNotEmpty()) {
                val needed = targetCount - selected.size
                selected.addAll(overflow.take(needed))
            }

            return selected.take(targetCount)
        }
    }
}
