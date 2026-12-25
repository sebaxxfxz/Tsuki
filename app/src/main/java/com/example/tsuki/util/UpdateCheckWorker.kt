package com.example.tsuki.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val info = UpdateChecker.checkForUpdates(applicationContext, force = false).getOrNull()
        if (info != null && info.isUpdateAvailable && UpdateChecker.shouldNotifyVersion(applicationContext, info.latestVersion) &&
            UpdateNotificationHelper.showUpdateNotification(applicationContext, info)
        ) {
            UpdateChecker.markVersionNotified(applicationContext, info.latestVersion)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "tsuki_update_check"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
