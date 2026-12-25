package com.example.tsuki.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ICON_VIEWPORT = 24f
private const val PART_STAGGER_MS = 70L

private fun svgPath(data: String): Path = PathParser().parsePathString(data).toPath()

private class NavIconParts {
    val homeRoof = svgPath("M12.67 3.6c-.38-.34-.96-.34-1.34 0l-8.36 7.53c-.34.3-.13.87.33.87H20.7c.46 0 .68-.57.33-.87z")
    val homeBody = svgPath("M5 11v8c0 .55.45 1 1 1h3c.55 0 1-.45 1-1v-5h4v5c0 .55.45 1 1 1h3c.55 0 1-.45 1-1v-8z")

    val noteStem = svgPath("M12 5v11.85h2V7h2c1.1 0 2-.9 2-2s-.9-2-2-2h-2c-1.1 0-2 .9-2 2z")
    val noteHead = svgPath("M12 13.55c-.94-.54-2.1-.75-3.33-.32-1.34.48-2.37 1.67-2.61 3.07-.46 2.74 1.86 5.08 4.59 4.65 1.96-.31 3.35-2.11 3.35-4.1z")

    val subsLineNear = svgPath("M19 8H5c-.55 0-1-.45-1-1s.45-1 1-1h14c.55 0 1 .45 1 1s-.45 1-1 1z")
    val subsLineFar = svgPath("M17 2H7c-.55 0-1 .45-1 1s.45 1 1 1h10c.55 0 1-.45 1-1s-.45-1-1-1z")
    val subsScreen = svgPath("M22 12v8c0 1.1-.9 2-2 2H4c-1.1 0-2-.9-2-2v-8c0-1.1.9-2 2-2h16c1.1 0 2 .9 2 2z")
    val subsPlay = svgPath("M15.19 15.56L10 12.73v6.53l5.19-2.82c.35-.19.35-.69 0-.88z")

    val libraryBack = svgPath("M3 6c-.55 0-1 .45-1 1v13c0 1.1.9 2 2 2h13c.55 0 1-.45 1-1s-.45-1-1-1H5c-.55 0-1-.45-1-1V7c0-.55-.45-1-1-1z")
    val libraryCard = svgPath("M20 2H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z")
    val libraryNote = svgPath("M17 7h-2v5.37c0 1.27-.9 2.44-2.16 2.6-1.69.23-3.11-1.25-2.8-2.95.2-1.1 1.18-1.95 2.3-2.02.63-.04 1.2.16 1.66.51V6c0-.55.45-1 1-1h2c.55 0 1 .45 1 1s-.45 1-1 1z")

    val waveNear = svgPath("M14 7.2a5 5 0 0 1 0 6.6")
    val waveFar = svgPath("M17.5 4.2a9.5 9.5 0 0 1 0 12.6")

    val gear = svgPath("M19.5 12c0-.23-.01-.45-.03-.68l1.86-1.41c.4-.3.51-.86.26-1.3l-1.87-3.23c-.25-.44-.79-.62-1.25-.42l-2.15.91c-.37-.26-.76-.49-1.17-.68l-.29-2.31C14.8 2.38 14.37 2 13.87 2h-3.73C9.63 2 9.2 2.38 9.14 2.88L8.85 5.19c-.41.19-.8.42-1.17.68L5.53 4.96c-.46-.2-1-.02-1.25.42L2.41 8.62c-.25.44-.14.99.26 1.3l1.86 1.41C4.51 11.55 4.5 11.77 4.5 12s.01.45.03.68l-1.86 1.41c-.4.3-.51.86-.26 1.3l1.87 3.23c.25.44.79.62 1.25.42l2.15-.91c.37.26.76.49 1.17.68l.29 2.31C9.2 21.62 9.63 22 10.13 22h3.73c.5 0 .93-.38.99-.88l.29-2.31c.41-.19.8-.42 1.17-.68l2.15.91c.46.2 1 .02 1.25-.42l1.87-3.23c.25-.44.14-.99-.26-1.3l-1.86-1.41C19.49 12.45 19.5 12.23 19.5 12z")
    val gearHole = svgPath("M12.04 15.5c-1.93 0-3.5-1.57-3.5-3.5s1.57-3.5 3.5-3.5 3.5 1.57 3.5 3.5S13.97 15.5 12.04 15.5z")

    private val matrix = Matrix()
    private val movedHole = Path()
    private val cutout = Path()

    fun cut(shape: Path, hole: Path, pivot: Offset, holeScale: Float = 1f, holeDy: Float = 0f): Path {
        matrix.reset()
        matrix.translate(pivot.x, pivot.y + holeDy)
        matrix.scale(holeScale, holeScale)
        matrix.translate(-pivot.x, -pivot.y)
        movedHole.reset()
        movedHole.addPath(hole)
        movedHole.transform(matrix)
        cutout.reset()
        cutout.fillType = PathFillType.EvenOdd
        cutout.addPath(shape)
        cutout.addPath(movedHole)
        return cutout
    }
}

private val animatedNavIcons by lazy {
    setOf(
        Icons.Rounded.Home,
        Icons.Rounded.MusicNote,
        Icons.Rounded.Subscriptions,
        Icons.Rounded.LibraryMusic,
        RecognizeMusicIcon,
        Icons.Rounded.Settings
    )
}

