package com.example.ui.viewmodel

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.BookmarkedSentenceEntity
import com.example.data.local.entity.SavedWordEntity
import com.example.data.repository.VocabularyRepository
import com.example.domain.model.StudyLanguage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class SavedWordsViewModel(
    appContext: Context,
    private val vocabularyRepository: VocabularyRepository
) : ViewModel() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val savedWords: StateFlow<List<SavedWordEntity>> = _searchQuery
        .flatMapLatest { q -> vocabularyRepository.searchSavedWords(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarkedSentences: StateFlow<List<BookmarkedSentenceEntity>> =
        vocabularyRepository.allBookmarkedSentences
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
    }

    private var lastDeletedWord: SavedWordEntity? = null
    private var lastDeletedBookmark: BookmarkedSentenceEntity? = null

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun deleteWord(word: SavedWordEntity) {
        lastDeletedWord = word
        viewModelScope.launch {
            vocabularyRepository.deleteSavedWordById(word.id)
        }
    }

    fun undoDeleteWord() {
        val deleted = lastDeletedWord ?: return
        lastDeletedWord = null
        viewModelScope.launch {
            vocabularyRepository.restoreWord(deleted)
        }
    }

    fun deleteBookmark(bookmark: BookmarkedSentenceEntity) {
        lastDeletedBookmark = bookmark
        viewModelScope.launch {
            vocabularyRepository.deleteBookmarkById(bookmark.id)
        }
    }

    fun undoDeleteBookmark() {
        val deleted = lastDeletedBookmark ?: return
        lastDeletedBookmark = null
        viewModelScope.launch {
            vocabularyRepository.restoreBookmark(deleted)
        }
    }

    fun speak(text: String, languageCode: String, speechRate: Float = 1.0f) {
        if (!ttsReady) return
        val lang = StudyLanguage.fromCode(languageCode)
        tts?.language = Locale.forLanguageTag(lang.bcp47Tag)
        tts?.setSpeechRate(speechRate.coerceIn(0.5f, 1.5f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shimaku_saved")
    }

    suspend fun buildAnkiCsv(): String {
        return vocabularyRepository.buildAnkiCsv(savedWords.value)
    }

    override fun onCleared() {
        super.onCleared()
        tts?.stop()
        tts?.shutdown()
    }

    class Factory(
        private val appContext: Context,
        private val vocabularyRepository: VocabularyRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SavedWordsViewModel(appContext, vocabularyRepository) as T
        }
    }
}
