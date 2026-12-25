package com.example.tsuki.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasPlaybackPolicyTest {

    @Test
    fun `canvas allowed only without data saver metered network or power save`() {
        assertTrue(shouldAllowCanvasPlayback(dataSaver = false, isMetered = false, isPowerSaveMode = false))
        assertFalse(shouldAllowCanvasPlayback(dataSaver = true, isMetered = false, isPowerSaveMode = false))
        assertFalse(shouldAllowCanvasPlayback(dataSaver = false, isMetered = true, isPowerSaveMode = false))
        assertFalse(shouldAllowCanvasPlayback(dataSaver = false, isMetered = false, isPowerSaveMode = true))
    }
}
