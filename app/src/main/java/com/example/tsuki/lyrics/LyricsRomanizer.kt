package com.example.tsuki.lyrics

import android.icu.text.Transliterator
import android.os.Build
import android.util.LruCache
import com.example.tsuki.domain.model.LyricsEntry
import java.lang.Character.UnicodeScript
import java.text.Normalizer

fun LyricsEntry.plainText(): String =
    text.ifBlank { words.orEmpty().joinToString("") { it.text } }.trim()

object LyricsRomanizer {
    private const val CACHE_LINES = 512
    private val cache = LruCache<String, String>(CACHE_LINES)

    private val nonLatinScripts = setOf(
        UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA, UnicodeScript.HANGUL,
        UnicodeScript.CYRILLIC, UnicodeScript.GREEK, UnicodeScript.ARABIC, UnicodeScript.HEBREW,
        UnicodeScript.DEVANAGARI, UnicodeScript.THAI
    )

    private val icu: Any? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { Transliterator.getInstance("Any-Latin; Latin-ASCII") }.getOrNull()
        } else null
    }

    fun needsRomanization(text: String): Boolean = text.hasScript { it in nonLatinScripts }

    fun romanizeAll(entries: List<LyricsEntry>): List<LyricsEntry> {
        val japanese = entries.any { it.plainText().hasKana() }
        return entries.map { entry ->
            val line = entry.plainText()
            val romanized = if (japanese && line.hasHan()) null else romanizeLine(line)
            if (romanized == entry.romanizedText) entry else entry.copy(romanizedText = romanized)
        }
    }

    fun romanizeLine(text: String): String? {
        if (!needsRomanization(text) || (text.hasKana() && text.hasHan())) return null
        cache.get(text)?.let { return it }
        val tabled = cyrillicToLatin(kanaToLatin(hangulToLatin(Normalizer.normalize(text, Normalizer.Form.NFKC))))
        val result = if (needsRomanization(tabled)) transliterate(tabled) else tabled
        return result?.trim()?.takeIf { it.isNotEmpty() }?.also { cache.put(text, it) }
    }

    private fun transliterate(text: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching { (icu as? Transliterator)?.transliterate(text) }.getOrNull()
            ?.takeUnless { needsRomanization(it) }
    }

    private inline fun String.hasScript(match: (UnicodeScript) -> Boolean): Boolean {
        var i = 0
        while (i < length) {
            val codePoint = codePointAt(i)
            if (match(UnicodeScript.of(codePoint))) return true
            i += Character.charCount(codePoint)
        }
        return false
    }

    private fun String.hasHan() = hasScript { it == UnicodeScript.HAN }

    private fun String.hasKana() = hasScript { it == UnicodeScript.HIRAGANA || it == UnicodeScript.KATAKANA }

    private const val HANGUL_BASE = 0xAC00
    private const val SILENT_INITIAL = 11
    private const val VOWEL_I = 20
    private val hangulInitials = "g,kk,n,d,tt,r,m,b,pp,s,ss,,j,jj,ch,k,t,p,h".split(",")
    private val hangulVowels = "a,ae,ya,yae,eo,e,yeo,ye,o,wa,wae,oe,yo,u,wo,we,wi,yu,eu,ui,i".split(",")
    private val hangulFinals = ",k,k,k,n,n,n,t,l,k,m,l,l,l,p,l,m,p,p,t,t,ng,t,t,k,t,p,t".split(",")
    private val hangulLinkedFinals = ",g,kk,ks,n,nj,n,d,r,lg,lm,lb,ls,lt,lp,r,m,b,ps,s,ss,ng,j,ch,k,t,p,".split(",")
    private val hangulNasals = mapOf("k" to "ng", "t" to "n", "p" to "m")
    private val hangulAspirated = mapOf(0 to "k", 3 to "t", 12 to "ch")
    private val hangulHFinals = mapOf(6 to "n", 15 to "l", 27 to "")

    private fun hangulToLatin(text: String): String {
        if (text.none { it in '\uAC00'..'\uD7A3' }) return text
        return buildString {
            var pendingInitial: String? = null
            text.forEachIndexed { index, char ->
                if (char !in '\uAC00'..'\uD7A3') {
                    append(char)
                    return@forEachIndexed
                }
                val syllable = char.code - HANGUL_BASE
                append(pendingInitial ?: hangulInitials[syllable / 588])
                append(hangulVowels[syllable % 588 / 28])
                pendingInitial = null
                val final = syllable % 28
                val next = text.getOrNull(index + 1)?.takeIf { it in '\uAC00'..'\uD7A3' }?.let { it.code - HANGUL_BASE }
                val nextInitial = next?.div(588)
                val coda = hangulFinals[final]
                val aspirated = if (final in hangulHFinals) hangulAspirated[nextInitial] else null
                when {
                    final == 0 -> Unit
                    aspirated != null -> {
                        append(hangulHFinals.getValue(final))
                        pendingInitial = aspirated
                    }
                    next != null && nextInitial == SILENT_INITIAL -> append(
                        when {
                            next % 588 / 28 != VOWEL_I -> hangulLinkedFinals[final]
                            final == 7 -> "j"
                            final == 25 -> "ch"
                            else -> hangulLinkedFinals[final]
                        }
                    )
                    nextInitial == 2 || nextInitial == 6 -> {
                        append(hangulNasals[coda] ?: coda)
                        if (coda == "l" && nextInitial == 2) pendingInitial = "l"
                    }
                    nextInitial == 5 && (coda == "l" || coda == "n") -> {
                        append("l")
                        pendingInitial = "l"
                    }
                    nextInitial == 5 -> {
                        append(hangulNasals[coda] ?: coda)
                        pendingInitial = "n"
                    }
                    else -> append(coda)
                }
            }
        }
    }

    private val kana: Map<Char, String> = (
        "あa いi うu えe おo かka きki くku けke こko がga ぎgi ぐgu げge ごgo " +
            "さsa しshi すsu せse そso ざza じji ずzu ぜze ぞzo たta ちchi つtsu てte とto " +
            "だda ぢji づzu でde どdo なna にni ぬnu ねne のno はha ひhi ふfu へhe ほho " +
            "ばba びbi ぶbu べbe ぼbo ぱpa ぴpi ぷpu ぺpe ぽpo まma みmi むmu めme もmo " +
            "やya ゆyu よyo らra りri るru れre ろro わwa ゐi ゑe をo んn ゔvu ゎwa ゕka ゖke " +
            "、, 。. ・-"
        ).split(" ").associate { it[0] to it.drop(1) }
    private const val SMALL_VOWELS = "ぁぃぅぇぉ"
    private const val SMALL_Y = "ゃゅょ"
    private const val VOWELS = "aiueo"

    private fun kanaToLatin(text: String): String {
        if (!text.hasKana()) return text
        val out = StringBuilder()
        var geminate = false
        text.forEachIndexed { index, raw ->
            val char = if (raw in '\u30A1'..'\u30F6') raw - 0x60 else raw
            val last = out.lastOrNull()
            val afterKana = index > 0 && last != null && last in VOWELS
            when {
                char == 'っ' -> geminate = true
                char == 'ー' -> if (afterKana) out.append(last)
                char in SMALL_Y -> {
                    val vowel = "auo"[SMALL_Y.indexOf(char)]
                    if (last == 'i' || last == 'e') {
                        out.setLength(out.length - 1)
                        if (!out.endsWith("sh") && !out.endsWith("ch") && !out.endsWith("j")) out.append('y')
                    } else {
                        out.append('y')
                    }
                    out.append(vowel)
                }
                char in SMALL_VOWELS -> {
                    val vowel = VOWELS[SMALL_VOWELS.indexOf(char)]
                    if (afterKana && last != vowel) {
                        val bare = out.length < 2 || !out[out.length - 2].isLetter() || out[out.length - 2] in VOWELS
                        if (!bare) {
                            out.setLength(out.length - 1)
                        } else if (last == 'u') {
                            out.setLength(out.length - 1)
                            out.append('w')
                        }
                    }
                    out.append(vowel)
                }
                else -> {
                    val romaji = kana[char]
                    if (romaji == null) {
                        out.append(char)
                    } else {
                        if (geminate && romaji[0].isLetter() && romaji[0] !in VOWELS) {
                            out.append(if (romaji.startsWith("ch")) 't' else romaji[0])
                        }
                        val previous = text.getOrNull(index - 1)
                        if ((previous == 'ん' || previous == 'ン') && (romaji[0] in VOWELS || romaji[0] == 'y')) out.append('\'')
                        out.append(romaji)
                    }
                    geminate = false
                }
            }
        }
        return out.toString()
    }

    private val cyrillic: Map<Char, String> = (
        "аa бb вv гg дd еe ёyo жzh зz иi йy кk лl мm нn оo пp рr сs тt уu фf хkh цts чch шsh щshch ъ ыy ь эe юyu яya " +
            "іi їyi єye ґg ўw ђdj јj љlj њnj ћc џdz ѓgj ќkj ѕdz"
        ).split(" ").associate { it[0] to it.drop(1) }

    private fun cyrillicToLatin(text: String): String = buildString {
        text.forEachIndexed { index, char ->
            val latin = cyrillic[char.lowercaseChar()]
            when {
                latin == null -> append(char)
                !char.isUpperCase() -> append(latin)
                text.getOrNull(index + 1)?.isUpperCase() == true || text.getOrNull(index - 1)?.isUpperCase() == true ->
                    append(latin.uppercase())
                else -> append(latin.replaceFirstChar { it.uppercaseChar() })
            }
        }
    }
}
