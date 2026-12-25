package com.example.tsuki.ui.wrapped

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.tsuki.R
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.local.WrappedSlideType
import com.example.tsuki.ui.player.rememberReducedMotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val ShareableSlides = setOf(WrappedSlideType.TOP_SONG, WrappedSlideType.TOP_ARTIST, WrappedSlideType.SUMMARY)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WrappedPlayer(
    report: WrappedPeriodReport,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val slides = report.slides.ifEmpty { listOf(WrappedSlideType.INTRO, WrappedSlideType.SUMMARY) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })
    var shareSlideTarget by remember { mutableStateOf<WrappedSlideType?>(null) }
    val reducedMotion = rememberReducedMotion()
    val scheme = MaterialTheme.colorScheme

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

    val currentSlide = slides[pagerState.currentPage.coerceIn(0, slides.lastIndex)]
    val currentColors = wrappedSlideColors(currentSlide, scheme)
    val isLast = pagerState.currentPage == slides.lastIndex

    fun goToSlide(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, slides.lastIndex)
        if (clamped == pagerState.currentPage) return
        scope.launch {
            if (reducedMotion) pagerState.scrollToPage(clamped) else pagerState.animateScrollToPage(clamped)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val lightBars = currentColors.container.luminance() > 0.5f
        SideEffect {
            window?.let {
                WindowCompat.getInsetsController(it, view).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        CompositionLocalProvider(LocalContentColor provides currentColors.content) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .coerceIn(0f, slides.lastIndex.toFloat())
                        val from = position.toInt()
                        val to = (from + 1).coerceAtMost(slides.lastIndex)
                        drawRect(
                            lerp(
                                wrappedSlideColors(slides[from], scheme).container,
                                wrappedSlideColors(slides[to], scheme).container,
                                position - from
                            )
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    val progressA11y = stringResource(R.string.wrap_slide_progress_a11y, pagerState.currentPage + 1, slides.size)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 12.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).semantics { contentDescription = progressA11y },
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            slides.indices.forEach { index ->
                                val weight by animateFloatAsState(
                                    targetValue = if (index == pagerState.currentPage) 3f else 1f,
                                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                                    label = "wrappedProgress"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(weight.coerceAtLeast(0.5f))
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(currentColors.content.copy(alpha = if (index <= pagerState.currentPage) 1f else 0.3f))
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                            Icon(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.common_close))
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(slides.size) {
                                detectTapGestures { offset ->
                                    when {
                                        offset.x < size.width * 0.25f -> goToSlide(pagerState.currentPage - 1)
                                        offset.x > size.width * 0.75f -> goToSlide(pagerState.currentPage + 1)
                                    }
                                }
                            }
                    ) { page ->
                        val colors = wrappedSlideColors(slides[page], scheme)
                        CompositionLocalProvider(LocalContentColor provides colors.content) {
                            WrappedSlideContent(
                                report = report,
                                slideType = slides[page],
                                periodLabel = periodLabel,
                                colors = colors,
                                reducedMotion = reducedMotion
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pagerState.currentPage > 0) {
                            IconButton(
                                onClick = { goToSlide(pagerState.currentPage - 1) },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.wrap_slide_prev)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (currentSlide in ShareableSlides) {
                            TextButton(
                                onClick = { shareSlideTarget = currentSlide },
                                shapes = ButtonDefaults.shapes(),
                                colors = ButtonDefaults.textButtonColors(contentColor = currentColors.content),
                                modifier = Modifier.heightIn(min = 56.dp)
                            ) {
                                Icon(imageVector = Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.common_share))
                            }
                        }
                        FilledIconButton(
                            onClick = { if (isLast) onDismiss() else goToSlide(pagerState.currentPage + 1) },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = currentColors.accent,
                                contentColor = currentColors.onAccent
                            ),
                            modifier = Modifier.size(width = 80.dp, height = 56.dp)
                        ) {
                            Icon(
                                imageVector = if (isLast) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(if (isLast) R.string.common_close else R.string.wrap_slide_next)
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
            periodLabel = periodLabel,
            onDismiss = { shareSlideTarget = null }
        )
    }
}
