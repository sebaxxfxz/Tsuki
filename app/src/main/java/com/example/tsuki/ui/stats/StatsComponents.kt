package com.example.tsuki.ui.stats

import com.example.tsuki.ui.theme.tabularNums
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.DiscoveredArtist
import com.example.tsuki.data.local.ListeningArchetype
import com.example.tsuki.data.local.ListeningPersonality
import com.example.tsuki.data.local.PersonalityTrait
import com.example.tsuki.data.local.StatsAggregator
import com.example.tsuki.data.local.StatsPeriod
import com.example.tsuki.data.local.StatsSnapshot
import com.example.tsuki.data.local.StreakInfo
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.ui.components.m3FadeThrough
import com.example.tsuki.ui.player.formatStatsTime
import com.example.tsuki.ui.theme.LocalPureBlack
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun statsPeriodLabel(period: StatsPeriod): String = when (period) {
    StatsPeriod.DAYS_7 -> stringResource(R.string.stats_days)
    StatsPeriod.DAYS_30 -> stringResource(R.string.stats_days30)
    StatsPeriod.DAYS_90 -> stringResource(R.string.stats_days90)
    StatsPeriod.THIS_YEAR -> stringResource(R.string.stats_this_year)
    StatsPeriod.ALL_TIME -> stringResource(R.string.common_all)
}

fun archetypeTitleRes(archetype: ListeningArchetype): Int = when (archetype) {
    ListeningArchetype.NOCTURNAL -> R.string.stats_arch_nocturnal_title
    ListeningArchetype.EARLY_BIRD -> R.string.stats_arch_early_bird_title
    ListeningArchetype.REPEATER -> R.string.stats_arch_repeater_title
    ListeningArchetype.EXPLORER -> R.string.stats_arch_explorer_title
    ListeningArchetype.MARATHONER -> R.string.stats_arch_marathoner_title
    ListeningArchetype.WEEKENDER -> R.string.stats_arch_weekender_title
    ListeningArchetype.LOYAL -> R.string.stats_arch_loyal_title
    ListeningArchetype.BALANCED -> R.string.stats_arch_balanced_title
}

fun archetypeDescRes(archetype: ListeningArchetype): Int = when (archetype) {
    ListeningArchetype.NOCTURNAL -> R.string.stats_arch_nocturnal_desc
    ListeningArchetype.EARLY_BIRD -> R.string.stats_arch_early_bird_desc
    ListeningArchetype.REPEATER -> R.string.stats_arch_repeater_desc
    ListeningArchetype.EXPLORER -> R.string.stats_arch_explorer_desc
    ListeningArchetype.MARATHONER -> R.string.stats_arch_marathoner_desc
    ListeningArchetype.WEEKENDER -> R.string.stats_arch_weekender_desc
    ListeningArchetype.LOYAL -> R.string.stats_arch_loyal_desc
    ListeningArchetype.BALANCED -> R.string.stats_arch_balanced_desc
}

fun traitLabelRes(trait: PersonalityTrait): Int = when (trait) {
    PersonalityTrait.LATE_NIGHT_PEAK -> R.string.stats_trait_late_night
    PersonalityTrait.MORNING_PEAK -> R.string.stats_trait_morning
    PersonalityTrait.HIGH_REPLAY -> R.string.stats_trait_high_replay
    PersonalityTrait.NEW_ARTISTS -> R.string.stats_trait_new_artists
    PersonalityTrait.LONG_SESSIONS -> R.string.stats_trait_long_sessions
    PersonalityTrait.WEEKEND_HEAVY -> R.string.stats_trait_weekend_heavy
    PersonalityTrait.TOP_ARTIST_LOYAL -> R.string.stats_trait_top_artist_loyal
    PersonalityTrait.STEADY_STREAK -> R.string.stats_trait_steady_streak
    PersonalityTrait.VARIED_TASTE -> R.string.stats_trait_varied_taste
}

@Composable
fun StatsPeriodSelector(
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxWidth()
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(StatsPeriod.entries, key = { it.name }) { period ->
                FilterChip(
                    selected = selected == period,
                    onClick = { onSelect(period) },
                    label = { Text(statsPeriodLabel(period)) }
                )
            }
        }
    }
}

@Composable
private fun statsCardColor() = MaterialTheme.colorScheme.surfaceContainer

@Composable
private fun statsCardBorder(): BorderStroke? = if (LocalPureBlack.current) {
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
} else {
    null
}

@Composable
fun StatsSkeleton(modifier: Modifier = Modifier) {
    val blockColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(blockColor)
        )
        repeat(2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(blockColor)
            )
        }
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(blockColor)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(blockColor)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(blockColor)
                    )
                }
            }
        }
    }
}

@Composable
fun StatsErrorCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_load_error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.common_retry))
            }
        }
    }
}

