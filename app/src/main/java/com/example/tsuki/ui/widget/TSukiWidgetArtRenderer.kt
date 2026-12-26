package com.example.tsuki.ui.widget

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class WidgetPalette(
    val baseDark: Int,
    val primaryGlow: Int,
    val secondaryGlow: Int,
    val accentButton: Int,
    val onAccentButton: Int,
    val accentText: Int
)

object TSukiWidgetArtRenderer {

    private val defaultPalette = WidgetPalette(
        baseDark = 0xFF12131B.toInt(),
        primaryGlow = 0xFF3B2C68.toInt(),
        secondaryGlow = 0xFF1E2A4A.toInt(),
        accentButton = 0xFFC7A6FF.toInt(),
        onAccentButton = 0xFF0E0D16.toInt(),
        accentText = 0xFFE2D1FF.toInt()
    )

    fun extractPalette(source: Bitmap?): WidgetPalette {
        if (source == null || source.isRecycled) return defaultPalette
        return runCatching {
            val palette = Palette.from(source).maximumColorCount(16).generate()
            val vibrant = palette.vibrantSwatch?.rgb
            val lightVibrant = palette.lightVibrantSwatch?.rgb
            val darkVibrant = palette.darkVibrantSwatch?.rgb
            val dominant = palette.dominantSwatch?.rgb
            val muted = palette.mutedSwatch?.rgb
            val darkMuted = palette.darkMutedSwatch?.rgb

            val baseSeed = darkMuted ?: darkVibrant ?: dominant ?: 0xFF1B1C28.toInt()
            val baseDark = ColorUtils.blendARGB(baseSeed, 0xFF0C0D12.toInt(), 0.72f)
            val primaryGlow = ColorUtils.blendARGB(
                vibrant ?: dominant ?: muted ?: defaultPalette.primaryGlow,
                0xFF101118.toInt(),
                0.22f
            )
            val secondaryGlow = darkVibrant ?: muted ?: dominant ?: defaultPalette.secondaryGlow

            val rawAccent = lightVibrant ?: vibrant ?: dominant ?: defaultPalette.accentButton
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(rawAccent, hsl)
            val accentButton = if (hsl[2] < 0.48f) {
                ColorUtils.blendARGB(rawAccent, 0xFFFFFFFF.toInt(), 0.38f)
            } else {
                rawAccent
            }
            val onAccentButton = pickReadableOnAccent(accentButton)
            val accentText = ColorUtils.blendARGB(accentButton, 0xFFFFFFFF.toInt(), 0.38f)

            WidgetPalette(
                baseDark = baseDark,
                primaryGlow = primaryGlow,
                secondaryGlow = secondaryGlow,
                accentButton = accentButton,
                onAccentButton = onAccentButton,
                accentText = accentText
            )
        }.getOrDefault(defaultPalette)
    }

    fun nextRepeatMode(current: Int): Int {
        return when (current) {
            0 -> 2
            2 -> 1
            else -> 0
        }
    }

    fun pickReadableOnAccent(accentArgb: Int): Int {
        val r = linearizeChannel(((accentArgb ushr 16) and 0xFF) / 255.0)
        val g = linearizeChannel(((accentArgb ushr 8) and 0xFF) / 255.0)
        val b = linearizeChannel((accentArgb and 0xFF) / 255.0)
        val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return if (luminance > 0.45) 0xFF09090B.toInt() else 0xFFFFFFFF.toInt()
    }

