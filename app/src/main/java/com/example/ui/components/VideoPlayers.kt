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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.media.ShadowingState
import com.example.domain.model.StudyLanguage
import com.example.domain.model.TranscriptSegment
import com.example.ui.theme.BlurredIconSwap
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalShimakuExtendedColors
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.tactilePressScale
import com.example.util.formatTimestampMs
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun SampleVideoStage(
    title: String,
    language: StudyLanguage,
    segments: List<TranscriptSegment>,
    activeSegmentIndex: Int,
    activeTokenIndex: Int = -1,
    durationMs: Long,
    syncedAudioPath: String? = null,
    playbackSpeed: Float = 1.0f,
    pendingSeekMs: Long?,
    requestedPlayState: Boolean?,
    onSeekConsumed: () -> Unit,
    onPlayStateConsumed: () -> Unit,
    onProgress: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    onSpeakLine: (String) -> Unit,
    onCycleSpeed: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current

    val positionRef = remember(segments, syncedAudioPath) { mutableLongStateOf(0L) }
    var displaySecond by remember(segments, syncedAudioPath) { mutableLongStateOf(0L) }
    var isPlaying by remember(segments, syncedAudioPath) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }

    val totalDuration = durationMs.takeIf { it > 0L }
        ?: segments.lastOrNull()?.endMs
        ?: 24_000L

    val hasWavAudio = !syncedAudioPath.isNullOrBlank() && File(syncedAudioPath).exists()

    val audioPlayer = remember(syncedAudioPath) {
        if (hasWavAudio && syncedAudioPath != null) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(syncedAudioPath))))
                prepare()
                playWhenReady = true
            }
        } else {
            null
        }
    }

    DisposableEffect(audioPlayer) {
        if (audioPlayer == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    val pos = audioPlayer.currentPosition.coerceAtLeast(0L)
                    positionRef.longValue = pos
                    displaySecond = pos / 1000L
                    onProgress(pos, totalDuration, playing)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        audioPlayer.seekTo(0L)
                        audioPlayer.pause()
                        positionRef.longValue = 0L
                        displaySecond = 0L
                        isPlaying = false
                        onProgress(0L, totalDuration, false)
                    }
                }
            }
            audioPlayer.addListener(listener)
            onDispose {
                audioPlayer.removeListener(listener)
                audioPlayer.release()
            }
        }
    }

    LaunchedEffect(audioPlayer, playbackSpeed) {
        audioPlayer?.setPlaybackSpeed(playbackSpeed.coerceIn(0.75f, 1.25f))
    }

    LaunchedEffect(audioPlayer, isMuted) {
        audioPlayer?.volume = if (isMuted) 0f else 1f
    }

    // Tight 33ms clock only polls while ExoPlayer is actively playing; updates UI clock only once per second
    LaunchedEffect(audioPlayer, isPlaying, totalDuration) {
        if (audioPlayer != null && isPlaying) {
            while (true) {
                val pos = audioPlayer.currentPosition.coerceAtLeast(0L)
                positionRef.longValue = pos
                val sec = pos / 1000L
                if (sec != displaySecond) displaySecond = sec
                onProgress(pos, totalDuration, true)
                delay(33L)
            }
        }
    }

    // Fallback wall-clock timer when device lacks TTS voice pack for WAV synthesis
    var lastSpokenFallbackIdx by remember(segments) { mutableStateOf(-1) }
    LaunchedEffect(audioPlayer, isPlaying, totalDuration, segments, playbackSpeed) {
        if (audioPlayer == null && segments.isNotEmpty() && isPlaying) {
            while (true) {
                delay(50L)
                val step = (50f * playbackSpeed).roundToInt().coerceAtLeast(10).toLong()
                var nextPos = positionRef.longValue + step
                if (nextPos >= totalDuration) {
                    nextPos = 0L
                    lastSpokenFallbackIdx = -1
                }
                positionRef.longValue = nextPos
                val sec = nextPos / 1000L
                if (sec != displaySecond) displaySecond = sec
                onProgress(nextPos, totalDuration, true)
            }
        }
    }

    val currentSegment = segments.getOrNull(activeSegmentIndex)
    LaunchedEffect(audioPlayer, activeSegmentIndex, isPlaying, isMuted) {
        if (audioPlayer == null && isPlaying && !isMuted && currentSegment != null && activeSegmentIndex != lastSpokenFallbackIdx) {
            lastSpokenFallbackIdx = activeSegmentIndex
            onSpeakLine(currentSegment.originalText)
        }
    }

    LaunchedEffect(pendingSeekMs, audioPlayer) {
        val seek = pendingSeekMs ?: return@LaunchedEffect
        val clamped = seek.coerceIn(0L, totalDuration)
        positionRef.longValue = clamped
        displaySecond = clamped / 1000L
        lastSpokenFallbackIdx = -1
        audioPlayer?.seekTo(clamped)
        onSeekConsumed()
        onProgress(clamped, totalDuration, audioPlayer?.isPlaying ?: isPlaying)
    }

    LaunchedEffect(requestedPlayState, audioPlayer) {
        val req = requestedPlayState ?: return@LaunchedEffect
        if (audioPlayer != null) {
            if (req) {
                if (audioPlayer.playbackState == Player.STATE_ENDED || audioPlayer.currentPosition >= totalDuration) {
                    audioPlayer.seekTo(0L)
                }
                audioPlayer.play()
            } else {
                audioPlayer.pause()
            }
        } else {
            isPlaying = req
            if (!req) lastSpokenFallbackIdx = -1
            onProgress(positionRef.longValue, totalDuration, isPlaying)
        }
        onPlayStateConsumed()
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val stageBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val stageGradient = remember(primaryColor, stageBg) {
        Brush.radialGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.18f),
                stageBg
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(stageBg)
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
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                    } else {
                        (fadeIn(ShimakuMotion.enterTween(200)) + slideInVertically(
                            initialOffsetY = { 10 },
                            animationSpec = ShimakuMotion.enterTween(200)
                        )) togetherWith (fadeOut(ShimakuMotion.exitTween(160)) + slideOutVertically(
                            targetOffsetY = { -8 },
                            animationSpec = ShimakuMotion.exitTween(160)
                        ))
                    }
                },
                label = "sample_caption_transition"
            ) { seg ->
                if (seg != null) {
                    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
                    val activeHighlightBg = primaryColor.copy(alpha = 0.16f)

                    val highlightedLine = remember(
                        seg,
                        activeTokenIndex,
                        language,
                        primaryColor,
                        onSurfaceColor
                    ) {
                        buildAnnotatedString {
                            if (seg.tokens.isEmpty()) {
                                append(seg.originalText)
                            } else {
                                val addSpaces = language == StudyLanguage.FRENCH ||
                                    language == StudyLanguage.SPANISH ||
                                    language == StudyLanguage.GERMAN ||
                                    language == StudyLanguage.ENGLISH
                                seg.tokens.forEachIndexed { idx, tok ->
                                    if (addSpaces && idx > 0 && !tok.isPunctuation) {
                                        append(" ")
                                    }
                                    val isCurrentWord = idx == activeTokenIndex && !tok.isPunctuation
                                    val isPastWord = activeTokenIndex >= 0 && idx < activeTokenIndex && !tok.isPunctuation
                                    when {
                                        isCurrentWord -> withStyle(
                                            SpanStyle(
                                                color = primaryColor,
                                                background = activeHighlightBg,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        ) { append(tok.surface) }
                                        isPastWord -> withStyle(
                                            SpanStyle(
                                                color = onSurfaceColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) { append(tok.surface) }
                                        else -> withStyle(
                                            SpanStyle(
                                                color = onSurfaceColor.copy(alpha = if (activeTokenIndex >= 0) 0.72f else 0.96f),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        ) { append(tok.surface) }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = highlightedLine,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("sample_stage_caption_text")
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val playInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.tactilePressScale(playInteraction)
                ) {
                    IconButton(
                        onClick = {
                            if (audioPlayer != null) {
                                if (audioPlayer.isPlaying) audioPlayer.pause() else audioPlayer.play()
                            } else {
                                isPlaying = !isPlaying
                                onProgress(positionRef.longValue, totalDuration, isPlaying)
                            }
                        },
                        interactionSource = playInteraction,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sample_stage_play_pause")
                    ) {
                        BlurredIconSwap(targetState = isPlaying) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause sample" else "Play sample",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                AnimatedAudioBars(isActive = isPlaying && !isMuted)

                val muteInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    modifier = Modifier.tactilePressScale(muteInteraction)
                ) {
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        interactionSource = muteInteraction,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sample_stage_tts_toggle")
                    ) {
                        BlurredIconSwap(targetState = isMuted) { muted ->
                            Icon(
                                imageVector = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (muted) "Unmute narration" else "Mute narration",
                                tint = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                if (onCycleSpeed != null) {
                    val speedInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                        modifier = Modifier
                            .tactilePressScale(speedInteraction)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = speedInteraction,
                                indication = null,
                                onClick = onCycleSpeed
                            )
                            .testTag("sample_stage_speed_button")
                    ) {
                        Text(
                            text = formatSpeedLabel(playbackSpeed),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                        )
                    }
                }

                Text(
                    text = "${formatTimestampMs(displaySecond * 1000L)} / ${formatTimestampMs(totalDuration)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatSpeedLabel(speed: Float): String = when {
    speed < 0.9f -> "0.75x"
    speed > 1.15f -> "1.25x"
    else -> "1.0x"
}

@Composable
private fun AnimatedAudioBars(isActive: Boolean) {
    val reduceMotion = LocalReduceMotion.current
    if (isActive && !reduceMotion) {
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
        AudioBarsRow(listOf(bar1, bar2, bar3))
    } else {
        val staticHeights = if (isActive) listOf(0.8f, 0.55f, 0.75f) else listOf(0.3f, 0.3f, 0.3f)
        AudioBarsRow(staticHeights)
    }
}

@Composable
private fun AudioBarsRow(heights: List<Float>) {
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
    playbackSpeed: Float = 1.0f,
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

    LaunchedEffect(exoPlayer, playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed.coerceIn(0.75f, 1.25f))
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
            delay(80L)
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
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalShimakuExtendedColors.current
    val reduceMotion = LocalReduceMotion.current
    val positionMsState = positionMsFlow.collectAsStateWithLifecycle()

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    val thumbStretchX by animateFloatAsState(
        targetValue = if (!reduceMotion && isDragging) 1f + ShimakuMotion.KNOB_STRETCH_FACTOR else 1f,
        animationSpec = if (isDragging || reduceMotion) snap() else ShimakuMotion.enterTween(160),
        label = "scrubber_thumb_stretch"
    )
    val thumbSquashY by animateFloatAsState(
        targetValue = if (!reduceMotion && isDragging) 0.90f else 1f,
        animationSpec = if (isDragging || reduceMotion) snap() else ShimakuMotion.enterTween(160),
        label = "scrubber_thumb_squash"
    )

    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
    val activeColor = extendedColors.scrubberColor
    val thumbWidthPx = with(LocalDensity.current) { 14.dp.toPx() }

    val fractionProvider: () -> Float = {
        if (isDragging) {
            dragFraction
        } else if (durationMs > 0L) {
            (positionMsState.value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .drawBehind {
                val trackHeightPx = 4.dp.toPx()
                val topY = size.height - trackHeightPx
                drawRect(
                    color = trackBg,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackHeightPx)
                )
                val frac = fractionProvider()
                if (frac > 0f) {
                    drawRect(
                        color = activeColor,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width * frac, trackHeightPx)
                    )
                }
            }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L && size.width > 0) {
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekTo((durationMs * ratio).toLong())
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0L && size.width > 0) {
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (durationMs > 0L && size.width > 0) {
                            change.consume()
                            val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            dragFraction = ratio
                            onSeekTo((durationMs * ratio).toLong())
                        }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false }
                )
            }
            .testTag("video_linear_scrubber"),
        contentAlignment = Alignment.BottomStart
    ) {
        Box(
            modifier = Modifier
                .size(width = 14.dp, height = 8.dp)
                .graphicsLayer {
                    val maxOffset = (trackWidthPx - thumbWidthPx).coerceAtLeast(0f)
                    translationX = maxOffset * fractionProvider()
                    translationY = -2f
                    scaleX = thumbStretchX
                    scaleY = thumbSquashY
                }
                .clip(CircleShape)
                .background(activeColor)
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
    val reduceMotion = LocalReduceMotion.current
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
        enter = if (reduceMotion) fadeIn(tween(1)) else expandVertically(ShimakuMotion.enterTween()) + fadeIn(ShimakuMotion.enterTween()),
        exit = if (reduceMotion) fadeOut(tween(1)) else shrinkVertically(ShimakuMotion.exitTween()) + fadeOut(ShimakuMotion.exitTween()),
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
                val recInteraction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = {
                        if (state.isRecording) onStopRecord()
                        else withMicPermission { onStartRecord() }
                    },
                    interactionSource = recInteraction,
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
                        .tactilePressScale(recInteraction)
                        .testTag("shadow_record_button")
                ) {
                    BlurredIconSwap(targetState = state.isRecording) { recording ->
                        Icon(
                            imageVector = if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (recording) "Stop recording" else "Record voice"
                        )
                    }
                }

                val selfInteraction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = onTogglePlaySelf,
                    enabled = state.hasRecording && !state.isRecording,
                    interactionSource = selfInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .tactilePressScale(selfInteraction, enabled = state.hasRecording && !state.isRecording)
                        .testTag("shadow_play_self_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Play your recording"
                    )
                }

                val replayInteraction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = onReplayClip,
                    interactionSource = replayInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .tactilePressScale(replayInteraction)
                        .testTag("shadow_replay_clip_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Replay current clip"
                    )
                }

                val checkInteraction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = { withMicPermission { onRunSpeechCheck() } },
                    interactionSource = checkInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .tactilePressScale(checkInteraction)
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
