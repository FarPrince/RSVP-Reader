package io.github.farprince.rsvpreader.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion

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
        val restartInteractions = remember { MutableInteractionSource() }
        IconButton(
            onClick = onRestart,
            enabled = enabled,
            interactionSource = restartInteractions,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .scale(pressScale(restartInteractions)),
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
            val playPauseInteractions = remember { MutableInteractionSource() }
            FilledIconButton(
                onClick = onTogglePlayPause,
                enabled = enabled,
                interactionSource = playPauseInteractions,
                modifier = Modifier.scale(pressScale(playPauseInteractions)),
            ) {
                // A morph (scale+fade out the old icon, scale+fade in the new one) instead of
                // an instant swap -- the play/pause toggle is the single most-pressed control
                // in the app, so it's the one place a little extra motion earns its keep.
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        val enter = scaleIn(ExpressiveMotion.defaultSpatialSpec(), initialScale = 0.6f) +
                            fadeIn(ExpressiveMotion.defaultEffectsSpec())
                        val exit = scaleOut(ExpressiveMotion.defaultSpatialSpec(), targetScale = 0.6f) +
                            fadeOut(ExpressiveMotion.defaultEffectsSpec())
                        enter togetherWith exit
                    },
                    label = "playPauseIcon",
                ) { playing ->
                    Icon(
                        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                    )
                }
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

/** Scales down to [pressedScale] while held, springing back on release -- the standard
 *  Expressive "squish" feedback for a tap target, using the same spring constants
 *  material3 itself uses for its (still-internal) fast spatial motion. */
@Composable
private fun pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.88f): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = ExpressiveMotion.fastSpatialSpec(),
        label = "pressScale",
    )
    return scale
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
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .scale(pressScale(interactions))
            .semantics { role = Role.Button }
            .combinedClickable(
                interactionSource = interactions,
                enabled = enabled,
                onClick = onTap,
                onLongClick = onLongPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.38f)
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}
