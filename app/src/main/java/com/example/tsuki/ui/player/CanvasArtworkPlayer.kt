@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.ui.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.min

enum class CanvasContentMode {
    CROP,
    FIT_PORTRAIT
}

private object CanvasMediaHttpClient {
    val instance: OkHttpClient by lazy {
        com.example.tsuki.network.SharedHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

private fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

private fun createSmootherBottomGradient(startPx: Float, endPx: Float): LinearGradient {
    val stops = 16
    val colors = IntArray(stops + 1) { i ->
        android.graphics.Color.argb(1f - smootherStep(i / stops.toFloat()), 0f, 0f, 0f)
    }
    val positions = FloatArray(stops + 1) { i -> i / stops.toFloat() }
    return LinearGradient(0f, startPx, 0f, endPx, colors, positions, Shader.TileMode.CLAMP)
}

private class FadingBottomFrameLayout(context: Context) : FrameLayout(context) {
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var fadeStartPx = 0f
    private var fadeEndPx = 0f
    private var activeFade = false

    fun setFadeRange(startPx: Float, endPx: Float, enabled: Boolean) {
        if (activeFade == enabled && fadeStartPx == startPx && fadeEndPx == endPx) return
        activeFade = enabled
        fadeStartPx = startPx
        fadeEndPx = endPx
        if (enabled && endPx > startPx) {
            maskPaint.shader = createSmootherBottomGradient(startPx, endPx)
        } else {
            maskPaint.shader = null
        }
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!activeFade || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || fadeEndPx <= fadeStartPx) {
            super.dispatchDraw(canvas)
            return
        }
        val save = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restoreToCount(save)
    }
}

private fun applyCanvasTransformAndFade(
    textureView: TextureView,
    container: FadingBottomFrameLayout?,
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int,
    pixelAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
    bottomFadeFraction: Float,
    adaptiveZoom: Float = 1f,
    adaptivePivotX: Float = 0.5f,
    adaptivePivotY: Float = 0f,
    adaptiveBottomFrac: Float = 1f
) {
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return

    val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
    val videoRatio = (videoWidth.toFloat() * pixelAspect.coerceAtLeast(0.1f)) / videoHeight.toFloat()
    val effectiveMode = if (contentMode == CanvasContentMode.FIT_PORTRAIT && videoRatio <= 0.62f) {
        CanvasContentMode.CROP
    } else {
        contentMode
    }

    var baseScaleX = 1f
    var baseScaleY = 1f
    val basePivotX = viewWidth / 2f
    val basePivotY: Float
    if (effectiveMode == CanvasContentMode.FIT_PORTRAIT) {
        basePivotY = if (alignPortraitTop) 0f else viewHeight / 2f
        if (videoRatio > viewRatio) {
            baseScaleY = viewRatio / videoRatio
        } else {
            baseScaleX = videoRatio / viewRatio
        }
    } else {
        basePivotY = viewHeight / 2f
        if (viewRatio > videoRatio) {
            baseScaleY = viewRatio / videoRatio
        } else {
            baseScaleX = videoRatio / viewRatio
        }
    }

    val matrix = Matrix()
    matrix.setScale(baseScaleX, baseScaleY, basePivotX, basePivotY)

    val naturalH = min(viewHeight.toFloat(), viewWidth.toFloat() / videoRatio)
    val zoom = if (effectiveMode == CanvasContentMode.FIT_PORTRAIT) adaptiveZoom.coerceIn(1f, 1.4f) else 1f
    val zoomPivotX = viewWidth * adaptivePivotX.coerceIn(0.15f, 0.85f)
    val zoomPivotY = if (alignPortraitTop) {
        naturalH * adaptivePivotY.coerceIn(0f, 0.35f)
    } else {
        viewHeight / 2f
    }
    if (zoom > 1.001f) {
        matrix.postScale(zoom, zoom, zoomPivotX, zoomPivotY)
    }
    textureView.setTransform(matrix)

    val fade = bottomFadeFraction.coerceIn(0f, 0.65f)
    if (fade > 0.01f) {
        val renderedBottom = if (effectiveMode == CanvasContentMode.FIT_PORTRAIT && alignPortraitTop) {
            val zoomedBottom = ((naturalH * adaptiveBottomFrac.coerceIn(0.65f, 1f)) - zoomPivotY) * zoom + zoomPivotY
            min(viewHeight.toFloat(), zoomedBottom.coerceAtLeast(naturalH * 0.65f))
        } else {
            viewHeight.toFloat()
        }
        val fadeStart = (renderedBottom * (1f - fade)).coerceAtLeast(0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val gradient = createSmootherBottomGradient(
                fadeStart,
                renderedBottom.coerceAtLeast(fadeStart + 1f)
            )
            textureView.setRenderEffect(
                android.graphics.RenderEffect.createBlendModeEffect(
                    android.graphics.RenderEffect.createOffsetEffect(0f, 0f),
                    android.graphics.RenderEffect.createShaderEffect(gradient),
                    android.graphics.BlendMode.DST_IN
                )
            )
            container?.setFadeRange(0f, 0f, false)
        } else {
            container?.setFadeRange(fadeStart, renderedBottom, true)
        }
    } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            textureView.setRenderEffect(null)
        }
        container?.setFadeRange(0f, 0f, false)
    }
}

