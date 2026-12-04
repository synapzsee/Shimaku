package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.PipelineStage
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
            listState.animateScrollToItem(idx)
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
                // Top ~30% Video Region + Overlay Back/Saved Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(videoHeight)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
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
                                pendingSeekMs = uiState.pendingSeekMs,
                                requestedPlayState = uiState.requestedPlayState,
                                onSeekConsumed = viewModel::consumePendingSeek,
                                onPlayStateConsumed = viewModel::consumeRequestedPlayState,
                                onProgress = viewModel::onPlaybackProgress
                            )
                        }
                        is VideoSource.Sample -> {
                            val ready = uiState.pipelineStage as? PipelineStage.Ready
                            SampleVideoStage(
                                title = source.title,
                                language = ready?.language ?: StudyLanguage.JAPANESE,
                                segments = ready?.segments.orEmpty(),
                                activeSegmentIndex = uiState.activeSegmentIndex,
                                durationMs = uiState.durationMs,
                                pendingSeekMs = uiState.pendingSeekMs,
                                requestedPlayState = uiState.requestedPlayState,
                                onSeekConsumed = viewModel::consumePendingSeek,
                                onPlayStateConsumed = viewModel::consumeRequestedPlayState,
                                onProgress = viewModel::onPlaybackProgress,
                                onSpeakLine = { line -> viewModel.speakWord(line) }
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
                                        Color.Black.copy(alpha = 0.52f),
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
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f)
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        val readyStage = uiState.pipelineStage as? PipelineStage.Ready
                        if (readyStage != null) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f),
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

                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f)
                        ) {
                            IconButton(
                                onClick = onOpenSavedWords,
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
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.82f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(34.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stage.message,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                if (voskState.downloadingLanguage != null) {
                                    LinearProgressIndicator(
                                        progress = { voskState.progress },
                                        modifier = Modifier.fillMaxWidth(0.7f)
                                    )
                                }
                            }
                        }
                    }

                    ThinVideoScrubber(
                        positionMs = uiState.currentPositionMs,
                        durationMs = uiState.durationMs,
                        onSeekTo = viewModel::seekToPosition,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // Compact inline shadowing recorder right below the video scrubber
                CompactShadowingBar(
                    state = shadowingState,
                    onStartRecord = viewModel::startShadowingRecording,
                    onStopRecord = viewModel::stopShadowingRecording,
                    onTogglePlaySelf = viewModel::toggleShadowingPlayback,
                    onReplayClip = viewModel::replayCurrentSegment,
                    onRunSpeechCheck = viewModel::runShadowingSpeechCheck
                )

                // Transcript Pane + Minimal Side Rail
                val isReady = uiState.pipelineStage is PipelineStage.Ready
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .let { if (!isReady) it.navigationBarsPadding() else it }
                ) {
                    when (val stage = uiState.pipelineStage) {
                        is PipelineStage.Idle,
                        is PipelineStage.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Preparing interactive transcript...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
                                        text = "Choose spoken language for offline Vosk transcription:",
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
                                        Text("Try Another Video")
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
                                    onClick = { viewModel.loadVideo(source) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Retry")
                                }
                            }
                        }

                        is PipelineStage.Ready -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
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
                                    TranscriptCard(
                                        segment = segment,
                                        isActive = idx == uiState.activeSegmentIndex,
                                        isBookmarked = idx in bookmarkedIndices,
                                        learningAidMode = prefs.learningAidMode,
                                        onCardClick = { viewModel.seekToSegment(idx) },
                                        onTokenClick = { token -> viewModel.onTokenTapped(token, segment) }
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

                // Bottom Thumb Dock when transcript is ready
                if (uiState.pipelineStage is PipelineStage.Ready) {
                    PlayerThumbDock(
                        isPlaying = uiState.isPlaying,
                        isShadowingActive = shadowingState.isVisible,
                        learningAidMode = prefs.learningAidMode,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onReplayLine = viewModel::replayCurrentSegment,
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
