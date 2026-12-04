package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BlurredIconSwap
import com.example.ui.theme.ConfirmationPulseRing
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.staggeredRowReveal
import com.example.ui.theme.tactilePressScale
import com.example.ui.viewmodel.TokenInspectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDefinitionSheet(
    inspection: TokenInspectionState,
    isSaved: Boolean,
    onSpeakWord: (text: String, speechRate: Float) -> Unit,
    onToggleSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduceMotion = LocalReduceMotion.current
    val lookup = inspection.lookupResult

    val sheetScale = remember { Animatable(if (reduceMotion) 1f else ShimakuMotion.POPOVER_START_SCALE) }
    LaunchedEffect(inspection.token.surface, reduceMotion) {
        if (reduceMotion) {
            sheetScale.snapTo(1f)
        } else {
            sheetScale.snapTo(ShimakuMotion.POPOVER_START_SCALE)
            sheetScale.animateTo(1f, ShimakuMotion.enterTween(ShimakuMotion.DURATION_ENTER_MS))
        }
    }

    var savePulseCount by remember { mutableIntStateOf(0) }
    var prevSaved by remember { mutableStateOf(isSaved) }
    LaunchedEffect(isSaved) {
        if (isSaved && !prevSaved) {
            savePulseCount++
        }
        prevSaved = isSaved
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = sheetScale.value
                    scaleY = sheetScale.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = inspection.token.surface,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val subReading = buildString {
                        val reading = lookup?.reading?.takeIf { it.isNotBlank() && it != inspection.token.surface }
                        val rom = lookup?.romanization?.takeIf { it.isNotBlank() }
                        if (reading != null) append(reading)
                        if (reading != null && rom != null) append(" · ")
                        if (rom != null) append(rom)
                    }
                    if (subReading.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subReading,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close definition sheet"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val pos = lookup?.partOfSpeech?.takeIf { it.isNotBlank() } ?: inspection.token.partOfSpeech
            val hasLemma = lookup != null && lookup.lemma.isNotBlank() && lookup.lemma != inspection.token.surface
            if (pos.isNotBlank() || hasLemma) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pos.isNotBlank()) {
                        Text(
                            text = pos,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (hasLemma && lookup != null) {
                        Text(
                            text = "Base form: ${lookup.lemma}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val normalInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = { onSpeakWord(inspection.token.surface, 1.0f) },
                    interactionSource = normalInteraction,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactilePressScale(normalInteraction)
                        .testTag("sheet_tts_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pronounce 1.0x")
                }

                val slowInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = { onSpeakWord(inspection.token.surface, 0.75f) },
                    interactionSource = slowInteraction,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactilePressScale(slowInteraction)
                        .testTag("sheet_tts_slow_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SlowMotionVideo,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Slow 0.75x")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (inspection.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (lookup != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lookup.definitions.forEachIndexed { idx, def ->
                        Text(
                            text = "${idx + 1}. $def",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.staggeredRowReveal(idx)
                        )
                    }
                    if (lookup.fromFallbackTranslator) {
                        Text(
                            text = "Translated offline via ML Kit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (inspection.segment.originalText.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "In sentence",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = inspection.segment.originalText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (inspection.segment.translatedText.isNotBlank()) {
                            Text(
                                text = inspection.segment.translatedText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val saveInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                FilledTonalButton(
                    onClick = onToggleSave,
                    enabled = !inspection.isLoading,
                    interactionSource = saveInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .tactilePressScale(saveInteraction, enabled = !inspection.isLoading)
                        .testTag("sheet_save_word_button")
                ) {
                    BlurredIconSwap(targetState = isSaved) { saved ->
                        Icon(
                            imageVector = if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = if (isSaved) "Saved to Vocabulary" else "Save Word")
                }
                ConfirmationPulseRing(
                    triggerCount = savePulseCount,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
            }
        }
    }
}
