package com.example.tsuki.ui.components.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.search.SearchSuggestion
import com.example.tsuki.search.SearchSuggestionItemType
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.m3ExpressiveClickable

@Composable
fun SearchSuggestions(
    visible: Boolean,
    query: String,
    suggestions: List<SearchSuggestion>,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSuggestionItemClick: ((SearchSuggestion) -> Unit)? = null,
    onFillQuery: ((String) -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    val bounded = suggestions.take(SearchQueryPolicy.MAX_SUGGESTIONS)

    AnimatedVisibility(
        visible = visible && bounded.isNotEmpty(),
        enter = fadeIn(animationSpec = M3MotionTokens.effectsFast()) +
            expandVertically(animationSpec = M3MotionTokens.spatialFast()),
        exit = fadeOut(animationSpec = M3MotionTokens.effectsFast()) +
            shrinkVertically(animationSpec = M3MotionTokens.spatialFast()),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                bounded.forEachIndexed { index, suggestion ->
                    val posLabel = stringResource(
                        R.string.search_result_position_a11y,
                        index + 1,
                        bounded.size
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "${suggestion.text}, $posLabel"
                            }
                            .m3ExpressiveClickable(
                                pressedScale = 0.98f,
                                onClick = {
                                    focusManager.clearFocus()
                                    if (suggestion.isTypedItem && onSuggestionItemClick != null) {
                                        onSuggestionItemClick(suggestion)
                                    } else {
                                        onSuggestionClick(suggestion.text)
                                    }
                                }
                            )
                            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (suggestion.isTypedItem && !suggestion.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = suggestion.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(
                                        if (suggestion.itemType == SearchSuggestionItemType.ARTIST) {
                                            CircleShape
                                        } else {
                                            RoundedCornerShape(8.dp)
                                        }
                                    )
                            )
                        } else {
                            val icon = when {
                                suggestion.isTypedItem -> when (suggestion.itemType) {
                                    SearchSuggestionItemType.SONG -> Icons.Rounded.MusicNote
                                    SearchSuggestionItemType.ARTIST -> Icons.Rounded.Person
                                    SearchSuggestionItemType.ALBUM -> Icons.Rounded.Album
                                    SearchSuggestionItemType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
                                    SearchSuggestionItemType.VIDEO -> Icons.Rounded.PlayArrow
                                    SearchSuggestionItemType.QUERY -> Icons.Rounded.Search
                                }
                                suggestion.isFromHistory -> Icons.Rounded.History
                                else -> Icons.Rounded.Search
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            HighlightedText(
                                text = suggestion.text,
                                query = query,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = if (suggestion.subtitle.isNullOrBlank()) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitleText = suggestion.subtitle
                            if (!subtitleText.isNullOrBlank()) {
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (suggestion.isLocalLibrary) {
                                Text(
                                    text = stringResource(R.string.search_in_library),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (suggestion.isTypedItem) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        } else if (onFillQuery != null) {
                            IconButton(onClick = { onFillQuery(suggestion.text) }) {
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = stringResource(R.string.search_fill_query_a11y, suggestion.text),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (index < bounded.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}
