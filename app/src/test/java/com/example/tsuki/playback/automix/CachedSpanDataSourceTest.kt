package com.example.tsuki.playback.automix

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CachedSpanDataSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun readsAcrossSpans() {
        val content = ByteArray(100) { it.toByte() }
        val spans = listOf(0 to 30, 30 to 70, 70 to 100).map { (from, to) ->
            from.toLong() to folder.newFile("$from").apply { writeBytes(content.copyOfRange(from, to)) }
        }
        val source = CachedSpanDataSource(spans, 90L)

        val buffer = ByteArray(60)
        assertEquals(60, source.readAt(20L, buffer, 0, 60))
        assertArrayEquals(content.copyOfRange(20, 80), buffer)
        assertEquals(10, source.readAt(80L, buffer, 0, 60))
        assertEquals(-1, source.readAt(90L, buffer, 0, 1))
        assertEquals(90L, source.size)
        source.close()
    }
}
