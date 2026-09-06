package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.PlaybackControls
import io.github.farprince.rsvpreader.ui.components.WordDisplay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()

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
            LinearProgressIndicator(
                progress = { ui.progress },
                modifier = Modifier.fillMaxWidth(),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable { viewModel.togglePlayPause() },
                verticalArrangement = Arrangement.Center,
            ) {
                if (ui.isFinished) {
                    Text(
                        "Finished — tap restart to read again",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    WordDisplay(
                        text = ui.chunk?.displayText.orEmpty(),
                        orpIndex = ui.chunk?.orpIndex ?: 0,
                        highlightOrp = settings.highlightOrp,
                        fontFamily = settings.fontFamily,
                        fontSizeSp = settings.fontSizeSp,
                    )
                }
            }

            Text(
                text = remainingTimeLabel(ui.remainingMillis),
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

private fun remainingTimeLabel(remainingMillis: Long): String {
    val totalSeconds = remainingMillis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d remaining".format(minutes, seconds)
}
