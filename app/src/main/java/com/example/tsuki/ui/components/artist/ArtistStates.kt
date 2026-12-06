package com.example.tsuki.ui.components.artist

import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.ui.components.ShimmerBone

@Composable
fun ArtistLoadingSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "artist_skeleton")
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 120.dp)
    ) {
        ShimmerBone(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
            shape = RoundedCornerShape(0.dp),
            transition = transition
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
        ) {
            ShimmerBone(
                modifier = Modifier
                    .width(96.dp)
                    .height(44.dp),
                shape = CircleShape,
                delayMillis = 60,
                transition = transition
            )
            ShimmerBone(
                modifier = Modifier
                    .width(108.dp)
                    .height(44.dp),
                shape = CircleShape,
                delayMillis = 120,
                transition = transition
            )
            ShimmerBone(
                modifier = Modifier
                    .width(92.dp)
                    .height(44.dp),
                shape = CircleShape,
                delayMillis = 180,
                transition = transition
            )
        }
        Spacer(Modifier.height(24.dp))
        ShimmerBone(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .width(140.dp)
                .height(20.dp),
            delayMillis = 140,
            transition = transition
        )
        Spacer(Modifier.height(12.dp))
        repeat(5) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShimmerBone(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    delayMillis = 80 + idx * 50,
                    transition = transition
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShimmerBone(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(14.dp),
                        delayMillis = 100 + idx * 50,
                        transition = transition
                    )
                    ShimmerBone(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(11.dp),
                        delayMillis = 130 + idx * 50,
                        transition = transition
                    )
                }
            }
        }
    }
}

@Composable
fun ArtistErrorState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ArtistStateMessage(
        icon = Icons.Rounded.ErrorOutline,
        message = stringResource(R.string.artist_error),
        onRetry = onRetry,
        modifier = modifier
    )
}

@Composable
fun ArtistOfflineState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ArtistStateMessage(
        icon = Icons.Rounded.CloudOff,
        message = stringResource(R.string.artist_offline),
        onRetry = onRetry,
        modifier = modifier
    )
}

@Composable
fun ArtistEmptyState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ArtistStateMessage(
        icon = Icons.Rounded.MusicOff,
        message = stringResource(R.string.artist_empty),
        onRetry = onRetry,
        modifier = modifier
    )
}

@Composable
private fun ArtistStateMessage(
    icon: ImageVector,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            FilledTonalButton(
                onClick = onRetry,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.common_retry))
            }
        }
    }
}
