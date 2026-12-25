package com.example.tsuki.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.network.YouTubeAccountInfo
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.AccountPlaylistsHeader
import com.example.tsuki.ui.components.ArtistChannelsCarousel
import com.example.tsuki.ui.components.CommunityPlaylistEntry
import com.example.tsuki.ui.components.CommunityPlaylistsCarousel
import com.example.tsuki.ui.components.CompactTrackShelf
import com.example.tsuki.ui.components.FeaturedAlbumsCarousel
import com.example.tsuki.ui.components.MusicHeroCard
import com.example.tsuki.ui.components.MusicSectionHeader
import com.example.tsuki.ui.components.PlaylistCard
import com.example.tsuki.ui.components.QuickPicksHeroSection
import com.example.tsuki.ui.components.TrackCard
import com.example.tsuki.ui.components.WrappedHeaderButton
import com.example.tsuki.ui.components.rememberAvatarImageModel
import com.example.tsuki.ui.components.rememberTonalAvatarColorPair
import com.example.tsuki.ui.viewmodels.MusicFeedUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun MusicFeedHeader(
    headerTitle: String,
    weeklySongsCount: Int,
    headerWrappedReport: WrappedPeriodReport?,
    isLoggedIn: Boolean,
    accountInfo: YouTubeAccountInfo?,
    onOpenWrapped: (WrappedPeriodReport) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    onLoginClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (weeklySongsCount > 0) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pluralStringResource(R.plurals.music_weekly_songs_stat, weeklySongsCount, weeklySongsCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                headerWrappedReport?.let { targetReport ->
                    WrappedHeaderButton(
                        showNewIndicator = true,
                        onClick = { onOpenWrapped(targetReport) }
                    )
                }
                Surface(
                    onClick = onOpenSearch,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.music_search_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (isLoggedIn && accountInfo != null) {
                    val tonalPair = rememberTonalAvatarColorPair(accountInfo.name)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f), CircleShape)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(tonalPair.first)
                            .clickable(onClick = onOpenAccount),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!accountInfo.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = rememberAvatarImageModel(accountInfo.avatarUrl),
                                contentDescription = stringResource(R.string.home_account),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = accountInfo.name.trim().take(1).uppercase().ifEmpty { "U" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tonalPair.second
                            )
                        }
                    }
                } else {
                    AssistChip(
                        onClick = onLoginClick,
                        label = { Text(stringResource(R.string.music_connect), style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        shape = CircleShape
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.musicLoggedInFeedItems(
    feedState: MusicFeedUiState,
    heroTracks: List<MediaTrack>,
    rediscoverTracks: List<MediaTrack>,
    playlistsRowState: LazyListState,
    syncLikedEnabled: Boolean,
    isLoggedIn: Boolean,
    isOnline: Boolean,
    accountInfo: YouTubeAccountInfo?,
    playerController: PlayerController?,
    context: Context,
    onTrackClick: (MediaTrack) -> Unit,
    onExpandPlayer: () -> Unit,
    onLoginClick: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onSelectArtist: (String) -> Unit,
    onSelectAlbum: (MusicAlbumItem) -> Unit
) {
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
            val playbackPairFlow = remember(playerController) {
                playerController?.uiState
                    ?.map { (it.currentTrack?.let { t -> t.videoId ?: t.id }) to it.isPlaying }
                    ?.distinctUntilChanged()
            }
            val playbackPair = playbackPairFlow?.collectAsStateWithLifecycle(initialValue = null to false)?.value
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(
                    label = stringResource(R.string.music_for_you),
                    title = stringResource(if (feedState.hasQuickPicks) R.string.music_quick_picks else R.string.music_trending_title),
                    count = heroTracks.size,
                    onClick = {
                        if (playerController != null && heroTracks.isNotEmpty()) {
                            playerController.playQueue(heroTracks, 0, false)
                            onExpandPlayer()
                        }
                    }
                )
                QuickPicksHeroSection(
                    tracks = heroTracks,
                    currentTrackId = playbackPair?.first,
                    isPlaying = playbackPair?.second == true,
                    onPlay = { track ->
                        if (playerController != null) {
                            playerController.playWithRadio(track, false)
                            onExpandPlayer()
                        } else onTrackClick(track)
                    },
                    onTogglePlayPause = { playerController?.togglePlayPause() }
                )
            }
        }
    }

    musicDiscoveryItems(
        keyPrefix = "",
        communityPlaylists = feedState.communityPlaylists,
        featuredArtists = feedState.featuredArtists,
        featuredAlbums = feedState.featuredAlbums,
        playerController = playerController,
        onTrackClick = onTrackClick,
        onExpandPlayer = onExpandPlayer,
        onOpenPlaylist = onOpenPlaylist,
        onSelectArtist = onSelectArtist,
        onSelectAlbum = onSelectAlbum,
        includeAccountPlaylists = true,
        likedTracks = feedState.likedTracks,
        userPlaylists = feedState.userPlaylists,
        playlistsRowState = playlistsRowState,
        syncLikedEnabled = syncLikedEnabled,
        isLoggedIn = isLoggedIn,
        accountInfo = accountInfo,
        context = context,
        onOpenAccount = onOpenAccount
    )

    itemsIndexed(feedState.restSections, key = { rIdx, section -> "pers_${section.title}_$rIdx" }, contentType = { _, _ -> "pers_section" }) { rIdx, section ->
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            MusicSectionHeader(label = "YouTube Music", title = section.title, count = section.tracks.size, onClick = {
                if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
            })
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(section.tracks, key = { tIdx, track -> "pers_${section.title}_${track.id}_${rIdx}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                    TrackCard(track = track, onClick = {
                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                    })
                }
            }
        }
    }

    if (rediscoverTracks.size >= 2) {
        item(key = "forgotten_or_rediscover", contentType = "tracks_row") {
            val useForgottenLabels = feedState.forgottenTracks.isNotEmpty()
            val shelfTitle = stringResource(if (useForgottenLabels) R.string.music_forgotten_title else R.string.music_keep_listening_title)
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(
                    label = stringResource(if (useForgottenLabels) R.string.music_forgotten_kicker else R.string.music_keep_listening_kicker),
                    title = shelfTitle,
                    count = rediscoverTracks.size,
                    onClick = {
                        if (playerController != null) {
                            playerController.playQueue(rediscoverTracks, 0, false, queueTitle = shelfTitle)
                            onExpandPlayer()
                        }
                    }
                )
                CompactTrackShelf(
                    tracks = rediscoverTracks,
                    onTrackClick = { track ->
                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                    }
                )
            }
        }
    }

    itemsIndexed(feedState.extraPersonalized, key = { eIdx, section -> "pers_extra_${section.title}_$eIdx" }, contentType = { _, _ -> "pers_section" }) { eIdx, section ->
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            MusicSectionHeader(label = "YouTube Music", title = section.title, count = section.tracks.size, onClick = {
                if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
            })
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(section.tracks, key = { tIdx, track -> "pers_ex_${section.title}_${track.id}_${eIdx}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                    TrackCard(track = track, onClick = {
                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                    })
                }
            }
        }
    }

    if (feedState.adaptiveSections.isNotEmpty()) {
        itemsIndexed(feedState.adaptiveSections, key = { aIdx, section -> "adapt_${section.title}_$aIdx" }, contentType = { _, _ -> "adaptive_section" }) { aIdx, section ->
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_for_you), title = section.title, count = section.tracks.size, onClick = {
                    if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                })
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(section.tracks, key = { tIdx, track -> "adapt_${aIdx}_${track.id}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                        TrackCard(
                            track = track,
                            onClick = { if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track) },
                            onPlayRadio = {
                                if (!isOnline) {
                                    Toast.makeText(context, context.getString(R.string.common_no_connection), Toast.LENGTH_SHORT).show()
                                } else if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() }
                            }
                        )
                    }
                }
            }
        }
    }

    if (feedState.similarSections.isNotEmpty()) {
        val section = feedState.similarSections.first()
        item(key = "similar_${section.title}", contentType = "tracks_row") {
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_similar), title = section.title, count = section.tracks.size, onClick = {
                    if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                })
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(section.tracks, key = { tIdx, track -> "sim_${section.title}_${track.id}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                        TrackCard(
                            track = track,
                            onClick = { if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track) },
                            onPlayRadio = {
                                if (!isOnline) {
                                    Toast.makeText(context, context.getString(R.string.common_no_connection), Toast.LENGTH_SHORT).show()
                                } else if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() }
                            }
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.musicGuestFeedItems(
    feedState: MusicFeedUiState,
    guestHeroTracks: List<MediaTrack>,
    guestHeroSlice: List<MediaTrack>,
    effectiveHistoryTracks: List<MediaTrack>,
    playerController: PlayerController?,
    onTrackClick: (MediaTrack) -> Unit,
    onExpandPlayer: () -> Unit,
    onLoginClick: () -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onSelectArtist: (String) -> Unit,
    onSelectAlbum: (MusicAlbumItem) -> Unit
) {
    if (guestHeroTracks.isNotEmpty()) {
        item(key = "guest_hero", contentType = "hero") {
            val guestHeroTitle = if (effectiveHistoryTracks.isNotEmpty()) stringResource(R.string.music_recently_played) else stringResource(R.string.music_made_for_you)
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_for_you), title = guestHeroTitle, count = guestHeroTracks.size, onClick = {
                    if (playerController != null) { playerController.playQueue(guestHeroTracks, 0, false); onExpandPlayer() }
                })
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(guestHeroSlice, key = { i, track -> "ghero_${track.id}_$i" }, contentType = { _, _ -> "hero_card" }) { _, track ->
                        MusicHeroCard(track = track, onClick = {
                            if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                        })
                    }
                }
            }
        }
    }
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
    musicDiscoveryItems(
        keyPrefix = "guest_",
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
    if (feedState.adaptiveSections.isNotEmpty()) {
        itemsIndexed(feedState.adaptiveSections, key = { aIdx, section -> "guest_adapt_${section.title}_$aIdx" }, contentType = { _, _ -> "adaptive_section" }) { aIdx, section ->
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_for_you), title = section.title, count = section.tracks.size, onClick = {
                    if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                })
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(section.tracks, key = { tIdx, track -> "gadapt_${aIdx}_${track.id}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                        TrackCard(track = track, onClick = {
                            if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                        })
                    }
                }
            }
        }
    }
}

