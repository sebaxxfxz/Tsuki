package com.example.tsuki.ui.player.subtitle

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class SubtitleStyle(
    val fontSizeSp: Float = 14f,
    val bottomPaddingDp: Float = 48f,
    val backgroundAlpha: Float = 0.6f
)

private val TIMESTAMP_REGEX = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{3})""")
private val ARROW_SPLIT_REGEX = Regex("""\s*-->\s*""")
private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
private val NUMERIC_ENTITY_REGEX = Regex("""&#(\d+);""")
private val HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")
private val MULTI_SPACE_REGEX = Regex("""[ \t]+""")

fun parseVttToCues(vtt: String): List<SubtitleCue> {
    if (vtt.isBlank()) return emptyList()

    val lines = vtt.replace("\r\n", "\n").replace('\r', '\n').lines()
    val cues = mutableListOf<SubtitleCue>()

    var i = 0
    val total = lines.size

    fun parseTimestamp(token: String): Long? {
        val match = TIMESTAMP_REGEX.find(token.trim()) ?: return null
        val hours = match.groupValues[1].ifEmpty { "0" }.toLong()
        val minutes = match.groupValues[2].toLong()
        val seconds = match.groupValues[3].toLong()
        val millis = match.groupValues[4].toLong()
        return ((hours * 60 + minutes) * 60 + seconds) * 1000L + millis
    }

    while (i < total) {
        val line = lines[i].trim()

        if (line.isEmpty() || line.startsWith("WEBVTT")) {
            i++
            continue
        }

        if (line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
            i++
            while (i < total && lines[i].trim().isNotEmpty()) {
                i++
            }
            continue
        }

        if (line.contains("-->")) {
            val arrowParts = line.split(ARROW_SPLIT_REGEX)
            if (arrowParts.size >= 2) {
                val start = parseTimestamp(arrowParts[0])
                val end = parseTimestamp(arrowParts[1])

                if (start != null && end != null && end >= start) {
                    i++
                    val textBuilder = StringBuilder()
                    while (i < total && lines[i].trim().isNotEmpty() && !lines[i].contains("-->")) {
                        if (i + 1 < total && lines[i + 1].contains("-->")) {
                            break
                        }
                        val payloadLine = lines[i].trim()
                        if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                        textBuilder.append(payloadLine)
                        i++
                    }

                    val rawText = textBuilder.toString()
                    val cleaned = cleanSubtitleText(rawText)
                    if (cleaned.isNotEmpty()) {
                        cues.add(SubtitleCue(start, end, cleaned))
                    }
                    continue
                }
            }
        }

        i++
    }

    return cues.sortedWith(compareBy({ it.startMs }, { it.endMs }))
}

private fun cleanSubtitleText(raw: String): String {
    val withoutTags = raw.replace(HTML_TAG_REGEX, "")
    val decoded = withoutTags
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .let { s ->
            NUMERIC_ENTITY_REGEX.replace(s) { match ->
                val code = match.groupValues[1].toIntOrNull()
                if (code != null && code in 1..0x10FFFF) {
                    Character.toChars(code).concatToString()
                } else match.value
            }
        }
        .let { s ->
            HEX_ENTITY_REGEX.replace(s) { match ->
                val code = match.groupValues[1].toIntOrNull(16)
                if (code != null && code in 1..0x10FFFF) {
                    Character.toChars(code).concatToString()
                } else match.value
            }
        }

    return decoded
        .lines()
        .map { line ->
            line.trim().replace(MULTI_SPACE_REGEX, " ")
        }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
}
