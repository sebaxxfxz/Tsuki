package com.example.tsuki.data.local

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.videoProgressDataStore by preferencesDataStore(
    name = "tsuki_video_watch_progress",
    corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() })
)

data class VideoWatchProgress(
    val videoId: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastUpdatedTimestamp: Long
) {
    val progressFraction: Float?
        get() {
            if (durationMs <= 0L || positionMs < 1000L) return null
            if (positionMs >= (durationMs * VideoWatchProgressStore.END_RESTART_PERCENT).toLong() ||
                (durationMs - positionMs) <= VideoWatchProgressStore.END_RESTART_THRESHOLD_MS
            ) {
                return 1f
            }
            return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }

    val isWatched: Boolean
        get() = VideoWatchProgressStore.isWatched(progressFraction)
}

class VideoWatchProgressStore private constructor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val allProgress: StateFlow<Map<String, VideoWatchProgress>> = context.videoProgressDataStore.data
        .map { prefs ->
            val result = mutableMapOf<String, VideoWatchProgress>()
            for ((key, value) in prefs.asMap()) {
                val name = key.name
                if (name.startsWith(PREFIX) && value is String) {
                    val vid = name.removePrefix(PREFIX)
                    val parts = value.split(":")
                    val pos = parts.getOrNull(0)?.toLongOrNull() ?: continue
                    val dur = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                    val ts = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                    result[vid] = VideoWatchProgress(vid, pos, dur, ts)
                }
            }
            result
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    suspend fun saveProgress(videoId: String, positionMs: Long, durationMs: Long) {
        if (videoId.isBlank()) return
        val now = System.currentTimeMillis()
        context.videoProgressDataStore.edit { prefs ->
            prefs[stringPreferencesKey("$PREFIX$videoId")] = "$positionMs:$durationMs:$now"
        }
    }

    fun saveProgressAsync(videoId: String, positionMs: Long, durationMs: Long) {
        if (videoId.isBlank()) return
        scope.launch {
            saveProgress(videoId, positionMs, durationMs)
        }
    }

    suspend fun getProgress(videoId: String): Long? {
        if (videoId.isBlank()) return null
        val cached = allProgress.value[videoId]
        if (cached != null) {
            return cached.positionMs
        }
        val prefs = context.videoProgressDataStore.data.first()
        val raw = prefs[stringPreferencesKey("$PREFIX$videoId")] ?: return null
        val parts = raw.split(":")
        return parts.getOrNull(0)?.toLongOrNull()
    }

    fun getCachedProgress(videoId: String): Long? {
        if (videoId.isBlank()) return null
        return allProgress.value[videoId]?.positionMs
    }

    suspend fun getProgressEntry(videoId: String): VideoWatchProgress? {
        if (videoId.isBlank()) return null
        val cached = allProgress.value[videoId]
        if (cached != null) return cached
        val prefs = context.videoProgressDataStore.data.first()
        val raw = prefs[stringPreferencesKey("$PREFIX$videoId")] ?: return null
        val parts = raw.split(":")
        val pos = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val dur = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val ts = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        return VideoWatchProgress(videoId, pos, dur, ts)
    }

    suspend fun clearProgress(videoId: String) {
        if (videoId.isBlank()) return
        context.videoProgressDataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("$PREFIX$videoId"))
        }
    }

    fun observeProgress(videoId: String): Flow<VideoWatchProgress?> {
        return allProgress.map { it[videoId] }.distinctUntilChanged()
    }

    fun observeProgressFraction(videoId: String): Flow<Float?> {
        return allProgress.map { it[videoId]?.progressFraction }.distinctUntilChanged()
    }

    fun observeProgressMs(videoId: String): Flow<Long?> {
        return allProgress.map { it[videoId]?.positionMs }.distinctUntilChanged()
    }

    fun observeIsWatched(videoId: String): Flow<Boolean> {
        return allProgress.map { it[videoId]?.isWatched == true }.distinctUntilChanged()
    }

    fun getProgressFraction(videoId: String): Float? {
        return allProgress.value[videoId]?.progressFraction
    }

    fun isWatched(videoId: String): Boolean {
        return allProgress.value[videoId]?.isWatched == true
    }

    fun shouldResume(positionMs: Long, durationMs: Long): Boolean =
        Companion.shouldResume(positionMs, durationMs)

    suspend fun shouldResume(videoId: String): Boolean {
        val entry = getProgressEntry(videoId) ?: return false
        return Companion.shouldResume(entry.positionMs, entry.durationMs)
    }

    fun shouldResumeSync(videoId: String): Boolean {
        val entry = allProgress.value[videoId] ?: return false
        return Companion.shouldResume(entry.positionMs, entry.durationMs)
    }

    fun resolveStartPosition(savedPosition: Long, durationMs: Long, resumeAllowed: Boolean = true): Long =
        Companion.resolveStartPosition(savedPosition, durationMs, resumeAllowed)

    suspend fun getResumePosition(videoId: String, durationMs: Long, resumeAllowed: Boolean = true): Long {
        val saved = getProgress(videoId) ?: return 0L
        return Companion.resolveStartPosition(saved, durationMs, resumeAllowed)
    }

    fun getResumePositionSync(videoId: String, durationMs: Long, resumeAllowed: Boolean = true): Long {
        val saved = getCachedProgress(videoId) ?: return 0L
        return Companion.resolveStartPosition(saved, durationMs, resumeAllowed)
    }

    suspend fun markWatched(videoId: String, durationMs: Long = 0L) {
        if (videoId.isBlank()) return
        saveProgress(videoId, if (durationMs > 0L) durationMs else 1000L, durationMs)
    }

    companion object {
        private const val PREFIX = "vprog_"
        const val WATCHED_THRESHOLD = 0.90f
        const val MIN_RESUME_POSITION_MS = 500L
        const val END_RESTART_THRESHOLD_MS = 1500L
        const val END_RESTART_PERCENT = 0.98f
        const val MAX_LIVE_DURATION_MS = 4 * 60 * 60 * 1000L

        @Volatile
        private var instance: VideoWatchProgressStore? = null

        fun getInstance(context: Context): VideoWatchProgressStore {
            return instance ?: synchronized(this) {
                instance ?: VideoWatchProgressStore(context.applicationContext).also { instance = it }
            }
        }

        fun shouldResume(positionMs: Long, durationMs: Long): Boolean {
            if (positionMs <= MIN_RESUME_POSITION_MS) return false
            if (durationMs > 0L) {
                val remainingMs = durationMs - positionMs
                if (remainingMs <= END_RESTART_THRESHOLD_MS || positionMs >= (durationMs * END_RESTART_PERCENT).toLong()) {
                    return false
                }
            }
            if (positionMs > MAX_LIVE_DURATION_MS || durationMs > MAX_LIVE_DURATION_MS) {
                return false
            }
            return true
        }

        fun resolveStartPosition(savedPosition: Long, durationMs: Long, resumeAllowed: Boolean = true): Long {
            if (!resumeAllowed) return 0L
            return if (shouldResume(savedPosition, durationMs)) savedPosition else 0L
        }

        fun calculateProgressFraction(positionMs: Long, durationMs: Long): Float? {
            if (durationMs <= 0L || positionMs < 1000L) return null
            if (positionMs >= (durationMs * END_RESTART_PERCENT).toLong() ||
                (durationMs - positionMs) <= END_RESTART_THRESHOLD_MS
            ) {
                return 1f
            }
            return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }

        fun isWatched(progressFraction: Float?): Boolean {
            return (progressFraction ?: 0f) >= WATCHED_THRESHOLD
        }

        fun isWatched(positionMs: Long, durationMs: Long): Boolean {
            return isWatched(calculateProgressFraction(positionMs, durationMs))
        }
    }
}

@Composable
fun WatchProgressSaveEffect(
    videoId: String,
    isPlaying: Boolean,
    currentPositionMs: () -> Long,
    durationMs: () -> Long,
    store: VideoWatchProgressStore = VideoWatchProgressStore.getInstance(LocalContext.current)
) {
    val currentPositionProvider by rememberUpdatedState(currentPositionMs)
    val durationProvider by rememberUpdatedState(durationMs)

    LaunchedEffect(videoId) {
        delay(3000L)
        val pos = currentPositionProvider()
        val dur = durationProvider()
        if (pos > 0L) {
            store.saveProgress(videoId, pos, dur)
        }
    }

    LaunchedEffect(videoId, isPlaying) {
        while (isPlaying) {
            delay(10000L)
            val pos = currentPositionProvider()
            val dur = durationProvider()
            if (pos > 0L) {
                store.saveProgress(videoId, pos, dur)
            }
        }
    }

    DisposableEffect(videoId) {
        onDispose {
            val pos = currentPositionProvider()
            val dur = durationProvider()
            if (pos > 0L) {
                CoroutineScope(Dispatchers.IO).launch {
                    store.saveProgress(videoId, pos, dur)
                }
            }
        }
    }
}
