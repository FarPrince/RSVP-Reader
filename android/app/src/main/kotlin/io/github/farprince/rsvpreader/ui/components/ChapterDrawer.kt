package io.github.farprince.rsvpreader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.engine.Chapter
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlin.math.roundToInt

/** One row of the two-level chapter tree built by [buildChapterTree]. */
internal data class ChapterNode(
    val title: String,
    val startWord: Int,
    /** Index into the original flat `chapters` list (what [RsvpEngine.currentChapter] reports). */
    val chapterIndex: Int,
    /** 0 = top level (or a "Part"), 1 = nested under the preceding "Part". */
    val depth: Int,
    val isParent: Boolean,
    /** Index into the returned node list of this node's parent, or -1. */
    val parentIndex: Int,
)

private val PART_RE = Regex("^(part|book)\\b", RegexOption.IGNORE_CASE)
private val CHILD_RE = Regex("^(\\d+[.:)]|chapter\\b)", RegexOption.IGNORE_CASE)

/**
 * Groups a flat chapter list into two levels: a "Part"/"Book" entry becomes an
 * expandable section whose numbered/"Chapter"-labelled children nest under it;
 * everything else (front and back matter) stays at the top level. A "Part"
 * with nothing under it demotes back to a leaf. Direct port of the grouping in
 * `kde/qml/ChapterDrawer.qml`.
 */
internal fun buildChapterTree(chapters: List<Chapter>): List<ChapterNode> {
    val nodes = ArrayList<ChapterNode>()
    var curParent = -1
    chapters.forEachIndexed { i, chapter ->
        val title = chapter.title.trim().ifEmpty { "Chapter ${i + 1}" }
        when {
            PART_RE.containsMatchIn(title) -> {
                curParent = nodes.size
                nodes += ChapterNode(title, chapter.startWord, i, depth = 0, isParent = true, parentIndex = -1)
            }
            curParent >= 0 && CHILD_RE.containsMatchIn(title) -> {
                nodes += ChapterNode(title, chapter.startWord, i, depth = 1, isParent = false, parentIndex = curParent)
            }
            else -> {
                curParent = -1 // out of the part -- back matter etc.
                nodes += ChapterNode(title, chapter.startWord, i, depth = 0, isParent = false, parentIndex = -1)
            }
        }
    }
    return nodes.mapIndexed { idx, node ->
        if (node.isParent && nodes.none { it.parentIndex == idx }) node.copy(isParent = false) else node
    }
}

/**
 * A collapsible table-of-contents screen built from [chapters]. Tapping a leaf
 * calls [onSelectChapter] with its index into the original flat chapter list.
 * Android analog of `kde/qml/ChapterDrawer.qml`, rendered as its own screen
 * (matching how Settings is its own destination here) rather than an overlay
 * drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterDrawer(
    chapters: List<Chapter>,
    currentChapterIndex: Int,
    totalWords: Int,
    onBack: () -> Unit,
    onSelectChapter: (Int) -> Unit,
) {
    val nodes = remember(chapters) { buildChapterTree(chapters) }
    var expanded by remember(chapters) {
        mutableStateOf(nodes.withIndex().filter { it.value.isParent }.map { it.index }.toSet())
    }
    val visible = remember(nodes, expanded) {
        nodes.withIndex().filter { (_, n) -> n.depth == 0 || n.parentIndex in expanded }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Contents") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (chapters.isNotEmpty()) {
                        Text(
                            "${chapters.size} entries",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (chapters.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("This document has no table of contents.")
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                items(visible, key = { it.index }) { (idx, node) ->
                    ChapterRow(
                        node = node,
                        isExpanded = idx in expanded,
                        isCurrent = node.chapterIndex == currentChapterIndex,
                        percent = if (totalWords > 0) (100.0 * node.startWord / totalWords).roundToInt() else null,
                        onClick = {
                            if (node.isParent) {
                                expanded = if (idx in expanded) expanded - idx else expanded + idx
                            } else {
                                onSelectChapter(node.chapterIndex)
                            }
                        },
                        modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.defaultSpatialSpec()),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterRow(
    node: ChapterNode,
    isExpanded: Boolean,
    isCurrent: Boolean,
    percent: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width((node.depth * 20).dp))
        if (node.isParent) {
            // One glyph rotated 90° when expanded, instead of swapping to a
            // different icon -- a smooth turn reads as "this section opened"
            // more clearly than an instant icon replacement.
            val rotation by animateFloatAsState(
                targetValue = if (isExpanded) 90f else 0f,
                animationSpec = ExpressiveMotion.defaultSpatialSpec(),
                label = "chevronRotation",
            )
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp).rotate(rotation),
            )
        } else {
            Spacer(Modifier.size(20.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            node.title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (node.isParent || isCurrent) FontWeight.Bold else FontWeight.Normal,
        )
        if (percent != null) {
            Text(
                "$percent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
