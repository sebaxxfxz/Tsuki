package com.example.tsuki.data.local

object ArtistNameNormalizer {

    private val separatorRegex = Regex("\\s*[•·|]\\s*")
    private val yearRegex = Regex("^\\d{4}$")
    private val durationRegex = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")
    private val countRegex = Regex(
        "^\\d+([.,]\\d+)?\\s*[kmb]?\\s*(vistas|visualizaciones|views|reproducciones|plays|canciones|songs|oyentes|listeners|suscriptores|subscribers)?$",
        RegexOption.IGNORE_CASE
    )
    private val topicSuffixRegex = Regex("\\s*[-–—]\\s*(Topic|Tema)$", RegexOption.IGNORE_CASE)

    private val typeLabels = setOf(
        "canción", "cancion", "song", "video", "vídeo", "álbum", "album",
        "sencillo", "single", "ep", "playlist", "lista", "podcast",
        "episodio", "episode", "en vivo", "live", "video musical",
        "music video", "audio", "radio"
    )

    private val genericLabels = setOf(
        "youtube", "youtube music", "desconocido", "unknown",
        "various artists", "artistas varios"
    )

    private val metricWords = listOf(
        "vistas", "views", "reproducciones", "plays",
        "canciones", "songs", "oyentes", "listeners"
    )

    fun extractPrimaryArtist(rawArtist: String?, album: String? = null): String {
        if (rawArtist.isNullOrBlank()) return ""
        val parts = rawArtist.split(separatorRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ""

        val filtered = parts.filter { !isNonArtistSegment(it) }
        if (filtered.isEmpty()) return ""

        val cleanAlbum = album?.trim().orEmpty()
        val withoutAlbum = if (cleanAlbum.isNotBlank() && filtered.size > 1) {
            filtered.filterNot { it.equals(cleanAlbum, ignoreCase = true) }.ifEmpty { filtered }
        } else {
            filtered
        }

        val candidate = withoutAlbum.firstOrNull().orEmpty()
            .replace(topicSuffixRegex, "")
            .trim()
        val lower = candidate.lowercase()
        if (candidate.isBlank() || lower in typeLabels || lower in genericLabels) return ""
        return candidate
    }

    fun canonicalKey(artist: String): String = artist.trim().lowercase()

    private fun isNonArtistSegment(segment: String): Boolean {
        val trimmed = segment.trim()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase()
        if (lower in typeLabels || lower in genericLabels) return true
        if (yearRegex.matches(trimmed) || durationRegex.matches(trimmed) || countRegex.matches(trimmed)) return true
        if (metricWords.any { word -> lower.contains(word) && trimmed.any { it.isDigit() } }) return true
        return false
    }
}
