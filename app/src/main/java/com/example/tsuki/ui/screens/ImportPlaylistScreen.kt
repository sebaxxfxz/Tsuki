package com.example.tsuki.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.spotify.SpotifyDeepLinkBus
import com.example.tsuki.ui.components.SpotifyWebLoginSheet
import com.example.tsuki.ui.components.rememberAvatarImageModel
import com.example.tsuki.ui.components.rememberListImageModel
import com.example.tsuki.ui.viewmodels.ImportPlaylistUiState
import com.example.tsuki.ui.viewmodels.ImportPlaylistViewModel
import org.koin.compose.viewmodel.koinViewModel

private enum class ImportSourceTab {
    SPOTIFY_ACCOUNT,
    SPOTIFY_LINK,
    FILE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPlaylistScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportPlaylistViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spotifyAuthState by viewModel.spotifyAuthState.collectAsStateWithLifecycle()
    val ytmCookie by viewModel.ytmCookie.collectAsStateWithLifecycle()
    val isLoggedInYtm = !ytmCookie.isNullOrBlank()

    var activeTab by rememberSaveable { mutableStateOf(ImportSourceTab.SPOTIFY_ACCOUNT) }
    var showSpotifyLoginSheet by remember { mutableStateOf(false) }
    var linkInput by rememberSaveable { mutableStateOf("") }

    fun triggerLoadSpotifyLink(rawUrl: String) {
        viewModel.loadSpotifyLink(
            rawUrl = rawUrl,
            onSuccess = { count -> Toast.makeText(context, context.getString(R.string.import_success_tracks, count), Toast.LENGTH_SHORT).show() },
            onEmpty = { Toast.makeText(context, context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_LONG).show() },
            onError = { msg -> Toast.makeText(context, msg ?: context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_LONG).show() }
        )
    }

    LaunchedEffect(spotifyAuthState.isConnected) {
        if (spotifyAuthState.isConnected && state.spotifyPlaylists.isEmpty()) {
            viewModel.refreshSpotifyPlaylists()
        } else if (!spotifyAuthState.isConnected) {
            viewModel.clearSpotifyPlaylists()
        }
    }

