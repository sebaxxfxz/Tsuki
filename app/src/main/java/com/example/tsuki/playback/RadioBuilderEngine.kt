package com.example.tsuki.playback

import android.content.Context
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.AiContentFilter
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.RecommendationEngine
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.TSukiInnerTubeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

enum class RadioDiscovery(val familiarPercent: Int) {
    FAMILIAR(75),
    BALANCED(50),
    DISCOVERY(15)
}

enum class RadioMood(val query: String) {
    CHILL("chill"),
    ENERGY("energetic"),
    FOCUS("focus"),
    PARTY("party"),
    SAD("sad")
}

data class RadioSeed(
    val key: String,
    val label: String,
    val artist: String,
    val artworkUrl: String?,
    val track: MediaTrack? = null,
    val artistBrowseId: String? = null,
    val isArtist: Boolean = false
)

object RadioMixer {
    fun mix(
        familiar: List<List<MediaTrack>>,
        discovery: List<List<MediaTrack>>,
        familiarPercent: Int,
        limit: Int
    ): List<MediaTrack> {
        val known = ArrayDeque(interleave(familiar))
        val fresh = ArrayDeque(interleave(discovery))
        val seen = HashSet<String>()
        val result = ArrayList<MediaTrack>(limit)
        var familiarCount = 0
        while (result.size < limit && (known.isNotEmpty() || fresh.isNotEmpty())) {
            val familiarTarget = (familiarPercent * (result.size + 1) + 99) / 100
            val useKnown = known.isNotEmpty() && (fresh.isEmpty() || familiarCount < familiarTarget)
            val track = if (useKnown) known.removeFirst() else fresh.removeFirst()
            if (seen.add(track.videoId ?: track.id)) {
                result += track
                if (useKnown) familiarCount++
            }
        }
        return result
    }

    private fun interleave(lists: List<List<MediaTrack>>): List<MediaTrack> =
        (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
}

class RadioBuilderEngine(
    context: Context,
    private val client: TSukiInnerTubeClient,
    private val authManager: YouTubeAuthManager,
    private val historyManager: WatchHistoryManager,
    private val favoritesManager: FavoritesManager
) {
    companion object {
        const val MAX_SEEDS = 5
        private const val QUEUE_SIZE = 50
        private const val KNOWN_TRACKS = 200
    }

    private class SeedPool(val anchors: List<MediaTrack>, val candidates: List<MediaTrack>, val moodIds: Set<String>)

    private val recommendations by lazy { RecommendationEngine(context.applicationContext) }

    suspend fun build(seeds: List<RadioSeed>, discovery: RadioDiscovery, mood: RadioMood?): List<MediaTrack> =
        withContext(Dispatchers.IO) {
            val visitorData = authManager.visitorData.first()
            val cookie = authManager.cookie.first()
            val library = (historyManager.getSustainedAudioTracks(KNOWN_TRACKS) + favoritesManager.getFavoriteTracks())
                .filter { !it.isVideoItem }
            val knownArtists = (library.map { it.artist } + seeds.map { it.artist }).flatMap(AiContentFilter::credits).toSet()
            fun isKnown(track: MediaTrack) = AiContentFilter.credits(track.artist).any { it in knownArtists }

            val pools = coroutineScope {
                seeds.take(MAX_SEEDS).map { seed ->
                    async { loadPool(seed, mood, visitorData, cookie, ::isKnown) }
                }.awaitAll()
            }
            if (pools.all { it.candidates.isEmpty() }) return@withContext emptyList()

            val split = pools.map { pool ->
                val ranked = recommendations.getPersonalizedRecommendations(pool.candidates)
                    .sortedByDescending { (it.videoId ?: it.id) in pool.moodIds }
                val (known, fresh) = ranked.partition(::isKnown)
                (pool.anchors + known) to fresh
            }
            RadioMixer.mix(split.map { it.first }, split.map { it.second }, discovery.familiarPercent, QUEUE_SIZE)
        }

    private suspend fun loadPool(
        seed: RadioSeed,
        mood: RadioMood?,
        visitorData: String?,
        cookie: String?,
        isKnown: (MediaTrack) -> Boolean
    ): SeedPool {
        val anchors = seed.track?.let(::listOf)
            ?: attempt { seed.artistBrowseId?.let { client.fetchArtistContent(it, visitorData, cookie)?.topSongs } }
                .orEmpty().take(3)
        val anchorId = anchors.firstOrNull()?.let { it.videoId ?: it.id }
        val radio = if (anchorId == null) emptyList() else {
            attempt { client.fetchRadioBatch(anchorId, visitorData = visitorData).tracks }.orEmpty()
        }
        val hops = radio.filterNot(isKnown).take(2)
        val similar = if (hops.isEmpty()) emptyList() else {
            attempt { client.fetchSimilarBlocks(hops, visitorData, maxBlocks = 2, perBlock = 12) }.orEmpty().flatMap { it.second }
        }
        val moodTracks = if (mood == null) emptyList() else {
            attempt { client.searchMusic("${mood.query} ${seed.artist}", MusicSearchFilter.SONGS, visitorData, cookie) }.orEmpty()
        }
        val candidates = (moodTracks + radio + similar)
            .filter { !it.isVideoItem && !it.isLive }
            .distinctBy { it.videoId ?: it.id }
        return SeedPool(anchors, candidates, moodTracks.map { it.videoId ?: it.id }.toSet())
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
