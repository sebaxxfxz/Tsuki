package com.example.tsuki.data.auth

import com.example.tsuki.auth.YouTubeAccount
import com.example.tsuki.auth.YouTubeAccountSelector
import com.example.tsuki.auth.hasValidAuthCookie
import com.example.tsuki.network.YouTubeAccountInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeMultiAccountTest {

    @Test
    fun testGenerateAccountIdFromChannelHandle() {
        val id1 = YouTubeAccountSelector.generateAccountId("some_cookie", "@UserChannel_123")
        assertEquals("handle_userchannel_123", id1)

        val id2 = YouTubeAccountSelector.generateAccountId("some_cookie", "MyChannel")
        assertEquals("handle_mychannel", id2)
    }

    @Test
    fun testGenerateAccountIdFromCookieFallback() {
        val cookie1 = "PREF=f1; SAPISID=abc123xyz456; SID=999"
        val id1 = YouTubeAccountSelector.generateAccountId(cookie1, null)
        assertTrue(id1.startsWith("acc_"))

        val cookie2 = "PREF=f1; SAPISID=abc123xyz456; SID=888"
        val id2 = YouTubeAccountSelector.generateAccountId(cookie2, null)
        assertEquals(id1, id2)

        val cookie3 = "__Secure-3PAPISID=different_secret_token"
        val id3 = YouTubeAccountSelector.generateAccountId(cookie3, "")
        assertTrue(id3.startsWith("acc_"))
        assertFalse(id1 == id3)
    }

    @Test
    fun testUpsertFirstAccountBecomesActive() {
        val acc1 = YouTubeAccount(
            id = "acc_1",
            alias = "Main",
            cookie = "SAPISID=123",
            isActive = false
        )
        val result = YouTubeAccountSelector.upsertAccount(emptyList(), acc1, makeActive = false)
        assertEquals(1, result.size)
        assertTrue(result[0].isActive)
        assertEquals("acc_1", YouTubeAccountSelector.findActive(result)?.id)
    }

    @Test
    fun testUpsertSecondAccountInactive() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val acc2 = YouTubeAccount(id = "acc_2", alias = "Alt", cookie = "SAPISID=2", isActive = false)

        val list = listOf(acc1)
        val result = YouTubeAccountSelector.upsertAccount(list, acc2, makeActive = false)
        assertEquals(2, result.size)
        assertTrue(result.first { it.id == "acc_1" }.isActive)
        assertFalse(result.first { it.id == "acc_2" }.isActive)
        assertEquals("acc_1", YouTubeAccountSelector.findActive(result)?.id)
    }

    @Test
    fun testUpsertSecondAccountActiveDeactivatesFirst() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val acc2 = YouTubeAccount(id = "acc_2", alias = "Alt", cookie = "SAPISID=2", isActive = false)

        val list = listOf(acc1)
        val result = YouTubeAccountSelector.upsertAccount(list, acc2, makeActive = true)
        assertEquals(2, result.size)
        assertFalse(result.first { it.id == "acc_1" }.isActive)
        assertTrue(result.first { it.id == "acc_2" }.isActive)
        assertEquals("acc_2", YouTubeAccountSelector.findActive(result)?.id)
    }

    @Test
    fun testSwitchAccountActivatesTargetAndDeactivatesOthers() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val acc2 = YouTubeAccount(id = "acc_2", alias = "Alt", cookie = "SAPISID=2", isActive = false)
        val acc3 = YouTubeAccount(id = "acc_3", alias = "Music", cookie = "SAPISID=3", isActive = false)

        val list = listOf(acc1, acc2, acc3)
        val switched = YouTubeAccountSelector.switchAccount(list, "acc_3")

        assertFalse(switched.first { it.id == "acc_1" }.isActive)
        assertFalse(switched.first { it.id == "acc_2" }.isActive)
        assertTrue(switched.first { it.id == "acc_3" }.isActive)
        assertEquals("acc_3", YouTubeAccountSelector.findActive(switched)?.id)
    }

    @Test
    fun testSwitchAccountNonExistentDoesNothing() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val list = listOf(acc1)
        val switched = YouTubeAccountSelector.switchAccount(list, "acc_unknown")
        assertEquals(list, switched)
    }

    @Test
    fun testRemoveInactiveAccount() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val acc2 = YouTubeAccount(id = "acc_2", alias = "Alt", cookie = "SAPISID=2", isActive = false)

        val list = listOf(acc1, acc2)
        val remaining = YouTubeAccountSelector.removeAccount(list, "acc_2")

        assertEquals(1, remaining.size)
        assertEquals("acc_1", remaining[0].id)
        assertTrue(remaining[0].isActive)
    }

    @Test
    fun testRemoveActiveAccountPromotesNextAccount() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val acc2 = YouTubeAccount(id = "acc_2", alias = "Alt", cookie = "SAPISID=2", isActive = false)
        val acc3 = YouTubeAccount(id = "acc_3", alias = "Music", cookie = "SAPISID=3", isActive = false)

        val list = listOf(acc1, acc2, acc3)
        val remaining = YouTubeAccountSelector.removeAccount(list, "acc_1")

        assertEquals(2, remaining.size)
        assertEquals("acc_2", remaining[0].id)
        assertTrue(remaining[0].isActive)
        assertFalse(remaining[1].isActive)
        assertEquals("acc_2", YouTubeAccountSelector.findActive(remaining)?.id)
    }

    @Test
    fun testRemoveLastAccountLeavesEmpty() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val remaining = YouTubeAccountSelector.removeAccount(listOf(acc1), "acc_1")
        assertTrue(remaining.isEmpty())
        assertNull(YouTubeAccountSelector.findActive(remaining))
    }

    @Test
    fun testRenameAccount() {
        val acc1 = YouTubeAccount(id = "acc_1", alias = "Main", cookie = "SAPISID=1", isActive = true)
        val renamed = YouTubeAccountSelector.renameAccount(listOf(acc1), "acc_1", "Personal Music")
        assertEquals("Personal Music", renamed[0].alias)

        val blankRename = YouTubeAccountSelector.renameAccount(renamed, "acc_1", "   ")
        assertEquals("Personal Music", blankRename[0].alias)
    }

    @Test
    fun testHasValidAuthCookie() {
        assertTrue(hasValidAuthCookie("PREF=f1; SAPISID=xyz123; HSID=abc"))
        assertTrue(hasValidAuthCookie("__Secure-3PAPISID=token_value; Path=/"))
        assertFalse(hasValidAuthCookie("PREF=f1; SID=123; HSID=456"))
        assertFalse(hasValidAuthCookie(""))
        assertFalse(hasValidAuthCookie(null))
        assertFalse(hasValidAuthCookie("   "))
    }
}
