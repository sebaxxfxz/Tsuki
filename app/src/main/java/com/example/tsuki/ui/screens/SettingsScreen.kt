package com.example.tsuki.ui.screens

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tune
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.backup.BackupExportFormat
import com.example.tsuki.data.backup.BackupExportOptions
import com.example.tsuki.data.backup.ImportSummary
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.TsukiConfirmSheet
import com.example.tsuki.ui.viewmodels.SettingsBackupEvent
import com.example.tsuki.ui.viewmodels.SettingsImportState
import com.example.tsuki.ui.viewmodels.SettingsSearchMatcher
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

enum class SettingsCategory(
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: ImageVector,
    val cluster: Int
) {
    AUDIO(R.string.set_sec_audio, R.string.set_sec_audio_sub, Icons.Rounded.GraphicEq, 0),
    PLAYBACK(R.string.set_sec_playback, R.string.set_sec_playback_sub, Icons.AutoMirrored.Rounded.QueueMusic, 0),
    VIDEO(R.string.set_sec_video, R.string.set_sec_video_sub, Icons.Rounded.SmartDisplay, 0),
    APPEARANCE(R.string.set_sec_appearance, R.string.set_sec_appearance_sub, Icons.Rounded.Palette, 1),
    LYRICS(R.string.set_sec_lyrics, R.string.set_sec_lyrics_sub, Icons.Rounded.Lyrics, 1),
    ACCOUNTS(R.string.set_sec_accounts, R.string.set_sec_accounts_sub, Icons.Rounded.ManageAccounts, 2),
    STORAGE(R.string.set_sec_storage, R.string.set_sec_storage_sub, Icons.Rounded.Storage, 2),
    GENERAL(R.string.set_sec_general, R.string.set_sec_general_sub, Icons.Rounded.Tune, 2)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onImportSpotifyClick: () -> Unit,
    onDiscordClick: () -> Unit = {},
    onPersonalizationClick: () -> Unit,
    onStatsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val audioCacheUsedBytes by viewModel.audioCacheUsedBytes.collectAsStateWithLifecycle()
    val excludedFolders by viewModel.excludedFolders.collectAsStateWithLifecycle()
    val audioFolders by viewModel.audioFolders.collectAsStateWithLifecycle()
    val spotifyAuthState by viewModel.spotifyAuthState.collectAsStateWithLifecycle()
    val discordSettings by viewModel.discordSettings.collectAsStateWithLifecycle()
    var currentCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showPlayerCustomizationScreen by remember { mutableStateOf(false) }
    var showLicensesScreen by remember { mutableStateOf(false) }

    if (showPlayerCustomizationScreen) {
        PlayerCustomizationScreen(
            state = state,
            viewModel = viewModel,
            onBack = { showPlayerCustomizationScreen = false }
        )
        return
    }

    if (showLicensesScreen) {
        OpenSourceLicensesScreen(
            onBack = { showLicensesScreen = false }
        )
        return
    }

    LaunchedEffect(showFolderDialog) {
        if (showFolderDialog) viewModel.loadAudioFolders()
    }

    val audioCacheUsedMb = audioCacheUsedBytes / (1024L * 1024L)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.backupEvents.collect { event ->
            val msg = when (event) {
                SettingsBackupEvent.ExportSuccess -> context.getString(R.string.set_backup_ok)
                SettingsBackupEvent.ExportFailure -> context.getString(R.string.set_backup_export_fail)
                SettingsBackupEvent.ImportFailure -> context.getString(R.string.set_backup_import_fail)
                is SettingsBackupEvent.ImportSuccess -> {
                    val s = event.summary
                    val baseMsg = context.getString(
                        R.string.set_import_summary,
                        s.playlistsImported,
                        s.tracksImported,
                        s.favoritesImported,
                        s.watchHistoryImported,
                        s.recognitionsImported,
                        s.tagsImported
                    )
                    val extras = listOf(
                        R.string.set_import_play_events to s.playEventsImported,
                        R.string.set_export_opt_lyrics to s.lyricsImported,
                        R.string.set_export_opt_search to s.searchHistoryImported,
                        R.string.set_export_opt_subscriptions to s.subscriptionsImported
                    ).filter { it.second > 0 }.map { "${context.getString(it.first)}: ${it.second}" }
                    val settingsLabel = listOf(context.getString(R.string.set_export_opt_settings))
                        .filter { s.settingsImported }
                    (listOf(formatImportSnackbarMessage(baseMsg, s)) + extras + settingsLabel).joinToString(" · ")
                }
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val spotifySubtitle = if (spotifyAuthState.isConnected) {
        stringResource(R.string.set_integration_spotify_connected, spotifyAuthState.displayName.ifBlank { "Spotify" })
    } else {
        stringResource(R.string.set_integration_spotify_sub)
    }
    val discordSubtitle = when {
        discordSettings.isConnected && discordSettings.enabled -> stringResource(
            R.string.set_integration_discord_connected,
            discordSettings.displayName.ifBlank { discordSettings.username }.ifBlank { "Discord" }
        )
        discordSettings.isConnected -> stringResource(
            R.string.set_integration_discord_paused,
            discordSettings.displayName.ifBlank { discordSettings.username }.ifBlank { "Discord" }
        )
        else -> stringResource(R.string.set_integration_discord_sub)
    }

    fun showSnack(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showExportFormatDialog by remember { mutableStateOf(false) }
    var exportDialogStep by remember { mutableStateOf(0) }
    var selectedExportFormat by remember { mutableStateOf(BackupExportFormat.TSUKI_UNIVERSAL_ZIP) }
    var exportOptions by remember { mutableStateOf(BackupExportOptions()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri, selectedExportFormat, exportOptions)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.inspectBackup(uri)
    }

    val backupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.setAutoBackupFolder(uri)
    }

    val importState by viewModel.importState.collectAsStateWithLifecycle()
    when (val current = importState) {
        null -> Unit
        SettingsImportState.Reading -> SettingsImportProgressDialog(stringResource(R.string.set_import_reading))
        SettingsImportState.Importing -> SettingsImportProgressDialog(stringResource(R.string.set_import_running))
        is SettingsImportState.Ready -> SettingsImportPreviewDialog(
            preview = current.preview,
            onDismiss = viewModel::dismissImport,
            onConfirm = viewModel::importBackup
        )
    }

    if (showExportFormatDialog) {
        SettingsExportBottomSheet(
            step = exportDialogStep,
            selectedFormat = selectedExportFormat,
            exportOptions = exportOptions,
            onDismiss = {
                showExportFormatDialog = false
                exportDialogStep = 0
            },
            onSelectFormat = { fmt ->
                selectedExportFormat = fmt
                exportOptions = BackupExportOptions()
                exportDialogStep = 1
            },
            onOptionsChange = { exportOptions = it },
            onBackStep = { exportDialogStep = 0 },
            onConfirmExport = { fileName ->
                showExportFormatDialog = false
                exportDialogStep = 0
                exportLauncher.launch(fileName)
            }
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(currentCategory) {
        scrollBehavior.state.heightOffset = 0f
        scrollBehavior.state.contentOffset = 0f
    }

    BackHandler {
        if (currentCategory != null) currentCategory = null else onBack()
    }

    val sections = settingsSections(
        state = state,
        viewModel = viewModel,
        audioCacheUsedMb = audioCacheUsedMb,
        excludedFoldersCount = excludedFolders.size,
        spotifySubtitle = spotifySubtitle,
        discordSubtitle = discordSubtitle,
        actions = SettingsActions(
            onPersonalization = onPersonalizationClick,
            onPlayerCustomization = { showPlayerCustomizationScreen = true },
            onFolders = { showFolderDialog = true },
            onSpotify = onImportSpotifyClick,
            onDiscord = onDiscordClick,
            onStats = onStatsClick,
            onLicenses = { showLicensesScreen = true },
            onClearCache = { showClearCacheConfirm = true },
            onClearHistory = { showClearHistoryConfirm = true },
            onExport = { showExportFormatDialog = true },
            onBackupFolder = { backupFolderLauncher.launch(null) },
            onImport = {
                importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "application/json", "*/*"))
            }
        )
    )

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(currentCategory?.titleRes ?: R.string.set_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = {
                    Text(
                        text = stringResource(currentCategory?.subtitleRes ?: R.string.set_hub_subtitle),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (currentCategory != null) currentCategory = null else onBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            AnimatedContent(
                targetState = currentCategory,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(animationSpec = M3MotionTokens.spatialDefault()) { width -> width / 3 } + fadeIn(animationSpec = M3MotionTokens.effectsDefault())).togetherWith(
                            slideOutHorizontally(animationSpec = M3MotionTokens.spatialDefault()) { width -> -width / 3 } + fadeOut(animationSpec = M3MotionTokens.effectsDefault())
                        )
                    } else {
                        (slideInHorizontally(animationSpec = M3MotionTokens.spatialDefault()) { width -> -width / 3 } + fadeIn(animationSpec = M3MotionTokens.effectsDefault())).togetherWith(
                            slideOutHorizontally(animationSpec = M3MotionTokens.spatialDefault()) { width -> width / 3 } + fadeOut(animationSpec = M3MotionTokens.effectsDefault())
                        )
                    }
                },
                label = "SettingsScreenNavigation"
            ) { targetCat ->
                if (targetCat == null) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.set_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.common_clear)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        if (searchQuery.isNotBlank()) {
                            SearchResultsList(query = searchQuery, sections = sections)
                        } else {
                            SettingsHub(onOpen = { currentCategory = it })
                        }
                    }
                } else {
                    SettingsCategoryContent(category = targetCat, sections = sections)
                }
            }
        }

        if (showClearCacheConfirm) {
            TsukiConfirmSheet(
                title = stringResource(R.string.set_clear_cache_title),
                message = stringResource(R.string.set_clear_cache_confirm),
                confirmLabel = stringResource(R.string.set_clear),
                cancelLabel = stringResource(R.string.common_cancel),
                destructive = true,
                onDismiss = { showClearCacheConfirm = false },
                onConfirm = {
                    showClearCacheConfirm = false
                    viewModel.clearAudioCache()
                    showSnack(context.getString(R.string.set_cache_cleared))
                }
            )
        }

        if (showClearHistoryConfirm) {
            TsukiConfirmSheet(
                title = stringResource(R.string.set_clear_history_title),
                message = stringResource(R.string.set_clear_history_confirm),
                confirmLabel = stringResource(R.string.set_delete),
                cancelLabel = stringResource(R.string.common_cancel),
                destructive = true,
                onDismiss = { showClearHistoryConfirm = false },
                onConfirm = {
                    showClearHistoryConfirm = false
                    viewModel.clearWatchHistory { count ->
                        showSnack(context.getString(R.string.set_history_cleared, count))
                    }
                }
            )
        }

        if (showFolderDialog) {
            SettingsExcludedFoldersSheet(
                audioFolders = audioFolders,
                excludedFolders = excludedFolders,
                onToggleExcluded = { path, excluded -> viewModel.setFolderExcluded(path, excluded) },
                onDismiss = { showFolderDialog = false }
            )
        }
    }
}

