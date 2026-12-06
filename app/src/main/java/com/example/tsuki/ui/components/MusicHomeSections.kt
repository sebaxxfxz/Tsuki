package com.example.tsuki.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.ui.res.pluralStringResource
import com.example.tsuki.R
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.ui.theme.CardHeroShape
import com.example.tsuki.ui.theme.LocalThumbCornerDp

const val HI_RES_ARTWORK_PX = 1200
const val DATA_SAVER_ARTWORK_PX = 544
const val COMPACT_ARTWORK_PX = 360
const val LIST_ARTWORK_PX = 320
const val AVATAR_ARTWORK_PX = 160
private val ytimgLowResPattern = Regex("/(default|mqdefault)\\.jpg")
private val ytimgAnyThumbPattern = Regex("/(default|mqdefault|hqdefault|sddefault|maxresdefault)\\.(jpg|webp)(\\?.*)?$")
private val gcuSizePattern = Regex("=w(\\d+)-h(\\d+)")
private val gcuSquarePattern = Regex("=s(\\d+)")

fun upgradeImageUrl(
    url: String?,
    targetPx: Int = HI_RES_ARTWORK_PX
): String? {
    if (url.isNullOrBlank()) return url
    var result = url
    if (result.contains("i.ytimg.com/vi/")) {
        result = result.replace(ytimgLowResPattern, "/hqdefault.jpg")
    }
    if (result.contains("googleusercontent.com") || result.contains("ggpht.com")) {
        result = result.replace(gcuSizePattern) { match ->
            val w = match.groupValues[1].toIntOrNull() ?: targetPx
            val h = match.groupValues[2].toIntOrNull() ?: targetPx
            if (targetPx < HI_RES_ARTWORK_PX) {
                "=w$targetPx-h$targetPx"
            } else if (w < targetPx || h < targetPx) {
                "=w${maxOf(w, targetPx)}-h${maxOf(h, targetPx)}"
            } else {
                match.value
            }
        }
        result = result.replace(gcuSquarePattern) { match ->
            val s = match.groupValues[1].toIntOrNull() ?: targetPx
            if (targetPx < HI_RES_ARTWORK_PX) {
                "=s$targetPx"
            } else if (s < targetPx) {
                "=s$targetPx"
            } else {
                match.value
            }
        }
    }
    return result
}

fun artworkCandidateUrls(url: String?): List<String> {
    if (url.isNullOrBlank()) return emptyList()
    if (url.contains("i.ytimg.com/vi/") || url.contains("i.ytimg.com/vi_webp/")) {
        val match = ytimgAnyThumbPattern.find(url)
        if (match != null) {
            val ext = match.groupValues[2]
            return listOf(
                url.replace(ytimgAnyThumbPattern, "/maxresdefault.$ext"),
                url.replace(ytimgAnyThumbPattern, "/sddefault.$ext"),
                url.replace(ytimgAnyThumbPattern, "/hqdefault.$ext"),
                url
            ).distinct()
        }
    }
    return listOfNotNull(upgradeImageUrl(url, HI_RES_ARTWORK_PX), url).distinct()
}

private val ytThumbRegex = Regex("/(hqdefault|sddefault|maxresdefault)\\.jpg")
private val playlistSafeIdRegex = Regex("[^A-Za-z0-9_-]")

fun optimizeListThumbnail(url: String?): String? {
    if (url.isNullOrBlank()) return url
    var result = url
    if (result.contains("i.ytimg.com/vi/")) {
        result = result.replace(ytThumbRegex, "/mqdefault.jpg")
    }
    if (result.contains("googleusercontent.com") || result.contains("ggpht.com")) {
        result = result.replace(gcuSizePattern, "=w320-h320")
        result = result.replace(gcuSquarePattern, "=s320")
    }
    return result
}

fun listImageDiskCacheKey(url: String?): String? = optimizeListThumbnail(url) ?: url

fun optimizeAvatarThumbnail(url: String?): String? {
    if (url.isNullOrBlank()) return url
    var result = url
    if (result.contains("i.ytimg.com/vi/")) {
        result = result.replace(ytThumbRegex, "/mqdefault.jpg")
    }
    if (result.contains("googleusercontent.com") || result.contains("ggpht.com")) {
        result = result.replace(gcuSizePattern, "=w${AVATAR_ARTWORK_PX}-h${AVATAR_ARTWORK_PX}")
        result = result.replace(gcuSquarePattern, "=s$AVATAR_ARTWORK_PX")
    }
    return result
}

