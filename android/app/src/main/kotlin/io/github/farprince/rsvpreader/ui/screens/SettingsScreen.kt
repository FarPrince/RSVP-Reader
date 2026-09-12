package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.farprince.rsvpreader.engine.AppTheme
import io.github.farprince.rsvpreader.engine.ReaderFontFamily
import io.github.farprince.rsvpreader.engine.RsvpSettings
import io.github.farprince.rsvpreader.engine.RsvpTokenizer
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.FocusFrame
import io.github.farprince.rsvpreader.ui.components.WordDisplay
import io.github.farprince.rsvpreader.ui.theme.BundledReaderFonts
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlin.math.roundToInt

/**
 * Accent swatch presets, as 0xAARRGGBB — the same palette as the KDE app's
 * `SettingsPage.qml` accent-colour combo box (Sky blue, Cyan, Green, Amber,
 * Orange, Red, Pink, Violet, White), so the two apps offer identical choices.
 * "Theme default" there is this row's separate "Dynamic" chip.
 */
private val AccentPresets: List<Long> = listOf(
    0xFF3DAEE9L, // sky blue
    0xFF1ABC9CL, // cyan
    0xFF27AE60L, // green
    0xFFF5C211L, // amber
    0xFFE67E22L, // orange
    0xFFDA4453L, // red
    0xFFE64980L, // pink
    0xFF9B59B6L, // violet
    0xFFFFFFFFL, // white
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()

    // Local mirrors of every slider-driven value. Each slider's onValueChange only
    // touches its own `live*` var (instant, no persistence) and persists once --
    // via onValueChangeFinished -- when the drag ends. Persisting (and, for WPM/
    // chunk size/pause tuning, re-tokenizing) on *every* tick made dragging feel
    // laggy, and worse: a backlog of queued writes could keep landing and
    // overwriting the live value for a moment *after* the user had already
    // stopped, which looked like the slider randomly jumping on its own.
    var liveWpm by rememberLive(settings.wordsPerMinute)
    var liveChunkSize by rememberLive(settings.chunkSize)
    var liveFontSizeSp by rememberLive(settings.fontSizeSp)
    var livePivotFraction by rememberLive(settings.pivotFraction)
    var liveReaderOffsetFraction by rememberLive(settings.readerOffsetFraction)
    var liveSentencePause by rememberLive(settings.sentenceEndPauseMultiplier)
    var liveCommaPause by rememberLive(settings.commaPauseMultiplier)
    var liveParagraphPause by rememberLive(settings.paragraphPauseMultiplier)
    var liveLongWordThreshold by rememberLive(settings.longWordThreshold)

    // While either position slider is actively being dragged, dim the rest of the
    // screen and show a full-size live preview -- OneUI's brightness-slider effect.
    val pivotInteractionSource = remember { MutableInteractionSource() }
    val verticalInteractionSource = remember { MutableInteractionSource() }
    val isDraggingPivot by pivotInteractionSource.collectIsDraggedAsState()
    val isDraggingVertical by verticalInteractionSource.collectIsDraggedAsState()
    val isDraggingPosition = isDraggingPivot || isDraggingVertical

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Settings") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                SettingsCard("Speed") {
                    WpmControl(
                        liveWpm = liveWpm,
                        onLiveWpmChange = { liveWpm = it },
                        onCommit = { viewModel.updateSettings { s -> s.copy(wordsPerMinute = liveWpm) } },
                    )
                    LabeledSlider(
                        label = "$liveChunkSize word(s) per flash",
                        value = liveChunkSize.toFloat(),
                        range = 1f..6f,
                        steps = 4,
                        onValueChange = { liveChunkSize = it.toInt().coerceIn(1, 6) },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(chunkSize = liveChunkSize) }
                        },
                    )
                }

                SettingsCard("Appearance") {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppTheme.entries.forEachIndexed { index, theme ->
                            SegmentedButton(
                                selected = settings.theme == theme,
                                onClick = { viewModel.updateSettings { it.copy(theme = theme) } },
                                shape = SegmentedButtonDefaults.itemShape(index, AppTheme.entries.size),
                                icon = {}, // no checkmark -- it only shows once selected, so it
                                // shifted the label off-center compared to the other segments.
                            ) {
                                Text(themeLabel(theme))
                            }
                        }
                    }

                    Text(
                        "Accent colour",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = settings.accentArgb == 0L,
                            onClick = { viewModel.updateSettings { it.copy(accentArgb = 0L) } },
                            label = { Text("Dynamic") },
                        )
                        AccentPresets.forEach { argb ->
                            val selected = settings.accentArgb == argb
                            val borderWidth by animateDpAsState(
                                targetValue = if (selected) 3.dp else 1.dp,
                                animationSpec = ExpressiveMotion.defaultSpatialSpec(),
                                label = "accentBorderWidth",
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (selected) 1.1f else 1f,
                                animationSpec = ExpressiveMotion.defaultSpatialSpec(),
                                label = "accentScale",
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .scale(scale)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = borderWidth,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable { viewModel.updateSettings { it.copy(accentArgb = argb) } },
                            )
                        }
                    }

                    // "Default" falls back to the generic Sans/Serif/Monospace picker below;
                    // any bundled family wins over it (see WordDisplay's precedence). Each
                    // option previews in its own typeface, matching the KDE font picker.
                    Text(
                        "Reader font",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    val fontOptions = listOf("") + BundledReaderFonts.ALL
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        fontOptions.forEachIndexed { index, key ->
                            SegmentedButton(
                                selected = settings.readerTypeface == key,
                                onClick = { viewModel.updateSettings { it.copy(readerTypeface = key) } },
                                shape = SegmentedButtonDefaults.itemShape(index, fontOptions.size),
                                icon = {},
                            ) {
                                Text(
                                    readerTypefaceLabel(key),
                                    maxLines = 1,
                                    fontFamily = BundledReaderFonts.fontFamilyFor(key),
                                )
                            }
                        }
                    }

                    Text(
                        "Fallback family",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ReaderFontFamily.entries.forEachIndexed { index, font ->
                            SegmentedButton(
                                selected = settings.fontFamily == font,
                                onClick = { viewModel.updateSettings { it.copy(fontFamily = font) } },
                                shape = SegmentedButtonDefaults.itemShape(index, ReaderFontFamily.entries.size),
                                icon = {},
                            ) {
                                Text(
                                    genericFontFamilyLabel(font),
                                    maxLines = 1,
                                    fontFamily = genericFontFamily(font),
                                )
                            }
                        }
                    }

                    LabeledSlider(
                        label = "Font size: ${liveFontSizeSp}sp",
                        value = liveFontSizeSp.toFloat(),
                        range = 24f..72f,
                        steps = 0,
                        onValueChange = { liveFontSizeSp = it.toInt() },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(fontSizeSp = liveFontSizeSp) }
                        },
                    )
                }

                SettingsCard("Position") {
                    SwitchRow(
                        label = "Highlight anchor letter",
                        checked = settings.highlightOrp,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(highlightOrp = checked) }
                        },
                    )
                    Text(
                        "Hold in place",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        listOf(false, true).forEachIndexed { index, anchorFirst ->
                            SegmentedButton(
                                selected = settings.anchorFirstLetter == anchorFirst,
                                onClick = { viewModel.updateSettings { it.copy(anchorFirstLetter = anchorFirst) } },
                                shape = SegmentedButtonDefaults.itemShape(index, 2),
                                icon = {},
                            ) {
                                Text(if (anchorFirst) "First letter" else "Pivot letter (ORP)")
                            }
                        }
                    }

                    // Small always-visible preview, right above the two controls it most
                    // directly demonstrates. The full-screen version (below, outside this
                    // Scaffold) takes over while actually dragging either slider.
                    ReaderPreview(
                        fontSizeSp = liveFontSizeSp,
                        pivotFraction = livePivotFraction,
                        readerOffsetFraction = liveReaderOffsetFraction,
                        highlightOrp = settings.highlightOrp,
                        anchorFirstLetter = settings.anchorFirstLetter,
                        fontFamily = settings.fontFamily,
                        readerTypeface = settings.readerTypeface,
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .fillMaxWidth()
                            .height(140.dp),
                    )

                    LabeledSlider(
                        label = "Horizontal position: ${(livePivotFraction * 100).roundToInt()}%",
                        value = livePivotFraction.toFloat(),
                        range = 0.15f..0.6f,
                        steps = 0,
                        onValueChange = { livePivotFraction = it.toDouble().coerceIn(0.1, 0.6) },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(pivotFraction = livePivotFraction) }
                        },
                        interactionSource = pivotInteractionSource,
                    )
                    LabeledSlider(
                        label = "Vertical position: ${(liveReaderOffsetFraction * 100).roundToInt()}%",
                        value = liveReaderOffsetFraction.toFloat(),
                        range = -0.4f..0.4f,
                        steps = 0,
                        onValueChange = { liveReaderOffsetFraction = it.toDouble().coerceIn(-0.4, 0.4) },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(readerOffsetFraction = liveReaderOffsetFraction) }
                        },
                        interactionSource = verticalInteractionSource,
                    )
                }

                SettingsCard("Advanced pausing") {
                    LabeledSlider(
                        label = "Sentence-end pause: ×${"%.1f".format(liveSentencePause)}",
                        value = liveSentencePause.toFloat(),
                        range = 1f..5f,
                        steps = 7,
                        onValueChange = { liveSentencePause = it.toDouble() },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(sentenceEndPauseMultiplier = liveSentencePause) }
                        },
                    )
                    LabeledSlider(
                        label = "Comma pause: ×${"%.1f".format(liveCommaPause)}",
                        value = liveCommaPause.toFloat(),
                        range = 1f..3f,
                        steps = 3,
                        onValueChange = { liveCommaPause = it.toDouble() },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(commaPauseMultiplier = liveCommaPause) }
                        },
                    )
                    LabeledSlider(
                        label = "Paragraph pause: ×${"%.1f".format(liveParagraphPause)}",
                        value = liveParagraphPause.toFloat(),
                        range = 1f..6f,
                        steps = 9,
                        onValueChange = { liveParagraphPause = it.toDouble() },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(paragraphPauseMultiplier = liveParagraphPause) }
                        },
                    )
                    LabeledSlider(
                        label = "Long word threshold: $liveLongWordThreshold chars",
                        value = liveLongWordThreshold.toFloat(),
                        range = 4f..12f,
                        steps = 7,
                        onValueChange = { liveLongWordThreshold = it.toInt() },
                        onValueChangeFinished = {
                            viewModel.updateSettings { s -> s.copy(longWordThreshold = liveLongWordThreshold) }
                        },
                    )
                }

                var showResetConfirm by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Reset to defaults")
                }
                if (showResetConfirm) {
                    AlertDialog(
                        onDismissRequest = { showResetConfirm = false },
                        title = { Text("Reset to defaults?") },
                        text = { Text("This resets speed, appearance, and pausing back to their default values.") },
                        confirmButton = {
                            TextButton(onClick = {
                                showResetConfirm = false
                                viewModel.updateSettings { RsvpSettings() }
                            }) { Text("Reset") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isDraggingPosition,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                    // Matches ReaderScreen's own horizontal padding (Column.padding(16.dp))
                    // exactly, so a given pivot fraction lands at the same spot for real --
                    // vertically there's no way to be pixel-exact without duplicating the
                    // reader's whole footer (chapter/time text + playback controls, whose
                    // height isn't a fixed constant), so this is closer, not a guarantee.
                    .padding(16.dp),
            ) {
                ReaderPreview(
                    fontSizeSp = liveFontSizeSp,
                    pivotFraction = livePivotFraction,
                    readerOffsetFraction = liveReaderOffsetFraction,
                    highlightOrp = settings.highlightOrp,
                    anchorFirstLetter = settings.anchorFirstLetter,
                    fontFamily = settings.fontFamily,
                    readerTypeface = settings.readerTypeface,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * A `MutableState` that mirrors [value] whenever *it* changes externally (a
 * DataStore round trip landing, a reset), but otherwise updates purely locally and
 * instantly -- the pattern every slider on this screen uses so dragging never
 * waits on persistence to feel responsive. `remember(value)` re-seeds the state
 * whenever `value` changes, which only happens between drags (see
 * [LabeledSlider]'s `onValueChangeFinished`), never mid-drag.
 */
@Composable
private fun <T> rememberLive(value: T): MutableState<T> = remember(value) { mutableStateOf(value) }

private fun themeLabel(theme: AppTheme): String = when (theme) {
    AppTheme.BLACK -> "OLED" // "Black" plus the other 3 names is too wide for a 4-segment row
    else -> theme.name.lowercase().replaceFirstChar(Char::uppercase)
}

private fun readerTypefaceLabel(key: String): String =
    if (key.isEmpty()) "Default" else BundledReaderFonts.displayName(key).substringBefore(' ')

private fun genericFontFamily(font: ReaderFontFamily): FontFamily = when (font) {
    ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
    ReaderFontFamily.SERIF -> FontFamily.Serif
    ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
}

// Short enough to always fit on one line in a 3-way segmented row -- "Sans
// serif" and especially "Monospace" wrapped to two lines at the width a phone
// gives each of three segments.
private fun genericFontFamilyLabel(font: ReaderFontFamily): String = when (font) {
    ReaderFontFamily.SANS_SERIF -> "Sans"
    ReaderFontFamily.SERIF -> "Serif"
    ReaderFontFamily.MONOSPACE -> "Mono"
}

/** A fixed sample word so the preview needs no engine/document -- its ORP pivot
 *  matches RsvpTokenizer.computeOrpIndex, so "Hold in place" previews correctly too. */
private const val PreviewWord = "Reading"

@Composable
private fun ReaderPreview(
    fontSizeSp: Int,
    pivotFraction: Double,
    readerOffsetFraction: Double,
    highlightOrp: Boolean,
    anchorFirstLetter: Boolean,
    fontFamily: ReaderFontFamily,
    readerTypeface: String,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var bandSize by remember { mutableStateOf(IntSize.Zero) }

    // Sizing is the caller's call -- a small fixed-height inline box normally, or
    // fillMaxSize() for the full-screen OneUI-style overlay while dragging.
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onSizeChanged { bandSize = it },
    ) {
        if (bandSize != IntSize.Zero) {
            val w = bandSize.width.toFloat()
            val h = bandSize.height.toFloat()
            val pivotColumnX = w * pivotFraction.toFloat()
            val wordHeightPx = with(density) { fontSizeSp.sp.toPx() } * 1.3f
            // Matches ReaderScreen's own margin constant, so a given vertical fraction
            // reads the same way here as it will for real.
            val margin = with(density) { 24.dp.toPx() }
            val rawCenterY = h / 2f + h * readerOffsetFraction.toFloat()
            val lo = wordHeightPx / 2f + margin
            val hi = h - wordHeightPx / 2f - margin
            val wordCenterY = if (hi > lo) rawCenterY.coerceIn(lo, hi) else h / 2f
            val verticalShift = (wordCenterY - h / 2f).roundToInt()

            FocusFrame(
                pivotColumnX = pivotColumnX,
                wordCenterY = wordCenterY,
                wordHeightPx = wordHeightPx,
                progress = 0.4f,
                lineColor = MaterialTheme.colorScheme.onSurfaceVariant,
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.matchParentSize(),
            )
            WordDisplay(
                text = PreviewWord,
                orpIndex = RsvpTokenizer.computeOrpIndex(PreviewWord),
                highlightOrp = highlightOrp,
                anchorFirstLetter = anchorFirstLetter,
                fontFamily = fontFamily,
                fontSizeSp = fontSizeSp,
                pivotColumnX = pivotColumnX,
                trailingText = "",
                readerTypeface = readerTypeface,
                modifier = Modifier.offset { IntOffset(0, verticalShift) },
            )
        }
    }
}

/** A tinted, rounded-corner card grouping related settings -- speed, appearance,
 *  position, pausing -- so related controls read as one unit instead of a flat
 *  scrolling list. */
@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        content()
    }
}

/**
 * The WPM slider (100–1000 in 100s, 10 dots) plus a narrow text field for an
 * exact custom value -- the engine itself accepts 60–1500 ([RsvpSettings]),
 * a wider range than the slider's round-number presets cover.
 */
@Composable
private fun WpmControl(
    liveWpm: Int,
    onLiveWpmChange: (Int) -> Unit,
    onCommit: () -> Unit,
) {
    // Independent of liveWpm while the user is typing (so mid-edit text like "6"
    // isn't clobbered by a reformat), resynced only when liveWpm itself changes
    // from elsewhere (the slider, Reset to defaults).
    var wpmText by remember { mutableStateOf(liveWpm.toString()) }
    LaunchedEffect(liveWpm) { wpmText = liveWpm.toString() }
    val focusManager = LocalFocusManager.current

    fun commitText() {
        val parsed = (wpmText.toIntOrNull() ?: liveWpm).coerceIn(60, 1500)
        onLiveWpmChange(parsed)
        wpmText = parsed.toString()
        onCommit()
    }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text("$liveWpm words per minute", style = MaterialTheme.typography.bodyMedium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Slider(
                value = liveWpm.toFloat().coerceIn(100f, 1000f),
                onValueChange = { onLiveWpmChange(it.roundToInt()) },
                onValueChangeFinished = onCommit,
                valueRange = 100f..1000f,
                steps = 8, // 10 dots total: 100, 200, …, 1000
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = wpmText,
                onValueChange = { wpmText = it.filter(Char::isDigit).take(4) },
                modifier = Modifier
                    .width(88.dp)
                    .onFocusChanged { if (!it.isFocused) commitText() },
                singleLine = true,
                label = { Text("Custom") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    commitText()
                    focusManager.clearFocus()
                }),
            )
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            steps = steps,
            interactionSource = interactionSource ?: remember { MutableInteractionSource() },
        )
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
