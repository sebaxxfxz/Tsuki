package com.example.tsuki.ui.player

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.BitPerfectMode
import com.example.tsuki.playback.audio.BitPerfectState
import com.example.tsuki.playback.audio.icon
import com.example.tsuki.playback.audio.rememberAudioOutputState
import com.example.tsuki.playback.audio.resolveCurrentAudioOutput
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioOutputSheet(
    playerController: PlayerController,
    preferred: AudioOutputPreference?,
    onSelect: suspend (AudioOutputPreference?) -> Boolean,
    onError: () -> Unit,
    onCastError: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (_, options) = rememberAudioOutputState(preferred = preferred)
    val systemDefault = remember(options) { resolveCurrentAudioOutput(context, preferred = null) }
    var isApplying by remember { mutableStateOf(false) }
    val castState by playerController.castState.collectAsStateWithLifecycle()
    val activeCast = castState.activeDevice
    val ui by playerController.uiState.collectAsStateWithLifecycle()
    val bitPerfect = ui.bitPerfect

    DisposableEffect(playerController) {
        playerController.startCastDiscovery()
        onDispose { playerController.stopCastDiscovery() }
    }

    fun runCast(action: suspend () -> Boolean) {
        if (isApplying) return
        scope.launch {
            isApplying = true
            val ok = try {
                action()
            } finally {
                isApplying = false
            }
            if (!ok) onCastError()
        }
    }

    fun applySelection(target: AudioOutputPreference?) {
        if (isApplying) return
        scope.launch {
            isApplying = true
            val ok = runCatching { onSelect(target) }.getOrDefault(false)
            isApplying = false
            if (ok) {
                onDismiss()
            } else {
                onError()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isApplying) onDismiss() },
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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.audio_output_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isApplying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                }
                FilledTonalIconButton(
                    onClick = {
                        runCatching {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                Intent(Settings.Panel.ACTION_VOLUME)
                            } else {
                                Intent(Settings.ACTION_SOUND_SETTINGS)
                            }
                            context.startActivity(intent)
                        }
                    },
                    enabled = !isApplying
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.audio_output_system_volume)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            AudioOutputOptionRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.audio_output_auto_title),
                subtitle = stringResource(R.string.audio_output_auto_sub, systemDefault.name),
                selected = preferred == null && activeCast == null,
                enabled = !isApplying,
                onClick = { applySelection(null) }
            )

            options.forEach { option ->
                val isSelected = preferred != null && option.isCurrent && activeCast == null
                AudioOutputOptionRow(
                    icon = option.kind.icon(),
                    title = option.name,
                    subtitle = if (option.name == option.typeLabel) null else option.typeLabel,
                    selected = isSelected,
                    enabled = !isApplying && option.isSelectable,
                    onClick = { applySelection(option.toPreference()) }
                )
            }

            if (BitPerfectMode.isPlatformSupported() && bitPerfect.usbDacName != null && activeCast == null) {
                M3SegmentedCardItem(
                    index = 0,
                    count = 1,
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.bit_perfect_title),
                    subtitle = bitPerfectBadgeLabel(bitPerfect) ?: stringResource(
                        when {
                            !bitPerfect.isSupported -> R.string.bit_perfect_unsupported
                            bitPerfect.enabled -> R.string.bit_perfect_waiting
                            else -> R.string.bit_perfect_sub
                        }
                    ),
                    active = bitPerfect.engagedFormat != null,
                    checked = bitPerfect.isBypassingDsp,
                    onCheckedChange = if (bitPerfect.isSupported) playerController::setBitPerfectEnabled else null
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cast_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (activeCast != null) {
                    TextButton(
                        onClick = { runCast { playerController.disconnectCast() } },
                        enabled = !isApplying
                    ) {
                        Text(stringResource(R.string.cast_disconnect))
                    }
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            if (activeCast != null) {
                CastVolumeSlider(
                    volume = castState.volume,
                    onVolumeChange = playerController::setCastVolume
                )
            }

            val castDevices = remember(castState.discoveredDevices, activeCast) {
                listOfNotNull(activeCast) + castState.discoveredDevices.filterNot { it.id == activeCast?.id }
            }
            if (castDevices.isEmpty()) {
                Text(
                    text = stringResource(R.string.cast_searching),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
            castDevices.forEach { device ->
                val isActive = device.id == activeCast?.id
                AudioOutputOptionRow(
                    icon = if (isActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    title = device.name,
                    subtitle = if (device.id == castState.connectingDeviceId) {
                        stringResource(R.string.cast_connecting, device.protocol.label)
                    } else {
                        device.protocol.label
                    },
                    selected = isActive,
                    enabled = !isApplying,
                    onClick = { if (!isActive) runCast { playerController.selectCastDevice(device) } }
                )
            }
        }
    }
}

@Composable
internal fun bitPerfectBadgeLabel(state: BitPerfectState): String? {
    val format = state.engagedFormat ?: return null
    val rate = formatSampleRate(format.sampleRateHz) ?: return null
    return stringResource(R.string.bit_perfect_badge, rate, format.bitDepth)
}

@Composable
internal fun CastVolumeSlider(
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(R.string.cast_volume)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Slider(
            value = volume,
            onValueChange = onVolumeChange,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = label }
        )
    }
}

@Composable
private fun AudioOutputOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
