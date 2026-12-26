package com.example.tsuki.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.playback.audio.AudioOutputDevice
import com.example.tsuki.playback.audio.AudioOutputKind
import com.example.tsuki.playback.audio.DeviceEqProfile
import com.example.tsuki.playback.audio.buildDeviceEqKey
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.ui.viewmodels.EqualizerPresets
import com.example.tsuki.ui.viewmodels.EqualizerViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
private fun eqPresetLabel(key: String): String = when (key) {
    "flat" -> stringResource(R.string.eq_preset_flat)
    "rock" -> stringResource(R.string.eq_preset_rock)
    "pop" -> stringResource(R.string.eq_preset_pop)
    "jazz" -> stringResource(R.string.eq_preset_jazz)
    "classical" -> stringResource(R.string.eq_preset_classical)
    "bass" -> stringResource(R.string.eq_preset_bass)
    "vocal" -> stringResource(R.string.eq_preset_vocal)
    "electronic" -> stringResource(R.string.eq_preset_electronic)
    "acoustic" -> stringResource(R.string.eq_preset_acoustic)
    "hiphop" -> stringResource(R.string.eq_preset_hiphop)
    "late_night" -> stringResource(R.string.eq_preset_late_night)
    else -> stringResource(R.string.eq_preset_custom)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeviceEqCard(
    device: AudioOutputDevice,
    autoEnabled: Boolean,
    hasProfile: Boolean,
    savedProfiles: List<DeviceEqProfile>,
    onToggleAuto: (Boolean) -> Unit,
    onSave: () -> Unit,
    onClear: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val autoLabel = stringResource(R.string.eq_device_auto)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(imageVector = device.kind.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(if (autoEnabled && hasProfile) R.string.eq_device_active else R.string.eq_device_global),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoEnabled,
                    onCheckedChange = onToggleAuto,
                    modifier = Modifier.semantics { contentDescription = autoLabel }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (autoEnabled && hasProfile) {
                    AssistChip(
                        onClick = { onClear(buildDeviceEqKey(device)) },
                        label = { Text(stringResource(R.string.eq_device_clear)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                        }
                    )
                } else if (autoEnabled) {
                    FilledTonalButton(onClick = onSave, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.eq_device_save, device.name), maxLines = 1)
                    }
                }
                if (savedProfiles.isNotEmpty()) {
                    FilterChip(
                        selected = expanded,
                        onClick = { expanded = !expanded },
                        label = { Text(stringResource(R.string.eq_device_saved, savedProfiles.size)) }
                    )
                }
            }
            AnimatedVisibility(visible = expanded && savedProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    savedProfiles.forEachIndexed { index, profile ->
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(index = index, count = savedProfiles.size),
                            leadingContent = {
                                val kind = AudioOutputKind.entries.find { it.name == profile.kind } ?: AudioOutputKind.SPEAKER
                                Icon(kind.icon(), contentDescription = null)
                            },
                            supportingContent = { Text(eqPresetLabel(profile.preset)) },
                            trailingContent = {
                                IconButton(onClick = { onClear(profile.deviceKey) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "${stringResource(R.string.common_delete)} ${profile.displayName}"
                                    )
                                }
                            }
                        ) {
                            Text(profile.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerDialog(
    onDismiss: () -> Unit,
    viewModel: EqualizerViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val eqEnabled = state.eqEnabled
    val capabilities = state.capabilities
    val bandLevels = state.bandLevels

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        val badgeBg by animateColorAsState(
            targetValue = if (eqEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            label = "eqBadgeBg"
        )
        val badgeTint by animateColorAsState(
            targetValue = if (eqEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            label = "eqBadgeTint"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Rounded.GraphicEq, contentDescription = null, tint = badgeTint, modifier = Modifier.size(24.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.eq_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val presetLabel = eqPresetLabel(state.selectedPreset)
                    val subtitle = when {
                        capabilities.bandCount <= 0 -> stringResource(R.string.eq_waiting)
                        !eqEnabled -> stringResource(R.string.eq_disabled_status)
                        else -> "${stringResource(R.string.eq_bands_active, capabilities.bandCount)} · $presetLabel"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (eqEnabled && capabilities.bandCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = eqEnabled,
                    onCheckedChange = { checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.setEqEnabled(checked)
                    }
                )
            }

            state.currentDevice?.let { device ->
                DeviceEqCard(
                    device = device,
                    autoEnabled = state.autoEqPerDeviceEnabled,
                    hasProfile = state.hasSavedDeviceProfile,
                    savedProfiles = state.savedProfiles,
                    onToggleAuto = { checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleAutoEqPerDevice(checked)
                    },
                    onSave = viewModel::saveCurrentForDevice,
                    onClear = viewModel::clearDeviceProfile
                )
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    if (capabilities.bandCount > 0) {
                        val presetKeys = remember(state.selectedPreset) { EqualizerPresets.visiblePresetKeys(state.selectedPreset) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presetKeys.forEach { presetName ->
                                val isSelected = state.selectedPreset == presetName
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectPreset(presetName)
                                    },
                                    leadingIcon = if (isSelected) {
                                        { Icon(imageVector = Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                    } else null,
                                    label = { Text(text = eqPresetLabel(presetName), style = MaterialTheme.typography.labelMedium) },
                                    enabled = eqEnabled
                                )
                            }
                        }

                        val minLevel = capabilities.minLevelMb.coerceAtMost(-500)
                        val maxLevel = capabilities.maxLevelMb.coerceAtLeast(500)

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Box(modifier = Modifier.fillMaxWidth().height(212.dp).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            if (bandLevels.size <= 6 && bandLevels.isNotEmpty()) {
                                EqCurveBackground(
                                    bandLevels = bandLevels,
                                    minLevel = minLevel,
                                    maxLevel = maxLevel,
                                    enabled = eqEnabled,
                                    modifier = Modifier.fillMaxSize().padding(top = 24.dp, bottom = 24.dp, start = 16.dp, end = 16.dp)
                                )
                                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    bandLevels.forEachIndexed { index, level ->
                                        EqBandColumn(
                                            level = level,
                                            centerFreqMiliHz = capabilities.centerFreqMiliHz.getOrNull(index) ?: 0,
                                            minLevel = minLevel,
                                            maxLevel = maxLevel,
                                            enabled = eqEnabled,
                                            onValueChange = { viewModel.updateBandLevel(index, it.toInt()) },
                                            onValueChangeFinished = { viewModel.persistBandsAndPreset() },
                                            onDoubleTapReset = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.updateBandLevel(index, 0, persistImmediately = true)
                                            },
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        )
                                    }
                                }
                            } else {
                                Row(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    bandLevels.forEachIndexed { index, level ->
                                        EqBandColumn(
                                            level = level,
                                            centerFreqMiliHz = capabilities.centerFreqMiliHz.getOrNull(index) ?: 0,
                                            minLevel = minLevel,
                                            maxLevel = maxLevel,
                                            enabled = eqEnabled,
                                            onValueChange = { viewModel.updateBandLevel(index, it.toInt()) },
                                            onValueChangeFinished = { viewModel.persistBandsAndPreset() },
                                            onDoubleTapReset = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.updateBandLevel(index, 0, persistImmediately = true)
                                            },
                                            modifier = Modifier.width(56.dp).fillMaxHeight()
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.eq_double_tap_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.eq_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(24.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                val hasActiveSession = capabilities.bandCount > 0
                val bassSupported = !hasActiveSession || capabilities.hasBassBoost
                val virtSupported = !hasActiveSession || capabilities.hasVirtualizer
                val gainSupported = !hasActiveSession || capabilities.hasLoudness

                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(
                        text = stringResource(R.string.eq_effects_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    EqEffectRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.eq_bass),
                        subtitle = if (bassSupported) null else stringResource(R.string.eq_unavailable),
                        value = "${state.bassBoost / 10}%",
                        active = eqEnabled && bassSupported && state.bassBoost > 0,
                        enabled = eqEnabled && bassSupported
                    )
                    EqEffectSlider(
                        value = state.bassBoost,
                        onValueChange = { viewModel.setBassBoost(it) },
                        onFinished = { viewModel.persistBassBoost() },
                        enabled = eqEnabled && bassSupported
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    EqEffectRow(
                        icon = Icons.Rounded.SurroundSound,
                        title = stringResource(R.string.eq_virtualizer),
                        subtitle = if (virtSupported) null else stringResource(R.string.eq_unavailable),
                        value = "${state.virtualizer / 10}%",
                        active = eqEnabled && virtSupported && state.virtualizer > 0,
                        enabled = eqEnabled && virtSupported
                    )
                    EqEffectSlider(
                        value = state.virtualizer,
                        onValueChange = { viewModel.setVirtualizer(it) },
                        onFinished = { viewModel.persistVirtualizer() },
                        enabled = eqEnabled && virtSupported
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    EqEffectRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        title = stringResource(R.string.eq_gain),
                        subtitle = if (gainSupported) null else stringResource(R.string.eq_unavailable),
                        value = formatDb(state.outputGain / 100f),
                        active = eqEnabled && gainSupported && state.outputGain > 0,
                        enabled = eqEnabled && gainSupported
                    )
                    EqEffectSlider(
                        value = state.outputGain,
                        onValueChange = { viewModel.setOutputGain(it) },
                        onFinished = { viewModel.persistOutputGain() },
                        enabled = eqEnabled && gainSupported,
                        valueRange = 0f..1500f
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.resetAll()
                    }
                ) {
                    Icon(imageVector = Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.common_reset))
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_close))
                }
            }
        }
    }
}
