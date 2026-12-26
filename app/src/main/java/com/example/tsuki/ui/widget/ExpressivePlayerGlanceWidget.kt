package com.example.tsuki.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.example.tsuki.R
import com.example.tsuki.recognition.TsukiRecognitionDialogActivity

class ExpressivePlayerGlanceWidget : PlayerGlanceWidget() {

    @Composable
    override fun Content(context: Context, snapshot: GlanceSnapshot) {
        val size = LocalSize.current
        val state = snapshot.state
        val compact = size.width < 250.dp
        val expanded = !compact && size.height >= 170.dp
        val controlHeight = if (expanded) 56.dp else 48.dp
        val heroHeight = size.height - 22.dp - controlHeight
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .widgetContainer(GlanceTheme.colors.surface, 28.dp)
                .padding(8.dp)
                .clickable(actionStartActivity(openPlayerIntent(context)))
        ) {
            if (compact) {
                WidgetArtwork(snapshot, GlanceModifier.defaultWeight().fillMaxWidth())
                WidgetTitle(context, state, GlanceTheme.colors.onSurface, 13.sp)
            } else {
                Row(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                    Box(
                        modifier = GlanceModifier
                            .width(heroHeight.coerceIn(48.dp, size.width * 0.45f))
                            .fillMaxHeight()
                            .widgetContainer(GlanceTheme.colors.tertiaryContainer, 20.dp)
                            .padding(if (expanded) 8.dp else 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        WidgetArtwork(snapshot, GlanceModifier.fillMaxSize())
                    }
                    Spacer(GlanceModifier.width(6.dp))
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .widgetContainer(GlanceTheme.colors.primaryContainer, 20.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetTitle(context, state, GlanceTheme.colors.onPrimaryContainer, if (expanded) 20.sp else 15.sp)
                        WidgetArtist(context, state, GlanceTheme.colors.onPrimaryContainer)
                        if (heroHeight >= 90.dp) {
                            Spacer(GlanceModifier.height(8.dp))
                            WidgetStatusPill(context, state.isPlaying)
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val button = GlanceModifier.defaultWeight()
                if (expanded) {
                    WidgetFavorite(context, state.isFavorite, button, controlHeight)
                    Spacer(GlanceModifier.width(4.dp))
                }
                if (!compact) {
                    WidgetPrevious(context, button, controlHeight)
                    Spacer(GlanceModifier.width(4.dp))
                }
                WidgetPlayPause(context, state.isPlaying, button, controlHeight)
                Spacer(GlanceModifier.width(4.dp))
                WidgetNext(context, button, controlHeight)
                if (!compact) {
                    if (!expanded) {
                        Spacer(GlanceModifier.width(4.dp))
                        WidgetFavorite(context, state.isFavorite, button, controlHeight)
                    }
                    Spacer(GlanceModifier.width(4.dp))
                    WidgetControl(
                        icon = R.drawable.tsuki_ic_qs_recognize,
                        description = context.getString(R.string.widget_recognize),
                        action = actionStartActivity(
                            Intent(context, TsukiRecognitionDialogActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        ),
                        container = GlanceTheme.colors.secondaryContainer,
                        content = GlanceTheme.colors.onSecondaryContainer,
                        height = controlHeight,
                        modifier = button
                    )
                }
            }
        }
    }
}
