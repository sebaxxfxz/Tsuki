package com.example.tsuki.playback

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueAutomationPolicyTest {

    private fun track(id: String, videoId: String? = id) = MediaTrack(
        id = id,
        title = id,
        artist = "Artist",
        videoId = videoId
    )

    @Test
    fun filterAndAppendUniqueTracks_dedupesExistingAndIncoming() {
        val existing = listOf(track("a"), track("b"))
        val incoming = listOf(track("b"), track("c"), track("c"), track("d", videoId = "a"), track("e"))
        val unique = QueueAutomationPolicy.filterUniqueTracksToAppend(existing, incoming)
        assertEquals(listOf("c", "e"), unique.map { it.id })
        val appended = QueueAutomationPolicy.appendUniqueTracks(existing, incoming)
        assertEquals(listOf("a", "b", "c", "e"), appended.map { it.id })
    }

    @Test
    fun insertRadioRefillTracks_insertsAfterCurrentRespectsCapAndPrunes() {
        val queue = (0 until 125).map { track("t$it") }
        val incoming = listOf(track("t1"), track("n1"), track("n2"), track("n3"), track("n4"), track("n5"))
        val result = QueueAutomationPolicy.insertRadioRefillTracks(
            queue = queue,
            currentIndex = 122,
            incoming = incoming,
            maxInsert = 4,
            isRadioQueue = true
        )
        assertEquals(22, result.droppedCount)
        assertEquals(100, result.queueIndex)
        assertEquals("t122", result.queue[result.queueIndex].id)
        assertEquals(
            listOf("n1", "n2", "n3", "n4"),
            result.queue.subList(result.queueIndex + 1, result.queueIndex + 5).map { it.id }
        )
    }

    @Test
    fun triggerAndResolutionDecisions_coverBoundaries() {
        val validId = "abcdefghijk"
        assertTrue(
            QueueAutomationPolicy.shouldTriggerUpfrontAutoQueue(
                dataSaverAllowsAutoExtend = true,
                autoQueueEnabled = true,
                queueSize = 1,
                startIndex = 0,
                isLocalTrack = false,
                seedId = validId,
                isExtendingQueue = false
            )
        )
        assertFalse(
            QueueAutomationPolicy.shouldTriggerUpfrontAutoQueue(
                dataSaverAllowsAutoExtend = true,
                autoQueueEnabled = true,
                queueSize = 2,
                startIndex = 0,
                isLocalTrack = false,
                seedId = validId,
                isExtendingQueue = false
            )
        )
        assertTrue(
            QueueAutomationPolicy.shouldTriggerRadioRefill(
                dataSaverAllowsAutoExtend = true,
                autoQueueEnabled = true,
                isRadioQueue = true,
                isRepeatOne = false,
                isCrossfadeActive = false,
                isLocalTrack = false,
                seedId = validId,
                queueSize = 10,
                currentIndex = 6,
                isExtendingQueue = false,
                lastAttemptedIndex = 5,
                threshold = 3
            )
        )
        assertFalse(
            QueueAutomationPolicy.shouldTriggerRadioRefill(
                dataSaverAllowsAutoExtend = true,
                autoQueueEnabled = true,
                isRadioQueue = true,
                isRepeatOne = false,
                isCrossfadeActive = false,
                isLocalTrack = false,
                seedId = validId,
                queueSize = 10,
                currentIndex = 5,
                isExtendingQueue = false,
                lastAttemptedIndex = 4,
                threshold = 3
            )
        )
        assertEquals(
            EndExtensionDecision.WAIT_FOR_IN_FLIGHT,
            QueueAutomationPolicy.shouldExtendQueueAtEnd(
                dataSaverAllowsAutoExtend = true,
                autoQueueEnabled = true,
                isExtendingQueue = true,
                lastAttemptedIndex = -1,
                currentIndex = 3,
                hasNonLocalTrack = true
            )
        )
        assertEquals(
            EndExtensionDecision.EXTEND,
            QueueAutomationPolicy.shouldExtendQueueAtEnd(
                dataSaverAllowsAutoExtend = true,
                autoQueueEnabled = true,
                isExtendingQueue = false,
                lastAttemptedIndex = 2,
                currentIndex = 3,
                hasNonLocalTrack = true
            )
        )
        assertTrue(
            QueueAutomationPolicy.shouldConvertFiniteQueueToEndlessRadio(
                autoQueueEnabled = true,
                isRadioQueue = false,
                hasNextTrack = false,
                hasContinuation = true
            )
        )
        assertFalse(
            QueueAutomationPolicy.shouldConvertFiniteQueueToEndlessRadio(
                autoQueueEnabled = true,
                isRadioQueue = true,
                hasNextTrack = false,
                hasContinuation = false
            )
        )
        assertTrue(QueueAutomationPolicy.resolveIsRadioQueue(null, isSameQueue = false, previousIsRadio = false, incomingSize = 1))
        assertFalse(QueueAutomationPolicy.resolveIsRadioQueue(null, isSameQueue = false, previousIsRadio = true, incomingSize = 5))
        assertTrue(QueueAutomationPolicy.resolveIsRadioQueue(null, isSameQueue = true, previousIsRadio = true, incomingSize = 5))
        assertFalse(QueueAutomationPolicy.resolveIsRadioQueue(false, isSameQueue = true, previousIsRadio = true, incomingSize = 1))
    }

    @Test
    fun appendRadioBatch_handlesEmptyDedupeSeedContinuationAndTrimGuards() {
        val queue = listOf(track("seed1234567"), track("a"), track("b"))
        val emptyRes = QueueAutomationPolicy.appendRadioBatch(
            queue = queue,
            currentIndex = 2,
            seedId = "seed1234567",
            incoming = emptyList(),
            nextContinuation = "tok1"
        )
        assertEquals(queue, emptyRes.queue)
        assertTrue(emptyRes.appended.isEmpty())
        assertEquals(null, emptyRes.nextContinuation)

        val incoming = listOf(
            track("seed1234567"),
            track("b"),
            track("c"),
            track("c"),
            track("d", videoId = "a"),
            track("e")
        )
        val batchRes = QueueAutomationPolicy.appendRadioBatch(
            queue = queue,
            currentIndex = 2,
            seedId = "seed1234567",
            incoming = incoming,
            nextContinuation = "tok2"
        )
        assertEquals(listOf("c", "e"), batchRes.appended.map { it.id })
        assertEquals(listOf("seed1234567", "a", "b", "c", "e"), batchRes.queue.map { it.id })
        assertEquals("tok2", batchRes.nextContinuation)

        val noContRes = QueueAutomationPolicy.appendRadioBatch(
            queue = queue,
            currentIndex = 2,
            seedId = "seed1234567",
            incoming = listOf(track("f")),
            nextContinuation = null
        )
        assertEquals(null, noContRes.nextContinuation)
        assertEquals(listOf("f"), noContRes.appended.map { it.id })

        val bigQueue = (0 until 130).map { track("t$it") }
        val shuffleBlocked = QueueAutomationPolicy.appendRadioBatch(
            queue = bigQueue,
            currentIndex = 125,
            seedId = "t0",
            incoming = listOf(track("n1")),
            nextContinuation = "tok3",
            shuffleEnabled = true
        )
        assertEquals(0, shuffleBlocked.droppedCount)
        assertEquals(131, shuffleBlocked.queue.size)

        val crossfadeBlocked = QueueAutomationPolicy.appendRadioBatch(
            queue = bigQueue,
            currentIndex = 125,
            seedId = "t0",
            incoming = listOf(track("n1")),
            nextContinuation = "tok3",
            isCrossfadeActive = true
        )
        assertEquals(0, crossfadeBlocked.droppedCount)
        assertTrue(
            QueueAutomationPolicy.shouldRescheduleRadioTrim(
                isRadioQueue = true,
                shuffleEnabled = false,
                isCrossfadeActive = true,
                queueSize = crossfadeBlocked.queue.size,
                currentIndex = crossfadeBlocked.queueIndex
            )
        )

        val normalTrimmed = QueueAutomationPolicy.appendRadioBatch(
            queue = bigQueue,
            currentIndex = 125,
            seedId = "t0",
            incoming = listOf(track("n1")),
            nextContinuation = "tok3"
        )
        assertEquals(25, normalTrimmed.droppedCount)
        assertEquals(100, normalTrimmed.queueIndex)
    }
}
