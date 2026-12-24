package com.example.tsuki.ui.screens

import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.TSukiContentLocale
import com.example.tsuki.network.TSukiFeedSection
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.ui.components.CommunityPlaylistEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

@Serializable
internal data class TSukiPersonalizedCache(
    val hl: String,
    val accountId: String = "",
    val version: Int = 6,
    val savedAt: Long = 0L,
    val discoverySavedAt: Long = 0L,
    val sections: List<TSukiFeedSection> = emptyList(),
    val playlists: List<TSukiPlaylist> = emptyList(),
    val history: List<MediaTrack> = emptyList(),
    val continuation: String? = null,
    val similarSections: List<TSukiFeedSection> = emptyList(),
    val likedTracks: List<MediaTrack> = emptyList(),
    val communityPlaylists: List<CommunityPlaylistEntry> = emptyList(),
    val featuredArtists: List<MusicArtistItem> = emptyList(),
    val featuredAlbums: List<MusicAlbumItem> = emptyList(),
    val quickPicks: List<MediaTrack> = emptyList()
)

internal object MusicFeedReloadPolicy {
    fun shouldReloadPrimary(
        sessionLoadedAccountId: String?,
        currentAccountId: String,
        lastHandledRefreshSignal: Int,
        refreshSignal: Int
    ): Boolean {
        if (sessionLoadedAccountId != currentAccountId) return true
        if (refreshSignal != lastHandledRefreshSignal) return true
        return false
    }

    fun shouldReloadSecondary(
        loadedAccountId: String?,
        currentAccountId: String,
        loadedSignal: Int,
        refreshSignal: Int
    ): Boolean {
        if (loadedAccountId != currentAccountId) return true
        if (refreshSignal != loadedSignal) return true
        return false
    }
}

internal object MusicHomeMemory {
    const val DISCOVERY_MAX_AGE_MS = 30 * 60_000L

    @Volatile var savedAt = 0L
    @Volatile var accountId = ""
    @Volatile var sessionLoadedAccountId: String? = null
    @Volatile var lastHandledRefreshSignal: Int = -1
    @Volatile var quickPicksLoadedAccountId: String? = null
    @Volatile var quickPicksLoadedSignal: Int = -1
    @Volatile var discoveryLoadedAccountId: String? = null
    @Volatile var discoveryLoadedSignal: Int = -1
    @Volatile var adaptiveLoadedAccountId: String? = null
    @Volatile var adaptiveLoadedSignal: Int = -1
    @Volatile var similarLoadedAccountId: String? = null
    @Volatile var similarLoadedSignal: Int = -1
    @Volatile var forgottenLoadedAccountId: String? = null
    @Volatile var forgottenLoadedSignal: Int = -1
    @Volatile var accountInfoFetchedKey: String? = null
    @Volatile var weeklyLoadedAccountId: String? = null
    @Volatile var weeklyLoadedSignal: Int = -1
    @Volatile var headerWeeklyReport: com.example.tsuki.data.local.WrappedPeriodReport? = null
    @Volatile var weeklySongsCount: Int = 0
    @Volatile var sessionSeed: Long = System.currentTimeMillis() / (15L * 60_000L)
    @Volatile var discoverySavedAt = 0L
    @Volatile var discoverySeedKey = ""
    @Volatile var sections: List<TSukiFeedSection> = emptyList()
    @Volatile var playlists: List<TSukiPlaylist> = emptyList()
    @Volatile var history: List<MediaTrack> = emptyList()
    @Volatile var continuation: String? = null
    @Volatile var similarSections: List<TSukiFeedSection> = emptyList()
    @Volatile var likedTracks: List<MediaTrack> = emptyList()
    @Volatile var communityPlaylists: List<CommunityPlaylistEntry> = emptyList()
    @Volatile var featuredArtists: List<MusicArtistItem> = emptyList()
    @Volatile var featuredAlbums: List<MusicAlbumItem> = emptyList()
    @Volatile var quickPicks: List<MediaTrack> = emptyList()
    @Volatile var forgottenTracks: List<MediaTrack> = emptyList()
    @Volatile var localHistorySnapshot: List<MediaTrack> = emptyList()
    @Volatile var homeCommunityPlaylists: List<TSukiPlaylist> = emptyList()
    @Volatile var homeArtists: List<MusicArtistItem> = emptyList()
    @Volatile var homeAlbums: List<MusicAlbumItem> = emptyList()

    fun isFresh(currentAccountId: String = accountId): Boolean =
        !MusicFeedReloadPolicy.shouldReloadPrimary(
            sessionLoadedAccountId = sessionLoadedAccountId,
            currentAccountId = currentAccountId,
            lastHandledRefreshSignal = lastHandledRefreshSignal,
            refreshSignal = MusicRefreshBus.refreshFlow.value
        )

    fun isDiscoveryFresh(seedKey: String): Boolean =
        System.currentTimeMillis() - discoverySavedAt < DISCOVERY_MAX_AGE_MS &&
            discoverySeedKey == seedKey &&
            communityPlaylists.size >= 6 &&
            communityPlaylists.any { it.previewTracks.size >= 3 } &&
            featuredArtists.isNotEmpty() &&
            featuredAlbums.isNotEmpty()

    fun invalidateDiscovery() {
        discoverySavedAt = 0L
        discoverySeedKey = ""
    }

    fun prepareForManualRefresh() {
        sessionLoadedAccountId = null
        lastHandledRefreshSignal = -1
        quickPicksLoadedSignal = -1
        discoveryLoadedSignal = -1
        adaptiveLoadedSignal = -1
        similarLoadedSignal = -1
        forgottenLoadedSignal = -1
        weeklyLoadedSignal = -1
        discoverySavedAt = 0L
        discoverySeedKey = ""
        sessionSeed = System.currentTimeMillis() / (15L * 60_000L)
    }

