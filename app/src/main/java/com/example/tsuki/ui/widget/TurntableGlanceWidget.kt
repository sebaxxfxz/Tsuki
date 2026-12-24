package com.example.tsuki.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.tsuki.MainActivity
import com.example.tsuki.R

class TurntableGlanceWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        TSukiWidgetManager.ensureGlanceSnapshot(context)
        provideContent {
            val snapshot by TSukiWidgetManager.glanceSnapshot.collectAsState()
            snapshot?.let { Content(context, it) }
        }
    }

    @Composable
    private fun Content(context: Context, snapshot: GlanceSnapshot) {
        val state = snapshot.state
        val openPlayer = Intent(context, MainActivity::class.java)
            .setAction("com.example.tsuki.action.OPEN_PLAYER")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(snapshot.palette.baseDark))
                .cornerRadius(24.dp)
                .padding(8.dp)
                .clickable(actionStartActivity(openPlayer)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                provider = ImageProvider(snapshot.disc),
                contentDescription = state.title,
                modifier = GlanceModifier.defaultWeight().fillMaxWidth()
            )
            val title = state.title.ifBlank { context.getString(R.string.widget_idle_title) }
            Text(
                text = if (state.artist.isBlank()) title else "$title · ${state.artist}",
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            )
            Row(modifier = GlanceModifier.padding(top = 4.dp)) {
                Control(
                    context,
                    if (state.isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
                    TSukiWidgetActionReceiver.ACTION_PLAY_PAUSE,
                    context.getString(R.string.common_play)
                )
                Spacer(GlanceModifier.width(16.dp))
                Control(
                    context,
                    R.drawable.widget_ic_next,
                    TSukiWidgetActionReceiver.ACTION_NEXT,
                    context.getString(R.string.widget_next)
                )
            }
        }
    }

    @Composable
    private fun Control(context: Context, icon: Int, action: String, description: String) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier
                .size(32.dp)
                .padding(4.dp)
                .clickable(
                    actionSendBroadcast(Intent(context, TSukiWidgetActionReceiver::class.java).setAction(action))
                )
        )
    }
}

class TurntableGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TurntableGlanceWidget()
}
