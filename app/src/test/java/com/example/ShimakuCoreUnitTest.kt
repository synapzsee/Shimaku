package com.example

import com.example.util.JapaneseReadingConverter
import com.example.util.PinyinToneConverter
import com.example.util.formatTimestampMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShimakuCoreUnitTest {

    @Test
    fun katakanaToHiragana_convertsCorrectly() {
        assertEquals("べんきょう", JapaneseReadingConverter.katakanaToHiragana("ベンキョウ"))
        assertEquals("がっこう", JapaneseReadingConverter.katakanaToHiragana("ガッコウ"))
    }

    @Test
    fun hepburnRomaji_handlesSokuonYoonAndLongVowels() {
        assertEquals("gakkou", JapaneseReadingConverter.toHepburnRomaji("ガッコウ"))
        assertEquals("shashin", JapaneseReadingConverter.toHepburnRomaji("シャシン"))
        assertEquals("koucha", JapaneseReadingConverter.toHepburnRomaji("コウチャ"))
        assertEquals("raamen", JapaneseReadingConverter.toHepburnRomaji("ラーメン"))
        assertEquals("matcha", JapaneseReadingConverter.toHepburnRomaji("マッチャ"))
    }

    @Test
    fun kanjiDetection_onlyFlagsKanji() {
        assertTrue(JapaneseReadingConverter.containsKanji("日本語"))
        assertFalse(JapaneseReadingConverter.containsKanji("ひらがな"))
        assertFalse(JapaneseReadingConverter.containsKanji("カタカナ"))
    }

    @Test
    fun pinyinToneConverter_addsToneMarks() {
        assertEquals("xuéxí", PinyinToneConverter.numberedToToneMarks("xue2 xi2"))
        assertEquals("Zhōngwén", PinyinToneConverter.numberedToToneMarks("Zhong1 wen2"))
    }

    @Test
    fun timestampFormatting_formatsMinutesAndHours() {
        assertEquals("1:10", formatTimestampMs(70_000L))
        assertEquals("1:01:05", formatTimestampMs(3_665_000L))
    }
}
