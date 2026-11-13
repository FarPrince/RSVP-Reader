package io.github.farprince.rsvpreader.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.farprince.rsvpreader.engine.ReaderFontFamily
import io.github.farprince.rsvpreader.ui.theme.BundledReaderFonts
import kotlin.math.roundToInt

/**
 * The single flashed word/chunk with its ORP pivot letter held at a fixed screen
 * column ([pivotColumnX], in px within this component) so the eye never chases it,
 * plus a dimmed preview of the words that follow to the end of the sentence.
 * Compose analog of `kde/qml/WordDisplay.qml`.
 */
@Composable
fun WordDisplay(
    text: String,
    orpIndex: Int,
    highlightOrp: Boolean,
    anchorFirstLetter: Boolean,
    fontFamily: ReaderFontFamily,
    fontSizeSp: Int,
    pivotColumnX: Float,
    trailingText: String,
    modifier: Modifier = Modifier,
    readerTypeface: String = "",
) {
    // A specific bundled family (readerTypeface) wins over the generic fallback.
    val family = BundledReaderFonts.fontFamilyFor(readerTypeface) ?: when (fontFamily) {
        ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val pivotColor = MaterialTheme.colorScheme.primary
    val trailingColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val style: TextStyle = LocalTextStyle.current.merge(
        TextStyle(fontFamily = family, fontSize = fontSizeSp.sp),
    )

    val clampedOrpIndex = orpIndex.coerceIn(0, (text.length - 1).coerceAtLeast(0))
    // The letter actually pinned to the column and highlighted: the ORP pivot,
    // or always the first letter when anchorFirstLetter is on.
    val anchorIndex = if (anchorFirstLetter) 0 else clampedOrpIndex

    // Measure the *plain* substrings (not the highlighted markup) so the bold
    // pivot span can't distort the widths used to place the fixed column.
    val measurer = rememberTextMeasurer()
    val preText = if (text.isEmpty()) "" else text.substring(0, anchorIndex)
    val pivotText = if (text.isEmpty()) "" else text[anchorIndex].toString()
    val preWidth = if (preText.isEmpty()) 0 else measurer.measure(preText, style).size.width
    val pivotWidth = if (pivotText.isEmpty()) 0 else measurer.measure(pivotText, style).size.width

    // Left edge of the chunk so the pivot glyph's centre sits on pivotColumnX.
    // Can go negative for a chunk wider than the band — the left tail then clips.
    val offsetX = (pivotColumnX - preWidth - pivotWidth / 2f).roundToInt()

    val annotated = buildAnnotatedString {
        text.forEachIndexed { index, char ->
            if (highlightOrp && text.isNotEmpty() && index == anchorIndex) {
                withStyle(SpanStyle(color = pivotColor, fontWeight = FontWeight.Bold)) { append(char) }
            } else {
                append(char)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(offsetX, 0) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = annotated, style = style, color = MaterialTheme.colorScheme.onSurface, softWrap = false, maxLines = 1)
            if (trailingText.isNotEmpty()) {
                Text(
                    text = trailingText,
                    style = style,
                    color = trailingColor,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
