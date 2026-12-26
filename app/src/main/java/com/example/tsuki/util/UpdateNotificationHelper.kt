package com.example.tsuki.util

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import com.example.tsuki.R

object UpdateNotificationHelper {
    private const val CID = "tsuki_updates"
    private const val NID = 2101

    fun showUpdateNotification(context: Context, info: UpdateInfo): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CID, context.getString(R.string.upd_notif_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.upd_notif_channel_desc)
                setShowBadge(true)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
        val releaseUrl = info.releaseUrl
        val apkUrl = info.apkUrl ?: releaseUrl

        val downloadIntent = Intent(context, UpdateDownloadReceiver::class.java).apply {
            action = UpdateDownloadReceiver.ACTION_DOWNLOAD_UPDATE
            putExtra(UpdateDownloadReceiver.EXTRA_APK_URL, apkUrl)
            putExtra(UpdateDownloadReceiver.EXTRA_VERSION, info.latestVersion)
        }
        val downloadPend = if (info.apkUrl != null) {
            PendingIntent.getBroadcast(
                context, NID + 1, downloadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getActivity(
                context, NID + 1, Intent(Intent.ACTION_VIEW, releaseUrl.toUri()),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val changesIntent = Intent(Intent.ACTION_VIEW, releaseUrl.toUri())
        val changesPend = PendingIntent.getActivity(
            context, NID + 2, changesIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_VIEW, releaseUrl.toUri())
        val openPend = PendingIntent.getActivity(
            context, NID, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val details = listOf(info.apkSizeMb, info.releaseDate).filter { it.isNotBlank() }.joinToString(" · ")
        val highlights = releaseHighlights(info.changelog).map { it.substringBefore(":").trim() }.filter { it.isNotBlank() }
        val title = context.getString(R.string.upd_notif_title, info.latestVersion)
        val summary = highlights.take(3).joinToString(" · ").ifBlank { details.ifBlank { context.getString(R.string.upd_notif_label) } }
        val style = NotificationCompat.BigPictureStyle()
            .bigPicture(UpdateBanner.render(context, info.latestVersion, highlights))
            .bigLargeIcon(null as Bitmap?)
            .setBigContentTitle(title)
            .setSummaryText(details.ifBlank { summary })
            .setContentDescription(summary)
        val builder = NotificationCompat.Builder(context, CID)
            .setSmallIcon(R.drawable.ic_tsuki_kanji)
            .setLargeIcon(context.packageManager.getApplicationIcon(context.packageName).toBitmap())
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openPend)
            .addAction(0, context.getString(R.string.upd_download), downloadPend)
            .addAction(0, context.getString(R.string.upd_notif_notes), changesPend)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setColor(ContextCompat.getColor(context, android.R.color.system_accent1_600))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        return try {
            manager.notify(NID, builder.build())
            true
        } catch (_: Exception) {
            false
        }
    }

    internal fun releaseHighlights(body: String): List<String> {
        val items = mutableListOf<String>()
        var open = false
        body.substringBefore("**English").lines().forEach { raw ->
            val line = raw.trim()
            if (line.all { it in "_-=*—─ " } || line.startsWith("#") || (line.startsWith("**") && line.endsWith("**"))) {
                open = false
                return@forEach
            }
            val bullet = line.startsWith("• ") || line.startsWith("- ") || line.startsWith("* ")
            val text = (if (bullet) line.drop(2) else line)
                .replace(Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")
                .replace("**", "")
                .replace("`", "")
                .trim()
            if (open && !bullet) items[items.lastIndex] = "${items.last()} $text" else items.add(text)
            open = true
        }
        return items
    }
}

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DOWNLOAD_UPDATE -> startDownload(context, intent)
            DownloadManager.ACTION_DOWNLOAD_COMPLETE -> handleDownloadComplete(context, intent)
        }
    }

    private fun startDownload(context: Context, intent: Intent) {
        val url = intent.getStringExtra(EXTRA_APK_URL) ?: return
        val version = intent.getStringExtra(EXTRA_VERSION) ?: ""
        val request = DownloadManager.Request(url.toUri()).apply {
            setTitle("TSuki v$version")
            setDescription("Descargando actualización…")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "tsuki-v$version.apk")
            setMimeType("application/vnd.android.package-archive")
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        activeDownloadId = try { dm.enqueue(request) } catch (_: Exception) { -1L }
        if (activeDownloadId > 0) {
            ensureDownloadReceiverRegistered(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(2101)
        }
    }

    private fun handleDownloadComplete(context: Context, intent: Intent) {
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (id != activeDownloadId) return
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri: Uri = try { dm.getUriForDownloadedFile(id) ?: return } catch (_: Exception) { return }
        val install = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(install) }
    }

    private fun ensureDownloadReceiverRegistered(context: Context) {
        if (downloadCompleteRegistered) return
        downloadCompleteRegistered = true
        val app = context.applicationContext
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(this, filter, Context.RECEIVER_EXPORTED)
        } else {
            app.registerReceiver(this, filter)
        }
    }

    companion object {
        const val ACTION_DOWNLOAD_UPDATE = "com.example.tsuki.action.DOWNLOAD_UPDATE"
        const val EXTRA_APK_URL = "extra_apk_url"
        const val EXTRA_VERSION = "extra_version"

        private var downloadCompleteRegistered = false
        private var activeDownloadId = -1L
    }
}
