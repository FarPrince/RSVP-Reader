package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.farprince.rsvpreader.ui.theme.Corners
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlinx.coroutines.launch

/**
 * Page view: the whole document as paragraphs, in the reader font. The paragraph being read sits in a tinted
 * block with its current word marked; find steps through the matching paragraphs. Tapping a paragraph reads from
 * there ([onReadFrom] gets its character offset). Compose analog of `kde/qml/DocumentView.qml`.
 */
@Composable
fun PageView(
    sourceText: String,
    currentCharOffset: Int,
    fontFamily: FontFamily,
    onReadFrom: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paragraphs = remember(sourceText) {
        sourceText.split(Regex("\\r?\\n\\s*\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
    }
    val offsets = remember(sourceText, paragraphs) {
        val out = ArrayList<Int>(paragraphs.size)
        var cursor = 0
        for (p in paragraphs) {
            val found = sourceText.indexOf(p, cursor)
            val at = if (found >= 0) found else cursor
            out += at
            cursor = at + p.length
        }
        out
    }
    fun paragraphAt(offset: Int): Int {
        var lo = 0
        var hi = offsets.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (offsets[mid] <= offset) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
    val reading = paragraphAt(currentCharOffset)

    var query by remember { mutableStateOf("") }
    val hits = remember(query, paragraphs) {
        val q = query.trim().lowercase()
        if (q.length < 2) emptyList() else paragraphs.indices.filter { paragraphs[it].lowercase().contains(q) }
    }
    var cursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(hits) {
        cursor = if (hits.isEmpty()) -1 else hits.indexOfFirst { it >= reading }.let { if (it < 0) 0 else it }
        if (cursor >= 0) listState.animateScrollToItem(hits[cursor])
    }
    LaunchedEffect(sourceText) {
        if (paragraphs.isNotEmpty()) listState.scrollToItem((reading - 1).coerceAtLeast(0))
    }
    fun step(d: Int) {
        if (hits.isEmpty()) return
        cursor = ((cursor + d) % hits.size + hits.size) % hits.size
        scope.launch { listState.animateScrollToItem(hits[cursor]) }
    }
    val hitParagraph = if (cursor in hits.indices) hits[cursor] else -1

    Column(modifier = modifier) {
        TextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Find in this document") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.trim().length >= 2) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (hits.isEmpty()) "None" else "${cursor + 1}/${hits.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { step(-1) }, enabled = hits.isNotEmpty()) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                        }
                        IconButton(onClick = { step(1) }, enabled = hits.isNotEmpty()) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                        }
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { step(1) }),
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (paragraphs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nothing loaded") }
            return@Column
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(paragraphs, key = { i, _ -> i }) { i, paragraph ->
                val isHit = i == hitParagraph
                val isReading = i == reading
                val bg by animateColorAsState(
                    when {
                        isHit -> MaterialTheme.colorScheme.tertiaryContainer
                        isReading -> MaterialTheme.colorScheme.surfaceContainerHigh
                        else -> Color.Transparent
                    },
                    ExpressiveMotion.defaultEffectsSpec(), label = "para",
                )
                val markBg = if (isHit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primaryContainer
                val markFg = if (isHit) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimaryContainer
                val text = buildAnnotatedString {
                    val range: IntRange? = when {
                        isHit -> paragraph.lowercase().indexOf(query.trim().lowercase()).takeIf { it >= 0 }
                            ?.let { it until it + query.trim().length }
                        isReading -> {
                            val local = (currentCharOffset - offsets[i]).coerceIn(0, paragraph.length)
                            Regex("\\S+").find(paragraph, local)?.range
                        }
                        else -> null
                    }
                    if (range == null) {
                        append(paragraph)
                    } else {
                        append(paragraph.substring(0, range.first))
                        withStyle(SpanStyle(background = markBg, color = markFg)) { append(paragraph.substring(range)) }
                        append(paragraph.substring(range.last + 1))
                    }
                }
                Surface(
                    onClick = { onReadFrom(offsets[i]) },
                    shape = RoundedCornerShape(Corners.lgPlus),
                    color = bg,
                    contentColor = if (isHit) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text,
                        fontFamily = fontFamily,
                        fontSize = 18.sp,
                        lineHeight = 27.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}
