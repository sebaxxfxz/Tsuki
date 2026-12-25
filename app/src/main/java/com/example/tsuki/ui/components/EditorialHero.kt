package com.example.tsuki.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.ui.player.rememberReducedMotion
import com.example.tsuki.ui.theme.PlayerColorManager
import com.example.tsuki.ui.theme.adjustColorForTheme
import com.example.tsuki.ui.theme.contrastRatio
import com.example.tsuki.ui.theme.ensureContrastAgainst
import com.example.tsuki.ui.theme.tabularNums

private const val HERO_TINT = 0.28f
private const val HERO_TEXT_SCRIM = 0.9f

private val accentHexRegex = Regex("[0-9a-fA-F]{6}")

class HeroPalette(
    val dominant: State<Color>,
    val eyebrow: Color,
    val meta: Color,
    val accent: Color,
    val onAccent: Color
)

@Composable
fun rememberHeroPalette(colorSource: String?, version: Long = 0L, accentHex: String? = null): HeroPalette {
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.background
    val isDark = background.luminance() < 0.5f
    val neutral = MaterialTheme.colorScheme.surfaceContainerHigh
    var extracted by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(colorSource, version, isDark) {
        extracted = colorSource?.let {
            adjustColorForTheme(PlayerColorManager.getOrExtract(context, it, defaultDominant = neutral, publish = false).dominant, isDark)
        }
    }
    val reducedMotion = rememberReducedMotion()
    val dominant = animateColorAsState(
        targetValue = extracted ?: neutral,
        animationSpec = if (reducedMotion) snap() else tween(260),
        label = "heroDominant"
    )
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val worst = lerp(if (isDark) Color.White else Color.Black, lerp(background, extracted ?: neutral, HERO_TINT), HERO_TEXT_SCRIM)
    val eyebrow = remember(primary, worst) { ensureContrastAgainst(primary, worst, 4.5f) }
    val meta = remember(secondary, worst) { ensureContrastAgainst(secondary, worst, 4.5f, saturationFloor = 0f) }
    val seed = accentHex?.takeIf { accentHexRegex.matches(it) }?.let { Color(0xFF000000L or it.toLong(16)) }
        ?: extracted
        ?: primary
    val accent = remember(seed, background) { ensureContrastAgainst(seed, background, 4.5f) }
    val onAccent = if (contrastRatio(Color.White, accent) >= contrastRatio(Color.Black, accent)) Color.White else Color.Black
    return HeroPalette(dominant, eyebrow, meta, accent, onAccent)
}

@Composable
fun HeroTopScrim() {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f),
                    0.3f to Color.Transparent
                )
            )
        )
    )
}

@Composable
fun BoxScope.EditorialHeroFooter(
    eyebrow: String,
    title: String,
    meta: String,
    palette: HeroPalette,
    playEnabled: Boolean,
    onPlay: () -> Unit,
    logoUrl: String? = null,
    playColor: Color = MaterialTheme.colorScheme.primary,
    playContentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    val background = MaterialTheme.colorScheme.background
    Row(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .drawWithCache {
                val fade = 72.dp.toPx()
                val total = size.height + fade
                val tint = lerp(background, palette.dominant.value, HERO_TINT)
                val brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    fade * 0.5f / total to tint.copy(alpha = 0.42f),
                    fade / total to tint.copy(alpha = HERO_TEXT_SCRIM),
                    1f to background,
                    startY = -fade,
                    endY = size.height
                )
                onDrawBehind {
                    drawRect(
                        brush = brush,
                        topLeft = Offset(0f, -fade),
                        size = Size(size.width, total)
                    )
                }
            }
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.2.sp,
                color = palette.eyebrow,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            if (logoUrl != null && !logoFailed) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    onError = { logoFailed = true },
                    modifier = Modifier.fillMaxWidth().heightIn(max = 72.dp)
                )
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    meta,
                    style = MaterialTheme.typography.bodyMedium.tabularNums(),
                    color = palette.meta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        SquirclePlayButton(size = 56.dp, corner = 18.dp, iconSize = 28.dp, enabled = playEnabled, onClick = onPlay, color = playColor, contentColor = playContentColor)
    }
}

@Composable
fun SquirclePlayButton(
    size: Dp,
    corner: Dp,
    iconSize: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(corner),
        color = color,
        contentColor = contentColor,
        shadowElevation = 6.dp,
        modifier = Modifier.size(size).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.common_play), modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
fun Modifier.heroTopBarScrim(listState: LazyListState, headerHeight: Dp, palette: HeroPalette): Modifier {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    return drawBehind {
        val height = headerHeight.toPx()
        val scrim = computeParallaxHeaderSpec(listState.parallaxProgress(height), height).topBarScrimAlpha
        drawRect(lerp(base, palette.dominant.value, 0.14f).copy(alpha = 0.94f), alpha = scrim)
    }
}
