package com.example.tsuki.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.spotify.SpotifyDeepLinkBus
import com.example.tsuki.ui.components.SpotifyWebLoginSheet
import com.example.tsuki.ui.components.rememberAvatarImageModel
import com.example.tsuki.ui.components.rememberListImageModel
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
                title = { Text(text = stringResource(R.string.import_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.import_label_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                modifier = Modifier.statusBarsPadding()
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)) {
            if (state.importedSongs.isEmpty()) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    val tabs = listOf(
                        Triple(ImportSourceTab.SPOTIFY_ACCOUNT, R.string.import_tab_spotify, Icons.Default.MusicNote),
                        Triple(ImportSourceTab.SPOTIFY_LINK, R.string.import_tab_link, Icons.Default.Link),
                        Triple(ImportSourceTab.FILE, R.string.import_tab_file, Icons.Default.FileOpen)
                    )
                    tabs.forEachIndexed { index, (tab, labelRes, icon) ->
                        SegmentedButton(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                            icon = { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        ) {
                            Text(text = stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                when (activeTab) {
                    ImportSourceTab.SPOTIFY_ACCOUNT -> {
                        if (!spotifyAuthState.isConnected) {
                            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(text = stringResource(R.string.import_spotify_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(text = stringResource(R.string.import_spotify_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(14.dp))
                                        if (!state.spotifyAuthError.isNullOrBlank()) {
                                            Card(shape = MaterialTheme.shapes.small, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                                Text(text = state.spotifyAuthError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
                                            }
                                        }
                                        Button(
                                            onClick = { if (!state.isAuthenticating) showSpotifyLoginSheet = true },
                                            enabled = !state.isAuthenticating,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (state.isAuthenticating) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.import_spotify_connecting))
                                            } else {
                                                Icon(imageVector = Icons.Default.MusicNote, contentDescription = null)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.import_spotify_connect))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (!spotifyAuthState.avatarUrl.isNullOrBlank()) {
                                            AsyncImage(model = rememberAvatarImageModel(spotifyAuthState.avatarUrl), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(42.dp).clip(CircleShape))
                                        } else {
                                            Box(modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                                Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.import_spotify_connected_as, spotifyAuthState.displayName.ifBlank { spotifyAuthState.userId.ifBlank { "Spotify" } }),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { viewModel.refreshSpotifyPlaylists() }, enabled = !state.isLoadingPlaylists) {
                                            Icon(imageVector = Icons.Default.Refresh, contentDescription = stringResource(R.string.import_spotify_refresh))
                                        }
                                        IconButton(onClick = { viewModel.disconnectSpotify() }) {
                                            Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.import_spotify_disconnect))
                                        }
                                    }
                                }
                                if (state.isFetchingTracks) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                                    Text(text = stringResource(R.string.import_spotify_loading_tracks, state.fetchTracksText), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable(enabled = !state.isFetchingTracks) {
                                            viewModel.loadSpotifyLikedSongs(
                                                defaultTitle = context.getString(R.string.import_spotify_liked_title),
                                                onSuccess = {},
                                                onEmpty = { Toast.makeText(context, context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_SHORT).show() },
                                                onError = { msg -> Toast.makeText(context, msg ?: "Error", Toast.LENGTH_LONG).show() }
                                            )
                                        }
                                ) {
                                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                            Icon(imageVector = Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = stringResource(R.string.import_spotify_liked_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                            Text(text = stringResource(R.string.import_spotify_liked_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                                        }
                                    }
                                }
                                Text(text = stringResource(R.string.import_spotify_playlists_header, state.spotifyPlaylists.size), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 4.dp))
                                when {
                                    state.isLoadingPlaylists -> Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                    state.spotifyLoadError != null -> Text(text = state.spotifyLoadError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
                                    state.spotifyPlaylists.isEmpty() -> Text(text = stringResource(R.string.import_spotify_empty_playlists), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                                    else -> LazyColumn(modifier = Modifier.fillMaxSize().weight(1f), contentPadding = PaddingValues(bottom = 120.dp, top = 4.dp)) {
                                        itemsIndexed(state.spotifyPlaylists, key = { index, pl -> "${pl.id}_$index" }) { _, pl ->
                                            Card(
                                                shape = RoundedCornerShape(14.dp),
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable(enabled = !state.isFetchingTracks) {
                                                        viewModel.loadSpotifyPlaylistTracks(
                                                            playlist = pl,
                                                            onSuccess = {},
                                                            onEmpty = { Toast.makeText(context, context.getString(R.string.import_error_no_valid_tracks), Toast.LENGTH_SHORT).show() },
                                                            onError = { msg -> Toast.makeText(context, msg ?: "Error", Toast.LENGTH_LONG).show() }
                                                        )
                                                    }
                                            ) {
                                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    if (!pl.imageUrl.isNullOrBlank()) {
                                                        AsyncImage(model = rememberListImageModel(pl.imageUrl), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                                                    } else {
                                                        Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                                                            Icon(imageVector = Icons.Default.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(text = pl.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(
                                                            text = buildString {
                                                                append(context.getString(R.string.import_spotify_tracks_count, pl.trackCount))
                                                                if (pl.ownerName.isNotBlank()) { append(" • "); append(pl.ownerName) }
                                                            },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ImportSourceTab.SPOTIFY_LINK -> {
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(text = stringResource(R.string.import_link_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = stringResource(R.string.import_link_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedTextField(
                                        value = linkInput,
                                        onValueChange = { linkInput = it },
                                        placeholder = { Text(stringResource(R.string.import_link_placeholder)) },
                                        singleLine = true,
                                        trailingIcon = {
                                            if (linkInput.isNotEmpty()) {
                                                IconButton(onClick = { linkInput = "" }) { Icon(imageVector = Icons.Default.Clear, contentDescription = null) }
                                            } else {
                                                IconButton(onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    val clipText = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                                    if (clipText.isNotBlank()) linkInput = clipText.trim()
                                                }) {
                                                    Icon(imageVector = Icons.Default.ContentPaste, contentDescription = null)
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(onClick = { triggerLoadSpotifyLink(linkInput) }, enabled = linkInput.isNotBlank() && !state.isFetchingLink, modifier = Modifier.fillMaxWidth()) {
                                        if (state.isFetchingLink) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.import_link_loading))
                                        } else {
                                            Icon(imageVector = Icons.Default.Link, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.import_link_load))
                                        }
                                    }
                                    if (state.isFetchingLink && state.fetchTracksText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(text = stringResource(R.string.import_spotify_loading_tracks, state.fetchTracksText), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    ImportSourceTab.FILE -> {
                        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(text = stringResource(R.string.import_label_select_file), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = stringResource(R.string.import_hint_formats), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { filePickerLauncher.launch(arrayOf("application/json", "text/plain", "text/csv", "application/octet-stream", "*/*")) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(imageVector = Icons.Default.FileOpen, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.import_label_choose_file))
                                }
                            }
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
