package com.example.tsuki.ui.screens.recognition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.player.rememberReducedMotion

@Composable
internal fun RecognitionStatusHeader(
    phase: RecognitionPhase,
    round: Int,
    levelState: State<Float>,
    progressState: State<Float>,
    showLowAudio: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = phase,
        transitionSpec = {
            fadeIn(M3MotionTokens.effectsDefault()).togetherWith(fadeOut(M3MotionTokens.effectsFast()))
        },
        contentAlignment = Alignment.TopCenter,
        label = "recognitionStatus",
        modifier = modifier.fillMaxWidth()
    ) { current ->
        val titleRes = when (current) {
            RecognitionPhase.IDLE -> R.string.rec_tap_listen
            RecognitionPhase.LISTENING -> if (round > 1) R.string.rec_still_listening else R.string.rec_listening
            RecognitionPhase.PROCESSING -> R.string.rec_identifying
            else -> null
        }
        if (titleRes != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                if (current == RecognitionPhase.IDLE) {
                    SupportingText(stringResource(R.string.rec_hint))
                }
                if (current == RecognitionPhase.LISTENING) {
                    val reducedMotion = rememberReducedMotion()
                    LinearWavyProgressIndicator(
                        progress = { progressState.value.coerceIn(0f, 1f) },
                        amplitude = { if (reducedMotion) 0f else 1f },
                        modifier = Modifier.width(200.dp)
                    )
                    LevelChip(levelState = levelState, showLowAudio = showLowAudio)
                    SupportingText(
                        text = stringResource(R.string.rec_tap_stop),
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportingText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@Composable
private fun LevelChip(levelState: State<Float>, showLowAudio: Boolean) {
    val band by remember(levelState) {
        derivedStateOf { levelBandOf(levelState.value.coerceIn(0f, 1f)) }
    }
    val container by animateColorAsState(
        targetValue = if (showLowAudio) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "levelChip"
    )
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = if (showLowAudio) {
            MaterialTheme.colorScheme.onTertiaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = if (showLowAudio) Icons.Rounded.Warning else Icons.Rounded.GraphicEq,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(
                    when {
                        showLowAudio -> R.string.rec_low_audio
                        band == LevelBand.LOW -> R.string.rec_level_low
                        band == LevelBand.OK -> R.string.rec_level_ok
                        else -> R.string.rec_level_high
                    }
                ),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
internal fun RecognitionNoMatchCard(onKeepListening: () -> Unit, onRetry: () -> Unit) {
    StatusCard(
        icon = Icons.Rounded.MusicOff,
        title = stringResource(R.string.rec_missed),
        message = stringResource(R.string.rec_louder),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        TextButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.common_retry))
        }
        ActionButton(Icons.Rounded.GraphicEq, stringResource(R.string.rec_keep_listening), onKeepListening)
    }
}

@Composable
internal fun RecognitionErrorCard(message: String, onRetry: () -> Unit) {
    val offline = message == stringResource(R.string.rec_offline)
    val microphone = message == stringResource(R.string.rec_no_mic) ||
        message == stringResource(R.string.rec_mic_missing) ||
        message == stringResource(R.string.rec_mic_read)
    StatusCard(
        icon = when {
            offline -> Icons.Rounded.CloudOff
            microphone -> Icons.Rounded.MicOff
            else -> Icons.Rounded.ErrorOutline
        },
        title = stringResource(if (offline) R.string.rec_offline_title else R.string.rec_oops),
        message = if (offline) stringResource(R.string.rec_offline_body) else message,
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        ActionButton(
            icon = Icons.Rounded.Refresh,
            label = stringResource(R.string.common_retry),
            onClick = onRetry,
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(label)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusCard(
    icon: ImageVector,
    title: String,
    message: String,
    containerColor: Color,
    contentColor: Color,
    actions: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth()
            ) {
                actions()
            }
        }
    }
}
