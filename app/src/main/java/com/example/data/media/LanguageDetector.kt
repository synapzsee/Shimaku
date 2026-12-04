package com.example.data.media

import com.example.domain.model.StudyLanguage
import com.example.util.awaitResult
import com.google.mlkit.nl.languageid.LanguageIdentification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LanguageDetector {

    suspend fun detectLanguage(sampleText: String, trackHint: String? = null): StudyLanguage =
        withContext(Dispatchers.Default) {
            val trimmed = sampleText.take(1500)
            if (trimmed.isBlank()) {
                return@withContext StudyLanguage.fromCode(trackHint)
            }

            // 1. Unicode script heuristics (fast and exact for CJK scripts)
            var kanaCount = 0
            var hanCount = 0
            var hangulCount = 0
            for (ch in trimmed) {
                val code = ch.code
                when {
                    code in 0x3040..0x309F || code in 0x30A0..0x30FF -> kanaCount++
                    code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> hanCount++
                    code in 0xAC00..0xD7AF -> hangulCount++
                }
            }

            if (kanaCount >= 3 || (kanaCount > 0 && hanCount > 0)) {
                return@withContext StudyLanguage.JAPANESE
            }
            if (hanCount >= 4 && kanaCount == 0) {
                return@withContext StudyLanguage.CHINESE
            }
            if (hangulCount >= 3) {
                return@withContext StudyLanguage.KOREAN
            }

            // 2. Google ML Kit on-device Language Identification
            val mlKitDetected = runCatching {
                val identifier = LanguageIdentification.getClient()
                try {
                    val code = identifier.identifyLanguage(trimmed).awaitResult()
                    if (code != "und") StudyLanguage.fromCode(code) else null
                } finally {
                    identifier.close()
                }
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrNull()

            if (mlKitDetected != null && mlKitDetected != StudyLanguage.OTHER) {
                return@withContext mlKitDetected
            }

            // 3. Fallback Latin diacritic heuristics + track hint
            val hint = StudyLanguage.fromCode(trackHint)
            if (hint != StudyLanguage.OTHER) return@withContext hint

            when {
                trimmed.any { it in setOf('é', 'è', 'ê', 'à', 'ç', 'ù', 'œ', 'î') } -> StudyLanguage.FRENCH
                trimmed.any { it in setOf('ñ', 'á', 'í', 'ó', 'ú', '¿', '¡') } -> StudyLanguage.SPANISH
                trimmed.any { it in setOf('ä', 'ö', 'ü', 'ß') } -> StudyLanguage.GERMAN
                else -> StudyLanguage.ENGLISH
            }
        }
}
