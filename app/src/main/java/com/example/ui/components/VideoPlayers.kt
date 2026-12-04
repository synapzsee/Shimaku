package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.media.ShadowingState
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptSegment
import com.example.ui.theme.LocalShimakuExtendedColors
import com.example.util.formatTimestampMs
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

@Composable
fun SampleVideoStage(
    title: String,
    language: StudyLanguage,
    segments: List<TranscriptSegment>,
    activeSegmentIndex: Int,
    durationMs: Long,
    pendingSeekMs: Long?,
    requestedPlayState: Boolean?,
    onSeekConsumed: () -> Unit,
    onPlayStateConsumed: () -> Unit,
    onProgress: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    onSpeakLine: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var localPositionMs by remember(segments) { mutableLongStateOf(0L) }
    var isPlaying by remember(segments) { mutableStateOf(true) }
    var speakLinesOnAdvance by remember { mutableStateOf(true) }
    var lastSpokenIndex by remember { mutableStateOf(-1) }

    val totalDuration = durationMs.takeIf { it > 0L }
        ?: segments.lastOrNull()?.endMs
        ?: 24_000L

    LaunchedEffect(pendingSeekMs) {
        val seek = pendingSeekMs ?: return@LaunchedEffect
        localPositionMs = seek.coerceIn(0L, totalDuration)
        lastSpokenIndex = -1
        onSeekConsumed()
        onProgress(localPositionMs, totalDuration, isPlaying)
    }

    LaunchedEffect(requestedPlayState) {
        val req = requestedPlayState ?: return@LaunchedEffect
        isPlaying = req
        if (!req) lastSpokenIndex = -1
        onPlayStateConsumed()
        onProgress(localPositionMs, totalDuration, isPlaying)
    }

    LaunchedEffect(isPlaying, totalDuration, segments) {
        while (isPlaying && segments.isNotEmpty()) {
            delay(100L)
            localPositionMs += 100L
            if (localPositionMs >= totalDuration) {
                localPositionMs = 0L
                lastSpokenIndex = -1
            }
            onProgress(localPositionMs, totalDuration, true)
        }
    }

    val currentSegment = segments.getOrNull(activeSegmentIndex)
    LaunchedEffect(activeSegmentIndex, isPlaying, speakLinesOnAdvance) {
        if (isPlaying && speakLinesOnAdvance && currentSegment != null && activeSegmentIndex != lastSpokenIndex) {
            lastSpokenIndex = activeSegmentIndex
            onSpeakLine(currentSegment.originalText)
        }
    }

    val stageGradient = Brush.radialGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
            MaterialTheme.colorScheme.surfaceContainerLowest
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .background(stageGradient)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(26.dp))

            AnimatedContent(
                targetState = currentSegment,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "sample_caption_transition"
            ) { seg ->
                if (seg != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = seg.originalText,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (seg.translatedText.isNotBlank()) {
                            Text(
                                text = seg.translatedText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                ) {
                    IconButton(
                        onClick = {
                            isPlaying = !isPlaying
                            onProgress(localPositionMs, totalDuration, isPlaying)
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("sample_stage_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause sample" else "Play sample",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                AnimatedAudioBars(isActive = isPlaying)

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
                ) {
                    IconButton(
                        onClick = { speakLinesOnAdvance = !speakLinesOnAdvance },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("sample_stage_tts_toggle")
                    ) {
                        Icon(
                            imageVector = if (speakLinesOnAdvance) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = if (speakLinesOnAdvance) "Mute line narration" else "Speak lines aloud",
                            tint = if (speakLinesOnAdvance) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "${formatTimestampMs(localPositionMs)} / ${formatTimestampMs(totalDuration)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AnimatedAudioBars(isActive: Boolean) {
    val transition = rememberInfiniteTransition(label = "bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "b3"
    )

    val heights = if (isActive) listOf(bar1, bar2, bar3) else listOf(0.3f, 0.3f, 0.3f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(18.dp)
    ) {
        heights.forEach { ratio ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(ratio)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
fun YouTubeVideoPane(
    videoId: String,
    pendingSeekMs: Long?,
    requestedPlayState: Boolean?,
    onSeekConsumed: () -> Unit,
    onPlayStateConsumed: () -> Unit,
    onProgress: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var playerRef by remember { mutableStateOf<YouTubePlayer?>(null) }
    var knownDurationMs by remember { mutableStateOf(0L) }
    var knownPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(pendingSeekMs, playerRef) {
        val seekMs = pendingSeekMs ?: return@LaunchedEffect
        val player = playerRef ?: return@LaunchedEffect
        player.seekTo(seekMs / 1000f)
        onSeekConsumed()
    }

    LaunchedEffect(requestedPlayState, playerRef) {
        val wantPlay = requestedPlayState ?: return@LaunchedEffect
        val player = playerRef ?: return@LaunchedEffect
        if (wantPlay) player.play() else player.pause()
        onPlayStateConsumed()
    }

    val youTubePlayerView = remember(videoId) {
        YouTubePlayerView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            enableAutomaticInitialization = false
        }
    }

    DisposableEffect(lifecycleOwner, youTubePlayerView, videoId) {
        lifecycleOwner.lifecycle.addObserver(youTubePlayerView)
        val listener = object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                playerRef = youTubePlayer
                youTubePlayer.cueVideo(videoId, 0f)
            }

            override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                onProgress((second * 1000f).toLong(), knownDurationMs, knownPlaying)
            }

            override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                knownDurationMs = (duration * 1000f).toLong()
            }

            override fun onStateChange(
                youTubePlayer: YouTubePlayer,
                state: PlayerConstants.PlayerState
            ) {
                knownPlaying = state == PlayerConstants.PlayerState.PLAYING
                onProgress(0L, knownDurationMs, knownPlaying)
            }
        }
        val options = IFramePlayerOptions.Builder(context)
            .controls(1)
            .rel(0)
            .build()
        youTubePlayerView.initialize(listener, options)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(youTubePlayerView)
            youTubePlayerView.release()
            playerRef = null
        }
    }

    AndroidView(
        factory = { youTubePlayerView },
        modifier = modifier.fillMaxSize()
    )
}

@OptIn(UnstableApi::class)
@Composable
fun LocalVideoPane(
    videoUriString: String,
    pendingSeekMs: Long?,
    requestedPlayState: Boolean?,
    onSeekConsumed: () -> Unit,
    onPlayStateConsumed: () -> Unit,
    onProgress: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exoPlayer = remember(videoUriString) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(videoUriString)))
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                onProgress(
                    exoPlayer.currentPosition.coerceAtLeast(0L),
                    exoPlayer.duration.coerceAtLeast(0L),
                    isPlaying
                )
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            onProgress(
                exoPlayer.currentPosition.coerceAtLeast(0L),
                exoPlayer.duration.coerceAtLeast(0L),
                exoPlayer.isPlaying
            )
            delay(250L)
        }
    }

    LaunchedEffect(pendingSeekMs) {
        val seekMs = pendingSeekMs ?: return@LaunchedEffect
        exoPlayer.seekTo(seekMs)
        onSeekConsumed()
    }

    LaunchedEffect(requestedPlayState) {
        val wantPlay = requestedPlayState ?: return@LaunchedEffect
        if (wantPlay) exoPlayer.play() else exoPlayer.pause()
        onPlayStateConsumed()
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
            }
        },
        modifier = modifier.fillMaxSize()
    )
}