fun buildHiResImageRequest(
    context: android.content.Context,
    url: String,
    compact: Boolean = false,
    dataSaver: Boolean = com.example.tsuki.network.AudioQualityPolicy.dataSaverActive,
    crossfadeMs: Int = if (compact) 0 else 120
): ImageRequest {
    val targetPx = if (compact) COMPACT_ARTWORK_PX else HI_RES_ARTWORK_PX
    val upgraded = upgradeImageUrl(url, targetPx)
    return ImageRequest.Builder(context)
        .data(upgraded)
        .size(targetPx)
        .memoryCacheKey("${upgraded}_$targetPx")
        .diskCacheKey(upgraded)
        .crossfade(crossfadeMs)
        .build()
}

@Composable
fun rememberHiResImageModel(
    url: String?,
    compact: Boolean = false,
    crossfadeMs: Int = if (compact) 0 else 120
): Any? {
    val context = LocalContext.current
    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    return remember(url, compact, dataSaver, crossfadeMs) {
        if (url.isNullOrBlank()) null
        else buildHiResImageRequest(
            context = context,
            url = url,
            compact = compact,
            dataSaver = dataSaver,
            crossfadeMs = crossfadeMs
        )
    }
}

fun playlistCoverFile(context: android.content.Context, playlistId: String): java.io.File {
    val safe = playlistId.replace(playlistSafeIdRegex, "_")
    return java.io.File(java.io.File(context.filesDir, "playlist_covers"), "$safe.jpg")
}

@Composable
fun rememberPlaylistCoverModel(playlistId: String, thumbnailUrl: String?): Any? {
    val context = LocalContext.current
    val custom = remember(playlistId) {
        playlistCoverFile(context, playlistId).takeIf { it.exists() }
    }
    val remote = rememberHiResImageModel(thumbnailUrl)
    return custom ?: remote
}

@Composable
fun rememberListImageModel(url: String?): Any? {
    val context = LocalContext.current
    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    return remember(url, dataSaver) {
        if (url.isNullOrBlank()) null
        else {
            val optimized = optimizeListThumbnail(url) ?: url
            val tier = if (dataSaver) "ds" else "std"
            ImageRequest.Builder(context)
                .data(optimized)
                .size(LIST_ARTWORK_PX, LIST_ARTWORK_PX)
                .memoryCacheKey("${optimized}_${LIST_ARTWORK_PX}_$tier")
                .diskCacheKey(listImageDiskCacheKey(url))
                .crossfade(120)
                .build()
        }
    }
}

@Composable
fun rememberAvatarImageModel(url: String?): Any? {
    val context = LocalContext.current
    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    return remember(url, dataSaver) {
        if (url.isNullOrBlank()) null
        else {
            val optimized = optimizeAvatarThumbnail(url) ?: url
            val tier = if (dataSaver) "ds" else "std"
            ImageRequest.Builder(context)
                .data(optimized)
                .size(AVATAR_ARTWORK_PX, AVATAR_ARTWORK_PX)
                .memoryCacheKey("${optimized}_${AVATAR_ARTWORK_PX}_$tier")
                .diskCacheKey(optimized)
                .crossfade(120)
                .build()
        }
    }
}

@Composable
fun MusicHomeSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "music_skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(M3MotionTokens.DurationExtraLong2), RepeatMode.Reverse),
        label = "pulse"
    )
    Column(modifier = modifier.padding(bottom = 24.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .size(width = 92.dp, height = 32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = pulse))
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .size(width = 160.dp, height = 18.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulse))
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .size(width = 220.dp, height = 28.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulse * 0.85f))
        )
        Spacer(Modifier.height(16.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(3) { _ ->
                Box(
                    Modifier
                        .size(width = 260.dp, height = 340.dp)
                        .clip(CardHeroShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = pulse))
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(4) { _ ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .size(148.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = pulse * 0.9f))
                    )
                    Box(
                        Modifier
                            .size(width = 110.dp, height = 12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulse * 0.7f))
                    )
                }
            }
        }
    }
}

