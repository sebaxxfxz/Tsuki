package com.example.tsuki.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.network.TSukiInnerTubeClient.ChannelTabKind
import com.example.tsuki.ui.components.ChannelAvatar
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.parallaxHeaderImage
import com.example.tsuki.ui.components.rememberBannerImageModel
import com.example.tsuki.ui.components.tsukiSharedArtwork
import com.example.tsuki.ui.theme.tabularNums

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChannelHeader(
    channelId: String,
    name: String,
    handle: String?,
    stats: String,
    avatarUrl: String?,
    bannerUrl: String?,
    isSubscribed: Boolean,
    listState: LazyListState,
    onToggleSubscription: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.tertiaryContainer
                        )
                    )
                )
        ) {
            if (!bannerUrl.isNullOrBlank()) {
                AsyncImage(
                    model = rememberBannerImageModel(bannerUrl),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .parallaxHeaderImage(listState)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ChannelAvatar(
                avatarUrl = avatarUrl,
                channelName = name,
                size = 80.dp,
                shape = MaterialShapes.Cookie9Sided.toShape(),
                modifier = Modifier.tsukiSharedArtwork(channelId)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!handle.isNullOrBlank()) {
                    Text(
                        text = handle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (stats.isNotBlank()) {
                    Text(
                        text = stats,
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        ChannelSubscribeButton(isSubscribed = isSubscribed, onClick = onToggleSubscription)
    }
}

@Composable
private fun ChannelSubscribeButton(isSubscribed: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(
        targetValue = if (isSubscribed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "channelSubscribeContainer"
    )
    val content by animateColorAsState(
        targetValue = if (isSubscribed) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "channelSubscribeContent"
    )
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Icon(
            imageVector = if (isSubscribed) Icons.Rounded.Check else Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (isSubscribed) R.string.vid_subscribed else R.string.vid_subscribe))
    }
}

private fun ChannelTabKind.icon(): ImageVector = when (this) {
    ChannelTabKind.HOME -> Icons.Rounded.Home
    ChannelTabKind.VIDEOS -> Icons.Rounded.SmartDisplay
    ChannelTabKind.SHORTS -> Icons.Rounded.Bolt
    ChannelTabKind.LIVE -> Icons.Rounded.Sensors
    ChannelTabKind.PLAYLISTS -> Icons.AutoMirrored.Rounded.PlaylistPlay
    ChannelTabKind.ABOUT -> Icons.Rounded.Info
}

private fun ChannelTabKind.labelRes(): Int = when (this) {
    ChannelTabKind.HOME -> R.string.chan_home
    ChannelTabKind.VIDEOS -> R.string.chan_videos
    ChannelTabKind.SHORTS -> R.string.chan_tab_shorts
    ChannelTabKind.LIVE -> R.string.chan_tab_live
    ChannelTabKind.PLAYLISTS -> R.string.chan_playlists
    ChannelTabKind.ABOUT -> R.string.chan_about
}

@Composable
internal fun ChannelTabSelector(
    tabs: List<ChannelTabKind>,
    selected: ChannelTabKind,
    onSelect: (ChannelTabKind) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween
        val activeWidth = (maxWidth - (48.dp + gap) * (tabs.size - 1)).coerceAtLeast(48.dp)
        val showActiveIcon = activeWidth >= 128.dp
        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = tab == selected
                val label = stringResource(tab.labelRes())
                val weight by animateFloatAsState(
                    targetValue = if (isSelected) activeWidth.value else 48f,
                    animationSpec = M3MotionTokens.spatialDefault(),
                    label = "channelTabWeight"
                )
                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(tab)
                    },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .weight(weight.coerceAtLeast(1f))
                        .height(48.dp)
                        .semantics { role = Role.RadioButton }
                ) {
                    if (!isSelected || showActiveIcon) {
                        Icon(
                            imageVector = tab.icon(),
                            contentDescription = label.takeUnless { isSelected },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (isSelected) {
                        if (showActiveIcon) Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}
