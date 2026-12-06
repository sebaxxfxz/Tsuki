package com.example.tsuki.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.HomeLayoutMode
import com.example.tsuki.network.YouTubeAccountInfo

internal data class VideoHeaderColors(
    val wordmark: Color,
    val metadata: Color,
    val hairline: Color,
    val iconTint: Color,
    val avatarContainer: Color,
    val avatarContent: Color
)

internal fun videoHeaderColors(scheme: ColorScheme, isOled: Boolean): VideoHeaderColors {
    return if (isOled) {
        VideoHeaderColors(
            wordmark = scheme.onSurface,
            metadata = scheme.onSurfaceVariant,
            hairline = scheme.onSurface.copy(alpha = 0.14f),
            iconTint = scheme.onSurface,
            avatarContainer = scheme.surfaceVariant,
            avatarContent = scheme.onSurfaceVariant
        )
    } else {
        VideoHeaderColors(
            wordmark = scheme.onSurface,
            metadata = scheme.onSurfaceVariant,
            hairline = scheme.outlineVariant.copy(alpha = 0.35f),
            iconTint = scheme.primary,
            avatarContainer = scheme.primaryContainer,
            avatarContent = scheme.onPrimaryContainer
        )
    }
}

@Composable
fun TsukiEditorialHeader(
    isLoggedIn: Boolean,
    accountInfo: YouTubeAccountInfo?,
    onAvatarClick: () -> Unit,
    onSearchClick: () -> Unit,
    layoutMode: HomeLayoutMode,
    onToggleLayout: () -> Unit,
    isOffline: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val isOled = scheme.surface == Color.Black
    val colors = videoHeaderColors(scheme, isOled)

    var kanjiEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kanjiEntered = true
    }
    val kanjiAlpha by animateFloatAsState(
        targetValue = if (kanjiEntered) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "KanjiAlpha"
    )
    val kanjiScale by animateFloatAsState(
        targetValue = if (kanjiEntered) 1f else 0.96f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "KanjiScale"
    )

    val metadataText = when {
        isOffline -> stringResource(R.string.home_tsuki_metadata_offline)
        accountInfo?.name?.isNotBlank() == true -> accountInfo.name.trim().uppercase()
        else -> null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tsuki_kanji),
                    contentDescription = null,
                    tint = colors.wordmark,
                    modifier = Modifier
                        .size(56.dp)
                        .graphicsLayer {
                            alpha = kanjiAlpha
                            scaleX = kanjiScale
                            scaleY = kanjiScale
                        }
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(30.dp)
                    .background(colors.hairline)
            )
            Spacer(Modifier.width(10.dp))
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "TSUKI",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        ),
                        color = colors.wordmark,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .width(1.dp)
                            .height(18.dp)
                            .background(colors.hairline)
                    )
                    Text(
                        text = "VIDEOS",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp
                        ),
                        color = colors.metadata,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
                if (metadataText != null) {
                    Text(
                        text = metadataText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp
                        ),
                        color = colors.metadata,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onSearchClick) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.common_search),
                    tint = colors.metadata
                )
            }
            IconButton(onClick = onToggleLayout) {
                AnimatedContent(
                    targetState = layoutMode,
                    transitionSpec = {
                        (scaleIn(animationSpec = M3MotionTokens.expressiveBouncy()) + fadeIn())
                            .togetherWith(scaleOut(animationSpec = M3MotionTokens.expressiveFast()) + fadeOut())
                    },
                    label = "LayoutModeAnim"
                ) { mode ->
                    Icon(
                        imageVector = when (mode) {
                            HomeLayoutMode.IMMERSIVE -> Icons.Rounded.ViewAgenda
                            HomeLayoutMode.GRID -> Icons.Rounded.GridView
                            HomeLayoutMode.COMPACT -> Icons.AutoMirrored.Rounded.ViewList
                        },
                        contentDescription = stringResource(R.string.home_change_view),
                        tint = colors.iconTint
                    )
                }
            }
            if (isLoggedIn && accountInfo != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .border(1.5.dp, scheme.primary.copy(alpha = 0.42f), CircleShape)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(colors.avatarContainer)
                        .clickable(onClick = onAvatarClick),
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
                            text = accountInfo.name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.avatarContent
                        )
                    }
                }
            } else {
                IconButton(onClick = onAvatarClick) {
                    Icon(
                        Icons.Rounded.AccountCircle,
                        contentDescription = stringResource(R.string.home_connect_account),
                        tint = colors.metadata
                    )
                }
            }
        }
    }
}
