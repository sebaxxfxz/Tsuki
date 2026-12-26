package com.example.tsuki.ui.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.upgradeImageUrl
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class TSukiWidgetState(
    val mediaId: String = "",
    val title: String = "",
    val artist: String = "",
    val artworkUrl: String = "",
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = 0,
    val isFavorite: Boolean = false,
    val hasTrack: Boolean = false
)

data class GlanceSnapshot(
    val state: TSukiWidgetState,
    val palette: WidgetPalette,
    val disc: Bitmap,
    val expressiveArt: Bitmap,
    val cover: Bitmap?
)

object TSukiWidgetManager {
    private const val PREFS_NAME = "tsuki_widget_v2_state"
    private const val KEY_MEDIA_ID = "media_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ARTWORK_URL = "artwork_url"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_SHUFFLE = "shuffle"
    private const val KEY_REPEAT = "repeat"
    private const val KEY_FAVORITE = "favorite"
    private const val KEY_HAS_TRACK = "has_track"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updateMutex = Mutex()
    private val sourceCache = LruCache<String, Bitmap>(16)
    private val renderedCache = LruCache<String, Bitmap>(32)
    private val paletteCache = LruCache<String, WidgetPalette>(24)

    @Volatile
    private var lastState: TSukiWidgetState? = null

    private val _glanceSnapshot = MutableStateFlow<GlanceSnapshot?>(null)
    val glanceSnapshot: StateFlow<GlanceSnapshot?> = _glanceSnapshot.asStateFlow()

    suspend fun ensureGlanceSnapshot(context: Context) {
        if (_glanceSnapshot.value != null) return
        withContext(Dispatchers.IO) {
            val saved = loadSavedState(context.applicationContext)
            val art = if (saved.hasTrack) getCachedSourceBitmap(context.applicationContext, saved.mediaId) else null
            _glanceSnapshot.value = buildGlanceSnapshot(saved, art, getPaletteForState(saved, art))
        }
    }

    private fun buildGlanceSnapshot(
        state: TSukiWidgetState,
        sourceArt: Bitmap?,
        palette: WidgetPalette
    ): GlanceSnapshot {
        val key = if (state.hasTrack && sourceArt != null) "${state.mediaId}_vin_disc_v3" else "_idle_vin_disc_v3"
        val disc = getOrRender(key) {
            TSukiWidgetArtRenderer.renderVinylDisc(if (state.hasTrack) sourceArt else null, 360, palette.accentButton)
        }
        val expressiveArt = if (state.hasTrack && sourceArt != null) {
            getOrRender("${state.mediaId}_expr_${state.isPlaying}_v1") {
                TSukiWidgetArtRenderer.renderExpressiveArtwork(sourceArt, 320, state.isPlaying)
            }
        } else {
            getOrRender("_idle_expr_v1") {
                TSukiWidgetArtRenderer.renderPlaceholderExpressive(320, palette.primaryGlow, palette.accentButton)
            }
        }
        return GlanceSnapshot(state, palette, disc, expressiveArt, sourceArt.takeIf { state.hasTrack })
    }

    private fun updateGlanceWidgets(
        context: Context,
        state: TSukiWidgetState,
        sourceArt: Bitmap?,
        palette: WidgetPalette
    ) {
        _glanceSnapshot.value = buildGlanceSnapshot(state, sourceArt, palette)
        scope.launch {
            playerWidgets().forEach { widget -> runCatching { widget.updateAll(context) } }
        }
    }

    private fun playerWidgets(): List<GlanceAppWidget> = listOf(
        CapsuleGlanceWidget(),
        SpotlightGlanceWidget(),
        NowPlayingGlanceWidget(),
        VinylGlanceWidget(),
        TurntableGlanceWidget(),
        ExpressivePlayerGlanceWidget(),
        ListeningInsightsGlanceWidget()
    )

    private fun providerClasses(): List<Class<*>> = listOf(
        TSukiCapsuleWidgetReceiver::class.java,
        TSukiSpotlightWidgetReceiver::class.java,
        TSukiNowPlayingWidgetReceiver::class.java,
        TSukiVinylWidgetReceiver::class.java,
        TurntableGlanceWidgetReceiver::class.java,
        ExpressivePlayerGlanceWidgetReceiver::class.java,
        ListeningInsightsGlanceWidgetReceiver::class.java
    )

    fun hasAnyActiveWidgets(context: Context): Boolean {
        val awm = AppWidgetManager.getInstance(context)
        return providerClasses().any { cls ->
            runCatching { awm.getAppWidgetIds(ComponentName(context, cls)).isNotEmpty() }.getOrDefault(false)
        }
    }

