package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.LearningAidMode
import com.example.ui.theme.LocalShimakuExtendedColors

/**
 * Minimal right-edge rail dedicated strictly to vertical line stepping and bookmarking,
 * keeping horizontal space open for transcript reading.
 */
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

    Surface(
        modifier = modifier.padding(end = 8.dp),
        shape = RoundedCornerShape(26.dp),
        color = extendedColors.floatingRailContainer.copy(alpha = 0.92f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconButton(
                onClick = onPreviousSegment,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("rail_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Previous transcript card",
                    tint = extendedColors.floatingRailContent
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("rail_bookmark_button")
                    .combinedClickable(
                        onClick = onToggleBookmark,
                        onLongClick = onOpenSavedWords
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Bookmark sentence (hold for Saved Words)",
                    tint = if (isCurrentBookmarked) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        extendedColors.floatingRailContent
                    }
                )
            }

            IconButton(
                onClick = onNextSegment,
                modifier = Modifier
                    .size(48.dp)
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

/**
 * Thumb-zone bottom dock for primary playback and study mode controls with clear text labels.
 */
@Composable
fun PlayerThumbDock(
    isPlaying: Boolean,
    isShadowingActive: Boolean,
    learningAidMode: LearningAidMode,
    onTogglePlayPause: () -> Unit,
    onReplayLine: () -> Unit,
    onToggleShadowing: () -> Unit,
    onCycleLearningAids: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aidShortLabel = when (learningAidMode) {
        LearningAidMode.ALL_SHOWN -> "All Aids"
        LearningAidMode.HIDE_TRANSLATIONS -> "Word Aids"
        LearningAidMode.MINIMAL_SCRIPT_ONLY -> "Script"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
    modifier: Modifier = Modifier
) {
    val containerColor = if (isActive) activeContainerColor else Color.Transparent
    val contentColor = if (isActive) activeContentColor else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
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
