package com.example.tsuki.network

import java.util.Locale
import kotlin.math.abs

object VideoStreamSelector {

    private val REGION_LANGUAGE_MAP = mapOf(
        "es-419" to "Español (Latinoamérica)",
        "es-es" to "Español (España)",
        "es-us" to "Español (EE.UU.)",
        "es-mx" to "Español (México)",
        "es-ar" to "Español (Argentina)",
        "es-co" to "Español (Colombia)",
        "es" to "Español",
        "en-us" to "Inglés (EE.UU.)",
        "en-gb" to "Inglés (Reino Unido)",
        "en" to "Inglés",
        "pt-br" to "Portugués (Brasil)",
        "pt-pt" to "Portugués (Portugal)",
        "pt" to "Portugués",
        "fr-ca" to "Francés (Canadá)",
        "fr" to "Francés",
        "de" to "Alemán",
        "it" to "Italiano",
        "ja" to "Japonés",
        "ko" to "Coreano",
        "zh-hans" to "Chino (Simplificado)",
        "zh-cn" to "Chino (Simplificado)",
        "zh-hant" to "Chino (Tradicional)",
        "zh-tw" to "Chino (Tradicional)",
        "zh" to "Chino",
        "hi" to "Hindi",
        "ru" to "Ruso",
        "ar" to "Árabe",
        "id" to "Indonesio",
        "vi" to "Vietnamita",
        "th" to "Tailandés",
        "tr" to "Turco",
        "pl" to "Polaco",
        "nl" to "Neerlandés",
        "uk" to "Ucraniano",
        "bn" to "Bengalí",
        "fil" to "Filipino",
        "tl" to "Filipino",
        "ms" to "Malayo",
        "ro" to "Rumano",
        "sv" to "Sueco",
        "cs" to "Checo",
        "el" to "Griego",
        "he" to "Hebreo",
        "hu" to "Húngaro",
        "ta" to "Tamil",
        "te" to "Telugu",
        "ur" to "Urdu"
    )

    private val CLEAN_ROLE_REGEX = Regex(
        "\\s*(?:\\((?:original|dubbed|doblado|auto[- ]?dubbed|doblaje autom[áa]tico)\\)|\\b(?:original|auto[- ]?dubbed|doblado)\\b)\\s*",
        RegexOption.IGNORE_CASE
    )

