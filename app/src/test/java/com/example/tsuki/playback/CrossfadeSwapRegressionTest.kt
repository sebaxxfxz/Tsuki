package com.example.tsuki.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.example.tsuki.playback.audio.DelegatingForwardingPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class CrossfadeSwapRegressionTest {

    private class FakePlayerState(
        var mediaItem: MediaItem,
        var currentPositionMs: Long
    )

    private fun createFakePlayer(state: FakePlayerState): Player {
        return Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> state.mediaItem
                "getMediaMetadata" -> MediaMetadata.EMPTY
                "getAvailableCommands" -> Player.Commands.EMPTY
                "getPlaybackState" -> Player.STATE_READY
                "getCurrentPosition" -> state.currentPositionMs
                "seekTo" -> {
                    val pos = args?.lastOrNull() as? Long
                    if (pos != null) state.currentPositionMs = pos
                    null
                }
                "addListener", "removeListener" -> null
                else -> defaultReturnValue(method.returnType)
            }
        } as Player
    }

    private fun defaultReturnValue(returnType: Class<*>): Any? {
        return when (returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            Double::class.javaPrimitiveType -> 0.0
            else -> null
        }
    }

    @Test
    fun swapAndNotifyMediaItemChanged_doesNotEmitAutoReasonThatResetsSecondaryToZero() {
        val primaryState = FakePlayerState(MediaItem.Builder().setMediaId("trackA").build(), 175_000L)
        val secondaryState = FakePlayerState(MediaItem.Builder().setMediaId("trackB").build(), 5_200L)
        val primary = createFakePlayer(primaryState)
        val secondary = createFakePlayer(secondaryState)

        val forwarding = object : DelegatingForwardingPlayer(primary) {
            override fun getAvailableCommands(): Player.Commands = Player.Commands.EMPTY
        }
        val receivedReasons = mutableListOf<Int>()

        forwarding.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                receivedReasons.add(reason)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    forwarding.seekTo(0L)
                }
            }
        })

        forwarding.swapDelegate(secondary)
        forwarding.notifyMediaItemChanged(secondaryState.mediaItem)

        assertFalse(
            "notifyMediaItemChanged must not emit MEDIA_ITEM_TRANSITION_REASON_AUTO",
            receivedReasons.contains(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        )
        assertTrue(
            "Expected MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED",
            receivedReasons.contains(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
        )
        assertEquals(5_200L, secondaryState.currentPositionMs)
    }

    @Test
    fun shouldResetPositionOnTransition_blocksResetForPlaylistChangedAndRecentCrossfadeHandoff() {
        assertFalse(
            shouldResetPositionOnTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                isRecentCrossfadeHandoff = false
            )
        )
        assertFalse(
            shouldResetPositionOnTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isRecentCrossfadeHandoff = true
            )
        )
        assertFalse(
            shouldResetPositionOnTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                isRecentCrossfadeHandoff = true
            )
        )
        assertTrue(
            shouldResetPositionOnTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isRecentCrossfadeHandoff = false
            )
        )
        assertTrue(
            shouldResetPositionOnTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                isRecentCrossfadeHandoff = false
            )
        )
    }

    @Test
    fun shouldPreAppendNextTrack_disabledWhenCrossfadeEnabledUnlessGaplessSameAlbum() {
        assertFalse(
            shouldPreAppendNextTrack(
                crossfadeEnabled = true,
                crossfadeActive = false,
                gaplessSameAlbum = false
            )
        )
        assertTrue(
            shouldPreAppendNextTrack(
                crossfadeEnabled = true,
                crossfadeActive = false,
                gaplessSameAlbum = true
            )
        )
        assertFalse(
            shouldPreAppendNextTrack(
                crossfadeEnabled = true,
                crossfadeActive = true,
                gaplessSameAlbum = true
            )
        )
        assertTrue(
            shouldPreAppendNextTrack(
                crossfadeEnabled = false,
                crossfadeActive = false,
                gaplessSameAlbum = false
            )
        )
    }

    @Test
    fun isRecentCrossfadeHandoff_matchesSameTrackWithinWindowOnly() {
        assertTrue(
            isRecentCrossfadeHandoff(
                transitionTrackId = "trackB",
                handoffTrackId = "trackB",
                handoffAtMs = 10_000L,
                nowMs = 11_500L
            )
        )
        assertFalse(
            isRecentCrossfadeHandoff(
                transitionTrackId = "trackB",
                handoffTrackId = "trackB",
                handoffAtMs = 10_000L,
                nowMs = 13_500L
            )
        )
        assertFalse(
            isRecentCrossfadeHandoff(
                transitionTrackId = "trackC",
                handoffTrackId = "trackB",
                handoffAtMs = 10_000L,
                nowMs = 10_500L
            )
        )
    }
}
