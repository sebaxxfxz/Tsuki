package com.example.tsuki.data.local

import kotlinx.serialization.Serializable

enum class StatsPeriod(val days: Int?) {
    DAYS_7(7),
    DAYS_30(30),
    DAYS_90(90),
    THIS_YEAR(null),
    ALL_TIME(null)
}

data class RawPlayEvent(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val timestampMs: Long,
    val playTimeMs: Long,
    val sessionId: String?
)

@Serializable
data class RollupTopItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String? = null,
    val plays: Int,
    val timeListenedMs: Long
)

data class MonthlyRollup(
    val monthStartMs: Long,
    val totalTimeMs: Long,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val topSongs: List<RollupTopItem>,
    val topArtists: List<RollupTopItem>,
    val updatedAtMs: Long
)

enum class ListeningArchetype {
    NOCTURNAL,
    EARLY_BIRD,
    REPEATER,
    EXPLORER,
    MARATHONER,
    WEEKENDER,
    LOYAL,
    BALANCED
}

enum class PersonalityTrait {
    LATE_NIGHT_PEAK,
    MORNING_PEAK,
    HIGH_REPLAY,
    NEW_ARTISTS,
    LONG_SESSIONS,
    WEEKEND_HEAVY,
    TOP_ARTIST_LOYAL,
    STEADY_STREAK,
    VARIED_TASTE
}

data class ListeningPersonality(
    val archetype: ListeningArchetype,
    val traits: List<PersonalityTrait>,
    val dominantRatio: Float
)

data class DiscoveredArtist(
    val artist: String,
    val artworkUrl: String?,
    val firstPlayMs: Long,
    val plays: Int,
    val timeListenedMs: Long
)

data class StreakInfo(
    val currentStreakDays: Int,
    val longestStreakDays: Int
)

data class StatsSnapshot(
    val period: StatsPeriod,
    val periodStartMs: Long,
    val periodEndMs: Long,
    val totals: WatchHistoryManager.ListeningTotals,
    val previousTotals: WatchHistoryManager.ListeningTotals?,
    val dailyAverageMs: Long,
    val topSongs: List<WatchHistoryManager.TopEntry>,
    val topArtists: List<WatchHistoryManager.TopEntry>,
    val topAlbums: List<WatchHistoryManager.TopEntry>,
    val firstAlbumEventMs: Long?,
    val hourDistribution: List<Long>,
    val weekdayDistribution: List<Long>,
    val dailyActivity: List<WatchHistoryManager.DailyListen>,
    val streaks: StreakInfo,
    val discoveries: List<DiscoveredArtist>,
    val personality: ListeningPersonality?,
    val approximate: Boolean,
    val latestLegacyMs: Long?
)

enum class WrappedGranularity {
    WEEKLY,
    MONTHLY,
    YEARLY
}

enum class WrappedSlideType {
    INTRO,
    TOTAL_TIME,
    TOP_SONG,
    TOP_ARTIST,
    TOP_ALBUM,
    LISTENING_CLOCK,
    STREAK_AND_DISCOVERY,
    PERSONALITY,
    SUMMARY
}

data class WrappedPeriodReport(
    val granularity: WrappedGranularity,
    val periodStartMs: Long,
    val periodEndMs: Long,
    val isInProgress: Boolean,
    val totalTimeMs: Long,
    val previousTotalTimeMs: Long,
    val plays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val topSongs: List<WatchHistoryManager.TopEntry>,
    val topArtists: List<WatchHistoryManager.TopEntry>,
    val topAlbums: List<WatchHistoryManager.TopEntry>,
    val hourDistribution: List<Long>,
    val weekdayDistribution: List<Long>,
    val streaks: StreakInfo,
    val discoveries: List<DiscoveredArtist>,
    val personality: ListeningPersonality?,
    val approximate: Boolean,
    val slides: List<WrappedSlideType>
)
