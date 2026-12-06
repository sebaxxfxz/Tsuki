package com.example.tsuki.ui.wrapped

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.local.WrappedSlideType
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.player.formatStatsTime
import com.example.tsuki.ui.stats.archetypeDescRes
import com.example.tsuki.ui.stats.archetypeTitleRes
import com.example.tsuki.ui.stats.traitLabelRes
import java.util.Locale
import kotlin.math.roundToInt

private val WrappedTextPrimary = Color(0xFFF5F5F7)
private val WrappedTextSecondary = Color(0xFFC4C4CC)
private val WrappedCardSurface = Color(0xFF1A1A24)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrappedSlideContent(
    report: WrappedPeriodReport,
    slideType: WrappedSlideType,
    periodLabel: String,
    accentColor: Color,
    reducedMotion: Boolean,
    onShareSlide: (WrappedSlideType) -> Unit,
    modifier: Modifier = Modifier
) {
    var entered by remember(slideType) { mutableStateOf(reducedMotion) }
    LaunchedEffect(slideType, reducedMotion) { entered = true }
    val animAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "wrappedSlideAlpha"
    )
    val animScale by animateFloatAsState(
        targetValue = if (entered || reducedMotion) 1f else 0.94f,
        animationSpec = M3MotionTokens.expressiveDefault(),
        label = "wrappedSlideScale"
    )

    val slideModifier = modifier
        .fillMaxSize()
        .padding(horizontal = 24.dp)
        .graphicsLayer {
            alpha = animAlpha
            scaleX = animScale
            scaleY = animScale
        }
        .verticalScroll(rememberScrollState())

    when (slideType) {
        WrappedSlideType.INTRO -> {
            val kicker = if (report.granularity == WrappedGranularity.MONTHLY) {
                stringResource(R.string.wrap_intro_monthly)
            } else {
                stringResource(R.string.wrap_intro_weekly)
            }
            Column(
                modifier = slideModifier.semantics { contentDescription = "$kicker $periodLabel" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = kicker,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp
                    ),
                    color = accentColor,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary,
                    textAlign = TextAlign.Center
                )
                if (report.isInProgress) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentColor.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = stringResource(R.string.stats_in_progress),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = WrappedTextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.wrap_intro_sub),
                    style = MaterialTheme.typography.bodyLarge,
                    color = WrappedTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        WrappedSlideType.TOTAL_TIME -> {
            val timeText = formatStatsTime(report.totalTimeMs)
            val deltaPercent = if (report.previousTotalTimeMs > 0L) {
                (((report.totalTimeMs - report.previousTotalTimeMs).toDouble() / report.previousTotalTimeMs.toDouble()) * 100.0).roundToInt()
            } else null
            Column(
                modifier = slideModifier.semantics { contentDescription = "$timeText, ${report.plays}" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_total_time_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary,
                    textAlign = TextAlign.Center
                )
                if (deltaPercent != null) {
                    Spacer(Modifier.height(12.dp))
                    val deltaText = when {
                        deltaPercent > 0 -> stringResource(R.string.stats_delta_up, deltaPercent)
                        deltaPercent < 0 -> stringResource(R.string.stats_delta_down, -deltaPercent)
                        else -> stringResource(R.string.stats_delta_same)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = WrappedCardSurface
                    ) {
                        Text(
                            text = deltaText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = WrappedCardSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        DarkMetricCounter(report.plays.toString(), stringResource(R.string.stats_plays))
                        DarkMetricCounter(report.uniqueSongs.toString(), stringResource(R.string.stats_songs))
                        DarkMetricCounter(report.uniqueArtists.toString(), stringResource(R.string.stats_artists))
                    }
                }
            }
        }

        WrappedSlideType.TOP_SONG -> {
            val song = report.topSongs.firstOrNull()
            Column(
                modifier = slideModifier.semantics {
                    contentDescription = song?.let { "${it.title} ${it.subtitle}" }.orEmpty()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_top_song_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(20.dp))
                WrappedSlideArtwork(url = song?.artworkUrl, circular = false)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = song?.title.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = song?.subtitle.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = WrappedTextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (song != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${formatStatsTime(song.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, song.plays)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
                Spacer(Modifier.height(22.dp))
                FilledTonalButton(onClick = { onShareSlide(WrappedSlideType.TOP_SONG) }) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wrap_share_slide))
                }
            }
        }

        WrappedSlideType.TOP_ARTIST -> {
            val artist = report.topArtists.firstOrNull()
            Column(
                modifier = slideModifier.semantics {
                    contentDescription = artist?.title.orEmpty()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_top_artist_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(20.dp))
                WrappedSlideArtwork(url = artist?.artworkUrl, circular = true)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = artist?.title.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (artist != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${formatStatsTime(artist.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, artist.plays)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
                Spacer(Modifier.height(22.dp))
                FilledTonalButton(onClick = { onShareSlide(WrappedSlideType.TOP_ARTIST) }) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wrap_share_slide))
                }
            }
        }

        WrappedSlideType.TOP_ALBUM -> {
            val album = report.topAlbums.firstOrNull()
            Column(
                modifier = slideModifier.semantics {
                    contentDescription = album?.title.orEmpty()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_top_album_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(20.dp))
                WrappedSlideArtwork(url = album?.artworkUrl, circular = false)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = album?.title.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!album?.subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = album?.subtitle.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = WrappedTextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (album != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${formatStatsTime(album.timeListenedMs)} · ${stringResource(R.string.wrap_plays_short, album.plays)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
            }
        }

        WrappedSlideType.LISTENING_CLOCK -> {
            val peakHour = remember(report.hourDistribution) {
                report.hourDistribution.indices.maxByOrNull { report.hourDistribution[it] } ?: 0
            }
            val peakDay = remember(report.weekdayDistribution) {
                report.weekdayDistribution.indices.maxByOrNull { report.weekdayDistribution[it] } ?: 0
            }
            val dayName = when (peakDay) {
                0 -> stringResource(R.string.stats_weekday_0)
                1 -> stringResource(R.string.stats_weekday_1)
                2 -> stringResource(R.string.stats_weekday_2)
                3 -> stringResource(R.string.stats_weekday_3)
                4 -> stringResource(R.string.stats_weekday_4)
                5 -> stringResource(R.string.stats_weekday_5)
                else -> stringResource(R.string.stats_weekday_6)
            }
            val hourText = String.format(Locale.US, "%02d:00", peakHour)
            val maxBucket = remember(report.hourDistribution) {
                report.hourDistribution.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            }

            Column(
                modifier = slideModifier.semantics {
                    contentDescription = "$hourText, $dayName"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_clock_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = hourText,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = dayName,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = WrappedTextSecondary
                )
                Spacer(Modifier.height(28.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = WrappedCardSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            report.hourDistribution.forEachIndexed { h, value ->
                                val frac = (value.toFloat() / maxBucket.toFloat()).coerceIn(0.08f, 1f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((88f * frac).dp)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(
                                            if (h == peakHour && value > 0L) accentColor
                                            else if (value > 0L) accentColor.copy(alpha = 0.45f)
                                            else Color(0xFF2B2B38)
                                        )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            listOf("00", "06", "12", "18", "23").forEach { label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WrappedTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        WrappedSlideType.STREAK_AND_DISCOVERY -> {
            Column(
                modifier = slideModifier.semantics {
                    contentDescription = "${report.streaks.longestStreakDays}, ${report.discoveries.size}"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_streak_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(20.dp))
                if (report.streaks.longestStreakDays > 0) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = WrappedCardSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.wrap_streak_days, report.streaks.longestStreakDays),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = WrappedTextPrimary
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                if (report.discoveries.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = WrappedCardSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Explore,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = stringResource(R.string.wrap_discovery_count, report.discoveries.size),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = WrappedTextPrimary
                                )
                            }
                            report.discoveries.take(4).forEach { disc ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = disc.artist,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = WrappedTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatStatsTime(disc.timeListenedMs),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = WrappedTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        WrappedSlideType.PERSONALITY -> {
            val personality = report.personality
            Column(
                modifier = slideModifier.semantics {
                    contentDescription = personality?.archetype?.name.orEmpty()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.stats_personality_title).uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(16.dp))
                if (personality != null) {
                    Text(
                        text = stringResource(archetypeTitleRes(personality.archetype)),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                        color = WrappedTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(archetypeDescRes(personality.archetype)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = WrappedTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(22.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        personality.traits.forEach { trait ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = WrappedCardSurface
                            ) {
                                Text(
                                    text = stringResource(traitLabelRes(trait)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = WrappedTextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        WrappedSlideType.SUMMARY -> {
            Column(
                modifier = slideModifier.semantics {
                    contentDescription = "${formatStatsTime(report.totalTimeMs)}, ${report.plays}"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.wrap_summary_kicker),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.5.sp
                    ),
                    color = accentColor
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = formatStatsTime(report.totalTimeMs),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                    color = WrappedTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.stats_card_summary,
                        report.plays,
                        report.uniqueSongs,
                        report.uniqueArtists
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = WrappedTextSecondary
                )
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = WrappedCardSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        report.topSongs.take(4).forEachIndexed { idx, song ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                    color = accentColor,
                                    modifier = Modifier.width(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = WrappedTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WrappedTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatStatsTime(song.timeListenedMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WrappedTextSecondary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(onClick = { onShareSlide(WrappedSlideType.SUMMARY) }) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.stats_share))
                }
            }
        }
    }
}

@Composable
private fun DarkMetricCounter(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
            color = WrappedTextPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = WrappedTextSecondary
        )
    }
}

@Composable
private fun WrappedSlideArtwork(url: String?, circular: Boolean) {
    val shape = if (circular) CircleShape else RoundedCornerShape(24.dp)
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = com.example.tsuki.ui.components.rememberHiResImageModel(url),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(196.dp)
                .clip(shape)
                .background(WrappedCardSurface)
        )
    } else {
        Box(
            modifier = Modifier
                .size(196.dp)
                .clip(shape)
                .background(WrappedCardSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = WrappedTextSecondary,
                modifier = Modifier.size(56.dp)
            )
        }
    }
}