internal fun shouldAllowCanvasPlayback(
    dataSaver: Boolean,
    isMetered: Boolean,
    isPowerSaveMode: Boolean
): Boolean = !dataSaver && !isMetered && !isPowerSaveMode

@Composable
fun CanvasArtworkPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    contentMode: CanvasContentMode = CanvasContentMode.CROP,
    alignPortraitTop: Boolean = false,
    bottomFadeFraction: Float = 0f,
    visible: Boolean = true,
    onVideoReadyChanged: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val dataSaver by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val isMetered = remember(context) {
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager)?.isActiveNetworkMetered == true
    }
    val isPowerSaveMode = remember(context) {
        (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
    }
    if (!shouldAllowCanvasPlayback(dataSaver, isMetered, isPowerSaveMode)) {
        val currentOnVideoReadyChanged by rememberUpdatedState(onVideoReadyChanged)
        LaunchedEffect(Unit) { currentOnVideoReadyChanged?.invoke(false) }
        return
    }

    val normalizedPrimary = primaryUrl?.trim().takeUnless { it.isNullOrEmpty() }
    val normalizedFallback = fallbackUrl?.trim().takeUnless { it.isNullOrEmpty() }
        ?.takeIf { it != normalizedPrimary }
    if (normalizedPrimary == null && normalizedFallback == null) return

    val lifecycleOwner = LocalLifecycleOwner.current

    var activeUrl by remember(normalizedPrimary, normalizedFallback) {
        mutableStateOf(normalizedPrimary ?: normalizedFallback)
    }
    var hasFailed by remember(normalizedPrimary, normalizedFallback) { mutableStateOf(false) }
    var videoReady by remember(activeUrl, normalizedPrimary, normalizedFallback) { mutableStateOf(false) }
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    var containerView by remember { mutableStateOf<FadingBottomFrameLayout?>(null) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var pixelAspect by remember { mutableFloatStateOf(1f) }

    val player = remember {
        val okHttpFactory = OkHttpDataSource.Factory(CanvasMediaHttpClient.instance)
        val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
        ExoPlayer.Builder(context)
            .setRenderersFactory(
                DefaultRenderersFactory(context).setEnableDecoderFallback(true)
            )
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setVolume(0f)
                repeatMode = Player.REPEAT_MODE_ONE
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
            }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    val currentOnVideoReadyChanged by rememberUpdatedState(onVideoReadyChanged)
    LaunchedEffect(videoReady, hasFailed) {
        currentOnVideoReadyChanged?.invoke(videoReady && !hasFailed)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnVideoReadyChanged?.invoke(false) }
    }

    val shouldShowSurface = visible && videoReady && !hasFailed
    val surfaceAlpha by animateFloatAsState(
        targetValue = if (shouldShowSurface) 1f else 0f,
        animationSpec = if (shouldShowSurface) tween(220) else snap(),
        label = "canvasSurfaceFade"
    )
    val effectiveSurfaceAlpha = if (shouldShowSurface) surfaceAlpha else 0f

    AndroidView(
        factory = { ctx ->
            val tv = TextureView(ctx).also { textureView = it }
            FadingBottomFrameLayout(ctx).apply {
                addView(
                    tv,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                containerView = this
            }
        },
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = effectiveSurfaceAlpha
            }
    )

    val currentVideoWidth by rememberUpdatedState(videoWidth)
    val currentVideoHeight by rememberUpdatedState(videoHeight)
    val currentPixelAspect by rememberUpdatedState(pixelAspect)
    val currentContentMode by rememberUpdatedState(contentMode)
    val currentAlignTop by rememberUpdatedState(alignPortraitTop)
    val currentBottomFade by rememberUpdatedState(bottomFadeFraction)

    var adaptiveFraming by remember(activeUrl, contentMode) {
        mutableStateOf(
            if (contentMode == CanvasContentMode.FIT_PORTRAIT) {
                CanvasFramingAnalyzer.getCached(activeUrl) ?: AdaptiveCanvasFraming()
            } else {
                AdaptiveCanvasFraming()
            }
        )
    }

    LaunchedEffect(activeUrl, videoReady, hasFailed, videoWidth, videoHeight, contentMode) {
        if (contentMode != CanvasContentMode.FIT_PORTRAIT || !videoReady || hasFailed) return@LaunchedEffect
        val url = activeUrl ?: return@LaunchedEffect
        val cached = CanvasFramingAnalyzer.getCached(url)
        if (cached != null) {
            adaptiveFraming = cached
            return@LaunchedEffect
        }
        if (videoWidth <= 0 || videoHeight <= 0) return@LaunchedEffect
        delay(120L)
        val tv = textureView ?: return@LaunchedEffect
        val bmp = runCatching { tv.getBitmap(64, 85) }.getOrNull() ?: return@LaunchedEffect
        val analyzed = try {
            val vRatio = (videoWidth.toFloat() * pixelAspect.coerceAtLeast(0.1f)) / videoHeight.toFloat()
            CanvasFramingAnalyzer.analyzeBitmap(bmp, vRatio)
        } finally {
            bmp.recycle()
        }
        CanvasFramingAnalyzer.putCached(url, analyzed)
        adaptiveFraming = analyzed
    }

    val animatedZoom by animateFloatAsState(
        targetValue = adaptiveFraming.zoom,
        animationSpec = tween(280),
        label = "adaptiveZoom"
    )
    val animatedPivotX by animateFloatAsState(
        targetValue = adaptiveFraming.pivotXFraction,
        animationSpec = tween(280),
        label = "adaptivePivotX"
    )
    val animatedPivotY by animateFloatAsState(
        targetValue = adaptiveFraming.pivotYFraction,
        animationSpec = tween(280),
        label = "adaptivePivotY"
    )
    val animatedBottomFrac by animateFloatAsState(
        targetValue = adaptiveFraming.effectiveBottomFraction,
        animationSpec = tween(280),
        label = "adaptiveBottomFrac"
    )

    val currentZoom by rememberUpdatedState(animatedZoom)
    val currentPivotX by rememberUpdatedState(animatedPivotX)
    val currentPivotY by rememberUpdatedState(animatedPivotY)
    val currentBottomFrac by rememberUpdatedState(animatedBottomFrac)

    LaunchedEffect(
        videoWidth,
        videoHeight,
        pixelAspect,
        contentMode,
        alignPortraitTop,
        bottomFadeFraction,
        animatedZoom,
        animatedPivotX,
        animatedPivotY,
        animatedBottomFrac,
        textureView
    ) {
        val tv = textureView ?: return@LaunchedEffect
        applyCanvasTransformAndFade(
            textureView = tv,
            container = containerView,
            viewWidth = tv.width,
            viewHeight = tv.height,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            pixelAspect = pixelAspect,
            contentMode = contentMode,
            alignPortraitTop = alignPortraitTop,
            bottomFadeFraction = bottomFadeFraction,
            adaptiveZoom = animatedZoom,
            adaptivePivotX = animatedPivotX,
            adaptivePivotY = animatedPivotY,
            adaptiveBottomFrac = animatedBottomFrac
        )
    }

    DisposableEffect(textureView, player) {
        val view = textureView
        if (view != null) {
            player.setVideoTextureView(view)
            val layoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                applyCanvasTransformAndFade(
                    textureView = view,
                    container = containerView,
                    viewWidth = v.width,
                    viewHeight = v.height,
                    videoWidth = currentVideoWidth,
                    videoHeight = currentVideoHeight,
                    pixelAspect = currentPixelAspect,
                    contentMode = currentContentMode,
                    alignPortraitTop = currentAlignTop,
                    bottomFadeFraction = currentBottomFade,
                    adaptiveZoom = currentZoom,
                    adaptivePivotX = currentPivotX,
                    adaptivePivotY = currentPivotY,
                    adaptiveBottomFrac = currentBottomFrac
                )
            }
            view.addOnLayoutChangeListener(layoutListener)
            onDispose {
                view.removeOnLayoutChangeListener(layoutListener)
                player.clearVideoTextureView(view)
            }
        } else {
            onDispose { }
        }
    }

    val currentActiveUrl by rememberUpdatedState(activeUrl)
    val currentFallback by rememberUpdatedState(normalizedFallback)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                videoReady = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    pixelAspect = videoSize.pixelWidthHeightRatio
                    textureView?.let { tv ->
                        applyCanvasTransformAndFade(
                            textureView = tv,
                            container = containerView,
                            viewWidth = tv.width,
                            viewHeight = tv.height,
                            videoWidth = videoSize.width,
                            videoHeight = videoSize.height,
                            pixelAspect = videoSize.pixelWidthHeightRatio,
                            contentMode = currentContentMode,
                            alignPortraitTop = currentAlignTop,
                            bottomFadeFraction = currentBottomFade,
                            adaptiveZoom = currentZoom,
                            adaptivePivotX = currentPivotX,
                            adaptivePivotY = currentPivotY,
                            adaptiveBottomFrac = currentBottomFrac
                        )
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val fallback = currentFallback
                if (currentActiveUrl != fallback && fallback != null) {
                    videoReady = false
                    activeUrl = fallback
                } else {
                    hasFailed = true
                    videoReady = false
                    player.stop()
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val currentIsPlaying by rememberUpdatedState(isPlaying)

    LaunchedEffect(player, activeUrl, hasFailed) {
        if (hasFailed) return@LaunchedEffect
        val url = activeUrl ?: return@LaunchedEffect
        val mime = when {
            url.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            url.contains(".mp4", ignoreCase = true) -> MimeTypes.VIDEO_MP4
            else -> MimeTypes.APPLICATION_M3U8
        }
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mime)
            .build()
        player.setMediaItem(mediaItem)
        player.prepare()
        if (currentIsPlaying) player.play()
    }

    LaunchedEffect(isPlaying, hasFailed) {
        if (hasFailed) return@LaunchedEffect
        if (isPlaying) {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        } else {
            player.pause()
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (!hasFailed && currentIsPlaying) player.play()
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    player.pause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(lifecycleOwner, player, isPlaying, hasFailed, activeUrl) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var stallAccumulator = 0L
            while (!hasFailed && currentIsPlaying) {
                delay(1000L)
                if (player.playbackState == Player.STATE_READY &&
                    player.isPlaying &&
                    player.currentPosition <= 0L
                ) {
                    stallAccumulator += 1000L
                    if (stallAccumulator >= 5000L) {
                        val fallback = currentFallback
                        if (currentActiveUrl != fallback && fallback != null) {
                            videoReady = false
                            activeUrl = fallback
                        } else {
                            hasFailed = true
                            videoReady = false
                        }
                        break
                    }
                } else {
                    stallAccumulator = 0L
                }
            }
        }
    }
}
