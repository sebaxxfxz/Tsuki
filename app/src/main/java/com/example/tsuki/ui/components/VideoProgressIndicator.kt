package com.example.tsuki.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tsuki.data.local.VideoWatchProgress
import com.example.tsuki.data.local.VideoWatchProgressStore

@Composable
fun rememberWatchProgress(videoId: String, fallbackId: String? = null): VideoWatchProgress? {
    val targetId = videoId.ifBlank { fallbackId ?: "" }
    if (targetId.isBlank()) return null
    val context = LocalContext.current
    val store = remember(context) { com.example.tsuki.di.koinGet<VideoWatchProgressStore>() }
    val progressFlow = remember(store, targetId) {
        store.observeProgress(targetId)
    }
    val entry by progressFlow.collectAsStateWithLifecycle(initialValue = store.allProgress.value[targetId])
    return entry
}

@Composable
fun rememberWatchProgressFraction(videoId: String, fallbackId: String? = null): Float? {
    val targetId = videoId.ifBlank { fallbackId ?: "" }
    if (targetId.isBlank()) return null
    val context = LocalContext.current
    val store = remember(context) { com.example.tsuki.di.koinGet<VideoWatchProgressStore>() }
    val progressFlow = remember(store, targetId) {
        store.observeProgressFraction(targetId)
    }
    val progress by progressFlow.collectAsStateWithLifecycle(initialValue = store.getProgressFraction(targetId))
    return progress
}

@Composable
fun rememberIsWatched(videoId: String, fallbackId: String? = null): Boolean {
    val targetId = videoId.ifBlank { fallbackId ?: "" }
    if (targetId.isBlank()) return false
    val context = LocalContext.current
    val store = remember(context) { com.example.tsuki.di.koinGet<VideoWatchProgressStore>() }
    val isWatchedFlow = remember(store, targetId) {
        store.observeIsWatched(targetId)
    }
    val isWatched by isWatchedFlow.collectAsStateWithLifecycle(initialValue = store.isWatched(targetId))
    return isWatched
}

@Composable
fun rememberShouldResume(videoId: String, durationMs: Long = 0L, fallbackId: String? = null): Boolean {
    val progress = rememberWatchProgress(videoId, fallbackId) ?: return false
    val effectiveDuration = if (durationMs > 0L) durationMs else progress.durationMs
    return VideoWatchProgressStore.shouldResume(progress.positionMs, effectiveDuration)
}

@Composable
fun rememberResumePositionMs(videoId: String, durationMs: Long, fallbackId: String? = null): Long {
    val progress = rememberWatchProgress(videoId, fallbackId) ?: return 0L
    return VideoWatchProgressStore.resolveStartPosition(progress.positionMs, durationMs)
}

@Composable
fun VideoProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = Color.Black.copy(alpha = 0.45f)
) {
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        color = color,
        trackColor = trackColor
    )
}

@Composable
fun WatchedBadge(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isEs = remember(context) {
        context.resources.configuration.locales.get(0).language.startsWith("es")
    }
    Surface(
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.82f),
        shape = RoundedCornerShape(4.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = if (isEs) "VISTO" else "WATCHED",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun BoxScope.VideoProgressOverlay(
    videoId: String,
    fallbackId: String? = null,
    badgeAlignment: Alignment = Alignment.TopStart,
    progressAlignment: Alignment = Alignment.BottomCenter,
    badgePadding: Dp = 8.dp
) {
    val targetId = videoId.ifBlank { fallbackId ?: "" }
    val progress = rememberWatchProgressFraction(targetId)
    val isWatched = rememberIsWatched(targetId)

    if (isWatched) {
        WatchedBadge(
            modifier = Modifier
                .align(badgeAlignment)
                .padding(badgePadding)
        )
    }

    if (progress != null) {
        VideoProgressBar(
            progress = progress,
            modifier = Modifier.align(progressAlignment)
        )
    }
}