    private val RESOLUTION_REGEX = Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE)

    fun normalizeAudioLanguageTag(localeTag: String?, trackId: String?): String {
        val fromTrackId = trackId
            ?.trim()
            ?.substringBefore('.')
            ?.removePrefix("A_")
            ?.replace('_', '-')
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }

        val raw = fromTrackId
            ?: localeTag?.trim()?.replace('_', '-')?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
            ?: return ""

        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower == "in" -> "id"
            lower.startsWith("in-") -> "id-" + lower.removePrefix("in-")
            lower == "iw" -> "he"
            lower.startsWith("iw-") -> "he-" + lower.removePrefix("iw-")
            else -> lower
        }
    }

    fun isAutoDubbedTrack(trackName: String?, trackId: String?): Boolean {
        val name = trackName?.lowercase(Locale.ROOT) ?: ""
        val id = trackId?.lowercase(Locale.ROOT) ?: ""
        return name.contains("auto-dub") ||
            name.contains("autodub") ||
            name.contains("auto dubbed") ||
            name.contains("doblaje automático") ||
            name.contains("doblaje automatico") ||
            name.contains("doblado automáticamente") ||
            name.contains("doblado automaticamente") ||
            name.contains("traducción automática") ||
            name.contains("traduccion automatica") ||
            id.contains(".10") ||
            id.contains("auto")
    }

    fun formatAudioTrackLabel(
        trackName: String?,
        trackId: String?,
        localeTag: String?,
        isOriginal: Boolean,
        isAutoDubbed: Boolean,
        index: Int
    ): String {
        val tag = normalizeAudioLanguageTag(localeTag, trackId)
        val cleanedTrackName = trackName
            ?.let { CLEAN_ROLE_REGEX.replace(it, " ").trim() }
            ?.takeIf { it.isNotBlank() }

        var baseName: String? = if (tag.isNotEmpty()) REGION_LANGUAGE_MAP[tag] else null

        if (baseName == null && tag.contains('-')) {
            try {
                val loc = Locale.forLanguageTag(tag)
                val disp = loc.getDisplayName(Locale("es")).trim()
                if (disp.isNotBlank() && !disp.equals(tag, ignoreCase = true) && !disp.equals("und", ignoreCase = true)) {
                    baseName = disp.replaceFirstChar { it.uppercase() }
                }
            } catch (_: Exception) {}
        }

        if (baseName == null && tag.isNotEmpty()) {
            baseName = REGION_LANGUAGE_MAP[tag.substringBefore('-')]
        }

        if (baseName == null && tag.isNotEmpty()) {
            try {
                val loc = Locale.forLanguageTag(tag)
                val disp = loc.getDisplayLanguage(Locale("es")).trim()
                if (disp.isNotBlank() && !disp.equals(tag, ignoreCase = true) && !disp.equals("und", ignoreCase = true)) {
                    baseName = disp.replaceFirstChar { it.uppercase() }
                }
            } catch (_: Exception) {}
        }

        if (baseName == null && cleanedTrackName != null) {
            baseName = cleanedTrackName
        }

        if (baseName.isNullOrBlank()) {
            baseName = if (isOriginal) "Audio original" else "Pista ${index + 1}"
        }

        return when {
            isOriginal -> if (baseName.contains("Original", ignoreCase = true)) baseName else "$baseName (Original)"
            isAutoDubbed -> "$baseName (Doblaje auto)"
            else -> "$baseName (Doblado)"
        }
    }

    fun buildTrackKey(
        languageCode: String,
        isOriginal: Boolean,
        isAutoDubbed: Boolean,
        fallbackLabel: String
    ): String {
        val base = languageCode.lowercase(Locale.ROOT).ifBlank { fallbackLabel.lowercase(Locale.ROOT) }
        val role = when {
            isOriginal -> "orig"
            isAutoDubbed -> "autodub"
            else -> "dub"
        }
        return "${base}_$role"
    }

    fun formatQualityLabel(
        height: Int,
        fps: Int,
        isHdr: Boolean,
        rawResolution: String?
    ): String {
        if (height <= 0) return rawResolution?.takeIf { it.isNotBlank() } ?: "Video"
        val fpsPart = if (fps >= 48) fps.toString() else ""
        val hdrPart = if (isHdr) " HDR" else ""
        return "${height}p$fpsPart$hdrPart"
    }

    fun codecPriority(codec: String?): Int {
        val c = codec?.lowercase(Locale.ROOT) ?: return 1
        return when {
            c.contains("avc1") || c.contains("h264") || c.contains("avc") -> 3
            c.contains("vp9") || c.contains("vp09") -> 2
            c.contains("av01") || c.contains("av1") -> 0
            else -> 1
        }
    }

    fun pickPreferredStreamForLabel(candidates: List<QualityOption>): QualityOption? {
        if (candidates.isEmpty()) return null
        return candidates.maxWithOrNull(
            compareBy<QualityOption> { codecPriority(it.codec) }
                .thenBy { it.bitrate }
        )
    }

    fun selectQualityOption(
        qualities: List<QualityOption>,
        preferredLabel: String,
        isDataSaver: Boolean,
        isMetered: Boolean
    ): QualityOption? {
        if (qualities.isEmpty()) return null
        if (isDataSaver) {
            val capped = qualities.filter { it.height in 1..480 }
            if (!preferredLabel.equals("Auto", ignoreCase = true)) {
                val targetHeight = RESOLUTION_REGEX.find(preferredLabel)?.groupValues?.get(1)?.toIntOrNull()
                if (targetHeight != null && targetHeight <= 480) {
                    capped.firstOrNull { it.label.equals(preferredLabel, ignoreCase = true) }?.let { return it }
                    val prefersHighFps = preferredLabel.contains("p60", ignoreCase = true) ||
                        preferredLabel.contains("60fps", ignoreCase = true)
                    val belowTarget = capped.filter { it.height in 1..targetHeight }
                    if (belowTarget.isNotEmpty()) {
                        return belowTarget.maxWithOrNull(
                            compareBy<QualityOption> { it.height }
                                .thenBy { if (prefersHighFps) it.fps else if (it.fps <= 30) 1 else 0 }
                                .thenBy { it.bitrate }
                        )
                    }
                }
            }
            return capped
                .maxWithOrNull(compareBy<QualityOption> { it.height }.thenBy { it.fps }.thenBy { it.bitrate })
                ?: qualities.minByOrNull { if (it.height > 0) it.height else Int.MAX_VALUE }
        }
        if (preferredLabel.equals("Auto", ignoreCase = true)) {
            val maxHeight = if (isMetered) 720 else 1080
            val pool = qualities.filter { it.height in 1..maxHeight }
            val sdrPool = pool.filter { !it.isHdr }.ifEmpty { pool }
            return sdrPool
                .maxWithOrNull(
                    compareBy<QualityOption> { it.height }
                        .thenBy { it.fps }
                        .thenBy { codecPriority(it.codec) }
                        .thenBy { it.bitrate }
                )
                ?: qualities.minByOrNull { if (it.height > 0) it.height else Int.MAX_VALUE }
        }

        qualities.firstOrNull { it.label.equals(preferredLabel, ignoreCase = true) }?.let { return it }

        val targetHeight = RESOLUTION_REGEX.find(preferredLabel)?.groupValues?.get(1)?.toIntOrNull()
        if (targetHeight != null) {
            val prefersHighFps = preferredLabel.contains("p60", ignoreCase = true) ||
                preferredLabel.contains("60fps", ignoreCase = true)
            val candidates = qualities.filter { it.height in 1..targetHeight }
            if (candidates.isNotEmpty()) {
                return candidates.maxWithOrNull(
                    compareBy<QualityOption> { it.height }
                        .thenBy { if (prefersHighFps) it.fps else if (it.fps <= 30) 1 else 0 }
                        .thenBy { it.bitrate }
                )
            }
            return qualities.minByOrNull { if (it.height > 0) abs(it.height - targetHeight) else Int.MAX_VALUE }
        }

        return qualities.firstOrNull()
    }

    fun selectAudioTrackOption(
        tracks: List<AudioTrackOption>,
        preferredLang: String,
        deviceLocaleTag: String = Locale.getDefault().toLanguageTag()
    ): AudioTrackOption? {
        if (tracks.isEmpty()) return null
        val pref = preferredLang.trim().lowercase(Locale.ROOT).replace('_', '-')
        if (pref.isBlank() || pref == "original") {
            return tracks.firstOrNull { it.isOriginal } ?: tracks.firstOrNull()
        }

        val targetTag = if (pref == "device") deviceLocaleTag.lowercase(Locale.ROOT).replace('_', '-') else pref
        val targetPrimary = targetTag.substringBefore('-')

        tracks
            .filter { it.languageCode.lowercase(Locale.ROOT).replace('_', '-') == targetTag }
            .minByOrNull { if (it.isAutoDubbed) 1 else 0 }
            ?.let { return it }

        if (targetTag == "es-419") {
            val latamTags = setOf("es-mx", "es-us", "es-ar", "es-co", "es-cl", "es-pe", "es")
            tracks
                .filter { it.languageCode.lowercase(Locale.ROOT).replace('_', '-') in latamTags }
                .minByOrNull { if (it.isAutoDubbed) 1 else 0 }
                ?.let { return it }
        }

        tracks
            .filter { it.languageCode.lowercase(Locale.ROOT).replace('_', '-').substringBefore('-') == targetPrimary }
            .minByOrNull { if (it.isAutoDubbed) 1 else 0 }
            ?.let { return it }

        return tracks.firstOrNull { it.isOriginal } ?: tracks.firstOrNull()
    }
}
