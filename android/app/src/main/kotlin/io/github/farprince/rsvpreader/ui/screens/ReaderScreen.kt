package io.github.farprince.rsvpreader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Subject
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Toc
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.farprince.rsvpreader.KeepScreenOn
import io.github.farprince.rsvpreader.engine.ReaderFontFamily
import io.github.farprince.rsvpreader.findActivity
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.ConnectedButtonGroup
import io.github.farprince.rsvpreader.ui.components.ContentsSheet
import io.github.farprince.rsvpreader.ui.components.ExpressiveIconButton
import io.github.farprince.rsvpreader.ui.components.FloatingToolbar
import io.github.farprince.rsvpreader.ui.components.FocusFrame
import io.github.farprince.rsvpreader.ui.components.PlayPauseButton
import io.github.farprince.rsvpreader.ui.components.WavyProgress
import io.github.farprince.rsvpreader.ui.components.WordDisplay
import io.github.farprince.rsvpreader.ui.components.pressScale
import io.github.farprince.rsvpreader.ui.theme.BundledReaderFonts
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import io.github.farprince.rsvpreader.ui.theme.TabularNums
import kotlin.math.roundToInt

/**
 * The reader. Two views of the same position: Flash (RSVP) and Page (the whole text, with find), switched from the
 * top bar. Contents is a bottom sheet; a floating toolbar holds the transport and a WPM chip that opens a speed row;
 * the wavy progress bar shows chapter ticks and can be dragged to seek. Focus mode hides the system bars and the top
 * bar, and the controls while playing; long-press the word or press back to leave it.
 */