@Composable
private fun SettingsHub(onOpen: (SettingsCategory) -> Unit) {
    val clusters = SettingsCategory.entries.groupBy { it.cluster }.values.toList()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(clusters, key = { it.first().name }) { categories ->
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                categories.forEachIndexed { index, category ->
                    val (badge, onBadge) = when (category.cluster) {
                        0 -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                        1 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    SegmentedListItem(
                        onClick = { onOpen(category) },
                        shapes = ListItemDefaults.segmentedShapes(index, categories.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        leadingContent = {
                            Box(
                                modifier = Modifier.size(48.dp).background(badge, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = category.icon, contentDescription = null, tint = onBadge)
                            }
                        },
                        supportingContent = { Text(stringResource(category.subtitleRes)) }
                    ) {
                        Text(
                            text = stringResource(category.titleRes),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }
}

internal fun formatImportSnackbarMessage(
    baseMessage: String,
    summary: ImportSummary
): String = baseMessage

@Composable
internal fun cacheSubtitle(sizeMb: Int, usedMb: Long): String {
    val sizeLabel = SettingsSearchMatcher.formatCacheLimitMb(sizeMb)
        ?: stringResource(R.string.set_cache_unlimited)
    val usedLabel = SettingsSearchMatcher.formatUsedCacheMb(usedMb)
    return stringResource(R.string.set_cache_subtitle, sizeLabel, usedLabel)
}