    fun renderFromSavedState(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        val saved = loadSavedState(appContext)
        val bmp = if (saved.hasTrack && saved.mediaId.isNotBlank()) {
            getCachedSourceBitmap(appContext, saved.mediaId)
        } else null
        renderAllActiveWidgets(appContext, saved, bmp)
    }

    suspend fun pushCurrentState(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        runCatching {
            val controller = com.example.tsuki.di.koinGet<PlayerController>()
            val s = controller.uiState.value
            val track = s.currentTrack
            val mediaId = track?.let { it.videoId ?: it.id }.orEmpty()
            val fav = if (mediaId.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching { com.example.tsuki.di.koinGet<FavoritesManager>().isFavorite(mediaId) }.getOrDefault(false)
                }
            } else false
            onPlaybackStateChanged(
                context = appContext,
                title = track?.title.orEmpty(),
                artist = track?.artist.orEmpty(),
                artworkUrl = track?.artworkUrl.orEmpty(),
                mediaId = mediaId,
                isPlaying = s.isPlaying,
                shuffle = s.shuffleEnabled,
                repeatMode = s.repeatMode,
                isFavorite = fav,
                hasTrack = track != null,
                force = true
            )
        }
    }

    suspend fun onPlaybackStateChanged(
        context: Context,
        title: String,
        artist: String,
        artworkUrl: String,
        mediaId: String,
        isPlaying: Boolean,
        shuffle: Boolean,
        repeatMode: Int,
        isFavorite: Boolean,
        hasTrack: Boolean,
        force: Boolean = false
    ) {
        val appContext = context.applicationContext
        val hasActive = withContext(Dispatchers.IO) { hasAnyActiveWidgets(appContext) }
        if (!hasActive) return

        var finalState = TSukiWidgetState(
            mediaId = mediaId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            isPlaying = isPlaying,
            shuffle = shuffle,
            repeatMode = repeatMode,
            isFavorite = isFavorite,
            hasTrack = hasTrack
        )

        if (!finalState.hasTrack) {
            val recent = withContext(Dispatchers.IO) {
                runCatching { com.example.tsuki.di.koinGet<WatchHistoryManager>().getRecentTracks(1).firstOrNull() }.getOrNull()
            }
            if (recent != null) {
                val rId = recent.videoId ?: recent.id
                val rFav = withContext(Dispatchers.IO) {
                    runCatching { com.example.tsuki.di.koinGet<FavoritesManager>().isFavorite(rId) }.getOrDefault(false)
                }
                finalState = finalState.copy(
                    mediaId = rId,
                    title = recent.title,
                    artist = recent.artist,
                    artworkUrl = recent.artworkUrl.orEmpty(),
                    isFavorite = rFav,
                    hasTrack = true
                )
            }
        }

        if (!force && lastState == finalState) return
        lastState = finalState
        saveState(appContext, finalState)

        val cachedBmp = withContext(Dispatchers.IO) {
            if (finalState.hasTrack && finalState.mediaId.isNotBlank()) {
                getCachedSourceBitmap(appContext, finalState.mediaId)
            } else null
        }

        updateMutex.withLock {
            withContext(Dispatchers.IO) {
                renderAllActiveWidgets(appContext, finalState, cachedBmp)
            }
        }

        if (finalState.hasTrack && finalState.artworkUrl.isNotBlank() && cachedBmp == null) {
            val targetMediaId = finalState.mediaId
            val targetArtUrl = finalState.artworkUrl
            scope.launch {
                val downloaded = fetchAndCacheArtwork(appContext, targetMediaId, targetArtUrl)
                if (downloaded != null && lastState?.mediaId == targetMediaId) {
                    updateMutex.withLock {
                        lastState?.let { latest ->
                            renderAllActiveWidgets(appContext, latest, downloaded)
                        }
                    }
                }
            }
        }
    }

    fun cacheArtworkData(context: Context, mediaId: String, data: ByteArray) {
        if (mediaId.isBlank() || data.isEmpty()) return
        val appContext = context.applicationContext
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            val sample = calculateSample(bounds.outWidth, bounds.outHeight, 512)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return
            sourceCache.put(mediaId, bmp)
            scope.launch {
                val dir = File(appContext.cacheDir, "tsuki_widget_v3")
                if (!dir.exists()) dir.mkdirs()
                File(dir, "${mediaId.hashCode()}.jpg").outputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
        }
    }

    private fun getPaletteForState(state: TSukiWidgetState, sourceArt: Bitmap?): WidgetPalette {
        if (!state.hasTrack || sourceArt == null || sourceArt.isRecycled) {
            return TSukiWidgetArtRenderer.extractPalette(null)
        }
        val key = state.mediaId.ifBlank { "_anon" }
        paletteCache.get(key)?.let { return it }
        return TSukiWidgetArtRenderer.extractPalette(sourceArt).also { paletteCache.put(key, it) }
    }

    private fun renderAllActiveWidgets(
        context: Context,
        state: TSukiWidgetState,
        sourceArt: Bitmap?
    ) {
        updateGlanceWidgets(context, state, sourceArt, getPaletteForState(state, sourceArt))
    }

    private inline fun getOrRender(key: String, creator: () -> Bitmap): Bitmap {
        renderedCache.get(key)?.let { if (!it.isRecycled) return it }
        return creator().also { renderedCache.put(key, it) }
    }

    private fun getCachedSourceBitmap(context: Context, mediaId: String): Bitmap? {
        if (mediaId.isBlank()) return null
        sourceCache.get(mediaId)?.let { if (!it.isRecycled) return it }
        return runCatching {
            val file = File(File(context.cacheDir, "tsuki_widget_v3"), "${mediaId.hashCode()}.jpg")
            if (file.exists() && file.length() > 0L) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val sample = calculateSample(bounds.outWidth, bounds.outHeight, 512)
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, opts)?.also { sourceCache.put(mediaId, it) }
            } else null
        }.getOrNull()
    }

    private suspend fun fetchAndCacheArtwork(context: Context, mediaId: String, url: String): Bitmap? {
        return withContext(Dispatchers.IO) {
            runCatching {
                getCachedSourceBitmap(context, mediaId)?.let { return@runCatching it }
                val isSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
                val targetSize = if (isSaver) com.example.tsuki.ui.components.LIST_ARTWORK_PX else 512
                val resolvedUrl = if (isSaver) {
                    com.example.tsuki.ui.components.optimizeListThumbnail(url) ?: url
                } else {
                    upgradeImageUrl(url) ?: url
                }
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(resolvedUrl)
                    .diskCacheKey(resolvedUrl)
                    .size(targetSize, targetSize)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(req)
                if (result is SuccessResult) {
                    val bmp = when (val img = result.image) {
                        is BitmapImage -> img.bitmap
                        is coil3.DrawableImage -> (img.drawable as? BitmapDrawable)?.bitmap
                            ?: runCatching { img.drawable.toBitmap() }.getOrNull()
                        else -> null
                    }
                    if (bmp != null) {
                        sourceCache.put(mediaId, bmp)
                        val dir = File(context.cacheDir, "tsuki_widget_v3")
                        if (!dir.exists()) dir.mkdirs()
                        File(dir, "${mediaId.hashCode()}.jpg").outputStream().use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        return@runCatching bmp
                    }
                }
                null
            }.getOrNull()
        }
    }

    private fun saveState(context: Context, state: TSukiWidgetState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_MEDIA_ID, state.mediaId)
            .putString(KEY_TITLE, state.title)
            .putString(KEY_ARTIST, state.artist)
            .putString(KEY_ARTWORK_URL, state.artworkUrl)
            .putBoolean(KEY_IS_PLAYING, state.isPlaying)
            .putBoolean(KEY_SHUFFLE, state.shuffle)
            .putInt(KEY_REPEAT, state.repeatMode)
            .putBoolean(KEY_FAVORITE, state.isFavorite)
            .putBoolean(KEY_HAS_TRACK, state.hasTrack)
            .apply()
    }

    private fun loadSavedState(context: Context): TSukiWidgetState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return TSukiWidgetState(
            mediaId = prefs.getString(KEY_MEDIA_ID, "").orEmpty(),
            title = prefs.getString(KEY_TITLE, "").orEmpty(),
            artist = prefs.getString(KEY_ARTIST, "").orEmpty(),
            artworkUrl = prefs.getString(KEY_ARTWORK_URL, "").orEmpty(),
            isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
            shuffle = prefs.getBoolean(KEY_SHUFFLE, false),
            repeatMode = prefs.getInt(KEY_REPEAT, 0),
            isFavorite = prefs.getBoolean(KEY_FAVORITE, false),
            hasTrack = prefs.getBoolean(KEY_HAS_TRACK, false)
        )
    }

    private fun calculateSample(w: Int, h: Int, target: Int): Int {
        if (w <= 0 || h <= 0) return 1
        val maxSide = maxOf(w, h)
        var sample = 1
        while (maxSide / (sample * 2) >= target) sample *= 2
        return sample
    }
}
