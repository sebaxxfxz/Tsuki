package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueuePolicyTest {

    private val item = PendingDownload("a", "Title", "Artist")

    @Test
    fun enqueueKeepsAttemptsAndUnpauses() {
        val list = DownloadQueuePolicy.enqueue(listOf(item.copy(attempts = 2, paused = true)), item)
        assertEquals(listOf(item.copy(attempts = 2)), list)
    }

    @Test
    fun failsAfterMaxRetriesAndRetryResets() {
        var list = listOf(item)
        repeat(DownloadQueuePolicy.MAX_RETRIES) { list = DownloadQueuePolicy.recordFailure(list, "a") }
        assertEquals(list, DownloadQueuePolicy.recoverable(list))
        list = DownloadQueuePolicy.recordFailure(list, "a")
        assertTrue(DownloadQueuePolicy.recoverable(list).isEmpty())
        assertEquals(DownloadStatus.FAILED, DownloadQueuePolicy.buildQueue(list, emptyMap()).single().status)
        assertEquals(listOf(item), DownloadQueuePolicy.retry(list, "a"))
        assertTrue(DownloadQueuePolicy.removeFailed(list).isEmpty())
    }

    @Test
    fun pausedIsNotRecoverable() {
        val paused = DownloadQueuePolicy.setPaused(listOf(item), true)
        assertTrue(DownloadQueuePolicy.recoverable(paused).isEmpty())
        assertEquals(DownloadStatus.PAUSED, DownloadQueuePolicy.buildQueue(paused, emptyMap()).single().status)
        assertEquals(listOf(item), DownloadQueuePolicy.setPaused(paused, false))
    }

    @Test
    fun activeProgressWinsAndRemoveDropsItem() {
        assertEquals(DownloadStatus.QUEUED, DownloadQueuePolicy.buildQueue(listOf(item), emptyMap()).single().status)
        val active = DownloadQueuePolicy.buildQueue(listOf(item), mapOf("a" to 40)).single()
        assertEquals(DownloadStatus.DOWNLOADING, active.status)
        assertEquals(40, active.progress)
        assertTrue(DownloadQueuePolicy.remove(listOf(item), "a").isEmpty())
    }
}
