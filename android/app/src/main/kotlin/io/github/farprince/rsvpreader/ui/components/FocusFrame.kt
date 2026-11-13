package io.github.farprince.rsvpreader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spritz/Reedy-style reading guides drawn behind the flashed word: a rule above and below the word and a rounded
 * tick at the pivot column on each, in [accentColor]. Optionally a thin progress bar under the lower rule (the
 * Settings preview uses it; the reader has its own wavy progress). Purely decorative -- taps fall through. Compose
 * analog of `kde/qml/FocusFrame.qml`.
 */
@Composable
fun FocusFrame(
    pivotColumnX: Float,
    wordCenterY: Float,
    wordHeightPx: Float,
    lineColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    ruleGapPadding: Dp = 14.dp,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val gap = wordHeightPx + ruleGapPadding.toPx() * 2
        val topY = wordCenterY - gap / 2f
        val bottomY = wordCenterY + gap / 2f
        val rule = 2.dp.toPx()
        val tickW = 4.dp.toPx()
        val tickLen = 14.dp.toPx()

        drawRoundRect(lineColor, Offset(0f, topY), Size(size.width, rule), CornerRadius(rule / 2))
        drawRoundRect(lineColor, Offset(0f, bottomY - rule), Size(size.width, rule), CornerRadius(rule / 2))
        drawRoundRect(accentColor, Offset(pivotColumnX - tickW / 2, topY), Size(tickW, tickLen), CornerRadius(tickW / 2))
        drawRoundRect(accentColor, Offset(pivotColumnX - tickW / 2, bottomY - tickLen), Size(tickW, tickLen), CornerRadius(tickW / 2))

        if (progress != null) {
            val barY = bottomY + 16.dp.toPx()
            val h = 4.dp.toPx()
            val f = progress.coerceIn(0f, 1f)
            val gapPx = 3.dp.toPx()
            drawRoundRect(accentColor, Offset(0f, barY), Size((size.width * f - gapPx).coerceAtLeast(0f), h), CornerRadius(h / 2))
            val x = size.width * f + gapPx
            drawRoundRect(accentColor.copy(alpha = 0.24f), Offset(x, barY), Size((size.width - x).coerceAtLeast(0f), h), CornerRadius(h / 2))
        }
    }
}