@Composable
internal fun NavAnimatedIcon(
    icon: ImageVector,
    selected: Boolean,
    replayKey: Int,
    reducedMotion: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    if (icon !in animatedNavIcons) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = modifier.size(24.dp))
        return
    }
    val parts = remember { NavIconParts() }
    val offsets = remember { List(3) { Animatable(0f) } }

    LaunchedEffect(selected, replayKey, reducedMotion) {
        offsets.forEachIndexed { index, part ->
            launch {
                when {
                    reducedMotion -> part.snapTo(0f)
                    selected -> {
                        delay(index * PART_STAGGER_MS)
                        part.animateTo(1f, M3MotionTokens.effectsFast())
                        part.animateTo(0f, M3MotionTokens.expressiveBouncy())
                    }
                    else -> part.animateTo(0f, M3MotionTokens.effectsDefault())
                }
            }
        }
    }

    Canvas(modifier = modifier.size(24.dp)) {
        val first = offsets[0].value
        val second = offsets[1].value
        val third = offsets[2].value
        scale(size.width / ICON_VIEWPORT, size.height / ICON_VIEWPORT, pivot = Offset.Zero) {
            when (icon) {
                Icons.Rounded.Home -> drawHome(parts, tint, first, second)
                Icons.Rounded.MusicNote -> drawNote(parts, tint, first)
                Icons.Rounded.Subscriptions -> drawSubscriptions(parts, tint, first, second, third)
                Icons.Rounded.LibraryMusic -> drawLibrary(parts, tint, first, second)
                RecognizeMusicIcon -> drawRecognize(parts, tint, first, second, third)
                Icons.Rounded.Settings -> drawSettings(parts, tint, first, second)
            }
        }
    }
}

private fun DrawScope.drawHome(parts: NavIconParts, tint: Color, roof: Float, door: Float) {
    drawPath(parts.homeBody, tint)
    val doorWidth = 4.2f * door.coerceIn(0f, 1f)
    if (doorWidth > 0f) drawRect(tint, topLeft = Offset(9.9f, 13.9f), size = Size(doorWidth, 6.1f))
    translate(top = -3f * roof) { drawPath(parts.homeRoof, tint) }
}

private fun DrawScope.drawNote(parts: NavIconParts, tint: Color, jump: Float) {
    val squash = (-jump).coerceAtLeast(0f) * 1.6f
    translate(top = -3.5f * jump.coerceAtLeast(0f)) {
        translate(top = 4f * squash) { drawPath(parts.noteStem, tint) }
        scale(1f + squash * 0.7f, 1f - squash, pivot = Offset(10f, 21f)) { drawPath(parts.noteHead, tint) }
    }
}

private fun DrawScope.drawSubscriptions(parts: NavIconParts, tint: Color, play: Float, near: Float, far: Float) {
    drawPath(parts.cut(parts.subsScreen, parts.subsPlay, Offset(12.2f, 16f), holeScale = 1f - 0.6f * play), tint)
    translate(top = 3f * near) {
        scale((1f - near).coerceAtLeast(0f), 1f, pivot = Offset(12f, 7f)) { drawPath(parts.subsLineNear, tint) }
    }
    translate(top = 3f * far) {
        scale((1f - far).coerceAtLeast(0f), 1f, pivot = Offset(12f, 3f)) { drawPath(parts.subsLineFar, tint) }
    }
}

private fun DrawScope.drawLibrary(parts: NavIconParts, tint: Color, back: Float, note: Float) {
    translate(left = 3.5f * back, top = -3.5f * back) { drawPath(parts.libraryBack, tint) }
    drawPath(parts.cut(parts.libraryCard, parts.libraryNote, Offset(14f, 10f), holeDy = -2f * note), tint)
}

private fun DrawScope.drawRecognize(parts: NavIconParts, tint: Color, note: Float, near: Float, far: Float) {
    val stroke = Stroke(width = 2f, cap = StrokeCap.Round)
    scale(1f - 0.18f * note, pivot = Offset(7.5f, 17f)) {
        drawCircle(tint, radius = 3.5f, center = Offset(7.5f, 17f))
        drawLine(tint, Offset(10f, 17f), Offset(10f, 4.5f), strokeWidth = 2f, cap = StrokeCap.Round)
    }
    drawWave(parts.waveNear, tint, near, stroke)
    drawWave(parts.waveFar, tint, far, stroke)
}

private fun DrawScope.drawWave(wave: Path, tint: Color, hidden: Float, stroke: Stroke) {
    scale((1f - 0.6f * hidden).coerceAtLeast(0f), pivot = Offset(10f, 10.5f)) {
        drawPath(wave, tint, alpha = (1f - hidden).coerceIn(0f, 1f), style = stroke)
    }
}

private fun DrawScope.drawSettings(parts: NavIconParts, tint: Color, turn: Float, hole: Float) {
    rotate(-60f * turn, pivot = Offset(12f, 12f)) {
        drawPath(parts.cut(parts.gear, parts.gearHole, Offset(12.04f, 12f), holeScale = 1f - 0.4f * hole), tint)
    }
}