    private fun linearizeChannel(c: Double): Double {
        return if (c < 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun renderRoundedSquare(source: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
        val cropped = centerCrop(source, sizePx, sizePx)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = 0x28FFFFFF
        }
        val inset = 0.75f
        canvas.drawRoundRect(
            RectF(inset, inset, sizePx - inset, sizePx - inset),
            radiusPx,
            radiusPx,
            borderPaint
        )
        return out
    }

    fun renderCircle(source: Bitmap, sizePx: Int): Bitmap {
        val cropped = centerCrop(source, sizePx, sizePx)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = sizePx / 2f
        canvas.drawCircle(r, r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x33FFFFFF
        }
        canvas.drawCircle(r, r, r - 1f, ringPaint)
        return out
    }

    fun renderExpressiveArtwork(source: Bitmap, sizePx: Int, isPlaying: Boolean): Bitmap {
        if (!isPlaying) return renderRoundedSquare(source, sizePx, sizePx * 0.22f)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawPath(scallopedPath(sizePx), paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(centerCrop(source, sizePx, sizePx), 0f, 0f, paint)
        return out
    }

    fun renderPlaceholderExpressive(sizePx: Int, bgColor: Int, fgColor: Int): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawPath(scallopedPath(sizePx), paint)
        paint.color = fgColor
        val s = sizePx.toFloat()
        canvas.drawCircle(s * 0.42f, s * 0.64f, s * 0.09f, paint)
        canvas.drawRect(s * 0.47f, s * 0.32f, s * 0.51f, s * 0.64f, paint)
        canvas.drawRoundRect(RectF(s * 0.47f, s * 0.30f, s * 0.65f, s * 0.40f), s * 0.03f, s * 0.03f, paint)
        return out
    }

    private fun scallopedPath(sizePx: Int): Path {
        val center = sizePx / 2f
        val maxRadius = center - 2f
        val path = Path()
        for (degree in 0 until 360) {
            val angle = degree * PI / 180.0
            val radius = maxRadius * (0.96 + 0.04 * cos(12 * angle))
            val x = (center + radius * cos(angle)).toFloat()
            val y = (center + radius * sin(angle)).toFloat()
            if (degree == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    fun renderVinylDisc(source: Bitmap?, sizePx: Int, accentColor: Int): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outerR = sizePx * 0.46f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                sizePx * 0.50f,
                intArrayOf(0x66000000, 0x26000000, 0x00000000),
                floatArrayOf(0.70f, 0.88f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, sizePx * 0.50f, shadowPaint)

        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF111217.toInt()
        }
        canvas.drawCircle(cx, cy, outerR, discPaint)

        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            shader = SweepGradient(
                cx,
                cy,
                intArrayOf(
                    0x00FFFFFF,
                    0x2AFFFFFF,
                    0x00FFFFFF,
                    0x22FFFFFF,
                    0x00FFFFFF
                ),
                floatArrayOf(0f, 0.16f, 0.44f, 0.72f, 1f)
            )
        }
        canvas.drawCircle(cx, cy, outerR, sheenPaint)

        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = 0x1FFFFFFF
        }
        val labelR = outerR * 0.50f
        var r = labelR + outerR * 0.055f
        while (r < outerR * 0.95f) {
            canvas.drawCircle(cx, cy, r, groovePaint)
            r += outerR * 0.052f
        }

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = ColorUtils.setAlphaComponent(accentColor, 0x66)
        }
        canvas.drawCircle(cx, cy, outerR, rimPaint)

        if (source != null) {
            val labelDiameter = (labelR * 2f).toInt().coerceAtLeast(24)
            val cropped = centerCrop(source, labelDiameter, labelDiameter)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(cropped, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    val m = Matrix()
                    m.setTranslate(cx - labelR, cy - labelR)
                    setLocalMatrix(m)
                }
            }
            canvas.drawCircle(cx, cy, labelR, labelPaint)
        } else {
            val fallbackLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
            }
            canvas.drawCircle(cx, cy, labelR, fallbackLabel)
        }

        val labelRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = 0x44FFFFFF
        }
        canvas.drawCircle(cx, cy, labelR, labelRing)

        val spindleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, outerR * 0.10f, spindleRing)

        val spindleHole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 17, 24)
        }
        canvas.drawCircle(cx, cy, outerR * 0.058f, spindleHole)

        return out
    }

    private fun centerCrop(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val scale = maxOf(targetW.toFloat() / srcW, targetH.toFloat() / srcH)
        val scaledW = (srcW * scale).toInt().coerceAtLeast(targetW)
        val scaledH = (srcH * scale).toInt().coerceAtLeast(targetH)
        val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
        val x = ((scaledW - targetW) / 2).coerceAtLeast(0)
        val y = ((scaledH - targetH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(scaled, x, y, targetW, targetH)
    }
}
