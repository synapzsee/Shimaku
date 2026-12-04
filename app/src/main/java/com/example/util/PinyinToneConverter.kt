package com.example.util

/**
 * Converts numbered CC-CEDICT pinyin (e.g., "zhong1 wen2") into tone-marked pinyin ("zhōng wén").
 */
object PinyinToneConverter {

    private val toneMap = mapOf(
        'a' to listOf('ā', 'á', 'ǎ', 'à', 'a'),
        'e' to listOf('ē', 'é', 'ě', 'è', 'e'),
        'i' to listOf('ī', 'í', 'ǐ', 'ì', 'i'),
        'o' to listOf('ō', 'ó', 'ǒ', 'ò', 'o'),
        'u' to listOf('ū', 'ú', 'ǔ', 'ù', 'u'),
        'ü' to listOf('ǖ', 'ǘ', 'ǚ', 'ǜ', 'ü')
    )

    fun numberedToToneMarks(rawPinyin: String): String {
        return rawPinyin
            .trim()
            .replace("u:", "ü")
            .replace("v", "ü")
            .split(Regex("\\s+"))
            .joinToString("") { syllable -> convertSyllable(syllable) }
    }

    private fun convertSyllable(syllable: String): String {
        if (syllable.isEmpty()) return ""
        val last = syllable.last()
        val tone = last.digitToIntOrNull() ?: return syllable
        if (tone !in 1..5) return syllable
        val base = syllable.dropLast(1)
        val toneIndex = tone - 1

        val lower = base.lowercase()
        val targetIndex = when {
            lower.contains('a') -> lower.indexOf('a')
            lower.contains('e') -> lower.indexOf('e')
            lower.contains("ou") -> lower.indexOf('o')
            else -> lower.indexOfLast { it in setOf('a', 'e', 'i', 'o', 'u', 'ü') }
        }
        if (targetIndex < 0) return base

        val vowel = lower[targetIndex]
        val replacement = toneMap[vowel]?.getOrNull(toneIndex) ?: return base
        val finalChar = if (base[targetIndex].isUpperCase()) replacement.uppercaseChar() else replacement
        return base.substring(0, targetIndex) + finalChar + base.substring(targetIndex + 1)
    }
}
