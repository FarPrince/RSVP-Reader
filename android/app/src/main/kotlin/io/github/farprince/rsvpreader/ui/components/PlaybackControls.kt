package io.github.farprince.rsvpreader.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Restart / skip-back / play-pause / skip-forward. Restart isn't mirrored on
 * the other side, so it sits alone at `CenterStart`; skip-back/play/skip-
 * forward form their own symmetric trio -- identically-sized `SkipButton`s
 * with equal spacing either side of play -- centered as one block via
 * `Modifier.align(Alignment.Center)`, so play lands exactly in the middle
 * *and* the two skip buttons sit at equal distance from it (a single 4-item
 * evenly-spaced `Row` puts play off-center, between the 2nd and 3rd slots,
 * and unevenly spaces the skip buttons around it).
 * A short tap on an arrow button skips to the next/previous sentence; a long
 * press skips by paragraph -- single-chunk stepping was too fine-grained to be
 * useful for skimming (KDE mirrors this in `ReaderPage.qml`'s TapHandlers).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaybackControls(
    isPlaying: Boolean,
    onRestart: () -> Unit,
    onSkipPreviousSentence: () -> Unit,
    onSkipPreviousParagraph: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNextSentence: () -> Unit,
    onSkipNextParagraph: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        IconButton(
            onClick = onRestart,
            enabled = enabled,
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Icon(Icons.Default.Replay, contentDescription = "Restart")
        }
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkipButton(
                icon = Icons.Default.SkipPrevious,
                contentDescription = "Previous sentence (hold: previous paragraph)",
                enabled = enabled,
                onTap = onSkipPreviousSentence,
                onLongPress = onSkipPreviousParagraph,
            )
            FilledIconButton(onClick = onTogglePlayPause, enabled = enabled) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                )
            }
            SkipButton(
                icon = Icons.Default.SkipNext,
                contentDescription = "Next sentence (hold: next paragraph)",
                enabled = enabled,
                onTap = onSkipNextSentence,
                onLongPress = onSkipNextParagraph,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SkipButton(
    icon: ImageVector,
    contentDescription: String,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .semantics { role = Role.Button }
            .combinedClickable(enabled = enabled, onClick = onTap, onLongClick = onLongPress),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.38f)
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}
