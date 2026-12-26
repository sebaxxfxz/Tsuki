package com.example.tsuki.playback.automix

import android.media.MediaDataSource
import java.io.File
import java.io.RandomAccessFile

internal class CachedSpanDataSource(
    private val spans: List<Pair<Long, File>>,
    private val length: Long
) : MediaDataSource() {

    private var openIndex = -1
    private var open: RandomAccessFile? = null

    override fun getSize(): Long = length

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= length) return -1
        val wanted = minOf(size.toLong(), length - position).toInt()
        var total = 0
        while (total < wanted) {
            val at = position + total
            val index = spans.indexOfLast { it.first <= at }
            if (index < 0) break
            val read = file(index).run {
                seek(at - spans[index].first)
                read(buffer, offset + total, wanted - total)
            }
            if (read <= 0) break
            total += read
        }
        return if (total == 0 && wanted > 0) -1 else total
    }

    @Synchronized
    override fun close() {
        open?.close()
        open = null
        openIndex = -1
    }

    private fun file(index: Int): RandomAccessFile {
        open?.takeIf { openIndex == index }?.let { return it }
        close()
        return RandomAccessFile(spans[index].second, "r").also {
            open = it
            openIndex = index
        }
    }
}
