package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.farprince.rsvpreader.engine.AppTheme
import io.github.farprince.rsvpreader.engine.ReaderFontFamily
import io.github.farprince.rsvpreader.engine.RsvpSettings
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.ConnectedButtonGroup
import io.github.farprince.rsvpreader.ui.components.ExpressiveIconButton
import io.github.farprince.rsvpreader.ui.components.FocusFrame
import io.github.farprince.rsvpreader.ui.components.ListRow
import io.github.farprince.rsvpreader.ui.components.ListSection
import io.github.farprince.rsvpreader.ui.components.WordDisplay
import io.github.farprince.rsvpreader.ui.components.pressScale
import io.github.farprince.rsvpreader.ui.theme.BundledReaderFonts
import io.github.farprince.rsvpreader.ui.theme.Corners
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import io.github.farprince.rsvpreader.ui.theme.TabularNums
import io.github.farprince.rsvpreader.ui.theme.supportsDynamicColor
import kotlin.math.roundToInt

/**
 * Accent swatch presets, as 0xAARRGGBB -- the same list as the KDE app's Settings page (Sky blue, Cyan, Green,
 * Amber, Orange, Red, Pink, Violet, White). Their schemes are in ui/theme/M3Schemes.kt, generated by the KDE app's
 * scheme code, so a preset looks the same in both apps.
 */
private val AccentPresets: List<Pair<Long, String>> = listOf(
    0xFF3DAEE9L to "Sky blue",
    0xFF1ABC9CL to "Cyan",
    0xFF27AE60L to "Green",
    0xFFF5C211L to "Amber",
    0xFFE67E22L to "Orange",
    0xFFDA4453L to "Red",
    0xFFE64980L to "Pink",
    0xFF9B59B6L to "Violet",
    0xFFFFFFFFL to "White",
)

/**
 * Settings: a live preview pinned at the top, then connected list sections (Speed, Appearance, Reading, Position,
 * and Pauses, folded by default). While a position slider is dragged, the whole screen becomes the reading band.
 */