@Composable
fun MusicSectionHeader(
    label: String,
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    sublabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onClick != null) {
            FilledTonalIconButton(
                onClick = onClick,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.common_see_all),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun AccountPlaylistsHeader(
    avatarUrl: String?,
    accountName: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = rememberAvatarImageModel(avatarUrl),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    accountName?.take(1)?.uppercase() ?: "U",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.music_sub_yt_playlists),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                accountName ?: stringResource(R.string.home_account_connected),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.home_manage_account),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun MusicHeroCard(
    track: MediaTrack,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CardHeroShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 1.dp,
        modifier = modifier
            .size(width = 260.dp, height = 340.dp)
            .m3PressBounce(targetScale = 0.97f, onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = rememberHiResImageModel(track.artworkUrl, compact = true),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.30f to Color.Transparent,
                                0.58f to Color.Black.copy(alpha = 0.22f),
                                1f to Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Text(
                    track.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    track.artist,
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!track.viewCountText.isNullOrBlank()) {
                    Spacer(Modifier.size(2.dp))
                    Text(
                        track.viewCountText ?: "",
                        color = Color.White.copy(alpha = 0.66f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun PlaylistCard(
    playlist: TSukiPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(162.dp)
            .m3PressBounce(targetScale = 0.96f, onClick = onClick)
    ) {
        val thumbCorner = LocalThumbCornerDp.current
        Surface(
            shape = RoundedCornerShape(thumbCorner.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
        ) {
            AsyncImage(
                model = rememberPlaylistCoverModel(playlist.id, playlist.thumbnailUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            playlist.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            playlist.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TypedSearchSectionTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(vertical = 8.dp)
    )
}

@Composable
fun AlbumSearchCard(
    item: MusicAlbumItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(148.dp)
            .m3PressBounce(targetScale = 0.96f, onClick = onClick)
    ) {
        val thumbCorner = LocalThumbCornerDp.current
        Surface(
            shape = RoundedCornerShape(thumbCorner.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
        ) {
            AsyncImage(
                model = rememberListImageModel(item.thumbnails.lastOrNull()),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val subtitle = listOfNotNull(
            item.artist.takeIf { it.isNotBlank() },
            item.year
        ).joinToString(" • ")
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ArtistSearchCard(
    item: MusicArtistItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(152.dp)
            .m3PressBounce(targetScale = 0.96f, onClick = onClick)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 1.dp,
            modifier = Modifier.size(140.dp)
        ) {
            AsyncImage(
                model = rememberListImageModel(item.thumbnails.lastOrNull()),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (!item.subscribers.isNullOrBlank()) {
            Text(
                item.subscribers ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PlaylistSearchCard(
    item: MusicPlaylistItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(148.dp)
            .m3PressBounce(targetScale = 0.96f, onClick = onClick)
    ) {
        val thumbCorner = LocalThumbCornerDp.current
        Surface(
            shape = RoundedCornerShape(thumbCorner.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
        ) {
            AsyncImage(
                model = rememberListImageModel(item.thumbnails.lastOrNull()),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val count = item.trackCount
        val subtitle = listOfNotNull(
            item.author?.takeIf { it.isNotBlank() },
            count?.let { pluralStringResource(R.plurals.songs_count, it, it) }
        ).joinToString(" • ")
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AlbumSearchRow(
    albums: List<MusicAlbumItem>,
    onAlbumClick: (MusicAlbumItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        items(albums, key = { it.browseId }) { album ->
            AlbumSearchCard(item = album, onClick = { onAlbumClick(album) })
        }
    }
}

@Composable
fun ArtistSearchRow(
    artists: List<MusicArtistItem>,
    onArtistClick: (MusicArtistItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        items(artists, key = { it.browseId }) { artist ->
            ArtistSearchCard(item = artist, onClick = { onArtistClick(artist) })
        }
    }
}

@Composable
fun PlaylistSearchRow(
    playlists: List<MusicPlaylistItem>,
    onPlaylistClick: (MusicPlaylistItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        items(playlists, key = { it.playlistId }) { playlist ->
            PlaylistSearchCard(item = playlist, onClick = { onPlaylistClick(playlist) })
        }
    }
}
