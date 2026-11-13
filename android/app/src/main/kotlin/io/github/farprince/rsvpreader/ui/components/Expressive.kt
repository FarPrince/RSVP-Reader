package io.github.farprince.rsvpreader.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.engine.ReadingSession
import io.github.farprince.rsvpreader.ui.theme.Corners
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlin.math.PI
import kotlin.math.sin

// Material 3 Expressive components that stable material3 1.4.0 doesn't expose (its ButtonGroup, wavy progress
// indicators, FloatingToolbar and FloatingActionButtonMenu are all still experimental/internal there). They follow
// the same specs as the KDE app's M3E module (kde/qml/M3E), so the two apps move and look alike.

/** Scales down while held and springs back: Expressive's press "squash". */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressed: Float = 0.9f): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val s by animateFloatAsState(if (isPressed) pressed else 1f, ExpressiveMotion.fastSpatialSpec(), label = "press")
    return this.scale(s)
}

// ── connected button group ──────────────────────────────────────────────────

/**
 * Connected button group: segments 2 dp apart, the outer ends round and the inner corners small; the selected
 * segment becomes a full pill (the corners morph with the fast spatial spring) and fills with primary.
 */
@Composable
fun <T> ConnectedButtonGroup(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    icon: ((T) -> ImageVector?)? = null,
    height: Dp = 40.dp,
    fill: Boolean = true,
    showLabel: Boolean = true,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, option ->
            val on = option == selected
            val outer = height / 2
            val inner = Corners.sm
            val start by animateDpAsState(if (on || i == 0) outer else inner, ExpressiveMotion.fastSpatialSpec(), label = "cbgStart")
            val end by animateDpAsState(if (on || i == options.lastIndex) outer else inner, ExpressiveMotion.fastSpatialSpec(), label = "cbgEnd")
            val bg by animateColorAsState(
                if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                ExpressiveMotion.defaultEffectsSpec(), label = "cbgBg",
            )
            val fg by animateColorAsState(
                if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                ExpressiveMotion.defaultEffectsSpec(), label = "cbgFg",
            )
            val interactions = remember { MutableInteractionSource() }
            Surface(
                onClick = { onSelect(option) },
                shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                color = bg,
                contentColor = fg,
                interactionSource = interactions,
                modifier = Modifier
                    .then(if (fill) Modifier.weight(1f) else Modifier.widthIn(min = height * 1.4f))
                    .height(height)
                    .semantics { this.selected = on; role = Role.RadioButton },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ic = icon?.invoke(option)
                    if (ic != null) {
                        Icon(ic, contentDescription = if (showLabel) null else label(option), modifier = Modifier.size(18.dp))
                        if (showLabel) Spacer(Modifier.width(6.dp))
                    }
                    if (showLabel) {
                        Text(label(option), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ── wavy progress ───────────────────────────────────────────────────────────

/**
 * Expressive progress: the played part is a travelling wave while [playing] and flattens when it stops; the
 * handle is a rounded bar with a gap either side; [ticks] (fractions) mark chapter starts under the track. With
 * [onSeek], dragging or tapping seeks (reported on release).
 */
@Composable
fun WavyProgress(
    progress: Float,
    playing: Boolean,
    modifier: Modifier = Modifier,
    ticks: List<Float> = emptyList(),
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
    tickColor: Color = MaterialTheme.colorScheme.outline,
    onSeek: ((Float) -> Unit)? = null,
    /** Whether the wave moves while [playing]; false draws a still wave (decoration, no frame loop). */
    travel: Boolean = playing,
) {
    val amp by animateFloatAsState(if (playing) 1f else 0f, ExpressiveMotion.slowEffectsSpec(), label = "waveAmp")
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, travel) {
        if (!playing || !travel) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) phase += (now - last) / 1_000_000_000f * 26f
                last = now
            }
        }
    }
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = (drag ?: progress).coerceIn(0f, 1f)

    val seekModifier = if (onSeek == null) Modifier else Modifier
        .pointerInput(onSeek) {
            detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) }
        }
        .pointerInput(onSeek) {
            detectHorizontalDragGestures(
                onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f) },
                onHorizontalDrag = { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) },
                onDragEnd = { drag?.let(onSeek); drag = null },
                onDragCancel = { drag = null },
            )
        }

    Canvas(modifier = modifier.height(32.dp).then(seekModifier)) {
        val stroke = 4.dp.toPx()
        val gap = 6.dp.toPx()
        val handleW = (if (drag != null) 2.5f else 4f).dp.toPx()
        val cy = size.height / 2f
        val hx = shown * (size.width - handleW) + handleW / 2f
        val playedEnd = (hx - handleW / 2f - gap).coerceAtLeast(0f)
        val waveLen = 34.dp.toPx()
        val amplitude = 3.dp.toPx() * amp

        if (playedEnd > stroke / 2) {
            clipRect(right = playedEnd + stroke) {
                if (amplitude < 0.3f) {
                    drawLine(color, Offset(stroke / 2, cy), Offset(playedEnd, cy), stroke, StrokeCap.Round)
                } else {
                    val path = Path()
                    val k = 2f * PI.toFloat() / waveLen
                    val shift = phase * density % waveLen
                    var x = stroke / 2
                    path.moveTo(x, cy + amplitude * sin(k * (x - shift)))
                    while (x < playedEnd) {
                        x = (x + 2f).coerceAtMost(playedEnd)
                        path.lineTo(x, cy + amplitude * sin(k * (x - shift)))
                    }
                    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
        val restStart = hx + handleW / 2f + gap
        if (restStart < size.width - stroke / 2) {
            drawLine(trackColor, Offset(restStart, cy), Offset(size.width - stroke / 2, cy), stroke, StrokeCap.Round)
        }
        drawRoundRect(
            color, Offset(hx - handleW / 2f, cy - 10.dp.toPx()), Size(handleW, 20.dp.toPx()),
            CornerRadius(handleW / 2f),
        )
        val tickTop = cy + 8.dp.toPx()
        for (t in ticks) {
            if (t <= 0f || t >= 1f) continue
            drawRoundRect(
                tickColor, Offset(t * size.width - 1.dp.toPx(), tickTop), Size(2.dp.toPx(), 6.dp.toPx()),
                CornerRadius(1.dp.toPx()),
            )
        }
    }
}

// ── play / pause ────────────────────────────────────────────────────────────

/** The signature Expressive media button: a circle while paused that morphs into a rounded square while playing. */
@Composable
fun PlayPauseButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        when {
            pressed -> size * 0.2f
            playing -> size * 0.3f
            else -> size / 2
        },
        ExpressiveMotion.fastSpatialSpec(), label = "playCorner",
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        interactionSource = interactions,
        modifier = modifier
            .size(size)
            .pressScale(interactions, 0.95f)
            .semantics { contentDescription = if (playing) "Pause" else "Play" },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (scaleIn(ExpressiveMotion.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(ExpressiveMotion.defaultEffectsSpec())) togetherWith
                        (scaleOut(ExpressiveMotion.fastSpatialSpec(), targetScale = 0.6f) + fadeOut(ExpressiveMotion.defaultEffectsSpec()))
                },
                label = "playIcon",
            ) { p ->
                Icon(if (p) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(size * 0.45f))
            }
        }
    }
}