@Composable
fun ThinVideoScrubber(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalShimakuExtendedColors.current
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L && size.width > 0) {
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekTo((durationMs * ratio).toLong())
                    }
                }
            }
            .testTag("video_linear_scrubber"),
        contentAlignment = Alignment.BottomStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .background(extendedColors.scrubberColor)
        )
    }
}

@Composable
fun CompactShadowingBar(
    state: ShadowingState,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onTogglePlaySelf: () -> Unit,
    onReplayClip: () -> Unit,
    onRunSpeechCheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingAction?.invoke()
        }
        pendingAction = null
    }

    fun withMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    AnimatedVisibility(
        visible = state.isVisible,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = {
                        if (state.isRecording) onStopRecord()
                        else withMicPermission { onStartRecord() }
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (state.isRecording) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (state.isRecording) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("shadow_record_button")
                ) {
                    Icon(
                        imageVector = if (state.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (state.isRecording) "Stop recording" else "Record voice"
                    )
                }

                FilledTonalIconButton(
                    onClick = onTogglePlaySelf,
                    enabled = state.hasRecording && !state.isRecording,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("shadow_play_self_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Play your recording"
                    )
                }

                FilledTonalIconButton(
                    onClick = onReplayClip,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("shadow_replay_clip_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Replay current clip"
                    )
                }

                FilledTonalIconButton(
                    onClick = { withMicPermission { onRunSpeechCheck() } },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("shadow_speech_check_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = "Check spoken pronunciation"
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.recognizedTranscript.isNotBlank()) {
                            state.recognizedTranscript
                        } else {
                            state.statusNote
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
