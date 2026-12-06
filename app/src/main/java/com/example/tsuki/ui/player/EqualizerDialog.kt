package com.example.tsuki.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.playback.AudioEqualizerHelper
import com.example.tsuki.playback.clampBandLevel
import com.example.tsuki.playback.interpolateEqBands
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

private val EQ_PRESETS: Map<String, List<Int>> = mapOf(
    "flat" to listOf(0, 0, 0, 0, 0),
    "rock" to listOf(500, 300, -200, 300, 600),
    "pop" to listOf(-150, 300, 450, 300, -150),
    "jazz" to listOf(400, 250, -150, 200, 350),
    "classical" to listOf(450, 350, -100, 350, 400),
    "bass" to listOf(700, 500, 0, -100, -200),
    "vocal" to listOf(-250, -100, 400, 450, 100),
    "electronic" to listOf(550, 300, 0, 300, 500),
    "acoustic" to listOf(350, 150, 250, 300, 200),
    "hiphop" to listOf(600, 400, -100, 200, 350),
    "late_night" to listOf(300, 150, 200, -150, -300)
)

private val EQ_PRESET_LEGACY: Map<String, String> = mapOf(
    "Plano" to "flat",
    "Rock" to "rock",
    "Pop" to "pop",
    "Jazz" to "jazz",
    "Clásica" to "classical",
    "Bass" to "bass",
    "Vocal" to "vocal",
    "Electrónica" to "electronic"
)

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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { PlayerPreferences(context) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var eqEnabled by remember { mutableStateOf(false) }
    var bassBoost by remember { mutableIntStateOf(0) }
    var virtualizer by remember { mutableIntStateOf(0) }
    var outputGain by remember { mutableIntStateOf(0) }
    var selectedPreset by remember { mutableStateOf("custom") }
    val bandLevels = remember { mutableStateListOf<Int>() }
    var capabilities by remember { mutableStateOf(AudioEqualizerHelper.capabilities) }
    val activeSession by AudioEqualizerHelper.sessionState.collectAsStateWithLifecycle()

    LaunchedEffect(activeSession) {
        capabilities = AudioEqualizerHelper.capabilities
        val count = if (capabilities.bandCount > 0) capabilities.bandCount else 5
        if (bandLevels.size != count) {
            val saved = prefs.eqBandLevels.first()
            bandLevels.clear()
            repeat(count) { index ->
                bandLevels.add(
                    clampBandLevel(
                        saved.getOrNull(index) ?: 0,
                        capabilities.minLevelMb,
                        capabilities.maxLevelMb
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        eqEnabled = prefs.eqEnabled.first()
        bassBoost = prefs.eqBassBoost.first()
        virtualizer = prefs.eqVirtualizer.first()
        outputGain = prefs.eqOutputGainMb.first()
        val savedPreset = prefs.eqPreset.first()
        selectedPreset = EQ_PRESET_LEGACY[savedPreset] ?: savedPreset
    }

    fun persistBandsAndPreset() {
        val snapshot = bandLevels.toList()
        val preset = selectedPreset
        scope.launch {
            prefs.setEqBandLevels(snapshot)
            prefs.setEqPreset(preset)
        }
    }

    fun pushCurrentStateToHelper(enabled: Boolean) {
        bandLevels.forEachIndexed { index, level ->
            AudioEqualizerHelper.setBandLevel(index, level)
        }
        AudioEqualizerHelper.setBassBoostStrength(bassBoost)
        AudioEqualizerHelper.setVirtualizerStrength(virtualizer)
        AudioEqualizerHelper.setOutputGainMb(outputGain)
        AudioEqualizerHelper.setEnabled(enabled)
    }

    fun applyPreset(name: String) {
        val levels = EQ_PRESETS[name] ?: return
        val count = if (bandLevels.isEmpty()) 5 else bandLevels.size
        val minLevel = capabilities.minLevelMb.coerceAtMost(-500)
        val maxLevel = capabilities.maxLevelMb.coerceAtLeast(500)
        val newValues = interpolateEqBands(levels, count, minLevel, maxLevel)
        newValues.forEachIndexed { index, value ->
            AudioEqualizerHelper.setBandLevel(index, value)
        }
        bandLevels.clear()
        bandLevels.addAll(newValues)
        persistBandsAndPreset()
    }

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
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.eq_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val presetLabel = eqPresetLabel(selectedPreset)
                    val subtitle = when {
                        capabilities.bandCount <= 0 -> stringResource(R.string.eq_waiting)
                        !eqEnabled -> stringResource(R.string.eq_disabled_status)
                        else -> "${stringResource(R.string.eq_bands_active, capabilities.bandCount)} · $presetLabel"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (eqEnabled && capabilities.bandCount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Switch(
                    checked = eqEnabled,
                    onCheckedChange = { checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        eqEnabled = checked
                        pushCurrentStateToHelper(checked)
                        scope.launch { prefs.setEqEnabled(checked) }
                    }
                )
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    if (capabilities.bandCount > 0) {
                        val presetKeys = remember(selectedPreset) {
                            if (selectedPreset == "custom") {
                                listOf("custom") + EQ_PRESETS.keys
                            } else {
                                EQ_PRESETS.keys.toList()
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presetKeys.forEach { presetName ->
                                val isSelected = selectedPreset == presetName
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedPreset = presetName
                                        if (presetName != "custom") {
                                            applyPreset(presetName)
                                        } else {
                                            persistBandsAndPreset()
                                        }
                                    },
                                    leadingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                                            )
                                        }
                                    } else null,
                                    label = {
                                        Text(
                                            text = eqPresetLabel(presetName),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    enabled = eqEnabled
                                )
                            }
                        }

                        val minLevel = capabilities.minLevelMb.coerceAtMost(-500)
                        val maxLevel = capabilities.maxLevelMb.coerceAtLeast(500)

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(212.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            if (bandLevels.size <= 6 && bandLevels.isNotEmpty()) {
                                EqCurveBackground(
                                    bandLevels = bandLevels,
                                    minLevel = minLevel,
                                    maxLevel = maxLevel,
                                    enabled = eqEnabled,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 24.dp, bottom = 24.dp, start = 16.dp, end = 16.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    bandLevels.forEachIndexed { index, level ->
                                        EqBandColumn(
                                            level = level,
                                            centerFreqMiliHz = capabilities.centerFreqMiliHz.getOrNull(index) ?: 0,
                                            minLevel = minLevel,
                                            maxLevel = maxLevel,
                                            enabled = eqEnabled,
                                            onValueChange = { value ->
                                                bandLevels[index] = value.toInt()
                                                AudioEqualizerHelper.setBandLevel(index, value.toInt())
                                                if (selectedPreset != "custom") selectedPreset = "custom"
                                            },
                                            onValueChangeFinished = { persistBandsAndPreset() },
                                            onDoubleTapReset = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                bandLevels[index] = 0
                                                AudioEqualizerHelper.setBandLevel(index, 0)
                                                if (selectedPreset != "custom") selectedPreset = "custom"
                                                persistBandsAndPreset()
                                            },
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    bandLevels.forEachIndexed { index, level ->
                                        EqBandColumn(
                                            level = level,
                                            centerFreqMiliHz = capabilities.centerFreqMiliHz.getOrNull(index) ?: 0,
                                            minLevel = minLevel,
                                            maxLevel = maxLevel,
                                            enabled = eqEnabled,
                                            onValueChange = { value ->
                                                bandLevels[index] = value.toInt()
                                                AudioEqualizerHelper.setBandLevel(index, value.toInt())
                                                if (selectedPreset != "custom") selectedPreset = "custom"
                                            },
                                            onValueChangeFinished = { persistBandsAndPreset() },
                                            onDoubleTapReset = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                bandLevels[index] = 0
                                                AudioEqualizerHelper.setBandLevel(index, 0)
                                                if (selectedPreset != "custom") selectedPreset = "custom"
                                                persistBandsAndPreset()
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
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
                        value = "${bassBoost / 10}%",
                        active = eqEnabled && bassSupported && bassBoost > 0,
                        enabled = eqEnabled && bassSupported
                    )
                    EqEffectSlider(
                        value = bassBoost,
                        onValueChange = {
                            bassBoost = it
                            AudioEqualizerHelper.setBassBoostStrength(it)
                        },
                        onFinished = { scope.launch { prefs.setEqBassBoost(bassBoost) } },
                        enabled = eqEnabled && bassSupported
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    EqEffectRow(
                        icon = Icons.Rounded.SurroundSound,
                        title = stringResource(R.string.eq_virtualizer),
                        subtitle = if (virtSupported) null else stringResource(R.string.eq_unavailable),
                        value = "${virtualizer / 10}%",
                        active = eqEnabled && virtSupported && virtualizer > 0,
                        enabled = eqEnabled && virtSupported
                    )
                    EqEffectSlider(
                        value = virtualizer,
                        onValueChange = {
                            virtualizer = it
                            AudioEqualizerHelper.setVirtualizerStrength(it)
                        },
                        onFinished = { scope.launch { prefs.setEqVirtualizer(virtualizer) } },
                        enabled = eqEnabled && virtSupported
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    EqEffectRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        title = stringResource(R.string.eq_gain),
                        subtitle = if (gainSupported) null else stringResource(R.string.eq_unavailable),
                        value = formatDb(outputGain / 100f),
                        active = eqEnabled && gainSupported && outputGain > 0,
                        enabled = eqEnabled && gainSupported
                    )
                    EqEffectSlider(
                        value = outputGain,
                        onValueChange = {
                            val clamped = it.coerceIn(0, 1500)
                            outputGain = clamped
                            AudioEqualizerHelper.setOutputGainMb(clamped)
                        },
                        onFinished = { scope.launch { prefs.setEqOutputGainMb(outputGain) } },
                        enabled = eqEnabled && gainSupported,
                        valueRange = 0f..1500f
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        for (i in bandLevels.indices) {
                            bandLevels[i] = 0
                            AudioEqualizerHelper.setBandLevel(i, 0)
                        }
                        bassBoost = 0
                        virtualizer = 0
                        outputGain = 0
                        AudioEqualizerHelper.setBassBoostStrength(0)
                        AudioEqualizerHelper.setVirtualizerStrength(0)
                        AudioEqualizerHelper.setOutputGainMb(0)
                        selectedPreset = "flat"
                        scope.launch {
                            prefs.setEqBandLevels(bandLevels.toList())
                            prefs.setEqPreset("flat")
                            prefs.setEqBassBoost(0)
                            prefs.setEqVirtualizer(0)
                            prefs.setEqOutputGainMb(0)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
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

@Composable
private fun EqCurveBackground(
    bandLevels: List<Int>,
    minLevel: Int,
    maxLevel: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val curveColor = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }
    val zeroLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val animatedFractions = bandLevels.mapIndexed { idx, level ->
        val total = (maxLevel - minLevel).takeIf { it > 0 } ?: 1
        val target = ((level - minLevel).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        animateFloatAsState(
            targetValue = target,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f),
            label = "eqCurvePt$idx"
        ).value
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val total = (maxLevel - minLevel).takeIf { it > 0 } ?: 1
        val zeroFraction = ((0 - minLevel).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val zeroY = h * (1f - zeroFraction)

        drawLine(
            color = zeroLineColor,
            start = Offset(0f, zeroY),
            end = Offset(w, zeroY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        )

        if (animatedFractions.size < 2) return@Canvas
        val step = w / (animatedFractions.size - 1).coerceAtLeast(1)
        val points = animatedFractions.mapIndexed { i, frac ->
            Offset(x = i * step, y = h * (1f - frac))
        }

        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(points.last().x, zeroY)
            lineTo(points.first().x, zeroY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    curveColor.copy(alpha = if (enabled) 0.22f else 0.08f),
                    curveColor.copy(alpha = 0.02f)
                )
            )
        )
        drawPath(
            path = strokePath,
            color = curveColor.copy(alpha = if (enabled) 0.65f else 0.30f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun EqBandColumn(
    level: Int,
    centerFreqMiliHz: Int,
    minLevel: Int,
    maxLevel: Int,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onDoubleTapReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
    ) {
        Text(
            text = formatDb(level / 100f),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (level != 0 && enabled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        VerticalEqSlider(
            value = level.toFloat(),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            onDoubleTapReset = onDoubleTapReset,
            valueRange = minLevel.toFloat()..maxLevel.toFloat(),
            enabled = enabled,
            modifier = Modifier.weight(1f).padding(vertical = 4.dp)
        )
        Text(
            text = formatFreq(centerFreqMiliHz),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun EqEffectRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    value: String,
    active: Boolean,
    enabled: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (active) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.secondaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    active -> MaterialTheme.colorScheme.onPrimaryContainer
                    enabled -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    active -> MaterialTheme.colorScheme.onPrimaryContainer
                    enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun EqEffectSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    onFinished: () -> Unit,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1000f
) {
    Slider(
        value = value.toFloat().coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = { onValueChange(it.toInt()) },
        onValueChangeFinished = onFinished,
        valueRange = valueRange,
        enabled = enabled,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

private fun formatFreq(miliHz: Int): String {
    val hz = miliHz / 1000
    return when {
        hz >= 1000 -> String.format(Locale.US, "%.1fk", hz / 1000f)
        else -> "${hz}Hz"
    }
}

private fun formatDb(db: Float): String =
    String.format(Locale.US, "%+.1fdB", db)

@Composable
private fun VerticalEqSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onDoubleTapReset: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackBgColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val zeroTickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val thumbColor = if (enabled) primaryColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val thumbInnerColor = MaterialTheme.colorScheme.onPrimary
    val activeTrackColor = if (enabled) primaryColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val verticalPadding = 12.dp
    val density = LocalDensity.current
    val paddingPx = with(density) { verticalPadding.toPx() }
    val haptic = LocalHapticFeedback.current

    var isDragging by remember { mutableStateOf(false) }
    var lastSign by remember { mutableIntStateOf(if (value > 0f) 1 else if (value < 0f) -1 else 0) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTapReset)

    val springValue by animateFloatAsState(
        targetValue = value,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
        label = "eqBandSpring"
    )
    val displayedValue = if (isDragging) value else springValue

    fun emitFromY(y: Float, height: Int) {
        val trackHeight = (height.toFloat() - (paddingPx * 2f)).coerceAtLeast(1f)
        val localY = (y - paddingPx).coerceIn(0f, trackHeight)
        val fraction = (1f - (localY / trackHeight)).coerceIn(0f, 1f)
        val newValue = valueRange.start + fraction * (valueRange.endInclusive - valueRange.start)
        val newSign = if (newValue > 40f) 1 else if (newValue < -40f) -1 else 0
        if (newSign != lastSign && (newSign == 0 || lastSign != 0)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastSign = newSign
        latestOnValueChange(newValue)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(48.dp)
            .semantics {
                if (enabled) {
                    progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                    setProgress { target ->
                        latestOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                        true
                    }
                }
            }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(valueRange, paddingPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                isDragging = true
                                val completed = verticalDrag(down.id) { change ->
                                    change.consume()
                                    emitFromY(change.position.y, size.height)
                                }
                                isDragging = false
                                if (completed) {
                                    latestOnFinished()
                                } else {
                                    latestOnFinished()
                                }
                            }
                        }
                        .pointerInput(valueRange, paddingPx) {
                            detectTapGestures(
                                onDoubleTap = { latestOnDoubleTap() },
                                onTap = { offset ->
                                    emitFromY(offset.y, size.height)
                                    latestOnFinished()
                                }
                            )
                        }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        val totalRange = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
        val fraction = ((displayedValue - valueRange.start) / totalRange).coerceIn(0f, 1f)

        Canvas(modifier = Modifier.fillMaxSize().padding(vertical = verticalPadding)) {
            val w = size.width
            val h = size.height
            val trackWidth = 8.dp.toPx()
            val thumbW = 20.dp.toPx()
            val thumbH = 12.dp.toPx()
            val trackX = w / 2f

            drawLine(
                color = trackBgColor,
                start = Offset(trackX, 0f),
                end = Offset(trackX, h),
                strokeWidth = trackWidth,
                cap = StrokeCap.Round
            )

            val zeroFraction = ((0f - valueRange.start) / totalRange).coerceIn(0f, 1f)
            val zeroY = h * (1f - zeroFraction)
            val thumbY = h * (1f - fraction)

            drawLine(
                color = zeroTickColor,
                start = Offset(trackX - 8.dp.toPx(), zeroY),
                end = Offset(trackX + 8.dp.toPx(), zeroY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawLine(
                color = activeTrackColor,
                start = Offset(trackX, zeroY),
                end = Offset(trackX, thumbY),
                strokeWidth = trackWidth,
                cap = StrokeCap.Round
            )

            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(trackX - thumbW / 2f, thumbY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f)
            )
            drawRoundRect(
                color = thumbInnerColor.copy(alpha = if (enabled) 0.9f else 0.45f),
                topLeft = Offset(trackX - thumbW * 0.25f, thumbY - 1.dp.toPx()),
                size = Size(thumbW * 0.5f, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}
