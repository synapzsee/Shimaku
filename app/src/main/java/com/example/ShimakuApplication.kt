package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.media.CaptionExtractor
import com.example.data.media.LanguageDetector
import com.example.data.media.TranscriptTokenizer
import com.example.data.media.TranslationManager
import com.example.data.media.TtsAudioPrepManager
import com.example.data.media.VoskTranscriber
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DictionaryRepository
import com.example.data.repository.VocabularyRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val database: AppDatabase by lazy { AppDatabase.getInstance(application) }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application)
    }

    val dictionaryRepository: DictionaryRepository by lazy {
        DictionaryRepository(application, database.dictionaryDao(), okHttpClient)
    }

    val vocabularyRepository: VocabularyRepository by lazy {
        VocabularyRepository(
            savedWordDao = database.savedWordDao(),
            bookmarkedSentenceDao = database.bookmarkedSentenceDao(),
            videoHistoryDao = database.videoHistoryDao()
        )
    }

    val captionExtractor: CaptionExtractor by lazy {
        CaptionExtractor(application, okHttpClient)
    }

    val languageDetector: LanguageDetector by lazy {
        LanguageDetector()
    }

    val transcriptTokenizer: TranscriptTokenizer by lazy {
        TranscriptTokenizer(dictionaryRepository)
    }

    val translationManager: TranslationManager by lazy {
        TranslationManager(database.translationCacheDao(), okHttpClient)
    }

    val voskTranscriber: VoskTranscriber by lazy {
        VoskTranscriber(application, okHttpClient)
    }

    val ttsAudioPrepManager: TtsAudioPrepManager by lazy {
        TtsAudioPrepManager(application)
    }
}

class ShimakuApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
