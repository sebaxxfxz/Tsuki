package com.example.tsuki.ui.wrapped

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.local.WrappedSlideType
import com.example.tsuki.ui.player.formatStatsTime
import com.example.tsuki.ui.stats.StatsArtwork
import com.example.tsuki.ui.stats.rememberArtistPhoto
import com.example.tsuki.ui.stats.TraitTags
import com.example.tsuki.ui.stats.archetypeDescRes
import com.example.tsuki.ui.stats.archetypeTitleRes
import com.example.tsuki.ui.theme.tabularNums
import java.util.Locale
import kotlin.math.roundToInt

internal data class WrappedSlideColors(val container: Color, val content: Color, val accent: Color, val onAccent: Color)

internal fun wrappedSlideColors(type: WrappedSlideType, scheme: ColorScheme): WrappedSlideColors = when (type) {
    WrappedSlideType.INTRO, WrappedSlideType.TOP_ALBUM, WrappedSlideType.PERSONALITY ->
        WrappedSlideColors(scheme.primary, scheme.onPrimary, scheme.primaryContainer, scheme.onPrimaryContainer)
    WrappedSlideType.TOTAL_TIME, WrappedSlideType.LISTENING_CLOCK ->
        WrappedSlideColors(scheme.tertiaryContainer, scheme.onTertiaryContainer, scheme.tertiary, scheme.onTertiary)
    WrappedSlideType.TOP_ARTIST ->
        WrappedSlideColors(scheme.tertiary, scheme.onTertiary, scheme.tertiaryContainer, scheme.onTertiaryContainer)
    WrappedSlideType.TOP_SONG, WrappedSlideType.SUMMARY ->
        WrappedSlideColors(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary, scheme.onPrimary)
    WrappedSlideType.STREAK_AND_DISCOVERY ->
        WrappedSlideColors(scheme.secondaryContainer, scheme.onSecondaryContainer, scheme.secondary, scheme.onSecondary)
}

@Composable
internal fun weekdayName(index: Int): String = stringResource(
    when (index) {
        0 -> R.string.stats_weekday_0
        1 -> R.string.stats_weekday_1
        2 -> R.string.stats_weekday_2
        3 -> R.string.stats_weekday_3
        4 -> R.string.stats_weekday_4
        5 -> R.string.stats_weekday_5
        else -> R.string.stats_weekday_6
    }
)

@Composable
internal fun WrappedSlideContent(
    report: WrappedPeriodReport,
    slideType: WrappedSlideType,
    periodLabel: String,
    colors: WrappedSlideColors,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    var entered by remember(slideType) { mutableStateOf(reducedMotion) }
    LaunchedEffect(slideType, reducedMotion) { entered = true }
    val reveal by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "wrappedReveal"
    )
    val artworkMotion = Modifier.graphicsLayer {
        scaleX = 0.7f + 0.3f * reveal
        scaleY = 0.7f + 0.3f * reveal
        rotationZ = -24f * (1f - reveal)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
    ) {
        when (slideType) {
            WrappedSlideType.INTRO -> IntroSlide(report, periodLabel, artworkMotion)
            WrappedSlideType.TOTAL_TIME -> TotalTimeSlide(report, colors)
            WrappedSlideType.TOP_SONG -> TopSlide(stringResource(R.string.wrap_top_song_kicker), report.topSongs, false, artworkMotion)
            WrappedSlideType.TOP_ARTIST -> TopSlide(stringResource(R.string.wrap_top_artist_kicker), report.topArtists, true, artworkMotion)
            WrappedSlideType.TOP_ALBUM -> TopSlide(stringResource(R.string.wrap_top_album_kicker), report.topAlbums, false, artworkMotion)
            WrappedSlideType.LISTENING_CLOCK -> ClockSlide(report, colors)
            WrappedSlideType.STREAK_AND_DISCOVERY -> StreakSlide(report, colors)
            WrappedSlideType.PERSONALITY -> PersonalitySlide(report, colors)
            WrappedSlideType.SUMMARY -> SummarySlide(report, colors)
        }
    }
}

