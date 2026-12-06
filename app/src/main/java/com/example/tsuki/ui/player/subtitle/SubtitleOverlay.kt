package com.example.tsuki.ui.player.subtitle

import android.graphics.Color as AndroidColor
import android.util.TypedValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.text.Cue
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import kotlin.math.roundToInt

@Composable
fun SubtitleOverlay(
    cues: List<SubtitleCue>,
    positionMs: Long,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember(context) { SubtitlePreferences(context) }
    val style by prefs.styleFlow.collectAsStateWithLifecycle(initialValue = SubtitleStyle())

    SubtitleOverlay(
        cues = cues,
        positionMs = positionMs,
        style = style,
        modifier = modifier
    )
}

@Composable
fun SubtitleOverlay(
    cues: List<SubtitleCue>,
    positionMs: Long,
    style: SubtitleStyle,
    modifier: Modifier = Modifier
) {
    if (cues.isEmpty()) return

    val activeCues = remember(cues, positionMs) {
        cues.filter { positionMs in it.startMs..it.endMs }
    }

    val media3Cues = remember(activeCues) {
        activeCues.map { cue ->
            Cue.Builder().setText(cue.text).build()
        }
    }

    val captionStyle = remember(style.backgroundAlpha) {
        val bgAlpha = (style.backgroundAlpha.coerceIn(0f, 1f) * 255f).roundToInt()
        val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
        CaptionStyleCompat(
            AndroidColor.WHITE,
            bgColor,
            AndroidColor.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            AndroidColor.BLACK,
            null
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = style.bottomPaddingDp.coerceAtLeast(0f).dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AndroidView(
            factory = { context ->
                SubtitleView(context).apply {
                    setUserDefaultStyle()
                    setUserDefaultTextSize()
                    setApplyEmbeddedStyles(false)
                    setApplyEmbeddedFontSizes(false)
                }
            },
            update = { subtitleView ->
                subtitleView.setStyle(captionStyle)
                subtitleView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp)
                subtitleView.setCues(media3Cues)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
