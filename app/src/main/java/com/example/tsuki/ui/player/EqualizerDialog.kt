package com.example.tsuki.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Church
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.playback.audio.AudioOutputKind
import com.example.tsuki.playback.audio.SpatialDspConfig
import com.example.tsuki.playback.audio.buildDeviceEqKey
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.viewmodels.EqualizerPresets
import com.example.tsuki.ui.viewmodels.EqualizerUiState
import com.example.tsuki.ui.viewmodels.EqualizerViewModel
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerDialog(
    onDismiss: () -> Unit,
    viewModel: EqualizerViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var section by rememberSaveable { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val lightBars = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            window?.let {
                WindowCompat.getInsetsController(it, view).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.eq_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.resetAll()
                            }
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.common_reset))
                        }
                    },
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
            }
        ) { insets ->
            val direction = LocalLayoutDirection.current
            val bottomInset = insets.calculateBottomPadding()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = insets.calculateTopPadding(),
                        start = insets.calculateStartPadding(direction),
                        end = insets.calculateEndPadding(direction)
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EqMasterToggle(
                    state = state,
                    onToggle = { checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.setEqEnabled(checked)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                M3ConnectedSegmentedBar(
                    options = listOf(
                        stringResource(R.string.eq_tab_bands),
                        stringResource(R.string.eq_tab_effects),
                        stringResource(R.string.eq_tab_device)
                    ),
                    selectedIndex = section,
                    onSelect = { section = it },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                AnimatedContent(
                    targetState = section,
                    transitionSpec = {
                        val towards = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(M3MotionTokens.spatialGentle()) { towards * it / 6 } +
                            fadeIn(M3MotionTokens.effectsDefault())) togetherWith fadeOut(M3MotionTokens.effectsFast())
                    },
                    label = "eqSection",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { target ->
                    when (target) {
                        0 -> EqBandsSection(state, viewModel, bottomInset)
                        1 -> EqEffectsSection(state, viewModel, bottomInset)
                        else -> EqDeviceSection(state, viewModel, bottomInset)
                    }
                }
            }
        }
    }
}

@Composable
private fun EqMasterToggle(
    state: EqualizerUiState,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val enabled = state.eqEnabled
    val container by animateColorAsState(
        targetValue = if (enabled) scheme.primaryContainer else scheme.surfaceContainerHigh,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqMasterContainer"
    )
    val content by animateColorAsState(
        targetValue = if (enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "eqMasterContent"
    )
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = container,
        contentColor = content,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = stringResource(R.string.eq_title),
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = if (enabled) eqPresetLabel(state.selectedPreset) else stringResource(R.string.eq_disabled_status),
                    transitionSpec = { fadeIn(M3MotionTokens.effectsDefault()) togetherWith fadeOut(M3MotionTokens.effectsFast()) },
                    label = "eqMasterTitle"
                ) { title ->
                    Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    text = if (state.capabilities.bandCount <= 0) {
                        stringResource(R.string.eq_waiting)
                    } else {
                        stringResource(R.string.eq_bands_active, state.capabilities.bandCount)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Switch(checked = enabled, onCheckedChange = null)
        }
    }
}

