package com.example.tsuki.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import androidx.media3.common.Player
import com.example.tsuki.R

class CapsuleGlanceWidget : PlayerGlanceWidget() {

    @Composable
    override fun Content(context: Context, snapshot: GlanceSnapshot) {
        val size = LocalSize.current
        val state = snapshot.state
        val inner = size.height - 16.dp
        val controlHeight = inner.coerceIn(40.dp, 56.dp)
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .widgetContainer(GlanceTheme.colors.primaryContainer, 28.dp)
                .padding(8.dp)
                .clickable(actionStartActivity(openPlayerIntent(context))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WidgetArtwork(snapshot, GlanceModifier.size(inner.coerceIn(40.dp, 88.dp)))
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                WidgetTitle(context, state, GlanceTheme.colors.onPrimaryContainer, 14.sp)
                WidgetArtist(context, state, GlanceTheme.colors.onPrimaryContainer)
            }
            Spacer(GlanceModifier.width(8.dp))
            if (size.width >= 380.dp) {
                WidgetFavorite(context, state.isFavorite, GlanceModifier.width(48.dp), controlHeight)
                Spacer(GlanceModifier.width(4.dp))
            }
            if (size.width >= 310.dp) {
                WidgetPrevious(
                    context,
                    GlanceModifier.width(48.dp),
                    controlHeight,
                    GlanceTheme.colors.surface,
                    GlanceTheme.colors.onSurface
                )
                Spacer(GlanceModifier.width(4.dp))
            }
            WidgetPlayPause(context, state.isPlaying, GlanceModifier.width(56.dp), controlHeight)
            Spacer(GlanceModifier.width(4.dp))
            WidgetNext(
                context,
                GlanceModifier.width(48.dp),
                controlHeight,
                GlanceTheme.colors.surface,
                GlanceTheme.colors.onSurface
            )
        }
    }
}

class SpotlightGlanceWidget : PlayerGlanceWidget() {

    @Composable
    override fun Content(context: Context, snapshot: GlanceSnapshot) {
        val state = snapshot.state
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .widgetContainer(GlanceTheme.colors.primaryContainer, 28.dp)
                .clickable(actionStartActivity(openPlayerIntent(context)))
        ) {
            Image(
                provider = ImageProvider(snapshot.cover ?: snapshot.expressiveArt),
                contentDescription = null,
                contentScale = if (snapshot.cover != null) ContentScale.Crop else ContentScale.Fit,
                modifier = GlanceModifier.fillMaxSize().padding(if (snapshot.cover != null) 0.dp else 24.dp)
            )
            Column(modifier = GlanceModifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.End) {
                WidgetFavorite(context, state.isFavorite, GlanceModifier.width(48.dp), 48.dp)
                Spacer(GlanceModifier.defaultWeight())
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .height(52.dp)
                            .widgetContainer(GlanceTheme.colors.surface, 20.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetTitle(context, state, GlanceTheme.colors.onSurface, 13.sp)
                        WidgetArtist(context, state, GlanceTheme.colors.onSurfaceVariant)
                    }
                    Spacer(GlanceModifier.width(6.dp))
                    WidgetPlayPause(context, state.isPlaying, GlanceModifier.width(52.dp), 52.dp)
                }
            }
        }
    }
}

class NowPlayingGlanceWidget : PlayerGlanceWidget() {