// ── floating toolbar ────────────────────────────────────────────────────────

/** Material 3 Expressive floating toolbar: a raised pill holding a row of controls. */
@Composable
fun FloatingToolbar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        tonalElevation = 0.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

/** A round icon button that squashes when pressed; with [onLongClick], a long press does something else. */
@Composable
fun ExpressiveIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    size: Dp = 48.dp,
    tonal: Boolean = false,
    toggled: Boolean = false,
    tint: Color = Color.Unspecified,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (toggled) Corners.lg else if (pressed) Corners.md else size / 2,
        ExpressiveMotion.fastSpatialSpec(), label = "iconCorner",
    )
    val bg by animateColorAsState(
        if (toggled || tonal) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ExpressiveMotion.defaultEffectsSpec(), label = "iconBg",
    )
    val fg = when {
        tint != Color.Unspecified -> tint
        toggled || tonal -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val shape = RoundedCornerShape(corner)
    Surface(
        shape = shape,
        color = bg,
        contentColor = fg,
        modifier = modifier
            .size(size)
            .pressScale(interactions)
            .semantics { role = Role.Button; this.contentDescription = contentDescription }
            // Surface clips only its own content; the ripple comes from this modifier, outside it, so clip it to the
            // button's (morphing) shape here or the hover/press highlight is a square.
            .clip(shape)
            .then(
                Modifier.combinedClickable(
                    interactionSource = interactions,
                    indication = ripple(),
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            ),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null) }
    }
}

