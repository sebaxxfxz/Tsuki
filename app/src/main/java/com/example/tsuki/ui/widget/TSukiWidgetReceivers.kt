package com.example.tsuki.ui.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.playback.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

abstract class BaseTSukiWidgetReceiver(override val glanceAppWidget: GlanceAppWidget) : GlanceAppWidgetReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        val appContext = context.applicationContext
        scope.launch { TSukiWidgetManager.pushCurrentState(appContext) }
    }
}

class TSukiCapsuleWidgetReceiver : BaseTSukiWidgetReceiver(CapsuleGlanceWidget())
class TSukiSpotlightWidgetReceiver : BaseTSukiWidgetReceiver(SpotlightGlanceWidget())
class TSukiNowPlayingWidgetReceiver : BaseTSukiWidgetReceiver(NowPlayingGlanceWidget())
class TSukiVinylWidgetReceiver : BaseTSukiWidgetReceiver(VinylGlanceWidget())
class TurntableGlanceWidgetReceiver : BaseTSukiWidgetReceiver(TurntableGlanceWidget())
class ExpressivePlayerGlanceWidgetReceiver : BaseTSukiWidgetReceiver(ExpressivePlayerGlanceWidget())
class ListeningInsightsGlanceWidgetReceiver : BaseTSukiWidgetReceiver(ListeningInsightsGlanceWidget())

class TSukiWidgetActionReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                when (action) {
                    ACTION_PLAY_PAUSE -> handlePlayPause(appContext)
                    ACTION_NEXT -> handleNext(appContext)
                    ACTION_PREV -> handlePrev(appContext)
                    ACTION_TOGGLE_SHUFFLE -> {
                        withContext(Dispatchers.Main) {
                            runCatching { com.example.tsuki.di.koinGet<PlayerController>().toggleShuffle() }
                        }
                        TSukiWidgetManager.pushCurrentState(appContext)
                    }
                    ACTION_TOGGLE_REPEAT -> {
                        withContext(Dispatchers.Main) {
                            runCatching { com.example.tsuki.di.koinGet<PlayerController>().toggleRepeat() }
                        }
                        TSukiWidgetManager.pushCurrentState(appContext)
                    }
                    ACTION_TOGGLE_FAVORITE -> {
                        val track = com.example.tsuki.di.koinGet<PlayerController>().uiState.value.currentTrack
                            ?: com.example.tsuki.di.koinGet<WatchHistoryManager>().getRecentTracks(1).firstOrNull()
                        if (track != null) {
                            runCatching { com.example.tsuki.di.koinGet<FavoritesManager>().toggleFavorite(track) }
                            TSukiWidgetManager.pushCurrentState(appContext)
                        }
                    }
                }
            } finally {
                pending?.finish()
            }
        }
    }

    private suspend fun handlePlayPause(appContext: Context) {
        val recent = runCatching { com.example.tsuki.di.koinGet<WatchHistoryManager>().getRecentTracks(1).firstOrNull() }.getOrNull()
        withContext(Dispatchers.Main) {
            runCatching {
                val controller = com.example.tsuki.di.koinGet<PlayerController>()
                controller.ensureConnected()
                val state = controller.uiState.value
                if (state.currentTrack == null && state.queue.isEmpty() && recent != null) {
                    controller.playQueue(listOf(recent), 0)
                } else {
                    controller.togglePlayPause()
                }
            }
        }
    }

    private suspend fun handleNext(appContext: Context) {
        val recent = runCatching { com.example.tsuki.di.koinGet<WatchHistoryManager>().getRecentTracks(10) }.getOrDefault(emptyList())
        withContext(Dispatchers.Main) {
            runCatching {
                val controller = com.example.tsuki.di.koinGet<PlayerController>()
                controller.ensureConnected()
                if (controller.uiState.value.queue.isEmpty() && recent.isNotEmpty()) {
                    controller.playQueue(recent, 0)
                } else {
                    controller.playNext()
                }
            }
        }
    }

    private suspend fun handlePrev(appContext: Context) {
        val recent = runCatching { com.example.tsuki.di.koinGet<WatchHistoryManager>().getRecentTracks(10) }.getOrDefault(emptyList())
        withContext(Dispatchers.Main) {
            runCatching {
                val controller = com.example.tsuki.di.koinGet<PlayerController>()
                controller.ensureConnected()
                if (controller.uiState.value.queue.isEmpty() && recent.isNotEmpty()) {
                    controller.playQueue(recent, 0)
                } else {
                    controller.playPrevious()
                }
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.tsuki.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.tsuki.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.example.tsuki.widget.ACTION_PREV"
        const val ACTION_TOGGLE_FAVORITE = "com.example.tsuki.widget.ACTION_TOGGLE_FAVORITE"
        const val ACTION_TOGGLE_SHUFFLE = "com.example.tsuki.widget.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_TOGGLE_REPEAT = "com.example.tsuki.widget.ACTION_TOGGLE_REPEAT"
    }
}
