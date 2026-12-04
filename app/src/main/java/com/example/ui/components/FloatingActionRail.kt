package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.LearningAidMode
import com.example.ui.theme.BlurredIconSwap
import com.example.ui.theme.ConfirmationPulseRing
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalShimakuExtendedColors
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.tactilePressScale
import kotlin.math.sin

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MinimalTranscriptRail(
    isCurrentBookmarked: Boolean,
    onPreviousSegment: () -> Unit,
    onNextSegment: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSavedWords: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalShimakuExtendedColors.current
    val reduceMotion = LocalReduceMotion.current

    var pulseCount by remember { mutableIntStateOf(0) }
    var prevBookmarked by remember { mutableStateOf(isCurrentBookmarked) }
    val arcAnim = remember { Animatable(0f) }

    LaunchedEffect(isCurrentBookmarked) {
        if (isCurrentBookmarked && !prevBookmarked) {
            pulseCount++
            if (!reduceMotion) {
                arcAnim.snapTo(0f)
                arcAnim.animateTo(1f, ShimakuMotion.enterTween(300))
            }
        }
        prevBookmarked = isCurrentBookmarked
    }

    Surface(
        modifier = modifier.padding(end = 8.dp),
        shape = RoundedCornerShape(26.dp),
        color = extendedColors.floatingRailContainer.copy(alpha = 0.94f),
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val prevInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onPreviousSegment,
                interactionSource = prevInteraction,
                modifier = Modifier
                    .size(48.dp)
                    .tactilePressScale(prevInteraction)
                    .testTag("rail_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Previous transcript card",
                    tint = extendedColors.floatingRailContent
                )
            }

            val bookmarkInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .tactilePressScale(bookmarkInteraction)
                    .clip(CircleShape)
                    .testTag("rail_bookmark_button")
                    .combinedClickable(
                        interactionSource = bookmarkInteraction,
                        indication = null,
                        onClick = onToggleBookmark,
                        onLongClick = onOpenSavedWords
                    ),
                contentAlignment = Alignment.Center
            ) {
                ConfirmationPulseRing(
                    triggerCount = pulseCount,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(44.dp)
                )
                val arc = arcAnim.value
                BlurredIconSwap(
                    targetState = isCurrentBookmarked,
                    modifier = Modifier.graphicsLayer {
                        if (arc > 0f && arc < 1f) {
                            translationY = -sin(arc * Math.PI).toFloat() * 7.dp.toPx()
                        }
                    }
                ) { bookmarked ->
                    Icon(
                        imageVector = if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Bookmark sentence (hold for Saved Words)",
                        tint = if (bookmarked) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            extendedColors.floatingRailContent
                        }
                    )
                }
            }

            val nextInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onNextSegment,
                interactionSource = nextInteraction,
                modifier = Modifier
                    .size(48.dp)
                    .tactilePressScale(nextInteraction)
                    .testTag("rail_next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Next transcript card",
                    tint = extendedColors.floatingRailContent
                )
            }
        }
    }
}

@Composable
fun PlayerThumbDock(
    isPlaying: Boolean,
    isShadowingActive: Boolean,
    learningAidMode: LearningAidMode,
    playbackSpeed: Float = 1.0f,
    onTogglePlayPause: () -> Unit,
    onReplayLine: () -> Unit,
    onCycleSpeed: () -> Unit = {},
    onToggleShadowing: () -> Unit,
    onCycleLearningAids: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aidShortLabel = when (learningAidMode) {
        LearningAidMode.ALL_SHOWN -> "All Aids"
        LearningAidMode.HIDE_TRANSLATIONS -> "Word Aids"
        LearningAidMode.MINIMAL_SCRIPT_ONLY -> "Script"
    }
    val speedLabel = when {
        playbackSpeed < 0.9f -> "0.75x"
        playbackSpeed > 1.15f -> "1.25x"
        else -> "1.0x"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThumbDockButton(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = if (isPlaying) "Pause" else "Play",
                isActive = isPlaying,
                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = onTogglePlayPause,
                testTag = "dock_play_pause_button",
                swapIconState = isPlaying,
                modifier = Modifier.weight(1f)
            )

            ThumbDockButton(
                icon = Icons.Rounded.Replay,
                label = "Replay",
                isActive = false,
                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = onReplayLine,
                testTag = "dock_replay_button",
                modifier = Modifier.weight(1f)
            )

            ThumbDockButton(
                icon = Icons.Rounded.Speed,
                label = speedLabel,
                isActive = playbackSpeed != 1.0f,
                activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = onCycleSpeed,
                testTag = "dock_speed_button",
                modifier = Modifier.weight(1f)
            )

            ThumbDockButton(
                icon = Icons.Rounded.Mic,
                label = "Shadow",
                isActive = isShadowingActive,
                activeContainerColor = MaterialTheme.colorScheme.primary,
                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                onClick = onToggleShadowing,
                testTag = "dock_mic_button",
                modifier = Modifier.weight(1f)
            )

            ThumbDockButton(
                icon = Icons.Rounded.Lightbulb,
                label = aidShortLabel,
                isActive = learningAidMode != LearningAidMode.ALL_SHOWN,
                activeContainerColor = MaterialTheme.colorScheme.tertiary,
                activeContentColor = MaterialTheme.colorScheme.onTertiary,
                onClick = onCycleLearningAids,
                testTag = "dock_learning_aid_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ThumbDockButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    activeContainerColor: Color,
    activeContentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    swapIconState: Any? = null,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (isActive) activeContainerColor else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(180),
        label = "dock_btn_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isActive) activeContentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(180),
        label = "dock_btn_fg"
    )

    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .tactilePressScale(interactionSource)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (swapIconState != null) {
                BlurredIconSwap(targetState = swapIconState) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
