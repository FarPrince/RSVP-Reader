package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.farprince.rsvpreader.KeepScreenOn
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.FocusFrame
import io.github.farprince.rsvpreader.ui.components.PlaybackControls
import io.github.farprince.rsvpreader.ui.components.WordDisplay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val density = LocalDensity.current

    var bandSize by remember { mutableStateOf(IntSize.Zero) }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ui.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { bandSize = it }
                    .clickable { viewModel.togglePlayPause() },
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
                        modifier = Modifier.offset { IntOffset(0, verticalShift) },
                    )
                }
            }

            Text(
                text = footerLabel(ui.remainingMillis, ui.wordsRemaining),
                style = MaterialTheme.typography.bodySmall,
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

private fun footerLabel(remainingMillis: Long, wordsRemaining: Int): String {
    val totalSeconds = remainingMillis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d remaining   •   %d words left".format(minutes, seconds, wordsRemaining)
}
