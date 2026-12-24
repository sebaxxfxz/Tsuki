package com.example.tsuki.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.BuildConfig
import com.example.tsuki.R
import com.example.tsuki.discord.DiscordAuthStore
import com.example.tsuki.discord.DiscordConnectionStatus
import com.example.tsuki.discord.DiscordOnlineStatus
import com.example.tsuki.discord.DiscordPresenceManager
import com.example.tsuki.discord.DiscordPresencePayloadBuilder
import com.example.tsuki.discord.DiscordRuntimeState
import com.example.tsuki.discord.DiscordSettingsState
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.DiscordWebLoginSheet
import com.example.tsuki.ui.components.settings.ListPreference
import com.example.tsuki.ui.components.settings.SettingsGroup
import com.example.tsuki.ui.components.settings.TogglePreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordSettingsScreen(
    playerController: PlayerController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val authStore = remember(context) { com.example.tsuki.di.koinGet<DiscordAuthStore>() }

    val settings by authStore.settingsFlow.collectAsStateWithLifecycle(initialValue = DiscordSettingsState())
    val runtimeState by DiscordPresenceManager.runtimeState.collectAsStateWithLifecycle(initialValue = DiscordRuntimeState())
    val playerState by playerController.uiState.collectAsStateWithLifecycle()
    val playbackTick by playerController.playbackTick.collectAsStateWithLifecycle()

    var showWebLogin by remember { mutableStateOf(false) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var isAuthenticating by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    fun submitToken(rawToken: String) {
        val clean = rawToken.trim().removeSurrounding("\"")
        if (clean.isBlank()) return
        scope.launch {
            isAuthenticating = true
            val accountResult = authStore.fetchAccount(clean)
            val err = accountResult.exceptionOrNull()
            if (err != null && err.message?.contains("401") == true) {
                isAuthenticating = false
                snackbarHostState.showSnackbar(context.getString(R.string.discord_token_invalid))
                return@launch
            }
            authStore.saveTokenAndProfile(clean, accountResult.getOrNull())
            DiscordPresenceManager.onTokenUpdated()
            DiscordPresenceManager.refreshFromPlayer(context, force = true)
            isAuthenticating = false
            snackbarHostState.showSnackbar(context.getString(R.string.discord_connected_toast))
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.discord_screen_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DiscordAccountCard(
                    settings = settings,
                    runtimeState = runtimeState,
                    isAuthenticating = isAuthenticating,
                    onWebLoginClick = { showWebLogin = true },
                    onPasteTokenClick = { showTokenDialog = true },
                    onRefreshClick = {
                        DiscordPresenceManager.refreshFromPlayer(context, force = true)
                    },
                    onDisconnectClick = {
                        scope.launch {
                            DiscordPresenceManager.clearAndStop()
                            authStore.disconnect()
                            snackbarHostState.showSnackbar(context.getString(R.string.discord_disconnected_toast))
                        }
                    }
                )
            }

            item {
                DiscordPresencePreviewCard(
                    settings = settings,
                    track = playerState.currentTrack,
                    isPlaying = playerState.isPlaying,
                    positionMs = playbackTick.positionMs,
                    durationMs = playbackTick.durationMs
                )
            }

            item {
                SettingsGroup(
                    title = stringResource(R.string.discord_group_behavior),
                    icon = Icons.Rounded.Tune,
                    modifier = Modifier
                ) {
                    TogglePreference(
                        title = stringResource(R.string.discord_enable_title),
                        subtitle = stringResource(R.string.discord_enable_sub),
                        icon = Icons.Rounded.Forum,
                        checked = settings.enabled,
                        onCheckedChange = { checked ->
                            scope.launch {
                                authStore.setEnabled(checked)
                                if (checked) {
                                    DiscordPresenceManager.refreshFromPlayer(context, force = true)
                                } else {
                                    DiscordPresenceManager.clearAndStop()
                                }
                            }
                        }
                    )
                    TogglePreference(
                        title = stringResource(R.string.discord_show_paused_title),
                        subtitle = stringResource(R.string.discord_show_paused_sub),
                        icon = Icons.Rounded.PauseCircle,
                        checked = settings.showWhenPaused,
                        enabled = settings.enabled,
                        onCheckedChange = { checked ->
                            scope.launch {
                                authStore.setShowWhenPaused(checked)
                                DiscordPresenceManager.refreshFromPlayer(context, force = true)
                            }
                        }
                    )
                    TogglePreference(
                        title = stringResource(R.string.discord_timestamps_title),
                        subtitle = stringResource(R.string.discord_timestamps_sub),
                        icon = Icons.Rounded.Schedule,
                        checked = settings.showTimestamps,
                        enabled = settings.enabled,
                        onCheckedChange = { checked ->
                            scope.launch {
                                authStore.setShowTimestamps(checked)
                                DiscordPresenceManager.refreshFromPlayer(context, force = true)
                            }
                        }
                    )
                    ListPreference(
                        title = stringResource(R.string.discord_status_title),
                        subtitle = statusLabel(settings.onlineStatus),
                        icon = Icons.Rounded.Public,
                        selectedValue = settings.onlineStatus.wireValue,
                        entries = listOf(
                            DiscordOnlineStatus.ONLINE.wireValue to stringResource(R.string.discord_status_online),
                            DiscordOnlineStatus.IDLE.wireValue to stringResource(R.string.discord_status_idle),
                            DiscordOnlineStatus.DND.wireValue to stringResource(R.string.discord_status_dnd)
                        ),
                        enabled = settings.enabled,
                        onValueChange = { value ->
                            scope.launch {
                                authStore.setOnlineStatus(DiscordOnlineStatus.fromWire(value))
                                DiscordPresenceManager.refreshFromPlayer(context, force = true)
                            }
                        }
                    )
                }
            }
        }
    }

    if (showWebLogin) {
        DiscordWebLoginSheet(
            onDismiss = { showWebLogin = false },
            onTokenCaptured = { token ->
                showWebLogin = false
                submitToken(token)
            }
        )
    }

    if (showTokenDialog) {
        DiscordTokenInputDialog(
            onDismiss = { showTokenDialog = false },
            onConfirm = { token ->
                showTokenDialog = false
                submitToken(token)
            }
        )
    }
}

