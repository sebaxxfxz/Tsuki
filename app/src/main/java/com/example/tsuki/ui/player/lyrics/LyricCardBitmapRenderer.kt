package com.example.tsuki.ui.player.lyrics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ThumbnailUtils
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withTranslation
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class LyricCardStyle { ALBUM_COLOR, OLED_DARK, LIGHT_M3 }

object LyricCardBitmapRenderer {
    private const val WIDTH = 1080
    private const val MIN_HEIGHT = 1080
    private const val MAX_HEIGHT = 1620
    private const val MARGIN = 80
    private const val ARTWORK_SIZE = 160
    private const val ARTWORK_RADIUS = 24f
    private const val SECTION_GAP = 72
    private const val FOOTER_HEIGHT = 40
    private const val CONTENT_WIDTH = WIDTH - MARGIN * 2
    private const val MAX_BODY_HEIGHT = MAX_HEIGHT - MARGIN * 2 - ARTWORK_SIZE - SECTION_GAP * 2 - FOOTER_HEIGHT

    private class Palette(val top: Int, val bottom: Int, val text: Int, val accent: Int, val border: Int?)

    suspend fun renderToPngFile(
        context: Context,
        lines: List<String>,
        title: String,
        artist: String,
        artworkUrl: String?,
        accentColorArgb: Int,
        style: LyricCardStyle
    ): File {
        val bitmap = renderBitmap(context, lines, title, artist, artworkUrl, accentColorArgb, style)
        return withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "shared_lyrics/tsuki_lyric.png")
            file.parentFile?.mkdirs()
            file.delete()
            val written = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!written) throw IOException("PNG compression failed")
            file
        }
    }

    suspend fun renderBitmap(
        context: Context,
        lines: List<String>,
        title: String,
        artist: String,
        artworkUrl: String?,
        accentColorArgb: Int,
        style: LyricCardStyle
    ): Bitmap = withContext(Dispatchers.Default) {
        val palette = paletteFor(style, ColorUtils.setAlphaComponent(accentColorArgb, 255))
        val artwork = loadArtwork(context, artworkUrl)
        val body = layoutBody(lines.joinToString("\n"), palette.text)
        val height = (MARGIN * 2 + ARTWORK_SIZE + SECTION_GAP * 2 + body.height + FOOTER_HEIGHT)
            .coerceIn(MIN_HEIGHT, MAX_HEIGHT)
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawBackground(canvas, palette, height)
        drawHeader(canvas, palette, artwork, title, artist)

        val bodyTop = MARGIN + ARTWORK_SIZE + SECTION_GAP
        val bodyBottom = height - MARGIN - FOOTER_HEIGHT - SECTION_GAP
        canvas.withTranslation(MARGIN.toFloat(), bodyTop + (bodyBottom - bodyTop - body.height) / 2f) {
            body.draw(this)
        }

        val footer = textPaint(32f, palette.accent, bold = true)
        canvas.drawText("TSuki", MARGIN.toFloat(), (height - MARGIN).toFloat(), footer)
        bitmap
    }

    private fun paletteFor(style: LyricCardStyle, accent: Int): Palette = when (style) {
        LyricCardStyle.ALBUM_COLOR -> {
            val top = ensureContrast(accent, Color.WHITE, Color.BLACK, 7.0)
            Palette(top, ColorUtils.blendARGB(top, Color.BLACK, 0.5f), Color.WHITE, Color.WHITE, null)
        }
        LyricCardStyle.OLED_DARK ->
            Palette(Color.BLACK, Color.BLACK, Color.WHITE, ensureContrast(accent, Color.BLACK, Color.WHITE, 4.5), 0xFF262626.toInt())
        LyricCardStyle.LIGHT_M3 -> {
            val background = 0xFFF7F5FA.toInt()
            Palette(background, background, 0xFF1A1822.toInt(), ensureContrast(accent, background, Color.BLACK, 4.5), null)
        }
    }

    private fun ensureContrast(color: Int, against: Int, towards: Int, minimum: Double): Int {
        var step = 0
        var result = color
        while (step < 10 && ColorUtils.calculateContrast(result, against) < minimum) {
            step++
            result = ColorUtils.blendARGB(color, towards, step / 10f)
        }
        return result
    }

    private suspend fun loadArtwork(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(ARTWORK_SIZE, ARTWORK_SIZE)
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        return ThumbnailUtils.extractThumbnail(result.image.toBitmap(), ARTWORK_SIZE, ARTWORK_SIZE)
    }

    private fun layoutBody(text: String, color: Int): StaticLayout {
        var size = 56f
        var layout = bodyLayout(text, size, color)
        while (layout.height > MAX_BODY_HEIGHT && size > 20f) {
            size -= 4f
            layout = bodyLayout(text, size, color)
        }
        return layout
    }

    private fun bodyLayout(text: String, size: Float, color: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, textPaint(size, color, bold = true), CONTENT_WIDTH)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.25f)
            .setIncludePad(false)
            .build()

    private fun drawBackground(canvas: Canvas, palette: Palette, height: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), palette.top, palette.bottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height.toFloat(), paint)
        palette.border?.let { border ->
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = border
            }
            canvas.drawRect(2f, 2f, WIDTH - 2f, height - 2f, stroke)
        }
    }

    private fun drawHeader(canvas: Canvas, palette: Palette, artwork: Bitmap?, title: String, artist: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (artwork != null) {
            paint.shader = BitmapShader(artwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        } else {
            paint.color = ColorUtils.setAlphaComponent(palette.accent, 64)
        }
        canvas.withTranslation(MARGIN.toFloat(), MARGIN.toFloat()) {
            drawRoundRect(0f, 0f, ARTWORK_SIZE.toFloat(), ARTWORK_SIZE.toFloat(), ARTWORK_RADIUS, ARTWORK_RADIUS, paint)
        }

        val textLeft = (MARGIN + ARTWORK_SIZE + 32).toFloat()
        val textWidth = WIDTH - MARGIN - textLeft
        val titlePaint = textPaint(44f, palette.text, bold = true)
        val artistPaint = textPaint(36f, ColorUtils.setAlphaComponent(palette.text, 204), bold = false)
        canvas.drawText(ellipsize(title, titlePaint, textWidth), textLeft, MARGIN + 72f, titlePaint)
        canvas.drawText(ellipsize(artist, artistPaint, textWidth), textLeft, MARGIN + 124f, artistPaint)
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Float): String =
        TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()

    private fun textPaint(size: Float, textColor: Int, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = textColor
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
}
