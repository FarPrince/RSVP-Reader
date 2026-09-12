package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlinx.coroutines.launch

/**
 * The whole loaded document as scrollable paragraphs. Tapping one seeks the
 * reader there; the search field jumps to the next matching paragraph. All
 * position mapping goes through [MainViewModel.seekToCharOffset] /
 * [MainViewModel.seekToChapter] -- this screen only ever works in character
 * offsets against [io.github.farprince.rsvpreader.engine.RsvpEngine.sourceText].
 * Android analog of `kde/qml/DocumentView.qml`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentView(
    viewModel: MainViewModel,
    onOpenReader: () -> Unit,
    onOpenChapters: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsState()

    val paragraphs = remember(ui.sourceText) {
        ui.sourceText.split(Regex("\\r?\\n\\s*\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
    }
    val offsets = remember(ui.sourceText, paragraphs) {
        val out = ArrayList<Int>(paragraphs.size)
        var cursor = 0
        for (p in paragraphs) {
            val found = ui.sourceText.indexOf(p, cursor)
            val at = if (found >= 0) found else cursor
            out += at
            cursor = at + p.length
        }
        out
    }

    var query by remember { mutableStateOf("") }
    var hitIndex by remember { mutableStateOf(-1) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun paragraphAt(offset: Int): Int {
        var target = 0
        for (i in offsets.indices) {
            if (offsets[i] <= offset) target = i else break
        }
        return target
    }

    fun findNext() {
        val q = query.trim().lowercase()
        if (q.isEmpty() || paragraphs.isEmpty()) return
        val n = paragraphs.size
        for (k in 1..n) {
            val i = ((hitIndex + k) % n + n) % n
            if (paragraphs[i].lowercase().contains(q)) {
                hitIndex = i
                scope.launch { listState.animateScrollToItem(i) }
                return
            }
        }
    }

    // On open, jump to and highlight wherever the RSVP reader currently is.
    LaunchedEffect(ui.sourceText) {
        if (paragraphs.isNotEmpty()) {
            val i = paragraphAt(ui.currentCharOffset)
            hitIndex = i
            listState.scrollToItem(i.coerceIn(0, paragraphs.lastIndex))
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Normal view") },
                    navigationIcon = {
                        IconButton(onClick = onOpenReader) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenReader) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume reading")
                        }
                        if (ui.chapters.isNotEmpty()) {
                            IconButton(onClick = onOpenChapters) {
                                Icon(Icons.Default.TableChart, contentDescription = "Chapters")
                            }
                        }
                    },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Find in document…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { findNext() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        },
    ) { padding ->
        if (paragraphs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Nothing loaded")
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp),
            ) {
                itemsIndexed(paragraphs, key = { index, _ -> index }) { index, paragraph ->
                    val highlighted = index == hitIndex
                    val backgroundColor by animateColorAsState(
                        targetValue = if (highlighted) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        animationSpec = ExpressiveMotion.defaultEffectsSpec(),
                        label = "paragraphHighlight",
                    )
                    Text(
                        text = paragraph,
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .animateItem(placementSpec = ExpressiveMotion.defaultSpatialSpec())
                            .background(backgroundColor, RoundedCornerShape(8.dp))
                            .clickable {
                                viewModel.seekToCharOffset(offsets[index])
                                onOpenReader()
                            }
                            .padding(12.dp),
                    )
                }
            }
        }
    }
}
