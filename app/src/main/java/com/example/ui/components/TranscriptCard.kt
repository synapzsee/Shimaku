package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.LearningAidMode
import com.example.domain.model.TranscriptSegment
import com.example.domain.model.TranscriptToken
import com.example.ui.theme.ConfirmationPulseRing
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalShimakuExtendedColors
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.tactilePressScale
import com.example.util.formatTimestampMs
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranscriptCard(
    segment: TranscriptSegment,
    isActive: Boolean,
    activeTokenIndex: Int = -1,
    isBookmarked: Boolean,
    learningAidMode: LearningAidMode,
    onCardClick: () -> Unit,
    onTokenClick: (TranscriptToken) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalShimakuExtendedColors.current
    val reduceMotion = LocalReduceMotion.current
    val cardInteraction = remember { MutableInteractionSource() }

    val containerColor by animateColorAsState(
        targetValue = if (isActive) extendedColors.activeCardSurface else extendedColors.inactiveCardSurface,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(220),
        label = "card_surface"
    )
    // Staging principle: keep active card crisp while softly dimming quiet lines
    val stageAlpha by animateFloatAsState(
        targetValue = if (isActive || reduceMotion) 1f else 0.78f,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(220),
        label = "card_stage_alpha"
    )

    var bookmarkPulseCount by remember { mutableIntStateOf(0) }
    var wasBookmarked by remember { mutableStateOf(isBookmarked) }
    val bookmarkArc = remember { Animatable(0f) }

    LaunchedEffect(isBookmarked) {
        if (isBookmarked && !wasBookmarked) {
            bookmarkPulseCount++
            if (!reduceMotion) {
                bookmarkArc.snapTo(0f)
                bookmarkArc.animateTo(1f, animationSpec = ShimakuMotion.enterTween(280))
            }
        }
        wasBookmarked = isBookmarked
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .tactilePressScale(cardInteraction)
            .graphicsLayer { alpha = stageAlpha }
            .testTag("transcript_card_${segment.index}")
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onCardClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 3.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp, top = 14.dp, bottom = 14.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(extendedColors.activeCardBorder)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = if (isActive) 11.dp else 14.dp,
                        end = 14.dp,
                        top = 12.dp,
                        bottom = 12.dp
                    )
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    segment.tokens.forEachIndexed { tokenIdx, token ->
                        if (token.isPunctuation) {
                            Box(
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = token.surface,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 1.dp)
                                )
                            }
                        } else {
                            val isSpoken = isActive && tokenIdx == activeTokenIndex
                            TokenStackItem(
                                token = token,
                                isSpoken = isSpoken,
                                learningAidMode = learningAidMode,
                                onClick = { onTokenClick(token) },
                                modifier = Modifier.testTag("token_${segment.index}_$tokenIdx")
                            )
                        }
                    }
                }

                if (learningAidMode == LearningAidMode.ALL_SHOWN && segment.translatedText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = segment.translatedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatTimestampMs(segment.startMs)} - ${formatTimestampMs(segment.endMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isBookmarked) {
                        Box(
                            modifier = Modifier.size(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ConfirmationPulseRing(
                                triggerCount = bookmarkPulseCount,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(24.dp)
                            )
                            val arcPhase = bookmarkArc.value
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = "Bookmarked line",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer {
                                        if (arcPhase > 0f && arcPhase < 1f) {
                                            translationY = -sin(arcPhase * Math.PI).toFloat() * 5.dp.toPx()
                                        }
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TokenStackItem(
    token: TranscriptToken,
    isSpoken: Boolean,
    learningAidMode: LearningAidMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val showAids = learningAidMode != LearningAidMode.MINIMAL_SCRIPT_ONLY
    val tokenInteraction = remember { MutableInteractionSource() }

    val highlightBg by animateColorAsState(
        targetValue = if (isSpoken) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f) else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else tween(110),
        label = "token_highlight_bg"
    )
    val wordColor by animateColorAsState(
        targetValue = if (isSpoken) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        animationSpec = if (reduceMotion) snap() else tween(110),
        label = "token_word_color"
    )
    val spokenScale by animateFloatAsState(
        targetValue = if (isSpoken && !reduceMotion) 1.04f else 1f,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.enterTween(120),
        label = "token_spoken_scale"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .tactilePressScale(tokenInteraction)
            .graphicsLayer {
                scaleX = spokenScale
                scaleY = spokenScale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(highlightBg)
            .clickable(
                interactionSource = tokenInteraction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showAids && token.romanization.isNotBlank()) {
            Text(
                text = token.romanization,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        if (token.hasKanji && token.furigana.isNotBlank()) {
            Text(
                text = token.furigana,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, lineHeight = 11.sp),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }

        Text(
            text = token.surface,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            ),
            color = wordColor,
            textAlign = TextAlign.Center
        )

        if (showAids && token.shortGloss.isNotBlank()) {
            Text(
                text = token.shortGloss,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, lineHeight = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
