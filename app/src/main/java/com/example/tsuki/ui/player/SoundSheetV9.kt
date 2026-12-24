package com.example.tsuki.ui.player

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.playback.audio.rememberAudioOutputDevice
import com.example.tsuki.util.ConnectivityObserver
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
    val eqPresetKey by prefs.eqPreset.collectAsStateWithLifecycle(initialValue = "custom")
    val eqEnabled by prefs.eqEnabled.collectAsStateWithLifecycle(initialValue = false)
    val connectivity = remember { com.example.tsuki.di.koinGet<ConnectivityObserver>() }
    val isOnline by connectivity.networkStatus.collectAsStateWithLifecycle(
        initialValue = connectivity.isCurrentlyOnline()
    )
    val currentTrack = ui.currentTrack

    var timerExpanded by rememberSaveable { mutableStateOf(sleepActive) }
    var speedExpanded by rememberSaveable { mutableStateOf(false) }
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
    val speedLabel = if (abs(playbackSpeed - 1f) < 0.01f) {
        stringResource(R.string.player_speed_normal)
    } else {
        "${formatSpeed(playbackSpeed)}x"
    }
    val pitchLabel = if (pitch == 0) {
        stringResource(R.string.player_speed_normal)
    } else {
        stringResource(R.string.player_pitch_semitones, pitch)
    }
    val activeParts = mutableListOf<String>()
    if (abs(playbackSpeed - 1f) >= 0.01f) activeParts.add("${formatSpeed(playbackSpeed)}x")
    if (pitch != 0) activeParts.add(stringResource(R.string.player_pitch_semitones, pitch))
    if (normLevel > 0) activeParts.add(normLabels.getOrElse(normLevel) { normLabels.first() })
    if (crossfadeEnabled) activeParts.add(stringResource(R.string.player_crossfade))
    if (skipSilence) activeParts.add(stringResource(R.string.player_skip_silence))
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.player_sound),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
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
            SoundSheetCard {
                SoundSheetRow(
                    icon = audioOutputDevice.kind.icon(),
                    title = audioOutputDevice.name,
                    support = if (audioOutputDevice.name == audioOutputDevice.typeLabel) {
                        stringResource(R.string.audio_output_label)
                    } else {
                        "${stringResource(R.string.audio_output_label)} • ${audioOutputDevice.typeLabel}"
                    },
                    supportActive = audioOutputDevice.kind != AudioOutputKind.SPEAKER,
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
                    }
                )
            }
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                M3HeroStatusTile(
                    icon = Icons.Rounded.Equalizer,
                    title = stringResource(R.string.player_eq),
                    subtitle = eqSupport,
                    active = eqEnabled,
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = {
                        onDismiss()
                        onOpenEqualizer()
                    },
                    modifier = Modifier.weight(1f)
                )
                M3HeroStatusTile(
                    icon = Icons.Rounded.Bedtime,
                    title = stringResource(R.string.player_sleep),
                    subtitle = sleepSupport,
                    active = sleepActive,
                    activeContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { timerExpanded = !timerExpanded },
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(
                visible = timerExpanded,
                enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 520f)) + fadeIn(),
                exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 620f)) + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.sound_section_timer),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (sleepActive) {
                                TextButton(onClick = { playerController.cancelSleepTimer() }) {
                                    Text(stringResource(R.string.player_stop))
                                }
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                            listOf(5, 15, 30, 45, 60).forEach { minutes ->
                                FilterChip(
                                    selected = sleepTimerInfo.selectedMinutes == minutes,
                                    onClick = {
                                        if (sleepTimerInfo.selectedMinutes == minutes) {
                                            playerController.cancelSleepTimer()
                                        } else {
                                            playerController.setSleepTimer(minutes)
                                        }
                                    },
                                    label = { Text(stringResource(R.string.player_minutes, minutes)) }
                                )
                            }
                        }
                    }
                }
            }

            M3SheetSectionHeader(stringResource(R.string.sound_section_audio))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                M3SegmentedCardItem(
                    index = 0,
                    count = 2,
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
                            options = normLabels,
                            selectedIndex = normLevel,
                            onSelect = { playerController.setLoudnessNormalizerLevel(it) },
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                        )
                    }
                )
                M3SegmentedCardItem(
                    index = 1,
                    count = 2,
                    icon = Icons.Rounded.HighQuality,
                    title = stringResource(R.string.player_quality),
                    subtitle = qualitySupport,
                    active = qualityExpanded,
                    onClick = { qualityExpanded = !qualityExpanded },
                    trailing = { M3ExpandChevron(qualityExpanded) },
                    contentBelow = {
                        AnimatedVisibility(
                            visible = qualityExpanded,
                            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 520f)) + fadeIn(),
                            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 620f)) + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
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
                                                label = { Text(codec) }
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
                                                label = { Text("$kbps kbps") }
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
                val speedActive = abs(playbackSpeed - 1f) >= 0.01f || pitch != 0
                val presetIndex = when {
                    abs(playbackSpeed - 1f) < 0.01f && pitch == 0 -> 0
                    abs(playbackSpeed - 1.25f) < 0.01f && pitch == 2 -> 1
                    abs(playbackSpeed - 0.85f) < 0.01f && pitch == -2 -> 2
                    else -> -1
                }
                val presetLabels = listOf(
                    stringResource(R.string.player_preset_original),
                    stringResource(R.string.player_preset_nightcore),
                    stringResource(R.string.player_preset_slowed)
                )
                M3SegmentedCardItem(
                    index = 0,
                    count = 3,
                    icon = Icons.Rounded.Speed,
                    title = stringResource(R.string.sound_speed_pitch),
                    subtitle = "$speedLabel • $pitchLabel",
                    active = speedActive,
                    onClick = { speedExpanded = !speedExpanded },
                    trailing = { M3ExpandChevron(speedExpanded) },
                    contentBelow = {
                        AnimatedVisibility(
                            visible = speedExpanded,
                            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 520f)) + fadeIn(),
                            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 620f)) + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                M3ConnectedSegmentedBar(
                                    options = presetLabels,
                                    selectedIndex = presetIndex,
                                    onSelect = { idx ->
                                        when (idx) {
                                            0 -> playerController.setAudioPreset(1f, 0)
                                            1 -> playerController.setAudioPreset(1.25f, 2)
                                            2 -> playerController.setAudioPreset(0.85f, -2)
                                        }
                                    }
                                )
                                var speedDraft by remember(playbackSpeed) {
                                    mutableFloatStateOf(playbackSpeed.coerceIn(0.5f, 2f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_speed),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Slider(
                                        value = speedDraft,
                                        onValueChange = { speedDraft = it },
                                        onValueChangeFinished = { playerController.setPlaybackSpeed(speedDraft) },
                                        valueRange = 0.5f..2f,
                                        steps = 5,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = "${formatSpeed(speedDraft)}x",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_pitch),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedIconButton(
                                        onClick = { playerController.setPlaybackPitch((pitch - 1).coerceAtLeast(-6)) },
                                        enabled = pitch > -6,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Remove,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = pitchLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (pitch != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .width(88.dp)
                                                .padding(vertical = 6.dp)
                                        )
                                    }
                                    OutlinedIconButton(
                                        onClick = { playerController.setPlaybackPitch((pitch + 1).coerceAtMost(6)) },
                                        enabled = pitch < 6,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
                M3SegmentedCardItem(
                    index = 1,
                    count = 3,
                    icon = Icons.Rounded.BlurOn,
                    title = stringResource(R.string.player_crossfade),
                    subtitle = if (crossfadeEnabled) {
                        "${crossfadeDurationSeconds.roundToInt()}s • ${stringResource(R.string.player_crossfade_sub)}"
                    } else {
                        stringResource(R.string.player_crossfade_sub)
                    },
                    active = crossfadeEnabled,
                    trailing = {
                        Switch(
                            checked = crossfadeEnabled,
                            onCheckedChange = { playerController.setCrossfadeEnabled(it) }
                        )
                    },
                    contentBelow = {
                        AnimatedVisibility(
                            visible = crossfadeEnabled,
                            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 520f)) + fadeIn(),
                            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 620f)) + fadeOut()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Slider(
                                    value = crossfadeDurationSeconds,
                                    onValueChange = { playerController.setCrossfadeDuration(it) },
                                    valueRange = 1f..12f,
                                    steps = 10,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = "${crossfadeDurationSeconds.roundToInt()}s",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                )
                M3SegmentedCardItem(
                    index = 2,
                    count = 3,
                    icon = Icons.Rounded.FastForward,
                    title = stringResource(R.string.player_skip_silence),
                    subtitle = stringResource(R.string.player_skip_silence_sub),
                    active = skipSilence,
                    trailing = {
                        Switch(
                            checked = skipSilence,
                            onCheckedChange = { playerController.setSkipSilenceEnabled(it) }
                        )
                    }
                )
            }

            M3SheetSectionHeader(stringResource(R.string.sound_section_shortcuts))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            Spacer(modifier = Modifier.height(4.dp))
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