@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()

    // Each slider moves only its own `live*` copy while dragged and persists once, when the drag ends: persisting
    // (and re-tokenizing) on every tick made dragging lag, and a backlog of writes could land after the drag and
    // make the thumb jump.
    var liveWpm by rememberLive(settings.wordsPerMinute)
    var liveFontSizeSp by rememberLive(settings.fontSizeSp)
    var livePivotFraction by rememberLive(settings.pivotFraction)
    var liveReaderOffsetFraction by rememberLive(settings.readerOffsetFraction)
    var liveSentencePause by rememberLive(settings.sentenceEndPauseMultiplier)
    var liveCommaPause by rememberLive(settings.commaPauseMultiplier)
    var liveParagraphPause by rememberLive(settings.paragraphPauseMultiplier)
    var liveLongWordThreshold by rememberLive(settings.longWordThreshold)

    val pivotDrag = remember { MutableInteractionSource() }
    val verticalDrag = remember { MutableInteractionSource() }
    val draggingPivot by pivotDrag.collectIsDraggedAsState()
    val draggingVertical by verticalDrag.collectIsDraggedAsState()
    val pressingPivot by pivotDrag.collectIsPressedAsState()
    val pressingVertical by verticalDrag.collectIsPressedAsState()
    val positioning = draggingPivot || draggingVertical || pressingPivot || pressingVertical

    var pausesOpen by rememberSaveable { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var showWpmEntry by remember { mutableStateOf(false) }
    fun update(t: (RsvpSettings) -> RsvpSettings) = viewModel.updateSettings(t)

    val preview: @Composable (Modifier, Float) -> Unit = { modifier, scale ->
        ReaderPreview(
            fontSizeSp = (liveFontSizeSp * scale).roundToInt().coerceAtLeast(16),
            pivotFraction = livePivotFraction,
            readerOffsetFraction = liveReaderOffsetFraction,
            highlightOrp = settings.highlightOrp,
            anchorFirstLetter = settings.anchorFirstLetter,
            fontFamily = settings.fontFamily,
            readerTypeface = settings.readerTypeface,
            modifier = modifier,
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExpressiveIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))
            }

            // ── pinned live preview ──
            Surface(
                shape = RoundedCornerShape(Corners.xl),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Surface(shape = RoundedCornerShape(Corners.lgPlus), color = MaterialTheme.colorScheme.background) {
                        preview(Modifier.fillMaxWidth().height(120.dp), 0.75f)
                    }
                    Text(
                        "At $liveWpm wpm: an article in ${shortDuration(1200 * 60 / liveWpm)}, a novel in ${shortDuration(90000 * 60 / liveWpm)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                // ── Speed ──
                ListSection("Speed") {
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.Speed,
                            title = "Words per minute",
                            trailing = {
                                ExpressiveIconButton(Icons.Default.Remove, "Slower", {
                                    liveWpm = (liveWpm - 10).coerceIn(60, 1500); update { it.copy(wordsPerMinute = liveWpm) }
                                }, size = 36.dp, tonal = true)
                                Text(
                                    "$liveWpm",
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNums),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickableNoRipple { showWpmEntry = true },
                                )
                                ExpressiveIconButton(Icons.Default.Add, "Faster", {
                                    liveWpm = (liveWpm + 10).coerceIn(60, 1500); update { it.copy(wordsPerMinute = liveWpm) }
                                }, size = 36.dp, tonal = true)
                            },
                            below = {
                                Slider(
                                    value = liveWpm.coerceIn(100, 1000).toFloat(),
                                    onValueChange = { liveWpm = (it / 10).roundToInt() * 10 },
                                    onValueChangeFinished = { update { it.copy(wordsPerMinute = liveWpm) } },
                                    valueRange = 100f..1000f,
                                )
                                ConnectedButtonGroup(
                                    options = listOf(250, 300, 400, 500, 600),
                                    selected = liveWpm,
                                    onSelect = { v -> liveWpm = v; update { it.copy(wordsPerMinute = v) } },
                                    label = { it.toString() },
                                    height = 36.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.TextFields,
                            title = "Words per flash",
                            subtitle = "More than one reads in phrases",
                            below = {
                                ConnectedButtonGroup(
                                    options = (1..6).toList(),
                                    selected = settings.chunkSize,
                                    onSelect = { v -> update { it.copy(chunkSize = v) } },
                                    label = { it.toString() },
                                    height = 36.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                }

                // ── Appearance ──
                ListSection("Appearance") {
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.Contrast,
                            title = "Theme",
                            subtitle = if (settings.theme == AppTheme.BLACK) "True black, for OLED screens" else null,
                            below = {
                                ConnectedButtonGroup(
                                    options = listOf(AppTheme.SYSTEM, AppTheme.LIGHT, AppTheme.DARK, AppTheme.BLACK),
                                    selected = settings.theme,
                                    onSelect = { v -> update { it.copy(theme = v) } },
                                    label = { themeLabel(it) },
                                    icon = { themeIcon(it) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                    row(visible = supportsDynamicColor) { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.Palette,
                            title = "Colours from your wallpaper",
                            subtitle = "Material You",
                            onClick = { update { it.copy(accentArgb = if (it.accentArgb == 0L) AccentPresets.first().first else 0L) } },
                            trailing = {
                                Switch(
                                    checked = settings.accentArgb == 0L,
                                    onCheckedChange = { on -> update { it.copy(accentArgb = if (on) 0L else AccentPresets.first().first) } },
                                    thumbContent = if (settings.accentArgb == 0L) {
                                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                                    } else null,
                                )
                            },
                        )
                    }
                    row(visible = !supportsDynamicColor || settings.accentArgb != 0L) { shape ->
                        ListRow(
                            shape = shape,
                            title = "Accent colour",
                            icon = if (supportsDynamicColor) null else Icons.Default.Palette,
                            below = {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AccentPresets.forEach { (argb, name) ->
                                        Swatch(
                                            color = Color(argb),
                                            name = name,
                                            selected = settings.accentArgb == argb,
                                            onClick = { update { it.copy(accentArgb = argb) } },
                                        )
                                    }
                                }
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.FontDownload,
                            title = "Reader font",
                            below = {
                                val keys = listOf("") + BundledReaderFonts.ALL
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    keys.forEach { key ->
                                        FontChip(
                                            label = if (key.isEmpty()) "Default" else BundledReaderFonts.displayName(key).substringBefore(' '),
                                            family = BundledReaderFonts.fontFamilyFor(key) ?: genericFontFamily(settings.fontFamily),
                                            selected = settings.readerTypeface == key,
                                            onClick = { update { it.copy(readerTypeface = key) } },
                                        )
                                    }
                                }
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.AutoMirrored.Filled.Notes,
                            title = "Fallback family",
                            subtitle = "For the Default reader font",
                            below = {
                                ConnectedButtonGroup(
                                    options = ReaderFontFamily.entries.toList(),
                                    selected = settings.fontFamily,
                                    onSelect = { v -> update { it.copy(fontFamily = v) } },
                                    label = { genericFontFamilyLabel(it) },
                                    height = 36.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.FormatSize,
                            title = "Font size",
                            trailing = { ValueText("${liveFontSizeSp} sp") },
                            below = {
                                Slider(
                                    value = liveFontSizeSp.toFloat(),
                                    onValueChange = { liveFontSizeSp = it.roundToInt() },
                                    onValueChangeFinished = { update { it.copy(fontSizeSp = liveFontSizeSp) } },
                                    valueRange = 24f..72f,
                                )
                            },
                        )
                    }
                }

                // ── Reading ──
                ListSection("Reading") {
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.AutoStories,
                            title = "Highlight the fixed letter",
                            onClick = { update { it.copy(highlightOrp = !it.highlightOrp) } },
                            trailing = {
                                Switch(
                                    checked = settings.highlightOrp,
                                    onCheckedChange = { on -> update { it.copy(highlightOrp = on) } },
                                )
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.Tune,
                            title = "Hold in place",
                            below = {
                                ConnectedButtonGroup(
                                    options = listOf(false, true),
                                    selected = settings.anchorFirstLetter,
                                    onSelect = { v -> update { it.copy(anchorFirstLetter = v) } },
                                    label = { if (it) "First letter" else "Pivot (ORP)" },
                                    height = 36.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            icon = Icons.Default.Headphones,
                            title = "Read aloud",
                            subtitle = "Speak the text while it flashes, at your speed",
                            onClick = { update { it.copy(readAloud = !it.readAloud) } },
                            trailing = {
                                Switch(checked = settings.readAloud, onCheckedChange = { on -> update { it.copy(readAloud = on) } })
                            },
                        )
                    }
                }

                // ── Position ──
                ListSection("Position") {
                    row { shape ->
                        ListRow(
                            shape = shape,
                            title = "Horizontal",
                            subtitle = "Hold the slider to see it full size",
                            trailing = { ValueText("${(livePivotFraction * 100).roundToInt()}%") },
                            below = {
                                Slider(
                                    value = livePivotFraction.toFloat(),
                                    onValueChange = { livePivotFraction = it.toDouble().coerceIn(0.15, 0.6) },
                                    onValueChangeFinished = { update { it.copy(pivotFraction = livePivotFraction) } },
                                    valueRange = 0.15f..0.6f,
                                    interactionSource = pivotDrag,
                                )
                            },
                        )
                    }
                    row { shape ->
                        ListRow(
                            shape = shape,
                            title = "Vertical",
                            trailing = { ValueText("${(liveReaderOffsetFraction * 100).roundToInt()}%") },
                            below = {
                                Slider(
                                    value = liveReaderOffsetFraction.toFloat(),
                                    onValueChange = { liveReaderOffsetFraction = it.toDouble().coerceIn(-0.4, 0.4) },
                                    onValueChangeFinished = { update { it.copy(readerOffsetFraction = liveReaderOffsetFraction) } },
                                    valueRange = -0.4f..0.4f,
                                    interactionSource = verticalDrag,
                                )
                            },
                        )
                    }
                }

                // ── Pauses (folded) ──
                ListSection(
                    "Pauses",
                    trailingTitle = {
                        val rot by animateFloatAsState(if (pausesOpen) 180f else 0f, ExpressiveMotion.fastSpatialSpec(), label = "pausesChevron")
                        ExpressiveIconButton(
                            Icons.Default.ExpandMore,
                            if (pausesOpen) "Hide pauses" else "Show pauses",
                            { pausesOpen = !pausesOpen },
                            size = 40.dp,
                            modifier = Modifier.rotate(rot),
                        )
                    },
                ) {
                    row(visible = !pausesOpen) { shape ->
                        ListRow(
                            shape = shape,
                            title = "Sentence ×${"%.1f".format(liveSentencePause)} · comma ×${"%.1f".format(liveCommaPause)} · paragraph ×${"%.1f".format(liveParagraphPause)}",
                            subtitle = "Words of $liveLongWordThreshold+ letters stay up longer",
                            onClick = { pausesOpen = true },
                        )
                    }
                    row(visible = pausesOpen) { shape ->
                        PauseRow(shape, "At a sentence end", liveSentencePause, 1f..5f, { liveSentencePause = it }) {
                            update { it.copy(sentenceEndPauseMultiplier = liveSentencePause) }
                        }
                    }
                    row(visible = pausesOpen) { shape ->
                        PauseRow(shape, "At a comma", liveCommaPause, 1f..3f, { liveCommaPause = it }) {
                            update { it.copy(commaPauseMultiplier = liveCommaPause) }
                        }
                    }
                    row(visible = pausesOpen) { shape ->
                        PauseRow(shape, "Between paragraphs", liveParagraphPause, 1f..6f, { liveParagraphPause = it }) {
                            update { it.copy(paragraphPauseMultiplier = liveParagraphPause) }
                        }
                    }
                    row(visible = pausesOpen) { shape ->
                        ListRow(
                            shape = shape,
                            title = "Slow down for long words",
                            trailing = { ValueText("$liveLongWordThreshold letters") },
                            below = {
                                Slider(
                                    value = liveLongWordThreshold.toFloat(),
                                    onValueChange = { liveLongWordThreshold = it.roundToInt() },
                                    onValueChangeFinished = { update { it.copy(longWordThreshold = liveLongWordThreshold) } },
                                    valueRange = 4f..12f,
                                    steps = 7,
                                )
                            },
                        )
                    }
                }

                // ── Reset ──
                val resetInteractions = remember { MutableInteractionSource() }
                Surface(
                    onClick = { showReset = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    interactionSource = resetInteractions,
                    modifier = Modifier.fillMaxWidth().height(56.dp).pressScale(resetInteractions, 0.97f),
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Reset to defaults", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // While a position slider is held: the reading band at full size.
        AnimatedVisibility(
            visible = positioning,
            enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()),
            exit = fadeOut(ExpressiveMotion.defaultEffectsSpec()),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    // the reader's band: 16 dp sides, its top bar above and progress + toolbar below
                    .padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 140.dp),
            ) {
                preview(Modifier.fillMaxSize(), 1f)
            }
        }
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            icon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
            title = { Text("Reset to defaults?") },
            text = { Text("Speed, appearance, position and pauses go back to how they were. Your library stays.") },
            confirmButton = {
                TextButton(onClick = { showReset = false; update { RsvpSettings() } }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } },
            shape = RoundedCornerShape(Corners.xl),
        )
    }
    if (showWpmEntry) {
        var text by remember { mutableStateOf(liveWpm.toString()) }
        val value = text.toIntOrNull()
        val valid = value != null && value in 60..1500
        AlertDialog(
            onDismissRequest = { showWpmEntry = false },
            title = { Text("Words per minute") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(4) },
                    singleLine = true,
                    isError = !valid,
                    supportingText = { Text("60 to 1500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    showWpmEntry = false
                    liveWpm = value!!
                    update { it.copy(wordsPerMinute = value) }
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showWpmEntry = false }) { Text("Cancel") } },
            shape = RoundedCornerShape(Corners.xl),
        )
    }
}

@Composable
private fun PauseRow(
    shape: androidx.compose.ui.graphics.Shape,
    title: String,
    value: Double,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Double) -> Unit,
    onCommit: () -> Unit,
) {
    ListRow(
        shape = shape,
        title = title,
        trailing = { ValueText("×${"%.1f".format(value)}") },
        below = {
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange((it * 10).roundToInt() / 10.0) },
                onValueChangeFinished = onCommit,
                valueRange = range,
            )
        },
    )
}

@Composable
private fun ValueText(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium.merge(TabularNums), color = MaterialTheme.colorScheme.primary)
}

/** An accent swatch: a circle that becomes a rounded square with a check when chosen. */
@Composable
private fun Swatch(color: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    val size by animateDpAsState(if (selected) 48.dp else 40.dp, ExpressiveMotion.fastSpatialSpec(), label = "swatchSize")
    val corner by animateDpAsState(if (selected) Corners.md else 24.dp, ExpressiveMotion.fastSpatialSpec(), label = "swatchCorner")
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(corner),
            color = color,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(size).semanticsLabel(name, selected),
        ) {
            if (selected) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = if (color.luminance() > 0.6f) Color(0xFF202020) else Color.White)
                }
            }
        }
    }
}

