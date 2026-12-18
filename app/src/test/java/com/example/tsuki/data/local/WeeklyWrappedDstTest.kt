package com.example.tsuki.data.local

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WeeklyWrappedDstTest {

    @Test
    fun weekStartWeeksAgo_staysAtLocalMidnightAcrossDstTransitions() {
        val ny = TimeZone.getTimeZone("America/New_York")
        val afterSpringDst = Calendar.getInstance(ny).apply {
            set(2026, Calendar.MARCH, 16, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        for (w in 0..4) {
            val ws = WatchHistoryManager.weekStartWeeksAgo(afterSpringDst, w, ny)
            val cal = Calendar.getInstance(ny).apply { timeInMillis = ws }
            assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
            assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, cal.get(Calendar.MINUTE))
            assertEquals(0, cal.get(Calendar.SECOND))
            assertEquals(0, cal.get(Calendar.MILLISECOND))
        }

        val afterFallDst = Calendar.getInstance(ny).apply {
            set(2026, Calendar.NOVEMBER, 9, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        for (w in 0..4) {
            val ws = WatchHistoryManager.weekStartWeeksAgo(afterFallDst, w, ny)
            val cal = Calendar.getInstance(ny).apply { timeInMillis = ws }
            assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
            assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, cal.get(Calendar.MINUTE))
            assertEquals(0, cal.get(Calendar.SECOND))
            assertEquals(0, cal.get(Calendar.MILLISECOND))
        }
    }
}
