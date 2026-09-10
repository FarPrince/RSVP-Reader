package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.engine.AppTheme
import io.github.farprince.rsvpreader.engine.ReaderFontFamily
import io.github.farprince.rsvpreader.ui.MainViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            SectionTitle("Speed")
            LabeledSlider(
                label = "${settings.wordsPerMinute} words per minute",
                value = settings.wordsPerMinute.toFloat(),
                range = 100f..1000f,
                steps = 89,
                onValueChange = { wpm ->
                    viewModel.updateSettings { it.copy(wordsPerMinute = wpm.toInt()) }
                },
            )
            LabeledSlider(
                label = "${settings.chunkSize} word(s) per flash",
                value = settings.chunkSize.toFloat(),
                range = 1f..6f,
                steps = 4,
                onValueChange = { size ->
                    viewModel.updateSettings { it.copy(chunkSize = size.toInt().coerceIn(1, 6)) }
                },
            )

            SectionTitle("Appearance")
            Text("Theme", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AppTheme.entries.forEachIndexed { index, theme ->
                    SegmentedButton(
                        selected = settings.theme == theme,
                        onClick = { viewModel.updateSettings { it.copy(theme = theme) } },
                        shape = SegmentedButtonDefaults.itemShape(index, AppTheme.entries.size),
                    ) {
                        Text(theme.name.lowercase().replaceFirstChar(Char::uppercase))
                    }
                }
            }

            Text("Font", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ReaderFontFamily.entries.forEachIndexed { index, font ->
                    SegmentedButton(
                        selected = settings.fontFamily == font,
                        onClick = { viewModel.updateSettings { it.copy(fontFamily = font) } },
                        shape = SegmentedButtonDefaults.itemShape(index, ReaderFontFamily.entries.size),
                    ) {
                        Text(font.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase))
                    }
                }
            }

            LabeledSlider(
                label = "Font size: ${settings.fontSizeSp}sp",
                value = settings.fontSizeSp.toFloat(),
                range = 24f..72f,
                steps = 0,
                onValueChange = { size ->
                    viewModel.updateSettings { it.copy(fontSizeSp = size.toInt()) }
                },
            )

            SwitchRow(
                label = "Highlight pivot letter (ORP)",
                checked = settings.highlightOrp,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(highlightOrp = checked) }
                },
            )

            LabeledSlider(
                label = "Pivot column: ${(settings.pivotFraction * 100).roundToInt()}% from left",
                value = settings.pivotFraction.toFloat(),
                range = 0.15f..0.6f,
                steps = 0,
                onValueChange = { f ->
                    viewModel.updateSettings { it.copy(pivotFraction = f.toDouble().coerceIn(0.1, 0.6)) }
                },
            )
            LabeledSlider(
                label = "Reader vertical position: ${(settings.readerOffsetFraction * 100).roundToInt()}%",
                value = settings.readerOffsetFraction.toFloat(),
                range = -0.4f..0.4f,
                steps = 0,
                onValueChange = { f ->
                    viewModel.updateSettings { it.copy(readerOffsetFraction = f.toDouble().coerceIn(-0.4, 0.4)) }
                },
            )

            SectionTitle("Advanced pausing")
            LabeledSlider(
                label = "Sentence-end pause: ×${"%.1f".format(settings.sentenceEndPauseMultiplier)}",
                value = settings.sentenceEndPauseMultiplier.toFloat(),
                range = 1f..5f,
                steps = 7,
                onValueChange = { viewModel.updateSettings { s -> s.copy(sentenceEndPauseMultiplier = it.toDouble()) } },
            )
            LabeledSlider(
                label = "Comma pause: ×${"%.1f".format(settings.commaPauseMultiplier)}",
                value = settings.commaPauseMultiplier.toFloat(),
                range = 1f..3f,
                steps = 3,
                onValueChange = { viewModel.updateSettings { s -> s.copy(commaPauseMultiplier = it.toDouble()) } },
            )
            LabeledSlider(
                label = "Paragraph pause: ×${"%.1f".format(settings.paragraphPauseMultiplier)}",
                value = settings.paragraphPauseMultiplier.toFloat(),
                range = 1f..6f,
                steps = 9,
                onValueChange = { viewModel.updateSettings { s -> s.copy(paragraphPauseMultiplier = it.toDouble()) } },
            )
            LabeledSlider(
                label = "Long word threshold: ${settings.longWordThreshold} chars",
                value = settings.longWordThreshold.toFloat(),
                range = 4f..12f,
                steps = 7,
                onValueChange = { viewModel.updateSettings { s -> s.copy(longWordThreshold = it.toInt()) } },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value, onValueChange = onValueChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
