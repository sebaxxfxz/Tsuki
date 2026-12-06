package com.example.tsuki.ui.wrapped

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.tsuki.R
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.local.WrappedSlideType
import com.example.tsuki.ui.theme.adjustColorForTheme
import com.example.tsuki.ui.theme.ensureContrastAgainst
import com.example.tsuki.ui.theme.extractPlayerColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WrappedDarkBase = Color(0xFF0E0E13)

@Composable
fun WrappedPlayer(
    report: WrappedPeriodReport,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slides = report.slides.ifEmpty { listOf(WrappedSlideType.INTRO, WrappedSlideType.SUMMARY) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })
    var shareSlideTarget by remember { mutableStateOf<WrappedSlideType?>(null) }

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val defaultPrimary = MaterialTheme.colorScheme.primary
    val defaultSecondary = MaterialTheme.colorScheme.tertiary
    var dominantColor by remember { mutableStateOf(adjustColorForTheme(defaultPrimary, isDark = true)) }
    var accentColor by remember {
        mutableStateOf(ensureContrastAgainst(defaultSecondary, WrappedDarkBase, minRatio = 4.5f))
    }

    val artUrl = remember(report) {
        report.topSongs.firstOrNull()?.artworkUrl ?: report.topArtists.firstOrNull()?.artworkUrl
    }
    LaunchedEffect(artUrl) {
        if (!artUrl.isNullOrBlank()) {
            val (dom, acc) = extractPlayerColors(context, artUrl, defaultPrimary, defaultSecondary)
            dominantColor = adjustColorForTheme(dom, isDark = true)
            accentColor = ensureContrastAgainst(acc, WrappedDarkBase, minRatio = 4.5f)
        }
    }

    val monthPattern = stringResource(R.string.stats_month_fmt)
    val periodLabel = remember(report.granularity, report.periodStartMs, report.periodEndMs, monthPattern) {
        if (report.granularity == WrappedGranularity.MONTHLY) {
            SimpleDateFormat(monthPattern, Locale.getDefault())
                .format(Date(report.periodStartMs))
                .replaceFirstChar { it.uppercase() }
        } else {
            val dayFmt = SimpleDateFormat("d MMM", Locale.getDefault())
            val endInclusive = (report.periodEndMs - 1L).coerceAtLeast(report.periodStartMs)
            "${dayFmt.format(Date(report.periodStartMs))} – ${dayFmt.format(Date(endInclusive))}"
        }
    }

    val localDarkScheme = remember(accentColor) {
        darkColorScheme(
            primary = accentColor,
            onPrimary = Color(0xFF0E0E13),
            primaryContainer = Color(0xFF232330),
            onPrimaryContainer = Color(0xFFF5F5F7),
            secondaryContainer = Color(0xFF262636),
            onSecondaryContainer = Color(0xFFF5F5F7),
            background = WrappedDarkBase,
            onBackground = Color(0xFFF5F5F7),
            surface = Color(0xFF15151E),
            onSurface = Color(0xFFF5F5F7),
            onSurfaceVariant = Color(0xFFC4C4CC)
        )
    }

    fun goToSlide(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, slides.lastIndex)
        if (clamped == pagerState.currentPage) return
        scope.launch {
            if (reducedMotion) {
                pagerState.scrollToPage(clamped)
            } else {
                pagerState.animateScrollToPage(clamped)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        MaterialTheme(colorScheme = localDarkScheme) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WrappedDarkBase)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                dominantColor.copy(alpha = 0.45f),
                                accentColor.copy(alpha = 0.18f),
                                WrappedDarkBase
                            )
                        )
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    val progressA11y = stringResource(
                        R.string.wrap_slide_progress_a11y,
                        pagerState.currentPage + 1,
                        slides.size
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .semantics { contentDescription = progressA11y },
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        slides.indices.forEach { index ->
                            val filled = index <= pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (filled) Color(0xFFF5F5F7)
                                        else Color(0xFFF5F5F7).copy(alpha = 0.25f)
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = periodLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFF5F5F7),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (report.isInProgress) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = accentColor.copy(alpha = 0.24f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.stats_in_progress),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFFF5F5F7),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.common_close),
                                tint = Color(0xFFF5F5F7)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(slides.size) {
                                detectTapGestures { offset ->
                                    val width = size.width.toFloat()
                                    if (width > 0f) {
                                        when {
                                            offset.x < width * 0.25f -> goToSlide(pagerState.currentPage - 1)
                                            offset.x > width * 0.75f -> goToSlide(pagerState.currentPage + 1)
                                        }
                                    }
                                }
                            }
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            WrappedSlideContent(
                                report = report,
                                slideType = slides[page],
                                periodLabel = periodLabel,
                                accentColor = accentColor,
                                reducedMotion = reducedMotion,
                                onShareSlide = { shareSlideTarget = it }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { goToSlide(pagerState.currentPage - 1) },
                            enabled = pagerState.currentPage > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.wrap_slide_prev),
                                tint = if (pagerState.currentPage > 0) Color(0xFFF5F5F7) else Color(0x55F5F5F7)
                            )
                        }
                        Text(
                            text = "${pagerState.currentPage + 1} / ${slides.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFC4C4CC)
                        )
                        IconButton(
                            onClick = { goToSlide(pagerState.currentPage + 1) },
                            enabled = pagerState.currentPage < slides.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.wrap_slide_next),
                                tint = if (pagerState.currentPage < slides.lastIndex) Color(0xFFF5F5F7) else Color(0x55F5F5F7)
                            )
                        }
                    }
                }
            }
        }
    }

    shareSlideTarget?.let { target ->
        WrappedShareDialog(
            report = report,
            slideType = target,
            dominantColor = dominantColor,
            accentColor = accentColor,
            periodLabel = periodLabel,
            onDismiss = { shareSlideTarget = null }
        )
    }
}