/** A font choice, its label set in the font itself; the chosen one is a filled pill. */
@Composable
private fun FontChip(label: String, family: FontFamily, selected: Boolean, onClick: () -> Unit) {
    val corner by animateDpAsState(if (selected) 24.dp else Corners.md, ExpressiveMotion.fastSpatialSpec(), label = "fontCorner")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 18.dp)) {
            Text(label, fontFamily = family, fontSize = 17.sp)
        }
    }
}

private fun Modifier.semanticsLabel(name: String, selected: Boolean): Modifier =
    this.then(
        Modifier.semantics {
            contentDescription = name
            this.selected = selected
        },
    )

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        ),
    )

/**
 * A `MutableState` that mirrors [value] whenever it changes from outside (a DataStore write landing, a reset) but
 * otherwise updates locally and at once -- every slider here uses it so dragging never waits on persistence.
 */
@Composable
private fun <T> rememberLive(value: T): MutableState<T> = remember(value) { mutableStateOf(value) }

private fun themeLabel(theme: AppTheme): String = when (theme) {
    AppTheme.SYSTEM -> "Auto"
    AppTheme.LIGHT -> "Light"
    AppTheme.DARK -> "Dark"
    AppTheme.BLACK -> "Black"
}

private fun themeIcon(theme: AppTheme) = when (theme) {
    AppTheme.SYSTEM -> Icons.Default.BrightnessAuto
    AppTheme.LIGHT -> Icons.Default.LightMode
    AppTheme.DARK -> Icons.Default.DarkMode
    AppTheme.BLACK -> Icons.Default.Contrast
}