    val pendingSpotifyUrl by SpotifyDeepLinkBus.pendingSpotifyUrl.collectAsStateWithLifecycle()
    LaunchedEffect(pendingSpotifyUrl) {
        val url = pendingSpotifyUrl ?: return@LaunchedEffect
        SpotifyDeepLinkBus.pendingSpotifyUrl.value = null
        activeTab = ImportSourceTab.SPOTIFY_LINK
        linkInput = url
        viewModel.clearLoadedSongs()
        triggerLoadSpotifyLink(url)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.importFromUri(
            uri = uri,
            onReadError = { Toast.makeText(context, context.getString(R.string.import_error_read_file), Toast.LENGTH_SHORT).show() },
            onZipNoPlaylists = { Toast.makeText(context, context.getString(R.string.import_error_zip_no_playlists), Toast.LENGTH_LONG).show() },
            onDbSuccess = { count -> Toast.makeText(context, context.getString(R.string.import_success_db_tracks, count), Toast.LENGTH_SHORT).show() },
            onTextSuccess = { count -> Toast.makeText(context, context.getString(R.string.import_success_tracks, count), Toast.LENGTH_SHORT).show() },
            onNoValidTracks = { Toast.makeText(context, context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_LONG).show() }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.import_title),
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.import_label_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        val bottomPadding = innerPadding.calculateBottomPadding() + 120.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            if (state.importedSongs.isEmpty()) {
                ImportSourceSelector(activeTab = activeTab, onSelect = { activeTab = it })

                when (activeTab) {
                    ImportSourceTab.SPOTIFY_ACCOUNT -> {
                        if (!spotifyAuthState.isConnected) {
                            ImportHeroCard(
                                icon = Icons.Default.MusicNote,
                                title = stringResource(R.string.import_spotify_title),
                                description = stringResource(R.string.import_spotify_desc),
                                bottomPadding = bottomPadding
                            ) {
                                val authError = state.spotifyAuthError
                                if (!authError.isNullOrBlank()) {
                                    ImportErrorBanner(authError)
                                }
                                ImportHeroButton(
                                    icon = Icons.Default.MusicNote,
                                    label = stringResource(if (state.isAuthenticating) R.string.import_spotify_connecting else R.string.import_spotify_connect),
                                    loading = state.isAuthenticating,
                                    enabled = !state.isAuthenticating,
                                    onClick = { if (!state.isAuthenticating) showSpotifyLoginSheet = true }
                                )
                            }
                        } else {
                            SpotifyLibraryContent(
                                state = state,
                                displayName = spotifyAuthState.displayName.ifBlank { spotifyAuthState.userId.ifBlank { "Spotify" } },
                                avatarUrl = spotifyAuthState.avatarUrl,
                                bottomPadding = bottomPadding,
                                onRefresh = { viewModel.refreshSpotifyPlaylists() },
                                onDisconnect = { viewModel.disconnectSpotify() },
                                onLikedClick = {
                                    viewModel.loadSpotifyLikedSongs(
                                        defaultTitle = context.getString(R.string.import_spotify_liked_title),
                                        onSuccess = {},
                                        onEmpty = { Toast.makeText(context, context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_SHORT).show() },
                                        onError = { msg -> Toast.makeText(context, msg ?: "Error", Toast.LENGTH_LONG).show() }
                                    )
                                },
                                onPlaylistClick = { index ->
                                    viewModel.loadSpotifyPlaylistTracks(
                                        playlist = state.spotifyPlaylists[index],
                                        onSuccess = {},
                                        onEmpty = { Toast.makeText(context, context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_SHORT).show() },
                                        onError = { msg -> Toast.makeText(context, msg ?: "Error", Toast.LENGTH_LONG).show() }
                                    )
                                }
                            )
                        }
                    }

                    ImportSourceTab.SPOTIFY_LINK -> {
                        ImportHeroCard(
                            icon = Icons.Default.Link,
                            title = stringResource(R.string.import_link_title),
                            description = stringResource(R.string.import_link_desc),
                            bottomPadding = bottomPadding
                        ) {
                            TextField(
                                value = linkInput,
                                onValueChange = { linkInput = it },
                                placeholder = { Text(stringResource(R.string.import_link_placeholder)) },
                                singleLine = true,
                                shape = MaterialTheme.shapes.large,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                trailingIcon = {
                                    if (linkInput.isNotEmpty()) {
                                        IconButton(onClick = { linkInput = "" }) {
                                            Icon(imageVector = Icons.Default.Clear, contentDescription = stringResource(R.string.common_clear))
                                        }
                                    } else {
                                        IconButton(onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clipText = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                            if (clipText.isNotBlank()) linkInput = clipText.trim()
                                        }) {
                                            Icon(imageVector = Icons.Default.ContentPaste, contentDescription = stringResource(R.string.import_link_paste))
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            ImportHeroButton(
                                icon = Icons.Default.Link,
                                label = stringResource(if (state.isFetchingLink) R.string.import_link_loading else R.string.import_link_load),
                                loading = state.isFetchingLink,
                                enabled = linkInput.isNotBlank() && !state.isFetchingLink,
                                onClick = { triggerLoadSpotifyLink(linkInput) }
                            )
                            if (state.isFetchingLink && state.fetchTracksText.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.import_spotify_loading_tracks, state.fetchTracksText),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    ImportSourceTab.FILE -> {
                        ImportHeroCard(
                            icon = Icons.Default.FileOpen,
                            title = stringResource(R.string.import_label_select_file),
                            description = stringResource(R.string.import_hint_formats),
                            bottomPadding = bottomPadding
                        ) {
                            ImportHeroButton(
                                icon = Icons.Default.FileOpen,
                                label = stringResource(R.string.import_label_choose_file),
                                loading = false,
                                enabled = true,
                                onClick = { filePickerLauncher.launch(arrayOf("application/json", "text/plain", "text/csv", "application/octet-stream", "*/*")) }
                            )
                        }
                    }
                }
            } else {
                ImportPlaylistReviewSection(
                    state = state,
                    isLoggedInYtm = isLoggedInYtm,
                    onChangeSource = { viewModel.clearLoadedSongs() },
                    onPlaylistNameChange = { viewModel.updatePlaylistName(it) },
                    onResolveSongs = {
                        viewModel.resolveSongs { matched, total ->
                            Toast.makeText(context, context.getString(R.string.imp_done, matched, total), Toast.LENGTH_LONG).show()
                        }
                    },
                    onSaveLocal = {
                        if (state.matchedTracks.isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.import_error_sync_first), Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.saveAsLocalPlaylist { count ->
                                Toast.makeText(context, context.getString(R.string.import_success_local_playlist, count), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onAddFavorites = {
                        if (state.matchedTracks.isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.imp_short_sync), Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.addToFavorites { count ->
                                Toast.makeText(context, context.getString(R.string.imp_likes_added, count), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onSaveYtm = {
                        if (!isLoggedInYtm) {
                            Toast.makeText(context, context.getString(R.string.import_error_login_for_ytm), Toast.LENGTH_LONG).show()
                        } else {
                            val appCtx = context.applicationContext
                            viewModel.saveToYtm { ok, count ->
                                Toast.makeText(appCtx, context.getString(if (ok) R.string.import_success_ytm else R.string.import_error_ytm_failed, count), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
    }

    if (showSpotifyLoginSheet) {
        SpotifyWebLoginSheet(
            onDismiss = { showSpotifyLoginSheet = false },
            onCookiesCaptured = { spDc, spKey ->
                showSpotifyLoginSheet = false
                viewModel.connectSpotifyWithCookies(
                    spDc = spDc,
                    spKey = spKey,
                    onSuccess = { name -> Toast.makeText(context, context.getString(R.string.import_spotify_connected_as, name), Toast.LENGTH_SHORT).show() },
                    onFailure = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                )
            }
        )
    }
}

@Composable
private fun ImportSourceSelector(
    activeTab: ImportSourceTab,
    onSelect: (ImportSourceTab) -> Unit
) {
    val tabs = listOf(
        Triple(ImportSourceTab.SPOTIFY_ACCOUNT, R.string.import_tab_spotify, Icons.Default.MusicNote),
        Triple(ImportSourceTab.SPOTIFY_LINK, R.string.import_tab_link, Icons.Default.Link),
        Triple(ImportSourceTab.FILE, R.string.import_tab_file, Icons.Default.FileOpen)
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        tabs.forEachIndexed { index, (tab, labelRes, icon) ->
            ToggleButton(
                checked = activeTab == tab,
                onCheckedChange = { onSelect(tab) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { role = Role.RadioButton }
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportHeroCard(
    icon: ImageVector,
    title: String,
    description: String,
    bottomPadding: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = bottomPadding)
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = title, style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text(text = description, style = MaterialTheme.typography.bodyMedium)
                }
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportHeroButton(
    icon: ImageVector,
    label: String,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val height = ButtonDefaults.MediumContainerHeight
    Button(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapesFor(height),
        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
        modifier = Modifier.fillMaxWidth().heightIn(min = height)
    ) {
        if (loading) {
            LoadingIndicator(modifier = Modifier.size(32.dp), color = LocalContentColor.current)
        } else {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(height)))
        }
        Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(height)))
        Text(text = label, style = ButtonDefaults.textStyleFor(height))
    }
}

@Composable
private fun ImportErrorBanner(message: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpotifyLibraryContent(
    state: ImportPlaylistUiState,
    displayName: String,
    avatarUrl: String?,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onLikedClick: () -> Unit,
    onPlaylistClick: (Int) -> Unit
) {
    val loadError = state.spotifyLoadError
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        item(key = "account") {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val avatarShape = MaterialShapes.Cookie9Sided.toShape()
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = rememberAvatarImageModel(avatarUrl),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(avatarShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(64.dp).clip(avatarShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    Text(
                        text = stringResource(R.string.import_spotify_connected_as, displayName),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    )
                    IconButton(onClick = onRefresh, enabled = !state.isLoadingPlaylists, shapes = IconButtonDefaults.shapes()) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = stringResource(R.string.import_spotify_refresh))
                    }
                    IconButton(onClick = onDisconnect, shapes = IconButtonDefaults.shapes()) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.import_spotify_disconnect))
                    }
                }
            }
        }

        item(key = "liked") {
            Card(
                onClick = onLikedClick,
                enabled = !state.isFetchingTracks,
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(imageVector = Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(32.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.import_spotify_liked_title), style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(text = stringResource(R.string.import_spotify_liked_sub), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (state.isFetchingTracks) {
            item(key = "fetching") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LoadingIndicator()
                    Text(
                        text = stringResource(R.string.import_spotify_loading_tracks, state.fetchTracksText),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "header") {
            Text(
                text = stringResource(R.string.import_spotify_playlists_header, state.spotifyPlaylists.size),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )
        }

        when {
            state.isLoadingPlaylists -> item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            loadError != null -> item(key = "error") { ImportErrorBanner(loadError) }
            state.spotifyPlaylists.isEmpty() -> item(key = "empty") {
                Text(
                    text = stringResource(R.string.import_spotify_empty_playlists),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> itemsIndexed(state.spotifyPlaylists, key = { index, pl -> "${pl.id}_$index" }) { index, pl ->
                SegmentedListItem(
                    onClick = { onPlaylistClick(index) },
                    enabled = !state.isFetchingTracks,
                    shapes = ListItemDefaults.segmentedShapes(index = index, count = state.spotifyPlaylists.size),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = {
                        if (!pl.imageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = rememberListImageModel(pl.imageUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.medium)
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = Icons.Default.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    },
                    supportingContent = {
                        val count = stringResource(R.string.import_spotify_tracks_count, pl.trackCount)
                        Text(
                            text = if (pl.ownerName.isNotBlank()) "$count • ${pl.ownerName}" else count,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = pl.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
