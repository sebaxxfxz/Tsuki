package com.example.tsuki.ui.player

import androidx.media3.common.Player
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.MediaTrack
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AodPlayerHelperTest {

    private val lyrics = listOf(
        LyricsEntry(1_000L, "uno"),
        LyricsEntry(2_000L, "  "),
        LyricsEntry(3_000L, "dos")
    )

    @Test
    fun formatsTimeAndClampsNegatives() {
        assertEquals("0:00", formatAodTime(0L))
        assertEquals("0:00", formatAodTime(-5_000L))
        assertEquals("3:07", formatAodTime(187_900L))
        assertEquals("75:00", formatAodTime(4_500_000L))
    }

    @Test
    fun pixelShiftStaysInBoundsAndMoves() {
        val start = 29_000_000
        for (tick in start..start + 500) {
            val shift = computeAodPixelShift(tick)
            assertTrue(abs(shift.x.value) <= AOD_PIXEL_SHIFT_MAX_DP)
            assertTrue(abs(shift.y.value) <= AOD_PIXEL_SHIFT_MAX_DP)
            assertNotEquals(shift, computeAodPixelShift(tick + 1))
        }
    }

    @Test
    fun emptyOrUnsyncedLyricsResolveToNothing() {
        assertNull(resolveAodLyricLines(emptyList(), 1_000L))
        assertNull(resolveAodLyricLines(listOf(LyricsEntry(0L, "a"), LyricsEntry(0L, "b")), 1_000L))
    }

    @Test
    fun resolvesCurrentAndNextLyric() {
        assertEquals(AodLyricLines(null, "uno"), resolveAodLyricLines(lyrics, 0L))
        assertEquals(AodLyricLines("uno", "dos"), resolveAodLyricLines(lyrics, 1_000L))
        assertEquals(AodLyricLines(null, "dos"), resolveAodLyricLines(lyrics, 2_500L))
        assertEquals(AodLyricLines("dos", null), resolveAodLyricLines(lyrics, 9_000L))
    }

    @Test
    fun nextTrackOnlyShownWhenPredictable() {
        val queue = listOf(track("a"), track("b"))
        assertEquals("b", resolveAodNextTrack(queue, 0, false, Player.REPEAT_MODE_OFF)?.id)
        assertNull(resolveAodNextTrack(queue, 1, false, Player.REPEAT_MODE_OFF))
        assertEquals("a", resolveAodNextTrack(queue, 1, false, Player.REPEAT_MODE_ALL)?.id)
        assertNull(resolveAodNextTrack(queue, 0, false, Player.REPEAT_MODE_ONE))
        assertNull(resolveAodNextTrack(queue, 0, true, Player.REPEAT_MODE_OFF))
        assertNull(resolveAodNextTrack(emptyList(), 0, false, Player.REPEAT_MODE_ALL))
    }

    private fun track(id: String) = MediaTrack(id = id, title = id, artist = "")
}
