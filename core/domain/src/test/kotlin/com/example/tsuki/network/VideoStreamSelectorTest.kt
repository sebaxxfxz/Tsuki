package com.example.tsuki.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoStreamSelectorTest {

    @Test
    fun formatAudioTrackLabel_keepsDistinctDubbedLanguagesWithoutCollisions() {
        val enOrig = VideoStreamSelector.formatAudioTrackLabel("English original", "en-US.4", "en", true, false, 0)
        val esLatam = VideoStreamSelector.formatAudioTrackLabel("Spanish (Latin America)", "es-419.3", "es", false, false, 1)
        val esSpain = VideoStreamSelector.formatAudioTrackLabel("Spanish (Spain)", "es-ES.3", "es", false, false, 2)
        val idTrack = VideoStreamSelector.formatAudioTrackLabel("Indonesian", "id.3", "id", false, false, 3)
        val jaTrack = VideoStreamSelector.formatAudioTrackLabel("Japanese", "ja.3", "ja", false, false, 4)
        val ptBr = VideoStreamSelector.formatAudioTrackLabel("Portuguese (Brazil)", "pt-BR.3", "pt", false, false, 5)
        val frTrack = VideoStreamSelector.formatAudioTrackLabel("French", "fr.3", "fr", false, false, 6)
        val zhHans = VideoStreamSelector.formatAudioTrackLabel("Chinese", "zh-Hans.3", "zh", false, false, 7)

        assertEquals("Inglés (EE.UU.) (Original)", enOrig)
        assertEquals("Español (Latinoamérica) (Doblado)", esLatam)
        assertEquals("Español (España) (Doblado)", esSpain)
        assertEquals("Indonesio (Doblado)", idTrack)
        assertEquals("Japonés (Doblado)", jaTrack)
        assertEquals("Portugués (Brasil) (Doblado)", ptBr)
        assertEquals("Francés (Doblado)", frTrack)
        assertEquals("Chino (Simplificado) (Doblado)", zhHans)

        val autoDub = VideoStreamSelector.formatAudioTrackLabel("Spanish (auto-dubbed)", "es-419.10", "es", false, true, 8)
        assertTrue(VideoStreamSelector.isAutoDubbedTrack("Spanish (auto-dubbed)", "es-419.10"))
        assertEquals("Español (Latinoamérica) (Doblaje auto)", autoDub)
        assertFalse(VideoStreamSelector.isAutoDubbedTrack("Spanish (Latin America)", "es-419.3"))
    }

    @Test
    fun selectAudioTrackOption_resolvesOriginalLatamDeviceAndFallback() {
        val tracks = listOf(
            AudioTrackOption("Inglés (EE.UU.) (Original)", "url_en", 128000, isOriginal = true, languageCode = "en-us", trackKey = "en-us_orig"),
            AudioTrackOption("Español (España) (Doblado)", "url_es_es", 128000, isOriginal = false, languageCode = "es-es", trackKey = "es-es_dub"),
            AudioTrackOption("Español (Latinoamérica) (Doblado)", "url_es_419", 128000, isOriginal = false, languageCode = "es-419", trackKey = "es-419_dub"),
            AudioTrackOption("Portugués (Brasil) (Doblado)", "url_pt_br", 128000, isOriginal = false, languageCode = "pt-br", trackKey = "pt-br_dub")
        )

        assertEquals("url_en", VideoStreamSelector.selectAudioTrackOption(tracks, "original")?.url)
        assertEquals("url_es_419", VideoStreamSelector.selectAudioTrackOption(tracks, "es-419")?.url)
        assertEquals("url_pt_br", VideoStreamSelector.selectAudioTrackOption(tracks, "device", deviceLocaleTag = "pt-BR")?.url)
        assertEquals("url_en", VideoStreamSelector.selectAudioTrackOption(tracks, "de")?.url)

        val latamFallbackTracks = listOf(
            AudioTrackOption("Inglés (Original)", "url_en", 128000, isOriginal = true, languageCode = "en", trackKey = "en_orig"),
            AudioTrackOption("Español (España) (Doblado)", "url_es_es", 128000, isOriginal = false, languageCode = "es-es", trackKey = "es-es_dub"),
            AudioTrackOption("Español (México) (Doblado)", "url_es_mx", 128000, isOriginal = false, languageCode = "es-mx", trackKey = "es-mx_dub")
        )
        assertEquals("url_es_mx", VideoStreamSelector.selectAudioTrackOption(latamFallbackTracks, "es-419")?.url)
    }

    @Test
    fun selectQualityOption_handlesAutoDataSaverMeteredAndExplicit() {
        val qualities = listOf(
            QualityOption("2160p60", "u2160", 20000000, 2160, isVideoOnly = true, fps = 60),
            QualityOption("1080p60", "u1080_60", 8000000, 1080, isVideoOnly = true, fps = 60),
            QualityOption("1080p", "u1080", 4000000, 1080, isVideoOnly = true, fps = 30),
            QualityOption("720p", "u720", 2000000, 720, isVideoOnly = true, fps = 30),
            QualityOption("480p", "u480", 1000000, 480, isVideoOnly = true, fps = 30),
            QualityOption("144p", "u144", 200000, 144, isVideoOnly = true, fps = 30)
        )

        val wifiAuto = VideoStreamSelector.selectQualityOption(qualities, "Auto", isDataSaver = false, isMetered = false)
        assertNotNull(wifiAuto)
        assertEquals("1080p60", wifiAuto?.label)

        val meteredAuto = VideoStreamSelector.selectQualityOption(qualities, "Auto", isDataSaver = false, isMetered = true)
        assertEquals("720p", meteredAuto?.label)

        val saverAuto = VideoStreamSelector.selectQualityOption(qualities, "Auto", isDataSaver = true, isMetered = false)
        assertEquals("480p", saverAuto?.label)

        assertEquals("1080p", VideoStreamSelector.selectQualityOption(qualities, "1080p", false, false)?.label)
        assertEquals("144p", VideoStreamSelector.selectQualityOption(qualities, "144p", false, false)?.label)

        val below2160 = qualities.filter { it.height <= 1080 }
        assertEquals("1080p", VideoStreamSelector.selectQualityOption(below2160, "2160p", false, false)?.label)

        assertEquals("1080p60", VideoStreamSelector.formatQualityLabel(1080, 60, false, null))
        assertEquals("1080p", VideoStreamSelector.formatQualityLabel(1080, 30, false, null))
        assertEquals("2160p60 HDR", VideoStreamSelector.formatQualityLabel(2160, 60, true, null))
    }

    @Test
    fun selectQualityOption_saverCapsExplicitHighAndKeepsExplicitLow() {
        val qualities = listOf(
            QualityOption("1080p60", "u1080_60", 8000000, 1080, isVideoOnly = true, fps = 60),
            QualityOption("1080p", "u1080", 4000000, 1080, isVideoOnly = true, fps = 30),
            QualityOption("720p", "u720", 2000000, 720, isVideoOnly = true, fps = 30),
            QualityOption("480p", "u480", 1000000, 480, isVideoOnly = true, fps = 30),
            QualityOption("360p", "u360", 600000, 360, isVideoOnly = true, fps = 30),
            QualityOption("144p", "u144", 200000, 144, isVideoOnly = true, fps = 30)
        )

        assertEquals("480p", VideoStreamSelector.selectQualityOption(qualities, "1080p", isDataSaver = true, isMetered = false)?.label)
        assertEquals("480p", VideoStreamSelector.selectQualityOption(qualities, "2160p", isDataSaver = true, isMetered = false)?.label)
        assertEquals("144p", VideoStreamSelector.selectQualityOption(qualities, "144p", isDataSaver = true, isMetered = false)?.label)
        assertEquals("360p", VideoStreamSelector.selectQualityOption(qualities, "360p", isDataSaver = true, isMetered = false)?.label)

        val onlyHigh = listOf(
            QualityOption("1080p", "u1080", 4000000, 1080, isVideoOnly = true, fps = 30),
            QualityOption("720p", "u720", 2000000, 720, isVideoOnly = true, fps = 30)
        )
        assertEquals("720p", VideoStreamSelector.selectQualityOption(onlyHigh, "1080p", isDataSaver = true, isMetered = false)?.label)
    }

    @Test
    fun pickPreferredStreamForLabel_prefersHardwareCodecsOverAv1() {
        val candidates = listOf(
            QualityOption("1080p", "u_av1", 9000000, 1080, isVideoOnly = true, fps = 30, codec = "av01.0.08M.08"),
            QualityOption("1080p", "u_vp9", 4500000, 1080, isVideoOnly = true, fps = 30, codec = "vp9"),
            QualityOption("1080p", "u_avc", 3800000, 1080, isVideoOnly = true, fps = 30, codec = "avc1.640028")
        )
        assertEquals("u_avc", VideoStreamSelector.pickPreferredStreamForLabel(candidates)?.url)

        val vp9VsAv1 = candidates.filter { it.url != "u_avc" }
        assertEquals("u_vp9", VideoStreamSelector.pickPreferredStreamForLabel(vp9VsAv1)?.url)
    }

    @Test
    fun selectQualityOption_autoPrefersSdrOverHdrAtSameCap() {
        val qualities = listOf(
            QualityOption("1080p60 HDR", "u_hdr", 9000000, 1080, isVideoOnly = true, fps = 60, isHdr = true, codec = "vp9.2"),
            QualityOption("1080p60", "u_sdr", 7000000, 1080, isVideoOnly = true, fps = 60, isHdr = false, codec = "avc1.64002a")
        )
        assertEquals("u_sdr", VideoStreamSelector.selectQualityOption(qualities, "Auto", isDataSaver = false, isMetered = false)?.url)
    }
}
