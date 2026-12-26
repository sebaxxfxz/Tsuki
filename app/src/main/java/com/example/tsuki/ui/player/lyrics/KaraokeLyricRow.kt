package com.example.tsuki.ui.player.lyrics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.tsuki.R
import com.example.tsuki.domain.model.LyricsEntry

@Composable
fun KaraokeLyricRow(
    entry: LyricsEntry,
    isActive: Boolean,
    distance: Int,
    isManualScrolling: Boolean,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    textSizeSp: Int = 30,
    isPast: Boolean = false,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    onToggleSelect: (() -> Unit)? = null,
    enableBlur: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    val horizontalAlignment = agentAlignment(entry.agent)
    val (textAlign, contentAlignment) = when (horizontalAlignment) {
        Alignment.End -> TextAlign.End to Alignment.CenterEnd
        Alignment.CenterHorizontally -> TextAlign.Center to Alignment.Center
        else -> TextAlign.Start to Alignment.CenterStart
    }

    val effectiveDistance = if (isPast) distance + 1 else distance
    val isBrowsing = isManualScrolling || selectionMode
    val targetBlur = if (!enableBlur || isBrowsing) 0f else when (effectiveDistance) {
        0 -> 0f
        1 -> 1.5f
        2 -> 3f
        3 -> 4.5f
        else -> 6f
    }
    
    val targetVisibility = when {
        distance == 0 || isSelected -> 1f
        isBrowsing -> 0.85f
        distance == 1 -> 0.50f
        distance == 2 -> 0.28f
        else -> 0.18f
    }

    val targetScale = if (isActive) 1.0f else 0.86f
    val pivotX = when (horizontalAlignment) {
        Alignment.End -> 1f
        Alignment.CenterHorizontally -> 0.5f
        else -> 0f
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "press_scale"
    )
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        distance == 0 -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = textSizeSp.sp,
        letterSpacing = (-0.02).em,
        lineHeight = (textSizeSp * 1.22f).sp
    )

    val blur by animateFloatAsState(
        targetValue = targetBlur,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.LyricsGlowSpring,
        label = "blur"
    )
    val rowVisibility by animateFloatAsState(
        targetValue = targetVisibility,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsDefault(),
        label = "row_visibility"
    )
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = com.example.tsuki.ui.components.M3MotionTokens.LyricsActiveScaleSpring,
        label = "scale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = rowVisibility
                scaleX = scale * pressScale
                scaleY = scale * pressScale
                transformOrigin = TransformOrigin(pivotX, 0.5f)
            }
            .then(
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && enableBlur && !isBrowsing && blur > 0.15f) {
                    Modifier.blur(blur.dp)
                } else Modifier
            )
            .then(
                if (isSelected) {
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium)
                } else Modifier
            )
            .then(if (selectionMode) Modifier.semantics { selected = isSelected } else Modifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button,
                hapticFeedbackEnabled = false,
                onLongClickLabel = stringResource(R.string.lyrics_select_verse),
                onLongClick = onLongPress?.let { action ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    if (selectionMode) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSelect?.invoke()
                    } else if (entry.time >= 0L) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeekTo(entry.time)
                    }
                }
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = horizontalAlignment
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = contentAlignment
        ) {
            if (isActive && !isSelected) {
                Text(
                    text = entry.text,
                    textAlign = textAlign,
                    color = Color.Transparent,
                    style = textStyle.copy(
                        shadow = Shadow(
                            color = accentColor.copy(alpha = 0.65f),
                            blurRadius = (textSizeSp * 0.75f),
                            offset = Offset.Zero
                        )
                    )
                )
            }
            Text(
                text = entry.text,
                textAlign = textAlign,
                color = textColor,
                style = textStyle
            )
        }
        LyricSubLines(
            romanized = entry.romanizedText,
            translated = entry.translatedText,
            textSizeSp = textSizeSp,
            textAlign = textAlign,
            color = if (isSelected) textColor else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val SUB_LINE_SCALE = 0.65f

@Composable
internal fun LyricSubLines(
    romanized: String?,
    translated: String?,
    textSizeSp: Int,
    textAlign: TextAlign,
    color: Color
) {
    val size = textSizeSp * SUB_LINE_SCALE
    listOf(
        romanized to MaterialTheme.typography.bodyLarge,
        translated to MaterialTheme.typography.titleMedium
    ).forEach { (line, style) ->
        if (!line.isNullOrBlank()) {
            Text(
                text = line,
                textAlign = textAlign,
                color = color,
                style = style.copy(fontSize = size.sp, lineHeight = (size * 1.3f).sp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
}
