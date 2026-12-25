package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenOffVolumeKeyPolicyTest {

    private fun resolve(
        enabled: Boolean = true,
        interactive: Boolean = false,
        playing: Boolean = true,
        external: Boolean = false,
        direction: Int = 1,
        duration: Long = 550L
    ) = ScreenOffVolumeKeyPolicy.resolve(enabled, interactive, playing, external, direction, duration)

    @Test
    fun `long press with screen off skips tracks`() {
        assertEquals(VolumeAction.SKIP_NEXT, resolve(direction = 1))
        assertEquals(VolumeAction.SKIP_PREVIOUS, resolve(direction = -1))
    }

    @Test
    fun `passes through otherwise`() {
        assertEquals(VolumeAction.PASS_THROUGH, resolve(duration = 150L))
        assertEquals(VolumeAction.PASS_THROUGH, resolve(enabled = false))
        assertEquals(VolumeAction.PASS_THROUGH, resolve(interactive = true))
        assertEquals(VolumeAction.PASS_THROUGH, resolve(external = true))
        assertEquals(VolumeAction.PASS_THROUGH, resolve(playing = false))
    }
}
