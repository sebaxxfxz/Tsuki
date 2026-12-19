package com.example.tsuki.data.local

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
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
    private val dbHelper: WatchHistoryDbHelper
        get() = WatchHistoryManager.getInstance(context).dbHelper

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

    private fun queryLocalCandidates(): List<MediaTrack> {
        val results = mutableListOf<MediaTrack>()
        try {
            val db = dbHelper.readableDatabase
            results.addAll(queryTopListeningTime(db, 25))
            results.addAll(queryTopPlays(db, 30))
            if (results.size < 6) {
                results.addAll(queryRecentHistory(db, 15))
            }
        } catch (_: Exception) {}
        return results.filter { !it.isVideoItem }.distinctBy { it.videoId ?: it.id }
    }

    private fun queryRecentHistory(db: SQLiteDatabase, limit: Int): List<MediaTrack> {
        val list = mutableListOf<MediaTrack>()
        try {
            db.query(
                WatchHistoryDbHelper.TABLE_HISTORY,
                arrayOf("video_id", "title", "artist", "artwork_url", "is_video"),
                "is_video = 0",
                null,
                null,
                null,
                "last_played DESC",
                limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(cursorToMediaTrack(cursor))
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun queryTopListeningTime(db: SQLiteDatabase, limit: Int): List<MediaTrack> {
        val list = mutableListOf<MediaTrack>()
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000L
        try {
            val query = """
                SELECT pe.video_id, pe.title, pe.artist, pe.artwork_url, SUM(pe.play_time_ms) as total_time
                FROM ${WatchHistoryDbHelper.TABLE_PLAY_EVENTS} pe
                LEFT JOIN ${WatchHistoryDbHelper.TABLE_HISTORY} h ON pe.video_id = h.video_id
                WHERE pe.timestamp >= ? AND (h.is_video IS NULL OR h.is_video = 0)
                GROUP BY pe.video_id
                ORDER BY total_time DESC
                LIMIT ?
            """.trimIndent()
            db.rawQuery(query, arrayOf(sevenDaysAgo.toString(), limit.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    val videoId = cursor.getString(0)
                    val title = cursor.getString(1)
                    val artist = cursor.getString(2)
                    val artworkUrl = cursor.getString(3)
                    list.add(
                        MediaTrack(
                            id = videoId,
                            title = title,
                            artist = artist,
                            artworkUrl = artworkUrl,
                            isLocal = false,
                            mediaType = MediaType.STREAM_AUDIO,
                            videoId = videoId,
                            isVideoItem = false
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        if (list.size < limit) {
            try {
                val remaining = limit - list.size
                db.query(
                    WatchHistoryDbHelper.TABLE_HISTORY,
                    arrayOf("video_id", "title", "artist", "artwork_url", "is_video"),
                    "is_video = 0 AND watch_duration > 0",
                    null,
                    null,
                    null,
                    "watch_duration DESC",
                    remaining.toString()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(cursorToMediaTrack(cursor))
                    }
                }
            } catch (_: Exception) {}
        }
        return list.distinctBy { it.videoId ?: it.id }
    }

    private fun queryTopPlays(db: SQLiteDatabase, limit: Int): List<MediaTrack> {
        val list = mutableListOf<MediaTrack>()
        try {
            db.query(
                WatchHistoryDbHelper.TABLE_HISTORY,
                arrayOf("video_id", "title", "artist", "artwork_url", "is_video"),
                "is_video = 0 AND (play_count >= 2 OR watch_duration >= 120000)",
                null,
                null,
                null,
                "play_count DESC, watch_duration DESC",
                limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(cursorToMediaTrack(cursor))
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun cursorToMediaTrack(cursor: Cursor): MediaTrack {
        val videoId = cursor.getString(cursor.getColumnIndexOrThrow("video_id"))
        val title = cursor.getString(cursor.getColumnIndexOrThrow("title"))
        val artist = cursor.getString(cursor.getColumnIndexOrThrow("artist"))
        val artworkUrl = cursor.getString(cursor.getColumnIndexOrThrow("artwork_url"))
        return MediaTrack(
            id = videoId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            isLocal = false,
            mediaType = MediaType.STREAM_AUDIO,
            videoId = videoId,
            isVideoItem = false
        )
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
