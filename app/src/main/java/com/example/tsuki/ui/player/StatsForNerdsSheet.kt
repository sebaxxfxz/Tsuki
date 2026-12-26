package com.example.tsuki.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import com.example.tsuki.R
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.TSukiPlaybackService
import com.example.tsuki.playback.audio.AudioOutputDevice
import com.example.tsuki.playback.audio.AudioOutputKind
import com.example.tsuki.playback.audio.SpatialDspConfig
import com.example.tsuki.playback.audio.SpatialDspSettings
import com.example.tsuki.ui.theme.tabularNums
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun activeDspLabels(config: SpatialDspConfig): List<String> = listOfNotNull(
    if (config.crossfeed > 0f) stringResource(R.string.dsp_crossfeed) else null,
    if (config.stereoWidth != SpatialDspConfig.NEUTRAL_WIDTH) stringResource(R.string.dsp_stereo_width) else null,
    if (config.reverb > 0f) stringResource(R.string.dsp_reverb) else null,
    if (config.eightD) stringResource(R.string.dsp_eight_d) else null,
    if (config.vocalReduce > 0f) stringResource(R.string.dsp_vocal_reduce) else null
)

internal fun formatSampleRate(hz: Int): String? =
    if (hz <= 0) null else if (hz % 1000 == 0) "${hz / 1000} kHz" else String.format(Locale.US, "%.1f kHz", hz / 1000f)

internal fun formatCodecDetail(codec: String?, sampleRateHz: Int, bits: Int): String? = codec?.let {
    listOfNotNull(it, formatSampleRate(sampleRateHz), if (bits > 0) "$bits-bit" else null).joinToString(" · ")
}

private fun outputEncodingLabel(encoding: Int): String? = when (encoding) {
    0, C.ENCODING_INVALID -> null
    C.ENCODING_PCM_16BIT -> "PCM 16-bit"
    C.ENCODING_PCM_24BIT -> "PCM 24-bit"
    C.ENCODING_PCM_32BIT -> "PCM 32-bit"
    C.ENCODING_PCM_FLOAT -> "PCM float"
    else -> "Bitstream"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatsForNerdsSheet(
    playerController: PlayerController,
    audioOutputDevice: AudioOutputDevice,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ui by playerController.uiState.collectAsStateWithLifecycle()
    val base = ui.audioDiagnostics
    val stats by produceState(base, base) {
        while (true) {
            value = TSukiPlaybackService.instance?.liveDiagnostics(base) ?: base
            delay(1_000L)
        }
    }
    val none = "—"
    val yes = stringResource(R.string.nerd_stats_yes)
    val no = stringResource(R.string.nerd_stats_no)
    val kbps = if (ui.selectedAudioBitrate >= 1000) ui.selectedAudioBitrate / 1000 else ui.selectedAudioBitrate
    val streamTitle = stringResource(R.string.nerd_stats_section_stream)
    val outputTitle = stringResource(R.string.nerd_stats_section_output)
    val streamRows = listOf(
        stringResource(R.string.nerd_stats_track_id) to (ui.currentTrack?.let { it.videoId ?: it.id } ?: none),
        stringResource(R.string.nerd_stats_codec) to (ui.selectedAudioCodec ?: none),
        stringResource(R.string.nerd_stats_bitrate) to (if (kbps > 0) "$kbps kbps" else none),
        stringResource(R.string.nerd_stats_sample_rate) to (formatSampleRate(stats.sampleRateHz) ?: none),
        stringResource(R.string.nerd_stats_channels) to (if (stats.channelCount > 0) stats.channelCount.toString() else none),
        stringResource(R.string.nerd_stats_container) to (stats.containerMimeType ?: none),
        "itag" to (stats.itag ?: none),
        stringResource(R.string.nerd_stats_decoder) to (stats.decoderName ?: none),
        stringResource(R.string.nerd_stats_buffer) to String.format(Locale.US, "%.1f s", stats.bufferedDurationMs / 1000f),
        stringResource(R.string.nerd_stats_cached) to (if (stats.isCached) yes else no)
    )
    val outputRows = listOfNotNull(
        stringResource(R.string.audio_output_label) to audioOutputDevice.name,
        if (audioOutputDevice.kind == AudioOutputKind.BLUETOOTH) {
            stringResource(R.string.nerd_stats_bt_codec) to (
                formatCodecDetail(stats.bluetoothCodecLabel, stats.bluetoothSampleRateHz, stats.bluetoothBitsPerSample)
                    ?: audioOutputDevice.typeLabel
                )
        } else null,
        stringResource(R.string.nerd_stats_output_format) to (outputEncodingLabel(stats.pcmEncoding) ?: none),
        stringResource(R.string.nerd_stats_offload) to (if (stats.audioOffloadActive) yes else no),
        stringResource(R.string.nerd_stats_dsp) to activeDspLabels(SpatialDspSettings.config).joinToString(" · ").ifEmpty { none }
    )
    val title = stringResource(R.string.nerd_stats_title)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp)
            )
            StatsCard(streamTitle, streamRows)
            StatsCard(outputTitle, outputRows)
            FilledTonalButton(
                onClick = {
                    val report = buildString {
                        appendLine("TSuki · $title")
                        listOf(streamTitle to streamRows, outputTitle to outputRows).forEach { (section, rows) ->
                            appendLine()
                            appendLine(section)
                            rows.forEach { (label, value) -> appendLine("$label: $value") }
                        }
                    }.trim()
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText(title, report))
                    if (clipboard != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, context.getString(R.string.nerd_stats_copied), Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.nerd_stats_copy))
            }
        }
    }
}

@Composable
private fun StatsCard(title: String, rows: List<Pair<String, String>>) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
