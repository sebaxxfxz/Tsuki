package com.example.tsuki.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.example.tsuki.R

internal object UpdateBanner {
    private const val WIDTH = 1200
    private const val HEIGHT = 600
    private const val MARGIN = 72f
    private const val TEXT_WIDTH = 640f

    private class Palette(val background: Int, val shape: Int, val onShape: Int, val accent: Int, val text: Int)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun render(context: Context, version: String, highlights: List<String>): Bitmap {
        val palette = palette(context)
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        canvas.drawColor(palette.background)

        canvas.drawShape(MaterialShapes.Cookie9Sided, RectF(740f, 80f, 1180f, 520f), palette.shape)
        canvas.drawShape(MaterialShapes.SoftBurst, RectF(1040f, 40f, 1160f, 160f), palette.accent)
        ContextCompat.getDrawable(context, R.drawable.ic_tsuki_kanji)?.mutate()?.apply {
            setTint(palette.onShape)
            setBounds(860, 200, 1060, 400)
            draw(canvas)
        }

        val label = textPaint(palette.text, 40f, Typeface.create("sans-serif-medium", Typeface.NORMAL))
        val title = textPaint(palette.text, 128f, Typeface.create("sans-serif", Typeface.BOLD))
        val body = textPaint(palette.text, 38f, Typeface.create("sans-serif", Typeface.NORMAL))
        val lines = highlights.take(3)
        var y = if (lines.isEmpty()) 260f else 150f
        canvas.drawLine(context.getString(R.string.upd_notif_label), y, label)
        val versionText = "v$version"
        title.textSize *= (TEXT_WIDTH / title.measureText(versionText)).coerceAtMost(1f)
        y += 130f
        canvas.drawLine(versionText, y, title)
        y += 88f
        lines.forEach { line ->
            canvas.drawLine("•  $line", y, body)
            y += 58f
        }
        return bitmap
    }

    private fun textPaint(tint: Int, size: Float, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        textSize = size
        typeface = face
    }

    private fun Canvas.drawLine(text: String, y: Float, paint: TextPaint) {
        val shown = TextUtils.ellipsize(text, paint, TEXT_WIDTH, TextUtils.TruncateAt.END)
        drawText(shown, 0, shown.length, MARGIN, y, paint)
    }

    private fun Canvas.drawShape(polygon: RoundedPolygon, target: RectF, tint: Int) {
        val path: Path = polygon.toPath()
        val source = RectF().also { path.computeBounds(it, true) }
        path.transform(Matrix().apply { setRectToRect(source, target, Matrix.ScaleToFit.CENTER) })
        drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint })
    }

    private fun palette(context: Context): Palette {
        val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return if (dark) {
                Palette(0xFF381E72.toInt(), 0xFFD0BCFF.toInt(), 0xFF381E72.toInt(), 0xFFEFB8C8.toInt(), 0xFFEADDFF.toInt())
            } else {
                Palette(0xFFEADDFF.toInt(), 0xFF6750A4.toInt(), 0xFFFFFFFF.toInt(), 0xFF7D5260.toInt(), 0xFF21005D.toInt())
            }
        }
        fun tone(id: Int) = ContextCompat.getColor(context, id)
        return if (dark) {
            Palette(
                tone(android.R.color.system_accent1_800), tone(android.R.color.system_accent1_200),
                tone(android.R.color.system_accent1_800), tone(android.R.color.system_accent3_200),
                tone(android.R.color.system_accent1_100)
            )
        } else {
            Palette(
                tone(android.R.color.system_accent1_100), tone(android.R.color.system_accent1_600),
                tone(android.R.color.system_accent1_0), tone(android.R.color.system_accent3_600),
                tone(android.R.color.system_accent1_900)
            )
        }
    }
}
