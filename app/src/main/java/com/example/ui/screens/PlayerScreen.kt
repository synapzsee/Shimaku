package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.PipelineStage
import com.example.domain.model.PrepStepItem
import com.example.domain.model.StudyLanguage
import com.example.domain.model.VideoSource
import com.example.ui.components.CompactShadowingBar
import com.example.ui.components.LocalVideoPane
import com.example.ui.components.MinimalTranscriptRail
import com.example.ui.components.PlayerThumbDock
import com.example.ui.components.SampleVideoStage
import com.example.ui.components.ThinVideoScrubber
import com.example.ui.components.TranscriptCard
import com.example.ui.components.WordDefinitionSheet
import com.example.ui.components.YouTubeVideoPane
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.rubberBandOverscroll
import com.example.ui.theme.staggeredRowReveal
import com.example.ui.theme.tactilePressScale
import com.example.ui.viewmodel.PlayerViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    source: VideoSource,
    viewModel: PlayerViewModel,
    onNavigateBack: () -> Unit,
    onOpenSavedWords: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val bookmarkedIndices by viewModel.bookmarkedIndices.collectAsStateWithLifecycle()
    val isWordSaved by viewModel.isInspectedWordSaved.collectAsStateWithLifecycle()
    val shadowingState by viewModel.shadowingState.collectAsStateWithLifecycle()
    val voskState by viewModel.voskState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val attachSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.attachLocalSubtitleAndReload(uri)
        }
    }

    LaunchedEffect(source) {
        viewModel.loadVideo(source)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    LaunchedEffect(uiState.activeSegmentIndex, uiState.pipelineStage) {
        val ready = uiState.pipelineStage as? PipelineStage.Ready ?: return@LaunchedEffect
        if (ready.segments.isNotEmpty() && !listState.isScrollInProgress && uiState.inspectedToken == null) {
            val idx = uiState.activeSegmentIndex.coerceIn(0, ready.segments.lastIndex)
            if (reduceMotion) {
                listState.scrollToItem(idx)
            } else {
                listState.animateScrollToItem(idx)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val videoHeight = maxHeight * 0.30f

            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(videoHeight)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    val readyStage = uiState.pipelineStage as? PipelineStage.Ready
                    when (source) {
                        is VideoSource.YouTube -> {
                            YouTubeVideoPane(
                                videoId = source.videoId,
                                pendingSeekMs = uiState.pendingSeekMs,
                                requestedPlayState = uiState.requestedPlayState,
                                onSeekConsumed = viewModel::consumePendingSeek,
                                onPlayStateConsumed = viewModel::consumeRequestedPlayState,
                                onProgress = viewModel::onPlaybackProgress
                            )
                        }
                        is VideoSource.Local -> {
                            LocalVideoPane(
                                videoUriString = source.videoUri,
                                playbackSpeed = prefs.playbackSpeed,
                                pendingSeekMs = uiState.pendingSeekMs,
                                requestedPlayState = uiState.requestedPlayState,
                                onSeekConsumed = viewModel::consumePendingSeek,
                                onPlayStateConsumed = viewModel::consumeRequestedPlayState,
                                onProgress = viewModel::onPlaybackProgress
                            )
                        }
                        is VideoSource.Sample -> {
                            SampleVideoStage(
                                title = source.title,
                                language = readyStage?.language ?: StudyLanguage.JAPANESE,
                                segments = readyStage?.segments.orEmpty(),
                                activeSegmentIndex = uiState.activeSegmentIndex,
                                activeTokenIndex = uiState.activeTokenIndex,
                                durationMs = uiState.durationMs,
                                syncedAudioPath = readyStage?.syncedAudioPath,
                                playbackSpeed = prefs.playbackSpeed,
                                pendingSeekMs = uiState.pendingSeekMs,
                                requestedPlayState = uiState.requestedPlayState,
                                onSeekConsumed = viewModel::consumePendingSeek,
                                onPlayStateConsumed = viewModel::consumeRequestedPlayState,
                                onProgress = viewModel::onPlaybackProgress,
                                onSpeakLine = { line -> viewModel.speakWord(line, prefs.playbackSpeed) },
                                onCycleSpeed = viewModel::cyclePlaybackSpeed
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.50f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val backInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                            modifier = Modifier.tactilePressScale(backInteraction)
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                interactionSource = backInteraction,
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (readyStage != null) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "${readyStage.title} · ${readyStage.language.displayName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        val savedInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                            modifier = Modifier.tactilePressScale(savedInteraction)
                        ) {
                            IconButton(
                                onClick = onOpenSavedWords,
                                interactionSource = savedInteraction,
                                modifier = Modifier.testTag("player_saved_words_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmarks,
                                    contentDescription = "Saved Words",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    val stage = uiState.pipelineStage
                    if (stage is PipelineStage.Loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text(
                                    text = stage.message,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                if (stage.detail.isNotBlank()) {
                                    Text(
                                        text = stage.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                val targetProg = when {
                                    voskState.downloadingLanguage != null -> voskState.progress
                                    stage.progress != null -> stage.progress
                                    else -> null
                                }
                                if (targetProg != null) {
                                    val animatedProg by animateFloatAsState(
                                        targetValue = targetProg.coerceIn(0f, 1f),
                                        animationSpec = if (reduceMotion) snap() else ShimakuMotion.enterTween(180),
                                        label = "prep_progress"
                                    )
                                    LinearProgressIndicator(
                                        progress = { animatedProg },
                                        modifier = Modifier
                                            .fillMaxWidth(0.75f)
                                            .testTag("prep_progress_bar")
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(0.75f))
                                }
                            }
                        }
                    }

                    ThinVideoScrubber(
                        positionMsFlow = viewModel.playbackPositionMs,
                        durationMs = uiState.durationMs,
                        onSeekTo = viewModel::seekToPosition,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // Inline missing TTS voice pack prompt when system voice data is unavailable
                val missingLang = uiState.missingTtsVoice
                if (missingLang != null) {
                    MissingVoiceBanner(
                        language = missingLang,
                        onInstallVoice = {
                            runCatching {
                                context.startActivity(
                                    Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        onDismiss = viewModel::dismissMissingVoicePrompt
                    )
                }

                CompactShadowingBar(
                    state = shadowingState,
                    onStartRecord = viewModel::startShadowingRecording,
                    onStopRecord = viewModel::stopShadowingRecording,
                    onTogglePlaySelf = viewModel::toggleShadowingPlayback,
                    onReplayClip = viewModel::replayCurrentSegment,
                    onRunSpeechCheck = viewModel::runShadowingSpeechCheck
                )

                val isReady = uiState.pipelineStage is PipelineStage.Ready
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .let { if (!isReady) it.navigationBarsPadding() else it }
                ) {
                    AnimatedContent(
                        targetState = uiState.pipelineStage,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                            } else {
                                fadeIn(ShimakuMotion.enterTween()) togetherWith fadeOut(ShimakuMotion.exitTween())
                            }
                        },
                        contentKey = { it::class },
                        label = "player_stage_content"
                    ) { stage ->
                        when (stage) {
                            is PipelineStage.Idle,
                            is PipelineStage.Loading -> {
                                val loadingStage = stage as? PipelineStage.Loading
                                PreparationChecklistPane(
                                    steps = loadingStage?.steps.orEmpty(),
                                    detail = loadingStage?.detail.orEmpty()
                                )
                            }

                            is PipelineStage.NeedsOfflineStt -> {
                                var selectedLang by remember { mutableStateOf(stage.language) }
                                val supportedStt = listOf(
                                    StudyLanguage.JAPANESE,
                                    StudyLanguage.CHINESE,
                                    StudyLanguage.FRENCH,
                                    StudyLanguage.ENGLISH
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = stage.reason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))

                                    if (source is VideoSource.Local) {
                                        Text(
                                            text = "Pick the spoken language to transcribe speech offline:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            supportedStt.forEach { lang ->
                                                FilterChip(
                                                    selected = selectedLang == lang,
                                                    onClick = { selectedLang = lang },
                                                    label = { Text(lang.displayName) }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(
                                            onClick = { viewModel.runVoskOfflineTranscription(selectedLang) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("run_vosk_stt_button")
                                        ) {
                                            Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Transcribe Offline with Vosk")
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedButton(
                                            onClick = {
                                                attachSubtitleLauncher.launch(
                                                    arrayOf("text/*", "application/x-subrip", "text/vtt", "*/*")
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("attach_srt_vtt_button")
                                        ) {
                                            Icon(Icons.Rounded.Subtitles, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Attach .srt or .vtt Subtitle File")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onNavigateBack,
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Choose Another Video")
                                        }
                                    }
                                }
                            }

                            is PipelineStage.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = stage.message,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = { viewModel.reloadCurrentVideo() },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Try Loading Again")
                                    }
                                }
                            }

                            is PipelineStage.Ready -> {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .rubberBandOverscroll(),
                                        contentPadding = PaddingValues(
                                            start = 14.dp,
                                            end = 68.dp,
                                            top = 12.dp,
                                            bottom = 16.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = stage.segments,
                                            key = { _, seg -> seg.index }
                                        ) { idx, segment ->
                                            val onCardClick = remember(viewModel, idx) { { viewModel.seekToSegment(idx) } }
                                            val onTokenClick = remember(viewModel, segment) {
                                                { token: com.example.domain.model.TranscriptToken ->
                                                    viewModel.onTokenTapped(token, segment)
                                                }
                                            }
                                            TranscriptCard(
                                                segment = segment,
                                                isActive = idx == uiState.activeSegmentIndex,
                                                activeTokenIndex = if (idx == uiState.activeSegmentIndex) uiState.activeTokenIndex else -1,
                                                isBookmarked = idx in bookmarkedIndices,
                                                learningAidMode = prefs.learningAidMode,
                                                onCardClick = onCardClick,
                                                onTokenClick = onTokenClick,
                                                modifier = Modifier.staggeredRowReveal(idx)
                                            )
                                        }
                                    }

                                    MinimalTranscriptRail(
                                        isCurrentBookmarked = uiState.activeSegmentIndex in bookmarkedIndices,
                                        onPreviousSegment = viewModel::seekPreviousSegment,
                                        onNextSegment = viewModel::seekNextSegment,
                                        onToggleBookmark = viewModel::toggleBookmarkCurrentSegment,
                                        onOpenSavedWords = onOpenSavedWords,
                                        modifier = Modifier.align(Alignment.CenterEnd)
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.pipelineStage is PipelineStage.Ready) {
                    PlayerThumbDock(
                        isPlaying = uiState.isPlaying,
                        isShadowingActive = shadowingState.isVisible,
                        learningAidMode = prefs.learningAidMode,
                        playbackSpeed = prefs.playbackSpeed,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onReplayLine = viewModel::replayCurrentSegment,
                        onCycleSpeed = viewModel::cyclePlaybackSpeed,
                        onToggleShadowing = viewModel::toggleShadowingBar,
                        onCycleLearningAids = viewModel::cycleLearningAids
                    )
                }
            }
        }
    }

    uiState.inspectedToken?.let { inspected ->
        WordDefinitionSheet(
            inspection = inspected,
            isSaved = isWordSaved,
            onSpeakWord = { text, rate -> viewModel.speakWord(text, rate) },
            onToggleSave = viewModel::toggleSaveInspectedWord,
            onDismiss = viewModel::dismissTokenSheet
        )
    }
}

@Composable
private fun PreparationChecklistPane(
    steps: List<PrepStepItem>,
    detail: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "Syncing captions and voice",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (detail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("prep_step_checklist")
        ) {
            steps.forEachIndexed { idx, step ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.staggeredRowReveal(idx)
                ) {
                    when {
                        step.isDone -> Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Completed",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        step.isCurrent -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = "Waiting",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = step.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (step.isCurrent) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (step.isDone || step.isCurrent) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MissingVoiceBanner(
    language: StudyLanguage,
    onInstallVoice: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("missing_voice_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.RecordVoiceOver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${language.displayName} TTS voice pack is missing. Using timed captions until installed.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            TextButton(
                onClick = onInstallVoice,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("install_tts_voice_button")
            ) {
                Text("Install")
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss voice notice",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
