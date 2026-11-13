package io.github.farprince.rsvpreader.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.engine.Chapter
import io.github.farprince.rsvpreader.ui.theme.Corners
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
 * Groups a flat chapter list into two levels: a "Part"/"Book" entry becomes an expandable section whose
 * numbered/"Chapter"-labelled children nest under it; everything else (front and back matter) stays at the top
 * level. A "Part" with nothing under it demotes back to a leaf. Same grouping as `kde/qml/ContentsPanel.qml`.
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
 * The table of contents as a modal bottom sheet: a summary line, a jump field that filters chapters, and the
 * two-level tree, the part holding the current chapter unfolded. The current chapter is a filled pill; chapters
 * already passed read "Read". Tapping a chapter calls [onSelectChapter] with its index into [chapters].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentsSheet(
    chapters: List<Chapter>,
    currentChapterIndex: Int,
    totalWords: Int,
    progress: Float,
    remainingLabel: String,
    onSelectChapter: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val nodes = remember(chapters) { buildChapterTree(chapters) }
    var expanded by remember(chapters) {
        val cur = nodes.firstOrNull { it.chapterIndex == currentChapterIndex }
        mutableStateOf(
            buildSet {
                if (cur != null && cur.parentIndex >= 0) add(cur.parentIndex)
                if (cur != null && cur.isParent) add(nodes.indexOf(cur))
            },
        )
    }
    var query by remember { mutableStateOf("") }
    val shown = remember(nodes, expanded, query) {
        val q = query.trim().lowercase()
        nodes.withIndex().filter { (_, n) ->
            if (q.isNotEmpty()) !n.isParent && n.title.lowercase().contains(q)
            else n.depth == 0 || n.parentIndex in expanded
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        val at = shown.indexOfFirst { it.value.chapterIndex == currentChapterIndex }
        if (at > 2) listState.scrollToItem(at - 2)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = Corners.xl, topEnd = Corners.xl),
    ) {
        Column(modifier = Modifier.fillMaxHeight(0.85f)) {
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Text("Contents", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${chapters.size} chapters · ${(progress * 100).roundToInt()}% read · $remainingLabel left",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Jump to a chapter") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(shown, key = { it.index }) { (nodeIndex, node) ->
                    ContentsRow(
                        node = node,
                        current = !node.isParent && node.chapterIndex == currentChapterIndex,
                        passed = !node.isParent && node.chapterIndex < currentChapterIndex,
                        open = nodeIndex in expanded,
                        percent = if (totalWords > 0) (100f * node.startWord / totalWords).roundToInt() else null,
                        modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.defaultSpatialSpec()),
                        onClick = {
                            if (node.isParent) {
                                expanded = if (nodeIndex in expanded) expanded - nodeIndex else expanded + nodeIndex
                            } else {
                                onSelectChapter(node.chapterIndex)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContentsRow(
    node: ChapterNode,
    current: Boolean,
    passed: Boolean,
    open: Boolean,
    percent: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val corner by animateDpAsState(if (current) 28.dp else Corners.md, ExpressiveMotion.fastSpatialSpec(), label = "rowCorner")
    val bg by animateColorAsState(
        if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ExpressiveMotion.defaultEffectsSpec(), label = "rowBg",
    )
    val fg = when {
        current -> MaterialTheme.colorScheme.onSecondaryContainer
        passed -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    val chevron by animateFloatAsState(if (open) 90f else 0f, ExpressiveMotion.fastSpatialSpec(), label = "chevron")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (node.depth > 0 && !current) 20.dp else 0.dp)
            .heightIn(min = 56.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = if (node.depth > 0) 16.dp else 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                node.isParent -> Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(22.dp).rotate(chevron))
                current -> Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(20.dp))
                else -> Spacer(Modifier.width(if (node.depth > 0) 0.dp else 22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                node.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (node.isParent || current) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.padding(start = 8.dp)) {
                Text(
                    when {
                        passed -> "Read"
                        percent != null -> "$percent%"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (current) fg else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