private fun LazyListScope.musicDiscoveryItems(
    keyPrefix: String,
    communityPlaylists: List<CommunityPlaylistEntry>,
    featuredArtists: List<com.example.tsuki.network.MusicArtistItem>,
    featuredAlbums: List<MusicAlbumItem>,
    playerController: PlayerController?,
    onTrackClick: (MediaTrack) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onSelectArtist: (String) -> Unit,
    onSelectAlbum: (MusicAlbumItem) -> Unit,
    includeAccountPlaylists: Boolean = false,
    likedTracks: List<MediaTrack> = emptyList(),
    userPlaylists: List<TSukiPlaylist> = emptyList(),
    playlistsRowState: LazyListState? = null,
    syncLikedEnabled: Boolean = true,
    isLoggedIn: Boolean = false,
    accountInfo: YouTubeAccountInfo? = null,
    context: Context? = null,
    onOpenAccount: () -> Unit = {}
) {
    if (communityPlaylists.isNotEmpty()) {
        item(key = "${keyPrefix}community_playlists", contentType = "community_playlists") {
            Column(modifier = Modifier.padding(bottom = 20.dp, top = if (keyPrefix.isNotEmpty()) 12.dp else 0.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_community_kicker), title = stringResource(R.string.music_community_title), count = communityPlaylists.size)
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
        item(key = "${keyPrefix}featured_artists", contentType = "artists_row") {
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_artists_kicker), title = stringResource(R.string.music_artists_title), count = featuredArtists.size)
                ArtistChannelsCarousel(artists = featuredArtists, onArtistClick = { onSelectArtist(it.browseId) })
            }
        }
    }
    if (includeAccountPlaylists && (likedTracks.isNotEmpty() || userPlaylists.isNotEmpty()) && context != null && playlistsRowState != null) {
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
                AccountPlaylistsHeader(avatarUrl = accountInfo?.avatarUrl, accountName = accountInfo?.name, onClick = onOpenAccount)
                LazyRow(state = playlistsRowState, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(displayPlaylists, key = { pIdx, playlist -> "pl_${playlist.id}_$pIdx" }, contentType = { _, _ -> "playlist_card" }) { _, playlist ->
                        PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                    }
                }
            }
        }
    }
    if (featuredAlbums.isNotEmpty()) {
        item(key = "${keyPrefix}featured_albums", contentType = "albums_row") {
            Column(modifier = Modifier.padding(bottom = 20.dp)) {
                MusicSectionHeader(label = stringResource(R.string.music_albums_kicker), title = stringResource(R.string.music_albums_title), count = featuredAlbums.size)
                FeaturedAlbumsCarousel(albums = featuredAlbums, onAlbumClick = onSelectAlbum)
            }
        }
    }
}
