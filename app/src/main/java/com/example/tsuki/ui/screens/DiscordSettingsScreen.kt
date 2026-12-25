package com.example.tsuki.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import com.example.tsuki.ui.components.rememberAvatarImageModel
import com.example.tsuki.ui.components.rememberListImageModel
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
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = padding.calculateBottomPadding() + 120.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "account") {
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

            item(key = "preview") {
                val playbackTick by playerController.playbackTick.collectAsStateWithLifecycle()
                DiscordPresencePreviewCard(
                    settings = settings,
                    track = playerState.currentTrack,
                    isPlaying = playerState.isPlaying,
                    positionMs = playbackTick.positionMs,
                    durationMs = playbackTick.durationMs
                )
            }

            item(key = "behavior") {
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    Text(
                        text = stringResource(R.string.discord_group_behavior),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                    )
                    DiscordToggleItem(
                        index = 0,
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
                    DiscordToggleItem(
                        index = 1,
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
                    DiscordToggleItem(
                        index = 2,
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
                }
            }

            item(key = "status") {
                DiscordStatusSelector(
                    selected = settings.onlineStatus,
                    enabled = settings.enabled,
                    onSelect = { status ->
                        scope.launch {
                            authStore.setOnlineStatus(status)
                            DiscordPresenceManager.refreshFromPlayer(context, force = true)
                        }
                    }
                )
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
private fun DiscordToggleItem(
    index: Int,
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = 3),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = { Icon(imageVector = icon, contentDescription = null) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(title)
    }
}

@Composable
private fun DiscordStatusSelector(
    selected: DiscordOnlineStatus,
    enabled: Boolean,
    onSelect: (DiscordOnlineStatus) -> Unit
) {
    val options = listOf(DiscordOnlineStatus.ONLINE, DiscordOnlineStatus.IDLE, DiscordOnlineStatus.DND)
    Column(
        modifier = Modifier.padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.discord_status_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            options.forEachIndexed { index, status ->
                ToggleButton(
                    checked = selected == status,
                    onCheckedChange = { if (selected != status) onSelect(status) },
                    enabled = enabled,
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { role = Role.RadioButton }
                ) {
                    Text(text = statusLabel(status), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val avatarShape = MaterialShapes.Cookie9Sided.toShape()
                if (settings.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = rememberAvatarImageModel(settings.avatarUrl),
                        contentDescription = null,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(avatarShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(avatarShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val primaryName = if (settings.isConnected) {
                        settings.displayName.ifBlank { settings.username }.ifBlank { "Discord" }
                    } else {
                        stringResource(R.string.discord_not_connected)
                    }
                    Text(
                        text = primaryName,
                        style = MaterialTheme.typography.titleLargeEmphasized,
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
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    DiscordStatusPill(
                        isConnected = settings.isConnected,
                        enabled = settings.enabled,
                        runtimeState = runtimeState
                    )
                }
            }

            if (runtimeState.status == DiscordConnectionStatus.ERROR && !runtimeState.lastError.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = runtimeState.lastError,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            if (isAuthenticating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LoadingIndicator(color = LocalContentColor.current)
                    Text(
                        text = stringResource(R.string.discord_verifying_token),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                val connected = settings.isConnected
                val height = ButtonDefaults.MediumContainerHeight
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = if (connected) onRefreshClick else onWebLoginClick,
                        shapes = ButtonDefaults.shapesFor(height),
                        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
                        modifier = Modifier.fillMaxWidth().heightIn(min = height)
                    ) {
                        Icon(
                            imageVector = if (connected) Icons.Rounded.Refresh else Icons.Rounded.Forum,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                        Text(
                            text = stringResource(if (connected) R.string.discord_refresh_btn else R.string.discord_login_btn),
                            style = ButtonDefaults.textStyleFor(height)
                        )
                    }
                    TextButton(
                        onClick = if (connected) onDisconnectClick else onPasteTokenClick,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(text = stringResource(if (connected) R.string.discord_disconnect_btn else R.string.discord_paste_token_btn))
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
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary
        )
        else -> Triple(
            stringResource(R.string.discord_pill_ready),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "discordPillContainer"
    )
    Surface(
        shape = CircleShape,
        color = animatedContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMediumEmphasized,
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
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.discord_preview_header),
                style = MaterialTheme.typography.labelLargeEmphasized
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (!previewTrack.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = rememberListImageModel(previewTrack.artworkUrl),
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
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activity?.state ?: previewTrack.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    activity?.assets?.largeText?.let { albumLine ->
                        Text(
                            text = albumLine,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (settings.showTimestamps && effectiveDuration > 0L) {
                val progress = (effectivePos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        amplitude = { if (effectivePlaying) 1f else 0f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMmSs(effectivePos),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = formatDurationMmSs(effectiveDuration),
                            style = MaterialTheme.typography.labelSmall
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.discord_paste_token_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.discord_paste_token_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(text = stringResource(R.string.discord_token_field_label)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = { onConfirm(value) },
                    enabled = value.trim().isNotBlank(),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.discord_save_btn))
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
