package com.example.tsuki

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.widget.TSukiWidgetActionReceiver

@RequiresApi(Build.VERSION_CODES.O)
internal fun buildPipParams(
    context: Context,
    playerController: PlayerController,
    autoEnter: Boolean = false,
    sourceRect: Rect? = null
): PictureInPictureParams {
    val state = playerController.uiState.value
    val builder = PictureInPictureParams.Builder()
    val videoSize = playerController.mediaController?.videoSize
    val rational = if (videoSize != null && videoSize.width > 0 && videoSize.height > 0) {
        val ratio = (videoSize.width.toFloat() / videoSize.height.toFloat()).coerceIn(1f / 2.39f, 2.39f)
        Rational((ratio * 10000).toInt(), 10000)
    } else {
        Rational(16, 9)
    }
    builder.setAspectRatio(rational)

    fun action(iconRes: Int, label: String, requestCode: Int, intentAction: String): RemoteAction {
        val intent = Intent(context, TSukiWidgetActionReceiver::class.java).apply { action = intentAction }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(Icon.createWithResource(context, iconRes), label, label, pending)
    }

    val actions = mutableListOf(
        action(
            if (state.isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
            if (state.isPlaying) "Pausar" else "Reproducir",
            101,
            TSukiWidgetActionReceiver.ACTION_PLAY_PAUSE
        )
    )
    if (state.queue.isNotEmpty() && state.queueIndex < state.queue.size - 1) {
        actions.add(action(R.drawable.widget_ic_next, "Siguiente", 102, TSukiWidgetActionReceiver.ACTION_NEXT))
    }
    builder.setActions(actions)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
        if (sourceRect != null) builder.setSourceRectHint(sourceRect)
    }
    return builder.build()
}
