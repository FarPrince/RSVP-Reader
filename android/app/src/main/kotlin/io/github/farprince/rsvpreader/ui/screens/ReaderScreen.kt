package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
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
            if (!focusMode) {
                TopAppBar(
                    title = { Text(ui.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (ui.chapters.isNotEmpty()) {
                            IconButton(onClick = onOpenChapters) {
                                Icon(Icons.Default.TableChart, contentDescription = "Chapters")
                            }
                        }
                        IconButton(onClick = onOpenDocumentView) {
                            Icon(Icons.Default.Article, contentDescription = "Normal view")
                        }
                        IconButton(onClick = { focusMode = true }) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Focus mode")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background) // solid fill for the OLED "black" theme
                .padding(padding)
                .padding(16.dp),
        ) {
            if (focusMode) {
                IconButton(onClick = { focusMode = false }, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit focus mode")
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { bandSize = it }
                    .combinedClickable(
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
                        fontFamily = settings.fontFamily,
                        fontSizeSp = settings.fontSizeSp,
                        pivotColumnX = pivotColumnX,
                        trailingText = ui.trailingContext,
                        readerTypeface = settings.readerTypeface,
                        modifier = Modifier.offset { IntOffset(0, verticalShift) },
                    )
                }
            }

            if (!focusMode) {
                Text(
                    text = footerLabel(ui.remainingMillis, ui.wordsRemaining, ui.currentChapterTitle),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )

                PlaybackControls(
                    isPlaying = ui.isPlaying,
                    onRestart = viewModel::restart,
                    onStepBackward = viewModel::stepBackward,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onStepForward = viewModel::stepForward,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private fun footerLabel(remainingMillis: Long, wordsRemaining: Int, chapterTitle: String): String {
    val totalSeconds = remainingMillis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val base = "%d:%02d remaining   •   %d words left".format(minutes, seconds, wordsRemaining)
    return if (chapterTitle.isNotEmpty()) "$chapterTitle   •   $base" else base
}
