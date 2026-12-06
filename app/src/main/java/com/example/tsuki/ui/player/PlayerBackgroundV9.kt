package com.example.tsuki.ui.player

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.collection.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import com.example.tsuki.ui.theme.PlayerBackdropPalette
import com.example.tsuki.ui.theme.PlayerPaletteSelector
import com.example.tsuki.ui.theme.advanceBackdropPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

private val legacyBlurCache = LruCache<String, ImageBitmap>(16)

private const val MESH_SHADER_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float4 uColor0;
uniform float4 uColor1;
uniform float4 uColor2;
uniform float4 uColor3;
uniform float4 uBase;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0));
    float aspect = uResolution.x / max(uResolution.y, 1.0);
    float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.5);

    float2 c0 = float2((0.28 + 0.18 * sin(uTime * 1.0 + 0.4) - 0.5) * aspect, 0.24 + 0.14 * cos(uTime * 0.8) - 0.5);
    float2 c1 = float2((0.74 + 0.16 * cos(uTime * 0.9 + 1.8) - 0.5) * aspect, 0.32 + 0.16 * sin(uTime * 1.1 + 0.7) - 0.5);
    float2 c2 = float2((0.34 + 0.20 * sin(uTime * 0.7 + 2.6) - 0.5) * aspect, 0.68 + 0.14 * cos(uTime * 1.0 + 1.4) - 0.5);
    float2 c3 = float2((0.72 + 0.16 * cos(uTime * 1.2 + 3.9) - 0.5) * aspect, 0.72 + 0.14 * sin(uTime * 0.8 + 2.2) - 0.5);

    float w0 = exp(-dot(p - c0, p - c0) * 3.1);
    float w1 = exp(-dot(p - c1, p - c1) * 3.4);
    float w2 = exp(-dot(p - c2, p - c2) * 3.0);
    float w3 = exp(-dot(p - c3, p - c3) * 3.2);

    float wSum = w0 + w1 + w2 + w3 + 0.22;
    float3 col = (uColor0.rgb * w0 + uColor1.rgb * w1 + uColor2.rgb * w2 + uColor3.rgb * w3 + uBase.rgb * 0.22) / wSum;
    float dither = (hash12(fragCoord) - 0.5) * (3.0 / 255.0);
    return half4(clamp(col + dither, 0.0, 1.0), 1.0);
}
"""

@Composable
fun CanvasVideoScrim(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.drawBehind {
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.60f),
                    0.24f to Color.Black.copy(alpha = 0.16f),
                    0.50f to Color.Black.copy(alpha = 0.10f),
                    0.78f to Color.Black.copy(alpha = 0.52f),
                    1.0f to Color.Black.copy(alpha = 0.82f)
                )
            )
        }
    )
}

@Composable
fun PlayerBackgroundV9(
    dominantColor: Color,
    modifier: Modifier = Modifier,
    accentColor: Color = dominantColor,
    backdropPalette: PlayerBackdropPalette = PlayerBackdropPalette(
        dominantColor,
        accentColor,
        dominantColor,
        dominantColor
    ),
    artworkUrl: String? = null,
    style: PlayerBackgroundStyle = PlayerBackgroundStyle.MESH,
    isPlaying: Boolean = true,
    intensity: PlayerBackdropIntensity = PlayerBackdropIntensity.NORMAL,
    motionEnabled: Boolean = true,
    isDark: Boolean? = null
) {
    val context = LocalContext.current
    val dark = isDark ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val surface = MaterialTheme.colorScheme.surface
    val effectiveStyle = style

    val systemMotionEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        }.getOrDefault(true)
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycleOwner, isPlaying, effectiveStyle, motionEnabled, systemMotionEnabled) {
        if (!isPlaying || !motionEnabled || !systemMotionEnabled || (effectiveStyle != PlayerBackgroundStyle.MESH && effectiveStyle != PlayerBackgroundStyle.BLUR)) {
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        phase = advanceBackdropPhase(phase, frameNanos - lastNanos, true)
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    val tuned = remember(backdropPalette, dark, intensity) {
        PlayerPaletteSelector.tuneForBackdrop(backdropPalette, dark, intensity)
    }
    val c0 by animateColorAsState(tuned.primary, tween(750), label = "backdropC0")
    val c1 by animateColorAsState(tuned.secondary, tween(750), label = "backdropC1")
    val c2 by animateColorAsState(tuned.tertiary, tween(750), label = "backdropC2")
    val c3 by animateColorAsState(tuned.quaternary, tween(750), label = "backdropC3")
    val baseTone by animateColorAsState(
        targetValue = if (dark) lerp(tuned.quaternary, Color(0xFF0A0A0E), 0.55f) else lerp(tuned.quaternary, surface, 0.55f),
        animationSpec = tween(750),
        label = "backdropBase"
    )

    when (effectiveStyle) {
        PlayerBackgroundStyle.AMOLED -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(if (dark) Color.Black else surface)
            )
        }

        PlayerBackgroundStyle.GRADIENT -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawGradientBackdrop(c0, c1, c2, c3, surface, dark)
                        drawContrastScrim(surface, dark)
                    }
            )
        }

        PlayerBackgroundStyle.MESH -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AgslMeshBackdrop(
                    c0 = c0,
                    c1 = c1,
                    c2 = c2,
                    c3 = c3,
                    baseTone = baseTone,
                    surface = surface,
                    dark = dark,
                    phaseProvider = { phase },
                    modifier = modifier
                )
            } else {
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawCanvasMeshBackdrop(c0, c1, c2, c3, baseTone, phase, dark)
                            drawContrastScrim(surface, dark)
                        }
                )
            }
        }

        PlayerBackgroundStyle.BLUR -> {
            BlurredArtworkBackdrop(
                artworkUrl = artworkUrl,
                c0 = c0,
                c1 = c1,
                c2 = c2,
                c3 = c3,
                surface = surface,
                dark = dark,
                phaseProvider = { phase },
                modifier = modifier
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslMeshBackdrop(
    c0: Color,
    c1: Color,
    c2: Color,
    c3: Color,
    baseTone: Color,
    surface: Color,
    dark: Boolean,
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val shader = remember { RuntimeShader(MESH_SHADER_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                shader.setFloatUniform("uResolution", size.width, size.height)
                shader.setFloatUniform("uTime", phaseProvider())
                shader.setFloatUniform("uColor0", c0.red, c0.green, c0.blue, 1f)
                shader.setFloatUniform("uColor1", c1.red, c1.green, c1.blue, 1f)
                shader.setFloatUniform("uColor2", c2.red, c2.green, c2.blue, 1f)
                shader.setFloatUniform("uColor3", c3.red, c3.green, c3.blue, 1f)
                shader.setFloatUniform("uBase", baseTone.red, baseTone.green, baseTone.blue, 1f)
                drawRect(brush = brush)
                drawContrastScrim(surface, dark)
            }
    )
}

@Composable
private fun BlurredArtworkBackdrop(
    artworkUrl: String?,
    c0: Color,
    c1: Color,
    c2: Color,
    c3: Color,
    surface: Color,
    dark: Boolean,
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawGradientBackdrop(c0, c1, c2, c3, surface, dark)
                }
        )

        if (!artworkUrl.isNullOrBlank()) {
            val dataSaverActive by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
            val bgUrl = remember(artworkUrl, dataSaverActive) {
                if (dataSaverActive) {
                    com.example.tsuki.ui.components.optimizeAvatarThumbnail(artworkUrl) ?: artworkUrl
                } else {
                    com.example.tsuki.ui.components.optimizeListThumbnail(artworkUrl) ?: artworkUrl
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val request = remember(bgUrl, context) {
                    ImageRequest.Builder(context)
                        .data(bgUrl)
                        .diskCacheKey(bgUrl)
                        .size(160, 160)
                        .crossfade(500)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val t = phaseProvider()
                            scaleX = 1.38f + 0.04f * sin(t)
                            scaleY = 1.38f + 0.04f * cos(t)
                            translationX = size.width * 0.03f * sin(t * 0.9f)
                            translationY = size.height * 0.025f * cos(t * 0.8f)
                        }
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(56.dp, BlurredEdgeTreatment.Rectangle)
                    )
                }
            } else {
                var blurredBitmap by remember(bgUrl) { mutableStateOf(legacyBlurCache.get(bgUrl)) }
                LaunchedEffect(bgUrl) {
                    val cached = legacyBlurCache.get(bgUrl)
                    if (cached != null) {
                        blurredBitmap = cached
                        return@LaunchedEffect
                    }
                    val computed = withContext(Dispatchers.Default) {
                        val loader = SingletonImageLoader.get(context)
                        val request = ImageRequest.Builder(context)
                            .data(bgUrl)
                            .diskCacheKey(bgUrl)
                            .size(48, 48)
                            .allowHardware(false)
                            .build()
                        val result = withContext(Dispatchers.IO) { loader.execute(request) }
                        if (result is SuccessResult) {
                            val raw = when (val img = result.image) {
                                is BitmapImage -> img.bitmap
                                is coil3.DrawableImage -> (img.drawable as? BitmapDrawable)?.bitmap
                                    ?: runCatching { img.drawable.toBitmap() }.getOrNull()
                                else -> null
                            }
                            raw?.let { fastBoxBlur(it, radius = 4)?.asImageBitmap() }
                        } else null
                    }
                    if (computed != null) {
                        legacyBlurCache.put(bgUrl, computed)
                        blurredBitmap = computed
                    }
                }

                Crossfade(
                    targetState = blurredBitmap,
                    animationSpec = tween(500),
                    label = "legacyBlurCrossfade"
                ) { bmp ->
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val t = phaseProvider()
                                    scaleX = 1.35f + 0.04f * sin(t)
                                    scaleY = 1.35f + 0.04f * cos(t)
                                    translationX = size.width * 0.03f * sin(t * 0.9f)
                                    translationY = size.height * 0.025f * cos(t * 0.8f)
                                }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(color = c0.copy(alpha = if (dark) 0.14f else 0.12f))
                    if (dark) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.48f),
                                0.45f to Color.Black.copy(alpha = 0.18f),
                                0.78f to Color.Black.copy(alpha = 0.56f),
                                1.0f to Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    } else {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to surface.copy(alpha = 0.58f),
                                0.45f to surface.copy(alpha = 0.34f),
                                0.78f to surface.copy(alpha = 0.64f),
                                1.0f to surface.copy(alpha = 0.80f)
                            )
                        )
                    }
                }
        )
    }
}

private fun DrawScope.drawGradientBackdrop(
    c0: Color,
    c1: Color,
    c2: Color,
    c3: Color,
    surface: Color,
    dark: Boolean
) {
    val mid1 = lerp(c1, surface, if (dark) 0.35f else 0.25f)
    val mid2 = lerp(c3, surface, if (dark) 0.72f else 0.55f)
    drawRect(
        brush = Brush.verticalGradient(
            0.0f to c0,
            0.38f to mid1,
            0.76f to mid2,
            1.0f to surface
        )
    )
    val r1 = size.maxDimension * 0.65f
    val p1 = Offset(size.width * 0.55f, size.height * 0.22f)
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to c2.copy(alpha = if (dark) 0.38f else 0.22f),
            0.6f to c2.copy(alpha = if (dark) 0.10f else 0.06f),
            1.0f to Color.Transparent,
            center = p1,
            radius = r1
        ),
        radius = r1,
        center = p1
    )
    val r2 = size.minDimension * 0.80f
    val p2 = Offset(size.width * 0.18f, size.height * 0.46f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                c1.copy(alpha = if (dark) 0.32f else 0.18f),
                Color.Transparent
            ),
            center = p2,
            radius = r2
        ),
        radius = r2,
        center = p2
    )
    val r3 = size.minDimension * 0.72f
    val p3 = Offset(size.width * 0.82f, size.height * 0.64f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                c0.copy(alpha = if (dark) 0.24f else 0.14f),
                Color.Transparent
            ),
            center = p3,
            radius = r3
        ),
        radius = r3,
        center = p3
    )
}

private fun DrawScope.drawCanvasMeshBackdrop(
    c0: Color,
    c1: Color,
    c2: Color,
    c3: Color,
    baseTone: Color,
    phase: Float,
    dark: Boolean
) {
    drawRect(color = baseTone)
    val alphaMain = if (dark) 0.62f else 0.44f
    val maxDim = size.maxDimension
    drawMeshBlob(c0, Offset(size.width * (0.28f + 0.18f * sin(phase + 0.4f)), size.height * (0.24f + 0.14f * cos(phase * 0.8f))), maxDim * 0.68f, alphaMain)
    drawMeshBlob(c1, Offset(size.width * (0.74f + 0.16f * cos(phase * 0.9f + 1.8f)), size.height * (0.32f + 0.16f * sin(phase * 1.1f + 0.7f))), maxDim * 0.64f, alphaMain)
    drawMeshBlob(c2, Offset(size.width * (0.34f + 0.20f * sin(phase * 0.7f + 2.6f)), size.height * (0.68f + 0.14f * cos(phase + 1.4f))), maxDim * 0.70f, alphaMain)
    drawMeshBlob(c3, Offset(size.width * (0.72f + 0.16f * cos(phase * 1.2f + 3.9f)), size.height * (0.72f + 0.14f * sin(phase * 0.8f + 2.2f))), maxDim * 0.66f, alphaMain)
}

private fun DrawScope.drawMeshBlob(
    color: Color,
    center: Offset,
    radius: Float,
    alphaMain: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to color.copy(alpha = alphaMain),
            0.52f to color.copy(alpha = alphaMain * 0.42f),
            1.0f to Color.Transparent,
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

private fun DrawScope.drawContrastScrim(surface: Color, dark: Boolean) {
    val topAlpha = if (dark) 0.28f else 0.16f
    val bottomAlpha = if (dark) 0.70f else 0.56f
    drawRect(
        brush = Brush.verticalGradient(
            0.0f to surface.copy(alpha = topAlpha),
            0.22f to Color.Transparent,
            0.55f to Color.Transparent,
            1.0f to surface.copy(alpha = bottomAlpha)
        )
    )
}

private fun fastBoxBlur(source: Bitmap, radius: Int): Bitmap? {
    if (radius < 1 || source.width < 2 || source.height < 2) return null
    val mutable = runCatching {
        source.copy(Bitmap.Config.ARGB_8888, true)
    }.getOrNull() ?: return null
    val w = mutable.width
    val h = mutable.height
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    mutable.getPixels(pixels, 0, w, 0, 0, w, h)
    val div = radius * 2 + 1

    repeat(2) {
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                for (dx in -radius..radius) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val c = pixels[rowOffset + sx]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                temp[rowOffset + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val c = temp[sy * w + x]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                pixels[y * w + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
    }
    mutable.setPixels(pixels, 0, w, 0, 0, w, h)
    return mutable
}
