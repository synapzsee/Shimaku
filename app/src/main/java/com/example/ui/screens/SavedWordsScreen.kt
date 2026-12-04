package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.entity.BookmarkedSentenceEntity
import com.example.data.local.entity.SavedWordEntity
import com.example.domain.model.StudyLanguage
import com.example.ui.theme.BlurredIconSwap
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.rubberBandOverscroll
import com.example.ui.theme.staggeredRowReveal
import com.example.ui.theme.tactilePressScale
import com.example.ui.viewmodel.SavedWordsViewModel
import com.example.util.formatTimestampMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedWordsScreen(
    viewModel: SavedWordsViewModel,
    showBackButton: Boolean = true,
    onNavigateBack: () -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val savedWords by viewModel.savedWords.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarkedSentences.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedLangFilter by remember { mutableStateOf<String?>(null) }
    var isFlashcardMode by remember { mutableStateOf(false) }

    val filteredWords = remember(savedWords, selectedLangFilter) {
        if (selectedLangFilter == null) savedWords
        else savedWords.filter { it.language == selectedLangFilter }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildAnkiCsv()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                        }
                    }.isSuccess
                }
                snackbarHostState.showSnackbar(
                    if (ok) "Exported ${savedWords.size} words to Anki CSV" else "Could not write CSV file"
                )
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Saved Words") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("saved_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (savedWords.isEmpty()) {
                                scope.launch { snackbarHostState.showSnackbar("Save at least one word before exporting") }
                            } else {
                                exportCsvLauncher.launch("shimaku_anki_deck.csv")
                            }
                        },
                        modifier = Modifier.testTag("export_anki_csv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Export Anki CSV"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Words (${savedWords.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Bookmarks (${bookmarks.size})") }
                    )
                }

                if (selectedTab == 0) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = { Text("Search saved words, readings, or glosses") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("saved_words_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val filterOptions = listOf(
                            null to "All",
                            "ja" to "Japanese",
                            "zh" to "Chinese",
                            "fr" to "French"
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filterOptions) { (code, label) ->
                                FilterChip(
                                    selected = selectedLangFilter == code,
                                    onClick = { selectedLangFilter = code },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        SingleChoiceSegmentedButtonRow {
                            SegmentedButton(
                                selected = !isFlashcardMode,
                                onClick = { isFlashcardMode = false },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                icon = {},
                                modifier = Modifier.testTag("saved_mode_browse")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ViewList,
                                    contentDescription = "Browse list",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            SegmentedButton(
                                selected = isFlashcardMode,
                                onClick = { isFlashcardMode = true },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                icon = {},
                                modifier = Modifier.testTag("saved_mode_flashcards")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Style,
                                    contentDescription = "Flashcard self-test",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (filteredWords.isEmpty()) {
                        EmptySavedState(
                            title = if (searchQuery.isBlank() && selectedLangFilter == null) {
                                "No saved words yet"
                            } else {
                                "No matching words"
                            },
                            subtitle = if (searchQuery.isBlank() && selectedLangFilter == null) {
                                "Tap any word inside the transcript player and choose Save Word to build your study deck."
                            } else {
                                "Try another language filter, reading, or English keyword."
                            }
                        )
                    } else if (isFlashcardMode) {
                        InlineFlashcardDeck(
                            words = filteredWords,
                            onSpeak = { text, lang, rate -> viewModel.speak(text, lang, rate) },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.rubberBandOverscroll(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(filteredWords, key = { _, word -> word.id }) { idx, word ->
                                SwipeDeleteItem(
                                    onDismissed = {
                                        viewModel.deleteWord(word)
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = "Removed \"${word.word}\"",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                viewModel.undoDeleteWord()
                                            }
                                        }
                                    },
                                    modifier = Modifier.staggeredRowReveal(idx)
                                ) {
                                    SavedWordCard(
                                        item = word,
                                        onSpeak = { rate -> viewModel.speak(word.word, word.language, rate) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (bookmarks.isEmpty()) {
                        EmptySavedState(
                            title = "No bookmarked sentences",
                            subtitle = "Use the bookmark button on the player rail to save memorable lines."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.rubberBandOverscroll(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(bookmarks, key = { _, bm -> bm.id }) { idx, bookmark ->
                                SwipeDeleteItem(
                                    onDismissed = {
                                        viewModel.deleteBookmark(bookmark)
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = "Bookmark removed",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                viewModel.undoDeleteBookmark()
                                            }
                                        }
                                    },
                                    modifier = Modifier.staggeredRowReveal(idx)
                                ) {
                                    BookmarkedSentenceCard(
                                        item = bookmark,
                                        onSpeak = { viewModel.speak(bookmark.originalText, bookmark.language, 1.0f) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineFlashcardDeck(
    words: List<SavedWordEntity>,
    onSpeak: (text: String, language: String, rate: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    var deckOrder by remember(words) { mutableStateOf(words) }
    var currentIndex by remember(words) { mutableIntStateOf(0) }
    var isRevealed by remember(words, currentIndex) { mutableStateOf(false) }

    val safeIndex = currentIndex.coerceIn(0, (deckOrder.size - 1).coerceAtLeast(0))
    val card = deckOrder.getOrNull(safeIndex) ?: return

    // Playful spring belongs exclusively on flashcard reveal/flip
    val cardSpringScale by animateFloatAsState(
        targetValue = if (isRevealed) 1.015f else 1f,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.FlashcardFlipSpring,
        label = "flashcard_reveal_spring"
    )
    val cardTiltX by animateFloatAsState(
        targetValue = if (isRevealed) 0f else 4f,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.FlashcardFlipSpring,
        label = "flashcard_flip_tilt"
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Card ${safeIndex + 1} of ${deckOrder.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val shuffleInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = {
                    deckOrder = deckOrder.shuffled()
                    currentIndex = 0
                    isRevealed = false
                },
                interactionSource = shuffleInteraction,
                modifier = Modifier
                    .height(48.dp)
                    .tactilePressScale(shuffleInteraction)
                    .testTag("flashcard_shuffle_button")
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Shuffle")
            }
        }

        val cardInteraction = remember { MutableInteractionSource() }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 12.dp)
                .tactilePressScale(cardInteraction)
                .graphicsLayer {
                    scaleX = cardSpringScale
                    scaleY = cardSpringScale
                    rotationX = if (reduceMotion) 0f else cardTiltX
                    cameraDistance = 16f * density
                }
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null
                ) { isRevealed = !isRevealed }
                .testTag("flashcard_surface"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isRevealed) {
                    MaterialTheme.colorScheme.surfaceContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = StudyLanguage.fromCode(card.language).displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = card.word,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val speakNormalInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = { onSpeak(card.word, card.language, 1.0f) },
                        interactionSource = speakNormalInteraction,
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale(speakNormalInteraction)
                    ) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("1.0x", style = MaterialTheme.typography.labelSmall)
                    }
                    val speakSlowInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = { onSpeak(card.word, card.language, 0.75f) },
                        interactionSource = speakSlowInteraction,
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale(speakSlowInteraction)
                    ) {
                        Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("0.75x", style = MaterialTheme.typography.labelSmall)
                    }
                }

                AnimatedVisibility(
                    visible = isRevealed,
                    enter = if (reduceMotion) fadeIn(tween(1)) else expandVertically() + fadeIn(ShimakuMotion.enterTween()),
                    exit = if (reduceMotion) fadeOut(tween(1)) else shrinkVertically(ShimakuMotion.exitTween()) + fadeOut(ShimakuMotion.exitTween())
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(4.dp))
                        val readingLine = listOfNotNull(
                            card.reading.takeIf { it.isNotBlank() && it != card.word },
                            card.romanization.takeIf { it.isNotBlank() }
                        ).joinToString("  |  ")
                        if (readingLine.isNotBlank()) {
                            Text(
                                text = readingLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(
                            text = card.definition,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        if (card.sourceSentence.isNotBlank()) {
                            Text(
                                text = card.sourceSentence,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!isRevealed) {
                    Spacer(modifier = Modifier.height(20.dp))
                    val revealInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = { isRevealed = true },
                        interactionSource = revealInteraction,
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale(revealInteraction)
                            .testTag("flashcard_reveal_button")
                    ) {
                        BlurredIconSwap(targetState = isRevealed) { revealed ->
                            Icon(
                                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reveal Meaning")
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val prevInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = {
                    currentIndex = if (safeIndex > 0) safeIndex - 1 else deckOrder.lastIndex
                    isRevealed = false
                },
                enabled = deckOrder.size > 1,
                interactionSource = prevInteraction,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .tactilePressScale(prevInteraction, enabled = deckOrder.size > 1)
                    .testTag("flashcard_prev_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Previous")
            }

            val nextInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    currentIndex = if (safeIndex < deckOrder.lastIndex) safeIndex + 1 else 0
                    isRevealed = false
                },
                enabled = deckOrder.size > 1,
                interactionSource = nextInteraction,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .tactilePressScale(nextInteraction, enabled = deckOrder.size > 1)
                    .testTag("flashcard_next_button")
            ) {
                Text("Next")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
private fun EmptySavedState(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_saved_1796359939252),
            contentDescription = "Empty vocabulary illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .height(160.dp)
                .clip(RoundedCornerShape(18.dp))
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeDeleteItem(
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState()
    var triggered by remember { mutableStateOf(false) }

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart && !triggered) {
            triggered = true
            onDismissed()
        }
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        modifier = modifier,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onError
                )
            }
        },
        content = { content() }
    )
}

@Composable
private fun SavedWordCard(
    item: SavedWordEntity,
    onSpeak: (Float) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.word,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (item.reading.isNotBlank() && item.reading != item.word) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.reading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (item.romanization.isNotBlank()) {
                        Text(
                            text = item.romanization,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (item.partOfSpeech.isNotBlank()) {
                    Text(
                        text = item.partOfSpeech,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
                val speakInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { onSpeak(1.0f) },
                    interactionSource = speakInteraction,
                    modifier = Modifier.tactilePressScale(speakInteraction)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Pronounce ${item.word}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.definition,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.sourceSentence.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.sourceSentence,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BookmarkedSentenceCard(
    item: BookmarkedSentenceEntity,
    onSpeak: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.videoTitle}  |  ${StudyLanguage.fromCode(item.language).displayName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val speakInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onSpeak,
                    interactionSource = speakInteraction,
                    modifier = Modifier.tactilePressScale(speakInteraction)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Speak sentence",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = item.originalText,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.translatedText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.translatedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${formatTimestampMs(item.startMs)} - ${formatTimestampMs(item.endMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
