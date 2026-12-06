package com.example.tsuki.artist

import com.example.tsuki.domain.model.MediaTrack
import java.text.Normalizer
import java.util.Locale

object ArtistReleaseClassifier {

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val compilationWordRegex = Regex("\\b(compilation|compilations|recopilatorio|recopilatorios|recopilacion|recopilaciones)\\b")
    private val albumWordRegex = Regex("\\b(album|albums|albumes)\\b")
    private val singleWordRegex = Regex("\\b(single|singles|sencillo|sencillos)\\b")
    private val epWordRegex = Regex("\\b(ep|eps)\\b")

    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return combiningMarksRegex.replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .trim()
    }

    fun classify(sectionTitle: String, subtitle: String?): ArtistReleaseKind {
        val normTitle = normalize(sectionTitle)
        val normSub = subtitle?.let { normalize(it) }.orEmpty()

        if (normTitle.isNotEmpty()) {
            if (compilationWordRegex.containsMatchIn(normTitle)) {
                return ArtistReleaseKind.COMPILATION
            }
            val titleHasSingle = singleWordRegex.containsMatchIn(normTitle)
            val titleHasEp = epWordRegex.containsMatchIn(normTitle)
            val titleHasAlbum = albumWordRegex.containsMatchIn(normTitle)

            if (titleHasSingle || titleHasEp) {
                if (normSub.isNotEmpty()) {
                    if (epWordRegex.containsMatchIn(normSub) && !singleWordRegex.containsMatchIn(normSub)) {
                        return ArtistReleaseKind.EP
                    }
                    if (singleWordRegex.containsMatchIn(normSub)) {
                        return ArtistReleaseKind.SINGLE
                    }
                }
                return if (titleHasEp && !titleHasSingle) ArtistReleaseKind.EP else ArtistReleaseKind.SINGLE
            }
            if (titleHasAlbum) {
                return ArtistReleaseKind.ALBUM
            }
        }

        if (normSub.isNotEmpty()) {
            if (compilationWordRegex.containsMatchIn(normSub)) {
                return ArtistReleaseKind.COMPILATION
            }
            if (epWordRegex.containsMatchIn(normSub) && !singleWordRegex.containsMatchIn(normSub)) {
                return ArtistReleaseKind.EP
            }
            if (singleWordRegex.containsMatchIn(normSub)) {
                return ArtistReleaseKind.SINGLE
            }
            if (albumWordRegex.containsMatchIn(normSub)) {
                return ArtistReleaseKind.ALBUM
            }
        }

        return ArtistReleaseKind.OTHER
    }

    fun dedupeReleases(releases: List<ArtistRelease>): List<ArtistRelease> {
        val seen = HashSet<String>(releases.size)
        val out = ArrayList<ArtistRelease>(releases.size)
        for (release in releases) {
            val id = release.album.browseId
            if (id.isNotBlank() && seen.add(id)) {
                out.add(release)
            }
        }
        return out
    }

    fun normalizeTopSongs(songs: List<MediaTrack>, limit: Int = 25): List<MediaTrack> {
        val seen = HashSet<String>(songs.size)
        val out = ArrayList<MediaTrack>(minOf(songs.size, limit))
        for (track in songs) {
            val key = track.videoId?.takeIf { it.isNotBlank() } ?: track.id
            if (key.isNotBlank() && seen.add(key)) {
                out.add(track)
                if (out.size >= limit) break
            }
        }
        return out
    }
}
