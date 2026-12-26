package com.example.tsuki.ui.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.example.tsuki.MainActivity
import com.example.tsuki.R
import com.example.tsuki.data.local.StatsPeriod
import com.example.tsuki.data.local.WatchHistoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TOP_COUNT = 5
private const val THUMBNAIL_PX = 256

private data class InsightRow(val name: String, val minutes: Long, val plays: Int, val thumbnail: Bitmap?)

class ListeningInsightsGlanceWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        TSukiWidgetManager.ensureGlanceSnapshot(context)
        provideContent {
            val snapshot by TSukiWidgetManager.glanceSnapshot.collectAsState()
            var rows by remember { mutableStateOf<List<InsightRow>?>(null) }
            LaunchedEffect(snapshot?.state?.mediaId) {
                rows = withContext(Dispatchers.IO) { loadRows(context) }
            }
            snapshot?.let { WidgetTheme(it.palette) { Content(context, rows) } }
        }
    }

    private suspend fun loadRows(context: Context): List<InsightRow> = runCatching {
        com.example.tsuki.di.koinGet<WatchHistoryManager>()
            .getStatsSnapshot(StatsPeriod.DAYS_30)
            .topArtists
            .take(TOP_COUNT)
            .mapIndexed { index, it ->
                InsightRow(it.title, it.timeListenedMs / 60_000L, it.plays, loadThumbnail(context, it.artworkUrl, index == 0))
            }
    }.getOrDefault(emptyList())

    private suspend fun loadThumbnail(context: Context, url: String?, hero: Boolean): Bitmap? {
        if (url.isNullOrBlank()) return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(THUMBNAIL_PX, THUMBNAIL_PX)
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        val bitmap = when (val image = result.image) {
            is coil3.BitmapImage -> image.bitmap
            is coil3.DrawableImage -> runCatching { image.drawable.toBitmap() }.getOrNull()
            else -> null
        } ?: return null
        return if (hero) {
            TSukiWidgetArtRenderer.renderExpressiveArtwork(bitmap, THUMBNAIL_PX, true)
        } else {
            TSukiWidgetArtRenderer.renderCircle(bitmap, THUMBNAIL_PX / 2)
        }
    }

    @Composable
    private fun Content(context: Context, rows: List<InsightRow>?) {
        val size = LocalSize.current
        val openStats = Intent(context, MainActivity::class.java)
            .setAction("com.example.tsuki.action.OPEN_STATS")
            .putExtra("destination", "STATS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .widgetContainer(GlanceTheme.colors.surface, 28.dp)
                .padding(8.dp)
                .clickable(actionStartActivity(openStats))
        ) {
            Text(
                text = context.getString(R.string.widget_insights_header),
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.padding(start = 8.dp, bottom = 6.dp)
            )
            val top = rows?.firstOrNull()
            Row(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                if (top != null) {
                    val bodyHeight = size.height - 40.dp
                    val others = rows.drop(1).take((bodyHeight.value / 48f).toInt().coerceAtLeast(1))
                    HeroCard(context, top, bodyHeight >= 130.dp, GlanceModifier.defaultWeight().fillMaxHeight())
                    if (others.isNotEmpty()) {
                        Spacer(GlanceModifier.width(6.dp))
                        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                            others.forEachIndexed { index, row ->
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .fillMaxWidth()
                                        .padding(top = if (index == 0) 0.dp else 4.dp)
                                ) {
                                    SmallCard(context, row, index == 0)
                                }
                            }
                        }
                    }
                } else if (rows != null) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .widgetContainer(GlanceTheme.colors.primaryContainer, 20.dp)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = context.getString(R.string.widget_insights_empty),
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun HeroCard(context: Context, row: InsightRow, tall: Boolean, modifier: GlanceModifier) {
        val card = modifier.widgetContainer(GlanceTheme.colors.primaryContainer, 20.dp).padding(8.dp)
        if (tall) {
            Column(modifier = card) {
                Photo(row, GlanceModifier.defaultWeight().fillMaxWidth())
                Spacer(GlanceModifier.height(4.dp))
                Labels(context, row, GlanceTheme.colors.onPrimaryContainer, 16.sp)
            }
        } else {
            Row(modifier = card, verticalAlignment = Alignment.CenterVertically) {
                Photo(row, GlanceModifier.size(48.dp))
                Spacer(GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Labels(context, row, GlanceTheme.colors.onPrimaryContainer, 14.sp)
                }
            }
        }
    }

    @Composable
    private fun SmallCard(context: Context, row: InsightRow, accent: Boolean) {
        val container = if (accent) GlanceTheme.colors.tertiaryContainer else GlanceTheme.colors.secondaryContainer
        val content = if (accent) GlanceTheme.colors.onTertiaryContainer else GlanceTheme.colors.onSecondaryContainer
        Row(
            modifier = GlanceModifier.fillMaxSize().widgetContainer(container, 20.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Photo(row, GlanceModifier.size(32.dp))
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Labels(context, row, content, 12.sp)
            }
        }
    }

    @Composable
    private fun Photo(row: InsightRow, modifier: GlanceModifier) {
        Image(
            provider = row.thumbnail?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.ic_tsuki_kanji),
            contentDescription = null,
            modifier = modifier
        )
    }

    @Composable
    private fun Labels(context: Context, row: InsightRow, color: ColorProvider, fontSize: TextUnit) {
        Text(
            text = row.name,
            maxLines = 1,
            style = TextStyle(color = color, fontSize = fontSize, fontWeight = FontWeight.Bold)
        )
        Text(
            text = context.getString(R.string.widget_insights_stat, row.minutes, row.plays),
            maxLines = 1,
            style = TextStyle(color = color, fontSize = 11.sp)
        )
    }
}