// ── connected list sections ─────────────────────────────────────────────────

/** Collects the rows of a [ListSection]; each gets the shape for its place in the group. */
class ListSectionScope {
    internal val rows = mutableListOf<@Composable (Shape) -> Unit>()
    fun row(visible: Boolean = true, content: @Composable (Shape) -> Unit) {
        if (visible) rows += content
    }
}

/** The shape of row [index] of [count] in a connected list: large outer corners, small inner ones. */
fun segmentShape(index: Int, count: Int): Shape {
    val top = if (index == 0) Corners.lgPlus else Corners.xs
    val bottom = if (index == count - 1) Corners.lgPlus else Corners.xs
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** A Material 3 Expressive list section: a title, then rows joined 2 dp apart. */
@Composable
fun ListSection(
    title: String?,
    modifier: Modifier = Modifier,
    trailingTitle: (@Composable () -> Unit)? = null,
    content: ListSectionScope.() -> Unit,
) {
    val scope = ListSectionScope().apply(content)
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                trailingTitle?.invoke()
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            scope.rows.forEachIndexed { i, row -> row(segmentShape(i, scope.rows.size)) }
        }
    }
}

/** One row of a [ListSection]: icon, title and supporting text, a trailing control, and an optional full-width [below]. */
@Composable
fun ListRow(
    shape: Shape,
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp).heightIn(min = 36.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(16.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    if (!subtitle.isNullOrEmpty()) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (trailing != null) {
                    Spacer(Modifier.width(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
                }
            }
            if (below != null) {
                Column(
                    modifier = Modifier.padding(top = 12.dp, start = if (icon != null) 40.dp else 0.dp),
                    content = below,
                )
            }
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) { body() }
    } else {
        Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) { body() }
    }
}

// ── FAB menu ────────────────────────────────────────────────────────────────