@Composable
private fun SlideTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmallEmphasized,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun BigFigure(text: String) {
    val style = MaterialTheme.typography.displayLargeEmphasized.tabularNums()
    Text(
        text = text,
        style = style,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(
            minFontSize = MaterialTheme.typography.headlineSmall.fontSize,
            maxFontSize = style.fontSize
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IntroSlide(report: WrappedPeriodReport, periodLabel: String, artworkMotion: Modifier) {
    val covers = remember(report) {
        (report.topSongs + report.topArtists).mapNotNull { it.artworkUrl?.takeIf(String::isNotBlank) }.distinct().take(3)
    }
    Box(modifier = Modifier.fillMaxWidth().height(312.dp)) {
        StatsArtwork(
            url = covers.getOrNull(0),
            size = 248.dp,
            shape = MaterialShapes.Cookie9Sided.toShape(),
            modifier = Modifier.align(Alignment.TopStart).then(artworkMotion)
        )
        covers.getOrNull(1)?.let {
            StatsArtwork(url = it, size = 128.dp, shape = CircleShape, modifier = Modifier.align(Alignment.BottomEnd).then(artworkMotion))
        }
        covers.getOrNull(2)?.let {
            StatsArtwork(url = it, size = 72.dp, shape = CircleShape, modifier = Modifier.align(Alignment.TopEnd).then(artworkMotion))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlideTitle(
            stringResource(if (report.granularity == WrappedGranularity.MONTHLY) R.string.wrap_intro_monthly else R.string.wrap_intro_weekly)
        )
        Text(text = periodLabel, style = MaterialTheme.typography.displayMediumEmphasized)
        Text(
            text = stringResource(if (report.isInProgress) R.string.wrap_intro_progress else R.string.wrap_intro_sub),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun TotalTimeSlide(report: WrappedPeriodReport, colors: WrappedSlideColors) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlideTitle(stringResource(R.string.wrap_total_time_kicker))
        BigFigure(formatStatsTime(report.totalTimeMs))
        if (report.previousTotalTimeMs > 0L && !report.isInProgress) {
            val delta = (((report.totalTimeMs - report.previousTotalTimeMs).toDouble() / report.previousTotalTimeMs) * 100.0).roundToInt()
            Text(
                text = when {
                    delta > 0 -> stringResource(R.string.stats_delta_up, delta)
                    delta < 0 -> stringResource(R.string.stats_delta_down, -delta)
                    else -> stringResource(R.string.stats_delta_same)
                },
                style = MaterialTheme.typography.titleMediumEmphasized.tabularNums()
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlideMetric(report.plays, stringResource(R.string.stats_plays), colors, 1f)
        SlideMetric(report.uniqueSongs, stringResource(R.string.stats_songs), colors, 0.86f)
        SlideMetric(report.uniqueArtists, stringResource(R.string.stats_artists), colors, 0.72f)
    }
}

@Composable
private fun SlideMetric(value: Int, label: String, colors: WrappedSlideColors, widthFraction: Float) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.accent,
        contentColor = colors.onAccent,
        modifier = Modifier.fillMaxWidth(widthFraction)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "$value", style = MaterialTheme.typography.headlineMediumEmphasized.tabularNums(), modifier = Modifier.alignByBaseline())
            Text(text = label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alignByBaseline())
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TopSlide(title: String, entries: List<WatchHistoryManager.TopEntry>, artists: Boolean, artworkMotion: Modifier) {
    val top = entries.firstOrNull() ?: return
    SlideTitle(title)
    StatsArtwork(
        url = if (artists) rememberArtistPhoto(top.title, top.artworkUrl) else top.artworkUrl,
        size = 264.dp,
        shape = if (artists) CircleShape else MaterialShapes.Cookie9Sided.toShape(),
        modifier = artworkMotion
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = top.title,
            style = MaterialTheme.typography.displaySmallEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!artists && top.subtitle.isNotBlank()) {
            Text(text = top.subtitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = "${formatStatsTime(top.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, top.plays)}",
            style = MaterialTheme.typography.titleMedium.tabularNums()
        )
    }
    if (entries.size > 1) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            entries.drop(1).take(2).forEachIndexed { index, entry -> SlideEntryRow(index + 2, entry, artists) }
        }
    }
}

@Composable
private fun SlideEntryRow(rank: Int, entry: WatchHistoryManager.TopEntry, artists: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "$rank", style = MaterialTheme.typography.titleMediumEmphasized.tabularNums(), modifier = Modifier.widthIn(min = 20.dp))
        StatsArtwork(url = if (artists) rememberArtistPhoto(entry.title, entry.artworkUrl) else entry.artworkUrl, size = 48.dp, shape = if (artists) CircleShape else MaterialTheme.shapes.medium)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!artists && entry.subtitle.isNotBlank()) {
                Text(text = entry.subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(text = formatStatsTime(entry.timeListenedMs), style = MaterialTheme.typography.labelLarge.tabularNums(), maxLines = 1)
    }
}

@Composable
private fun ClockSlide(report: WrappedPeriodReport, colors: WrappedSlideColors) {
    val hours = report.hourDistribution
    val peakHour = remember(hours) { hours.indices.maxByOrNull { hours[it] } ?: 0 }
    val peakDay = remember(report.weekdayDistribution) {
        report.weekdayDistribution.indices.maxByOrNull { report.weekdayDistribution[it] } ?: 0
    }
    val maxHourMs = remember(hours) { hours.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlideTitle(stringResource(R.string.wrap_clock_kicker))
        BigFigure(String.format(Locale.US, "%02d:00", peakHour))
        Text(
            text = stringResource(R.string.wrap_clock_day, weekdayName(peakDay)),
            style = MaterialTheme.typography.titleLarge
        )
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}
    ) {
        hours.chunked(6).forEachIndexed { row, bucket ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = String.format(Locale.US, "%02d", row * 6),
                    style = MaterialTheme.typography.labelLarge.tabularNums(),
                    modifier = Modifier.widthIn(min = 32.dp)
                )
                bucket.forEach { value ->
                    val ratio = (value.toFloat() / maxHourMs).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.medium)
                            .background(lerp(colors.container, colors.accent, if (value > 0L) 0.3f + 0.7f * ratio else 0.12f))
                    )
                }
            }
        }
    }
}

