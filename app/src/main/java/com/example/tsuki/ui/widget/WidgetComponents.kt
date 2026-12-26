package com.example.tsuki.ui.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.tsuki.MainActivity
import com.example.tsuki.R

internal fun openPlayerIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
    .setAction("com.example.tsuki.action.OPEN_PLAYER")
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

internal fun widgetAction(context: Context, action: String): Action =
    actionSendBroadcast(Intent(context, TSukiWidgetActionReceiver::class.java).setAction(action))

@Composable
internal fun WidgetTheme(palette: WidgetPalette, content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceTheme(content = content)
    } else {
        GlanceTheme(colors = tonalColors(palette), content = content)
    }
}

private fun tonalColors(palette: WidgetPalette) = ColorProviders(
    darkColorScheme(
        primary = Color(palette.accentButton),
        onPrimary = Color(palette.onAccentButton),
        primaryContainer = Color(ColorUtils.blendARGB(palette.baseDark, palette.accentButton, 0.36f)),
        onPrimaryContainer = Color.White,
        secondaryContainer = Color(ColorUtils.blendARGB(palette.baseDark, palette.accentButton, 0.24f)),
        onSecondaryContainer = Color.White,
        tertiaryContainer = Color(palette.accentText),
        onTertiaryContainer = Color(TSukiWidgetArtRenderer.pickReadableOnAccent(palette.accentText)),
        surface = Color(palette.baseDark),
        onSurface = Color.White,
        surfaceVariant = Color(ColorUtils.blendARGB(palette.baseDark, palette.accentButton, 0.12f)),
        onSurfaceVariant = Color(0xCCFFFFFF)
    )
)

@Composable
internal fun WidgetPlayPause(context: Context, isPlaying: Boolean, modifier: GlanceModifier, height: Dp) {
    WidgetControl(
        icon = if (isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
        description = context.getString(if (isPlaying) R.string.common_pause else R.string.common_play),
        action = widgetAction(context, TSukiWidgetActionReceiver.ACTION_PLAY_PAUSE),
        container = GlanceTheme.colors.primary,
        content = GlanceTheme.colors.onPrimary,
        height = height,
        modifier = modifier,
        radius = if (isPlaying) 14.dp else 28.dp,
        iconSize = 28.dp
    )
}

@Composable
internal fun WidgetPrevious(
    context: Context,
    modifier: GlanceModifier,
    height: Dp,
    container: ColorProvider = GlanceTheme.colors.secondaryContainer,
    content: ColorProvider = GlanceTheme.colors.onSecondaryContainer
) {
    WidgetControl(
        icon = R.drawable.widget_ic_prev,
        description = context.getString(R.string.common_previous),
        action = widgetAction(context, TSukiWidgetActionReceiver.ACTION_PREV),
        container = container,
        content = content,
        height = height,
        modifier = modifier
    )
}

@Composable
internal fun WidgetNext(
    context: Context,
    modifier: GlanceModifier,
    height: Dp,
    container: ColorProvider = GlanceTheme.colors.secondaryContainer,
    content: ColorProvider = GlanceTheme.colors.onSecondaryContainer
) {
    WidgetControl(
        icon = R.drawable.widget_ic_next,
        description = context.getString(R.string.widget_next),
        action = widgetAction(context, TSukiWidgetActionReceiver.ACTION_NEXT),
        container = container,
        content = content,
        height = height,
        modifier = modifier
    )
}

@Composable
internal fun WidgetFavorite(context: Context, isFavorite: Boolean, modifier: GlanceModifier, height: Dp?) {
    WidgetControl(
        icon = if (isFavorite) R.drawable.widget_ic_favorite else R.drawable.widget_ic_favorite_border,
        description = context.getString(R.string.common_favorite),
        action = widgetAction(context, TSukiWidgetActionReceiver.ACTION_TOGGLE_FAVORITE),
        container = if (isFavorite) GlanceTheme.colors.tertiaryContainer else GlanceTheme.colors.surfaceVariant,
        content = if (isFavorite) GlanceTheme.colors.onTertiaryContainer else GlanceTheme.colors.onSurfaceVariant,
        height = height,
        modifier = modifier
    )
}

@Composable
internal fun WidgetControl(
    icon: Int,
    description: String,
    action: Action,
    container: ColorProvider,
    content: ColorProvider,
    height: Dp?,
    modifier: GlanceModifier,
    radius: Dp = 20.dp,
    iconSize: Dp = 22.dp
) {
    Box(
        modifier = (if (height != null) modifier.height(height) else modifier.fillMaxHeight())
            .widgetContainer(container, radius)
            .clickable(action),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            colorFilter = ColorFilter.tint(content),
            modifier = GlanceModifier.size(iconSize)
        )
    }
}

internal fun GlanceModifier.widgetContainer(color: ColorProvider, radius: Dp): GlanceModifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(color).cornerRadius(radius)
    } else {
        background(
            ImageProvider(if (radius < 20.dp) R.drawable.widget_shape_small else R.drawable.widget_shape_large),
            colorFilter = ColorFilter.tint(color)
        )
    }

@Composable
internal fun WidgetArtwork(snapshot: GlanceSnapshot, modifier: GlanceModifier) {
    Image(provider = ImageProvider(snapshot.expressiveArt), contentDescription = null, modifier = modifier)
}

@Composable
internal fun WidgetTitle(
    context: Context,
    state: TSukiWidgetState,
    color: ColorProvider,
    fontSize: TextUnit,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = state.title.ifBlank { context.getString(R.string.widget_idle_title) },
        maxLines = 1,
        style = TextStyle(color = color, fontSize = fontSize, fontWeight = FontWeight.Bold, textAlign = align)
    )
}

@Composable
internal fun WidgetArtist(
    context: Context,
    state: TSukiWidgetState,
    color: ColorProvider,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = state.artist.ifBlank {
            context.getString(if (state.hasTrack) R.string.wd_tap_open else R.string.widget_idle_subtitle)
        },
        maxLines = 1,
        style = TextStyle(color = color, fontSize = 12.sp, textAlign = align)
    )
}

@Composable
internal fun WidgetStatusPill(context: Context, isPlaying: Boolean) {
    Text(
        text = context.getString(if (isPlaying) R.string.wd_playing else R.string.wd_paused),
        maxLines = 1,
        style = TextStyle(
            color = GlanceTheme.colors.onTertiaryContainer,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        ),
        modifier = GlanceModifier
            .widgetContainer(GlanceTheme.colors.tertiaryContainer, 20.dp)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

abstract class PlayerGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        TSukiWidgetManager.ensureGlanceSnapshot(context)
        provideContent {
            val snapshot by TSukiWidgetManager.glanceSnapshot.collectAsState()
            snapshot?.let { WidgetTheme(it.palette) { Content(context, it) } }
        }
    }

    @Composable
    protected abstract fun Content(context: Context, snapshot: GlanceSnapshot)
}
