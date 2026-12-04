package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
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
import com.example.data.media.TtsAudioPrepManager
import com.example.data.media.VoskTranscriber
import com.example.data.media.VoskUiState
import com.example.data.media.WordTimingCalculator
import com.example.data.preferences.LearningAidMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DictionaryRepository
import com.example.data.repository.VocabularyRepository
import com.example.domain.model.DictionaryLookupResult
import com.example.domain.model.PipelineStage
import com.example.domain.model.PrepStepItem
import com.example.domain.model.PrepStepKind
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptSegment
import com.example.domain.model.TranscriptToken
import com.example.domain.model.VideoSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TokenInspectionState(
    val token: TranscriptToken,
    val segment: TranscriptSegment,
    val lookupResult: DictionaryLookupResult? = null,
    val isLoading: Boolean = true
)

data class PlayerUiState(
    val source: VideoSource? = null,
    val pipelineStage: PipelineStage = PipelineStage.Idle,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val activeSegmentIndex: Int = 0,
    val activeTokenIndex: Int = -1,
    val inspectedToken: TokenInspectionState? = null,
    val pendingSeekMs: Long? = null,
    val requestedPlayState: Boolean? = null,
    val missingTtsVoice: StudyLanguage? = null,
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
    private val voskTranscriber: VoskTranscriber,
    private val ttsAudioPrepManager: TtsAudioPrepManager
) : ViewModel() {

    private val shadowingManager = ShadowingAudioManager(appContext)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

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
    private var loadJob: Job? = null
    private var tokenLookupJob: Job? = null
    private var savePositionJob: Job? = null

    fun loadVideo(source: VideoSource) {
        val current = _uiState.value.source
        if (current == source && _uiState.value.pipelineStage is PipelineStage.Ready) return

        loadJob?.cancel()
        tokenLookupJob?.cancel()

        val vid = when (source) {
            is VideoSource.YouTube -> source.videoId
            is VideoSource.Local -> source.videoId
            is VideoSource.Sample -> source.sampleId
        }
        currentVideoId.value = vid
        _playbackPositionMs.value = 0L
        val includeVoice = source is VideoSource.Sample
        _uiState.value = PlayerUiState(
            source = source,
            pipelineStage = PipelineStage.Loading(
                message = "Loading captions",
                steps = buildSteps(PrepStepKind.CAPTIONS, includeVoice),
                progress = 0.08f,
                detail = "Reading subtitle track"
            )
        )

        loadJob = viewModelScope.launch {
            runCaptionPipeline(source)
        }
    }

    fun reloadCurrentVideo() {
        val src = _uiState.value.source ?: return
        _uiState.value = _uiState.value.copy(pipelineStage = PipelineStage.Idle)
        loadVideo(src)
    }

    private fun buildSteps(activeKind: PrepStepKind, includeVoice: Boolean): List<PrepStepItem> {
        val defs = buildList {
            add(PrepStepKind.CAPTIONS to "Load captions")
            add(PrepStepKind.LANGUAGE to "Identify language")
            add(PrepStepKind.TRANSLATION to "Prepare translations")
            add(PrepStepKind.TOKENIZATION to "Map word tokens")
            if (includeVoice) {
                add(PrepStepKind.VOICE_AUDIO to "Prepare voice audio")
            }
        }
        val activeIdx = defs.indexOfFirst { it.first == activeKind }.coerceAtLeast(0)
        return defs.mapIndexed { idx, (kind, label) ->
            PrepStepItem(
                kind = kind,
                label = label,
                isDone = idx < activeIdx,
                isCurrent = idx == activeIdx
            )
        }
    }

    private suspend fun runCaptionPipeline(
        source: VideoSource,
        overrideCues: List<RawCue>? = null,
        overrideLang: StudyLanguage? = null
    ) {
        val includeVoice = source is VideoSource.Sample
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
                        extractedResult.exceptionOrNull()?.let { err ->
                            if (err is CancellationException) throw err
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
                        ?: error("Lesson was not found in the sample library.")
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
                            "No subtitle file is attached to this video yet. Pick an .srt or .vtt file, or transcribe speech offline with Vosk."
                        } else {
                            "This YouTube video has no accessible subtitle tracks."
                        },
                        language = hintLang
                    )
                )
                return
            }

            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Loading(
                    message = "Identifying language",
                    steps = buildSteps(PrepStepKind.LANGUAGE, includeVoice),
                    progress = 0.22f,
                    detail = "${cues.size} caption lines found"
                )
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
                    _uiState.value = _uiState.value.copy(
                        pipelineStage = PipelineStage.Loading(
                            message = "Preparing translations",
                            steps = buildSteps(PrepStepKind.TRANSLATION, includeVoice),
                            progress = 0.42f,
                            detail = msg
                        )
                    )
                }
            )

            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Loading(
                    message = "Mapping word tokens",
                    steps = buildSteps(PrepStepKind.TOKENIZATION, includeVoice),
                    progress = if (includeVoice) 0.56f else 0.85f,
                    detail = "Splitting ${detectedLanguage.displayName} words and readings"
                )
            )

            transcriptTokenizer.prewarm(detectedLanguage)
            var finalSegments = coroutineScope {
                cues.mapIndexed { idx, cue ->
                    async(Dispatchers.Default) {
                        val tokens = transcriptTokenizer.tokenize(cue.text, detectedLanguage)
                        val tr = translations.getOrNull(idx)
                        val base = TranscriptSegment(
                            index = idx,
                            startMs = cue.startMs,
                            endMs = cue.endMs,
                            originalText = cue.text,
                            translatedText = tr?.text.orEmpty(),
                            translationTier = tr?.tierUsed.orEmpty(),
                            tokens = tokens
                        )
                        if (source is VideoSource.Sample) base
                        else WordTimingCalculator.assignProportionalTimings(base, detectedLanguage)
                    }
                }.awaitAll()
            }
            var syncedAudioPath: String? = null
            var missingTtsVoice: StudyLanguage? = null

            if (source is VideoSource.Sample) {
                val totalLines = cues.size
                _uiState.value = _uiState.value.copy(
                    pipelineStage = PipelineStage.Loading(
                        message = "Preparing voice audio",
                        steps = buildSteps(PrepStepKind.VOICE_AUDIO, true),
                        progress = 0.60f,
                        detail = "Synthesizing line 0 of $totalLines"
                    )
                )

                val prepResult = ttsAudioPrepManager.prepareLessonAudio(
                    lessonId = videoId,
                    language = detectedLanguage,
                    lines = cues.map { it.text },
                    onLineProgress = { done, total ->
                        val frac = 0.60f + (0.38f * (done.toFloat() / total.coerceAtLeast(1)))
                        _uiState.value = _uiState.value.copy(
                            pipelineStage = PipelineStage.Loading(
                                message = "Preparing voice audio",
                                steps = buildSteps(PrepStepKind.VOICE_AUDIO, true),
                                progress = frac.coerceIn(0f, 0.98f),
                                detail = "Line $done of $total ready"
                            )
                        )
                    }
                )

                syncedAudioPath = prepResult.syncedAudioPath
                missingTtsVoice = prepResult.missingVoiceLanguage

                if (syncedAudioPath != null && prepResult.lineInfos.size == finalSegments.size) {
                    finalSegments = withContext(Dispatchers.Default) {
                        var cursor = 0L
                        finalSegments.mapIndexed { idx, seg ->
                            val info = prepResult.lineInfos[idx]
                            val lineStart = cursor
                            val lineEnd = cursor + info.durationMs
                            val timedTokens = WordTimingCalculator.assignTimedTokensForLine(
                                tokens = seg.tokens,
                                segmentStartMs = lineStart,
                                speechStartOffsetMs = info.speechStartMs,
                                speechEndOffsetMs = info.speechEndMs,
                                language = detectedLanguage
                            )
                            cursor = lineEnd + TtsAudioPrepManager.GAP_BETWEEN_LINES_MS
                            seg.copy(
                                startMs = lineStart,
                                endMs = lineEnd,
                                tokens = timedTokens,
                                audioPath = syncedAudioPath
                            )
                        }
                    }
                } else {
                    finalSegments = withContext(Dispatchers.Default) {
                        finalSegments.map { WordTimingCalculator.assignProportionalTimings(it, detectedLanguage) }
                    }
                }
            }

            val totalDurationMs = finalSegments.lastOrNull()?.endMs ?: 0L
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
                durationMs = totalDurationMs
            )
            vocabularyRepository.upsertVideoHistory(historyEntry)

            val firstTokenIdx = finalSegments.firstOrNull()?.let {
                WordTimingCalculator.findActiveTokenIndex(it.tokens, it.startMs)
            } ?: -1

            _uiState.value = _uiState.value.copy(
                durationMs = totalDurationMs,
                activeSegmentIndex = 0,
                activeTokenIndex = firstTokenIdx,
                missingTtsVoice = missingTtsVoice,
                requestedPlayState = if (source is VideoSource.Sample) true else null,
                pipelineStage = PipelineStage.Ready(
                    title = title,
                    language = detectedLanguage,
                    segments = finalSegments,
                    syncedAudioPath = syncedAudioPath,
                    missingTtsVoice = missingTtsVoice
                )
            )
        }.onFailure { err ->
            if (err is CancellationException) throw err
            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Error(
                    err.message ?: "We could not load captions for this video. Check your connection or attach a local subtitle file."
                )
            )
        }
    }

    fun attachLocalSubtitleAndReload(uri: Uri) {
        val current = _uiState.value.source as? VideoSource.Local ?: return
        loadJob?.cancel()
        val updated = current.copy(subtitleUri = uri.toString())
        _uiState.value = _uiState.value.copy(
            source = updated,
            pipelineStage = PipelineStage.Loading(
                message = "Reading subtitle file",
                steps = buildSteps(PrepStepKind.CAPTIONS, false),
                progress = 0.1f,
                detail = "Parsing timestamps and text"
            )
        )
        loadJob = viewModelScope.launch {
            runCaptionPipeline(updated)
        }
    }

    fun runVoskOfflineTranscription(language: StudyLanguage) {
        val localSource = _uiState.value.source as? VideoSource.Local ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                pipelineStage = PipelineStage.Loading(
                    message = "Preparing Vosk ${language.displayName} model",
                    steps = buildSteps(PrepStepKind.CAPTIONS, false),
                    progress = 0.15f,
                    detail = "Checking offline speech model"
                )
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
                            pipelineStage = PipelineStage.Loading(
                                message = "Transcribing audio offline",
                                steps = buildSteps(PrepStepKind.CAPTIONS, false),
                                progress = 0.35f,
                                detail = msg
                            )
                        )
                    }
                )
                if (cues.isEmpty()) {
                    error("No spoken dialogue was detected in the video audio track.")
                }
                runCaptionPipeline(localSource, overrideCues = cues, overrideLang = language)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.value = _uiState.value.copy(
                    pipelineStage = PipelineStage.NeedsOfflineStt(
                        reason = err.message ?: "Offline transcription could not finish. Try another spoken language or attach an .srt file.",
                        language = language
                    )
                )
            }
        }
    }

    fun onPlaybackProgress(positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        _playbackPositionMs.value = positionMs

        val current = _uiState.value
        val ready = current.pipelineStage as? PipelineStage.Ready
        val offsetMs = preferences.value.captionSyncOffsetMs.toLong()
        val adjustedPos = (positionMs + offsetMs).coerceAtLeast(0L)

        val activeIdx = if (ready != null && ready.segments.isNotEmpty()) {
            findActiveSegmentIndex(ready.segments, adjustedPos)
        } else 0

        val activeSeg = ready?.segments?.getOrNull(activeIdx)
        val activeTokenIdx = if (activeSeg != null && adjustedPos in activeSeg.startMs..activeSeg.endMs) {
            WordTimingCalculator.findActiveTokenIndex(activeSeg.tokens, adjustedPos)
        } else {
            -1
        }

        val resolvedDuration = if (durationMs > 0L) durationMs else current.durationMs
        if (current.activeSegmentIndex != activeIdx ||
            current.activeTokenIndex != activeTokenIdx ||
            current.isPlaying != isPlaying ||
            current.durationMs != resolvedDuration
        ) {
            _uiState.value = current.copy(
                durationMs = resolvedDuration,
                isPlaying = isPlaying,
                activeSegmentIndex = activeIdx,
                activeTokenIndex = activeTokenIdx
            )
        }

        val now = System.currentTimeMillis()
        val vid = currentVideoId.value
        if (vid.isNotBlank() && now - lastPositionSavedAt > 4000L && savePositionJob?.isActive != true) {
            lastPositionSavedAt = now
            savePositionJob = viewModelScope.launch {
                vocabularyRepository.updatePlaybackPosition(vid, positionMs)
            }
        }
    }

    private fun findActiveSegmentIndex(segments: List<TranscriptSegment>, positionMs: Long): Int {
        if (segments.isEmpty()) return 0
        var low = 0
        var high = segments.lastIndex
        var candidate = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            val seg = segments[mid]
            if (positionMs < seg.startMs) {
                high = mid - 1
            } else if (positionMs > seg.endMs) {
                candidate = mid
                low = mid + 1
            } else {
                return mid
            }
        }
        return candidate
    }

    fun seekToSegment(index: Int) {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val clamped = index.coerceIn(0, ready.segments.lastIndex.coerceAtLeast(0))
        val target = ready.segments.getOrNull(clamped) ?: return
        val tokenIdx = WordTimingCalculator.findActiveTokenIndex(target.tokens, target.startMs)
        _playbackPositionMs.value = target.startMs
        _uiState.value = _uiState.value.copy(
            activeSegmentIndex = clamped,
            activeTokenIndex = tokenIdx,
            pendingSeekMs = target.startMs
        )
    }

    fun seekPreviousSegment() {
        seekToSegment(_uiState.value.activeSegmentIndex - 1)
    }

    fun seekNextSegment() {
        seekToSegment(_uiState.value.activeSegmentIndex + 1)
    }

    fun seekToPosition(positionMs: Long) {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready
        val clamped = positionMs.coerceAtLeast(0L)
        val activeIdx = if (ready != null && ready.segments.isNotEmpty()) {
            findActiveSegmentIndex(ready.segments, clamped)
        } else 0
        val tokenIdx = ready?.segments?.getOrNull(activeIdx)?.let {
            WordTimingCalculator.findActiveTokenIndex(it.tokens, clamped)
        } ?: -1

        _playbackPositionMs.value = clamped
        _uiState.value = _uiState.value.copy(
            pendingSeekMs = clamped,
            activeSegmentIndex = activeIdx,
            activeTokenIndex = tokenIdx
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
        val tokenIdx = WordTimingCalculator.findActiveTokenIndex(seg.tokens, seg.startMs)
        _playbackPositionMs.value = seg.startMs
        _uiState.value = _uiState.value.copy(
            activeTokenIndex = tokenIdx,
            pendingSeekMs = seg.startMs,
            requestedPlayState = true
        )
    }

    fun cyclePlaybackSpeed() {
        viewModelScope.launch {
            preferencesRepository.cyclePlaybackSpeed()
        }
    }

    fun dismissMissingVoicePrompt() {
        _uiState.value = _uiState.value.copy(missingTtsVoice = null)
    }

    fun onTokenTapped(token: TranscriptToken, segment: TranscriptSegment) {
        if (token.isPunctuation) return
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        val autoPause = preferences.value.autoPauseOnWordTap

        tokenLookupJob?.cancel()

        _uiState.value = _uiState.value.copy(
            requestedPlayState = if (autoPause && _uiState.value.isPlaying) false else null,
            inspectedToken = TokenInspectionState(
                token = token,
                segment = segment,
                lookupResult = null,
                isLoading = true
            )
        )

        tokenLookupJob = viewModelScope.launch {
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
        tokenLookupJob?.cancel()
        _uiState.value = _uiState.value.copy(inspectedToken = null)
    }

    fun speakWord(text: String, speechRate: Float = 1.0f) {
        val ready = _uiState.value.pipelineStage as? PipelineStage.Ready ?: return
        viewModelScope.launch {
            ttsAudioPrepManager.speakWord(text, ready.language, speechRate)
        }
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
        private val voskTranscriber: VoskTranscriber,
        private val ttsAudioPrepManager: TtsAudioPrepManager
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
                voskTranscriber,
                ttsAudioPrepManager
            ) as T
        }
    }
}
