package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.media.MlKitModelStatus
import com.example.data.media.TranslationManager
import com.example.data.media.VoskTranscriber
import com.example.data.media.VoskUiState
import com.example.data.preferences.AppThemeOption
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DictionaryPackStatus
import com.example.data.repository.DictionaryRepository
import com.example.domain.model.StudyLanguage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val translationManager: TranslationManager,
    private val dictionaryRepository: DictionaryRepository,
    private val voskTranscriber: VoskTranscriber
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val mlKitStatus: StateFlow<MlKitModelStatus> = translationManager.mlKitStatus
    val dictionaryStatus: StateFlow<DictionaryPackStatus> = dictionaryRepository.packStatus
    val voskState: StateFlow<VoskUiState> = voskTranscriber.state

    init {
        viewModelScope.launch { translationManager.refreshDownloadedModels() }
        viewModelScope.launch { dictionaryRepository.ensureStarterSeeded() }
        viewModelScope.launch { voskTranscriber.refreshInstalled() }
    }

    fun selectTheme(theme: AppThemeOption) {
        viewModelScope.launch { preferencesRepository.setTheme(theme) }
    }

    fun toggleOnlineTranslate(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUseOnlineTranslate(enabled) }
    }

    fun toggleAutoPauseOnWordTap(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPauseOnWordTap(enabled) }
    }

    fun setCaptionSyncOffsetMs(offsetMs: Int) {
        viewModelScope.launch { preferencesRepository.setCaptionSyncOffsetMs(offsetMs) }
    }

    fun toggleReduceMotion(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReduceMotion(enabled) }
    }

    fun downloadMlKitModel(language: StudyLanguage) {
        viewModelScope.launch { translationManager.downloadModel(language) }
    }

    fun deleteMlKitModel(language: StudyLanguage) {
        viewModelScope.launch { translationManager.deleteModel(language) }
    }

    fun downloadDictionaryPack(language: StudyLanguage) {
        viewModelScope.launch { dictionaryRepository.downloadAndIndexPack(language) }
    }

    fun downloadVoskModel(language: StudyLanguage) {
        viewModelScope.launch { voskTranscriber.downloadModel(language) }
    }

    fun deleteVoskModel(language: StudyLanguage) {
        viewModelScope.launch { voskTranscriber.deleteModel(language) }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val translationManager: TranslationManager,
        private val dictionaryRepository: DictionaryRepository,
        private val voskTranscriber: VoskTranscriber
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                preferencesRepository,
                translationManager,
                dictionaryRepository,
                voskTranscriber
            ) as T
        }
    }
}
