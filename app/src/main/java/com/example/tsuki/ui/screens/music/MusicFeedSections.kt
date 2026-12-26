package com.example.tsuki.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.tsukiSharedBounds
import com.example.tsuki.ui.player.rememberReducedMotion
import java.util.Calendar
import kotlinx.coroutines.delay
import androidx.compose.material3.IconButton
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.network.YouTubeAccountInfo
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.ArtistChannelsCarousel
import com.example.tsuki.ui.components.CommunityPlaylistEntry
import com.example.tsuki.ui.components.CommunityPlaylistsCarousel
import com.example.tsuki.ui.components.FeaturedAlbumsCarousel
import com.example.tsuki.ui.components.MusicSectionHeader
import com.example.tsuki.ui.components.PlaylistCard
import com.example.tsuki.ui.components.QuickPicksHeroSection
import com.example.tsuki.ui.components.PagedTrackShelf
import com.example.tsuki.ui.components.SegmentedTrackList
import com.example.tsuki.ui.components.TrackCard
import com.example.tsuki.ui.components.rememberAvatarImageModel
import com.example.tsuki.ui.components.rememberTonalAvatarColorPair
import com.example.tsuki.ui.viewmodels.FeedShelf
import com.example.tsuki.ui.viewmodels.FeedShelfKind
import com.example.tsuki.ui.viewmodels.MusicFeedUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
private fun MusicHeaderTitle(name: String?, modifier: Modifier = Modifier) {
    val reducedMotion = rememberReducedMotion()
    var showGreeting by rememberSaveable { mutableStateOf(true) }
    val greetingRes = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..5 -> R.string.music_greeting_night
            in 6..11 -> R.string.music_greeting_morning
            in 12..18 -> R.string.music_greeting_afternoon
            else -> R.string.music_greeting_evening
        }
    }
    LaunchedEffect(Unit) {
        if (showGreeting) {
            delay(3500L)
            showGreeting = false
        }
    }
    AnimatedContent(
        targetState = showGreeting,
        transitionSpec = {
            val fade = fadeIn(M3MotionTokens.effectsDefault()) togetherWith fadeOut(M3MotionTokens.effectsFast())
            if (reducedMotion) {
                fade
            } else {
                (fadeIn(M3MotionTokens.effectsDefault()) + slideInVertically(M3MotionTokens.spatialGentle()) { it / 2 }) togetherWith
                    (fadeOut(M3MotionTokens.effectsFast()) + slideOutVertically(M3MotionTokens.spatialGentle()) { -it / 2 })
            }
        },
        contentAlignment = Alignment.CenterStart,
        label = "musicHeaderTitle",
        modifier = modifier
    ) { shown ->
        val greeting = stringResource(greetingRes)
        Text(
            text = when {
                !shown -> stringResource(R.string.music_title)
                name != null -> stringResource(R.string.music_greeting_personalized, greeting, name)
                else -> greeting
            },
            style = if (shown) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.headlineMediumEmphasized,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MusicFeedHeader(
    updateAvailable: Boolean,
    onOpenUpdate: () -> Unit,
    isLoggedIn: Boolean,
    accountInfo: YouTubeAccountInfo?,
    onOpenSearch: () -> Unit,
    onOpenRadioBuilder: () -> Unit,
    onOpenAccount: () -> Unit,
    onLoginClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MusicHeaderTitle(
            name = accountInfo?.name?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() },
            modifier = Modifier.weight(1f)
        )
        AnimatedVisibility(
            visible = updateAvailable,
            enter = scaleIn(M3MotionTokens.spatialDefault()) + fadeIn(M3MotionTokens.effectsDefault()),
            exit = scaleOut(M3MotionTokens.spatialDefault()) + fadeOut(M3MotionTokens.effectsFast())
        ) {
            Surface(
                onClick = onOpenUpdate,
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .size(48.dp)
                    .padding(4.dp)
                    .semantics { role = Role.Button }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.upd_notif_label),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Surface(
            onClick = onOpenRadioBuilder,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(48.dp)
                .semantics { role = Role.Button }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = stringResource(R.string.radio_builder_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Surface(
            onClick = onOpenSearch,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .tsukiSharedBounds("music_search_field", CircleShape)
                .size(48.dp)
                .semantics { role = Role.Button }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.music_search_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (isLoggedIn && accountInfo != null) {
            val tonalPair = rememberTonalAvatarColorPair(accountInfo.name)
            val accountLabel = stringResource(R.string.home_account)
            IconButton(
                onClick = onOpenAccount,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = accountLabel }
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tonalPair.first),
                    contentAlignment = Alignment.Center
                ) {
                    if (!accountInfo.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = rememberAvatarImageModel(accountInfo.avatarUrl),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = accountInfo.name.trim().take(1).uppercase().ifEmpty { "U" },
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = tonalPair.second
                        )
                    }
                }
            }
        } else {
            TextButton(onClick = onLoginClick) {
                Text(stringResource(R.string.music_connect), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun MusicWeeklyWrappedChip(onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(R.string.music_wrapped_badge)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Leaderboard,
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize)
            )
        },
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

internal fun LazyListScope.musicFeedItems(
    feedState: MusicFeedUiState,
    heroTracks: List<MediaTrack>,
    heroTitleRes: Int,
    recentTracks: List<MediaTrack>,
    shelves: List<FeedShelf>,
    playlistsRowState: LazyListState,
    syncLikedEnabled: Boolean,
    isLoggedIn: Boolean,
    playerController: PlayerController?,
    context: Context,
    onTrackClick: (MediaTrack) -> Unit,
    onExpandPlayer: () -> Unit,
    onLoginClick: () -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onSelectArtist: (String) -> Unit,
    onSelectAlbum: (MusicAlbumItem) -> Unit
) {
    val playTrack: (MediaTrack) -> Unit = { track ->
        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
    }
    val playAll: (List<MediaTrack>, String) -> Unit = { tracks, title ->
        if (playerController != null) { playerController.playQueue(tracks, 0, false, queueTitle = title); onExpandPlayer() }
    }
    val togglePlayPause: () -> Unit = { playerController?.togglePlayPause() }

    if (feedState.isSessionExpired) {
        item(key = "session_expired", contentType = "banner") {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.music_session_expired), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                    TextButton(onClick = onLoginClick) { Text(stringResource(R.string.music_connect)) }
                }
            }
        }
    }

    if (heroTracks.isNotEmpty()) {
        item(key = "quick_picks_hero_carousel", contentType = "quick_picks") {
            val playbackPair = rememberPlaybackPair(playerController)
            val heroTitle = stringResource(heroTitleRes)
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(title = heroTitle, onClick = { playAll(heroTracks, heroTitle) })
                QuickPicksHeroSection(
                    tracks = heroTracks,
                    currentTrackId = playbackPair.first,
                    isPlaying = playbackPair.second,
                    onPlay = playTrack,
                    onTogglePlayPause = togglePlayPause
                )
            }
        }
    }

    if (!isLoggedIn) {
        item(key = "cta_connect", contentType = "cta") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(36.dp)) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.music_connect_mixes), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(R.string.music_connect_mixes_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AssistChip(onClick = onLoginClick, label = { Text(stringResource(R.string.music_connect)) }, leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }, shape = CircleShape)
                }
            }
        }
    }

    if (recentTracks.isNotEmpty()) {
        item(key = "recently_played", contentType = "recent_tracks") {
            val recentTitle = stringResource(R.string.music_recently_played)
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(title = recentTitle, onClick = { playAll(recentTracks, recentTitle) })
                SegmentedTrackList(
                    tracks = recentTracks,
                    onPlay = playTrack,
                    onTogglePlayPause = togglePlayPause,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }

    if (isLoggedIn) {
        musicAccountPlaylistsItem(
            likedTracks = feedState.likedTracks,
            userPlaylists = feedState.userPlaylists,
            playlistsRowState = playlistsRowState,
            syncLikedEnabled = syncLikedEnabled,
            isLoggedIn = isLoggedIn,
            context = context,
            onOpenPlaylist = onOpenPlaylist
        )
    }

    musicDiscoveryItems(
        communityPlaylists = feedState.communityPlaylists,
        featuredArtists = feedState.featuredArtists,
        featuredAlbums = feedState.featuredAlbums,
        playerController = playerController,
        onTrackClick = onTrackClick,
        onExpandPlayer = onExpandPlayer,
        onOpenPlaylist = onOpenPlaylist,
        onSelectArtist = onSelectArtist,
        onSelectAlbum = onSelectAlbum
    )

    items(shelves, key = { "shelf_${it.key}" }, contentType = { if (it.asList) "shelf_list" else "shelf_cards" }) { shelf ->
        val title = when (shelf.kind) {
            FeedShelfKind.FORGOTTEN -> stringResource(R.string.music_forgotten_title)
            FeedShelfKind.KEEP_LISTENING -> stringResource(R.string.music_keep_listening_title)
            FeedShelfKind.TRENDING -> stringResource(R.string.music_trending_title)
            FeedShelfKind.SECTION -> shelf.title
        }
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            MusicSectionHeader(
                title = title,
                onClick = { playAll(shelf.tracks, title) }
            )
            if (shelf.asList) {
                PagedTrackShelf(tracks = shelf.tracks, onPlay = playTrack, onTogglePlayPause = togglePlayPause)
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(shelf.tracks, key = { it.videoId ?: it.id }, contentType = { "track_card" }) { track ->
                        TrackCard(track = track, onClick = { playTrack(track) })
                    }
                }
            }
        }
    }
}

