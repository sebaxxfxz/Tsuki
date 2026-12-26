package com.example.tsuki.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.tsuki.data.local.AutomationPreferences
import com.example.tsuki.data.local.AutomationSettings
import com.example.tsuki.di.koinGet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object ScheduledBackup {
    private const val TAG = "ScheduledBackup"
    private const val KEEP = 5
    private const val ZIP_MIME = "application/zip"
    private val ownedName = Regex("tsuki_auto_\\d{8}_\\d{6}.*\\.zip")
    private val exportOptions = BackupExportOptions(credentials = false)
    private val mutex = Mutex()

    fun expired(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter(ownedName::matches).sortedDescending().drop(keep)

    suspend fun run(context: Context): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = koinGet<AutomationPreferences>()
            val now = System.currentTimeMillis()
            val name = "tsuki_auto_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))}.zip"
            val folder = prefs.settings.first().backupFolderUri
            val external = folder != null && attempt { writeToFolder(context, Uri.parse(folder), name) }
            val saved = external || attempt { writeInternal(context, name) }
            if (saved) prefs.markBackup(now, internal = !external)
            saved
        }
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Backup failed", e)
        false
    }

    private suspend fun export(context: Context, target: Uri) {
        BackupManager.exportAll(context, target, BackupExportFormat.TSUKI_UNIVERSAL_ZIP, exportOptions).getOrThrow()
    }

    private suspend fun writeToFolder(context: Context, tree: Uri, name: String) {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
        val target = DocumentsContract.createDocument(resolver, parent, ZIP_MIME, name)
            ?: error("No se pudo crear el archivo en la carpeta")
        try {
            export(context, target)
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
            throw e
        }
        runCatching {
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val documents = mutableMapOf<String, String>()
            resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId), columns, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(1)?.let { documents[it] = cursor.getString(0) }
                }
            }
            expired(documents.keys.toList()).forEach { old ->
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, documents.getValue(old)))
            }
        }.onFailure { Log.w(TAG, "Backup rotation failed", it) }
    }

    private suspend fun writeInternal(context: Context, name: String) {
        val dir = File(context.filesDir, "auto_backups").apply { mkdirs() }
        val target = File(dir, name)
        try {
            export(context, Uri.fromFile(target))
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        expired(dir.list().orEmpty().toList()).forEach { File(dir, it).delete() }
    }
}

class ScheduledBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (!koinGet<AutomationPreferences>().settings.first().backupEnabled) return Result.success()
        return if (ScheduledBackup.run(applicationContext)) Result.success() else Result.retry()
    }
}

object ScheduledBackupScheduler {
    private const val UNIQUE_NAME = "tsuki_auto_backup"

    fun apply(
        context: Context,
        settings: AutomationSettings,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!settings.backupEnabled) {
            workManager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(settings.backupIntervalDays.toLong(), TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, policy, request)
    }
}
