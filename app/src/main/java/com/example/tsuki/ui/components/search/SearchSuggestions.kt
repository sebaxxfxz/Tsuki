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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.search.SearchSuggestion
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.m3ExpressiveClickable

@Composable
fun SearchSuggestions(
    visible: Boolean,
    query: String,
    suggestions: List<SearchSuggestion>,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier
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
                                    onSuggestionClick(suggestion.text)
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (suggestion.isFromHistory) {
                                Icons.Rounded.History
                            } else {
                                Icons.Rounded.Search
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        HighlightedText(
                            text = suggestion.text,
                            query = query,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.NorthWest,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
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