@Composable
private fun StreakSlide(report: WrappedPeriodReport, colors: WrappedSlideColors) {
    SlideTitle(stringResource(R.string.wrap_streak_kicker))
    if (report.streaks.longestStreakDays > 0) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = colors.accent,
            contentColor = colors.onAccent,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(imageVector = Icons.Rounded.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(48.dp))
                Text(
                    text = stringResource(R.string.wrap_streak_days, report.streaks.longestStreakDays),
                    style = MaterialTheme.typography.headlineMediumEmphasized
                )
            }
        }
    }
    if (report.discoveries.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(R.string.wrap_discovery_list),
                style = MaterialTheme.typography.titleLargeEmphasized
            )
            report.discoveries.take(4).forEach { artist ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    StatsArtwork(url = rememberArtistPhoto(artist.artist, artist.artworkUrl), size = 64.dp, shape = CircleShape)
                    Text(
                        text = artist.artist,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(text = formatStatsTime(artist.timeListenedMs), style = MaterialTheme.typography.labelLarge.tabularNums())
                }
            }
        }
    }
}

@Composable
private fun PersonalitySlide(report: WrappedPeriodReport, colors: WrappedSlideColors) {
    val personality = report.personality ?: return
    SlideTitle(stringResource(R.string.stats_personality_title))
    Text(text = stringResource(archetypeTitleRes(personality.archetype)), style = MaterialTheme.typography.displayMediumEmphasized)
    Text(text = stringResource(archetypeDescRes(personality.archetype)), style = MaterialTheme.typography.titleLarge)
    TraitTags(traits = personality.traits, containerColor = colors.accent, contentColor = colors.onAccent)
}

@Composable
private fun SummarySlide(report: WrappedPeriodReport, colors: WrappedSlideColors) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlideTitle(stringResource(R.string.wrap_summary_kicker))
        BigFigure(formatStatsTime(report.totalTimeMs))
        Text(
            text = stringResource(R.string.stats_card_summary, report.plays, report.uniqueSongs, report.uniqueArtists),
            style = MaterialTheme.typography.titleMedium.tabularNums()
        )
    }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.accent,
        contentColor = colors.onAccent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            report.topSongs.take(5).forEachIndexed { index, song -> SlideEntryRow(index + 1, song, false) }
        }
    }
}
