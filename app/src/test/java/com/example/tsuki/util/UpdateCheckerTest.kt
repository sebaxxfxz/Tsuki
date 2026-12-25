package com.example.tsuki.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val apks = listOf(
        "app-foss-arm64-v8a-release.apk",
        "app-full-armeabi-v7a-release.apk",
        "app-full-arm64-v8a-release.apk"
    )

    private fun release(tag: String, names: List<String>, draft: Boolean = false, prerelease: Boolean = false): String {
        val assets = names.joinToString(",") { """{"name":"$it","browser_download_url":"https://x/$tag/$it","size":1}""" }
        return """{"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"html_url":"https://x/$tag","assets":[$assets]}"""
    }

    private fun select(isFoss: Boolean, vararg releases: String) =
        UpdateChecker.selectBestRelease("[${releases.joinToString(",")}]", "4.3.0", isFoss, listOf("arm64-v8a"))!!

    @Test
    fun skipsReleaseWithoutApk() {
        val info = select(false, release("4.9.6", listOf("model.onnx")), release("4.5.0", apks))
        assertEquals("4.5.0", info.latestVersion)
        assertEquals("https://x/4.5.0", info.releaseUrl)
        assertTrue(info.isUpdateAvailable)
    }

    @Test
    fun picksFlavorAndAbi() {
        assertEquals("https://x/4.5.0/app-full-arm64-v8a-release.apk", select(false, release("4.5.0", apks)).apkUrl)
        assertEquals("https://x/4.5.0/app-foss-arm64-v8a-release.apk", select(true, release("4.5.0", apks)).apkUrl)
    }

    @Test
    fun ignoresDraftAndPrerelease() {
        val info = select(false, release("6.0.0", apks, draft = true), release("5.0.0", apks, prerelease = true), release("4.5.0", apks))
        assertEquals("4.5.0", info.latestVersion)
    }

    @Test
    fun comparesVersions() {
        assertTrue(UpdateChecker.isNewer("4.10.0", "4.9.6"))
        assertTrue(UpdateChecker.isNewer("4.9.6", "4.3.0-foss"))
        assertFalse(UpdateChecker.isNewer("4.3.0", "4.3.0-foss"))
    }

    @Test
    fun cleansReleaseNotes() {
        val body = "**Español**\n\n**Notas**\n\n  Parche.\n\n  • Fluidez: menos\n  cargas.\n• `Red`: ok\n——————\n______\n**English\n**\nPatch."
        assertEquals(listOf("Parche.", "Fluidez: menos cargas.", "Red: ok"), UpdateNotificationHelper.releaseHighlights(body))
    }
}
