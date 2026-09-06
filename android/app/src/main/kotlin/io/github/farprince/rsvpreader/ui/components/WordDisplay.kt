package io.github.farprince.rsvpreader.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import io.github.farprince.rsvpreader.engine.ReaderFontFamily

/** The single flashed word/chunk, with its ORP pivot letter highlighted. */
@Composable
fun WordDisplay(
    text: String,
    orpIndex: Int,
    highlightOrp: Boolean,
    fontFamily: ReaderFontFamily,
    fontSizeSp: Int,
    modifier: Modifier = Modifier,
) {
    val family = when (fontFamily) {
        ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val pivotColor = MaterialTheme.colorScheme.primary
    val clampedOrpIndex = orpIndex.coerceIn(0, (text.length - 1).coerceAtLeast(0))

    val annotated = buildAnnotatedString {
        text.forEachIndexed { index, char ->
            if (highlightOrp && text.isNotEmpty() && index == clampedOrpIndex) {
                withStyle(SpanStyle(color = pivotColor, fontWeight = FontWeight.Bold)) { append(char) }
            } else {
                append(char)
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text = annotated, fontFamily = family, fontSize = fontSizeSp.sp)
    }
}
