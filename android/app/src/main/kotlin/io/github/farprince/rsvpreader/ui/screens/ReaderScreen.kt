package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.farprince.rsvpreader.KeepScreenOn
import io.github.farprince.rsvpreader.findActivity
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.FocusFrame
import io.github.farprince.rsvpreader.ui.components.PlaybackControls
import io.github.farprince.rsvpreader.ui.components.WordDisplay
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDocumentView: () -> Unit,
    onOpenChapters: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val density = LocalDensity.current

    var bandSize by remember { mutableStateOf(IntSize.Zero) }
    // Fullscreen single-column view, hiding chrome and system bars. Deliberately
    // not persisted -- always starts off, like the KDE app's Focus mode.
    var focusMode by remember { mutableStateOf(false) }

    // Keep the screen awake only while actually playing (Android's ScreenInhibitor).
    KeepScreenOn(enabled = ui.isPlaying)

    // Save the reading position (and stop the ticker) when the app is backgrounded,
    // mirroring the KDE app persisting on window close.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Hide/show the system bars to match focusMode; always restore them on exit.
    val view = LocalView.current
    DisposableEffect(focusMode) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        if (focusMode) {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    BackHandler(enabled = focusMode) { focusMode = false }

    Scaffold(
        topBar = {
            // Always rendered (fixed height either way) so the Focus toggle never
            // jumps position and the word band below never resizes when toggling
            // focus mode. Only the title and the other actions hide their content.
            TopAppBar(
                title = {
                    // Give the title the whole row: everything else but Focus lives
                    // behind the overflow menu instead of its own icon. Fades out
                    // instead of an instant disappearance when focus mode engages.
                    AnimatedVisibility(
                        visible = !focusMode,
                        enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()),
                        exit = fadeOut(ExpressiveMotion.defaultEffectsSpec()),
                    ) {
                        Text(ui.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    AnimatedVisibility(
                        visible = !focusMode,
                        enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()),
                        exit = fadeOut(ExpressiveMotion.defaultEffectsSpec()),
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    AnimatedVisibility(
                        visible = !focusMode,
                        enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()),
                        exit = fadeOut(ExpressiveMotion.defaultEffectsSpec()),
                    ) {
                        var menuExpanded by remember { mutableStateOf(false) }
                        Row {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                if (ui.chapters.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Chapters") },
                                        leadingIcon = { Icon(Icons.Default.TableChart, contentDescription = null) },
                                        onClick = { menuExpanded = false; onOpenChapters() },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Normal view") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Article, contentDescription = null) },
                                    onClick = { menuExpanded = false; onOpenDocumentView() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = { menuExpanded = false; onOpenSettings() },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { focusMode = !focusMode }) {
                        // A rotate+fade morph between the two fullscreen glyphs instead
                        // of an instant swap, matching the play/pause treatment in
                        // PlaybackControls.
                        AnimatedContent(
                            targetState = focusMode,
                            transitionSpec = {
                                (fadeIn(ExpressiveMotion.defaultEffectsSpec())) togetherWith
                                    (fadeOut(ExpressiveMotion.defaultEffectsSpec()))
                            },
                            label = "focusModeIcon",
                        ) { inFocusMode ->
                            Icon(
                                if (inFocusMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (inFocusMode) "Exit focus mode" else "Focus mode",
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background) // solid fill for the OLED "black" theme
                .padding(padding)
                .padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { bandSize = it }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null, // no ripple over the flashed word -- tap/hold here is
                        // a reading gesture, not a button press, and the ripple was distracting.
                        onClick = { viewModel.togglePlayPause() },
                        onLongClick = { if (focusMode) focusMode = false },
                    ),
            ) {
                val h = bandSize.height.toFloat()
                val w = bandSize.width.toFloat()
                val pivotColumnX = w * settings.pivotFraction.toFloat()
                val wordHeightPx = with(density) { settings.fontSizeSp.sp.toPx() } * 1.3f
                val margin = with(density) { 24.dp.toPx() }
                // 0 = centred; readerOffsetFraction shifts the band up/down by a
                // fraction of its own height, kept clear of the edges.
                val rawCenterY = h / 2f + h * settings.readerOffsetFraction.toFloat()
                val lo = wordHeightPx / 2f + margin
                val hi = h - wordHeightPx / 2f - margin
                val wordCenterY = if (hi > lo) rawCenterY.coerceIn(lo, hi) else h / 2f
                val verticalShift = (wordCenterY - h / 2f).roundToInt()

                if (ui.isFinished) {
                    Text(
                        "Finished — tap restart to read again",
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    if (bandSize != IntSize.Zero) {
                        FocusFrame(
                            pivotColumnX = pivotColumnX,
                            wordCenterY = wordCenterY,
                            wordHeightPx = wordHeightPx,
                            progress = ui.progress,
                            lineColor = MaterialTheme.colorScheme.onBackground,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    WordDisplay(
                        text = ui.chunk?.displayText.orEmpty(),
                        orpIndex = ui.chunk?.orpIndex ?: 0,
                        highlightOrp = settings.highlightOrp,
                        anchorFirstLetter = settings.anchorFirstLetter,
                        fontFamily = settings.fontFamily,
                        fontSizeSp = settings.fontSizeSp,
                        pivotColumnX = pivotColumnX,
                        trailingText = ui.trailingContext,
                        readerTypeface = settings.readerTypeface,
                        modifier = Modifier.offset { IntOffset(0, verticalShift) },
                    )
                }
            }

            // Always present (never removed from the tree) and only faded/disabled
            // for focus mode, so the band above keeps the exact same weighted
            // height -- and thus the exact same text position -- either way. Animated
            // rather than an instant alpha snap, matching the top bar's own fade.
            val footerAlpha by animateFloatAsState(
                targetValue = if (focusMode) 0f else 1f,
                animationSpec = ExpressiveMotion.defaultEffectsSpec(),
                label = "footerAlpha",
            )
            Column(modifier = Modifier.alpha(footerAlpha)) {
                ReaderFooter(
                    chapterTitle = ui.currentChapterTitle,
                    remainingMillis = ui.remainingMillis,
                    wordsRemaining = ui.wordsRemaining,
                )
                PlaybackControls(
                    isPlaying = ui.isPlaying,
                    enabled = !focusMode,
                    onRestart = viewModel::restart,
                    onSkipPreviousSentence = viewModel::skipToPreviousSentence,
                    onSkipPreviousParagraph = viewModel::skipToPreviousParagraph,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNextSentence = viewModel::skipToNextSentence,
                    onSkipNextParagraph = viewModel::skipToNextParagraph,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/**
 * Chapter title (ellipsized, left) + a tight "•" + the time/words remaining
 * stacked in two lines (right) -- keeps both numbers readable without
 * truncating a long chapter title on a single crowded line.
 */
@Composable
private fun ReaderFooter(chapterTitle: String, remainingMillis: Long, wordsRemaining: Int) {
    val timeLabel = "${formatDuration(remainingMillis / 1000)} remaining"
    val wordsLabel = "${"%,d".format(wordsRemaining)} words left"

    // Arrangement.spacedBy(space, alignment) both centers the whole cluster as one
    // block (a plain Row defaults to Arrangement.Start, which left-hugs it) *and*
    // puts an equal gap on both sides of "•" -- a one-sided Modifier.padding on
    // just the trailing column made that gap asymmetric.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chapterTitle.isNotEmpty()) {
            Text(
                chapterTitle,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text("•", style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(timeLabel, style = MaterialTheme.typography.bodySmall)
            Text(wordsLabel, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** "h:mm:ss" (no leading zero on hours). Shared formatting convention with
 *  LibraryScreen's per-row time-left label and the KDE app's equivalents. */
private fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    val seconds = s % 60
    return "%d:%02d:%02d".format(hours, minutes, seconds)
}
