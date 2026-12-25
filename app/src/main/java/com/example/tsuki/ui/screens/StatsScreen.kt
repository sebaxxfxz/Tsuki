package com.example.tsuki.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.StatsPeriod
import com.example.tsuki.data.local.StatsSnapshot
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.WrappedGranularity
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.ui.components.m3FadeThrough
import com.example.tsuki.ui.stats.StatsActivitySection
import com.example.tsuki.ui.stats.StatsDiscoveriesCard
import com.example.tsuki.ui.stats.StatsEmptyCard
import com.example.tsuki.ui.stats.StatsErrorCard
import com.example.tsuki.ui.stats.StatsHeroCard
import com.example.tsuki.ui.stats.StatsPeriodSelector
import com.example.tsuki.ui.stats.StatsPersonalityCard
import com.example.tsuki.ui.stats.StatsRankingsSection
import com.example.tsuki.ui.stats.StatsShareDialog
import com.example.tsuki.ui.stats.StatsSkeleton
import com.example.tsuki.ui.stats.StatsWrappedCard
import com.example.tsuki.ui.stats.archetypeTitleRes
import com.example.tsuki.ui.stats.statsPeriodLabel
import com.example.tsuki.ui.wrapped.WrappedPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

internal fun shouldUseTwoColumnStatsLayout(maxWidthDp: Float): Boolean = maxWidthDp >= 840f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val historyManager = remember { com.example.tsuki.di.koinGet<WatchHistoryManager>() }
    val homePrefs = remember { HomePreferences(context) }
    val historyVersion by historyManager.historyVersion.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedPeriod by remember { mutableStateOf(StatsPeriod.DAYS_30) }
    var snapshot by remember { mutableStateOf<StatsSnapshot?>(null) }
    var lastGoodSnapshot by remember { mutableStateOf<StatsSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }

    var weeklyReport by remember { mutableStateOf<WrappedPeriodReport?>(null) }
    var monthlyReport by remember { mutableStateOf<WrappedPeriodReport?>(null) }
    var activeWrapped by remember { mutableStateOf<WrappedPeriodReport?>(null) }

    val weeklyPendingFlow = remember(homePrefs, weeklyReport?.periodStartMs) {
        val ws = weeklyReport?.periodStartMs
        if (ws != null) homePrefs.pendingWrappedWeek(ws) else flowOf(false)
    }
    val weeklyIsNew by weeklyPendingFlow.collectAsStateWithLifecycle(initialValue = false)

    val monthlyPendingFlow = remember(homePrefs, monthlyReport?.periodStartMs) {
        val ms = monthlyReport?.periodStartMs
        if (ms != null) homePrefs.pendingWrappedMonth(ms) else flowOf(false)
    }
    val monthlyIsNew by monthlyPendingFlow.collectAsStateWithLifecycle(initialValue = false)

    fun openWrapped(report: WrappedPeriodReport?) {
        if (report == null) return
        activeWrapped = report
        scope.launch(Dispatchers.IO) {
            if (report.granularity == WrappedGranularity.MONTHLY) {
                homePrefs.markWrappedMonthOpened(report.periodStartMs)
            } else {
                homePrefs.markWrappedOpened(report.periodStartMs)
            }
        }
    }

    val wrappedEnabled by homePrefs.wrappedEnabled.collectAsStateWithLifecycle(initialValue = true)
    var showShareDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(selectedPeriod, historyVersion, reloadTick) {
        isLoading = true
        loadError = false
        try {
            val loaded = historyManager.getStatsSnapshot(selectedPeriod)
            snapshot = loaded
            lastGoodSnapshot = loaded
            loadError = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadError = true
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(historyVersion, reloadTick) {
        runCatching {
            weeklyReport = historyManager.getWeeklyWrappedReport(inProgress = false)
                ?: historyManager.getWeeklyWrappedReport(inProgress = true)
            monthlyReport = historyManager.getMonthlyWrappedReport(inProgress = false)
                ?: historyManager.getMonthlyWrappedReport(inProgress = true)
        }
    }

    val activeSnapshot = snapshot ?: lastGoodSnapshot
    val canShare = (activeSnapshot?.totals?.totalPlays ?: 0) > 0

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.headlineMediumEmphasized
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                },
                actions = {
                    if (canShare) {
                        IconButton(onClick = { showShareDialog = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.stats_share)
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.stats_more_options)
                            )
                        }
                        if (showOverflowMenu) {
                            com.example.tsuki.ui.components.TsukiActionSheet(
                                title = stringResource(R.string.stats_more_options),
                                actions = listOf(
                                    com.example.tsuki.ui.components.TsukiSheetAction(
                                        label = stringResource(R.string.stats_clear_action),
                                        icon = Icons.Rounded.DeleteOutline,
                                        destructive = true,
                                        onClick = { showClearConfirm = true }
                                    )
                                ),
                                onDismiss = { showOverflowMenu = false }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                modifier = Modifier.statusBarsPadding()
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpanded = shouldUseTwoColumnStatsLayout(maxWidth.value)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 56.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                stickyHeader(key = "sticky_period_selector") {
                    StatsPeriodSelector(
                        selected = selectedPeriod,
                        onSelect = { selectedPeriod = it }
                    )
                }

                if (loadError) {
                    item(key = "error_banner") {
                        StatsErrorCard(
                            onRetry = { reloadTick += 1 },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (isLoading && activeSnapshot == null) {
                    item(key = "skeleton") {
                        StatsSkeleton(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                } else if (activeSnapshot != null) {
                    item(key = "stats_body") {
                        AnimatedContent(
                            targetState = activeSnapshot,
                            transitionSpec = { m3FadeThrough() },
                            label = "StatsPeriodContent"
                        ) { data ->
                            val isEmptyPeriod = data.totals.totalPlays == 0 && data.totals.totalTimeListenedMs == 0L
                            val isGlobalEmpty = isEmptyPeriod && data.dailyActivity.isEmpty()

                            if (isEmptyPeriod) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    StatsHeroCard(snapshot = data)
                                    StatsEmptyCard(isGlobalEmpty = isGlobalEmpty)
                                    if (!isGlobalEmpty) {
                                        StatsActivitySection(
                                            dailyActivity = data.dailyActivity,
                                            streaks = data.streaks
                                        )
                                    }
                                }
                            } else if (isExpanded) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(24.dp)
                                    ) {
                                        StatsHeroCard(snapshot = data)
                                        StatsActivitySection(
                                            dailyActivity = data.dailyActivity,
                                            streaks = data.streaks
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(24.dp)
                                    ) {
                                        StatsWrappedCard(
                                            enabled = wrappedEnabled,
                                            onEnabledChange = { scope.launch { homePrefs.setWrappedEnabled(it) } },
                                            weeklyReport = weeklyReport,
                                            monthlyReport = monthlyReport,
                                            weeklyIsNew = weeklyIsNew,
                                            monthlyIsNew = monthlyIsNew,
                                            onOpenWeekly = { openWrapped(weeklyReport) },
                                            onOpenMonthly = { openWrapped(monthlyReport) }
                                        )
                                        StatsRankingsSection(
                                            topSongs = data.topSongs,
                                            topArtists = data.topArtists,
                                            topAlbums = data.topAlbums,
                                            firstAlbumEventMs = data.firstAlbumEventMs
                                        )
                                        StatsDiscoveriesCard(discoveries = data.discoveries)
                                        data.personality?.let { personality ->
                                            StatsPersonalityCard(personality = personality)
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    StatsHeroCard(snapshot = data)
                                    StatsWrappedCard(
                                        enabled = wrappedEnabled,
                                        onEnabledChange = { scope.launch { homePrefs.setWrappedEnabled(it) } },
                                        weeklyReport = weeklyReport,
                                        monthlyReport = monthlyReport,
                                        weeklyIsNew = weeklyIsNew,
                                        monthlyIsNew = monthlyIsNew,
                                        onOpenWeekly = { openWrapped(weeklyReport) },
                                        onOpenMonthly = { openWrapped(monthlyReport) }
                                    )
                                    StatsActivitySection(
                                        dailyActivity = data.dailyActivity,
                                        streaks = data.streaks
                                    )
                                    StatsRankingsSection(
                                        topSongs = data.topSongs,
                                        topArtists = data.topArtists,
                                        topAlbums = data.topAlbums,
                                        firstAlbumEventMs = data.firstAlbumEventMs
                                    )
                                    StatsDiscoveriesCard(discoveries = data.discoveries)
                                    data.personality?.let { personality ->
                                        StatsPersonalityCard(personality = personality)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        val clearedMsg = stringResource(R.string.stats_clear_done)
        com.example.tsuki.ui.components.TsukiConfirmSheet(
            title = stringResource(R.string.stats_clear_title),
            message = stringResource(R.string.stats_clear_message),
            confirmLabel = stringResource(R.string.stats_clear_action),
            cancelLabel = stringResource(R.string.common_cancel),
            destructive = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                scope.launch {
                    historyManager.clearStats()
                    snapshot = null
                    lastGoodSnapshot = null
                    weeklyReport = null
                    monthlyReport = null
                    snackbarHostState.showSnackbar(clearedMsg)
                }
            }
        )
    }

    if (showShareDialog && activeSnapshot != null) {
        val periodLabel = statsPeriodLabel(activeSnapshot.period)
        val archetypeTitle = activeSnapshot.personality?.let { stringResource(archetypeTitleRes(it.archetype)) }
        StatsShareDialog(
            snapshot = activeSnapshot,
            periodLabel = periodLabel,
            archetypeTitle = archetypeTitle,
            onDismiss = { showShareDialog = false }
        )
    }

    activeWrapped?.let { report ->
        WrappedPlayer(
            report = report,
            onDismiss = { activeWrapped = null }
        )
    }
}
