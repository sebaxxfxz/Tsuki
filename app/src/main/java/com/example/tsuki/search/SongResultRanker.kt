package com.example.tsuki.search

import com.example.tsuki.domain.model.MediaTrack
import kotlin.math.abs
import kotlin.math.log10

object SongResultRanker {

    private const val UNKNOWN_PLAYS_SCORE = 5.0
    private const val EXACT_TITLE_BONUS = 2.0
    private const val ALTERNATE_VERSION_PENALTY = 2.0
    private const val MIN_PARTIAL_SHARE = 0.5
    private const val SERVER_POSITION_WEIGHT = 0.05
    private const val SAME_RECORDING_TOLERANCE_MS = 10_000L

    private val nonWordRegex = Regex("[^\\p{L}\\p{N}]+")
    private val featuringRegex = Regex("[(\\[]\\s*(feat|ft|featuring|con|with)\\b[^)\\]]*[)\\]]|\\s(feat|ft)\\.?\\s.*$")
    private val versionSuffixRegex = Regex("[(\\[].*|\\s[-–—]\\s.*")
    private val connectorWords = setOf("de", "del", "la", "el", "y", "and", "the", "by", "x", "ft", "feat", "con", "with")
    private val versionWords = setOf(
        "karaoke", "cover", "tribute", "instrumental", "remix", "live", "vivo", "acoustic", "acustico", "acustica",
        "piano", "sped", "slowed", "nightcore", "reverb", "lofi", "workout", "8d"
    )
    private val imitationWords = setOf("karaoke", "tribute")

    fun rank(query: String, songs: List<MediaTrack>): List<MediaTrack> {
        val queryWords = words(fold(query))
        val unique = songs.groupBy { it.videoId ?: it.id }.values.map { copies -> copies.maxWith(compareBy({ it.viewCount }, { it.durationMs })) }
        if (queryWords.isEmpty()) return collapse(unique)
        val (matching, others) = unique.withIndex().partition { isRelevant(queryWords, it.value) }
        val ordered = matching.sortedWith(
            compareByDescending<IndexedValue<MediaTrack>> { matchedShare(queryWords, it.value) }
                .thenByDescending { score(queryWords, it.value) - it.index * SERVER_POSITION_WEIGHT }
        )
        return collapse((ordered + others.sortedBy { it.value.viewCount == 0L }).map { it.value })
    }

    fun collapse(songs: List<MediaTrack>): List<MediaTrack> {
        val kept = LinkedHashMap<String, MutableList<MediaTrack>>()
        return songs.filter { song ->
            val sameName = kept.getOrPut(recordingKey(song)) { mutableListOf() }
            val repeated = sameName.any { isSameRecording(it, song) }
            if (!repeated) sameName.add(song)
            !repeated
        }
    }

    fun isNamedInQuery(query: String, song: MediaTrack): Boolean {
        val queryWords = words(fold(query))
        return hasExactTitle(queryWords, song) && matchedShare(queryWords, song) >= MIN_PARTIAL_SHARE
    }

    private fun isRelevant(queryWords: List<String>, song: MediaTrack): Boolean {
        val share = matchedShare(queryWords, song)
        return share == 1.0 || (share >= MIN_PARTIAL_SHARE && hasExactTitle(queryWords, song))
    }

    private fun hasExactTitle(queryWords: List<String>, song: MediaTrack): Boolean {
        val titleWords = words(coreTitle(song))
        return titleWords.isNotEmpty() && queryWords.containsAll(titleWords)
    }

    private fun matchedShare(queryWords: List<String>, song: MediaTrack): Double {
        val available = words(fold("${song.title} ${song.artist} ${song.album}"))
        val required = queryWords.filterNot { it in connectorWords }.ifEmpty { queryWords }
        if (required.isEmpty()) return 0.0
        val matched = required.count { word -> available.any { it == word || (word.length >= 3 && it.startsWith(word)) } }
        return matched.toDouble() / required.size
    }

    private fun score(queryWords: List<String>, song: MediaTrack): Double {
        val plays = if (song.viewCount > 0L) log10(song.viewCount.toDouble()) else UNKNOWN_PLAYS_SCORE
        val exact = if (hasExactTitle(queryWords, song)) EXACT_TITLE_BONUS else 0.0
        val penalty = if (isAlternateVersion(queryWords, song)) ALTERNATE_VERSION_PENALTY else 0.0
        return plays + exact - penalty
    }

    private fun isAlternateVersion(queryWords: List<String>, song: MediaTrack): Boolean {
        val suffix = versionSuffixRegex.find(coreTitle(song))?.value.orEmpty()
        return words(suffix).any { it in versionWords && it !in queryWords } ||
            words(fold(song.artist)).any { it in imitationWords && it !in queryWords }
    }

    private fun isSameRecording(a: MediaTrack, b: MediaTrack): Boolean =
        a.durationMs <= 0L || b.durationMs <= 0L || abs(a.durationMs - b.durationMs) <= SAME_RECORDING_TOLERANCE_MS

    private fun recordingKey(song: MediaTrack): String {
        val title = words(coreTitle(song)).joinToString(" ").ifEmpty { song.videoId ?: song.id }
        return "$title|${fold(song.artist.substringBefore(","))}"
    }

    private fun coreTitle(song: MediaTrack): String = featuringRegex.replace(fold(song.title), "").trim()

    private fun words(folded: String): List<String> = folded.split(nonWordRegex).filter { it.isNotEmpty() }

    private fun fold(text: String): String = SearchQueryPolicy.foldForMatch(SearchQueryPolicy.normalize(text))
}
