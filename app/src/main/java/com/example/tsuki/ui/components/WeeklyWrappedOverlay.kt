package com.example.tsuki.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.tsuki.data.local.StreakInfo
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.local.WrappedSlideType
import com.example.tsuki.ui.wrapped.WrappedPlayer

@Composable
fun WeeklyWrappedOverlay(
    week: WatchHistoryManager.WeeklyWrapped,
    isCurrentWeek: Boolean,
    onDismiss: () -> Unit,
    titleText: String? = null,
    periodLabel: String? = null,
    badgeText: String? = null
) {
    val report = remember(week, isCurrentWeek, badgeText) {
        val slides = buildList {
            add(WrappedSlideType.INTRO)
            add(WrappedSlideType.TOTAL_TIME)
            if (week.topSongs.isNotEmpty()) add(WrappedSlideType.TOP_SONG)
            if (week.topArtists.isNotEmpty()) add(WrappedSlideType.TOP_ARTIST)
            add(WrappedSlideType.SUMMARY)
        }
        val endMs = week.weekStartMs + 7L * 24L * 3600L * 1000L
        WrappedPeriodReport(
            granularity = if (badgeText != null) WrappedGranularity.MONTHLY else WrappedGranularity.WEEKLY,
            periodStartMs = week.weekStartMs,
            periodEndMs = endMs,
            isInProgress = isCurrentWeek,
            totalTimeMs = week.totalTimeMs,
            previousTotalTimeMs = 0L,
            plays = week.plays,
            uniqueSongs = week.topSongs.size,
            uniqueArtists = week.topArtists.size,
            topSongs = week.topSongs,
            topArtists = week.topArtists,
            topAlbums = emptyList(),
            hourDistribution = List(24) { 0L },
            weekdayDistribution = List(7) { 0L },
            streaks = StreakInfo(0, 0),
            discoveries = emptyList(),
            personality = null,
            approximate = false,
            slides = slides
        )
    }
    WrappedPlayer(report = report, onDismiss = onDismiss)
}