data class FabMenuItem(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * Expressive FAB menu: the FAB morphs (rounded square to circle, primary container to primary, + to ×) and the
 * items spring up above it as tonal pills, staggered.
 */
@Composable
fun FabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<FabMenuItem>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, item ->
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(ExpressiveMotion.defaultEffectsSpec()) +
                    slideInVertically(ExpressiveMotion.fastSpatialSpec()) { it / 2 * (items.size - i) } +
                    scaleIn(ExpressiveMotion.fastSpatialSpec(), initialScale = 0.7f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)),
                exit = fadeOut(ExpressiveMotion.fastEffectsSpec()) +
                    slideOutVertically(ExpressiveMotion.defaultSpatialSpec()) { it / 2 * (items.size - i) },
            ) {
                val interactions = remember { MutableInteractionSource() }
                Surface(
                    onClick = { onExpandedChange(false); item.onClick() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 3.dp,
                    interactionSource = interactions,
                    modifier = Modifier.height(56.dp).pressScale(interactions, 0.95f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(item.icon, contentDescription = null)
                        Text(item.label, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        val corner by animateDpAsState(if (expanded) 28.dp else Corners.lg, ExpressiveMotion.fastSpatialSpec(), label = "fabCorner")
        val bg by animateColorAsState(
            if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            ExpressiveMotion.defaultEffectsSpec(), label = "fabBg",
        )
        val fg by animateColorAsState(
            if (expanded) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
            ExpressiveMotion.defaultEffectsSpec(), label = "fabFg",
        )
        val rot by animateFloatAsState(if (expanded) 90f else 0f, ExpressiveMotion.fastSpatialSpec(), label = "fabRot")
        val interactions = remember { MutableInteractionSource() }
        Surface(
            onClick = { onExpandedChange(!expanded) },
            shape = RoundedCornerShape(corner),
            color = bg,
            contentColor = fg,
            shadowElevation = 6.dp,
            interactionSource = interactions,
            modifier = Modifier
                .size(if (expanded) 56.dp else 64.dp)
                .pressScale(interactions, 0.94f)
                .semantics { contentDescription = if (expanded) "Close menu" else "Add something to read" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (expanded) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.rotate(rot - if (expanded) 90f else 0f))
            }
        }
    }
}

// ── what a library row is ───────────────────────────────────────────────────

enum class SourceKind { BOOK, ARTICLE, TEXT }

/** A book (has a table of contents, or came from a file), a web article, or pasted text -- as the KDE app decides. */
fun ReadingSession.kind(): SourceKind {
    val src = sourceUrl.orEmpty().lowercase()
    return when {
        chaptersJson.length > 2 || src.endsWith(".epub") || src.endsWith(".docx") -> SourceKind.BOOK
        src.startsWith("http://") || src.startsWith("https://") -> SourceKind.ARTICLE
        src.startsWith("content:") || src.startsWith("file:") -> SourceKind.BOOK
        else -> SourceKind.TEXT
    }
}

/** The source's shape: a book is a rounded square, an article a circle, pasted text a soft pill. */
@Composable
fun KindTile(kind: SourceKind, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val (shape, bg, fg) = when (kind) {
        SourceKind.BOOK -> Triple(RoundedCornerShape(Corners.md), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        SourceKind.ARTICLE -> Triple(CircleShape, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        SourceKind.TEXT -> Triple(RoundedCornerShape(Corners.lgPlus), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
    }
    Surface(shape = shape, color = bg, contentColor = fg, modifier = modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(kindIcon(kind), contentDescription = null, modifier = Modifier.size(size * 0.5f))
        }
    }
}

fun kindIcon(kind: SourceKind): ImageVector = when (kind) {
    SourceKind.BOOK -> Icons.AutoMirrored.Filled.MenuBook
    SourceKind.ARTICLE -> Icons.AutoMirrored.Filled.Article
    SourceKind.TEXT -> Icons.AutoMirrored.Filled.Notes
}

/** A thick progress track with a gap before the rest, like the M3E slider, for cards and rows. */
@Composable
fun SegmentedProgress(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.secondaryContainer
    Canvas(modifier = modifier.height(height)) {
        val f = fraction.coerceIn(0f, 1f)
        val r = CornerRadius(size.height / 2)
        val gap = 3.dp.toPx()
        if (f > 0f) {
            val w = (size.width * f - if (f < 1f) gap else 0f).coerceAtLeast(size.height)
            drawRoundRect(primary, Offset.Zero, Size(w, size.height), r)
        }
        if (f < 1f) {
            val x = if (f > 0f) size.width * f + gap else 0f
            drawRoundRect(track, Offset(x, 0f), Size((size.width - x).coerceAtLeast(0f), size.height), r)
        }
    }
}

/** Content colour for icons drawn on the current surface. */
@Composable
fun contentColor(): Color = LocalContentColor.current