@Composable
private fun DiscordAccountCard(
    settings: DiscordSettingsState,
    runtimeState: DiscordRuntimeState,
    isAuthenticating: Boolean,
    onWebLoginClick: () -> Unit,
    onPasteTokenClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onDisconnectClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (settings.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberAvatarImageModel(settings.avatarUrl),
                        contentDescription = null,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    val primaryName = if (settings.isConnected) {
                        settings.displayName.ifBlank { settings.username }.ifBlank { "Discord" }
                    } else {
                        stringResource(R.string.discord_not_connected)
                    }
                    Text(
                        text = primaryName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val secondaryLine = when {
                        !settings.isConnected -> stringResource(R.string.discord_connect_hint)
                        settings.username.isNotBlank() -> "@${settings.username}"
                        else -> stringResource(R.string.discord_connected_label)
                    }
                    Text(
                        text = secondaryLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DiscordStatusPill(
                    isConnected = settings.isConnected,
                    enabled = settings.enabled,
                    runtimeState = runtimeState
                )
            }

            if (runtimeState.status == DiscordConnectionStatus.ERROR && !runtimeState.lastError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = runtimeState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (isAuthenticating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.discord_verifying_token),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (!settings.isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onWebLoginClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.discord_login_btn),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(onClick = onPasteTokenClick) {
                        Text(
                            text = stringResource(R.string.discord_paste_token_btn),
                            maxLines = 1
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onRefreshClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.discord_refresh_btn),
                            maxLines = 1
                        )
                    }
                    OutlinedButton(onClick = onDisconnectClick) {
                        Text(
                            text = stringResource(R.string.discord_disconnect_btn),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscordStatusPill(
    isConnected: Boolean,
    enabled: Boolean,
    runtimeState: DiscordRuntimeState
) {
    val (label, containerColor, contentColor) = when {
        !isConnected -> Triple(
            stringResource(R.string.discord_pill_off),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        !enabled -> Triple(
            stringResource(R.string.discord_pill_paused),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        runtimeState.status == DiscordConnectionStatus.CONNECTING -> Triple(
            stringResource(R.string.discord_pill_connecting),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        runtimeState.status == DiscordConnectionStatus.ERROR -> Triple(
            stringResource(R.string.discord_pill_error),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        runtimeState.status == DiscordConnectionStatus.CONNECTED -> Triple(
            stringResource(R.string.discord_pill_live),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        else -> Triple(
            stringResource(R.string.discord_pill_ready),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun DiscordPresencePreviewCard(
    settings: DiscordSettingsState,
    track: MediaTrack?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long
) {
    val previewTrack = track ?: MediaTrack(
        id = "dQw4w9WgXcQ",
        title = "Nombre de la canción",
        artist = "Artista",
        album = "Nombre del álbum",
        durationMs = 215_000L
    )
    val effectiveDuration = if (track != null && durationMs > 0L) durationMs else previewTrack.durationMs
    val effectivePos = if (track != null) positionMs else 68_000L
    val effectivePlaying = if (track != null) isPlaying else true
    val previewSettings = settings.copy(showWhenPaused = true)

    val activity = DiscordPresencePayloadBuilder.buildActivity(
        track = previewTrack,
        positionMs = effectivePos,
        durationMs = effectiveDuration,
        isPlaying = effectivePlaying,
        settings = previewSettings,
        defaultApplicationId = BuildConfig.DISCORD_APPLICATION_ID,
        nowEpochMs = System.currentTimeMillis()
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.discord_preview_header),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (!previewTrack.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = com.example.tsuki.ui.components.rememberListImageModel(previewTrack.artworkUrl),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = activity?.details ?: previewTrack.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activity?.state ?: previewTrack.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    activity?.assets?.largeText?.let { albumLine ->
                        Text(
                            text = albumLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (settings.showTimestamps && effectiveDuration > 0L) {
                val progress = (effectivePos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMmSs(effectivePos),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDurationMmSs(effectiveDuration),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscordTokenInputDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.discord_paste_token_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.discord_paste_token_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(text = stringResource(R.string.discord_token_field_label)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.common_cancel), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onConfirm(value) },
                    enabled = value.trim().isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.discord_save_btn), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: DiscordOnlineStatus): String {
    return when (status) {
        DiscordOnlineStatus.ONLINE -> stringResource(R.string.discord_status_online)
        DiscordOnlineStatus.IDLE -> stringResource(R.string.discord_status_idle)
        DiscordOnlineStatus.DND -> stringResource(R.string.discord_status_dnd)
    }
}

private fun formatDurationMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
