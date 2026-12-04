package com.example.data.media

import com.atilika.kuromoji.ipadic.Tokenizer
import com.example.data.repository.DictionaryRepository
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptToken
import com.example.util.JapaneseReadingConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class TranscriptTokenizer(
    private val dictionaryRepository: DictionaryRepository
) {
    private val kuromojiMutex = Mutex()
    private val glossCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var kuromojiTokenizer: Tokenizer? = null

    private companion object {
        val LATIN_TOKEN_REGEX = Regex("""(?:[lLdDqQjJcCsSnNmMtT][uU]?['’])|[\p{L}\p{N}]+(?:[-'’][\p{L}\p{N}]+)*|[^\s\p{L}\p{N}]""")
        val KOREAN_TOKEN_REGEX = Regex("""[\p{L}\p{N}]+|[^\s\p{L}\p{N}]""")
    }

    private suspend fun getKuromoji(): Tokenizer {
        kuromojiTokenizer?.let { return it }
        return kuromojiMutex.withLock {
            kuromojiTokenizer ?: Tokenizer().also { kuromojiTokenizer = it }
        }
    }

    private suspend fun cachedGloss(lemma: String, surface: String, language: StudyLanguage): String {
        val key = "${language.code}|$lemma|$surface"
        glossCache[key]?.let { return it }
        val lookedUp = dictionaryRepository.lookupShortGloss(lemma, surface, language)
        if (glossCache.size < 2048) {
            glossCache[key] = lookedUp
        }
        return lookedUp
    }

    suspend fun prewarm(language: StudyLanguage) = withContext(Dispatchers.IO) {
        dictionaryRepository.ensureStarterSeeded()
        when (language) {
            StudyLanguage.JAPANESE -> getKuromoji()
            StudyLanguage.CHINESE -> dictionaryRepository.getChineseVocabularyMap()
            else -> Unit
        }
    }

    suspend fun tokenize(text: String, language: StudyLanguage): List<TranscriptToken> =
        withContext(Dispatchers.Default) {
            dictionaryRepository.ensureStarterSeeded()
            when (language) {
                StudyLanguage.JAPANESE -> tokenizeJapanese(text)
                StudyLanguage.CHINESE -> tokenizeChinese(text)
                StudyLanguage.FRENCH,
                StudyLanguage.SPANISH,
                StudyLanguage.GERMAN,
                StudyLanguage.ENGLISH,
                StudyLanguage.OTHER -> tokenizeLatinScript(text, language)
                StudyLanguage.KOREAN -> tokenizeKorean(text)
            }
        }

    private suspend fun tokenizeJapanese(text: String): List<TranscriptToken> {
        val tokenizer = getKuromoji()
        val rawTokens = tokenizer.tokenize(text)
        val result = ArrayList<TranscriptToken>(rawTokens.size)

        for (tok in rawTokens) {
            val surface = tok.surface
            if (surface.isBlank()) continue
            val isPunct = surface.all { !it.isLetterOrDigit() }
            if (isPunct) {
                result.add(
                    TranscriptToken(
                        surface = surface,
                        lemma = surface,
                        isPunctuation = true
                    )
                )
                continue
            }

            val base = tok.baseForm?.takeIf { it != "*" } ?: surface
            val katakanaReading = tok.reading?.takeIf { it != "*" } ?: ""
            val hiragana = JapaneseReadingConverter.katakanaToHiragana(katakanaReading)
            val hasKanji = JapaneseReadingConverter.containsKanji(surface)
            val furigana = if (hasKanji && hiragana.isNotEmpty() && hiragana != surface) hiragana else ""
            val romaji = JapaneseReadingConverter.toHepburnRomaji(
                if (katakanaReading.isNotEmpty()) katakanaReading else surface
            )
            val pos = mapJapanesePos(tok.partOfSpeechLevel1)
            val gloss = cachedGloss(base, surface, StudyLanguage.JAPANESE)

            result.add(
                TranscriptToken(
                    surface = surface,
                    lemma = base,
                    reading = hiragana,
                    furigana = furigana,
                    romanization = romaji,
                    partOfSpeech = pos,
                    shortGloss = gloss,
                    hasKanji = hasKanji,
                    isPunctuation = false
                )
            )
        }
        return result
    }

    private suspend fun tokenizeChinese(text: String): List<TranscriptToken> {
        val vocab = dictionaryRepository.getChineseVocabularyMap()
        val result = mutableListOf<TranscriptToken>()
        var index = 0
        val maxLen = 6

        while (index < text.length) {
            val ch = text[index]
            if (ch.isWhitespace()) {
                index++
                continue
            }
            if (!ch.isLetterOrDigit()) {
                result.add(TranscriptToken(surface = ch.toString(), lemma = ch.toString(), isPunctuation = true))
                index++
                continue
            }

            var matched: String? = null
            val limit = minOf(maxLen, text.length - index)
            for (len in limit downTo 1) {
                val candidate = text.substring(index, index + len)
                if (vocab.containsKey(candidate)) {
                    matched = candidate
                    break
                }
            }

            if (matched != null) {
                val tuple = vocab.getValue(matched)
                val shortGloss = tuple.glosses.substringBefore(";").substringBefore(",").trim().take(24)
                result.add(
                    TranscriptToken(
                        surface = matched,
                        lemma = matched,
                        reading = matched,
                        romanization = tuple.romanization,
                        partOfSpeech = "WORD",
                        shortGloss = shortGloss
                    )
                )
                index += matched.length
            } else {
                // Single char or ASCII run
                if (ch.code in 0x4E00..0x9FFF) {
                    val single = ch.toString()
                    val gloss = cachedGloss(single, single, StudyLanguage.CHINESE)
                    result.add(
                        TranscriptToken(
                            surface = single,
                            lemma = single,
                            reading = single,
                            partOfSpeech = "CHAR",
                            shortGloss = gloss
                        )
                    )
                    index++
                } else {
                    var end = index + 1
                    while (end < text.length && text[end].isLetterOrDigit() && text[end].code < 0x4E00) {
                        end++
                    }
                    val word = text.substring(index, end)
                    result.add(TranscriptToken(surface = word, lemma = word.lowercase()))
                    index = end
                }
            }
        }
        return result
    }

    private suspend fun tokenizeLatinScript(text: String, language: StudyLanguage): List<TranscriptToken> {
        val tokens = mutableListOf<TranscriptToken>()

        for (match in LATIN_TOKEN_REGEX.findAll(text)) {
            val surface = match.value
            val isPunct = surface.all { !it.isLetterOrDigit() }
            if (isPunct) {
                tokens.add(TranscriptToken(surface = surface, lemma = surface, isPunctuation = true))
                continue
            }

            val normalized = surface.replace('’', '\'').lowercase()
            val lemma = when (language) {
                StudyLanguage.FRENCH -> lemmatizeFrench(normalized)
                StudyLanguage.SPANISH -> lemmatizeSpanish(normalized)
                else -> normalized
            }
            val gloss = cachedGloss(lemma, normalized, language)
            tokens.add(
                TranscriptToken(
                    surface = surface,
                    lemma = lemma,
                    reading = normalized,
                    romanization = "",
                    partOfSpeech = "",
                    shortGloss = gloss
                )
            )
        }
        return tokens
    }

    private suspend fun tokenizeKorean(text: String): List<TranscriptToken> {
        val tokens = mutableListOf<TranscriptToken>()
        for (match in KOREAN_TOKEN_REGEX.findAll(text)) {
            val surface = match.value
            val isPunct = surface.all { !it.isLetterOrDigit() }
            if (isPunct) {
                tokens.add(TranscriptToken(surface = surface, lemma = surface, isPunctuation = true))
            } else {
                val gloss = cachedGloss(surface, surface, StudyLanguage.KOREAN)
                tokens.add(TranscriptToken(surface = surface, lemma = surface, shortGloss = gloss))
            }
        }
        return tokens
    }

    private fun lemmatizeFrench(token: String): String {
        return when {
            token in setOf("l'", "le", "la", "les") -> "le"
            token in setOf("d'", "du", "des") -> "de"
            token == "qu'" -> "que"
            token == "j'" -> "je"
            token == "c'" -> "ce"
            token == "s'" -> "se"
            token == "n'" -> "ne"
            token == "m'" -> "me"
            token == "t'" -> "te"
            token in setOf("suis", "es", "est", "sommes", "êtes", "sont", "étais", "était", "étaient", "été") -> "être"
            token in setOf("ai", "as", "a", "avons", "avez", "ont", "avais", "avait", "avaient", "eu") -> "avoir"
            token in setOf("vais", "vas", "va", "allons", "allez", "vont", "allé") -> "aller"
            token in setOf("fais", "fait", "faisons", "faites", "font", "faisait") -> "faire"
            token.length > 5 && token.endsWith("aient") -> token.dropLast(5) + "er"
            token.length > 4 && token.endsWith("ons") -> token.dropLast(3) + "er"
            token.length > 4 && token.endsWith("ez") -> token.dropLast(2) + "er"
            token.length > 4 && token.endsWith("ent") -> token.dropLast(3) + "er"
            token.length > 4 && token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
            else -> token
        }
    }

    private fun lemmatizeSpanish(token: String): String {
        return when {
            token.length > 5 && token.endsWith("ando") -> token.dropLast(4) + "ar"
            token.length > 5 && token.endsWith("iendo") -> token.dropLast(5) + "er"
            token.length > 4 && token.endsWith("s") -> token.dropLast(1)
            else -> token
        }
    }

    private fun mapJapanesePos(pos1: String?): String = when (pos1) {
        "名詞" -> "NOUN"
        "動詞" -> "VERB"
        "形容詞" -> "ADJ"
        "副詞" -> "ADV"
        "助詞" -> "PARTICLE"
        "助動詞" -> "AUX"
        "接続詞" -> "CONJ"
        "感動詞" -> "INTERJ"
        "連体詞" -> "DET"
        else -> pos1 ?: "WORD"
    }
}