    fun store(s: List<TSukiFeedSection>, p: List<TSukiPlaylist>, h: List<MediaTrack>) {
        sections = s; playlists = p; history = h; savedAt = System.currentTimeMillis()
    }

    fun storeAdvanced(
        s: List<TSukiFeedSection>,
        p: List<TSukiPlaylist>,
        h: List<MediaTrack> = history,
        cont: String? = null,
        sim: List<TSukiFeedSection> = emptyList()
    ) {
        sections = s; playlists = p; history = h; continuation = cont; similarSections = sim; savedAt = System.currentTimeMillis()
    }

    fun invalidate() {
        savedAt = 0L
        accountId = ""
        sessionLoadedAccountId = null
        lastHandledRefreshSignal = -1
        quickPicksLoadedAccountId = null
        quickPicksLoadedSignal = -1
        discoveryLoadedAccountId = null
        discoveryLoadedSignal = -1
        adaptiveLoadedAccountId = null
        adaptiveLoadedSignal = -1
        similarLoadedAccountId = null
        similarLoadedSignal = -1
        forgottenLoadedAccountId = null
        forgottenLoadedSignal = -1
        accountInfoFetchedKey = null
        weeklyLoadedAccountId = null
        weeklyLoadedSignal = -1
        headerWeeklyReport = null
        weeklySongsCount = 0
        sessionSeed = System.currentTimeMillis() / (15L * 60_000L)
        discoverySavedAt = 0L
        discoverySeedKey = ""
        sections = emptyList()
        playlists = emptyList()
        history = emptyList()
        continuation = null
        similarSections = emptyList()
        likedTracks = emptyList()
        communityPlaylists = emptyList()
        featuredArtists = emptyList()
        featuredAlbums = emptyList()
        quickPicks = emptyList()
        forgottenTracks = emptyList()
        localHistorySnapshot = emptyList()
        homeCommunityPlaylists = emptyList()
        homeArtists = emptyList()
        homeAlbums = emptyList()
        MusicAdaptiveMemory.cacheKey = ""
        MusicAdaptiveMemory.sections = emptyList()
    }
}

object MusicRefreshBus {
    private val _refreshFlow = MutableStateFlow(0)
    val refreshFlow: StateFlow<Int> = _refreshFlow
    fun trigger() { _refreshFlow.value++ }
}

internal fun dedupeFeedSections(sections: List<TSukiFeedSection>): List<TSukiFeedSection> {
    val seenIds = mutableSetOf<String>()
    return sections.mapNotNull { section ->
        val perChannel = mutableMapOf<String, Int>()
        val tracks = section.tracks.filter { track ->
            if (!seenIds.add(track.id)) return@filter false
            val key = track.channelId ?: track.artist.ifBlank { track.id }
            val used = perChannel[key] ?: 0
            if (used >= 4) false else {
                perChannel[key] = used + 1
                true
            }
        }
        if (tracks.isNotEmpty()) section.copy(tracks = tracks) else null
    }
}

private val normalizeFeedKeyRegex = Regex("[^\\p{L}\\p{N}]+")

internal fun normalizeFeedKey(text: String): String =
    text.lowercase().replace(normalizeFeedKeyRegex, " ").trim()

internal fun diversifyCommunityPlaylists(
    homePlaylists: List<TSukiPlaylist>,
    seedBuckets: List<Pair<String, List<TSukiPlaylist>>>,
    excludedIds: Set<String>,
    targetCount: Int = 10
): List<TSukiPlaylist> {
    val result = mutableListOf<TSukiPlaylist>()
    val seenIds = mutableSetOf<String>()
    val seenTitles = mutableSetOf<String>()
    val perAuthor = mutableMapOf<String, Int>()

    fun tryAccept(pl: TSukiPlaylist, maxPerAuthor: Int): Boolean {
        if (pl.id.isBlank() || pl.id in excludedIds) return false
        if (pl.id.startsWith("OLAK") || pl.id.startsWith("MPRE")) return false
        if (pl.id in seenIds) return false
        val titleKey = normalizeFeedKey(pl.title)
        if (titleKey.isNotBlank() && titleKey in seenTitles) return false
        val authorKey = normalizeFeedKey(pl.subtitle.substringBefore("•"))
        if (authorKey.isNotBlank() && (perAuthor[authorKey] ?: 0) >= maxPerAuthor) return false

        seenIds.add(pl.id)
        if (titleKey.isNotBlank()) seenTitles.add(titleKey)
        if (authorKey.isNotBlank()) perAuthor[authorKey] = (perAuthor[authorKey] ?: 0) + 1
        result.add(pl)
        return true
    }

    for (pl in homePlaylists) {
        if (result.size >= 3) break
        tryAccept(pl, maxPerAuthor = 1)
    }

    val maxRounds = 3
    for (round in 0 until maxRounds) {
        if (result.size >= targetCount) break
        for ((_, bucket) in seedBuckets) {
            if (result.size >= targetCount) break
            val picked = bucket.firstOrNull { candidate ->
                tryAccept(candidate, maxPerAuthor = if (round == 0) 1 else 2)
            }
            if (picked == null && round >= 1) {
                bucket.firstOrNull { candidate ->
                    candidate.id.isNotBlank() &&
                        candidate.id !in excludedIds &&
                        !candidate.id.startsWith("OLAK") &&
                        !candidate.id.startsWith("MPRE") &&
                        candidate.id !in seenIds &&
                        tryAccept(candidate, maxPerAuthor = 2)
                }
            }
        }
    }

    return result
}
