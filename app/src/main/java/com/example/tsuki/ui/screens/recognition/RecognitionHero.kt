package com.example.tsuki.ui.screens.recognition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.ui.components.M3MotionTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val WaveVertexCount = 72

private fun buildOrganicWavePath(
    center: Offset,
    baseRadius: Float,
    lobes: Float,
    amplitude: Float,
    rotationRad: Float,
    path: Path
) {
    path.reset()
    val twoPi = (2.0 * PI).toFloat()
    for (i in 0 until WaveVertexCount) {
        val angle = (i.toFloat() / WaveVertexCount) * twoPi
        val r = baseRadius * (1f + amplitude * cos(lobes * angle))
        val rotatedAngle = angle + rotationRad
        val x = center.x + r * cos(rotatedAngle)
        val y = center.y + r * sin(rotatedAngle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}

@Composable
internal fun RecognitionHero(
    phase: RecognitionPhase,
    levelState: State<Float>,
    progressState: State<Float>,
    round: Int,
    showLowAudio: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val calm = phase == RecognitionPhase.NOMATCH || phase == RecognitionPhase.ERROR

    val infiniteTransition = rememberInfiniteTransition(label = "heroWaves")
    val breathState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "heroBreath"
    )
    val slowSpinState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing)),
        label = "heroSlowSpin"
    )
    val activeSpinState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "heroActiveSpin"
    )
    val fastSpinState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "heroFastSpin"
    )
    val ripplePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "heroRipple"
    )
    val barWaveState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "heroBarWave"
    )

    val targetLobes = when (phase) {
        RecognitionPhase.IDLE -> 9f
        RecognitionPhase.LISTENING -> 12f
        RecognitionPhase.PROCESSING -> 8f
        else -> 6f
    }

    val animatedLobesState = animateFloatAsState(
        targetValue = targetLobes,
        animationSpec = M3MotionTokens.spatialSlow(),
        label = "heroLobes"
    )
    val smoothLevelState = animateFloatAsState(
        targetValue = if (phase == RecognitionPhase.LISTENING) levelState.value.coerceIn(0f, 1f) else 0f,
        animationSpec = M3MotionTokens.spatialFast(),
        label = "heroSmoothLevel"
    )
    val levelBand by remember {
        derivedStateOf { levelBandOf(levelState.value.coerceIn(0f, 1f)) }
    }

    val btnColorStart = when {
        calm -> surfaceHighest
        phase == RecognitionPhase.PROCESSING -> tertiary
        else -> primary
    }
    val btnColorEnd = when {
        calm -> surfaceHigh
        phase == RecognitionPhase.PROCESSING -> primary
        else -> tertiary
    }

    val wavePath = remember { Path() }
    val buttonPath = remember { Path() }
    val interactionSource = remember { MutableInteractionSource() }
    val actionDesc = stringResource(
        when (phase) {
            RecognitionPhase.IDLE -> R.string.rec_tap_listen
            RecognitionPhase.LISTENING -> R.string.rec_tap_stop
            RecognitionPhase.PROCESSING -> R.string.rec_identifying
            else -> R.string.rec_search_another
        }
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(308.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val breath = breathState.value
                val liveLevel = smoothLevelState.value
                val slowSpin = slowSpinState.value
                val activeSpin = activeSpinState.value
                val fastSpin = fastSpinState.value
                val ripplePhase = ripplePhaseState.value

                val energy = when (phase) {
                    RecognitionPhase.LISTENING -> 0.35f + liveLevel * 0.65f
                    RecognitionPhase.IDLE -> 0.2f + breath * 0.25f
                    RecognitionPhase.PROCESSING -> 0.45f
                    else -> 0f
                }
                val amp = when (phase) {
                    RecognitionPhase.IDLE -> 0.068f
                    RecognitionPhase.LISTENING -> 0.075f + liveLevel * 0.045f
                    RecognitionPhase.PROCESSING -> 0.048f
                    else -> 0.038f
                }
                val btnScale = when (phase) {
                    RecognitionPhase.LISTENING -> 1f + liveLevel * 0.07f
                    RecognitionPhase.IDLE -> 0.98f + breath * 0.03f
                    else -> 1f
                }
                val rotDeg = when (phase) {
                    RecognitionPhase.IDLE -> slowSpin
                    RecognitionPhase.LISTENING -> activeSpin
                    RecognitionPhase.PROCESSING -> fastSpin
                    else -> 0f
                }

                drawHeroGlow(energy = energy, color = primary, accent = tertiary, calm = calm)
                when (phase) {
                    RecognitionPhase.LISTENING -> drawListeningWaves(
                        ripplePhase = ripplePhase,
                        level = liveLevel,
                        color = primary,
                        accent = tertiary,
                        path = wavePath
                    )
                    RecognitionPhase.PROCESSING -> drawProcessingWaves(
                        spinDeg = fastSpin,
                        color = primary,
                        accent = tertiary,
                        path = wavePath
                    )
                    RecognitionPhase.IDLE -> drawIdleWaves(
                        breath = breath,
                        spinDeg = slowSpin,
                        color = primary,
                        accent = tertiary,
                        path = wavePath
                    )
                    else -> drawCalmWave(
                        color = onSurfaceVariant,
                        path = wavePath
                    )
                }

                val center = Offset(size.width / 2f, size.height / 2f)
                val shadowRadius = 96.dp.toPx() * btnScale
                val shadowCenter = Offset(center.x, center.y + 5.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.24f), Color.Transparent),
                        center = shadowCenter,
                        radius = shadowRadius
                    ),
                    radius = shadowRadius,
                    center = shadowCenter
                )

                val outerRadius = 88.dp.toPx() * btnScale
                buildOrganicWavePath(
                    center = center,
                    baseRadius = outerRadius / (1f + amp),
                    lobes = animatedLobesState.value,
                    amplitude = amp,
                    rotationRad = Math.toRadians(rotDeg.toDouble()).toFloat(),
                    path = buttonPath
                )
                drawPath(
                    path = buttonPath,
                    brush = Brush.linearGradient(
                        colors = listOf(btnColorStart, btnColorEnd),
                        start = Offset(center.x - outerRadius, center.y - outerRadius),
                        end = Offset(center.x + outerRadius, center.y + outerRadius)
                    )
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(176.dp)
                    .graphicsLayer {
                        val s = when (phase) {
                            RecognitionPhase.LISTENING -> 1f + smoothLevelState.value * 0.07f
                            RecognitionPhase.IDLE -> 0.98f + breathState.value * 0.03f
                            else -> 1f
                        }
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = false, radius = 96.dp),
                        onClick = onClick
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = actionDesc
                    }
            ) {
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        (fadeIn(M3MotionTokens.effectsDefault()) + scaleIn(M3MotionTokens.expressiveBouncy(), initialScale = 0.55f))
                            .togetherWith(fadeOut(M3MotionTokens.effectsFast()) + scaleOut(M3MotionTokens.effectsFast(), targetScale = 0.55f))
                    },
                    label = "heroIcon"
                ) { p ->
                    Icon(
                        imageVector = when (p) {
                            RecognitionPhase.IDLE -> Icons.Rounded.Mic
                            RecognitionPhase.LISTENING -> Icons.Rounded.Stop
                            RecognitionPhase.PROCESSING -> Icons.Rounded.GraphicEq
                            else -> Icons.Rounded.Refresh
                        },
                        contentDescription = null,
                        tint = if (calm) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        AnimatedContent(
            targetState = heroStatusRes(phase, round),
            transitionSpec = {
                (fadeIn(M3MotionTokens.effectsDefault()) + scaleIn(M3MotionTokens.expressiveDefault(), initialScale = 0.94f))
                    .togetherWith(fadeOut(M3MotionTokens.effectsFast()))
            },
            label = "heroStatus"
        ) { res ->
            if (res != null) {
                Text(
                    stringResource(res),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = phase == RecognitionPhase.LISTENING,
            enter = fadeIn(M3MotionTokens.effectsDefault()) + expandVertically(M3MotionTokens.expressiveDefault()),
            exit = fadeOut(M3MotionTokens.effectsFast()) + shrinkVertically(M3MotionTokens.effectsFast())
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AudioLevelBars(
                        levelState = smoothLevelState,
                        waveState = barWaveState,
                        band = levelBand
                    )
                    Spacer(Modifier.width(10.dp))
                    AnimatedContent(
                        targetState = levelBand,
                        transitionSpec = { fadeIn(M3MotionTokens.effectsFast()).togetherWith(fadeOut(M3MotionTokens.effectsFast())) },
                        label = "levelBand"
                    ) { band ->
                        Text(
                            stringResource(
                                when (band) {
                                    LevelBand.LOW -> R.string.rec_level_low
                                    LevelBand.OK -> R.string.rec_level_ok
                                    LevelBand.HIGH -> R.string.rec_level_high
                                }
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .width(140.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = progressState.value.coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(primary)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = stringResource(R.string.rec_tap_stop),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showLowAudio && phase == RecognitionPhase.LISTENING,
            enter = fadeIn(M3MotionTokens.effectsDefault()) + expandVertically(M3MotionTokens.expressiveDefault()),
            exit = fadeOut(M3MotionTokens.effectsFast()) + shrinkVertically(M3MotionTokens.effectsFast())
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(top = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.rec_low_audio), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        AnimatedVisibility(
            visible = phase == RecognitionPhase.IDLE,
            enter = fadeIn(M3MotionTokens.effectsDefault()),
            exit = fadeOut(M3MotionTokens.effectsFast())
        ) {
            Text(
                stringResource(R.string.rec_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, start = 40.dp, end = 40.dp)
            )
        }
    }
}

private fun heroStatusRes(phase: RecognitionPhase, round: Int): Int? = when (phase) {
    RecognitionPhase.IDLE -> R.string.rec_tap_listen
    RecognitionPhase.LISTENING -> if (round > 1) R.string.rec_still_listening else R.string.rec_listening
    RecognitionPhase.PROCESSING -> R.string.rec_identifying
    else -> null
}

@Composable
private fun AudioLevelBars(
    levelState: State<Float>,
    waveState: State<Float>,
    band: LevelBand
) {
    val barColor by animateColorAsState(
        targetValue = when (band) {
            LevelBand.LOW -> MaterialTheme.colorScheme.error
            LevelBand.OK -> MaterialTheme.colorScheme.primary
            LevelBand.HIGH -> MaterialTheme.colorScheme.tertiary
        },
        label = "audioBarColor"
    )
    Canvas(
        modifier = Modifier
            .width(30.dp)
            .height(20.dp)
    ) {
        val level = levelState.value
        val wave = waveState.value
        val factors = floatArrayOf(0.55f, 0.85f, 1f, 0.85f, 0.55f)
        val barW = 3.5.dp.toPx()
        val gap = 3.dp.toPx()
        val radius = CornerRadius(barW / 2f, barW / 2f)
        val totalW = factors.size * barW + (factors.size - 1) * gap
        var x = (size.width - totalW) / 2f
        val cy = size.height / 2f
        for (index in factors.indices) {
            val modulation = 0.6f + 0.4f * sin(wave + index * 1.15f)
            val h = (5f + (14f * level * factors[index] * modulation).coerceAtLeast(1f)).dp.toPx()
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, cy - h / 2f),
                size = Size(barW, h),
                cornerRadius = radius
            )
            x += barW + gap
        }
    }
}

private fun DrawScope.drawHeroGlow(energy: Float, color: Color, accent: Color, calm: Boolean) {
    if (calm || energy <= 0.01f) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = size.minDimension / 2f * (0.72f + energy * 0.28f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.28f * energy), accent.copy(alpha = 0.12f * energy), Color.Transparent),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

private fun DrawScope.drawIdleWaves(
    breath: Float,
    spinDeg: Float,
    color: Color,
    accent: Color,
    path: Path
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val buttonRadius = 88.dp.toPx()
    val rad1 = Math.toRadians(spinDeg.toDouble()).toFloat()
    val rad2 = Math.toRadians((-spinDeg * 0.6f).toDouble()).toFloat()

    buildOrganicWavePath(
        center = center,
        baseRadius = buttonRadius * (1.12f + breath * 0.08f),
        lobes = 9f,
        amplitude = 0.055f,
        rotationRad = rad1,
        path = path
    )
    drawPath(path, color = color.copy(alpha = 0.06f))
    drawPath(path, color = color.copy(alpha = 0.24f), style = Stroke(width = 1.5.dp.toPx()))

    buildOrganicWavePath(
        center = center,
        baseRadius = buttonRadius * (1.28f + breath * 0.12f),
        lobes = 9f,
        amplitude = 0.055f,
        rotationRad = rad2,
        path = path
    )
    drawPath(path, color = accent.copy(alpha = 0.03f))
    drawPath(path, color = accent.copy(alpha = 0.13f), style = Stroke(width = 1.2.dp.toPx()))
}

private fun DrawScope.drawListeningWaves(
    ripplePhase: Float,
    level: Float,
    color: Color,
    accent: Color,
    path: Path
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val innerRadius = 86.dp.toPx()
    val maxRadius = (size.minDimension / 2f - 8.dp.toPx()) * (0.88f + level * 0.12f)
    val offsets = floatArrayOf(0f, 0.333f, 0.666f)
    val amp = 0.045f + level * 0.035f

    offsets.forEachIndexed { idx, offset ->
        val t = (ripplePhase + offset) % 1f
        val entryFade = (t / 0.08f).coerceIn(0f, 1f)
        val fade = entryFade * (1f - t) * (1f - t)
        val radius = innerRadius + (maxRadius - innerRadius) * t
        val waveColor = if (idx % 2 == 0) color else accent
        val rotRad = Math.toRadians((t * 45f + idx * 18f).toDouble()).toFloat()

        buildOrganicWavePath(
            center = center,
            baseRadius = radius,
            lobes = 10f,
            amplitude = amp,
            rotationRad = rotRad,
            path = path
        )
        drawPath(path, color = waveColor.copy(alpha = fade * (0.14f + level * 0.12f)))
        drawPath(
            path,
            color = waveColor.copy(alpha = fade * (0.55f + level * 0.35f)),
            style = Stroke(width = (2.2f - t).coerceAtLeast(1f).dp.toPx())
        )
    }
}

private fun DrawScope.drawProcessingWaves(
    spinDeg: Float,
    color: Color,
    accent: Color,
    path: Path
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val baseRadius = 88.dp.toPx()
    val rad1 = Math.toRadians(spinDeg.toDouble()).toFloat()
    val rad2 = Math.toRadians((-spinDeg * 0.7f).toDouble()).toFloat()

    buildOrganicWavePath(
        center = center,
        baseRadius = baseRadius * 1.18f,
        lobes = 8f,
        amplitude = 0.05f,
        rotationRad = rad1,
        path = path
    )
    drawPath(path, color = color.copy(alpha = 0.08f))
    drawPath(path, color = color.copy(alpha = 0.42f), style = Stroke(width = 2.dp.toPx()))

    buildOrganicWavePath(
        center = center,
        baseRadius = baseRadius * 1.34f,
        lobes = 8f,
        amplitude = 0.05f,
        rotationRad = rad2,
        path = path
    )
    drawPath(path, color = accent.copy(alpha = 0.06f))
    drawPath(path, color = accent.copy(alpha = 0.28f), style = Stroke(width = 1.6.dp.toPx()))
}

private fun DrawScope.drawCalmWave(color: Color, path: Path) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = 88.dp.toPx() * 1.14f
    buildOrganicWavePath(
        center = center,
        baseRadius = radius,
        lobes = 6f,
        amplitude = 0.035f,
        rotationRad = 0f,
        path = path
    )
    drawPath(path, color = color.copy(alpha = 0.12f), style = Stroke(width = 1.5.dp.toPx()))
}
