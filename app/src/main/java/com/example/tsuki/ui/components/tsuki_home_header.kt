package com.example.tsuki.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import kotlin.math.absoluteValue

@Composable
fun rememberTonalAvatarColorPair(name: String?): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return remember(name, scheme) {
        if (name.isNullOrBlank()) {
            scheme.primaryContainer to scheme.onPrimaryContainer
        } else {
            val palettes = listOf(
                scheme.primaryContainer to scheme.onPrimaryContainer,
                scheme.secondaryContainer to scheme.onSecondaryContainer,
                scheme.tertiaryContainer to scheme.onTertiaryContainer,
                scheme.surfaceVariant to scheme.onSurfaceVariant
            )
            val index = (name.hashCode().absoluteValue % palettes.size)
            palettes[index]
        }
    }
}

@Composable
fun HomeRadialBackdrop(modifier: Modifier = Modifier) {
    if (com.example.tsuki.ui.theme.LocalPureBlack.current) return
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .drawWithCache {
                val primaryBrush = Brush.radialGradient(
                    0f to primaryColor.copy(alpha = 0.15f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.12f, size.height * 0.15f),
                    radius = size.height * 0.85f
                )
                val tertiaryBrush = Brush.radialGradient(
                    0f to tertiaryColor.copy(alpha = 0.10f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.90f, size.height * 0.30f),
                    radius = size.height * 0.65f
                )
                onDrawBehind {
                    drawRect(primaryBrush)
                    drawRect(tertiaryBrush)
                }
            }
    )
}

@Composable
fun WrappedHeaderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showNewIndicator: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .height(40.dp)
            .m3PressBounce(targetScale = 0.94f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Leaderboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = stringResource(R.string.music_wrapped_badge),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            if (showNewIndicator) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                )
            }
        }
    }
}
