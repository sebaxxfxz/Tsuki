package com.example.tsuki.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.components.rememberListImageModel
import com.example.tsuki.ui.player.formatStatsTime
import com.example.tsuki.ui.theme.tabularNums
import java.text.DateFormat
import java.text.SimpleDateFormat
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
private fun statsPeriodShortLabel(period: StatsPeriod): String = when (period) {
    StatsPeriod.DAYS_7 -> stringResource(R.string.stats_short_7)
    StatsPeriod.DAYS_30 -> stringResource(R.string.stats_short_30)
    StatsPeriod.DAYS_90 -> stringResource(R.string.stats_short_90)
    StatsPeriod.THIS_YEAR -> stringResource(R.string.stats_short_year)
    StatsPeriod.ALL_TIME -> stringResource(R.string.common_all)
}

@Composable
private fun <T> ConnectedSelector(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    description: @Composable (T) -> String = label
) {
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, option ->
            val a11y = description(option)
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics {
                        role = Role.RadioButton
                        contentDescription = a11y
                    }
            ) {
                Text(text = label(option), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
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
        ConnectedSelector(
            options = StatsPeriod.entries,
            selected = selected,
            onSelect = onSelect,
            label = { statsPeriodShortLabel(it) },
            description = { statsPeriodLabel(it) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun StatsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLargeEmphasized,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.semantics { heading() }
    )
}

@Composable
internal fun StatsArtwork(url: String?, size: Dp, shape: Shape, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (url.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size / 2.5f)
            )
        } else {
            AsyncImage(
                model = if (size > 96.dp) rememberHiResImageModel(url) else rememberListImageModel(url),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatsSkeleton(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
        LoadingIndicator(modifier = Modifier.size(64.dp))
    }
}

@Composable
fun StatsErrorCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_load_error),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) {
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
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(32.dp))
            Text(
                text = stringResource(if (isGlobalEmpty) R.string.stats_empty else R.string.stats_empty_period),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1.6f).fillMaxHeight().heightIn(min = 208.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    StatsArtwork(
                        url = snapshot.topSongs.firstOrNull()?.artworkUrl,
                        size = 72.dp,
                        shape = MaterialShapes.Cookie9Sided.toShape()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 16.dp)) {
                        val heroStyle = MaterialTheme.typography.displaySmallEmphasized.tabularNums()
                        Text(
                            text = formatStatsTime(currentMs),
                            style = heroStyle,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = MaterialTheme.typography.titleMedium.fontSize,
                                maxFontSize = heroStyle.fontSize
                            )
                        )
                        if (snapshot.dailyAverageMs > 0L) {
                            Text(
                                text = stringResource(R.string.stats_daily_avg, formatStatsTime(snapshot.dailyAverageMs)),
                                style = MaterialTheme.typography.bodyMedium.tabularNums()
                            )
                        }
                        if (deltaPercent != null) {
                            Text(
                                text = when {
                                    deltaPercent > 0 -> stringResource(R.string.stats_delta_up, deltaPercent)
                                    deltaPercent < 0 -> stringResource(R.string.stats_delta_down, -deltaPercent)
                                    else -> stringResource(R.string.stats_delta_same)
                                },
                                style = MaterialTheme.typography.labelLargeEmphasized.tabularNums()
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatCounter(
                    value = snapshot.totals.totalPlays.toString(),
                    label = stringResource(R.string.stats_plays),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f)
                )
                HeroStatCounter(
                    value = snapshot.totals.uniqueSongs.toString(),
                    label = stringResource(R.string.stats_songs),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                HeroStatCounter(
                    value = snapshot.totals.uniqueArtists.toString(),
                    label = stringResource(R.string.stats_artists),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (snapshot.approximate && snapshot.latestLegacyMs != null) {
            val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }
            Text(
                text = stringResource(R.string.stats_approximate_note, dateFmt.format(Date(snapshot.latestLegacyMs))),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HeroStatCounter(
    value: String,
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = value, style = MaterialTheme.typography.titleLargeEmphasized.tabularNums(), maxLines = 1)
            Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun StatsWrappedCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    weeklyReport: WrappedPeriodReport?,
    monthlyReport: WrappedPeriodReport?,
    onOpenWeekly: () -> Unit,
    onOpenMonthly: () -> Unit,
    modifier: Modifier = Modifier,
    weeklyIsNew: Boolean = false,
    monthlyIsNew: Boolean = false
) {
    val monthFmtPattern = stringResource(R.string.stats_month_fmt)
    val monthFormatter = remember(monthFmtPattern) { SimpleDateFormat(monthFmtPattern, Locale.getDefault()) }
    val dayFormatter = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }
    val inProgress = stringResource(R.string.stats_in_progress)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SegmentedListItem(
            checked = enabled,
            onCheckedChange = onEnabledChange,
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            supportingContent = { Text(stringResource(R.string.wrap_toggle_sub)) },
            trailingContent = { Switch(checked = enabled, onCheckedChange = null) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = stringResource(R.string.wrap_toggle_title), style = MaterialTheme.typography.titleLargeEmphasized)
        }
        if (enabled && (weeklyReport != null || monthlyReport != null)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (monthlyReport != null) {
                    val month = monthFormatter.format(Date(monthlyReport.periodStartMs)).replaceFirstChar { it.uppercase() }
                    WrappedCover(
                        title = stringResource(R.string.wrap_month_short),
                        subtitle = if (monthlyReport.isInProgress) "$month · $inProgress" else month,
                        artworkUrl = monthlyReport.topSongs.firstOrNull()?.artworkUrl,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        isNew = monthlyIsNew,
                        onClick = onOpenMonthly,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                if (weeklyReport != null) {
                    val end = (weeklyReport.periodEndMs - 1L).coerceAtLeast(weeklyReport.periodStartMs)
                    val range = "${dayFormatter.format(Date(weeklyReport.periodStartMs))} – ${dayFormatter.format(Date(end))}"
                    WrappedCover(
                        title = stringResource(R.string.wrap_week_short),
                        subtitle = if (weeklyReport.isInProgress) "$range · $inProgress" else range,
                        artworkUrl = weeklyReport.topArtists.firstOrNull()?.let { rememberArtistPhoto(it.title, it.artworkUrl) },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        isNew = weeklyIsNew,
                        onClick = onOpenWeekly,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WrappedCover(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    containerColor: Color,
    contentColor: Color,
    isNew: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatsArtwork(url = artworkUrl, size = 88.dp, shape = MaterialShapes.Cookie9Sided.toShape())
                if (isNew) {
                    Badge(containerColor = contentColor, contentColor = containerColor) {
                        Text(stringResource(R.string.wrap_new_badge))
                    }
                }
            }
            Column {
                Text(text = title, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun heatmapLevels(): List<Color> {
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val full = MaterialTheme.colorScheme.primary
    return remember(empty, full) { listOf(empty, lerp(empty, full, 0.3f), lerp(empty, full, 0.55f), lerp(empty, full, 0.78f), full) }
}

@Composable
fun StatsActivitySection(
    dailyActivity: List<WatchHistoryManager.DailyListen>,
    streaks: StreakInfo,
    modifier: Modifier = Modifier
) {
    val activeDaysCount = remember(dailyActivity) { dailyActivity.count { it.timeListenedMs > 0L } }
    val byDay = remember(dailyActivity) { dailyActivity.associateBy { StatsAggregator.startOfDay(it.dayStartMs) } }
    val maxDayMs = remember(dailyActivity) { dailyActivity.maxOfOrNull { it.timeListenedMs }?.coerceAtLeast(1L) ?: 1L }
    val today = remember(dailyActivity) { StatsAggregator.startOfDay(System.currentTimeMillis()) }
    val weeks = remember(today) { StatsAggregator.heatmapWeeks(today) }
    var selectedDayMs by remember(today) { mutableStateOf(today) }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }

    val levels = heatmapLevels()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val selectionColor = MaterialTheme.colorScheme.onSurface
    val labelStyle = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val monthLabels = remember(weeks) {
        val fmt = SimpleDateFormat("MMM", Locale.getDefault())
        val labels = ArrayList<Pair<Int, String>>()
        var previous = ""
        weeks.forEachIndexed { index, week ->
            val month = fmt.format(Date(week.first()))
            if (month != previous) {
                if (labels.isNotEmpty() && index - labels.last().first < 3) labels.removeAt(labels.lastIndex)
                labels.add(index to month)
                previous = month
            }
        }
        labels
    }
    val weekdayLabels = listOf(
        stringResource(R.string.stats_dow_0),
        "",
        stringResource(R.string.stats_dow_2),
        "",
        stringResource(R.string.stats_dow_4),
        "",
        stringResource(R.string.stats_dow_6)
    )
    val heatmapA11y = stringResource(R.string.stats_heatmap_a11y, activeDaysCount)
    val cell = 18.dp
    val pitch = 22.dp
    val header = 24.dp

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatsSectionTitle(stringResource(R.string.stats_year))
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.padding(top = header).clearAndSetSemantics {}) {
                        weekdayLabels.forEach { label ->
                            Box(modifier = Modifier.height(pitch), contentAlignment = Alignment.CenterStart) {
                                Text(text = label, style = labelStyle, color = labelColor)
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState(Int.MAX_VALUE))) {
                        Canvas(
                            modifier = Modifier
                                .size(width = pitch * weeks.size, height = header + pitch * 7)
                                .semantics { contentDescription = heatmapA11y }
                                .pointerInput(weeks) {
                                    detectTapGestures { offset ->
                                        val row = ((offset.y - header.toPx()) / pitch.toPx()).toInt()
                                        val column = (offset.x / pitch.toPx()).toInt()
                                        if (offset.y >= header.toPx()) {
                                            weeks.getOrNull(column)?.getOrNull(row)?.let { selectedDayMs = it }
                                        }
                                    }
                                }
                        ) {
                            val cellPx = cell.toPx()
                            val pitchPx = pitch.toPx()
                            val radius = CornerRadius(5.dp.toPx())
                            monthLabels.forEach { (column, label) ->
                                val layout = measurer.measure(label, labelStyle, softWrap = false, maxLines = 1)
                                val x = (column * pitchPx).coerceAtMost(size.width - layout.size.width).coerceAtLeast(0f)
                                drawText(layout, color = labelColor, topLeft = Offset(x, 0f))
                            }
                            weeks.forEachIndexed { column, week ->
                                week.forEachIndexed { row, day ->
                                    val listened = byDay[day]?.timeListenedMs ?: 0L
                                    val ratio = listened.toFloat() / maxDayMs
                                    val level = when {
                                        listened <= 0L -> 0
                                        ratio < 0.25f -> 1
                                        ratio < 0.5f -> 2
                                        ratio < 0.75f -> 3
                                        else -> 4
                                    }
                                    val topLeft = Offset(column * pitchPx, header.toPx() + row * pitchPx)
                                    drawRoundRect(levels[level], topLeft, Size(cellPx, cellPx), radius)
                                    if (day == selectedDayMs) {
                                        val stroke = 2.dp.toPx()
                                        drawRoundRect(
                                            color = selectionColor,
                                            topLeft = topLeft + Offset(stroke / 2, stroke / 2),
                                            size = Size(cellPx - stroke, cellPx - stroke),
                                            cornerRadius = radius,
                                            style = Stroke(stroke)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val selected = byDay[selectedDayMs]
                    Column(modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text(
                            text = dateFmt.format(Date(selectedDayMs)),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (selected == null || selected.timeListenedMs <= 0L) {
                                stringResource(R.string.stats_no_day)
                            } else {
                                "${formatStatsTime(selected.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, selected.plays)}"
                            },
                            style = MaterialTheme.typography.bodyMedium.tabularNums(),
                            color = labelColor
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clearAndSetSemantics {}
                    ) {
                        Text(text = stringResource(R.string.stats_less), style = labelStyle, color = labelColor)
                        levels.forEach { color ->
                            Box(modifier = Modifier.size(12.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
                        }
                        Text(text = stringResource(R.string.stats_more), style = labelStyle, color = labelColor)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StreakBadge(
                text = stringResource(R.string.stats_streak_current, streaks.currentStreakDays),
                highlighted = streaks.currentStreakDays > 0,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StreakBadge(
                text = stringResource(R.string.stats_streak_longest, streaks.longestStreakDays),
                highlighted = false,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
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
        shape = MaterialTheme.shapes.large,
        color = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (highlighted) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = Icons.Rounded.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text = text, style = MaterialTheme.typography.labelLarge.tabularNums())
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
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatsSectionTitle(stringResource(R.string.stats_ranking_title))
        ConnectedSelector(
            options = listOf(0, 1, 2),
            selected = selectedTab,
            onSelect = { selectedTab = it },
            label = {
                stringResource(
                    when (it) {
                        0 -> R.string.stats_tab_songs
                        1 -> R.string.stats_tab_artists
                        else -> R.string.stats_tab_albums
                    }
                )
            }
        )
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
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                if (tab == 2 && firstAlbumEventMs != null) {
                    Text(
                        text = stringResource(R.string.stats_albums_since, dateFmt.format(Date(firstAlbumEventMs))),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                if (list.isEmpty()) {
                    Text(
                        text = stringResource(if (tab == 2) R.string.stats_albums_empty else R.string.stats_card_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                list.forEachIndexed { index, entry ->
                    RankingEntryRow(index = index, count = list.size, entry = entry, isArtist = tab == 1)
                }
            }
        }
    }
}

@Composable
private fun RankingEntryRow(
    index: Int,
    count: Int,
    entry: WatchHistoryManager.TopEntry,
    isArtist: Boolean
) {
    val first = index == 0
    val songCount = entry.subtitle.toIntOrNull()
    val subtitle = if (isArtist && songCount != null) "$songCount ${stringResource(R.string.stats_songs)}" else entry.subtitle
    val content = if (first) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val supporting = if (first) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = if (first) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = content,
            leadingContentColor = supporting,
            supportingContentColor = supporting,
            trailingContentColor = content
        ),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMediumEmphasized.tabularNums(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 24.dp)
                )
                StatsArtwork(
                    url = if (isArtist) rememberArtistPhoto(entry.title, entry.artworkUrl) else entry.artworkUrl,
                    size = if (first) 64.dp else 48.dp,
                    shape = if (isArtist) CircleShape else MaterialTheme.shapes.medium
                )
            }
        },
        supportingContent = if (subtitle.isBlank()) null else {
            { Text(text = subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(text = formatStatsTime(entry.timeListenedMs), style = MaterialTheme.typography.labelLargeEmphasized.tabularNums(), maxLines = 1)
                Text(text = stringResource(R.string.wrap_plays_short, entry.plays), style = MaterialTheme.typography.bodySmall.tabularNums(), maxLines = 1)
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StatsDiscoveriesCard(
    discoveries: List<DiscoveredArtist>,
    modifier: Modifier = Modifier
) {
    if (discoveries.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            StatsSectionTitle(stringResource(R.string.stats_discoveries_title))
            Text(
                text = stringResource(R.string.stats_discoveries_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(discoveries.take(8), key = { it.artist }) { artist ->
                Column(
                    modifier = Modifier.width(96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatsArtwork(url = rememberArtistPhoto(artist.artist, artist.artworkUrl), size = 96.dp, shape = CircleShape)
                    Text(
                        text = artist.artist,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        text = formatStatsTime(artist.timeListenedMs),
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun StatsPersonalityCard(
    personality: ListeningPersonality,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatsSectionTitle(stringResource(R.string.stats_personality_title))
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(archetypeTitleRes(personality.archetype)),
                    style = MaterialTheme.typography.headlineMediumEmphasized
                )
                Text(
                    text = stringResource(archetypeDescRes(personality.archetype)),
                    style = MaterialTheme.typography.bodyLarge
                )
                TraitTags(
                    traits = personality.traits,
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
internal fun TraitTags(
    traits: List<PersonalityTrait>,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        traits.forEach { trait ->
            Surface(shape = CircleShape, color = containerColor, contentColor = contentColor) {
                Text(
                    text = stringResource(traitLabelRes(trait)),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}