@Composable
private fun EqBandsSection(state: EqualizerUiState, viewModel: EqualizerViewModel, bottomInset: Dp) {
    val capabilities = state.capabilities
    if (capabilities.bandCount <= 0 || state.bandLevels.isEmpty()) {
        EqEmptyState(bottomInset)
        return
    }
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelHeight = (maxHeight * 0.55f).coerceIn(260.dp, 380.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomInset + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                EqBandsPanel(
                    bandLevels = state.bandLevels,
                    centerFreqMiliHz = capabilities.centerFreqMiliHz,
                    minLevel = capabilities.minLevelMb.coerceAtMost(-500),
                    maxLevel = capabilities.maxLevelMb.coerceAtLeast(500),
                    enabled = state.eqEnabled,
                    onLevelChange = { index, level -> viewModel.updateBandLevel(index, level) },
                    onLevelChangeFinished = viewModel::persistBandsAndPreset,
                    onLevelReset = { index ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.updateBandLevel(index, 0, persistImmediately = true)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(panelHeight)
                        .padding(start = 8.dp, end = 12.dp, top = 16.dp, bottom = 16.dp)
                )
            }
            Text(
                text = stringResource(R.string.eq_double_tap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            EqPresetGrid(
                selectedPreset = state.selectedPreset,
                enabled = state.eqEnabled,
                onSelect = { preset ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectPreset(preset)
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun EqPresetGrid(
    selectedPreset: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EqualizerPresets.PRESETS.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (preset, levels) ->
                    EqPresetCard(
                        label = eqPresetLabel(preset),
                        levels = levels,
                        selected = preset == selectedPreset,
                        enabled = enabled,
                        onClick = { onSelect(preset) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EqEmptyState(bottomInset: Dp) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 32.dp, end = 32.dp, top = 32.dp, bottom = bottomInset + 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier
                .size(112.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(48.dp)
            )
        }
        Text(
            text = stringResource(R.string.eq_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EqEffectsSection(state: EqualizerUiState, viewModel: EqualizerViewModel, bottomInset: Dp) {
    val capabilities = state.capabilities
    val hasActiveSession = capabilities.bandCount > 0
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        EqEffectItem(
            index = 0,
            count = 3,
            icon = Icons.Rounded.GraphicEq,
            title = stringResource(R.string.eq_bass),
            value = state.bassBoost,
            valueLabel = "${state.bassBoost / 10}%",
            supported = !hasActiveSession || capabilities.hasBassBoost,
            eqEnabled = state.eqEnabled,
            onValueChange = viewModel::setBassBoost,
            onFinished = viewModel::persistBassBoost
        )
        EqEffectItem(
            index = 1,
            count = 3,
            icon = Icons.Rounded.SurroundSound,
            title = stringResource(R.string.eq_virtualizer),
            value = state.virtualizer,
            valueLabel = "${state.virtualizer / 10}%",
            supported = !hasActiveSession || capabilities.hasVirtualizer,
            eqEnabled = state.eqEnabled,
            onValueChange = viewModel::setVirtualizer,
            onFinished = viewModel::persistVirtualizer
        )
        EqEffectItem(
            index = 2,
            count = 3,
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            title = stringResource(R.string.eq_gain),
            value = state.outputGain,
            valueLabel = formatDb(state.outputGain / 100f),
            supported = !hasActiveSession || capabilities.hasLoudness,
            eqEnabled = state.eqEnabled,
            onValueChange = viewModel::setOutputGain,
            onFinished = viewModel::persistOutputGain,
            valueRange = 0f..1500f
        )
        M3SheetSectionHeader(stringResource(R.string.dsp_section))
        val dsp = state.dsp
        DspLevelItem(0, Icons.Rounded.Headphones, stringResource(R.string.dsp_crossfeed), dsp.crossfeed, viewModel) {
            dsp.copy(crossfeed = it)
        }
        val width = (dsp.stereoWidth * 100f).roundToInt()
        EqEffectItem(
            index = 1,
            count = DSP_ITEM_COUNT,
            icon = Icons.Rounded.OpenInFull,
            title = stringResource(R.string.dsp_stereo_width),
            value = width,
            valueLabel = "$width%",
            supported = true,
            eqEnabled = true,
            onValueChange = { viewModel.setDsp(dsp.copy(stereoWidth = if (abs(it - 100) <= 3) 1f else it / 100f)) },
            onFinished = viewModel::persistDsp,
            valueRange = SpatialDspConfig.MIN_WIDTH * 100f..SpatialDspConfig.MAX_WIDTH * 100f,
            neutralValue = 100
        )
        DspLevelItem(2, Icons.Rounded.Church, stringResource(R.string.dsp_reverb), dsp.reverb, viewModel) {
            dsp.copy(reverb = it)
        }
        DspLevelItem(3, Icons.Rounded.MicOff, stringResource(R.string.dsp_vocal_reduce), dsp.vocalReduce, viewModel) {
            dsp.copy(vocalReduce = it)
        }
        M3SegmentedCardItem(
            index = 4,
            count = DSP_ITEM_COUNT,
            icon = Icons.Rounded.Sync,
            title = stringResource(R.string.dsp_eight_d),
            subtitle = stringResource(R.string.dsp_eight_d_sub),
            active = dsp.eightD,
            checked = dsp.eightD,
            onCheckedChange = {
                viewModel.setDsp(dsp.copy(eightD = it))
                viewModel.persistDsp()
            }
        )
    }
}

private const val DSP_ITEM_COUNT = 5

@Composable
private fun DspLevelItem(
    index: Int,
    icon: ImageVector,
    title: String,
    level: Float,
    viewModel: EqualizerViewModel,
    update: (Float) -> SpatialDspConfig
) {
    val percent = (level * 100f).roundToInt()
    EqEffectItem(
        index = index,
        count = DSP_ITEM_COUNT,
        icon = icon,
        title = title,
        value = percent,
        valueLabel = "$percent%",
        supported = true,
        eqEnabled = true,
        onValueChange = { viewModel.setDsp(update(it / 100f)) },
        onFinished = viewModel::persistDsp,
        valueRange = 0f..100f
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EqDeviceSection(state: EqualizerUiState, viewModel: EqualizerViewModel, bottomInset: Dp) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val device = state.currentDevice
    val profiles = state.savedProfiles
    val autoEnabled = state.autoEqPerDeviceEnabled
    val profileActive = autoEnabled && state.hasSavedDeviceProfile
    val count = if (profiles.isEmpty()) 2 else 3

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        M3SegmentedCardItem(
            index = 0,
            count = count,
            icon = (device?.kind ?: AudioOutputKind.SPEAKER).icon(),
            title = device?.name ?: stringResource(R.string.eq_device_none),
            subtitle = stringResource(if (profileActive) R.string.eq_device_active else R.string.eq_device_global),
            active = device != null && profileActive
        )
        M3SegmentedCardItem(
            index = 1,
            count = count,
            icon = Icons.Rounded.GraphicEq,
            title = stringResource(R.string.eq_device_auto),
            active = autoEnabled,
            checked = autoEnabled,
            onCheckedChange = viewModel::toggleAutoEqPerDevice
        )
        if (profiles.isNotEmpty()) {
            M3SegmentedCardItem(
                index = 2,
                count = count,
                icon = Icons.Rounded.Bookmarks,
                title = stringResource(R.string.eq_device_saved, profiles.size),
                active = expanded,
                onClick = { expanded = !expanded },
                trailing = { M3ExpandChevron(expanded) }
            )
        }
        M3SheetExpandable(visible = expanded && profiles.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                profiles.forEachIndexed { index, profile ->
                    M3SegmentedCardItem(
                        index = index,
                        count = profiles.size,
                        icon = (AudioOutputKind.entries.find { it.name == profile.kind } ?: AudioOutputKind.SPEAKER).icon(),
                        title = profile.displayName,
                        subtitle = eqPresetLabel(profile.preset),
                        trailing = {
                            IconButton(onClick = { viewModel.clearDeviceProfile(profile.deviceKey) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "${stringResource(R.string.common_delete)} ${profile.displayName}"
                                )
                            }
                        }
                    )
                }
            }
        }
        if (device != null && autoEnabled) {
            Spacer(modifier = Modifier.height(12.dp))
            val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            if (profileActive) {
                FilledTonalButton(
                    onClick = { viewModel.clearDeviceProfile(buildDeviceEqKey(device)) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = buttonModifier
                ) {
                    Text(stringResource(R.string.eq_device_clear))
                }
            } else {
                Button(
                    onClick = viewModel::saveCurrentForDevice,
                    shapes = ButtonDefaults.shapes(),
                    modifier = buttonModifier
                ) {
                    Text(stringResource(R.string.eq_device_save, device.name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
