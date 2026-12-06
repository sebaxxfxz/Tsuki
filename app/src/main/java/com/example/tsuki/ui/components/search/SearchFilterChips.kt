package com.example.tsuki.ui.components.search

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.search.VideoDateFilter
import com.example.tsuki.search.VideoDurationFilter
import com.example.tsuki.search.VideoOrder
import com.example.tsuki.search.VideoSearchFilters
import com.example.tsuki.ui.components.M3MotionTokens

data class SearchChipItem<T>(
    val id: T,
    val label: String
)

@Composable
fun <T> SearchFilterChipsRow(
    items: List<SearchChipItem<T>>,
    selectedId: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    secondaryFilterCount: Int = 0,
    onSecondaryFiltersClick: (() -> Unit)? = null
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(items = items, key = { it.label }) { item ->
            val selected = item.id == selectedId
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.02f else 1f,
                animationSpec = M3MotionTokens.spatialFast(),
                label = "chipScale"
            )
            FilterChip(
                selected = selected,
                onClick = { onSelect(item.id) },
                label = {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            )
        }
        if (onSecondaryFiltersClick != null) {
            item(key = "secondary_filters_chip") {
                val active = secondaryFilterCount > 0
                val filtersLabel = stringResource(R.string.search_filters)
                val activeA11y = if (active) {
                    "$filtersLabel, ${stringResource(R.string.search_filters_active_a11y, secondaryFilterCount)}"
                } else {
                    filtersLabel
                }
                FilterChip(
                    selected = active,
                    onClick = onSecondaryFiltersClick,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = filtersLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                            if (active) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = secondaryFilterCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.semantics { contentDescription = activeA11y }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoFiltersBottomSheet(
    currentFilters: VideoSearchFilters,
    onApply: (VideoSearchFilters) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftDate by remember(currentFilters) { mutableStateOf(currentFilters.date) }
    var draftDuration by remember(currentFilters) { mutableStateOf(currentFilters.duration) }
    var draftOrder by remember(currentFilters) { mutableStateOf(currentFilters.order) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.search_filters),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            FilterGroupSection(title = stringResource(R.string.search_filter_date)) {
                val dateOptions = listOf(
                    VideoDateFilter.TODAY to stringResource(R.string.search_filter_today),
                    VideoDateFilter.THIS_WEEK to stringResource(R.string.search_filter_week),
                    VideoDateFilter.THIS_MONTH to stringResource(R.string.search_filter_month),
                    VideoDateFilter.THIS_YEAR to stringResource(R.string.search_filter_year)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dateOptions.forEach { (option, label) ->
                        val selected = draftDate == option
                        FilterChip(
                            selected = selected,
                            onClick = { draftDate = if (selected) null else option },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            FilterGroupSection(title = stringResource(R.string.search_filter_duration)) {
                val durationOptions = listOf(
                    VideoDurationFilter.SHORT to stringResource(R.string.search_filter_short),
                    VideoDurationFilter.MEDIUM to stringResource(R.string.search_filter_medium),
                    VideoDurationFilter.LONG to stringResource(R.string.search_filter_long)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    durationOptions.forEach { (option, label) ->
                        val selected = draftDuration == option
                        FilterChip(
                            selected = selected,
                            onClick = { draftDuration = if (selected) null else option },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            FilterGroupSection(title = stringResource(R.string.search_filter_order)) {
                val orderOptions = listOf(
                    VideoOrder.RELEVANCE to stringResource(R.string.search_order_relevance),
                    VideoOrder.UPLOAD_DATE to stringResource(R.string.search_order_date),
                    VideoOrder.VIEW_COUNT to stringResource(R.string.search_order_views),
                    VideoOrder.RATING to stringResource(R.string.search_order_rating)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderOptions.forEach { (option, label) ->
                        val selected = draftOrder == option
                        FilterChip(
                            selected = selected,
                            onClick = { draftOrder = option },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        draftDate = null
                        draftDuration = null
                        draftOrder = VideoOrder.RELEVANCE
                        onClear()
                        onDismiss()
                    }
                ) {
                    Text(text = stringResource(R.string.search_filters_clear))
                }
                Button(
                    onClick = {
                        onApply(
                            currentFilters.copy(
                                date = draftDate,
                                duration = draftDuration,
                                order = draftOrder
                            )
                        )
                        onDismiss()
                    }
                ) {
                    Text(text = stringResource(R.string.search_filters_apply))
                }
            }
        }
    }
}

@Composable
private fun FilterGroupSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}