@Composable
fun StatsEmptyCard(
    isGlobalEmpty: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = statsCardColor(),
        border = statsCardBorder(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(
                    if (isGlobalEmpty) R.string.stats_empty else R.string.stats_empty_period
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun StatsHeroCard(
    snapshot: StatsSnapshot,
    modifier: Modifier = Modifier
) {
    val prevMs = snapshot.previousTotals?.totalTimeListenedMs ?: 0L
    val currentMs = snapshot.totals.totalTimeListenedMs
    val deltaPercent = if (prevMs > 0L) {
        (((currentMs - prevMs).toDouble() / prevMs.toDouble()) * 100.0).roundToInt()
    } else null

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stats_total_time),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                )
                if (deltaPercent != null) {
                    val deltaText = when {
                        deltaPercent > 0 -> stringResource(R.string.stats_delta_up, deltaPercent)
                        deltaPercent < 0 -> stringResource(R.string.stats_delta_down, -deltaPercent)
                        else -> stringResource(R.string.stats_delta_same)
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = deltaText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = formatStatsTime(currentMs),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black).tabularNums(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (snapshot.dailyAverageMs > 0L) {
                Text(
                    text = stringResource(R.string.stats_daily_avg, formatStatsTime(snapshot.dailyAverageMs)),
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroStatCounter(
                    value = snapshot.totals.totalPlays.toString(),
                    label = stringResource(R.string.stats_plays),
                    modifier = Modifier.weight(1f)
                )
                HeroStatCounter(
                    value = snapshot.totals.uniqueSongs.toString(),
                    label = stringResource(R.string.stats_songs),
                    modifier = Modifier.weight(1f)
                )
                HeroStatCounter(
                    value = snapshot.totals.uniqueArtists.toString(),
                    label = stringResource(R.string.stats_artists),
                    modifier = Modifier.weight(1f)
                )
            }

            if (snapshot.approximate && snapshot.latestLegacyMs != null) {
                val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }
                Text(
                    text = stringResource(R.string.stats_approximate_note, dateFmt.format(Date(snapshot.latestLegacyMs))),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun HeroStatCounter(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold).tabularNums(),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatsWrappedCard(
    weeklyReport: WrappedPeriodReport?,
    monthlyReport: WrappedPeriodReport?,
    onOpenWeekly: () -> Unit,
    onOpenMonthly: () -> Unit,
    modifier: Modifier = Modifier,
    weeklyIsNew: Boolean = false,
    monthlyIsNew: Boolean = false
) {
    if (weeklyReport == null && monthlyReport == null) return
    val monthFmtPattern = stringResource(R.string.stats_month_fmt)
    val monthFormatter = remember(monthFmtPattern) { SimpleDateFormat(monthFmtPattern, Locale.getDefault()) }
    val dayFormatter = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (monthlyReport != null) {
            val monthLabel = monthFormatter.format(Date(monthlyReport.periodStartMs))
                .replaceFirstChar { it.uppercase() }
            val sub = if (monthlyReport.isInProgress) {
                "$monthLabel · ${stringResource(R.string.stats_in_progress)}"
            } else {
                stringResource(R.string.stats_month_sub, monthLabel)
            }
            WrappedPromoRow(
                title = stringResource(R.string.stats_month_wrap),
                subtitle = sub,
                icon = Icons.Rounded.AutoAwesome,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                badgeContainerColor = MaterialTheme.colorScheme.secondary,
                badgeContentColor = MaterialTheme.colorScheme.onSecondary,
                border = null,
                isNew = monthlyIsNew,
                onClick = onOpenMonthly
            )
        }
        if (weeklyReport != null) {
            val endInclusive = (weeklyReport.periodEndMs - 1L).coerceAtLeast(weeklyReport.periodStartMs)
            val range = stringResource(
                R.string.wrap_week_range,
                dayFormatter.format(Date(weeklyReport.periodStartMs)),
                dayFormatter.format(Date(endInclusive))
            )
            val sub = if (weeklyReport.isInProgress) {
                "$range · ${stringResource(R.string.stats_in_progress)}"
            } else range
            WrappedPromoRow(
                title = stringResource(R.string.stats_week_wrap),
                subtitle = sub,
                icon = Icons.Rounded.DateRange,
                containerColor = statsCardColor(),
                contentColor = MaterialTheme.colorScheme.onSurface,
                badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                border = statsCardBorder(),
                isNew = weeklyIsNew,
                onClick = onOpenWeekly
            )
        }
    }
}

@Composable
private fun WrappedPromoRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    badgeContainerColor: Color,
    badgeContentColor: Color,
    border: BorderStroke?,
    isNew: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(badgeContainerColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeContentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isNew) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = stringResource(R.string.wrap_new_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
fun StatsActivitySection(
    dailyActivity: List<WatchHistoryManager.DailyListen>,
    streaks: StreakInfo,
    modifier: Modifier = Modifier
) {
    val activeDaysCount = remember(dailyActivity) { dailyActivity.count { it.plays > 0 } }
    val byDay = remember(dailyActivity) {
        dailyActivity.associateBy { StatsAggregator.startOfDay(it.dayStartMs) }
    }
    val maxDayMs = remember(dailyActivity) {
        dailyActivity.maxOfOrNull { it.timeListenedMs }?.coerceAtLeast(1L) ?: 1L
    }
    var selectedDayMs by remember { mutableStateOf<Long?>(null) }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }

    val weekColumns = remember {
        val today = StatsAggregator.startOfDay(System.currentTimeMillis())
        val cal = Calendar.getInstance()
        cal.timeInMillis = today
        val totalDays = 52 * 7
        cal.add(Calendar.DAY_OF_YEAR, -(totalDays - 1))
        val days = ArrayList<Long>(totalDays)
        repeat(totalDays) {
            days.add(StatsAggregator.startOfDay(cal.timeInMillis))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        days.chunked(7)
    }

    val heatmapA11y = stringResource(R.string.stats_heatmap_a11y, activeDaysCount)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = statsCardColor(),
        border = statsCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = heatmapA11y }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_year),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreakBadge(
                    text = stringResource(R.string.stats_streak_current, streaks.currentStreakDays),
                    highlighted = streaks.currentStreakDays > 0,
                    modifier = Modifier.weight(1f)
                )
                StreakBadge(
                    text = stringResource(R.string.stats_streak_longest, streaks.longestStreakDays),
                    highlighted = false,
                    modifier = Modifier.weight(1f)
                )
            }

            val scrollState = rememberScrollState(Int.MAX_VALUE)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                weekColumns.forEach { week ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        week.forEach { dayMs ->
                            val listen = byDay[dayMs]
                            val ratio = ((listen?.timeListenedMs ?: 0L).toFloat() / maxDayMs.toFloat()).coerceIn(0f, 1f)
                            val cellColor = when {
                                listen == null || listen.timeListenedMs <= 0L -> MaterialTheme.colorScheme.surfaceContainerHighest
                                ratio < 0.25f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                ratio < 0.55f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                ratio < 0.80f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(cellColor)
                                    .clearAndSetSemantics {}
                                    .clickable { selectedDayMs = dayMs }
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val detailText = selectedDayMs?.let { day ->
                    val item = byDay[day]
                    val dateLabel = dateFmt.format(Date(day))
                    if (item == null || item.timeListenedMs <= 0L) {
                        "$dateLabel · ${stringResource(R.string.stats_no_day)}"
                    } else {
                        "$dateLabel · ${formatStatsTime(item.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, item.plays)}"
                    }
                } ?: stringResource(R.string.stats_tap_day)

                Text(
                    text = detailText,
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.stats_less),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.primary
                        ).forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(color)
                            )
                        }
                        Text(
                            text = stringResource(R.string.stats_more),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakBadge(
    text: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (highlighted) null else statsCardBorder(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (highlighted) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatsPatternsSection(
    hourDistribution: List<Long>,
    weekdayDistribution: List<Long>,
    modifier: Modifier = Modifier
) {
    val peakHour = remember(hourDistribution) {
        hourDistribution.indices.maxByOrNull { hourDistribution[it] } ?: 0
    }
    val peakWeekdayRaw = remember(weekdayDistribution) {
        weekdayDistribution.indices.maxByOrNull { weekdayDistribution[it] } ?: 0
    }
    val weekdayName = when (peakWeekdayRaw) {
        0 -> stringResource(R.string.stats_weekday_0)
        1 -> stringResource(R.string.stats_weekday_1)
        2 -> stringResource(R.string.stats_weekday_2)
        3 -> stringResource(R.string.stats_weekday_3)
        4 -> stringResource(R.string.stats_weekday_4)
        5 -> stringResource(R.string.stats_weekday_5)
        else -> stringResource(R.string.stats_weekday_6)
    }
    val peakHourText = String.format(Locale.US, "%02d:00", peakHour)
    val summaryText = stringResource(R.string.stats_patterns_summary, peakHourText, weekdayName)

    val mondayFirstWeekdays = remember(weekdayDistribution) {
        if (weekdayDistribution.size == 7) {
            listOf(
                weekdayDistribution[1],
                weekdayDistribution[2],
                weekdayDistribution[3],
                weekdayDistribution[4],
                weekdayDistribution[5],
                weekdayDistribution[6],
                weekdayDistribution[0]
            )
        } else List(7) { 0L }
    }

    val weekdayLabels = listOf(
        stringResource(R.string.stats_dow_0),
        stringResource(R.string.stats_dow_1),
        stringResource(R.string.stats_dow_2),
        stringResource(R.string.stats_dow_3),
        stringResource(R.string.stats_dow_4),
        stringResource(R.string.stats_dow_5),
        stringResource(R.string.stats_dow_6)
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = statsCardColor(),
        border = statsCardBorder(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.stats_patterns_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (hourDistribution.any { it > 0L }) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            CompactBarChart(
                title = stringResource(R.string.stats_hours),
                buckets = hourDistribution,
                labels = (0 until 24 step 3).map { String.format(Locale.US, "%02d", it) }
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
            )

            CompactBarChart(
                title = stringResource(R.string.stats_weekdays),
                buckets = mondayFirstWeekdays,
                labels = weekdayLabels
            )
        }
    }
}

@Composable
private fun CompactBarChart(
    title: String,
    buckets: List<Long>,
    labels: List<String>
) {
    val maxVal = remember(buckets) { buckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
    val chartA11y = stringResource(R.string.stats_chart_a11y, title)
    val barSpacing = if (buckets.size > 12) 2.dp else 8.dp
    val barRadius = if (buckets.size > 12) 3.dp else 6.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartA11y },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            horizontalArrangement = Arrangement.spacedBy(barSpacing),
            verticalAlignment = Alignment.Bottom
        ) {
            buckets.forEach { value ->
                val fraction = (value.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                val barColor = if (value == maxVal && value > 0L) {
                    MaterialTheme.colorScheme.primary
                } else if (value > 0L) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((84f * fraction).dp)
                        .clip(RoundedCornerShape(topStart = barRadius, topEnd = barRadius))
                        .background(barColor)
                )
            }
        }
        if (labels.size == buckets.size) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(barSpacing)
            ) {
                labels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun StatsRankingsSection(
    topSongs: List<WatchHistoryManager.TopEntry>,
    topArtists: List<WatchHistoryManager.TopEntry>,
    topAlbums: List<WatchHistoryManager.TopEntry>,
    firstAlbumEventMs: Long?,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.stats_top_songs),
        stringResource(R.string.stats_top_artists),
        stringResource(R.string.stats_top_albums)
    )
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = statsCardColor(),
        border = statsCardBorder(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { index, label ->
                    FilterChip(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stats_ranking_criterion),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selectedTab == 2 && firstAlbumEventMs != null) {
                    Text(
                        text = stringResource(R.string.stats_albums_since, dateFmt.format(Date(firstAlbumEventMs))),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { m3FadeThrough() },
                label = "StatsRankingsTab"
            ) { tab ->
                val list = when (tab) {
                    0 -> topSongs
                    1 -> topArtists
                    else -> topAlbums
                }
                if (list.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (tab == 2) R.string.stats_albums_empty else R.string.stats_card_empty
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        list.forEachIndexed { idx, entry ->
                            RankingEntryRow(
                                rank = idx + 1,
                                entry = entry,
                                circularArtwork = tab == 1,
                                showSubtitleAsSongCount = tab == 1
                            )
                            if (idx < list.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingEntryRow(
    rank: Int,
    entry: WatchHistoryManager.TopEntry,
    circularArtwork: Boolean,
    showSubtitleAsSongCount: Boolean
) {
    val songCount = entry.subtitle.toIntOrNull()
    val subtitleText = if (showSubtitleAsSongCount && songCount != null) {
        "${songCount} ${stringResource(R.string.stats_songs)}"
    } else {
        entry.subtitle
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black).tabularNums(),
            color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(24.dp),
            textAlign = TextAlign.Center
        )

        val artShape = if (circularArtwork) CircleShape else RoundedCornerShape(10.dp)
        if (!entry.artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = com.example.tsuki.ui.components.rememberListImageModel(entry.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(artShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(artShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitleText.isNotBlank()) {
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = formatStatsTime(entry.timeListenedMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabularNums(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = stringResource(R.string.wrap_plays_short, entry.plays),
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun StatsDiscoveriesCard(
    discoveries: List<DiscoveredArtist>,
    modifier: Modifier = Modifier
) {
    if (discoveries.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = statsCardColor(),
        border = statsCardBorder(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.stats_discoveries_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.stats_discoveries_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(discoveries.take(8), key = { it.artist }) { artist ->
                    Column(
                        modifier = Modifier.width(88.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!artist.artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = com.example.tsuki.ui.components.rememberAvatarImageModel(artist.artworkUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = artist.artist,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = formatStatsTime(artist.timeListenedMs),
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsPersonalityCard(
    personality: ListeningPersonality,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_personality_title).uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f)
            )
            Text(
                text = stringResource(archetypeTitleRes(personality.archetype)),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = stringResource(archetypeDescRes(personality.archetype)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                personality.traits.forEach { trait ->
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(traitLabelRes(trait))) }
                    )
                }
            }
        }
    }
}