private fun LazyListScope.musicDiscoveryItems(
    communityPlaylists: List<CommunityPlaylistEntry>,
    featuredArtists: List<com.example.tsuki.network.MusicArtistItem>,
    featuredAlbums: List<MusicAlbumItem>,
    playerController: PlayerController?,
    onTrackClick: (MediaTrack) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onSelectArtist: (String) -> Unit,
    onSelectAlbum: (MusicAlbumItem) -> Unit
) {
    if (communityPlaylists.isNotEmpty()) {
        item(key = "community_playlists", contentType = "community_playlists") {
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(title = stringResource(R.string.music_community_title))
                CommunityPlaylistsCarousel(
                    entries = communityPlaylists,
                    onOpenPlaylist = onOpenPlaylist,
                    onPlayPlaylist = { entry ->
                        if (entry.previewTracks.isNotEmpty() && playerController != null) {
                            playerController.playQueue(entry.previewTracks, 0, false, queueTitle = entry.playlist.title)
                            onExpandPlayer()
                        } else onOpenPlaylist(entry.playlist)
                    },
                    onPlayRadio = { entry ->
                        if (entry.previewTracks.isNotEmpty() && playerController != null) {
                            playerController.playWithRadio(entry.previewTracks.first(), false)
                            onExpandPlayer()
                        } else onOpenPlaylist(entry.playlist)
                    },
                    onPlayTrack = { track, tracks ->
                        if (playerController != null) {
                            val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            playerController.playQueue(tracks, idx, false)
                            onExpandPlayer()
                        } else onTrackClick(track)
                    }
                )
            }
        }
    }
    if (featuredArtists.isNotEmpty()) {
        item(key = "featured_artists", contentType = "artists_row") {
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(title = stringResource(R.string.music_artists_title))
                ArtistChannelsCarousel(artists = featuredArtists, onArtistClick = { onSelectArtist(it.browseId) })
            }
        }
    }
    if (featuredAlbums.isNotEmpty()) {
        item(key = "featured_albums", contentType = "albums_row") {
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(title = stringResource(R.string.music_albums_title))
                FeaturedAlbumsCarousel(albums = featuredAlbums, onAlbumClick = onSelectAlbum)
            }
        }
    }
}

