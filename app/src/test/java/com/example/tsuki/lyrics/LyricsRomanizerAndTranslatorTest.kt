package com.example.tsuki.lyrics

import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.WordTimestamp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LyricsRomanizerAndTranslatorTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun detectsOnlyNonLatinText() {
        listOf("Corazón, ¿dónde estás?", "I'm still here", "").forEach { assertFalse(LyricsRomanizer.needsRomanization(it)) }
        listOf("ありがとう", "사랑해", "Привет", "Σ'αγαπώ").forEach { assertTrue(LyricsRomanizer.needsRomanization(it)) }
    }

    @Test
    fun romanizesHangul() {
        mapOf(
            "사랑해" to "saranghae",
            "감사합니다" to "gamsahamnida",
            "한국어" to "hangugeo",
            "좋아" to "joa",
            "좋다" to "jota",
            "같이" to "gachi",
            "설날" to "seollal",
            "신라" to "silla",
            "love 너를" to "love neoreul"
        ).forEach { (source, expected) -> assertEquals(expected, LyricsRomanizer.romanizeLine(source)) }
    }

    @Test
    fun romanizesKana() {
        mapOf(
            "ありがとう" to "arigatou",
            "きょう" to "kyou",
            "ずっと" to "zutto",
            "マッチ" to "matchi",
            "ラーメン" to "raamen",
            "しゃしん" to "shashin",
            "ファイト" to "faito",
            "パーティー" to "paatii",
            "ウィンク" to "winku",
            "ねぇ" to "nee",
            "こんや" to "kon'ya",
            "ｶﾞﾝﾊﾞﾚ" to "ganbare"
        ).forEach { (source, expected) -> assertEquals(expected, LyricsRomanizer.romanizeLine(source)) }
    }

    @Test
    fun romanizesCyrillic() {
        assertEquals("Privet, zhizn", LyricsRomanizer.romanizeLine("Привет, жизнь"))
        assertEquals("ZHIZN", LyricsRomanizer.romanizeLine("ЖИЗНЬ"))
        assertEquals("Shchastya", LyricsRomanizer.romanizeLine("Щастя"))
    }

    @Test
    fun skipsKanjiLinesInJapaneseSongs() {
        val result = LyricsRomanizer.romanizeAll(
            listOf(LyricsEntry(0L, "君が好き"), LyricsEntry(1L, "永遠"), LyricsEntry(2L, "すき"), LyricsEntry(3L, "baby"))
        )
        assertEquals(listOf(null, null, "suki", null), result.map { it.romanizedText })
    }

    @Test
    fun reassemblesTranslationsWithoutTouchingTiming() = runBlocking {
        val words = listOf(WordTimestamp("two ", 2.0, 2.5), WordTimestamp("words", 2.5, 3.0))
        val entries = listOf(
            LyricsEntry(0L, "one"),
            LyricsEntry(1_000L, ""),
            LyricsEntry(2_000L, "", words = words, durationMs = 900L),
            LyricsEntry(3_000L, "♪", isInstrumental = true),
            LyricsEntry(4_000L, "same")
        )
        val indices = LyricsTranslator.translatableIndices(entries)
        assertEquals(listOf(0, 2, 4), indices)
        val translated = LyricsTranslator.translateLines(indices.map { entries[it].plainText() }, 8) { lines ->
            lines.map { if (it == "same") it else "<$it>" }
        }
        val result = LyricsTranslator.applyTranslations(entries, indices, translated)
        assertEquals(listOf("<one>", null, "<two words>", null, null), result.map { it.translatedText })
        assertEquals(entries, result.map { it.copy(translatedText = null) })
    }

    @Test
    fun splitsChunksWhenProviderMergesLines() = runBlocking {
        val lines = listOf("a", "b", "c", "d", "e")
        val result = LyricsTranslator.translateLines(lines, 100) { chunk ->
            if (chunk.size > 2) listOf(chunk.joinToString(" ")) else chunk.map { it.uppercase() }
        }
        assertEquals(lines.map { it.uppercase() }, result)
    }

    @Test
    fun chunksRespectLimitAndOrder() {
        val lines = List(20) { "line number $it" }
        val chunks = LyricsTranslator.chunkLines(lines, 50)
        assertTrue(chunks.all { chunk -> chunk.sumOf { it.length + 1 } <= 50 })
        assertEquals(lines, chunks.flatten())
    }

    @Test
    fun parsesGoogleSegmentsIntoLines() {
        val body = """[[["hola\n","hello\n",null],["la noche. ","the night. ",null],["vamos","come on",null]],null,"en"]"""
        assertEquals(listOf("hola", "la noche. vamos"), LyricsTranslator.parseGoogle(body))
    }

    @Test
    fun diskCacheRoundTripsAndDropsCorruptFiles() {
        val translator = LyricsTranslator(folder.root)
        translator.writeDisk("key", listOf("uno", "", "dós"))
        assertEquals(listOf("uno", "", "dós"), translator.readDisk("key"))
        val file = folder.root.resolve("lyrics_translations/key")
        file.writeText("broken")
        assertNull(translator.readDisk("key"))
        assertFalse(file.exists())
    }
}