    @Composable
    override fun Content(context: Context, snapshot: GlanceSnapshot) {
        val size = LocalSize.current
        val state = snapshot.state
        val controlHeight = if (size.height >= 160.dp) 56.dp else 48.dp
        val cardHeight = size.height - 22.dp - controlHeight
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .widgetContainer(GlanceTheme.colors.surface, 28.dp)
                .padding(8.dp)
                .clickable(actionStartActivity(openPlayerIntent(context)))
        ) {
            Row(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                Row(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight()
                        .widgetContainer(GlanceTheme.colors.primaryContainer, 20.dp)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetArtwork(snapshot, GlanceModifier.size((cardHeight - 12.dp).coerceIn(32.dp, 112.dp)))
                    Spacer(GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        WidgetTitle(
                            context,
                            state,
                            GlanceTheme.colors.onPrimaryContainer,
                            if (cardHeight >= 80.dp) 17.sp else 14.sp
                        )
                        WidgetArtist(context, state, GlanceTheme.colors.onPrimaryContainer)
                    }
                }
                Spacer(GlanceModifier.width(6.dp))
                WidgetFavorite(context, state.isFavorite, GlanceModifier.width(56.dp), null)
            }
            Spacer(GlanceModifier.height(6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                val button = GlanceModifier.defaultWeight()
                val modes = size.width >= 270.dp
                if (modes) {
                    Mode(
                        R.drawable.widget_ic_shuffle,
                        context.getString(R.string.common_shuffle),
                        widgetAction(context, TSukiWidgetActionReceiver.ACTION_TOGGLE_SHUFFLE),
                        state.shuffle,
                        button,
                        controlHeight
                    )
                    Spacer(GlanceModifier.width(4.dp))
                }
                WidgetPrevious(context, button, controlHeight)
                Spacer(GlanceModifier.width(4.dp))
                WidgetPlayPause(context, state.isPlaying, button, controlHeight)
                Spacer(GlanceModifier.width(4.dp))
                WidgetNext(context, button, controlHeight)
                if (modes) {
                    val repeatOne = state.repeatMode == Player.REPEAT_MODE_ONE
                    Spacer(GlanceModifier.width(4.dp))
                    Mode(
                        if (repeatOne) androidx.media3.session.R.drawable.media3_icon_repeat_one else R.drawable.widget_ic_repeat,
                        context.getString(if (repeatOne) R.string.player_repeat_one else R.string.player_repeat),
                        widgetAction(context, TSukiWidgetActionReceiver.ACTION_TOGGLE_REPEAT),
                        state.repeatMode != Player.REPEAT_MODE_OFF,
                        button,
                        controlHeight
                    )
                }
            }
        }
    }

    @Composable
    private fun Mode(
        icon: Int,
        description: String,
        action: Action,
        active: Boolean,
        modifier: GlanceModifier,
        height: Dp
    ) {
        WidgetControl(
            icon = icon,
            description = description,
            action = action,
            container = if (active) GlanceTheme.colors.tertiaryContainer else GlanceTheme.colors.surfaceVariant,
            content = if (active) GlanceTheme.colors.onTertiaryContainer else GlanceTheme.colors.onSurfaceVariant,
            height = height,
            modifier = modifier,
            radius = if (active) 14.dp else 28.dp
        )
    }
}

class VinylGlanceWidget : PlayerGlanceWidget() {

    @Composable
    override fun Content(context: Context, snapshot: GlanceSnapshot) {
        RecordContent(context, snapshot, GlanceTheme.colors.secondaryContainer, GlanceTheme.colors.onSecondaryContainer)
    }
}

class TurntableGlanceWidget : PlayerGlanceWidget() {

    @Composable
    override fun Content(context: Context, snapshot: GlanceSnapshot) {
        RecordContent(context, snapshot, GlanceTheme.colors.tertiaryContainer, GlanceTheme.colors.onTertiaryContainer)
    }
}

@Composable
private fun RecordContent(
    context: Context,
    snapshot: GlanceSnapshot,
    container: ColorProvider,
    content: ColorProvider
) {
    val size = LocalSize.current
    val state = snapshot.state
    val roomy = size.height >= 180.dp
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .widgetContainer(container, 28.dp)
            .padding(8.dp)
            .clickable(actionStartActivity(openPlayerIntent(context))),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = GlanceModifier.defaultWeight().fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
            Image(
                provider = ImageProvider(snapshot.disc),
                contentDescription = null,
                modifier = GlanceModifier.fillMaxSize()
            )
            if (roomy) {
                WidgetFavorite(context, state.isFavorite, GlanceModifier.width(48.dp), 48.dp)
            }
        }
        WidgetTitle(context, state, content, if (roomy) 15.sp else 12.sp, TextAlign.Center)
        if (roomy) WidgetArtist(context, state, content, TextAlign.Center)
        Spacer(GlanceModifier.height(if (roomy) 8.dp else 4.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            val button = GlanceModifier.defaultWeight()
            val height = if (roomy) 52.dp else 44.dp
            WidgetPrevious(context, button, height, GlanceTheme.colors.surface, GlanceTheme.colors.onSurface)
            Spacer(GlanceModifier.width(4.dp))
            WidgetPlayPause(context, state.isPlaying, button, height)
            Spacer(GlanceModifier.width(4.dp))
            WidgetNext(context, button, height, GlanceTheme.colors.surface, GlanceTheme.colors.onSurface)
        }
    }
}
