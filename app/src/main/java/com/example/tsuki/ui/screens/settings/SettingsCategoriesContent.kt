package com.example.tsuki.ui.screens

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.data.local.RefreshRateMode
import com.example.tsuki.ui.components.settings.ActionPreference
import com.example.tsuki.ui.components.settings.ListPreference
import com.example.tsuki.ui.components.settings.SettingsGroup
import com.example.tsuki.ui.viewmodels.SettingsSearchMatcher
import com.example.tsuki.ui.viewmodels.SettingsUiState
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import com.example.tsuki.util.DisplayRefreshRateManager

@Composable
internal fun SettingsCategoryContent(
    category: SettingsCategory,
    sections: List<SettingsSection>
) {
    SettingsSectionList(
        sections = sections
            .filter { it.category == category }
            .map { section -> section.title to section.items.filterNot { it.searchOnly } }
    )
}

@Composable
internal fun SearchResultsList(
    query: String,
    sections: List<SettingsSection>
) {
    val results = sections.mapNotNull { section ->
        val matches = section.items.filter {
            SettingsSearchMatcher.matches(query, it.title, it.subtitle) ||
                SettingsSearchMatcher.matches(query, it.keywords, null)
        }
        if (matches.isEmpty()) null else "${stringResource(section.category.titleRes)} • ${section.title}" to matches
    }
    if (results.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(R.string.set_no_results),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.set_no_results_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        SettingsSectionList(results)
    }
}

@Composable
private fun SettingsSectionList(sections: List<Pair<String, List<SettingsItem>>>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(sections, key = { it.first }) { (title, entries) ->
            SettingsGroup(title = title) {
                entries.forEach { entry -> key(entry.title) { entry.content() } }
            }
        }
    }
}

@Composable
internal fun SettingsRefreshRateItems(
    context: Context,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val activity = context as? Activity
    val maxHz = remember(activity) { activity?.let { DisplayRefreshRateManager.getMaxHardwareRefreshRate(it).toInt() } ?: 60 }
    val currentHz = remember(activity, state.refreshRateMode) { activity?.let { DisplayRefreshRateManager.getCurrentRefreshRate(it).toInt() } ?: 60 }
    val isThrottled = remember(activity, state.refreshRateMode) {
        if (activity != null && state.refreshRateMode == RefreshRateMode.MAX) {
            DisplayRefreshRateManager.isSystemThrottling(activity)
        } else false
    }
    val isSaverBlocked = remember(activity, state.refreshRateMode) {
        if (activity != null && state.refreshRateMode == RefreshRateMode.SAVER_60) {
            DisplayRefreshRateManager.isSaverCapBlocked(activity)
        } else false
    }
    val isXiaomiDevice = remember { DisplayRefreshRateManager.isXiaomiFamily() }
    val canWriteSystem = remember(activity, state.refreshRateMode) {
        if (activity != null) DisplayRefreshRateManager.canWriteSystemSettings(activity) else false
    }
    ListPreference(
        title = stringResource(R.string.set_refresh_rate_title),
        subtitle = when {
            state.refreshRateMode == RefreshRateMode.MAX -> stringResource(R.string.set_refresh_rate_sub_active, currentHz, maxHz)
            state.refreshRateMode == RefreshRateMode.SAVER_60 -> stringResource(R.string.set_refresh_rate_sub_saver)
            else -> stringResource(R.string.set_refresh_rate_sub_system, currentHz)
        },
        icon = Icons.Rounded.Speed,
        selectedValue = state.refreshRateMode.name,
        entries = listOf(
            stringResource(R.string.set_refresh_rate_max, maxHz) to "MAX",
            stringResource(R.string.set_refresh_rate_system) to "SYSTEM",
            stringResource(R.string.set_refresh_rate_saver) to "SAVER_60"
        ),
        onValueChange = {
            val newMode = RefreshRateMode.valueOf(it)
            viewModel.setRefreshRateMode(newMode)
            activity?.let { act -> DisplayRefreshRateManager.applyRefreshRate(act, newMode) }
        }
    )
    if ((isThrottled || isSaverBlocked) && activity != null) {
        ActionPreference(
            title = stringResource(R.string.set_refresh_rate_throttled_title),
            subtitle = if (isSaverBlocked) stringResource(R.string.set_refresh_rate_saver_blocked_sub, currentHz) else stringResource(R.string.set_refresh_rate_throttled_sub, maxHz, currentHz),
            icon = Icons.Rounded.Bolt,
            onClick = { DisplayRefreshRateManager.openDisplaySettings(activity) }
        )
    }
    if (activity != null && !isXiaomiDevice && !canWriteSystem && isThrottled) {
        ActionPreference(
            title = stringResource(R.string.set_refresh_rate_grant_title),
            subtitle = stringResource(R.string.set_refresh_rate_grant_sub),
            icon = Icons.Rounded.Tune,
            onClick = { DisplayRefreshRateManager.openWriteSettings(activity) }
        )
    }
}
