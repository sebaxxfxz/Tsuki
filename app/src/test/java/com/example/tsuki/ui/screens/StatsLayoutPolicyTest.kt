package com.example.tsuki.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsLayoutPolicyTest {

    @Test
    fun portraitPhoneUsesSingleColumn() {
        assertFalse(shouldUseTwoColumnStatsLayout(407f))
    }

    @Test
    fun mediumWidthUsesSingleColumn() {
        assertFalse(shouldUseTwoColumnStatsLayout(600f))
        assertFalse(shouldUseTwoColumnStatsLayout(839f))
    }

    @Test
    fun expandedWidthUsesTwoColumns() {
        assertTrue(shouldUseTwoColumnStatsLayout(840f))
        assertTrue(shouldUseTwoColumnStatsLayout(904f))
    }
}
