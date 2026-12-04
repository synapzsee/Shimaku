package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.VideoHistoryEntity
import com.example.data.media.CaptionExtractor
import com.example.data.repository.DictionaryPackStatus
import com.example.data.repository.DictionaryRepository
import com.example.data.repository.VocabularyRepository
import com.example.domain.model.VideoSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.example.data.media.SampleVideoCatalog
import com.example.data.media.SampleVideoItem

data class HomeUiState(
    val urlInput: String = "",
    val errorMessage: String? = null,
    val pendingLocalVideoUri: String? = null,
    val pendingLocalVideoTitle: String? = null,
    val sampleVideos: List<SampleVideoItem> = SampleVideoCatalog.samples
)

class HomeViewModel(
    private val captionExtractor: CaptionExtractor,
    private val vocabularyRepository: VocabularyRepository,
    private val dictionaryRepository: DictionaryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val recentVideos: StateFlow<List<VideoHistoryEntity>> = vocabularyRepository.recentVideos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dictionaryStatus: StateFlow<DictionaryPackStatus> = dictionaryRepository.packStatus

    init {
        viewModelScope.launch {
            dictionaryRepository.ensureStarterSeeded()
        }
    }

    fun onUrlChanged(value: String) {
        _uiState.value = _uiState.value.copy(urlInput = value, errorMessage = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun buildYouTubeSource(rawInput: String = _uiState.value.urlInput): VideoSource.YouTube? {
        val videoId = captionExtractor.extractYouTubeVideoId(rawInput)
        if (videoId == null) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Enter a valid YouTube link (watch, youtu.be, or shorts)."
            )
            return null
        }
        val cleanUrl = if (rawInput.startsWith("http")) rawInput.trim() else "https://www.youtube.com/watch?v=$videoId"
        return VideoSource.YouTube(videoId = videoId, originalUrl = cleanUrl)
    }

    fun setPendingLocalVideo(context: Context, uri: Uri) {
        val name = resolveDisplayName(context, uri) ?: "Local Video"
        _uiState.value = _uiState.value.copy(
            pendingLocalVideoUri = uri.toString(),
            pendingLocalVideoTitle = name,
            errorMessage = null
        )
    }

    fun clearPendingLocalVideo() {
        _uiState.value = _uiState.value.copy(
            pendingLocalVideoUri = null,
            pendingLocalVideoTitle = null
        )
    }

    fun buildLocalSource(subtitleUri: Uri?): VideoSource.Local? {
        val videoUri = _uiState.value.pendingLocalVideoUri ?: return null
        val title = _uiState.value.pendingLocalVideoTitle ?: "Local Video"
        val videoId = "local_${videoUri.hashCode().toUInt()}"
        clearPendingLocalVideo()
        return VideoSource.Local(
            videoId = videoId,
            videoUri = videoUri,
            subtitleUri = subtitleUri?.toString(),
            title = title
        )
    }

    private var lastDeletedHistory: VideoHistoryEntity? = null

    fun deleteHistoryItem(item: VideoHistoryEntity) {
        lastDeletedHistory = item
        viewModelScope.launch {
            vocabularyRepository.deleteHistoryItem(item.videoId)
        }
    }

    fun undoDeleteHistoryItem() {
        val item = lastDeletedHistory ?: return
        lastDeletedHistory = null
        viewModelScope.launch {
            vocabularyRepository.upsertVideoHistory(item)
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    class Factory(
        private val captionExtractor: CaptionExtractor,
        private val vocabularyRepository: VocabularyRepository,
        private val dictionaryRepository: DictionaryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(captionExtractor, vocabularyRepository, dictionaryRepository) as T
        }
    }
}
