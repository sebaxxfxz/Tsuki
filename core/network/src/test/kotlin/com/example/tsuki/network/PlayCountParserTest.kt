package com.example.tsuki.network

import com.example.tsuki.network.MusicSearchParser.parsePlayCount
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayCountParserTest {

    @Test
    fun parsesLocalizedPlayCounts() {
        assertEquals(11_000_000_000L, parsePlayCount("11 mil M reproducciones"))
        assertEquals(7_113_000_000L, parsePlayCount("7113\u00A0M reproducciones"))
        assertEquals(4_100_000L, parsePlayCount("4,1 M de visualizaciones"))
        assertEquals(59_000L, parsePlayCount("59 K reproducciones"))
        assertEquals(43L, parsePlayCount("43 reproducciones"))
        assertEquals(1_200_000_000L, parsePlayCount("1.2B plays"))
        assertEquals(3_500_000L, parsePlayCount("3.5M views"))
    }

    @Test
    fun ignoresTextWithoutCount() {
        assertEquals(0L, parsePlayCount("Luis Fonsi"))
        assertEquals(0L, parsePlayCount("3:49"))
        assertEquals(0L, parsePlayCount("2017"))
    }
}
