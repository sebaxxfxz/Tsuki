package com.example.tsuki.data

import com.example.tsuki.crash.CrashSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashSanitizerTest {

    @Test
    fun testHandlesEmptyAndNullInput() {
        assertEquals("", CrashSanitizer.sanitize(null))
        assertEquals("", CrashSanitizer.sanitize(""))
    }

    @Test
    fun testRedactsSensitiveHeaders() {
        val input = """
            GET /youtubei/v1/next HTTP/1.1
            Authorization: Bearer ya29.a0AWY7Ckm1234567890abcdef
            Cookie: SID=12345; HSID=67890; SAPISID=abcdef123456
            Set-Cookie: session=xyz987654; Path=/; Secure; HttpOnly
            User-Agent: Mozilla/5.0
        """.trimIndent()

        val sanitized = CrashSanitizer.sanitize(input)

        assertFalse(sanitized.contains("ya29.a0AWY7Ckm1234567890abcdef"))
        assertFalse(sanitized.contains("SAPISID=abcdef123456"))
        assertFalse(sanitized.contains("session=xyz987654"))
        assertTrue(sanitized.contains("Authorization: <redacted>"))
        assertTrue(sanitized.contains("Cookie: <redacted>"))
        assertTrue(sanitized.contains("Set-Cookie: <redacted>"))
        assertTrue(sanitized.contains("User-Agent: Mozilla/5.0"))
    }

    @Test
    fun testRedactsUrlParameters() {
        val input = "https://music.youtube.com/youtubei/v1/browse?visitorData=CgtHQVFSN2J...&key=AIzaSyD-SecretKey&other=123"
        val sanitized = CrashSanitizer.sanitize(input)

        assertFalse(sanitized.contains("CgtHQVFSN2J"))
        assertFalse(sanitized.contains("AIzaSyD-SecretKey"))
        assertTrue(sanitized.contains("visitorData=<redacted>"))
        assertTrue(sanitized.contains("key=<redacted>"))
        assertTrue(sanitized.contains("other=123"))
    }

    @Test
    fun testRedactsSensitivePreferenceKeys() {
        val input = """
            Debug dump:
            poToken = "MHBn_SecretPoTokenVal_123"
            poTokenGvs = "gvs_token_456"
            yt_cookie: "PREF=f4=4000000&tz=UTC"
            yt_visitor_data: "CgtHQVFSN..."
            discordToken = "mfa.abcd1234efgh"
            proxyPassword: "MySecretPassword123"
            spotify_sp_dc = "AQAB_SecretCookie"
        """.trimIndent()

        val sanitized = CrashSanitizer.sanitize(input)

        assertFalse(sanitized.contains("MHBn_SecretPoTokenVal_123"))
        assertFalse(sanitized.contains("gvs_token_456"))
        assertFalse(sanitized.contains("PREF=f4=4000000"))
        assertFalse(sanitized.contains("mfa.abcd1234efgh"))
        assertFalse(sanitized.contains("MySecretPassword123"))
        assertFalse(sanitized.contains("AQAB_SecretCookie"))
        assertTrue(sanitized.contains("<redacted>"))
    }

    @Test
    fun testRedactsSensitiveJsonFields() {
        val input = """
            {"yt_cookie": "secret_cookie_val", "visitorData": "secret_visitor_val", "safeField": "visible_data"}
        """.trimIndent()

        val sanitized = CrashSanitizer.sanitize(input)

        assertFalse(sanitized.contains("secret_cookie_val"))
        assertFalse(sanitized.contains("secret_visitor_val"))
        assertTrue(sanitized.contains("\"yt_cookie\": \"<redacted>\""))
        assertTrue(sanitized.contains("\"visitorData\": \"<redacted>\""))
        assertTrue(sanitized.contains("\"safeField\": \"visible_data\""))
    }

    @Test
    fun testPreservesNormalStackTraceAndCode() {
        val stackTrace = """
            java.lang.NullPointerException: Parameter specified as non-null is null: method com.example.tsuki.playback.PlayerController.playQueue
                at com.example.tsuki.playback.PlayerController.playQueue(PlayerController.kt:1420)
                at com.example.tsuki.ui.screens.MusicScreenKt.MusicScreen(MusicScreen.kt:312)
                at com.example.tsuki.MainActivity.onCreate(MainActivity.kt:150)
        """.trimIndent()

        val sanitized = CrashSanitizer.sanitize(stackTrace)

        assertEquals(stackTrace, sanitized)
    }

    @Test
    fun testTruncatesExcessivelyLongLog() {
        val largeBuilder = StringBuilder()
        repeat(3000) { i ->
            largeBuilder.appendLine("Log line $i: Standard event description with details")
        }
        val hugeInput = largeBuilder.toString()
        assertTrue(hugeInput.length > 128 * 1024)

        val sanitized = CrashSanitizer.sanitize(hugeInput)
        assertTrue(sanitized.length <= (128 * 1024) + 50)
        assertTrue(sanitized.endsWith("... [TRUNCATED]"))
    }
}
