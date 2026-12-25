package com.example.tsuki.util

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.tsuki.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

data class UpdateInfo(
    val latestVersion: String,
    val isUpdateAvailable: Boolean,
    val changelog: String,
    val apkUrl: String?,
    val apkSizeMb: String,
    val releaseDate: String,
    val releaseUrl: String = "https://github.com/sebaxxfxz/TSuki/releases/latest"
)

object UpdateChecker {
    private const val API = "https://api.github.com/repos/sebaxxfxz/TSuki/releases?per_page=10"
    private const val PREFS_NAME = "tsuki_update_prefs"
    private const val KEY_LAST_CHECK_MS = "last_update_check_ms"
    private const val KEY_ETAG = "key_etag"
    private const val KEY_CACHED_JSON = "key_cached_json"
    private const val KEY_NOTIFIED = "last_notified_version"
    private const val KEY_DISMISSED = "dismissed_version"
    private const val CHECK_INTERVAL_MS = 4L * 60L * 60_000L

    suspend fun checkForUpdates(context: Context, force: Boolean = false): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val prefs = prefs(context)
            val now = System.currentTimeMillis()
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            val current = try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
            } catch (_: Exception) { "1.0" }
            val cached = prefs.getString(KEY_CACHED_JSON, null)
            val etag = prefs.getString(KEY_ETAG, null)
            if (!force && lastCheck > 0L && now - lastCheck < CHECK_INTERVAL_MS) {
                val stored = cached?.let { selectBestRelease(it, current, BuildConfig.IS_FOSS, Build.SUPPORTED_ABIS.toList()) }
                return@withContext if (stored != null) Result.success(stored) else Result.failure(Exception("Throttled"))
            }
            val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "TSukiApp")
                if (etag != null && cached != null) setRequestProperty("If-None-Match", etag)
            }
            val code = conn.responseCode
            val raw = when {
                code == 200 -> conn.inputStream.bufferedReader().use { it.readText() }
                code == 304 && cached != null -> cached
                else -> return@withContext Result.failure(Exception("HTTP $code"))
            }
            val info = selectBestRelease(raw, current, BuildConfig.IS_FOSS, Build.SUPPORTED_ABIS.toList())
            val editor = prefs.edit().putLong(KEY_LAST_CHECK_MS, now)
            if (code == 200) editor.putString(KEY_CACHED_JSON, raw).putString(KEY_ETAG, conn.getHeaderField("ETag"))
            editor.apply()
            if (info == null) return@withContext Result.failure(Exception("No release with APK"))
            Log.d("TSukiUpdate", "latest=${info.latestVersion} cur=$current avail=${info.isUpdateAvailable}")
            Result.success(info)
        } catch (e: Exception) {
            Log.e("TSukiUpdate", "check failed", e)
            Result.failure(e)
        }
    }

    internal fun selectBestRelease(releasesJson: String, currentVersion: String, isFoss: Boolean, supportedAbis: List<String>): UpdateInfo? {
        val releases = JSONArray(releasesJson)
        var best: JSONObject? = null
        var bestApks = emptyList<JSONObject>()
        var bestVersion = ""
        for (i in 0 until releases.length()) {
            val release = releases.getJSONObject(i)
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
            val assets = release.optJSONArray("assets") ?: continue
            val apks = (0 until assets.length()).map { assets.getJSONObject(it) }
                .filter { it.optString("name").endsWith(".apk", true) }
            if (apks.isEmpty()) continue
            val version = release.optString("tag_name").removePrefix("v").removePrefix("b").trim()
            if (best == null || isNewer(version, bestVersion)) {
                best = release
                bestApks = apks
                bestVersion = version
            }
        }
        val release = best ?: return null
        val apk = selectApk(bestApks, isFoss, supportedAbis)
        val bytes = apk?.optLong("size", 0L) ?: 0L
        return UpdateInfo(
            latestVersion = bestVersion,
            isUpdateAvailable = isNewer(bestVersion, currentVersion),
            changelog = if (release.isNull("body")) "Sin notas de versión." else release.optString("body", "Sin notas de versión."),
            apkUrl = apk?.optString("browser_download_url")?.ifBlank { null },
            apkSizeMb = if (bytes > 0) String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0)) else "",
            releaseDate = formatDate(release.optString("published_at", "")),
            releaseUrl = release.optString("html_url").ifBlank { "https://github.com/sebaxxfxz/TSuki/releases/latest" }
        )
    }

    private fun selectApk(apks: List<JSONObject>, isFoss: Boolean, supportedAbis: List<String>): JSONObject? {
        val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        fun name(apk: JSONObject) = apk.optString("name").lowercase(Locale.US)
        fun abiOf(apk: JSONObject) = knownAbis.firstOrNull { name(apk).contains(it) }
        val sameFlavor = apks.filter { name(it).contains("foss") == isFoss }
        return supportedAbis.firstNotNullOfOrNull { abi -> sameFlavor.firstOrNull { abiOf(it) == abi } }
            ?: sameFlavor.firstOrNull { abiOf(it) == null }
            ?: supportedAbis.firstNotNullOfOrNull { abi -> apks.firstOrNull { abiOf(it) == abi } }
            ?: apks.firstOrNull { abiOf(it) == null }
    }

    internal fun isNewer(latest: String, current: String): Boolean {
        fun parts(version: String) = version.trim().removePrefix("v").removePrefix("b")
            .substringBefore("-")
            .split(".")
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
        val l = parts(latest)
        val c = parts(current)
        if (l.isEmpty()) return false
        for (i in 0 until maxOf(l.size, c.size)) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }

    fun shouldNotifyVersion(context: Context, version: String): Boolean {
        return version != prefs(context).getString(KEY_NOTIFIED, null) && !isDismissed(context, version)
    }

    fun isDismissed(context: Context, version: String): Boolean =
        version == prefs(context).getString(KEY_DISMISSED, null)

    fun markVersionNotified(context: Context, version: String) {
        prefs(context).edit().putString(KEY_NOTIFIED, version).apply()
    }

    fun dismissVersion(context: Context, version: String) {
        prefs(context).edit().putString(KEY_DISMISSED, version).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun formatDate(iso: String): String {
        if (iso.isBlank()) return ""
        val normalized = iso.replace(Regex("\\.\\d+"), "")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val inp = SimpleDateFormat(pattern, Locale.US)
                val d = inp.parse(normalized)
                if (d != null) {
                    val out = if (Locale.getDefault().language.startsWith("es")) SimpleDateFormat("d 'de' MMMM, yyyy", Locale.forLanguageTag("es-ES")) else SimpleDateFormat("MMMM d, yyyy", Locale.US)
                    return out.format(d)
                }
            } catch (_: Exception) {}
        }
        return iso.take(10)
    }
}
