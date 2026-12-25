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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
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
private const val THUMBNAIL_PX = 128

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
            Content(context, rows)
        }
    }

    private suspend fun loadRows(context: Context): List<InsightRow> = runCatching {
        com.example.tsuki.di.koinGet<WatchHistoryManager>()
            .getStatsSnapshot(StatsPeriod.DAYS_30)
            .topArtists
            .take(TOP_COUNT)
            .map {
                InsightRow(it.title, it.timeListenedMs / 60_000L, it.plays, loadThumbnail(context, it.artworkUrl))
            }
    }.getOrDefault(emptyList())

    private suspend fun loadThumbnail(context: Context, url: String?): Bitmap? {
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
        return TSukiWidgetArtRenderer.renderCircle(bitmap, THUMBNAIL_PX)
    }

    @Composable
    private fun Content(context: Context, rows: List<InsightRow>?) {
        val openStats = Intent(context, MainActivity::class.java)
            .setAction("com.example.tsuki.action.OPEN_STATS")
            .putExtra("destination", "STATS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF12131B))
                .cornerRadius(24.dp)
                .padding(12.dp)
                .clickable(actionStartActivity(openStats))
        ) {
            Text(
                text = context.getString(R.string.widget_insights_header),
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            if (rows != null && rows.isEmpty()) {
                Text(
                    text = context.getString(R.string.widget_insights_empty),
                    style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.7f)), fontSize = 12.sp),
                    modifier = GlanceModifier.padding(top = 8.dp)
                )
            }
            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                rows.orEmpty().forEach { row ->
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            provider = row.thumbnail?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.ic_tsuki_kanji),
                            contentDescription = row.name,
                            modifier = GlanceModifier.size(40.dp)
                        )
                        Text(
                            text = row.name,
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp, textAlign = TextAlign.Center)
                        )
                        Text(
                            text = context.getString(R.string.widget_insights_stat, row.minutes, row.plays),
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color.White.copy(alpha = 0.7f)),
                                fontSize = 10.sp,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }
        }
    }
}

class ListeningInsightsGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ListeningInsightsGlanceWidget()
}
