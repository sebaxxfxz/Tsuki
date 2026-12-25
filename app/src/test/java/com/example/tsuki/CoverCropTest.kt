package com.example.tsuki

import com.example.tsuki.ui.screens.playlist.CoverCrop
import com.example.tsuki.ui.screens.playlist.coverCrop
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverCropTest {
    @Test
    fun centeredCropFillsAspect() {
        assertEquals(CoverCrop(500, 0, 1000, 1000), coverCrop(2000, 1000, 1f, 1f, 1000f, 500f))
    }

    @Test
    fun zoomedCropStaysInsideImage() {
        assertEquals(CoverCrop(0, 500, 500, 500), coverCrop(2000, 1000, 1f, 2f, -900f, 5000f))
    }
}
