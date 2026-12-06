package com.example.tsuki.crash

import com.example.tsuki.data.backup.DataStoreBackupHelper

object CrashSanitizer {

    private const val MAX_LOG_LENGTH = 128 * 1024
    private const val REDACTED_MARKER = "<redacted>"

    private val SENSITIVE_HEADERS_PATTERN = Regex(
        "(?im)(\\b(?:authorization|cookie|set-cookie|client-token|x-csrf-token|x-goog-api-key)\\s*[:=]\\s*)[^\\r\\n]+"
    )

    private val SENSITIVE_URL_PARAM_PATTERN = Regex(
        "(?i)([?&](?:visitorData|poToken|poTokenGvs|poTokenPlayer|token|api_?key|key|password|secret)=)[^&\\s\"'\\r\\n]+"
    )

    private val SENSITIVE_KV_PAIR_PATTERN = Regex(
        "(?im)(\\b(?:password|secret|token|visitor_?data|po_?token|api_?key|session_?id|access_?token)\\s*[:=]\\s*)(?!<redacted>)(?:(\"[^\"]*\"|'[^']*')|([^\\s\"',;}{)&]+))"
    )

    private val SENSITIVE_JSON_FIELD_PATTERN = Regex(
        "(?i)\"([^\"]*(?:cookie|token|secret|password|visitordata|potoken|datasyncid)[^\"]*)\"\\s*:\\s*\"[^\"]*\""
    )

    fun sanitize(rawText: String?): String {
        val initial: String = rawText ?: return ""
        if (initial.isEmpty()) return ""
        var text: String = if (initial.length > MAX_LOG_LENGTH) {
            initial.take(MAX_LOG_LENGTH) + "\n... [TRUNCATED]"
        } else {
            initial
        }
        text = SENSITIVE_HEADERS_PATTERN.replace(text) { match ->
            "${match.groupValues[1]}$REDACTED_MARKER"
        }
        text = SENSITIVE_KV_PAIR_PATTERN.replace(text) { match ->
            "${match.groupValues[1]}$REDACTED_MARKER"
        }
        text = SENSITIVE_JSON_FIELD_PATTERN.replace(text) { match ->
            "\"${match.groupValues[1]}\": \"$REDACTED_MARKER\""
        }
        for (key in DataStoreBackupHelper.SENSITIVE_PREFERENCE_KEYS) {
            val keyPattern = Regex("(?i)(\\b${Regex.escape(key)}\\s*[:=]\\s*)(?!<redacted>)(?:(\"[^\"]*\"|'[^']*')|([^\\s\"',;}{)&]+))")
            text = keyPattern.replace(text) { match ->
                "${match.groupValues[1]}$REDACTED_MARKER"
            }
            val jsonPattern = Regex("(?i)\"(${Regex.escape(key)})\"\\s*:\\s*\"[^\"]*\"")
            text = jsonPattern.replace(text) { match ->
                "\"${match.groupValues[1]}\": \"$REDACTED_MARKER\""
            }
        }
        text = SENSITIVE_URL_PARAM_PATTERN.replace(text) { match ->
            "${match.groupValues[1]}$REDACTED_MARKER"
        }
        if (text.length > MAX_LOG_LENGTH) {
            val base = if (text.endsWith("... [TRUNCATED]")) {
                text.removeSuffix("\n... [TRUNCATED]").removeSuffix("... [TRUNCATED]")
            } else {
                text
            }
            text = base.take(MAX_LOG_LENGTH) + "\n... [TRUNCATED]"
        }
        return text
    }
}
