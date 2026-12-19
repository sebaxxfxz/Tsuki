package com.example.tsuki.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicFeedReloadPolicyTest {

    @Test
    fun `cold start reloads primary and secondary`() {
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = null,
                currentAccountId = "acc_1",
                lastHandledRefreshSignal = -1,
                refreshSignal = 0
            )
        )
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = null,
                currentAccountId = "acc_1",
                loadedSignal = -1,
                refreshSignal = 0
            )
        )
    }

    @Test
    fun `tab switch or playback in same session does not reload`() {
        assertFalse(
            MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = "acc_1",
                currentAccountId = "acc_1",
                lastHandledRefreshSignal = 0,
                refreshSignal = 0
            )
        )
        assertFalse(
            MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = "acc_1",
                currentAccountId = "acc_1",
                loadedSignal = 0,
                refreshSignal = 0
            )
        )
    }

    @Test
    fun `pull to refresh increments signal and triggers reload`() {
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = "acc_1",
                currentAccountId = "acc_1",
                lastHandledRefreshSignal = 0,
                refreshSignal = 1
            )
        )
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = "acc_1",
                currentAccountId = "acc_1",
                loadedSignal = 0,
                refreshSignal = 1
            )
        )
    }

    @Test
    fun `account switch triggers reload even with same signal`() {
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = "acc_1",
                currentAccountId = "acc_2",
                lastHandledRefreshSignal = 0,
                refreshSignal = 0
            )
        )
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = "acc_1",
                currentAccountId = "acc_2",
                loadedSignal = 0,
                refreshSignal = 0
            )
        )
    }

    @Test
    fun `guest session reloads on cold start and skips on return`() {
        assertTrue(
            MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = null,
                currentAccountId = "",
                lastHandledRefreshSignal = -1,
                refreshSignal = 0
            )
        )
        assertFalse(
            MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = "",
                currentAccountId = "",
                lastHandledRefreshSignal = 0,
                refreshSignal = 0
            )
        )
    }
}
