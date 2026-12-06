package com.example.tsuki.recognition

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.tsuki.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TsukiRecognitionTileService : TileService() {
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var syncJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        syncJob?.cancel()
        syncJob = serviceScope.launch {
            RecognitionTileState.status.collect { status ->
                renderTile(status)
            }
        }
    }

    override fun onStopListening() {
        syncJob?.cancel()
        syncJob = null
        super.onStopListening()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        renderTile(RecognitionTileState.status.value)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val currentStatus = RecognitionTileState.status.value
        if (currentStatus is RecognitionTileStatus.Listening || currentStatus is RecognitionTileStatus.Processing) {
            RecognitionTileState.reset()
            return
        }

        val launchIntent = Intent(this, TsukiRecognitionDialogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun renderTile(status: RecognitionTileStatus) {
        val tile = qsTile ?: return
        val isBusy = status is RecognitionTileStatus.Listening || status is RecognitionTileStatus.Processing

        tile.label = getString(R.string.shortcut_recognize_long)
        tile.icon = Icon.createWithResource(this, R.drawable.tsuki_ic_qs_recognize)
        tile.state = if (isBusy) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (status) {
                is RecognitionTileStatus.Listening -> getString(R.string.rec_title)
                is RecognitionTileStatus.Processing -> getString(R.string.rec_title)
                is RecognitionTileStatus.Success -> status.title
                else -> null
            }
        }

        tile.updateTile()
    }
}
