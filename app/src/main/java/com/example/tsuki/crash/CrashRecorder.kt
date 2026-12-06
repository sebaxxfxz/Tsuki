package com.example.tsuki.crash

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

object CrashRecorder {

    private const val DIRECTORY_NAME = "tsuki_crash_logs"
    private const val MAX_SAVED_LOGS = 20
    private val isInstalled = AtomicBoolean(false)

    fun install(context: Context) {
        if (!isInstalled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                recordCrash(appContext, thread, throwable)
            } catch (_: Throwable) {
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun recordCrash(context: Context, thread: Thread, throwable: Throwable): CrashRecord? {
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
            val formattedDate = dateFormat.format(Date(nowMs))

            val (versionName, versionCode) = resolveAppVersion(context)
            val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
            val model = Build.MODEL.orEmpty()
            val osRelease = Build.VERSION.RELEASE.orEmpty()
            val sdkInt = Build.VERSION.SDK_INT

            val rawMessage = throwable.message.orEmpty()
            val stringWriter = StringWriter()
            throwable.printStackTrace(PrintWriter(stringWriter))
            val rawStackTrace = stringWriter.toString()

            val sanitizedMessage = CrashSanitizer.sanitize(rawMessage)
            val sanitizedStackTrace = CrashSanitizer.sanitize(rawStackTrace)
            val exceptionType = throwable::class.java.name

            val reportId = "crash_${nowMs}_${UUID.randomUUID().toString().take(6)}"

            val fullText = buildString {
                appendLine("================================================================================")
                appendLine("TSUKI CRASH REPORT")
                appendLine("================================================================================")
                appendLine("Report ID: $reportId")
                appendLine("Date: $formattedDate (Epoch: $nowMs)")
                appendLine("App Version: $versionName ($versionCode)")
                appendLine("Device: $manufacturer $model")
                appendLine("OS: Android $osRelease (SDK $sdkInt)")
                appendLine("Thread: ${thread.name} (id=${thread.id})")
                appendLine("Exception: $exceptionType")
                appendLine("Message: $sanitizedMessage")
                appendLine("--------------------------------------------------------------------------------")
                appendLine("STACK TRACE:")
                appendLine("--------------------------------------------------------------------------------")
                appendLine(sanitizedStackTrace)
                appendLine("================================================================================")
            }

            val dir = getCrashDir(context)
            if (!dir.exists()) dir.mkdirs()

            val file = File(dir, "$reportId.log")
            file.writeText(fullText)

            trimOldReports(dir)

            CrashRecord(
                id = reportId,
                timestampMs = nowMs,
                formattedDate = formattedDate,
                appVersionName = versionName,
                appVersionCode = versionCode,
                deviceManufacturer = manufacturer,
                deviceModel = model,
                osRelease = osRelease,
                osSdkInt = sdkInt,
                threadName = thread.name,
                exceptionType = exceptionType,
                exceptionMessage = sanitizedMessage,
                stackTrace = sanitizedStackTrace,
                fullReportText = fullText
            )
        }.getOrNull()
    }

    fun loadReports(context: Context): List<CrashRecord> {
        val dir = getCrashDir(context)
        if (!dir.exists()) return emptyList()

        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".log") } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }.mapNotNull { file ->
            parseLogFile(file)
        }
    }

    fun deleteReport(context: Context, id: String): Boolean {
        val dir = getCrashDir(context)
        val file = File(dir, "$id.log")
        return file.exists() && file.delete()
    }

    fun clearAllReports(context: Context) {
        val dir = getCrashDir(context)
        if (!dir.exists()) return
        dir.listFiles { f -> f.isFile && f.name.endsWith(".log") }?.forEach { it.delete() }
    }

    private fun getCrashDir(context: Context): File {
        return File(context.filesDir, DIRECTORY_NAME)
    }

    private fun trimOldReports(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".log") } ?: return
        if (files.size > MAX_SAVED_LOGS) {
            val toDelete = files.sortedBy { it.lastModified() }.take(files.size - MAX_SAVED_LOGS)
            toDelete.forEach { it.delete() }
        }
    }

    private fun resolveAppVersion(context: Context): Pair<String, Long> {
        return try {
            val pm = context.packageManager
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val versionName = pInfo.versionName ?: "unknown"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            versionName to versionCode
        } catch (_: Exception) {
            "unknown" to 0L
        }
    }

    private fun parseLogFile(file: File): CrashRecord? {
        return runCatching {
            val text = file.readText()
            val lines = text.lines()
            var reportId = file.nameWithoutExtension
            var timestampMs = file.lastModified()
            var formattedDate = ""
            var appVersionName = "unknown"
            var appVersionCode = 0L
            var deviceManufacturer = ""
            var deviceModel = ""
            var osRelease = ""
            var osSdkInt = 0
            var threadName = "unknown"
            var exceptionType = "UnknownException"
            var exceptionMessage = ""

            for (line in lines) {
                when {
                    line.startsWith("Report ID: ") -> reportId = line.removePrefix("Report ID: ").trim()
                    line.startsWith("Date: ") -> {
                        val datePart = line.removePrefix("Date: ")
                        formattedDate = datePart.substringBefore(" (Epoch:").trim()
                        val epochPart = datePart.substringAfter("(Epoch: ", "").substringBefore(")").trim()
                        timestampMs = epochPart.toLongOrNull() ?: file.lastModified()
                    }
                    line.startsWith("App Version: ") -> {
                        val verPart = line.removePrefix("App Version: ")
                        appVersionName = verPart.substringBefore(" (").trim()
                        appVersionCode = verPart.substringAfter("(", "").substringBefore(")").toLongOrNull() ?: 0L
                    }
                    line.startsWith("Device: ") -> {
                        val dev = line.removePrefix("Device: ").trim()
                        deviceManufacturer = dev.substringBefore(" ")
                        deviceModel = dev.substringAfter(" ")
                    }
                    line.startsWith("OS: ") -> {
                        val osPart = line.removePrefix("OS: Android ").trim()
                        osRelease = osPart.substringBefore(" (SDK").trim()
                        osSdkInt = osPart.substringAfter("SDK ", "").substringBefore(")").toIntOrNull() ?: 0
                    }
                    line.startsWith("Thread: ") -> threadName = line.removePrefix("Thread: ").substringBefore(" (id=").trim()
                    line.startsWith("Exception: ") -> exceptionType = line.removePrefix("Exception: ").trim()
                    line.startsWith("Message: ") -> exceptionMessage = line.removePrefix("Message: ").trim()
                }
            }

            val stackTrace = if (text.contains("STACK TRACE:")) {
                text.substringAfter("STACK TRACE:\n--------------------------------------------------------------------------------\n")
                    .substringBefore("\n================================================================================")
            } else {
                text
            }

            CrashRecord(
                id = reportId,
                timestampMs = timestampMs,
                formattedDate = formattedDate.ifEmpty { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs)) },
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                deviceManufacturer = deviceManufacturer,
                deviceModel = deviceModel,
                osRelease = osRelease,
                osSdkInt = osSdkInt,
                threadName = threadName,
                exceptionType = exceptionType,
                exceptionMessage = exceptionMessage,
                stackTrace = stackTrace,
                fullReportText = text
            )
        }.getOrNull()
    }
}
