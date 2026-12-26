package com.example.tsuki.ui.player

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.local.PlayerPreferences
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.audio.AudioOutputKind
import com.example.tsuki.playback.audio.BluetoothCodecMonitor
import com.example.tsuki.playback.audio.SpatialDspConfig
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.playback.audio.rememberAudioOutputDevice
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.playback.audio.activeAudioOutputFlow
import com.example.tsuki.playback.audio.buildDeviceEqKey
import com.example.tsuki.playback.audio.resolveDeviceEqProfile
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.flow.combine
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun V9SoundSheetV9(
    playerController: PlayerController,
    qualityLabel: String?,
    sleepActive: Boolean,
    sleepRemainingMs: Long,
    playbackSpeed: Float,
    crossfadeEnabled: Boolean,
    crossfadeDurationSeconds: Float,
    onOpenEqualizer: () -> Unit,
    onOpenAudioOutput: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onAodClick: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val prefs = remember { PlayerPreferences(context) }
    val ui by playerController.uiState.collectAsStateWithLifecycle()
    val sleepTimerInfo by playerController.sleepTimerState.collectAsStateWithLifecycle()
    val audioSetting by playerController.audioQualitySetting.collectAsStateWithLifecycle(
        initialValue = PlayerPreferences.AUDIO_QUALITY_AUTO
    )
    val saverActive by playerController.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val activeEqFlow = remember {
        combine(
            activeAudioOutputFlow(context, prefs.preferredAudioOutput),
            prefs.autoEqPerDeviceEnabled,
            prefs.deviceEqProfiles,
            prefs.globalEqProfile
        ) { device, autoEnabled, profiles, global ->
            resolveDeviceEqProfile(buildDeviceEqKey(device), autoEnabled, profiles, global)
        }
    }
    val activeEq by activeEqFlow.collectAsStateWithLifecycle(initialValue = null)
    val eqPresetKey = activeEq?.preset ?: "custom"
    val eqEnabled = activeEq?.eqEnabled == true
    val connectivity = remember { com.example.tsuki.di.koinGet<ConnectivityObserver>() }
    val isOnline by connectivity.networkStatus.collectAsStateWithLifecycle(
        initialValue = connectivity.isCurrentlyOnline()
    )
    val currentTrack = ui.currentTrack

    var timerExpanded by rememberSaveable { mutableStateOf(sleepActive) }
    var qualityExpanded by rememberSaveable { mutableStateOf(false) }

    val pitch = ui.playbackPitchSemitones
    val skipSilence = ui.skipSilenceEnabled
    val normLevel = ui.loudnessNormalizerLevel
    val normLabels = listOf(
        stringResource(R.string.player_norm_off),
        stringResource(R.string.player_norm_gentle),
        stringResource(R.string.player_norm_balanced),
        stringResource(R.string.player_norm_energetic)
    )
    val pitchLabel = if (pitch == 0) {
        stringResource(R.string.player_speed_normal)
    } else {
        stringResource(R.string.player_pitch_semitones, pitch)
    }
    val dspConfig by prefs.spatialDsp.collectAsStateWithLifecycle(initialValue = SpatialDspConfig())
    val activeParts = mutableListOf<String>()
    if (abs(playbackSpeed - 1f) >= 0.01f) activeParts.add("${formatSpeed(playbackSpeed)}x")
    if (pitch != 0) activeParts.add(stringResource(R.string.player_pitch_semitones, pitch))
    if (normLevel > 0) activeParts.add(normLabels.getOrElse(normLevel) { normLabels.first() })
    if (crossfadeEnabled) activeParts.add(stringResource(R.string.player_crossfade))
    if (skipSilence) activeParts.add(stringResource(R.string.player_skip_silence))
    activeParts.addAll(activeDspLabels(dspConfig))
    val summary = if (activeParts.isEmpty()) {
        stringResource(R.string.sound_summary_none)
    } else {
        activeParts.joinToString(" · ")
    }
    val resetEffects = {
        playerController.setPlaybackSpeed(1f)
        playerController.setPlaybackPitch(0)
        playerController.setLoudnessNormalizerLevel(0)
        playerController.setCrossfadeEnabled(false)
        playerController.setSkipSilenceEnabled(false)
        playerController.setSpatialDsp(SpatialDspConfig())
    }

    val effectiveLabel = when (playerController.currentEffectiveQuality()) {
        PlayerPreferences.AUDIO_QUALITY_HIGH -> stringResource(R.string.set_quality_high)
        PlayerPreferences.AUDIO_QUALITY_MEDIUM -> stringResource(R.string.set_quality_medium)
        PlayerPreferences.AUDIO_QUALITY_LOW -> stringResource(R.string.set_quality_low)
        else -> stringResource(R.string.set_quality_auto)
    }
    val qualitySupport = listOfNotNull(
        effectiveLabel,
        qualityLabel,
        if (saverActive) stringResource(R.string.player_quality_saver_on) else null
    ).joinToString(" • ")

    val qualityOptions = listOf(
        stringResource(R.string.set_quality_auto) to PlayerPreferences.AUDIO_QUALITY_AUTO,
        stringResource(R.string.set_quality_high) to PlayerPreferences.AUDIO_QUALITY_HIGH,
        stringResource(R.string.set_quality_medium) to PlayerPreferences.AUDIO_QUALITY_MEDIUM,
        stringResource(R.string.set_quality_low) to PlayerPreferences.AUDIO_QUALITY_LOW
    )

    val eqSupport = when {
        !eqEnabled -> stringResource(R.string.sound_eq_off)
        eqPresetKey == "custom" -> stringResource(R.string.sound_eq_custom)
        else -> eqPresetLabel(eqPresetKey)
    }
    val sleepSupport = when {
        sleepActive && sleepRemainingMs < 0 -> stringResource(R.string.player_sleep_end)
        sleepActive -> stringResource(
            R.string.player_sleep_in,
            (sleepRemainingMs / 60000).toInt(),
            ((sleepRemainingMs % 60000) / 1000).toInt()
        )
        else -> stringResource(R.string.player_sleep_off)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.player_sound),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeParts.isNotEmpty()) {
                    TextButton(onClick = resetEffects) {
                        Text(stringResource(R.string.sound_reset))
                    }
                }
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.common_close)
                    )
                }
            }

            val preferredAudioOutput by prefs.preferredAudioOutput.collectAsStateWithLifecycle(initialValue = null)
            val audioOutputDevice = rememberAudioOutputDevice(preferred = preferredAudioOutput)
            val castState by playerController.castState.collectAsStateWithLifecycle()
            val castDevice = castState.activeDevice
            val isBluetooth = castDevice == null && audioOutputDevice.kind == AudioOutputKind.BLUETOOTH
            val diagnostics = ui.audioDiagnostics
            val btCodec = diagnostics.bluetoothCodecLabel.takeIf { isBluetooth }
            val requestBtCodec = rememberBluetoothCodecRequest(preferredAudioOutput)
            M3SegmentedCardItem(
                index = 0,
                count = 1,
                icon = if (castDevice != null) Icons.Rounded.CastConnected else audioOutputDevice.kind.icon(),
                title = castDevice?.name ?: listOfNotNull(audioOutputDevice.name, btCodec).joinToString(" · "),
                subtitle = listOfNotNull(
                    stringResource(R.string.audio_output_label),
                    castDevice?.protocol?.label ?: bitPerfectBadgeLabel(ui.bitPerfect)
                        ?: audioOutputDevice.typeLabel.takeIf { it != audioOutputDevice.name },
                    if (btCodec != null) formatSampleRate(diagnostics.bluetoothSampleRateHz) else null,
                    if (btCodec != null && diagnostics.bluetoothBitsPerSample > 0) {
                        "${diagnostics.bluetoothBitsPerSample}-bit"
                    } else null
                ).joinToString(" • "),
                contentBelow = if (isBluetooth && btCodec == null && BluetoothCodecMonitor.isReadSupported()) {
                    {
                        TextButton(
                            onClick = requestBtCodec,
                            modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                        ) {
                            Text(stringResource(R.string.bt_codec_show))
                        }
                    }
                } else null,
                active = castDevice != null || audioOutputDevice.kind != AudioOutputKind.SPEAKER,
                onClick = {
                    if (onOpenAudioOutput != null) {
                        onOpenAudioOutput()
                    } else {
                        runCatching {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                Intent(Settings.Panel.ACTION_VOLUME)
                            } else {
                                Intent(Settings.ACTION_SOUND_SETTINGS)
                            }
                            context.startActivity(intent)
                        }
                    }
                },
                trailing = { M3SheetChevron() }
            )

            if (castDevice == null && ui.bitPerfect.isBypassingDsp) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (ui.bitPerfect.engagedFormat != null) {
                                R.string.bit_perfect_dsp_bypass
                            } else {
                                R.string.bit_perfect_dsp_waiting
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            M3SheetSectionHeader(stringResource(R.string.sound_speed_pitch))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                var speedDraft by remember(playbackSpeed) {
                    mutableFloatStateOf(playbackSpeed.coerceIn(0.5f, 2f))
                }
                val speedPresets = listOf(0.75f, 1f, 1.25f, 1.5f)
                M3SegmentedCardItem(
                    index = 0,
                    count = 2,
                    icon = Icons.Rounded.Speed,
                    title = stringResource(R.string.player_speed),
                    active = abs(playbackSpeed - 1f) >= 0.01f,
                    trailing = {
                        if (abs(playbackSpeed - 1f) >= 0.01f) {
                            IconButton(onClick = { playerController.setPlaybackSpeed(1f) }) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = stringResource(R.string.sound_reset),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "${formatSpeed(speedDraft)}x",
                            style = MaterialTheme.typography.titleMedium.tabularNums(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    contentBelow = {
                        val speedDescription = stringResource(R.string.player_speed)
                        Slider(
                            value = speedDraft,
                            onValueChange = { speedDraft = it },
                            onValueChangeFinished = { playerController.setPlaybackSpeed(speedDraft) },
                            valueRange = 0.5f..2f,
                            steps = 5,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .semantics { contentDescription = speedDescription }
                        )
                        M3ConnectedSegmentedBar(
                            options = speedPresets.map { "${formatSpeed(it)}x" },
                            selectedIndex = speedPresets.indexOfFirst { abs(playbackSpeed - it) < 0.01f },
                            onSelect = { playerController.setPlaybackSpeed(speedPresets[it]) },
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                        )
                    }
                )
                val presetIndex = when {
                    abs(playbackSpeed - 1f) < 0.01f && pitch == 0 -> 0
                    abs(playbackSpeed - 1.25f) < 0.01f && pitch == 2 -> 1
                    abs(playbackSpeed - 0.85f) < 0.01f && pitch == -2 -> 2
                    else -> -1
                }
                M3SegmentedCardItem(
                    index = 1,
                    count = 2,
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.player_pitch),
                    subtitle = pitchLabel,
                    active = pitch != 0,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalIconButton(
                                onClick = { playerController.setPlaybackPitch((pitch - 1).coerceAtLeast(-6)) },
                                enabled = pitch > -6
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = stringResource(R.string.stats_less)
                                )
                            }
                            Text(
                                text = if (pitch > 0) "+$pitch" else "$pitch",
                                style = MaterialTheme.typography.titleMedium.tabularNums(),
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(36.dp)
                            )
                            FilledTonalIconButton(
                                onClick = { playerController.setPlaybackPitch((pitch + 1).coerceAtMost(6)) },
                                enabled = pitch < 6
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.stats_more)
                                )
                            }
                        }
                    },
                    contentBelow = {
                        M3ConnectedSegmentedBar(
                            options = listOf(
                                stringResource(R.string.player_preset_original),
                                stringResource(R.string.player_preset_nightcore),
                                stringResource(R.string.player_preset_slowed)
                            ),
                            selectedIndex = presetIndex,
                            onSelect = { idx ->
                                when (idx) {
                                    0 -> playerController.setAudioPreset(1f, 0)
                                    1 -> playerController.setAudioPreset(1.25f, 2)
                                    2 -> playerController.setAudioPreset(0.85f, -2)
                                }
                            },
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        )
                    }
                )
            }

            M3SheetSectionHeader(stringResource(R.string.sound_section_audio))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                M3SegmentedCardItem(
                    index = 0,
                    count = 3,
                    icon = Icons.Rounded.Equalizer,
                    title = stringResource(R.string.player_eq),
                    subtitle = eqSupport,
                    active = eqEnabled,
                    onClick = {
                        onDismiss()
                        onOpenEqualizer()
                    },
                    trailing = { M3SheetChevron() }
                )
                M3SegmentedCardItem(
                    index = 1,
                    count = 3,
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    title = stringResource(R.string.player_norm),
                    subtitle = if (normLevel > 0) {
                        normLabels.getOrElse(normLevel) { normLabels.first() }
                    } else {
                        stringResource(R.string.player_norm_on)
                    },
                    active = normLevel > 0,
                    contentBelow = {
                        M3ConnectedSegmentedBar(
                            options = normLabels.map { it.substringBefore(" (") },
                            selectedIndex = normLevel,
                            onSelect = { playerController.setLoudnessNormalizerLevel(it) },
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        )
                    }
                )
                M3SegmentedCardItem(
                    index = 2,
                    count = 3,
                    icon = Icons.Rounded.HighQuality,
                    title = stringResource(R.string.player_quality),
                    subtitle = qualitySupport,
                    active = qualityExpanded,
                    onClick = { qualityExpanded = !qualityExpanded },
                    trailing = { M3ExpandChevron(qualityExpanded) },
                    contentBelow = {
                        M3SheetExpandable(visible = qualityExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                M3ConnectedSegmentedBar(
                                    options = qualityOptions.map { it.first },
                                    selectedIndex = qualityOptions.indexOfFirst { it.second == audioSetting }.coerceAtLeast(0),
                                    onSelect = { idx ->
                                        qualityOptions.getOrNull(idx)?.second?.let {
                                            playerController.setAudioQualitySetting(it)
                                        }
                                    }
                                )
                                val streams = ui.availableAudioStreams
                                if (streams.isNotEmpty()) {
                                    val codecs = streams.mapNotNull { it.codec?.takeIf { c -> c.isNotBlank() } }.distinct()
                                    val bitrates = streams
                                        .map { it.bitrate }
                                        .sortedDescending()
                                        .distinctBy { if (it >= 1000) it / 1000 else it }
                                    Text(
                                        text = stringResource(R.string.sound_stream),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        codecs.forEach { codec ->
                                            val codecStreams = streams.filter { it.codec == codec }
                                            val eligibleForCodec = if (saverActive) {
                                                codecStreams.filter {
                                                    com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(it.bitrate) <=
                                                        com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
                                                }
                                            } else codecStreams
                                            FilterChip(
                                                selected = ui.selectedAudioCodec == codec,
                                                enabled = !saverActive || eligibleForCodec.isNotEmpty(),
                                                onClick = {
                                                    val pool = eligibleForCodec.ifEmpty { codecStreams }
                                                    pool.let { list ->
                                                        list.firstOrNull { it.bitrate == ui.selectedAudioBitrate }
                                                            ?: if (saverActive) list.minByOrNull { it.bitrate } else list.maxByOrNull { it.bitrate }
                                                    }?.let { playerController.selectAudioStream(it) }
                                                },
                                                label = { Text(codec, style = MaterialTheme.typography.labelLarge.tabularNums()) }
                                            )
                                        }
                                        bitrates.forEach { bitrate ->
                                            val kbps = if (bitrate >= 1000) bitrate / 1000 else bitrate
                                            val allowedBySaver = !saverActive ||
                                                com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(bitrate) <=
                                                com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
                                            FilterChip(
                                                selected = ui.selectedAudioBitrate == bitrate,
                                                enabled = allowedBySaver,
                                                onClick = {
                                                    streams.filter { it.bitrate == bitrate }.let { list ->
                                                        list.firstOrNull { it.codec == ui.selectedAudioCodec }
                                                            ?: list.first()
                                                    }.let { playerController.selectAudioStream(it) }
                                                },
                                                label = { Text("$kbps kbps", style = MaterialTheme.typography.labelLarge.tabularNums()) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                )
            }

            M3SheetSectionHeader(stringResource(R.string.sound_section_playback))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                M3SegmentedCardItem(
                    index = 0,
                    count = 3,
                    icon = Icons.Rounded.BlurOn,
                    title = stringResource(R.string.player_crossfade),
                    subtitle = stringResource(R.string.player_crossfade_sub),
                    active = crossfadeEnabled,
                    checked = crossfadeEnabled,
                    onCheckedChange = { playerController.setCrossfadeEnabled(it) },
                    contentBelow = {
                        M3SheetExpandable(visible = crossfadeEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val crossfadeDescription = stringResource(R.string.player_crossfade)
                                Slider(
                                    value = crossfadeDurationSeconds,
                                    onValueChange = { playerController.setCrossfadeDuration(it) },
                                    valueRange = 1f..12f,
                                    steps = 10,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { contentDescription = crossfadeDescription }
                                )
                                Text(
                                    text = "${crossfadeDurationSeconds.roundToInt()}s",
                                    style = MaterialTheme.typography.titleMedium.tabularNums(),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(36.dp)
                                )
                            }
                        }
                    }
                )
                M3SegmentedCardItem(
                    index = 1,
                    count = 3,
                    icon = Icons.Rounded.FastForward,
                    title = stringResource(R.string.player_skip_silence),
                    subtitle = stringResource(R.string.player_skip_silence_sub),
                    active = skipSilence,
                    checked = skipSilence,
                    onCheckedChange = { playerController.setSkipSilenceEnabled(it) }
                )
                M3SegmentedCardItem(
                    index = 2,
                    count = 3,
                    icon = Icons.Rounded.Bedtime,
                    title = stringResource(R.string.player_sleep),
                    subtitle = sleepSupport,
                    active = sleepActive,
                    onClick = { timerExpanded = !timerExpanded },
                    trailing = { M3ExpandChevron(timerExpanded) },
                    contentBelow = {
                        M3SheetExpandable(visible = timerExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val timerMinutes = listOf(5, 15, 30, 45, 60)
                                M3ConnectedSegmentedBar(
                                    options = timerMinutes.map { stringResource(R.string.player_minutes, it) },
                                    selectedIndex = timerMinutes.indexOfFirst { it == sleepTimerInfo.selectedMinutes },
                                    onSelect = { idx ->
                                        val minutes = timerMinutes[idx]
                                        if (sleepTimerInfo.selectedMinutes == minutes) {
                                            playerController.cancelSleepTimer()
                                        } else {
                                            playerController.setSleepTimer(minutes)
                                        }
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FilterChip(
                                        selected = sleepTimerInfo.stopAtSongEnd,
                                        onClick = {
                                            if (sleepTimerInfo.stopAtSongEnd) {
                                                playerController.cancelSleepTimer()
                                            } else {
                                                playerController.setSleepTimerEndOfSong()
                                            }
                                        },
                                        label = { Text(stringResource(R.string.player_stop_at_end)) },
                                        leadingIcon = if (sleepTimerInfo.stopAtSongEnd) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                                                )
                                            }
                                        } else null
                                    )
                                    if (sleepActive) {
                                        TextButton(onClick = { playerController.cancelSleepTimer() }) {
                                            Text(stringResource(R.string.player_stop))
                                        }
                                    }
                                }
                            }
                        }
                    }
                )
            }

            M3SheetSectionHeader(stringResource(R.string.sound_section_shortcuts))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                M3QuickTileButton(
                    icon = Icons.Rounded.DarkMode,
                    label = stringResource(R.string.player_aod),
                    onClick = {
                        onDismiss()
                        onAodClick()
                    },
                    modifier = Modifier.weight(1f)
                )
                currentTrack?.let { track ->
                    M3QuickTileButton(
                        icon = Icons.Rounded.Radio,
                        label = stringResource(R.string.player_radio),
                        onClick = {
                            onDismiss()
                            if (!isOnline) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.common_no_connection),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                playerController.startRadio(track)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.pld_starting_radio_artist, track.artist),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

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
    else -> stringResource(R.string.sound_eq_custom)
}

private fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100).roundToInt() / 100f
    return rounded.toString().trimEnd('0').trimEnd('.')
}
