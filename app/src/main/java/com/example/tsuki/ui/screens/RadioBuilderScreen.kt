package com.example.tsuki.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.RadioBuilderEngine
import com.example.tsuki.playback.RadioDiscovery
import com.example.tsuki.playback.RadioMood
import com.example.tsuki.playback.RadioSeed
import com.example.tsuki.ui.viewmodels.RadioBuilderEvent
import com.example.tsuki.ui.viewmodels.RadioBuilderViewModel
import org.koin.compose.viewmodel.koinViewModel

private val RadioDiscovery.labelRes: Int
    get() = when (this) {
        RadioDiscovery.FAMILIAR -> R.string.radio_builder_familiar
        RadioDiscovery.BALANCED -> R.string.radio_builder_balanced
        RadioDiscovery.DISCOVERY -> R.string.radio_builder_discovery
    }

private val RadioMood.labelRes: Int
    get() = when (this) {
        RadioMood.CHILL -> R.string.radio_builder_mood_chill
        RadioMood.ENERGY -> R.string.radio_builder_mood_energy
        RadioMood.FOCUS -> R.string.radio_builder_mood_focus
        RadioMood.PARTY -> R.string.radio_builder_mood_party
        RadioMood.SAD -> R.string.radio_builder_mood_sad
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun RadioBuilderScreen(
    onBack: () -> Unit,
    onPlay: (List<MediaTrack>, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RadioBuilderViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val currentOnPlay by rememberUpdatedState(onPlay)
    val radioName: (String) -> String = { context.getString(R.string.radio_builder_name, it) }

    BackHandler(onBack = onBack)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is RadioBuilderEvent.Play -> currentOnPlay(event.tracks, radioName(event.label))
                is RadioBuilderEvent.Saved -> snackbar.showSnackbar(context.getString(R.string.radio_builder_saved, event.name))
                RadioBuilderEvent.BuildFailed -> snackbar.showSnackbar(context.getString(R.string.radio_builder_error))
                RadioBuilderEvent.SaveFailed -> snackbar.showSnackbar(context.getString(R.string.radio_builder_save_error))
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.radio_builder_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = 120.dp)) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            item(key = "selected") {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    SectionTitle(stringResource(R.string.radio_builder_seeds, state.selected.size))
                    if (state.selected.isEmpty()) {
                        Text(
                            stringResource(R.string.radio_builder_seeds_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.selected.forEach { seed ->
                            InputChip(
                                selected = true,
                                onClick = { viewModel.toggleSeed(seed) },
                                label = { Text(seed.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.radio_builder_remove, seed.label),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
            item(key = "tuning") {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    SectionTitle(stringResource(R.string.radio_builder_variety))
                    DiscoverySelector(state.discovery) { viewModel.setDiscovery(it) }
                    SectionTitle(stringResource(R.string.radio_builder_mood))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadioMood.entries.forEach { mood ->
                            FilterChip(
                                selected = state.mood == mood,
                                onClick = { viewModel.toggleMood(mood) },
                                label = { Text(stringResource(mood.labelRes)) }
                            )
                        }
                    }
                }
            }
            item(key = "actions") {
                val enabled = state.selected.isNotEmpty() && !state.isWorking
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                ) {
                    Button(onClick = viewModel::start, enabled = enabled, modifier = Modifier.heightIn(min = 56.dp)) {
                        if (state.isWorking) {
                            LoadingIndicator(modifier = Modifier.size(24.dp))
                        } else {
                            Icon(Icons.Rounded.Radio, contentDescription = null)
                        }
                        Text(stringResource(R.string.radio_builder_start), modifier = Modifier.padding(start = 8.dp))
                    }
                    FilledTonalButton(onClick = { viewModel.save(radioName) }, enabled = enabled, modifier = Modifier.heightIn(min = 56.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null)
                        Text(stringResource(R.string.radio_builder_save), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            item(key = "search") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.radio_builder_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
            }
            val selectedKeys = state.selected.map { it.key }.toSet()
            if (state.query.isNotBlank()) {
                when {
                    state.isSearching -> item(key = "searching") {
                        LoadingIndicator(modifier = Modifier.padding(16.dp))
                    }
                    state.searchFailed -> item(key = "search_error") { SectionTitle(stringResource(R.string.radio_builder_search_error)) }
                    state.results.isEmpty() -> item(key = "no_results") { SectionTitle(stringResource(R.string.radio_builder_no_results)) }
                    else -> seedSection("results", R.string.radio_builder_results, state.results, selectedKeys, viewModel::toggleSeed)
                }
            } else {
                seedSection("artists", R.string.radio_builder_artists, state.artists, selectedKeys, viewModel::toggleSeed)
                seedSection("songs", R.string.radio_builder_songs, state.songs, selectedKeys, viewModel::toggleSeed)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverySelector(selected: RadioDiscovery, onSelect: (RadioDiscovery) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        RadioDiscovery.entries.forEachIndexed { index, level ->
            ToggleButton(
                checked = selected == level,
                onCheckedChange = { onSelect(level) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    RadioDiscovery.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton }
            ) {
                Text(stringResource(level.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.seedSection(
    id: String,
    titleRes: Int,
    seeds: List<RadioSeed>,
    selectedKeys: Set<String>,
    onToggle: (RadioSeed) -> Unit
) {
    if (seeds.isEmpty()) return
    item(key = "title_$id") { SectionTitle(stringResource(titleRes)) }
    itemsIndexed(seeds, key = { _, seed -> "$id:${seed.key}" }) { index, seed ->
        val isSelected = seed.key in selectedKeys
        SegmentedListItem(
            onClick = { onToggle(seed) },
            shapes = ListItemDefaults.segmentedShapes(index = index, count = seeds.size),
            colors = ListItemDefaults.segmentedColors(
                containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
            ),
            enabled = isSelected || selectedKeys.size < RadioBuilderEngine.MAX_SEEDS,
            modifier = Modifier.semantics { selected = isSelected },
            leadingContent = {
                AsyncImage(
                    model = seed.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.medium)
                )
            },
            supportingContent = {
                Text(
                    if (seed.isArtist) stringResource(R.string.radio_builder_artist) else seed.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = if (isSelected) {
                { Icon(Icons.Rounded.Check, contentDescription = null) }
            } else null
        ) {
            Text(seed.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