private fun genericFontFamily(font: ReaderFontFamily): FontFamily = when (font) {
    ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
    ReaderFontFamily.SERIF -> FontFamily.Serif
    ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
}

private fun genericFontFamilyLabel(font: ReaderFontFamily): String = when (font) {
    ReaderFontFamily.SANS_SERIF -> "Sans"
    ReaderFontFamily.SERIF -> "Serif"
    ReaderFontFamily.MONOSPACE -> "Mono"
}

/** "4 min", "1 h 12 min", "5 h": the short form for estimates. */
private fun shortDuration(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    if (s < 60) return "$s s"
    val m = (s + 30) / 60
    if (m < 60) return "$m min"
    return if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min"
}

/**
 * The reading band in miniature (or full size), laid out like the reader's: a static "Reading" with the pivot on
 * the configured column and the vertical offset applied.
 */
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
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier = modifier.onSizeChanged { size = it }) {
        val h = size.height.toFloat()
        val w = size.width.toFloat()
        val pivotColumnX = w * pivotFraction.toFloat()
        val wordHeightPx = with(density) { fontSizeSp.sp.toPx() } * 1.3f
        val margin = with(density) { 24.dp.toPx() }
        val rawCenterY = h / 2f + h * readerOffsetFraction.toFloat()
        val lo = wordHeightPx / 2f + margin
        val hi = h - wordHeightPx / 2f - margin
        val wordCenterY = if (hi > lo) rawCenterY.coerceIn(lo, hi) else h / 2f
        if (size != IntSize.Zero) {
            FocusFrame(
                pivotColumnX = pivotColumnX,
                wordCenterY = wordCenterY,
                wordHeightPx = wordHeightPx,
                lineColor = MaterialTheme.colorScheme.outlineVariant,
                accentColor = MaterialTheme.colorScheme.primary,
            )
        }
        WordDisplay(
            text = "Reading",
            orpIndex = 2, // RsvpTokenizer.computeOrpIndex("Reading") -- static, no engine needed
            highlightOrp = highlightOrp,
            anchorFirstLetter = anchorFirstLetter,
            fontFamily = fontFamily,
            fontSizeSp = fontSizeSp,
            pivotColumnX = pivotColumnX,
            trailingText = "at speed",
            readerTypeface = readerTypeface,
            modifier = Modifier.offset { IntOffset(0, (wordCenterY - h / 2f).roundToInt()) },
        )
    }
}
