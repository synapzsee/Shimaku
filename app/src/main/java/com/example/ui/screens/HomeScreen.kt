package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.entity.VideoHistoryEntity
import com.example.data.media.SampleVideoItem
import com.example.domain.model.StudyLanguage
import com.example.domain.model.VideoSource
import com.example.ui.theme.rubberBandOverscroll
import com.example.ui.theme.staggeredRowReveal
import com.example.ui.theme.tactilePressScale
import com.example.ui.viewmodel.HomeViewModel
import com.example.util.formatTimestampMs
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenVideo: (VideoSource) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentVideos by viewModel.recentVideos.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.setPendingLocalVideo(context, uri)
        }
    }

    val pickSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subUri: Uri? ->
        if (subUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    subUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.buildLocalSource(subUri)?.let(onOpenVideo)
        }
    }

    if (uiState.pendingLocalVideoUri != null) {
        AlertDialog(
            onDismissRequest = viewModel::clearPendingLocalVideo,
            icon = { Icon(Icons.Rounded.Subtitles, contentDescription = null) },
            title = { Text("Attach Subtitle File?") },
            text = {
                Text(
                    "Selected \"${uiState.pendingLocalVideoTitle.orEmpty()}\". Pair an .srt or .vtt file for instant study, or open directly to transcribe speech offline with Vosk."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pickSubtitleLauncher.launch(
                            arrayOf("text/*", "application/x-subrip", "text/vtt", "*/*")
                        )
                    },
                    modifier = Modifier.testTag("pick_subtitle_confirm_button")
                ) {
                    Text("Pick .srt / .vtt")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.buildLocalSource(subtitleUri = null)?.let(onOpenVideo)
                    },
                    modifier = Modifier.testTag("open_without_subtitles_button")
                ) {
                    Text("Open Without File")
                }
            }
        )
    }

    fun historyToVideoSource(history: VideoHistoryEntity): VideoSource {
        return when (history.sourceType) {
            "YOUTUBE" -> VideoSource.YouTube(
                videoId = history.videoId,
                originalUrl = history.sourceUriOrUrl,
                title = history.title
            )
            "SAMPLE" -> VideoSource.Sample(
                sampleId = history.videoId,
                title = history.title
            )
            else -> VideoSource.Local(
                videoId = history.videoId,
                videoUri = history.sourceUriOrUrl,
                subtitleUri = history.subtitleUri,
                title = history.title
            )
        }
    }

    fun deleteWithUndo(history: VideoHistoryEntity) {
        viewModel.deleteHistoryItem(history)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Removed \"${history.title}\"",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDeleteHistoryItem()
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Shimaku",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .rubberBandOverscroll(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                val latestVideo = recentVideos.firstOrNull()
                if (latestVideo != null) {
                    item {
                        ContinueStudyingCard(
                            item = latestVideo,
                            onResume = { onOpenVideo(historyToVideoSource(latestVideo)) },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (latestVideo == null) "Study real videos word by word" else "Open another video",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = uiState.urlInput,
                                    onValueChange = viewModel::onUrlChanged,
                                    label = { Text("YouTube URL or Video ID") },
                                    singleLine = true,
                                    isError = uiState.errorMessage != null,
                                    supportingText = uiState.errorMessage?.let { msg ->
                                        { Text(msg, color = MaterialTheme.colorScheme.error) }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = { viewModel.buildYouTubeSource()?.let(onOpenVideo) }
                                    ),
                                    trailingIcon = {
                                        if (uiState.urlInput.isNotEmpty()) {
                                            IconButton(
                                                onClick = { viewModel.onUrlChanged("") },
                                                modifier = Modifier.testTag("clear_url_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear link"
                                                )
                                            }
                                        } else {
                                            IconButton(
                                                onClick = {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                                    if (text.isNotBlank()) viewModel.onUrlChanged(text)
                                                },
                                                modifier = Modifier.testTag("paste_url_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentPaste,
                                                    contentDescription = "Paste link"
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("youtube_url_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val openInteraction = remember { MutableInteractionSource() }
                                    FilledTonalButton(
                                        onClick = { viewModel.buildYouTubeSource()?.let(onOpenVideo) },
                                        interactionSource = openInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .tactilePressScale(openInteraction)
                                            .testTag("open_youtube_button")
                                    ) {
                                        Icon(Icons.Rounded.SmartDisplay, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Open Link")
                                    }

                                    val localInteraction = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = {
                                            pickVideoLauncher.launch(arrayOf("video/*"))
                                        },
                                        interactionSource = localInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .tactilePressScale(localInteraction)
                                            .testTag("pick_local_video_button")
                                    ) {
                                        Icon(Icons.Rounded.VideoFile, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Local Video")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Sample Videos",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.sampleVideos, key = { it.id }) { sample ->
                                SampleVideoCard(
                                    sample = sample,
                                    onClick = { onOpenVideo(sample.toVideoSource()) }
                                )
                            }
                        }
                    }
                }

                val earlierVideos = if (recentVideos.size > 1) recentVideos.drop(1) else emptyList()
                if (recentVideos.isEmpty()) {
                    item {
                        Text(
                            text = "Recent Videos",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_home_1796359939569),
                                    contentDescription = "Empty recent videos illustration",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(136.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Text(
                                    text = "No videos opened yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Start a narrated sample above or paste a video link to save your place automatically.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (earlierVideos.isNotEmpty()) {
                    item {
                        Text(
                            text = "Earlier Sessions",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    itemsIndexed(earlierVideos, key = { _, h -> h.videoId }) { idx, history ->
                        RecentVideoCard(
                            item = history,
                            onClick = { onOpenVideo(historyToVideoSource(history)) },
                            onDelete = { deleteWithUndo(history) },
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .staggeredRowReveal(idx)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueStudyingCard(
    item: VideoHistoryEntity,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    val langLabel = StudyLanguage.fromCode(item.detectedLang).displayName
    val progress = if (item.durationMs > 0L) {
        (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val cardInteraction = remember { MutableInteractionSource() }
    val buttonInteraction = remember { MutableInteractionSource() }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(cardInteraction)
            .testTag("continue_studying_card")
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onResume
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Continue Studying · $langLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (item.lastPositionMs > 0L) {
                        Text(
                            text = formatTimestampMs(item.lastPositionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onResume,
                        interactionSource = buttonInteraction,
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale(buttonInteraction)
                            .testTag("resume_last_video_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resume")
                    }
                }
            }

            if (item.durationMs > 0L && item.lastPositionMs > 0L) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }
        }
    }
}

@Composable
private fun SampleVideoCard(
    sample: SampleVideoItem,
    onClick: () -> Unit
) {
    val accentColor = when (sample.language) {
        StudyLanguage.JAPANESE -> MaterialTheme.colorScheme.primary
        StudyLanguage.CHINESE -> MaterialTheme.colorScheme.secondary
        StudyLanguage.FRENCH -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val interactionSource = remember { MutableInteractionSource() }
    val hasNumericDuration = sample.durationLabel.any { it.isDigit() }

    Card(
        modifier = Modifier
            .width(214.dp)
            .height(136.dp)
            .tactilePressScale(interactionSource)
            .testTag("sample_video_card_${sample.id}")
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Text(
                text = sample.scriptWatermark,
                fontSize = 62.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 2.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sample.language.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accentColor
                    )
                    Text(
                        text = sample.durationLabel,
                        style = if (hasNumericDuration) {
                            MaterialTheme.typography.labelSmall
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = sample.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = sample.subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentVideoCard(
    item: VideoHistoryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val langLabel = StudyLanguage.fromCode(item.detectedLang).displayName
    val interactionSource = remember { MutableInteractionSource() }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(interactionSource)
            .testTag("history_card_${item.videoId}")
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (item.sourceType) {
                            "YOUTUBE" -> Icons.Rounded.SmartDisplay
                            "SAMPLE" -> Icons.Rounded.PlayCircle
                            else -> Icons.Rounded.VideoFile
                        },
                        contentDescription = item.sourceType,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = langLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (item.lastPositionMs > 0L) {
                            Text(
                                text = "· ${formatTimestampMs(item.lastPositionMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_history_${item.videoId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove from history",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (item.durationMs > 0L && item.lastPositionMs > 0L) {
                val progress = (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }
        }
    }
}