private fun LazyListScope.musicAccountPlaylistsItem(
    likedTracks: List<MediaTrack>,
    userPlaylists: List<TSukiPlaylist>,
    playlistsRowState: LazyListState,
    syncLikedEnabled: Boolean,
    isLoggedIn: Boolean,
    context: Context,
    onOpenPlaylist: (TSukiPlaylist) -> Unit
) {
    if (likedTracks.isNotEmpty() || userPlaylists.isNotEmpty()) {
        item(key = "account_playlists", contentType = "account_playlists") {
            val favTitle = stringResource(R.string.auto_favorites)
            val displayPlaylists = remember(likedTracks, userPlaylists, syncLikedEnabled, isLoggedIn, favTitle) {
                buildList {
                    if (likedTracks.isNotEmpty()) add(
                        TSukiPlaylist(
                            id = "LM",
                            title = favTitle,
                            subtitle = if (syncLikedEnabled && isLoggedIn) context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_ytm), context.resources.getQuantityString(R.plurals.songs_count, likedTracks.size, likedTracks.size)) else context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_local_items), context.resources.getQuantityString(R.plurals.songs_count, likedTracks.size, likedTracks.size)),
                            thumbnailUrl = likedTracks.firstOrNull()?.artworkUrl
                        )
                    )
                    addAll(userPlaylists)
                }
            }
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(title = stringResource(R.string.auto_playlists))
                LazyRow(state = playlistsRowState, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(displayPlaylists, key = { pIdx, playlist -> "pl_${playlist.id}_$pIdx" }, contentType = { _, _ -> "playlist_card" }) { _, playlist ->
                        PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberPlaybackPair(playerController: PlayerController?): Pair<String?, Boolean> {
    val flow = remember(playerController) {
        playerController?.uiState
            ?.map { (it.currentTrack?.let { t -> t.videoId ?: t.id }) to it.isPlaying }
            ?.distinctUntilChanged()
    }
    return flow?.collectAsStateWithLifecycle(initialValue = null to false)?.value ?: (null to false)
}
