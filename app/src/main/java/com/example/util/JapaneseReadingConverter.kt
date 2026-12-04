package com.example.util

/**
 * Pure Kotlin Japanese script utilities:
 * - Kanji detection
 * - Katakana to Hiragana conversion (for ruby furigana above Kanji)
 * - Hepburn Romaji conversion handling sokuon (っ/ッ), yoon (きゃ/しゃ/etc.), and long vowels (ー)
 */
object JapaneseReadingConverter {

    fun containsKanji(text: String): Boolean {
        return text.any { ch ->
            val code = ch.code
            (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF) || ch == '々'
        }
    }

    fun katakanaToHiragana(katakana: String): String {
        if (katakana.isBlank() || katakana == "*") return ""
        val sb = StringBuilder(katakana.length)
        for (ch in katakana) {
            val code = ch.code
            when {
                code in 0x30A1..0x30F6 -> sb.append((code - 0x60).toChar())
                code == 0x30FD -> sb.append('\u309D')
                code == 0x30FE -> sb.append('\u309E')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toHepburnRomaji(inputKana: String): String {
        if (inputKana.isBlank() || inputKana == "*") return ""
        val hira = katakanaToHiragana(inputKana)
        val result = StringBuilder()
        var i = 0

        while (i < hira.length) {
            val current = hira[i]

            // Handle sokuon (small tsu): doubles the next consonant (tch for ch)
            if (current == 'っ') {
                val nextDigraph = if (i + 2 < hira.length) hira.substring(i + 1, i + 3) else ""
                val nextChar = if (i + 1 < hira.length) hira.substring(i + 1, i + 2) else ""
                val nextRomaji = DIGRAPHS[nextDigraph] ?: MONOGRAPHS[nextChar]
                if (!nextRomaji.isNullOrEmpty()) {
                    val first = nextRomaji.first()
                    if (first in 'a'..'z' && first !in setOf('a', 'e', 'i', 'o', 'u')) {
                        if (nextRomaji.startsWith("ch")) {
                            result.append('t')
                        } else {
                            result.append(first)
                        }
                    }
                }
                i++
                continue
            }

            // Handle prolonged sound mark (ー)
            if (current == 'ー') {
                val lastVowel = result.lastOrNull()
                if (lastVowel != null && lastVowel in setOf('a', 'e', 'i', 'o', 'u')) {
                    result.append(lastVowel)
                }
                i++
                continue
            }

            // Handle syllabic 'n' before vowels or y-sounds
            if (current == 'ん') {
                val next = hira.getOrNull(i + 1)
                val nextRomaji = next?.let { MONOGRAPHS[it.toString()] }
                if (nextRomaji != null && (nextRomaji.first() in setOf('a', 'e', 'i', 'o', 'u', 'y'))) {
                    result.append("n'")
                } else {
                    result.append('n')
                }
                i++
                continue
            }

            // Check 2-character digraph (yoon, small vowels)
            if (i + 1 < hira.length) {
                val pair = hira.substring(i, i + 2)
                val mappedPair = DIGRAPHS[pair]
                if (mappedPair != null) {
                    result.append(mappedPair)
                    i += 2
                    continue
                }
            }

            val single = MONOGRAPHS[current.toString()]
            if (single != null) {
                result.append(single)
            } else {
                result.append(current)
            }
            i++
        }

        return result.toString()
    }

    private val DIGRAPHS = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "とぅ" to "tu", "どぅ" to "du",
        "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo",
        "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo",
        "ちぇ" to "che", "しぇ" to "she", "じぇ" to "je"
    )

    private val MONOGRAPHS = mapOf(
        "あ" to "a", "い" to "i", "う" to "u", "え" to "e", "お" to "o",
        "か" to "ka", "き" to "ki", "く" to "ku", "け" to "ke", "こ" to "ko",
        "が" to "ga", "ぎ" to "gi", "ぐ" to "gu", "げ" to "ge", "ご" to "go",
        "さ" to "sa", "し" to "shi", "す" to "su", "せ" to "se", "そ" to "so",
        "ざ" to "za", "じ" to "ji", "ず" to "zu", "ぜ" to "ze", "ぞ" to "zo",
        "た" to "ta", "ち" to "chi", "つ" to "tsu", "て" to "te", "と" to "to",
        "だ" to "da", "ぢ" to "ji", "づ" to "zu", "で" to "de", "ど" to "do",
        "な" to "na", "に" to "ni", "ぬ" to "nu", "ね" to "ne", "の" to "no",
        "は" to "ha", "ひ" to "hi", "ふ" to "fu", "へ" to "he", "ほ" to "ho",
        "ば" to "ba", "び" to "bi", "ぶ" to "bu", "べ" to "be", "ぼ" to "bo",
        "ぱ" to "pa", "ぴ" to "pi", "ぷ" to "pu", "ぺ" to "pe", "ぽ" to "po",
        "ま" to "ma", "み" to "mi", "む" to "mu", "め" to "me", "も" to "mo",
        "や" to "ya", "ゆ" to "yu", "よ" to "yo",
        "ら" to "ra", "り" to "ri", "る" to "ru", "れ" to "re", "ろ" to "ro",
        "わ" to "wa", "ゐ" to "wi", "ゑ" to "we", "を" to "o",
        "ぁ" to "a", "ぃ" to "i", "ぅ" to "u", "ぇ" to "e", "ぉ" to "o",
        "ゃ" to "ya", "ゅ" to "yu", "ょ" to "yo", "ゔ" to "vu"
    )
}
