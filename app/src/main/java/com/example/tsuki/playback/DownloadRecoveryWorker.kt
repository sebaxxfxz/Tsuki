package com.example.tsuki.playback

import android.content.Context
import android.net.ConnectivityManager
import android.os.PowerManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.network.AudioQualityPolicy
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class DownloadRecoveryWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val power = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (power?.isPowerSaveMode == true) return Result.retry()
        val connectivity = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (PlayerPreferences(applicationContext).dataSaver.first() && connectivity?.isActiveNetworkMetered == true) {
            return Result.retry()
        }
        val engine = com.example.tsuki.di.koinGet<DownloadEngine>()
        if (engine.isBusy) return Result.retry()
        return if (engine.drainPending()) Result.success() else Result.retry()
    }

    companion object {
        private const val UNIQUE_NAME = "download_recovery"
        private const val DELAY_SECONDS = 30L

        fun enqueue(context: Context) {
            val network = if (AudioQualityPolicy.dataSaverActive) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = OneTimeWorkRequestBuilder<DownloadRecoveryWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(network)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .setInitialDelay(DELAY_SECONDS, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, DELAY_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
