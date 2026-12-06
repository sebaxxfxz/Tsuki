package com.example.tsuki.data.scrobble

import java.security.MessageDigest

object LastFmSignatureHelper {

    private val EXCLUDED_KEYS = setOf("format", "callback", "api_sig")

    fun generateSignature(params: Map<String, String>, secret: String): String {
        val sorted = params.filterKeys { it !in EXCLUDED_KEYS }.toSortedMap()
        val buffer = StringBuilder()
        for ((key, value) in sorted) {
            buffer.append(key).append(value)
        }
        buffer.append(secret)
        val md5 = MessageDigest.getInstance("MD5")
        val bytes = md5.digest(buffer.toString().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }
}
