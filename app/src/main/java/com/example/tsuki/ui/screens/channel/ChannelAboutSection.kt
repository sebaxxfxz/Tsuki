package com.example.tsuki.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.ui.viewmodels.channelStatNumber

internal fun LazyListScope.channelAboutSection(
    metadata: TSukiInnerTubeClient.ChannelMetadata?,
    details: TSukiInnerTubeClient.ChannelMetadata?,
    subscriberText: String,
    isLoading: Boolean,
    onOpenLink: (String) -> Unit
) {
    val description = details?.description?.takeIf { it.isNotBlank() } ?: metadata?.description?.takeIf { it.isNotBlank() }
    val subscribers = subscriberText.takeIf { it.isNotBlank() }
    val videos = (details?.videoCountText ?: metadata?.videoCountText)?.takeIf { it.isNotBlank() }
    val views = (details?.viewCountText ?: metadata?.viewCountText)?.takeIf { it.isNotBlank() }
    val joined = (details?.joinedDateText ?: metadata?.joinedDateText)?.takeIf { it.isNotBlank() }
    val country = (details?.country ?: metadata?.country)?.takeIf { it.isNotBlank() }
    val links = details?.links?.takeIf { it.isNotEmpty() } ?: metadata?.links.orEmpty()

    if (subscribers != null || videos != null || views != null) {
        item(key = "about_stats", contentType = "about_stats") {
            ChannelStatsBento(subscribers, views, videos)
        }
    }
    if (description == null && isLoading) {
        channelLoadingItem("about_loading")
    } else {
        item(key = "about_description", contentType = "about_description") {
            ChannelDescriptionCard(description)
        }
    }

    val rows = buildList {
        joined?.let { add(ChannelAboutRow(Icons.Rounded.CalendarMonth, R.string.chan_joined, null, it, null)) }
        country?.let { add(ChannelAboutRow(Icons.Rounded.Public, R.string.chan_country, null, it, null)) }
        links.forEach { link ->
            add(ChannelAboutRow(Icons.Rounded.Link, null, link.title, link.url.removePrefix("https://").removePrefix("http://"), link.url))
        }
    }
    itemsIndexed(
        rows,
        key = { index, row -> "about_row_${index}_${row.supporting}" },
        contentType = { _, _ -> "about_row" }
    ) { index, row ->
        ChannelAboutListRow(row, index, rows.size, onOpenLink)
    }
}

private class ChannelAboutRow(
    val icon: ImageVector,
    val titleRes: Int?,
    val title: String?,
    val supporting: String,
    val url: String?
)

@Composable
private fun ChannelAboutListRow(row: ChannelAboutRow, index: Int, count: Int, onOpenLink: (String) -> Unit) {
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = ListItemDefaults.SegmentedGap)
    val leading = @Composable {
        Icon(row.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
    val supporting = @Composable {
        Text(row.supporting, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val title = @Composable {
        Text(row.titleRes?.let { stringResource(it) } ?: row.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val url = row.url
    if (url == null) {
        SegmentedListItem(
            shapes = shapes,
            colors = colors,
            leadingContent = leading,
            supportingContent = supporting,
            modifier = modifier
        ) { title() }
    } else {
        SegmentedListItem(
            onClick = { onOpenLink(url) },
            shapes = shapes,
            colors = colors,
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
            },
            modifier = modifier
        ) { title() }
    }
}

@Composable
private fun ChannelStatsBento(subscribers: String?, views: String?, videos: String?) {
    val tiles: List<@Composable (Modifier) -> Unit> = buildList {
        views?.let { text ->
            add { modifier ->
                ChannelStatTile(
                    Icons.Rounded.Visibility, text, stringResource(R.string.chan_total_views),
                    MaterialTheme.colorScheme.tertiaryContainer, modifier
                )
            }
        }
        videos?.let { text ->
            add { modifier ->
                ChannelStatTile(
                    Icons.Rounded.SmartDisplay, text, stringResource(R.string.chan_videos_stat),
                    MaterialTheme.colorScheme.secondaryContainer, modifier
                )
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(min = if (subscribers != null && tiles.size > 1) 184.dp else 112.dp)
            .height(IntrinsicSize.Min)
    ) {
        if (subscribers == null) {
            tiles.forEach { tile -> tile(Modifier.weight(1f).fillMaxHeight()) }
        } else {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = channelStatNumber(subscribers),
                        style = MaterialTheme.typography.headlineLargeEmphasized.tabularNums(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.chan_subscribers),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (tiles.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    tiles.forEach { tile -> tile(Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        }
    }
}

@Composable
private fun ChannelStatTile(
    icon: ImageVector,
    text: String,
    label: String,
    containerColor: Color,
    modifier: Modifier
) {
    Surface(shape = MaterialTheme.shapes.large, color = containerColor, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = channelStatNumber(text),
                style = MaterialTheme.typography.titleMediumEmphasized.tabularNums(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChannelDescriptionCard(description: String?) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var overflows by remember(description) { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .animateContentSize(M3MotionTokens.spatialDefault())
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.chan_description), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                text = description ?: stringResource(R.string.chan_no_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow }
            )
            if (overflows || expanded) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(if (expanded) R.string.chan_show_less else R.string.home_show_more))
                }
            }
        }
    }
}
