package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.BookmarkedSentenceEntity
import com.example.data.local.entity.SavedWordEntity
import com.example.data.local.entity.VideoHistoryEntity
import com.example.data.media.CaptionExtractor
import com.example.data.media.LanguageDetector
import com.example.data.media.RawCue
import com.example.data.media.ShadowingAudioManager
import com.example.data.media.ShadowingState
import com.example.data.media.TranscriptTokenizer
import com.example.data.media.TranslationManager
import com.example.data.media.VoskTranscriber
import com.example.data.media.VoskUiState
import com.example.data.preferences.LearningAidMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DictionaryRepository
import com.example.data.repository.VocabularyRepository
import com.example.domain.model.DictionaryLookupResult
import com.example.domain.model.PipelineStage
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptSegment
import com.example.domain.model.TranscriptToken
import com.example.domain.model.VideoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

data class TokenInspectionState(
    val token: TranscriptToken,
    val segment: TranscriptSegment,
    val lookupResult: DictionaryLookupResult? = null,
    val isLoading: Boolean = true
)

data class PlayerUiState(
    val source: VideoSource? = null,
    val pipelineStage: PipelineStage = PipelineStage.Idle,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val activeSegmentIndex: Int = 0,
    val inspectedToken: TokenInspectionState? = null,
    val pendingSeekMs: Long? = null,
    val requestedPlayState: Boolean? = null,
    val snackbarMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(
    appContext: Context,
    private val captionExtractor: CaptionExtractor,
    private val languageDetector: LanguageDetector,
    private val transcriptTokenizer: TranscriptTokenizer,
    private val translationManager: TranslationManager,
    private val dictionaryRepository: DictionaryRepository,
    private val vocabularyRepository: VocabularyRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val voskTranscriber: VoskTranscriber
) : ViewModel() {

    private val shadowingManager = ShadowingAudioManager(appContext)
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val shadowingState: StateFlow<ShadowingState> = shadowingManager.state
    val voskState: StateFlow<VoskUiState> = voskTranscriber.state

    private val currentVideoId = MutableStateFlow("")

    val bookmarkedIndices: StateFlow<Set<Int>> = currentVideoId.flatMapLatest { vid ->
        if (vid.isBlank()) flowOf(emptySet())
        else vocabularyRepository.observeBookmarkedSegmentIndices(vid).flatMapLatest { list ->
            flowOf(list.toSet())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val isInspectedWordSaved: StateFlow<Boolean> = _uiState.flatMapLatest { state ->
        val token = state.inspectedToken?.token
        val ready = state.pipelineStage as? PipelineStage.Ready
        if (token == null || ready == null) {
            flowOf(false)
        } else {
            vocabularyRepository.observeIsWordSaved(token.surface, ready.language.code)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private var lastPositionSavedAt = 0L

    init {
        textToSpeech = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
    }

    fun loadVideo(source: VideoSource) {
        val current = _uiState.value.source
        if (current == source && _uiState.value.pipelineStage is PipelineStage.Ready) return

        val vid = when (source) {
            is VideoSource.YouTube -> source.videoId
            is VideoSource.Local -> source.videoId
            is VideoSource.Sample -> source.sampleId
        }
        currentVideoId.value = vid
        _uiState.value = PlayerUiState(
            source = source,
            pipelineStage = PipelineStage.Loading("Fetching captions...")
        )

        viewModelScope.launch {
            runCaptionPipeline(source)
        }
    }

    private suspend fun runCaptionPipeline(source: VideoSource, overrideCues: List<RawCue>? = null, overrideLang: StudyLanguage? = null) {
        runCatching {
            val videoId: String
            var title: String
            val cues: List<RawCue>
            var englishCues: List<RawCue> = emptyList()
            var trackHint: String? = null

            when (source) {
                is VideoSource.YouTube -> {
                    videoId = source.videoId
                    if (overrideCues != null) {
                        title = source.title
                        cues = overrideCues
                    } else {
                        val sampleFallback = com.example.data.media.SampleVideoCatalog.findById(source.videoId)
                        val extractedResult = runCatching {
                            captionExtractor.fetchYouTubeCaptions(source.videoId)
                        }
                        val extracted = extractedResult.getOrNull()
                        if (extracted != null && extracted.primaryCues.isNotEmpty()) {
                            title = extracted.title
                            cues = extracted.primaryCues
                            englishCues = extracted.englishCues
                            trackHint = extracted.primaryLanguageCode
                        } else if (sampleFallback != null) {
                            title = sampleFallback.title
                            cues = sampleFallback.cues
                            englishCues = sampleFallback.englishCues
                            trackHint = sampleFallback.language.code
                        } else {
                            extractedResult.exceptionOrNull()?.let { throw it }
                            title = extracted?.title ?: source.title
                            cues = emptyList()
                            trackHint = extracted?.primaryLanguageCode
                        }
                    }
                }
                is VideoSource.Local -> {
                    videoId = source.videoId
                    title = source.title
                    cues = overrideCues ?: source.subtitleUri?.let {
                        captionExtractor.readLocalSubtitleUri(Uri.parse(it))
                    }.orEmpty()
                }
                is VideoSource.Sample -> {
                    videoId = source.sampleId
                    val sample = com.example.data.media.SampleVideoCatalog.findById(source.sampleId)
                        ?: error("Sample lesson not found.")
                    title = sample.title
                    cues = overrideCues ?: sample.cues
                    englishCues = sample.englishCues
                    trackHint = sample.language.code
                }
            }

            if (cues.isEmpty()) {
                val hintLang = overrideLang ?: StudyLanguage.fromCode(trackHint).takeIf { it != StudyLanguage.OTHER } ?: StudyLanguage.JAPANESE
                _uiState.value = _uiState.value.copy(
                    pipelineStage = PipelineStage.NeedsOfflineStt(
                        reason = if (source is VideoSource.Local) {
                            "No subtitle file was paired with this video. Attach an .srt/.vtt file or transcribe speech offline with Vosk."
                        } else {
                            "This YouTube video has no accessible captions."
                        },
                        language = hintLang
                    )
                )
                return
            }

            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Loading("Detecting language...")
            )
            val sampleText = cues.take(15).joinToString(" ") { it.text }
            val detectedLanguage = overrideLang ?: languageDetector.detectLanguage(sampleText, trackHint)

            val preferOnline = preferences.value.useOnlineTranslate
            val translations = translationManager.translateSegments(
                videoId = videoId,
                sourceLang = detectedLanguage,
                cues = cues,
                englishTrackCues = englishCues,
                preferOnlineTier = preferOnline,
                onStatusUpdate = { msg ->
                    _uiState.value = _uiState.value.copy(pipelineStage = PipelineStage.Loading(msg))
                }
            )

            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Loading("Tokenizing...")
            )
            val segments = cues.mapIndexed { idx, cue ->
                val tokens = transcriptTokenizer.tokenize(cue.text, detectedLanguage)
                val tr = translations.getOrNull(idx)
                TranscriptSegment(
                    index = idx,
                    startMs = cue.startMs,
                    endMs = cue.endMs,
                    originalText = cue.text,
                    translatedText = tr?.text.orEmpty(),
                    translationTier = tr?.tierUsed.orEmpty(),
                    tokens = tokens
                )
            }

            val historyEntry = VideoHistoryEntity(
                videoId = videoId,
                title = title,
                sourceUriOrUrl = when (source) {
                    is VideoSource.YouTube -> source.originalUrl
                    is VideoSource.Local -> source.videoUri
                    is VideoSource.Sample -> source.sampleId
                },
                sourceType = when (source) {
                    is VideoSource.YouTube -> "YOUTUBE"
                    is VideoSource.Local -> "LOCAL"
                    is VideoSource.Sample -> "SAMPLE"
                },
                subtitleUri = (source as? VideoSource.Local)?.subtitleUri,
                detectedLang = detectedLanguage.code,
                lastPositionMs = vocabularyRepository.getHistoryItem(videoId)?.lastPositionMs ?: 0L,
                durationMs = segments.lastOrNull()?.endMs ?: 0L
            )
            vocabularyRepository.upsertVideoHistory(historyEntry)

            _uiState.value = _uiState.value.copy(
                durationMs = segments.lastOrNull()?.endMs ?: 0L,
                pipelineStage = PipelineStage.Ready(
                    title = title,
                    language = detectedLanguage,
                    segments = segments
                )
            )
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Error(
                    err.message ?: "Could not load captions for this video."
                )
            )
        }
    }

    fun attachLocalSubtitleAndReload(uri: Uri) {
        val current = _uiState.value.source as? VideoSource.Local ?: return
        val updated = current.copy(subtitleUri = uri.toString())
        _uiState.value = _uiState.value.copy(
            source = updated,
            pipelineStage = PipelineStage.Loading("Parsing subtitle file...")
        )
        viewModelScope.launch {
            runCaptionPipeline(updated)
        }
    }

    fun runVoskOfflineTranscription(language: StudyLanguage) {
        val localSource = _uiState.value.source as? VideoSource.Local ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Loading("Preparing Vosk ${language.displayName} model...")
            )
            runCatching {
                if (language !in voskTranscriber.state.value.installedLanguages) {
                    voskTranscriber.downloadModel(language).getOrThrow()
                }
                val cues = voskTranscriber.transcribeLocalVideo(
                    videoUri = Uri.parse(localSource.videoUri),
                    language = language,
                    onStatus = { msg ->
                        _uiState.value = _uiState.value.copy(
                            pipelineStage = PipelineStage.Loading(msg)
                        )
                    }
                )
                if (cues.isEmpty()) {
                    error("No speech detected in the local audio track.")
                }
                runCaptionPipeline(localSource, overrideCues = cues, overrideLang = language)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    pipelineStage = PipelineStage.NeedsOfflineStt(
                        reason = err.message ?: "Offline transcription failed.",
                        language = language
                    )
                )
            }
        }
    }

    fun onPlaybackProgress(positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready
        val activeIdx = if (ready != null && ready.segments.isNotEmpty()) {
            findActiveSegmentIndex(ready.segments, positionMs)
        } else 0

        _uiState.value = _uiState.value.copy(
            currentPositionMs = positionMs,
            durationMs = if (durationMs > 0L) durationMs else _uiState.value.durationMs,
            isPlaying = isPlaying,
            activeSegmentIndex = activeIdx
        )

        val now = System.currentTimeMillis()
        val vid = currentVideoId.value
        if (vid.isNotBlank() && now - lastPositionSavedAt > 4000L) {
            lastPositionSavedAt = now
            viewModelScope.launch(Dispatchers.IO) {
                vocabularyRepository.updatePlaybackPosition(vid, positionMs)
            }
        }
    }

    private fun findActiveSegmentIndex(segments: List<TranscriptSegment>, positionMs: Long): Int {
        val exact = segments.indexOfFirst { positionMs in it.startMs..it.endMs }
        if (exact >= 0) return exact
        val lastPassed = segments.indexOfLast { it.startMs <= positionMs }
        return if (lastPassed >= 0) lastPassed else 0
    }

    fun seekToSegment(index: Int) {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val clamped = index.coerceIn(0, ready.segments.lastIndex.coerceAtLeast(0))
        val target = ready.segments.getOrNull(clamped) ?: return
        _uiState.value = _uiState.value.copy(
            activeSegmentIndex = clamped,
            pendingSeekMs = target.startMs,
            currentPositionMs = target.startMs
        )
    }

    fun seekPreviousSegment() {
        seekToSegment(_uiState.value.activeSegmentIndex - 1)
    }

    fun seekNextSegment() {
        seekToSegment(_uiState.value.activeSegmentIndex + 1)
    }

    fun seekToPosition(positionMs: Long) {
        _uiState.value = _uiState.value.copy(
            pendingSeekMs = positionMs.coerceAtLeast(0L),
            currentPositionMs = positionMs.coerceAtLeast(0L)
        )
    }

    fun consumePendingSeek() {
        _uiState.value = _uiState.value.copy(pendingSeekMs = null)
    }

    fun togglePlayPause() {
        _uiState.value = _uiState.value.copy(
            requestedPlayState = !_uiState.value.isPlaying
        )
    }

    fun consumeRequestedPlayState() {
        _uiState.value = _uiState.value.copy(requestedPlayState = null)
    }

    fun replayCurrentSegment() {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val seg = ready.segments.getOrNull(_uiState.value.activeSegmentIndex) ?: return
        _uiState.value = _uiState.value.copy(
            pendingSeekMs = seg.startMs,
            requestedPlayState = true
        )
    }

    fun onTokenTapped(token: TranscriptToken, segment: TranscriptSegment) {
        if (token.isPunctuation) return
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val autoPause = preferences.value.autoPauseOnWordTap

        _uiState.value = _uiState.value.copy(
            requestedPlayState = if (autoPause && _uiState.value.isPlaying) false else null,
            inspectedToken = TokenInspectionState(
                token = token,
                segment = segment,
                lookupResult = null,
                isLoading = true
            )
        )

        viewModelScope.launch {
            val lookup = dictionaryRepository.lookupDetailed(
                surface = token.surface,
                lemma = token.lemma,
                reading = token.reading,
                romanization = token.romanization,
                partOfSpeech = token.partOfSpeech,
                language = ready.language
            )
            _uiState.value = _uiState.value.copy(
                inspectedToken = _uiState.value.inspectedToken?.copy(
                    lookupResult = lookup,
                    isLoading = false
                )
            )
        }
    }

    fun dismissTokenSheet() {
        _uiState.value = _uiState.value.copy(inspectedToken = null)
    }

    fun speakWord(text: String, speechRate: Float = 1.0f) {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        if (!ttsReady) return
        val locale = Locale.forLanguageTag(ready.language.bcp47Tag)
        textToSpeech?.language = locale
        textToSpeech?.setSpeechRate(speechRate.coerceIn(0.5f, 1.5f))
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shimaku_word")
    }

    fun toggleSaveInspectedWord() {
        val inspected = _uiState.value.inspectedToken ?: return
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val lookup = inspected.lookupResult ?: return
        val vid = currentVideoId.value
        val currentlySaved = isInspectedWordSaved.value

        viewModelScope.launch {
            if (currentlySaved) {
                vocabularyRepository.removeWord(inspected.token.surface, ready.language.code)
                showMessage("Removed '${inspected.token.surface}' from Saved Words")
            } else {
                vocabularyRepository.saveWord(
                    SavedWordEntity(
                        word = inspected.token.surface,
                        lemma = lookup.lemma,
                        reading = lookup.reading,
                        romanization = lookup.romanization,
                        partOfSpeech = lookup.partOfSpeech,
                        definition = lookup.definitions.joinToString("; "),
                        sourceSentence = inspected.segment.originalText,
                        sourceTranslation = inspected.segment.translatedText,
                        videoId = vid,
                        language = ready.language.code
                    )
                )
                showMessage("Saved '${inspected.token.surface}'")
            }
        }
    }

    fun toggleBookmarkCurrentSegment() {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val idx = _uiState.value.activeSegmentIndex
        val seg = ready.segments.getOrNull(idx) ?: return
        val vid = currentVideoId.value
        val alreadyBookmarked = idx in bookmarkedIndices.value

        viewModelScope.launch {
            vocabularyRepository.toggleSentenceBookmark(
                BookmarkedSentenceEntity(
                    videoId = vid,
                    videoTitle = ready.title,
                    segmentIndex = idx,
                    startMs = seg.startMs,
                    endMs = seg.endMs,
                    originalText = seg.originalText,
                    translatedText = seg.translatedText,
                    language = ready.language.code
                ),
                currentlyBookmarked = alreadyBookmarked
            )
            showMessage(if (alreadyBookmarked) "Bookmark removed" else "Sentence bookmarked")
        }
    }

    fun cycleLearningAids() {
        viewModelScope.launch {
            preferencesRepository.cycleLearningAidMode()
            val nextMode = LearningAidMode.entries[
                (preferences.value.learningAidMode.ordinal + 1) % LearningAidMode.entries.size
            ]
            showMessage(nextMode.label)
        }
    }

    fun toggleShadowingBar() {
        if (!shadowingManager.state.value.isVisible && _uiState.value.isPlaying) {
            _uiState.value = _uiState.value.copy(requestedPlayState = false)
        }
        shadowingManager.toggleVisibility()
    }

    fun startShadowingRecording() {
        if (_uiState.value.isPlaying) {
            _uiState.value = _uiState.value.copy(requestedPlayState = false)
        }
        shadowingManager.startRecording()
    }

    fun stopShadowingRecording() {
        shadowingManager.stopRecording()
    }

    fun toggleShadowingPlayback() {
        shadowingManager.toggleSelfPlayback()
    }

    fun runShadowingSpeechCheck() {
        val lang = (_uiState.value.pipelineStage as? PipelineStage.Ready)?.language ?: StudyLanguage.JAPANESE
        shadowingManager.startSpeechCheck(lang.bcp47Tag)
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(snackbarMessage = null)
    }

    private fun showMessage(msg: String) {
        _uiState.value = _uiState.value.copy(snackbarMessage = msg)
    }

    override fun onCleared() {
        super.onCleared()
        shadowingManager.release()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
    }

    class Factory(
        private val appContext: Context,
        private val captionExtractor: CaptionExtractor,
        private val languageDetector: LanguageDetector,
        private val transcriptTokenizer: TranscriptTokenizer,
        private val translationManager: TranslationManager,
        private val dictionaryRepository: DictionaryRepository,
        private val vocabularyRepository: VocabularyRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val voskTranscriber: VoskTranscriber
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(
                appContext,
                captionExtractor,
                languageDetector,
                transcriptTokenizer,
                translationManager,
                dictionaryRepository,
                vocabularyRepository,
                preferencesRepository,
                voskTranscriber
            ) as T
        }
    }
}
