package io.github.farprince.rsvpreader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spritz/Reedy-style reading guides drawn behind the flashed word: a horizontal
 * rule above and below the word, a short tick at the pivot column bridging the
 * gap, and a thin full-width progress bar below the lower rule. Purely
 * decorative — no input handling, so taps fall through to the play/pause area
 * beneath it. Compose analog of `kde/qml/FocusFrame.qml`.
 */
@Composable
fun FocusFrame(
    pivotColumnX: Float,
    wordCenterY: Float,
    wordHeightPx: Float,
    progress: Float,
    lineColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    ruleGapPadding: Dp = 16.dp,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val ruleColor = lineColor.copy(alpha = 0.45f)
        val trackColor = lineColor.copy(alpha = 0.20f)

        val gap = wordHeightPx + ruleGapPadding.toPx() * 2
        val topY = wordCenterY - gap / 2f
        val bottomY = wordCenterY + gap / 2f
        val tickLen = 12.dp.toPx()

        // Upper / lower rules.
        drawLine(ruleColor, Offset(0f, topY), Offset(size.width, topY), strokeWidth = 1.dp.toPx())
        drawLine(ruleColor, Offset(0f, bottomY), Offset(size.width, bottomY), strokeWidth = 1.dp.toPx())

        // Pivot tick: short inward stubs from each rule, leaving the word clear.
        drawLine(accentColor, Offset(pivotColumnX, topY), Offset(pivotColumnX, topY + tickLen), strokeWidth = 2.dp.toPx())
        drawLine(accentColor, Offset(pivotColumnX, bottomY - tickLen), Offset(pivotColumnX, bottomY), strokeWidth = 2.dp.toPx())

        // Progress bar directly below the lower rule (track + fill).
        val barY = bottomY + ruleGapPadding.toPx()
        val barHeight = 4.dp.toPx()
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, barY),
            size = androidx.compose.ui.geometry.Size(size.width, barHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight / 2f),
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(0f, barY),
            size = androidx.compose.ui.geometry.Size(size.width * progress.coerceIn(0f, 1f), barHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight / 2f),
        )
    }
}
