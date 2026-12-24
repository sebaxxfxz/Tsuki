package com.example.tsuki.playback

import android.content.Context
import android.net.ConnectivityManager
import android.os.PowerManager
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DataSource
import androidx.media3.common.C
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.util.AppForegroundState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object NextTrackPrecacher {

    private const val MAX_PRECACHE_BYTES = 512L * 1024L
    private const val MIN_USEFUL_BYTES = 256L * 1024L

    suspend fun precache(
        context: Context,
        track: MediaTrack,
        extractor: YouTubeExtractor,
        qualityPref: String
    ): Unit = withContext(Dispatchers.IO) {
        if (com.example.tsuki.network.AudioQualityPolicy.dataSaverActive) return@withContext
        if (track.isLocal) return@withContext
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (power?.isPowerSaveMode == true) return@withContext
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (connectivity?.isActiveNetworkMetered == true && !AppForegroundState.isInForeground.value) return@withContext
        val videoId = track.videoId ?: track.id
        if (videoId.length != 11) return@withContext
        val cache: Cache = runCatching { PlayerCacheProvider.get(context.applicationContext) }.getOrNull() ?: return@withContext
        val detailed = runCatching { extractor.getStreamUrlsDetailed(videoId) }.getOrNull() ?: return@withContext
        val audioUrl = detailed.resolveAudioChoiceForPolicy()?.url ?: detailed.audioUrl ?: return@withContext
        val key = com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id)
        if (cache.getCachedBytes(key, 0, Long.MAX_VALUE) >= MIN_USEFUL_BYTES) return@withContext
        val upstreamFactory = DefaultDataSource.Factory(
            context.applicationContext,
            YouTubeHttpDataSource.Factory()
        )
        val dataSource: DataSource = CacheDataSource(cache, upstreamFactory.createDataSource(), CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val dataSpec = DataSpec.Builder()
            .setUri(audioUrl)
            .setKey(key)
            .build()
        runCatching {
            dataSource.open(dataSpec)
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (total < MAX_PRECACHE_BYTES) {
                val read = dataSource.read(buffer, 0, buffer.size)
                if (read == C.RESULT_END_OF_INPUT) break
                total += read
            }
        }
        runCatching { dataSource.close() }
    }
}