@Composable
fun ReaderScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()

    // Errors raised while reading (text-to-speech failing, say) show here; the library shows load errors.
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ui.loadError, ui.isLoading) {
        val message = ui.loadError ?: return@LaunchedEffect
        if (ui.isLoading) return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.clearLoadError()
    }
    val density = LocalDensity.current

    var bandSize by remember { mutableStateOf(IntSize.Zero) }
    // Not persisted: always starts off, like the KDE app's focus mode.
    var focusMode by remember { mutableStateOf(false) }
    var pageView by rememberSaveable { mutableStateOf(false) }
    var showContents by remember { mutableStateOf(false) }
    var speedOpen by remember { mutableStateOf(false) }

    // Keep the screen awake only while actually playing (Android's ScreenInhibitor).
    KeepScreenOn(enabled = ui.isPlaying)

    // Save the reading position (and stop the ticker) when the app is backgrounded.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Hide/show the system bars with focus mode; always restore them on exit.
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
    BackHandler(enabled = !focusMode && pageView) { pageView = false }

    val readerFamily = BundledReaderFonts.fontFamilyFor(settings.readerTypeface) ?: when (settings.fontFamily) {
        ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val chromeAlpha by animateFloatAsState(
        if (focusMode && ui.isPlaying) 0f else 1f, ExpressiveMotion.slowEffectsSpec(), label = "chrome",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            // ── top bar ──
            AnimatedVisibility(
                visible = !focusMode,
                enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()) + expandVertically(ExpressiveMotion.defaultSpatialSpec()),
                exit = fadeOut(ExpressiveMotion.defaultEffectsSpec()) + shrinkVertically(ExpressiveMotion.defaultSpatialSpec()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(ui.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ui.currentChapterTitle.isNotEmpty()) {
                            Text(
                                ui.currentChapterTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (ui.chapters.isNotEmpty()) {
                        ExpressiveIconButton(Icons.Default.Toc, "Contents", { showContents = true })
                    }
                    ExpressiveIconButton(
                        if (pageView) Icons.Default.Speed else Icons.AutoMirrored.Filled.Subject,
                        if (pageView) "Back to Flash view" else "Page view",
                        { pageView = !pageView },
                        toggled = pageView,
                    )
                    ExpressiveIconButton(Icons.Default.Fullscreen, "Focus mode", { pageView = false; focusMode = true })
                    ExpressiveIconButton(Icons.Default.Tune, "Settings", onOpenSettings)
                }
            }

            // ── the view ──
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = pageView,
                    transitionSpec = {
                        fadeIn(ExpressiveMotion.defaultEffectsSpec()) togetherWith fadeOut(ExpressiveMotion.fastEffectsSpec())
                    },
                    label = "view",
                ) { page ->
                    if (page) {
                        PageView(
                            sourceText = ui.sourceText,
                            currentCharOffset = ui.currentCharOffset,
                            fontFamily = readerFamily,
                            onReadFrom = { offset ->
                                viewModel.seekToCharOffset(offset)
                                pageView = false
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                                .onSizeChanged { bandSize = it }
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null, // a reading gesture, not a button: no ripple over the word
                                    onClick = { viewModel.togglePlayPause() },
                                    onLongClick = { if (focusMode) focusMode = false },
                                ),
                        ) {
                            val h = bandSize.height.toFloat()
                            val w = bandSize.width.toFloat()
                            val pivotColumnX = w * settings.pivotFraction.toFloat()
                            val wordHeightPx = with(density) { settings.fontSizeSp.sp.toPx() } * 1.3f
                            val margin = with(density) { 24.dp.toPx() }
                            // 0 = centred; readerOffsetFraction shifts the word up/down by a fraction of the band's
                            // height, kept clear of the edges.
                            val rawCenterY = h / 2f + h * settings.readerOffsetFraction.toFloat()
                            val lo = wordHeightPx / 2f + margin
                            val hi = h - wordHeightPx / 2f - margin
                            val wordCenterY = if (hi > lo) rawCenterY.coerceIn(lo, hi) else h / 2f
                            val verticalShift = (wordCenterY - h / 2f).roundToInt()

                            if (ui.isLoading) {
                                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator()
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        ui.loadingMessage.ifEmpty { "Loading…" },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else if (ui.isFinished) {
                                FinishedMessage(onRestart = viewModel::restart, modifier = Modifier.align(Alignment.Center))
                            } else {
                                if (bandSize != IntSize.Zero) {
                                    FocusFrame(
                                        pivotColumnX = pivotColumnX,
                                        wordCenterY = wordCenterY,
                                        wordHeightPx = wordHeightPx,
                                        lineColor = MaterialTheme.colorScheme.outlineVariant,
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
                    }
                }
            }

            // ── progress, speed, toolbar ──
            Column(
                modifier = Modifier.fillMaxWidth().alpha(chromeAlpha).padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${(ui.progress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.merge(TabularNums),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(40.dp),
                    )
                    WavyProgress(
                        progress = ui.progress,
                        playing = ui.isPlaying,
                        ticks = if (ui.totalWords > 0) ui.chapters.map { it.startWord.toFloat() / ui.totalWords } else emptyList(),
                        onSeek = { if (chromeAlpha > 0.5f) viewModel.seekToFraction(it) },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "${formatDuration(ui.remainingMillis / 1000)} left",
                            style = MaterialTheme.typography.labelLarge.merge(TabularNums),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${"%,d".format(ui.wordsRemaining)} words",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = speedOpen,
                    enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()) + expandVertically(ExpressiveMotion.fastSpatialSpec()),
                    exit = fadeOut(ExpressiveMotion.fastEffectsSpec()) + shrinkVertically(ExpressiveMotion.defaultSpatialSpec()),
                ) {
                    val wpm = settings.wordsPerMinute
                    fun setWpm(v: Int) = viewModel.updateSettings { it.copy(wordsPerMinute = v.coerceIn(60, 1500)) }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ExpressiveIconButton(Icons.Default.Remove, "Slower", { setWpm(wpm - 25) }, size = 40.dp, tonal = true)
                            ConnectedButtonGroup(
                                options = listOf(250, 300, 450, 600),
                                selected = wpm,
                                onSelect = { setWpm(it) },
                                label = { it.toString() },
                                fill = false,
                                height = 40.dp,
                            )
                            ExpressiveIconButton(Icons.Default.Add, "Faster", { setWpm(wpm + 25) }, size = 40.dp, tonal = true)
                        }
                    }
                }

                FloatingToolbar(modifier = Modifier.padding(top = 10.dp)) {
                    ExpressiveIconButton(Icons.Default.RestartAlt, "Restart", viewModel::restart)
                    ExpressiveIconButton(
                        Icons.Default.SkipPrevious, "Previous sentence (hold: paragraph)",
                        viewModel::skipToPreviousSentence, onLongClick = viewModel::skipToPreviousParagraph,
                    )
                    PlayPauseButton(playing = ui.isPlaying, onClick = viewModel::togglePlayPause, size = 60.dp)
                    ExpressiveIconButton(
                        Icons.Default.SkipNext, "Next sentence (hold: paragraph)",
                        viewModel::skipToNextSentence, onLongClick = viewModel::skipToNextParagraph,
                    )
                    ExpressiveIconButton(
                        Icons.Default.Headphones,
                        if (settings.readAloud) "Stop reading aloud" else "Read aloud",
                        { viewModel.updateSettings { it.copy(readAloud = !it.readAloud) } },
                        toggled = settings.readAloud,
                    )
                    if (focusMode) {
                        ExpressiveIconButton(Icons.Default.FullscreenExit, "Leave focus mode", { focusMode = false })
                    } else {
                        WpmChip(wpm = settings.wordsPerMinute, open = speedOpen, onClick = { speedOpen = !speedOpen })
                    }
                }
            }
        }
        SnackbarHost(
            snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp),
        )
    }

    if (showContents) {
        ContentsSheet(
            chapters = ui.chapters,
            currentChapterIndex = ui.currentChapterIndex,
            totalWords = ui.totalWords,
            progress = ui.progress,
            remainingLabel = formatDuration(ui.remainingMillis / 1000),
            onSelectChapter = { index ->
                viewModel.seekToChapter(index)
                pageView = false
                showContents = false
            },
            onDismiss = { showContents = false },
        )
    }
}

/** The WPM readout in the toolbar: a tonal pill that opens the speed row. */
@Composable
private fun WpmChip(wpm: Int, open: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (open) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        interactionSource = interactions,
        modifier = Modifier.height(48.dp).pressScale(interactions),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("$wpm", style = MaterialTheme.typography.titleMedium.merge(TabularNums))
            Text("wpm", style = MaterialTheme.typography.labelSmall, modifier = Modifier.alpha(0.8f))
        }
    }
}

@Composable
private fun FinishedMessage(onRestart: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(48.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(96.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(48.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Finished", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        androidx.compose.material3.FilledTonalButton(onClick = onRestart) {
            androidx.compose.material3.Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Read again")
        }
    }
}

/** "h:mm:ss" (no leading zero on hours). Also renders the library's time-left labels, so the two read identically. */
internal fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    val seconds = s % 60
    return "%d:%02d:%02d".format(hours, minutes, seconds)
}
