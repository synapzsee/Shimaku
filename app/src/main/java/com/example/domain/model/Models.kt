package com.example.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
sealed interface VideoSource {
    @Serializable
    data class YouTube(
        val videoId: String,
        val originalUrl: String,
        val title: String = "YouTube Video"
    ) : VideoSource

    @Serializable
    data class Local(
        val videoId: String,
        val videoUri: String,
        val subtitleUri: String? = null,
        val title: String = "Local Video"
    ) : VideoSource

    @Serializable
    data class Sample(
        val sampleId: String,
        val title: String
    ) : VideoSource
}

enum class StudyLanguage(
    val code: String,
    val displayName: String,
    val bcp47Tag: String
) {
    JAPANESE("ja", "Japanese", "ja-JP"),
    CHINESE("zh", "Chinese", "zh-CN"),
    FRENCH("fr", "French", "fr-FR"),
    SPANISH("es", "Spanish", "es-ES"),
    GERMAN("de", "German", "de-DE"),
    KOREAN("ko", "Korean", "ko-KR"),
    ENGLISH("en", "English", "en-US"),
    OTHER("und", "Auto", "en-US");

    companion object {
        fun fromCode(code: String?): StudyLanguage {
            val normalized = code?.lowercase()?.substringBefore("-")?.substringBefore("_")
            return entries.firstOrNull { it.code == normalized } ?: OTHER
        }
    }
}

@Immutable
data class TranscriptToken(
    val surface: String,
    val lemma: String,
    val reading: String = "",
    val furigana: String = "",
    val romanization: String = "",
    val partOfSpeech: String = "",
    val shortGloss: String = "",
    val hasKanji: Boolean = false,
    val isPunctuation: Boolean = false,
    val startMs: Long = -1L,
    val endMs: Long = -1L
)

@Immutable
data class TranscriptSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val translatedText: String = "",
    val translationTier: String = "",
    val tokens: List<TranscriptToken> = emptyList(),
    val audioPath: String? = null
)

@Immutable
data class DictionaryLookupResult(
    val word: String,
    val lemma: String,
    val reading: String,
    val romanization: String,
    val partOfSpeech: String,
    val definitions: List<String>,
    val fromFallbackTranslator: Boolean = false
)

enum class PrepStepKind {
    CAPTIONS,
    LANGUAGE,
    TRANSLATION,
    TOKENIZATION,
    VOICE_AUDIO
}

@Immutable
data class PrepStepItem(
    val kind: PrepStepKind,
    val label: String,
    val isDone: Boolean = false,
    val isCurrent: Boolean = false
)

@Immutable
sealed interface PipelineStage {
    data object Idle : PipelineStage
    data class Loading(
        val message: String,
        val steps: List<PrepStepItem> = emptyList(),
        val progress: Float? = null,
        val detail: String = ""
    ) : PipelineStage
    data class NeedsOfflineStt(
        val reason: String,
        val language: StudyLanguage
    ) : PipelineStage
    data class Ready(
        val title: String,
        val language: StudyLanguage,
        val segments: List<TranscriptSegment>,
        val syncedAudioPath: String? = null,
        val missingTtsVoice: StudyLanguage? = null
    ) : PipelineStage
    data class Error(val message: String) : PipelineStage
}
