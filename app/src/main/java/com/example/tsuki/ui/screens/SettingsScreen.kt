package com.example.tsuki.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tsuki.R
import com.example.tsuki.data.backup.BackupManager
import com.example.tsuki.data.backup.MergeMode
import com.example.tsuki.data.local.AppThemeMode
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.m3PressBounce
import com.example.tsuki.ui.components.settings.ActionPreference
import com.example.tsuki.ui.components.settings.ListPreference
import com.example.tsuki.ui.components.settings.SettingsGroup
import com.example.tsuki.ui.components.settings.SliderPreference
import com.example.tsuki.ui.components.settings.TogglePreference
import com.example.tsuki.ui.viewmodels.SettingsUiState
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import com.example.tsuki.util.AppLocale
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SettingsCategory(
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: ImageVector
) {
    PLAYBACK(R.string.set_group_playback, R.string.set_hub_sub_playback, Icons.Rounded.GraphicEq),
    APPEARANCE(R.string.set_group_appearance, R.string.set_hub_sub_appearance, Icons.Rounded.Palette),
    LIBRARY(R.string.set_group_library, R.string.set_hub_sub_library, Icons.Rounded.ManageAccounts),
    LYRICS(R.string.set_group_lyrics, R.string.set_hub_sub_lyrics, Icons.Rounded.Lyrics),
    INTEGRATIONS(R.string.set_group_integrations, R.string.set_hub_sub_integrations, Icons.Rounded.Extension),
    STORAGE(R.string.set_group_storage, R.string.set_hub_sub_storage, Icons.Rounded.Storage),
    ADVANCED(R.string.set_group_advanced, R.string.set_hub_sub_advanced, Icons.Rounded.Bolt)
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
    viewModel: SettingsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val audioCacheUsedBytes by viewModel.audioCacheUsedBytes.collectAsStateWithLifecycle()
    val excludedFolders by viewModel.excludedFolders.collectAsStateWithLifecycle()
    val audioFolders by viewModel.audioFolders.collectAsStateWithLifecycle()
    var currentCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showPlayerCustomizationScreen by remember { mutableStateOf(false) }

    if (showPlayerCustomizationScreen) {
        PlayerCustomizationScreen(
            state = state,
            viewModel = viewModel,
            onBack = { showPlayerCustomizationScreen = false }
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
    val spotifyAuthManager = remember { com.example.tsuki.spotify.SpotifyAuthManager(context) }
    val spotifyAuthState by spotifyAuthManager.authState.collectAsStateWithLifecycle(
        initialValue = com.example.tsuki.spotify.SpotifyAuthState()
    )
    val spotifySubtitle = if (spotifyAuthState.isConnected) {
        stringResource(
            R.string.set_integration_spotify_connected,
            spotifyAuthState.displayName.ifBlank { "Spotify" }
        )
    } else {
        stringResource(R.string.set_integration_spotify_sub)
    }
    val discordAuthStore = remember { com.example.tsuki.discord.DiscordAuthStore.getInstance(context) }
    val discordSettings by discordAuthStore.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.tsuki.discord.DiscordSettingsState()
    )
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
    var selectedExportFormat by remember { mutableStateOf(com.example.tsuki.data.backup.BackupExportFormat.TSUKI_UNIVERSAL_ZIP) }
    var exportOptions by remember { mutableStateOf(com.example.tsuki.data.backup.BackupExportOptions()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            val fmt = selectedExportFormat
            val opts = exportOptions
            scope.launch {
                val success = BackupManager.exportAll(context, uri, fmt, opts).isSuccess
                snackbarHostState.showSnackbar(if (success) context.getString(R.string.set_backup_ok) else context.getString(R.string.set_backup_export_fail))
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BackupManager.importAll(context, uri, MergeMode.MERGE).fold(
                    onSuccess = { summary ->
                        val baseMsg = context.getString(
                            R.string.set_import_summary,
                            summary.playlistsImported,
                            summary.tracksImported,
                            summary.favoritesImported,
                            summary.watchHistoryImported,
                            summary.recognitionsImported,
                            summary.tagsImported
                        )
                        snackbarHostState.showSnackbar(formatImportSnackbarMessage(baseMsg, summary))
                    },
                    onFailure = {
                        snackbarHostState.showSnackbar(context.getString(R.string.set_backup_import_fail))
                    }
                )
            }
        }
    }

    if (showExportFormatDialog) {
        val exportSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = {
                showExportFormatDialog = false
                exportDialogStep = 0
            },
            sheetState = exportSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (exportDialogStep == 0) {
                    Text(
                        text = stringResource(R.string.set_export_format_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ActionPreference(
                                title = stringResource(R.string.set_export_format_zip),
                                subtitle = stringResource(R.string.set_export_format_zip_sub),
                                icon = Icons.Rounded.Upload,
                                onClick = {
                                    selectedExportFormat = com.example.tsuki.data.backup.BackupExportFormat.TSUKI_UNIVERSAL_ZIP
                                    exportOptions = com.example.tsuki.data.backup.BackupExportOptions()
                                    exportDialogStep = 1
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = borderColor)
                            ActionPreference(
                                title = stringResource(R.string.set_export_format_json),
                                subtitle = stringResource(R.string.set_export_format_json_sub),
                                icon = Icons.Rounded.Upload,
                                onClick = {
                                    selectedExportFormat = com.example.tsuki.data.backup.BackupExportFormat.TSUKI_JSON
                                    exportOptions = com.example.tsuki.data.backup.BackupExportOptions()
                                    exportDialogStep = 1
                                }
                            )
                        }
                    }
                } else {
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
                    val optionRows = listOf(
                        Triple(stringResource(R.string.set_export_opt_playlists), exportOptions.playlists) { checked: Boolean -> exportOptions = exportOptions.copy(playlists = checked) },
                        Triple(stringResource(R.string.set_export_opt_favorites), exportOptions.favorites) { checked: Boolean -> exportOptions = exportOptions.copy(favorites = checked) },
                        Triple(stringResource(R.string.set_export_opt_history), exportOptions.history) { checked: Boolean -> exportOptions = exportOptions.copy(history = checked) },
                        Triple(stringResource(R.string.set_export_opt_lyrics), exportOptions.lyrics) { checked: Boolean -> exportOptions = exportOptions.copy(lyrics = checked) },
                        Triple(stringResource(R.string.set_export_opt_tags), exportOptions.tags) { checked: Boolean -> exportOptions = exportOptions.copy(tags = checked) },
                        Triple(stringResource(R.string.set_export_opt_recognitions), exportOptions.recognitions) { checked: Boolean -> exportOptions = exportOptions.copy(recognitions = checked) },
                        Triple(stringResource(R.string.set_export_opt_search), exportOptions.searchHistory) { checked: Boolean -> exportOptions = exportOptions.copy(searchHistory = checked) },
                        Triple(stringResource(R.string.set_export_opt_subscriptions), exportOptions.subscriptions) { checked: Boolean -> exportOptions = exportOptions.copy(subscriptions = checked) },
                        Triple(stringResource(R.string.set_export_opt_settings), exportOptions.settings) { checked: Boolean -> exportOptions = exportOptions.copy(settings = checked) },
                        Triple(stringResource(R.string.set_export_opt_credentials), exportOptions.credentials) { checked: Boolean -> exportOptions = exportOptions.copy(credentials = checked) }
                    )
                    Text(
                        text = stringResource(R.string.set_export_content_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                            items(optionRows) { (label, checked, onChange) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { onChange(!checked) }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = onChange
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    if (exportOptions.credentials) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = stringResource(R.string.set_export_credentials_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { exportDialogStep = 0 },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.common_back), fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            enabled = exportOptions.hasAnySelection,
                            onClick = {
                                showExportFormatDialog = false
                                exportDialogStep = 0
                                val ext = if (selectedExportFormat == com.example.tsuki.data.backup.BackupExportFormat.TSUKI_UNIVERSAL_ZIP) "zip" else "json"
                                exportLauncher.launch("tsuki-backup-$stamp.$ext")
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.set_export_confirm_btn), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(currentCategory) {
        scrollBehavior.state.heightOffset = 0f
        scrollBehavior.state.contentOffset = 0f
    }

    BackHandler {
        if (currentCategory != null) {
            currentCategory = null
        } else {
            onBack()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumTopAppBar(
                title = {
                    Text(
                        text = stringResource(currentCategory?.titleRes ?: R.string.set_title),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (currentCategory != null) {
                                currentCategory = null
                            } else {
                                onBack()
                            }
                        }
                    ) {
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        if (searchQuery.isNotBlank()) {
                            SearchResultsList(
                                query = searchQuery,
                                state = state,
                                viewModel = viewModel,
                                audioCacheUsedMb = audioCacheUsedMb,
                                excludedFoldersCount = excludedFolders.size,
                                context = context,
                                onPersonalizationClick = onPersonalizationClick,
                                onFolderClick = { showFolderDialog = true },
                                onImportSpotifyClick = onImportSpotifyClick,
                                spotifySubtitle = spotifySubtitle,
                                onDiscordClick = onDiscordClick,
                                discordSubtitle = discordSubtitle,
                                onStatsClick = onStatsClick,
                                onClearCacheClick = { showClearCacheConfirm = true },
                                onClearHistoryClick = { showClearHistoryConfirm = true },
                                onExportClick = {
                                    showExportFormatDialog = true
                                },
                                onImportClick = {
                                    importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "application/json", "*/*"))
                                },
                                onPlayerCustomizationClick = { showPlayerCustomizationScreen = true }
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(160.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                gridItems(SettingsCategory.entries, key = { it.name }) { category ->
                                    SettingsCategoryCard(
                                        category = category,
                                        onClick = { currentCategory = category }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (targetCat) {
                            SettingsCategory.PLAYBACK -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_audio_stream),
                                        icon = Icons.Rounded.GraphicEq,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.set_quality_title),
                                            subtitle = stringResource(R.string.set_quality_sub),
                                            icon = Icons.Rounded.Speed,
                                            selectedValue = state.audioQuality,
                                            entries = listOf(
                                                stringResource(R.string.set_quality_auto) to PlayerPreferences.AUDIO_QUALITY_AUTO,
                                                stringResource(R.string.set_quality_high) to PlayerPreferences.AUDIO_QUALITY_HIGH,
                                                stringResource(R.string.set_quality_medium) to PlayerPreferences.AUDIO_QUALITY_MEDIUM,
                                                stringResource(R.string.set_quality_low) to PlayerPreferences.AUDIO_QUALITY_LOW
                                            ),
                                            onValueChange = { viewModel.setAudioQuality(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_datasaver_title),
                                            subtitle = stringResource(R.string.set_datasaver_sub),
                                            icon = Icons.Rounded.DataSaverOn,
                                            checked = state.dataSaver,
                                            onCheckedChange = { viewModel.setDataSaver(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.tsuki_player_art_transition_title),
                                            subtitle = stringResource(R.string.tsuki_player_art_transition_sub),
                                            icon = Icons.Rounded.Animation,
                                            checked = state.playerCustomization.artworkTransitionEnabled,
                                            onCheckedChange = { viewModel.setPlayerArtworkTransitionEnabled(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_gapless_title),
                                            subtitle = stringResource(R.string.set_gapless_sub),
                                            icon = Icons.AutoMirrored.Rounded.MergeType,
                                            checked = state.crossfadeGapless,
                                            onCheckedChange = { viewModel.setCrossfadeGapless(it) },
                                            enabled = state.crossfadeEnabled
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_video),
                                        icon = Icons.Rounded.SmartDisplay,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.set_video_resolution_title),
                                            subtitle = stringResource(R.string.set_video_resolution_sub),
                                            icon = Icons.Rounded.HighQuality,
                                            selectedValue = state.defaultVideoQuality,
                                            entries = listOf(
                                                stringResource(R.string.set_video_quality_auto) to PlayerPreferences.VIDEO_QUALITY_AUTO,
                                                "2160p (4K)" to "2160p",
                                                "1440p (2K)" to "1440p",
                                                "1080p (FHD)" to "1080p",
                                                "720p (HD)" to "720p",
                                                "480p" to "480p",
                                                "360p" to "360p",
                                                "240p" to "240p",
                                                "144p" to "144p"
                                            ),
                                            onValueChange = { viewModel.setDefaultVideoQuality(it) }
                                        )
                                        ListPreference(
                                            title = stringResource(R.string.set_video_audio_lang_title),
                                            subtitle = stringResource(R.string.set_video_audio_lang_sub),
                                            icon = Icons.Rounded.Translate,
                                            selectedValue = state.preferredVideoAudioLanguage,
                                            entries = listOf(
                                                stringResource(R.string.set_video_audio_lang_original) to PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL,
                                                stringResource(R.string.set_video_audio_lang_device) to PlayerPreferences.VIDEO_AUDIO_LANG_DEVICE,
                                                "Español (Latinoamérica)" to "es-419",
                                                "Español (España)" to "es-es",
                                                "English" to "en",
                                                "Português (Brasil)" to "pt-br",
                                                "Français" to "fr",
                                                "Deutsch" to "de",
                                                "日本語" to "ja",
                                                "한국어" to "ko"
                                            ),
                                            onValueChange = { viewModel.setPreferredVideoAudioLanguage(it) }
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_playback_behavior),
                                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                        modifier = Modifier
                                    ) {
                                        TogglePreference(
                                            title = stringResource(R.string.set_autoqueue_title),
                                            subtitle = stringResource(R.string.set_autoqueue_sub),
                                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                            checked = state.autoQueueEnabled,
                                            onCheckedChange = { viewModel.setAutoQueueEnabled(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_seekextra_title),
                                            subtitle = stringResource(R.string.set_seekextra_sub),
                                            icon = Icons.Rounded.FastForward,
                                            checked = state.seekExtraSeconds,
                                            onCheckedChange = { viewModel.setSeekExtraSeconds(it) }
                                        )
                                        ListPreference(
                                            title = stringResource(R.string.set_reco_source_title),
                                            subtitle = stringResource(R.string.set_reco_source_sub),
                                            icon = Icons.Rounded.Tune,
                                            selectedValue = state.recoSource,
                                            entries = listOf(
                                                stringResource(R.string.set_reco_option_youtube) to PlayerPreferences.RECO_SOURCE_YOUTUBE,
                                                stringResource(R.string.set_reco_option_tsuki) to PlayerPreferences.RECO_SOURCE_TSUKI,
                                                stringResource(R.string.set_reco_option_mixed) to PlayerPreferences.RECO_SOURCE_MIXED
                                            ),
                                            onValueChange = { viewModel.setRecoSource(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_musiconly_title),
                                            subtitle = stringResource(R.string.set_musiconly_sub),
                                            icon = Icons.Rounded.MusicNote,
                                            checked = state.musicOnly,
                                            onCheckedChange = { viewModel.setMusicOnly(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_private_title),
                                            subtitle = stringResource(R.string.set_private_sub),
                                            icon = Icons.Rounded.VisibilityOff,
                                            checked = state.privateMode,
                                            onCheckedChange = { viewModel.setPrivateMode(it) }
                                        )
                                    }
                                }
                            }
                            SettingsCategory.APPEARANCE -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_theme_colors),
                                        icon = Icons.Rounded.Palette,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.set_dark_title),
                                            subtitle = stringResource(R.string.set_dark_sub),
                                            icon = Icons.Rounded.DarkMode,
                                            selectedValue = state.darkModeSetting.name,
                                            entries = listOf(
                                                stringResource(R.string.lang_app_system) to "SYSTEM",
                                                stringResource(R.string.set_theme_light) to "LIGHT",
                                                stringResource(R.string.set_theme_dark) to "DARK"
                                            ),
                                            onValueChange = { viewModel.setDarkMode(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_pureblack_title),
                                            subtitle = stringResource(R.string.set_pureblack_sub),
                                            icon = Icons.Rounded.Contrast,
                                            checked = state.pureBlack,
                                            onCheckedChange = { viewModel.setPureBlack(it) }
                                        )
                                        ListPreference(
                                            title = stringResource(R.string.set_theme_palette_title),
                                            subtitle = stringResource(R.string.set_theme_palette_sub),
                                            icon = Icons.Rounded.Palette,
                                            selectedValue = if (state.accentColor == AppearancePreferences.ACCENT_AUTO) state.appThemeMode.name else state.accentColor,
                                            entries = listOf(
                                                stringResource(R.string.set_dyn_wallpaper) to "SYSTEM",
                                                stringResource(R.string.set_dyn_artwork) to "ARTWORK"
                                            ) + AppearancePreferences.ACCENT_CHOICES.filter { it.second != AppearancePreferences.ACCENT_AUTO },
                                            onValueChange = { value ->
                                                when (value) {
                                                    "SYSTEM", "ARTWORK" -> {
                                                        viewModel.setAccentColor(AppearancePreferences.ACCENT_AUTO)
                                                        viewModel.setAppThemeMode(if (value == "ARTWORK") AppThemeMode.ARTWORK else AppThemeMode.SYSTEM)
                                                    }
                                                    else -> viewModel.setAccentColor(value)
                                                }
                                            }
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_layout_style),
                                        icon = Icons.Rounded.LinearScale,
                                        modifier = Modifier
                                    ) {
                                        SliderPreference(
                                            title = stringResource(R.string.set_corners_title),
                                            subtitle = stringResource(R.string.set_corners_sub),
                                            value = state.thumbCornerDp,
                                            onValueChange = { viewModel.setThumbCornerDp(it) },
                                            valueRange = AppearancePreferences.THUMB_CORNER_MIN..AppearancePreferences.THUMB_CORNER_MAX,
                                            valueFormatter = { String.format(Locale.US, "%.0f dp", it) }
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.set_personal_title),
                                            subtitle = stringResource(R.string.set_personal_sub),
                                            icon = Icons.Rounded.Tune,
                                            onClick = onPersonalizationClick
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.tsuki_player_custom_title),
                                            subtitle = stringResource(R.string.tsuki_player_custom_sub),
                                            icon = Icons.Rounded.Tune,
                                            onClick = { showPlayerCustomizationScreen = true }
                                        )
                                    }
                                }
                                item {
                                    val activity = context as? android.app.Activity
                                    val maxHz = remember(activity) { activity?.let { com.example.tsuki.util.DisplayRefreshRateManager.getMaxHardwareRefreshRate(it).toInt() } ?: 60 }
                                    val currentHz = remember(activity, state.refreshRateMode) { activity?.let { com.example.tsuki.util.DisplayRefreshRateManager.getCurrentRefreshRate(it).toInt() } ?: 60 }
                                    val isThrottled = remember(activity, state.refreshRateMode) {
                                        if (activity != null && state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.MAX) {
                                            com.example.tsuki.util.DisplayRefreshRateManager.isSystemThrottling(activity)
                                        } else false
                                    }
                                    val isSaverBlocked = remember(activity, state.refreshRateMode) {
                                        if (activity != null && state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.SAVER_60) {
                                            com.example.tsuki.util.DisplayRefreshRateManager.isSaverCapBlocked(activity)
                                        } else false
                                    }
                                    val isXiaomiDevice = remember { com.example.tsuki.util.DisplayRefreshRateManager.isXiaomiFamily() }
                                    val canWriteSystem = remember(activity, state.refreshRateMode) {
                                        if (activity != null) com.example.tsuki.util.DisplayRefreshRateManager.canWriteSystemSettings(activity) else false
                                    }
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_motion),
                                        icon = Icons.Rounded.Speed,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.set_refresh_rate_title),
                                            subtitle = when {
                                                state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.MAX -> stringResource(R.string.set_refresh_rate_sub_active, currentHz, maxHz)
                                                state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.SAVER_60 -> stringResource(R.string.set_refresh_rate_sub_saver)
                                                else -> stringResource(R.string.set_refresh_rate_sub_system, currentHz)
                                            },
                                            icon = Icons.Rounded.Speed,
                                            selectedValue = state.refreshRateMode.name,
                                            entries = listOf(
                                                stringResource(R.string.set_refresh_rate_max, maxHz) to "MAX",
                                                stringResource(R.string.set_refresh_rate_system) to "SYSTEM",
                                                stringResource(R.string.set_refresh_rate_saver) to "SAVER_60"
                                            ),
                                            onValueChange = {
                                                val newMode = com.example.tsuki.data.local.RefreshRateMode.valueOf(it)
                                                viewModel.setRefreshRateMode(newMode)
                                                activity?.let { act -> com.example.tsuki.util.DisplayRefreshRateManager.applyRefreshRate(act, newMode) }
                                            }
                                        )
                                        if ((isThrottled || isSaverBlocked) && activity != null) {
                                            ActionPreference(
                                                title = stringResource(R.string.set_refresh_rate_throttled_title),
                                                subtitle = if (isSaverBlocked) stringResource(R.string.set_refresh_rate_saver_blocked_sub, currentHz) else stringResource(R.string.set_refresh_rate_throttled_sub, maxHz, currentHz),
                                                icon = Icons.Rounded.Bolt,
                                                onClick = { com.example.tsuki.util.DisplayRefreshRateManager.openDisplaySettings(activity) }
                                            )
                                        }
                                        if (activity != null && !isXiaomiDevice && !canWriteSystem && isThrottled) {
                                            ActionPreference(
                                                title = stringResource(R.string.set_refresh_rate_grant_title),
                                                subtitle = stringResource(R.string.set_refresh_rate_grant_sub),
                                                icon = Icons.Rounded.Tune,
                                                onClick = { com.example.tsuki.util.DisplayRefreshRateManager.openWriteSettings(activity) }
                                            )
                                        }
                                    }
                                }
                            }
                            SettingsCategory.LYRICS -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_lyrics_provider),
                                        icon = Icons.Rounded.Lyrics,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.set_provider_title),
                                            subtitle = stringResource(R.string.set_provider_sub, state.preferredLyricsProvider),
                                            icon = Icons.Rounded.Lyrics,
                                            selectedValue = state.preferredLyricsProvider,
                                            entries = state.availableLyricsProviders.map { it to it },
                                            onValueChange = { viewModel.setPreferredLyricsProvider(it) }
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_lyrics_display),
                                        icon = Icons.Rounded.Speed,
                                        modifier = Modifier
                                    ) {
                                        SliderPreference(
                                            title = stringResource(R.string.set_karaoke_size_title),
                                            subtitle = stringResource(R.string.set_karaoke_size_sub),
                                            value = state.lyricsTextSize.toFloat(),
                                            onValueChange = { viewModel.setLyricsTextSize(it.toInt()) },
                                            valueRange = PlayerPreferences.LYRICS_TEXT_SIZE_MIN.toFloat()..PlayerPreferences.LYRICS_TEXT_SIZE_MAX.toFloat(),
                                            valueFormatter = { "${it.toInt()} sp" }
                                        )
                                        SliderPreference(
                                            title = stringResource(R.string.set_lyrics_sync_title),
                                            subtitle = stringResource(R.string.set_lyrics_sync_sub),
                                            value = state.lyricsSyncOffsetMs.toFloat(),
                                            onValueChange = { viewModel.setLyricsSyncOffsetMs(it.toInt()) },
                                            valueRange = PlayerPreferences.LYRICS_SYNC_OFFSET_MIN.toFloat()..PlayerPreferences.LYRICS_SYNC_OFFSET_MAX.toFloat(),
                                            valueFormatter = { "%+d ms".format(it.toInt()) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_blur_title),
                                            subtitle = stringResource(R.string.set_blur_sub),
                                            icon = Icons.Rounded.BlurOn,
                                            checked = state.lyricsLineBlur,
                                            onCheckedChange = { viewModel.setLyricsLineBlur(it) }
                                        )
                                    }
                                }
                            }
                            SettingsCategory.LIBRARY -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_ytm_sync),
                                        icon = Icons.Rounded.Public,
                                        modifier = Modifier
                                    ) {
                                        TogglePreference(
                                            title = stringResource(R.string.set_sync_yt_title),
                                            subtitle = stringResource(R.string.set_sync_yt_sub),
                                            icon = Icons.Rounded.Public,
                                            checked = state.syncLikedEnabled,
                                            onCheckedChange = { viewModel.setSyncLikedEnabled(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_sync_pl_title),
                                            subtitle = stringResource(R.string.set_sync_pl_sub),
                                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                            checked = state.syncPlaylistsEnabled,
                                            onCheckedChange = { viewModel.setSyncPlaylistsEnabled(it) }
                                        )
                                        TogglePreference(
                                            title = stringResource(R.string.set_sync_hist_title),
                                            subtitle = stringResource(R.string.set_sync_hist_sub),
                                            icon = Icons.Rounded.Insights,
                                            checked = state.syncHistoryEnabled,
                                            onCheckedChange = { viewModel.setSyncHistoryEnabled(it) }
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_local_import),
                                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                        modifier = Modifier
                                    ) {
                                        ActionPreference(
                                            title = stringResource(R.string.set_folders_title),
                                            subtitle = stringResource(R.string.set_folders_sub, excludedFolders.size),
                                            icon = Icons.Rounded.FolderOff,
                                            onClick = { showFolderDialog = true }
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.set_import_pl_title),
                                            subtitle = stringResource(R.string.set_import_pl_sub),
                                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                            onClick = onImportSpotifyClick
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_group_region),
                                        icon = Icons.Rounded.Language,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.lang_app_title),
                                            selectedValue = state.appLocaleTag.ifEmpty { AppLocale.readStored(context) },
                                            icon = Icons.Rounded.Public,
                                            entries = listOf(
                                                stringResource(R.string.lang_app_system) to "",
                                                stringResource(R.string.lang_app_spanish) to AppLocale.SPANISH,
                                                stringResource(R.string.lang_app_english) to AppLocale.ENGLISH
                                            ),
                                            onValueChange = {
                                                viewModel.setAppLocale(it)
                                                (context as? android.app.Activity)?.let { activity ->
                                                    AppLocale.applyAndRecreate(activity, it)
                                                }
                                            }
                                        )
                                        ListPreference(
                                            title = stringResource(R.string.set_content_lang_title),
                                            subtitle = when (state.contentLanguageTag) {
                                                "es" -> "Español"
                                                "en" -> "English"
                                                "ja" -> "日本語"
                                                "pt" -> "Português"
                                                else -> state.contentLanguageTag
                                            },
                                            icon = Icons.Rounded.Language,
                                            selectedValue = state.contentLanguageTag,
                                            entries = listOf(
                                                "Español" to "es",
                                                "English" to "en",
                                                "日本語" to "ja",
                                                "Português" to "pt"
                                            ),
                                            onValueChange = { viewModel.setContentLanguage(it) }
                                        )
                                        ListPreference(
                                            title = stringResource(R.string.set_country_title),
                                            subtitle = state.contentCountry,
                                            icon = Icons.Rounded.Public,
                                            selectedValue = state.contentCountry,
                                            entries = listOf(
                                                "España (ES)" to "ES",
                                                "México (MX)" to "MX",
                                                "Estados Unidos (US)" to "US",
                                                "Argentina (AR)" to "AR",
                                                "Colombia (CO)" to "CO",
                                                "Chile (CL)" to "CL",
                                                "Japón (JP)" to "JP"
                                            ),
                                            onValueChange = { viewModel.setContentCountry(it) }
                                        )
                                    }
                                }
                            }
                            SettingsCategory.INTEGRATIONS -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_connected_services),
                                        icon = Icons.Rounded.Extension,
                                        modifier = Modifier
                                    ) {
                                        ActionPreference(
                                            title = stringResource(R.string.set_integration_spotify_title),
                                            subtitle = spotifySubtitle,
                                            icon = Icons.Rounded.MusicNote,
                                            onClick = onImportSpotifyClick
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.set_integration_discord_title),
                                            subtitle = discordSubtitle,
                                            icon = Icons.Rounded.Forum,
                                            onClick = onDiscordClick
                                        )
                                    }
                                }
                            }
                            SettingsCategory.STORAGE -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_cache_history),
                                        icon = Icons.Rounded.Storage,
                                        modifier = Modifier
                                    ) {
                                        ListPreference(
                                            title = stringResource(R.string.set_cache_title),
                                            subtitle = cacheSubtitle(state.cacheSizeMb, audioCacheUsedMb),
                                            icon = Icons.Rounded.Storage,
                                            selectedValue = state.cacheSizeMb.toString(),
                                            entries = listOf(
                                                "128 MB" to "128",
                                                "256 MB" to "256",
                                                "512 MB" to "512",
                                                "1 GB" to "1024",
                                                "2 GB" to "2048",
                                                stringResource(R.string.set_cache_unlimited) to "-1"
                                            ),
                                            onValueChange = { viewModel.setCacheSizeMb(it.toIntOrNull() ?: PlayerPreferences.CACHE_SIZE_DEFAULT_MB) }
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.set_clear_cache_title),
                                            subtitle = stringResource(R.string.set_clear_cache_sub),
                                            icon = Icons.Rounded.DeleteSweep,
                                            onClick = { showClearCacheConfirm = true }
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.set_clear_history_title),
                                            subtitle = stringResource(R.string.set_clear_history_sub),
                                            icon = Icons.Rounded.DeleteSweep,
                                            onClick = { showClearHistoryConfirm = true }
                                        )
                                    }
                                }
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_group_backup),
                                        icon = Icons.Rounded.Backup,
                                        modifier = Modifier
                                    ) {
                                        ActionPreference(
                                            title = stringResource(R.string.set_export_title),
                                            subtitle = stringResource(R.string.set_export_sub),
                                            icon = Icons.Rounded.Upload,
                                            onClick = { showExportFormatDialog = true }
                                        )
                                        ActionPreference(
                                            title = stringResource(R.string.set_import_title),
                                            subtitle = stringResource(R.string.set_import_sub),
                                            icon = Icons.Rounded.Download,
                                            onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "application/json", "*/*")) }
                                        )
                                    }
                                }
                            }
                            SettingsCategory.ADVANCED -> {
                                item {
                                    SettingsGroup(
                                        title = stringResource(R.string.set_subgroup_tools_features),
                                        icon = Icons.Rounded.Bolt,
                                        modifier = Modifier
                                    ) {
                                        ActionPreference(
                                            title = stringResource(R.string.set_tool_stats),
                                            subtitle = stringResource(R.string.set_tool_stats_sub),
                                            icon = Icons.Rounded.Insights,
                                            onClick = onStatsClick
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showClearCacheConfirm) {
            com.example.tsuki.ui.components.TsukiConfirmSheet(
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
            com.example.tsuki.ui.components.TsukiConfirmSheet(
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
            val folderSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showFolderDialog = false },
                sheetState = folderSheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.set_folders_exclude_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (audioFolders.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                stringResource(R.string.set_folders_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
                        ) {
                            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                                items(audioFolders, key = { it.path }) { folder ->
                                    val isExcluded = folder.path in excludedFolders
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setFolderExcluded(folder.path, !isExcluded) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Checkbox(
                                            checked = isExcluded,
                                            onCheckedChange = { viewModel.setFolderExcluded(folder.path, it) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                folder.path.substringAfterLast('/'),
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                folder.path,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            "${folder.trackCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { showFolderDialog = false },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.set_done), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }


    }
}

@Composable
private fun SettingsCategoryCard(
    category: SettingsCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeShape = when (category) {
        SettingsCategory.PLAYBACK -> CircleShape
        SettingsCategory.APPEARANCE -> RoundedCornerShape(topStart = 20.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 20.dp)
        SettingsCategory.LIBRARY -> RoundedCornerShape(16.dp)
        SettingsCategory.LYRICS -> RoundedCornerShape(topStart = 10.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 10.dp)
        SettingsCategory.INTEGRATIONS -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 10.dp, bottomEnd = 22.dp)
        SettingsCategory.STORAGE -> RoundedCornerShape(14.dp)
        SettingsCategory.ADVANCED -> RoundedCornerShape(topStart = 22.dp, topEnd = 10.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
    }
    val (badgeBg, badgeTint) = when (category) {
        SettingsCategory.PLAYBACK -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        SettingsCategory.APPEARANCE, SettingsCategory.INTEGRATIONS -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 148.dp)
            .semantics { role = Role.Button }
            .m3PressBounce(targetScale = 0.97f, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(badgeShape)
                        .background(color = badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(14.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column {
                Text(
                    text = stringResource(category.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(category.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchResultsList(
    query: String,
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    audioCacheUsedMb: Long,
    excludedFoldersCount: Int,
    context: android.content.Context,
    onPersonalizationClick: () -> Unit,
    onFolderClick: () -> Unit,
    onImportSpotifyClick: () -> Unit,
    spotifySubtitle: String,
    onDiscordClick: () -> Unit,
    discordSubtitle: String,
    onStatsClick: () -> Unit,
    onClearCacheClick: () -> Unit,
    onClearHistoryClick: () -> Unit,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onPlayerCustomizationClick: () -> Unit = {}
) {
    fun match(title: String, subtitle: String? = null): Boolean {
        val q = query.trim()
        return title.contains(q, ignoreCase = true) || (subtitle != null && subtitle.contains(q, ignoreCase = true))
    }

    val p1 = match(stringResource(R.string.set_quality_title), stringResource(R.string.set_quality_sub))
    val p2 = match(stringResource(R.string.set_datasaver_title), stringResource(R.string.set_datasaver_sub))
    val p5 = match(stringResource(R.string.set_gapless_title), stringResource(R.string.set_gapless_sub))
    val p7 = match(stringResource(R.string.set_autoqueue_title), stringResource(R.string.set_autoqueue_sub))
    val p8 = match(stringResource(R.string.set_seekextra_title), stringResource(R.string.set_seekextra_sub))
    val p10 = match(stringResource(R.string.set_private_title), stringResource(R.string.set_private_sub))
    val p11 = match(stringResource(R.string.set_musiconly_title), stringResource(R.string.set_musiconly_sub))
    val rec1 = match(stringResource(R.string.set_reco_source_title), stringResource(R.string.set_reco_source_sub))
    val v1 = match(stringResource(R.string.set_video_resolution_title), stringResource(R.string.set_video_resolution_sub))
    val v2 = match(stringResource(R.string.set_video_audio_lang_title), stringResource(R.string.set_video_audio_lang_sub))
    val showPlaybackGroup = p1 || p2 || p5 || p7 || p8 || p10 || p11 || rec1 || v1 || v2

    val a1 = match(stringResource(R.string.set_dark_title), stringResource(R.string.set_dark_sub))
    val a2 = match(stringResource(R.string.set_pureblack_title), stringResource(R.string.set_pureblack_sub))
    val a3 = match(stringResource(R.string.set_theme_palette_title), stringResource(R.string.set_theme_palette_sub))
    val a4 = match(stringResource(R.string.set_corners_title), stringResource(R.string.set_corners_sub))
    val a5 = match(stringResource(R.string.set_bar_title), stringResource(R.string.set_bar_sub))
    val a6 = match(stringResource(R.string.set_personal_title), stringResource(R.string.set_personal_sub))
    val a8 = match(stringResource(R.string.set_refresh_rate_title), stringResource(R.string.set_refresh_rate_sub_active, 120, 120))
    val a9 = match(stringResource(R.string.tsuki_now_playing_style_title), stringResource(R.string.tsuki_now_playing_style_sub))
    val a11 = match(stringResource(R.string.tsuki_player_bg_style_title), stringResource(R.string.tsuki_player_bg_style_sub))
    val a12 = match(stringResource(R.string.tsuki_player_custom_title), stringResource(R.string.tsuki_player_custom_sub)) ||
        match("caratula inmersiva volumen botones", "esquinas animada ondulada wavy preset utilidades")
    val showAppearanceGroup = a1 || a2 || a3 || a4 || a5 || a6 || a8 || a9 || a11 || a12

    val l1 = match(stringResource(R.string.set_provider_title), stringResource(R.string.set_provider_sub, ""))
    val l2 = match(stringResource(R.string.set_karaoke_size_title), stringResource(R.string.set_karaoke_size_sub))
    val l3 = match(stringResource(R.string.set_lyrics_sync_title), stringResource(R.string.set_lyrics_sync_sub))
    val l4 = match(stringResource(R.string.set_blur_title), stringResource(R.string.set_blur_sub))
    val showLyricsGroup = l1 || l2 || l3 || l4

    val b0 = match(stringResource(R.string.set_integration_spotify_title), stringResource(R.string.set_integration_spotify_sub)) ||
        match("spotify integraciones conectar cuenta")
    val b0b = match(stringResource(R.string.set_integration_discord_title), stringResource(R.string.set_integration_discord_sub)) ||
        match("discord rich presence integraciones")
    val showIntegrationsGroup = b0 || b0b

    val b1 = match(stringResource(R.string.set_sync_yt_title), stringResource(R.string.set_sync_yt_sub))
    val b2 = match(stringResource(R.string.set_sync_pl_title), stringResource(R.string.set_sync_pl_sub))
    val b3 = match(stringResource(R.string.set_sync_hist_title), stringResource(R.string.set_sync_hist_sub))
    val b4 = match(stringResource(R.string.set_folders_title), stringResource(R.string.set_folders_sub, excludedFoldersCount))
    val b5 = match(stringResource(R.string.set_import_pl_title), stringResource(R.string.set_import_pl_sub))
    val r0 = match(stringResource(R.string.lang_app_title))
    val r1 = match(stringResource(R.string.set_content_lang_title))
    val r2 = match(stringResource(R.string.set_country_title))
    val showLibraryGroup = b1 || b2 || b3 || b4 || b5 || r0 || r1 || r2

    val s1 = match(stringResource(R.string.set_cache_title))
    val s2 = match(stringResource(R.string.set_clear_cache_title), stringResource(R.string.set_clear_cache_sub))
    val s3 = match(stringResource(R.string.set_clear_history_title), stringResource(R.string.set_clear_history_sub))
    val s4 = match(stringResource(R.string.set_export_title), stringResource(R.string.set_export_sub))
    val s5 = match(stringResource(R.string.set_import_title), stringResource(R.string.set_import_sub))
    val showStorageGroup = s1 || s2 || s3 || s4 || s5

    val t3 = match(stringResource(R.string.set_tool_stats), stringResource(R.string.set_tool_stats_sub))
    val showAdvancedGroup = t3

    val hasResults = showPlaybackGroup || showAppearanceGroup || showLyricsGroup || showIntegrationsGroup || showLibraryGroup || showStorageGroup || showAdvancedGroup

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasResults) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.set_no_results),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.set_no_results_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (showPlaybackGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_playback)} • ${stringResource(R.string.set_subgroup_audio_stream)}",
                    icon = Icons.Rounded.GraphicEq
                ) {
                    if (p1) {
                        ListPreference(
                            title = stringResource(R.string.set_quality_title),
                            subtitle = stringResource(R.string.set_quality_sub),
                            icon = Icons.Rounded.Speed,
                            selectedValue = state.audioQuality,
                            entries = listOf(
                                stringResource(R.string.set_quality_auto) to PlayerPreferences.AUDIO_QUALITY_AUTO,
                                stringResource(R.string.set_quality_high) to PlayerPreferences.AUDIO_QUALITY_HIGH,
                                stringResource(R.string.set_quality_medium) to PlayerPreferences.AUDIO_QUALITY_MEDIUM,
                                stringResource(R.string.set_quality_low) to PlayerPreferences.AUDIO_QUALITY_LOW
                            ),
                            onValueChange = { viewModel.setAudioQuality(it) }
                        )
                    }
                    if (p2) {
                        TogglePreference(
                            title = stringResource(R.string.set_datasaver_title),
                            subtitle = stringResource(R.string.set_datasaver_sub),
                            icon = Icons.Rounded.DataSaverOn,
                            checked = state.dataSaver,
                            onCheckedChange = { viewModel.setDataSaver(it) }
                        )
                    }
                    if (p5) {
                        TogglePreference(
                            title = stringResource(R.string.set_gapless_title),
                            subtitle = stringResource(R.string.set_gapless_sub),
                            icon = Icons.AutoMirrored.Rounded.MergeType,
                            checked = state.crossfadeGapless,
                            onCheckedChange = { viewModel.setCrossfadeGapless(it) },
                            enabled = state.crossfadeEnabled
                        )
                    }
                    if (p7) {
                        TogglePreference(
                            title = stringResource(R.string.set_autoqueue_title),
                            subtitle = stringResource(R.string.set_autoqueue_sub),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            checked = state.autoQueueEnabled,
                            onCheckedChange = { viewModel.setAutoQueueEnabled(it) }
                        )
                    }
                    if (p8) {
                        TogglePreference(
                            title = stringResource(R.string.set_seekextra_title),
                            subtitle = stringResource(R.string.set_seekextra_sub),
                            icon = Icons.Rounded.FastForward,
                            checked = state.seekExtraSeconds,
                            onCheckedChange = { viewModel.setSeekExtraSeconds(it) }
                        )
                    }
                    if (rec1) {
                        ListPreference(
                            title = stringResource(R.string.set_reco_source_title),
                            subtitle = stringResource(R.string.set_reco_source_sub),
                            icon = Icons.Rounded.Tune,
                            selectedValue = state.recoSource,
                            entries = listOf(
                                stringResource(R.string.set_reco_option_youtube) to PlayerPreferences.RECO_SOURCE_YOUTUBE,
                                stringResource(R.string.set_reco_option_tsuki) to PlayerPreferences.RECO_SOURCE_TSUKI,
                                stringResource(R.string.set_reco_option_mixed) to PlayerPreferences.RECO_SOURCE_MIXED
                            ),
                            onValueChange = { viewModel.setRecoSource(it) }
                        )
                    }
                    if (p10) {
                        TogglePreference(
                            title = stringResource(R.string.set_private_title),
                            subtitle = stringResource(R.string.set_private_sub),
                            icon = Icons.Rounded.VisibilityOff,
                            checked = state.privateMode,
                            onCheckedChange = { viewModel.setPrivateMode(it) }
                        )
                    }
                    if (p11) {
                        TogglePreference(
                            title = stringResource(R.string.set_musiconly_title),
                            subtitle = stringResource(R.string.set_musiconly_sub),
                            icon = Icons.Rounded.MusicNote,
                            checked = state.musicOnly,
                            onCheckedChange = { viewModel.setMusicOnly(it) }
                        )
                    }
                    if (v1) {
                        ListPreference(
                            title = stringResource(R.string.set_video_resolution_title),
                            subtitle = stringResource(R.string.set_video_resolution_sub),
                            icon = Icons.Rounded.HighQuality,
                            selectedValue = state.defaultVideoQuality,
                            entries = listOf(
                                stringResource(R.string.set_video_quality_auto) to PlayerPreferences.VIDEO_QUALITY_AUTO,
                                "2160p (4K)" to "2160p",
                                "1440p (2K)" to "1440p",
                                "1080p (FHD)" to "1080p",
                                "720p (HD)" to "720p",
                                "480p" to "480p",
                                "360p" to "360p",
                                "240p" to "240p",
                                "144p" to "144p"
                            ),
                            onValueChange = { viewModel.setDefaultVideoQuality(it) }
                        )
                    }
                    if (v2) {
                        ListPreference(
                            title = stringResource(R.string.set_video_audio_lang_title),
                            subtitle = stringResource(R.string.set_video_audio_lang_sub),
                            icon = Icons.Rounded.Translate,
                            selectedValue = state.preferredVideoAudioLanguage,
                            entries = listOf(
                                stringResource(R.string.set_video_audio_lang_original) to PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL,
                                stringResource(R.string.set_video_audio_lang_device) to PlayerPreferences.VIDEO_AUDIO_LANG_DEVICE,
                                "Español (Latinoamérica)" to "es-419",
                                "Español (España)" to "es-es",
                                "English" to "en",
                                "Português (Brasil)" to "pt-br",
                                "Français" to "fr",
                                "Deutsch" to "de",
                                "日本語" to "ja",
                                "한국어" to "ko"
                            ),
                            onValueChange = { viewModel.setPreferredVideoAudioLanguage(it) }
                        )
                    }
                }
            }
        }

        if (showAppearanceGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_appearance)} • ${stringResource(R.string.set_subgroup_theme_colors)}",
                    icon = Icons.Rounded.Palette
                ) {
                    if (a1) {
                        ListPreference(
                            title = stringResource(R.string.set_dark_title),
                            subtitle = stringResource(R.string.set_dark_sub),
                            icon = Icons.Rounded.DarkMode,
                            selectedValue = state.darkModeSetting.name,
                            entries = listOf(
                                stringResource(R.string.lang_app_system) to "SYSTEM",
                                stringResource(R.string.set_theme_light) to "LIGHT",
                                stringResource(R.string.set_theme_dark) to "DARK"
                            ),
                            onValueChange = { viewModel.setDarkMode(it) }
                        )
                    }
                    if (a2) {
                        TogglePreference(
                            title = stringResource(R.string.set_pureblack_title),
                            subtitle = stringResource(R.string.set_pureblack_sub),
                            icon = Icons.Rounded.Contrast,
                            checked = state.pureBlack,
                            onCheckedChange = { viewModel.setPureBlack(it) }
                        )
                    }
                    if (a3) {
                        ListPreference(
                            title = stringResource(R.string.set_theme_palette_title),
                            subtitle = stringResource(R.string.set_theme_palette_sub),
                            icon = Icons.Rounded.Palette,
                            selectedValue = if (state.accentColor == AppearancePreferences.ACCENT_AUTO) state.appThemeMode.name else state.accentColor,
                            entries = listOf(
                                stringResource(R.string.set_dyn_wallpaper) to "SYSTEM",
                                stringResource(R.string.set_dyn_artwork) to "ARTWORK"
                            ) + AppearancePreferences.ACCENT_CHOICES.filter { it.second != AppearancePreferences.ACCENT_AUTO },
                            onValueChange = { value ->
                                when (value) {
                                    "SYSTEM", "ARTWORK" -> {
                                        viewModel.setAccentColor(AppearancePreferences.ACCENT_AUTO)
                                        viewModel.setAppThemeMode(if (value == "ARTWORK") AppThemeMode.ARTWORK else AppThemeMode.SYSTEM)
                                    }
                                    else -> viewModel.setAccentColor(value)
                                }
                            }
                        )
                    }
                    if (a4) {
                        SliderPreference(
                            title = stringResource(R.string.set_corners_title),
                            subtitle = stringResource(R.string.set_corners_sub),
                            value = state.thumbCornerDp,
                            onValueChange = { viewModel.setThumbCornerDp(it) },
                            valueRange = AppearancePreferences.THUMB_CORNER_MIN..AppearancePreferences.THUMB_CORNER_MAX,
                            valueFormatter = { String.format(Locale.US, "%.0f dp", it) }
                        )
                    }
                    if (a5) {
                        ListPreference(
                            title = stringResource(R.string.set_bar_title),
                            subtitle = stringResource(R.string.set_bar_sub),
                            icon = Icons.Rounded.LinearScale,
                            selectedValue = state.progressBarStyle.name,
                            entries = listOf(
                                stringResource(R.string.set_bar_standard) to "STANDARD",
                                stringResource(R.string.set_bar_wavy) to "WAVY",
                                stringResource(R.string.set_bar_thick) to "THICK",
                                stringResource(R.string.set_bar_minimal) to "MINIMAL"
                            ),
                            onValueChange = { viewModel.setProgressBarStyle(it) }
                        )
                    }
                    if (a9) {
                        ListPreference(
                            title = stringResource(R.string.tsuki_now_playing_style_title),
                            subtitle = stringResource(R.string.tsuki_now_playing_style_sub),
                            icon = Icons.Rounded.MusicNote,
                            selectedValue = state.nowPlayingStyle.name,
                            entries = listOf(
                                stringResource(R.string.tsuki_player_style_modern) to "MODERN",
                                stringResource(R.string.tsuki_player_style_canvas) to "CANVAS",
                                stringResource(R.string.tsuki_player_style_aod) to "AOD"
                            ),
                            onValueChange = { viewModel.setNowPlayingStyle(it) }
                        )
                    }
                    if (a11) {
                        ListPreference(
                            title = stringResource(R.string.tsuki_player_bg_style_title),
                            subtitle = stringResource(R.string.tsuki_player_bg_style_sub),
                            icon = Icons.Rounded.Palette,
                            selectedValue = state.playerBackgroundStyle.name,
                            entries = listOf(
                                stringResource(R.string.tsuki_player_bg_mesh) to "MESH",
                                stringResource(R.string.tsuki_player_bg_blur) to "BLUR",
                                stringResource(R.string.tsuki_player_bg_gradient) to "GRADIENT",
                                stringResource(R.string.tsuki_player_bg_amoled) to "AMOLED"
                            ),
                            onValueChange = { viewModel.setPlayerBackgroundStyle(it) }
                        )
                    }
                    if (a6) {
                        ActionPreference(
                            title = stringResource(R.string.set_personal_title),
                            subtitle = stringResource(R.string.set_personal_sub),
                            icon = Icons.Rounded.Tune,
                            onClick = onPersonalizationClick
                        )
                    }
                    if (a12) {
                        ActionPreference(
                            title = stringResource(R.string.tsuki_player_custom_title),
                            subtitle = stringResource(R.string.tsuki_player_custom_sub),
                            icon = Icons.Rounded.Tune,
                            onClick = onPlayerCustomizationClick
                        )
                    }
                    if (a8) {
                        val activity = context as? android.app.Activity
                        val maxHz = remember(activity) { activity?.let { com.example.tsuki.util.DisplayRefreshRateManager.getMaxHardwareRefreshRate(it).toInt() } ?: 60 }
                        val currentHz = remember(activity, state.refreshRateMode) { activity?.let { com.example.tsuki.util.DisplayRefreshRateManager.getCurrentRefreshRate(it).toInt() } ?: 60 }
                        val isThrottled = remember(activity, state.refreshRateMode) {
                            if (activity != null && state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.MAX) {
                                com.example.tsuki.util.DisplayRefreshRateManager.isSystemThrottling(activity)
                            } else false
                        }
                        val isSaverBlocked = remember(activity, state.refreshRateMode) {
                            if (activity != null && state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.SAVER_60) {
                                com.example.tsuki.util.DisplayRefreshRateManager.isSaverCapBlocked(activity)
                            } else false
                        }
                        val isXiaomiDevice = remember { com.example.tsuki.util.DisplayRefreshRateManager.isXiaomiFamily() }
                        val canWriteSystem = remember(activity, state.refreshRateMode) {
                            if (activity != null) com.example.tsuki.util.DisplayRefreshRateManager.canWriteSystemSettings(activity) else false
                        }
                        ListPreference(
                            title = stringResource(R.string.set_refresh_rate_title),
                            subtitle = when {
                                state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.MAX -> stringResource(R.string.set_refresh_rate_sub_active, currentHz, maxHz)
                                state.refreshRateMode == com.example.tsuki.data.local.RefreshRateMode.SAVER_60 -> stringResource(R.string.set_refresh_rate_sub_saver)
                                else -> stringResource(R.string.set_refresh_rate_sub_system, currentHz)
                            },
                            icon = Icons.Rounded.Speed,
                            selectedValue = state.refreshRateMode.name,
                            entries = listOf(
                                stringResource(R.string.set_refresh_rate_max, maxHz) to "MAX",
                                stringResource(R.string.set_refresh_rate_system) to "SYSTEM",
                                stringResource(R.string.set_refresh_rate_saver) to "SAVER_60"
                            ),
                            onValueChange = {
                                val newMode = com.example.tsuki.data.local.RefreshRateMode.valueOf(it)
                                viewModel.setRefreshRateMode(newMode)
                                activity?.let { act -> com.example.tsuki.util.DisplayRefreshRateManager.applyRefreshRate(act, newMode) }
                            }
                        )
                        if ((isThrottled || isSaverBlocked) && activity != null) {
                            ActionPreference(
                                title = stringResource(R.string.set_refresh_rate_throttled_title),
                                subtitle = if (isSaverBlocked) stringResource(R.string.set_refresh_rate_saver_blocked_sub, currentHz) else stringResource(R.string.set_refresh_rate_throttled_sub, maxHz, currentHz),
                                icon = Icons.Rounded.Bolt,
                                onClick = { com.example.tsuki.util.DisplayRefreshRateManager.openDisplaySettings(activity) }
                            )
                        }
                        if (activity != null && !isXiaomiDevice && !canWriteSystem && isThrottled) {
                            ActionPreference(
                                title = stringResource(R.string.set_refresh_rate_grant_title),
                                subtitle = stringResource(R.string.set_refresh_rate_grant_sub),
                                icon = Icons.Rounded.Tune,
                                onClick = { com.example.tsuki.util.DisplayRefreshRateManager.openWriteSettings(activity) }
                            )
                        }
                    }
                }
            }
        }

        if (showLyricsGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_lyrics)} • ${stringResource(R.string.set_subgroup_lyrics_display)}",
                    icon = Icons.Rounded.Lyrics
                ) {
                    if (l1) {
                        ListPreference(
                            title = stringResource(R.string.set_provider_title),
                            subtitle = stringResource(R.string.set_provider_sub, state.preferredLyricsProvider),
                            icon = Icons.Rounded.Lyrics,
                            selectedValue = state.preferredLyricsProvider,
                            entries = state.availableLyricsProviders.map { it to it },
                            onValueChange = { viewModel.setPreferredLyricsProvider(it) }
                        )
                    }
                    if (l2) {
                        SliderPreference(
                            title = stringResource(R.string.set_karaoke_size_title),
                            subtitle = stringResource(R.string.set_karaoke_size_sub),
                            value = state.lyricsTextSize.toFloat(),
                            onValueChange = { viewModel.setLyricsTextSize(it.toInt()) },
                            valueRange = PlayerPreferences.LYRICS_TEXT_SIZE_MIN.toFloat()..PlayerPreferences.LYRICS_TEXT_SIZE_MAX.toFloat(),
                            valueFormatter = { "${it.toInt()} sp" }
                        )
                    }
                    if (l3) {
                        SliderPreference(
                            title = stringResource(R.string.set_lyrics_sync_title),
                            subtitle = stringResource(R.string.set_lyrics_sync_sub),
                            value = state.lyricsSyncOffsetMs.toFloat(),
                            onValueChange = { viewModel.setLyricsSyncOffsetMs(it.toInt()) },
                            valueRange = PlayerPreferences.LYRICS_SYNC_OFFSET_MIN.toFloat()..PlayerPreferences.LYRICS_SYNC_OFFSET_MAX.toFloat(),
                            valueFormatter = { "%+d ms".format(it.toInt()) }
                        )
                    }
                    if (l4) {
                        TogglePreference(
                            title = stringResource(R.string.set_blur_title),
                            subtitle = stringResource(R.string.set_blur_sub),
                            icon = Icons.Rounded.BlurOn,
                            checked = state.lyricsLineBlur,
                            onCheckedChange = { viewModel.setLyricsLineBlur(it) }
                        )
                    }
                }
            }
        }

        if (showIntegrationsGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_integrations)} • ${stringResource(R.string.set_subgroup_connected_services)}",
                    icon = Icons.Rounded.Extension
                ) {
                    if (b0) {
                        ActionPreference(
                            title = stringResource(R.string.set_integration_spotify_title),
                            subtitle = spotifySubtitle,
                            icon = Icons.Rounded.MusicNote,
                            onClick = onImportSpotifyClick
                        )
                    }
                    if (b0b) {
                        ActionPreference(
                            title = stringResource(R.string.set_integration_discord_title),
                            subtitle = discordSubtitle,
                            icon = Icons.Rounded.Forum,
                            onClick = onDiscordClick
                        )
                    }
                }
            }
        }

        if (showLibraryGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_library)} • ${stringResource(R.string.set_subgroup_ytm_sync)}",
                    icon = Icons.Rounded.ManageAccounts
                ) {
                    if (b1) {
                        TogglePreference(
                            title = stringResource(R.string.set_sync_yt_title),
                            subtitle = stringResource(R.string.set_sync_yt_sub),
                            icon = Icons.Rounded.Public,
                            checked = state.syncLikedEnabled,
                            onCheckedChange = { viewModel.setSyncLikedEnabled(it) }
                        )
                    }
                    if (b2) {
                        TogglePreference(
                            title = stringResource(R.string.set_sync_pl_title),
                            subtitle = stringResource(R.string.set_sync_pl_sub),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            checked = state.syncPlaylistsEnabled,
                            onCheckedChange = { viewModel.setSyncPlaylistsEnabled(it) }
                        )
                    }
                    if (b3) {
                        TogglePreference(
                            title = stringResource(R.string.set_sync_hist_title),
                            subtitle = stringResource(R.string.set_sync_hist_sub),
                            icon = Icons.Rounded.Insights,
                            checked = state.syncHistoryEnabled,
                            onCheckedChange = { viewModel.setSyncHistoryEnabled(it) }
                        )
                    }
                    if (b4) {
                        ActionPreference(
                            title = stringResource(R.string.set_folders_title),
                            subtitle = stringResource(R.string.set_folders_sub, excludedFoldersCount),
                            icon = Icons.Rounded.FolderOff,
                            onClick = onFolderClick
                        )
                    }
                    if (b5) {
                        ActionPreference(
                            title = stringResource(R.string.set_import_pl_title),
                            subtitle = stringResource(R.string.set_import_pl_sub),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = onImportSpotifyClick
                        )
                    }
                    if (r0) {
                        ListPreference(
                            title = stringResource(R.string.lang_app_title),
                            selectedValue = state.appLocaleTag.ifEmpty { AppLocale.readStored(context) },
                            icon = Icons.Rounded.Public,
                            entries = listOf(
                                stringResource(R.string.lang_app_system) to "",
                                stringResource(R.string.lang_app_spanish) to AppLocale.SPANISH,
                                stringResource(R.string.lang_app_english) to AppLocale.ENGLISH
                            ),
                            onValueChange = {
                                viewModel.setAppLocale(it)
                                (context as? android.app.Activity)?.let { activity ->
                                    AppLocale.applyAndRecreate(activity, it)
                                }
                            }
                        )
                    }
                    if (r1) {
                        ListPreference(
                            title = stringResource(R.string.set_content_lang_title),
                            subtitle = when (state.contentLanguageTag) {
                                "es" -> "Español"
                                "en" -> "English"
                                "ja" -> "日本語"
                                "pt" -> "Português"
                                else -> state.contentLanguageTag
                            },
                            icon = Icons.Rounded.Language,
                            selectedValue = state.contentLanguageTag,
                            entries = listOf(
                                "Español" to "es",
                                "English" to "en",
                                "日本語" to "ja",
                                "Português" to "pt"
                            ),
                            onValueChange = { viewModel.setContentLanguage(it) }
                        )
                    }
                    if (r2) {
                        ListPreference(
                            title = stringResource(R.string.set_country_title),
                            subtitle = state.contentCountry,
                            icon = Icons.Rounded.Public,
                            selectedValue = state.contentCountry,
                            entries = listOf(
                                "España (ES)" to "ES",
                                "México (MX)" to "MX",
                                "Estados Unidos (US)" to "US",
                                "Argentina (AR)" to "AR",
                                "Colombia (CO)" to "CO",
                                "Chile (CL)" to "CL",
                                "Japón (JP)" to "JP"
                            ),
                            onValueChange = { viewModel.setContentCountry(it) }
                        )
                    }
                }
            }
        }

        if (showStorageGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_storage)} • ${stringResource(R.string.set_subgroup_cache_history)}",
                    icon = Icons.Rounded.Storage
                ) {
                    if (s1) {
                        ListPreference(
                            title = stringResource(R.string.set_cache_title),
                            subtitle = cacheSubtitle(state.cacheSizeMb, audioCacheUsedMb),
                            icon = Icons.Rounded.Storage,
                            selectedValue = state.cacheSizeMb.toString(),
                            entries = listOf(
                                "128 MB" to "128",
                                "256 MB" to "256",
                                "512 MB" to "512",
                                "1 GB" to "1024",
                                "2 GB" to "2048",
                                stringResource(R.string.set_cache_unlimited) to "-1"
                            ),
                            onValueChange = { viewModel.setCacheSizeMb(it.toIntOrNull() ?: PlayerPreferences.CACHE_SIZE_DEFAULT_MB) }
                        )
                    }
                    if (s2) {
                        ActionPreference(
                            title = stringResource(R.string.set_clear_cache_title),
                            subtitle = stringResource(R.string.set_clear_cache_sub),
                            icon = Icons.Rounded.DeleteSweep,
                            onClick = onClearCacheClick
                        )
                    }
                    if (s3) {
                        ActionPreference(
                            title = stringResource(R.string.set_clear_history_title),
                            subtitle = stringResource(R.string.set_clear_history_sub),
                            icon = Icons.Rounded.DeleteSweep,
                            onClick = onClearHistoryClick
                        )
                    }
                    if (s4) {
                        ActionPreference(
                            title = stringResource(R.string.set_export_title),
                            subtitle = stringResource(R.string.set_export_sub),
                            icon = Icons.Rounded.Upload,
                            onClick = onExportClick
                        )
                    }
                    if (s5) {
                        ActionPreference(
                            title = stringResource(R.string.set_import_title),
                            subtitle = stringResource(R.string.set_import_sub),
                            icon = Icons.Rounded.Download,
                            onClick = onImportClick
                        )
                    }
                }
            }
        }

        if (showAdvancedGroup) {
            item {
                SettingsGroup(
                    title = "${stringResource(R.string.set_group_advanced)} • ${stringResource(R.string.set_subgroup_tools_features)}",
                    icon = Icons.Rounded.Bolt
                ) {
                    if (t3) {
                        ActionPreference(
                            title = stringResource(R.string.set_tool_stats),
                            subtitle = stringResource(R.string.set_tool_stats_sub),
                            icon = Icons.Rounded.Insights,
                            onClick = onStatsClick
                        )
                    }
                }
            }
        }
    }
}

internal fun formatImportSnackbarMessage(
    baseMessage: String,
    summary: com.example.tsuki.data.backup.ImportSummary
): String = baseMessage

@Composable
private fun cacheSubtitle(sizeMb: Int, usedMb: Long): String {
    val sizeLabel = if (sizeMb <= 0) stringResource(R.string.set_cache_unlimited) else if (sizeMb >= 1024 && sizeMb % 1024 == 0) "${sizeMb / 1024} GB" else "$sizeMb MB"
    val usedLabel = when {
        usedMb >= 1024 -> String.format(Locale.US, "%.1f GB", usedMb / 1024f)
        else -> "$usedMb MB"
    }
    return stringResource(R.string.set_cache_subtitle, sizeLabel, usedLabel)
}
