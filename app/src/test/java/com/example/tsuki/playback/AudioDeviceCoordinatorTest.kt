package com.example.tsuki.playback

import com.example.tsuki.playback.audio.AudioDeviceCoordinator
import com.example.tsuki.playback.audio.PlaybackDeviceAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioDeviceCoordinatorTest {

    private lateinit var coordinator: AudioDeviceCoordinator

    @Before
    fun setUp() {
        coordinator = AudioDeviceCoordinator(initialEnabled = true)
    }

    @Test
    fun muteTransitionPausesWhenPlayingAndSetsFlags() {
        coordinator.reset(initialMuted = false)
        var pauseCount = 0

        val action = coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = true,
            onPause = { pauseCount++ }
        )

        assertEquals(PlaybackDeviceAction.PAUSE_DUE_TO_MUTE, action)
        assertTrue(coordinator.pausedByMute)
        assertTrue(coordinator.ownPause)
        assertEquals(1, pauseCount)
    }

    @Test
    fun muteTransitionDoesNotPauseWhenAlreadyPaused() {
        coordinator.reset(initialMuted = false)
        var pauseCount = 0

        val action = coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = false,
            onPause = { pauseCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, action)
        assertFalse(coordinator.pausedByMute)
        assertFalse(coordinator.ownPause)
        assertEquals(0, pauseCount)
    }

    @Test
    fun initialMutedStartupDoesNotPause() {
        coordinator.reset(initialMuted = null)
        var pauseCount = 0

        val firstAction = coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = true,
            onPause = { pauseCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, firstAction)
        assertFalse(coordinator.pausedByMute)
        assertEquals(0, pauseCount)

        val secondAction = coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = true,
            onPause = { pauseCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, secondAction)
        assertFalse(coordinator.pausedByMute)
        assertEquals(0, pauseCount)
    }

    @Test
    fun unmuteResumesIfPausedByMute() {
        coordinator.reset(initialMuted = false)
        coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = true
        )
        assertTrue(coordinator.pausedByMute)

        var resumeCount = 0
        val action = coordinator.onVolumeStateChanged(
            isMutedOrZero = false,
            isPlaying = false,
            onResume = { resumeCount++ }
        )

        assertEquals(PlaybackDeviceAction.RESUME_DUE_TO_UNMUTE, action)
        assertFalse(coordinator.pausedByMute)
        assertFalse(coordinator.ownPause)
        assertEquals(1, resumeCount)
    }

    @Test
    fun unmuteDoesNotResumeIfUserManuallyPaused() {
        coordinator.reset(initialMuted = false)
        coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = true
        )
        assertTrue(coordinator.pausedByMute)

        coordinator.onUserManualPause()
        assertFalse(coordinator.pausedByMute)

        var resumeCount = 0
        val action = coordinator.onVolumeStateChanged(
            isMutedOrZero = false,
            isPlaying = false,
            onResume = { resumeCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, action)
        assertEquals(0, resumeCount)
    }

    @Test
    fun unmuteDoesNotResumeIfNotPreviouslyPausedByMute() {
        coordinator.reset(initialMuted = false)
        coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = false
        )
        assertFalse(coordinator.pausedByMute)

        var resumeCount = 0
        val action = coordinator.onVolumeStateChanged(
            isMutedOrZero = false,
            isPlaying = false,
            onResume = { resumeCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, action)
        assertEquals(0, resumeCount)
    }

    @Test
    fun noisyTransitionPausesWhenPlaying() {
        var pauseCount = 0
        val action = coordinator.onAudioBecomingNoisy(
            isPlaying = true,
            onPause = { pauseCount++ }
        )

        assertEquals(PlaybackDeviceAction.PAUSE_DUE_TO_DISCONNECT, action)
        assertTrue(coordinator.pausedByDeviceDisconnect)
        assertTrue(coordinator.ownPause)
        assertEquals(1, pauseCount)
    }

    @Test
    fun noisyTransitionDoesNotPauseWhenAlreadyPaused() {
        var pauseCount = 0
        val action = coordinator.onAudioBecomingNoisy(
            isPlaying = false,
            onPause = { pauseCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, action)
        assertFalse(coordinator.pausedByDeviceDisconnect)
        assertFalse(coordinator.ownPause)
        assertEquals(0, pauseCount)
    }

    @Test
    fun deviceReconnectResumesIfPausedByDisconnect() {
        coordinator.onAudioBecomingNoisy(isPlaying = true)
        assertTrue(coordinator.pausedByDeviceDisconnect)

        var resumeCount = 0
        val action = coordinator.onAudioDeviceConnected(
            isAudioOutput = true,
            isPlaying = false,
            onResume = { resumeCount++ }
        )

        assertEquals(PlaybackDeviceAction.RESUME_DUE_TO_RECONNECT, action)
        assertFalse(coordinator.pausedByDeviceDisconnect)
        assertFalse(coordinator.ownPause)
        assertEquals(1, resumeCount)
    }

    @Test
    fun deviceReconnectDoesNotResumeIfUserManuallyPaused() {
        coordinator.onAudioBecomingNoisy(isPlaying = true)
        assertTrue(coordinator.pausedByDeviceDisconnect)

        coordinator.onUserManualPause()
        assertFalse(coordinator.pausedByDeviceDisconnect)

        var resumeCount = 0
        val action = coordinator.onAudioDeviceConnected(
            isAudioOutput = true,
            isPlaying = false,
            onResume = { resumeCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, action)
        assertEquals(0, resumeCount)
    }

    @Test
    fun nonAudioOutputDeviceDoesNotResume() {
        coordinator.onAudioBecomingNoisy(isPlaying = true)
        assertTrue(coordinator.pausedByDeviceDisconnect)

        var resumeCount = 0
        val action = coordinator.onAudioDeviceConnected(
            isAudioOutput = false,
            isPlaying = false,
            onResume = { resumeCount++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, action)
        assertTrue(coordinator.pausedByDeviceDisconnect)
        assertEquals(0, resumeCount)
    }

    @Test
    fun disabledCoordinatorIgnoresAllTransitions() {
        coordinator.updateEnabled(false)
        coordinator.reset(initialMuted = false)

        var pauses = 0
        var resumes = 0

        val muteAction = coordinator.onVolumeStateChanged(
            isMutedOrZero = true,
            isPlaying = true,
            onPause = { pauses++ }
        )
        val noisyAction = coordinator.onAudioBecomingNoisy(
            isPlaying = true,
            onPause = { pauses++ }
        )
        val connectAction = coordinator.onAudioDeviceConnected(
            isAudioOutput = true,
            isPlaying = false,
            onResume = { resumes++ }
        )

        assertEquals(PlaybackDeviceAction.NONE, muteAction)
        assertEquals(PlaybackDeviceAction.NONE, noisyAction)
        assertEquals(PlaybackDeviceAction.NONE, connectAction)
        assertEquals(0, pauses)
        assertEquals(0, resumes)
    }

    @Test
    fun defaultCoordinatorDoesNotPauseUntilEnabled() {
        val pending = AudioDeviceCoordinator()
        pending.reset(initialMuted = false)
        var pauseCount = 0

        assertEquals(
            PlaybackDeviceAction.NONE,
            pending.onVolumeStateChanged(isMutedOrZero = true, isPlaying = true, onPause = { pauseCount++ })
        )
        assertEquals(0, pauseCount)

        pending.updateEnabled(true)
        pending.onVolumeStateChanged(isMutedOrZero = false, isPlaying = true)
        assertEquals(
            PlaybackDeviceAction.PAUSE_DUE_TO_MUTE,
            pending.onVolumeStateChanged(isMutedOrZero = true, isPlaying = true, onPause = { pauseCount++ })
        )
        assertEquals(1, pauseCount)
    }

    @Test
    fun resetClearsAllFlags() {
        coordinator.reset(initialMuted = false)
        coordinator.onVolumeStateChanged(isMutedOrZero = true, isPlaying = true)
        assertTrue(coordinator.pausedByMute)
        assertTrue(coordinator.ownPause)

        coordinator.reset(initialMuted = false)
        assertFalse(coordinator.pausedByMute)
        assertFalse(coordinator.pausedByDeviceDisconnect)
        assertFalse(coordinator.ownPause)
        assertEquals(false, coordinator.wasMuted)
    }
}
