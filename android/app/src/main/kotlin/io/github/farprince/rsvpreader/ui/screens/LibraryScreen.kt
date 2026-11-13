package io.github.farprince.rsvpreader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.combinedClickable
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.engine.ReadingSession
import io.github.farprince.rsvpreader.engine.ResumeEstimate
import io.github.farprince.rsvpreader.engine.chaptersFromJson
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.ExpressiveIconButton
import io.github.farprince.rsvpreader.ui.components.FabMenu
import io.github.farprince.rsvpreader.ui.components.FabMenuItem
import io.github.farprince.rsvpreader.ui.components.KindTile
import io.github.farprince.rsvpreader.ui.components.SegmentedProgress
import io.github.farprince.rsvpreader.ui.components.SourceKind
import io.github.farprince.rsvpreader.ui.components.WavyProgress
import io.github.farprince.rsvpreader.ui.components.kind
import io.github.farprince.rsvpreader.ui.components.segmentShape
import io.github.farprince.rsvpreader.ui.theme.Corners
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class Filter(val label: String, val kind: SourceKind?) {
    ALL("All", null), BOOKS("Books", SourceKind.BOOK), ARTICLES("Articles", SourceKind.ARTICLE), TEXT("Text", SourceKind.TEXT)
}

/**
 * The library: a large title, a "Continue reading" card for the last thing read, filter chips and a connected list
 * of everything else. A row swipes away (or its ⋮ menu removes it), with Undo. The FAB opens a menu: read a link, paste text, open a
 * file.
 */
@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenReader: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val sessions by viewModel.library.collectAsState()
    val estimates by viewModel.libraryEstimates.collectAsState()
    val ui by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var fabOpen by remember { mutableStateOf(false) }
    var inputSheet by remember { mutableStateOf<String?>(null) } // "link" | "text"
    // Batch selection, as in the KDE app: the header's Select button or a long-press starts it; taps then toggle.
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    fun endSelecting() { selecting = false; selectedIds = emptyList() }
    fun toggle(id: Long) { selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id }
    fun startSelecting(id: Long) { selecting = true; if (id !in selectedIds) selectedIds = selectedIds + id }
    BackHandler(enabled = selecting) { endSelecting() }

    // A failed share/URL ingest never leaves the library, so this is where it shows.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(ui.loadError) {
        val message = ui.loadError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearLoadError()
    }

    val openFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.ingestUri(uri)
            onOpenReader()
        }
    }
    val mimeTypes = remember {
        arrayOf("application/epub+zip", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "text/*")
    }

    // As in the KDE app: a book is only removed from the library (its file is never touched); an article or
    // pasted text is deleted, since the library holds the only copy. Both are undoable.
    fun delete(session: ReadingSession) {
        viewModel.deleteSession(session)
        val title = if (session.title.length > 40) session.title.take(40) + "…" else session.title
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val r = snackbarHostState.showSnackbar(
                message = if (session.kind() == SourceKind.BOOK) "Removed “$title” from the library" else "Deleted “$title”",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) viewModel.restoreSession(session)
        }
    }

    fun deleteMany(ids: List<Long>) {
        val doomed = sessions.filter { it.id in ids }
        endSelecting()
        if (doomed.isEmpty()) return
        if (doomed.size == 1) return delete(doomed.first())
        viewModel.deleteSessions(doomed)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val r = snackbarHostState.showSnackbar(
                message = "Removed ${doomed.size} items from the library",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) viewModel.restoreSessions(doomed)
        }
    }

    // The hero is the session open most recently in the reader, else the newest.
    val hero = sessions.firstOrNull { it.id == ui.sessionId } ?: sessions.firstOrNull()
    val rest = sessions.filter { it.id != hero?.id }
    val shown = rest.filter { filter.kind == null || it.kind() == filter.kind }
    val counts = Filter.entries.associateWith { f -> sessions.count { f.kind == null || it.kind() == f.kind } }
    // What "Select all" covers: the Continue-reading card plus the rows the filter shows.
    val visibleIds = listOfNotNull(hero?.id) + shown.map { it.id }
    // Drop ids that no longer exist (removed elsewhere, or by the undo timing out).
    LaunchedEffect(sessions) {
        val live = sessions.map { it.id }.toSet()
        if (selectedIds.any { it !in live }) selectedIds = selectedIds.filter { it in live }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "title") {
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp, bottom = 16.dp, start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Library", style = MaterialTheme.typography.displaySmall)
                        Text(
                            when {
                                selecting -> "${selectedIds.size} selected"
                                sessions.isEmpty() -> "Nothing here yet"
                                else -> "${sessions.size} ${if (sessions.size == 1) "item" else "items"}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selecting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (sessions.isNotEmpty()) {
                        androidx.compose.material3.TextButton(onClick = { if (selecting) endSelecting() else selecting = true }) {
                            Icon(if (selecting) Icons.Default.Check else Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (selecting) "Done" else "Select")
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    ExpressiveIconButton(Icons.Default.Settings, "Settings", onOpenSettings, tonal = true)
                }
            }
            if (sessions.isEmpty()) {
                item(key = "empty") {
                    EmptyLibrary(
                        onPaste = { inputSheet = "text" },
                        onOpenFile = { openFileLauncher.launch(mimeTypes) },
                    )
                }
            }
            if (hero != null) {
                item(key = "hero") {
                    ContinueCard(
                        session = hero,
                        estimate = estimates[hero.id],
                        playing = ui.isPlaying,
                        onResume = { if (selecting) toggle(hero.id) else { viewModel.openSession(hero); onOpenReader() } },
                        onDelete = { delete(hero) },
                        selecting = selecting,
                        selected = hero.id in selectedIds,
                        onLongPress = { startSelecting(hero.id) },
                        modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.defaultSpatialSpec()).padding(bottom = 16.dp),
                    )
                }
            }
            if (rest.isNotEmpty()) {
                item(key = "chips") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp),
                    ) {
                        items(Filter.entries.filter { it == Filter.ALL || (counts[it] ?: 0) > 0 }) { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text("${f.label}  ${counts[f]}") },
                                shape = if (filter == f) CircleShape else RoundedCornerShape(Corners.sm),
                            )
                        }
                    }
                }
            }
            itemsIndexed(shown, key = { _, s -> s.id }) { i, session ->
                LibraryRow(
                    session = session,
                    estimate = estimates[session.id],
                    shape = segmentShape(i, shown.size),
                    onClick = { if (selecting) toggle(session.id) else { viewModel.openSession(session); onOpenReader() } },
                    onDelete = { delete(session) },
                    selecting = selecting,
                    selected = session.id in selectedIds,
                    onLongPress = { startSelecting(session.id) },
                    modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.defaultSpatialSpec()),
                )
            }
        }

        // scrim behind the open FAB menu
        if (fabOpen) {
            Surface(
                onClick = { fabOpen = false },
                color = Color.Black.copy(alpha = 0.32f),
                modifier = Modifier.fillMaxSize(),
            ) {}
        }
        AnimatedVisibility(
            visible = selecting,
            enter = slideInVertically(ExpressiveMotion.defaultSpatialSpec()) { it } + fadeIn(),
            exit = slideOutVertically(ExpressiveMotion.defaultSpatialSpec()) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            val all = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
            SelectionBar(
                count = selectedIds.size,
                allSelected = all,
                onClose = { endSelecting() },
                onToggleAll = { selectedIds = if (all) selectedIds - visibleIds.toSet() else (selectedIds + visibleIds).distinct() },
                onRemove = { deleteMany(selectedIds) },
            )
        }
        AnimatedVisibility(
            visible = !selecting,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
        FabMenu(
            expanded = fabOpen,
            onExpandedChange = { fabOpen = it },
            items = listOf(
                FabMenuItem(Icons.Default.Link, "Read a link") { inputSheet = "link" },
                FabMenuItem(Icons.Default.ContentPaste, "Paste text") { inputSheet = "text" },
                FabMenuItem(Icons.Default.FileOpen, "Open a file") { openFileLauncher.launch(mimeTypes) },
            ),
            modifier = Modifier.navigationBarsPadding().padding(16.dp),
        )
        }
        SnackbarHost(
            snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp),
        )
    }

    inputSheet?.let { mode ->
        InputSheet(
            link = mode == "link",
            onDismiss = { inputSheet = null },
            onRead = { text ->
                inputSheet = null
                viewModel.ingestSharedText(text)
                onOpenReader()
            },
        )
    }
}

@Composable
private fun ContinueCard(
    session: ReadingSession,
    estimate: ResumeEstimate?,
    playing: Boolean,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    selecting: Boolean,
    selected: Boolean,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val read = if (estimate != null && estimate.totalWords > 0) 1f - estimate.wordsRemaining.toFloat() / estimate.totalWords else 0f
    val chapter = remember(session.chaptersJson, estimate) {
        if (estimate == null) "" else {
            val at = estimate.totalWords - estimate.wordsRemaining
            chaptersFromJson(session.chaptersJson).lastOrNull { it.startWord <= at }?.title.orEmpty()
        }
    }
    val cardShape = RoundedCornerShape(if (selected) Corners.lg else Corners.xl)
    Surface(
        shape = cardShape,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .combinedClickable(onClick = onResume, onLongClick = onLongPress),
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(if (selected) 28.dp else Corners.lg),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(56.dp).rotate(if (selected) 0f else -4f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (selected) Icons.Default.Check else when (session.kind()) {
                                SourceKind.BOOK -> Icons.AutoMirrored.Filled.MenuBook
                                SourceKind.ARTICLE -> Icons.Default.AutoStories
                                SourceKind.TEXT -> Icons.AutoMirrored.Filled.Notes
                            },
                            contentDescription = null,
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("CONTINUE READING", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 2.dp))
                    Text(session.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (!selecting) RowMenu(session, onDelete = onDelete, onSelect = onLongPress, modifier = Modifier.padding(start = 4.dp))
            }
            Text(
                listOf(chapter, "${(read * 100).roundToInt()}% read", estimate?.let { "${formatDuration(it.remainingMillis / 1000)} left" }.orEmpty())
                    .filter { it.isNotEmpty() }.joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                WavyProgress(progress = read, playing = true, travel = playing, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(16.dp))
                Button(onClick = onResume, shape = CircleShape, enabled = !selecting) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Resume")
                }
            }
        }
    }
}

/**
 * A card's ⋮ menu: "Remove from library" for a book (the file stays where it is) or "Delete" for an article or
 * pasted text -- the same split as the KDE app.
 */
@Composable
private fun RowMenu(session: ReadingSession, onDelete: () -> Unit, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val book = session.kind() == SourceKind.BOOK
    Box(modifier = modifier) {
        ExpressiveIconButton(Icons.Default.MoreVert, "More for “${session.title}”", { open = true }, size = 44.dp, toggled = open)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(Corners.lg)) {
            DropdownMenuItem(
                text = { Text("Select") },
                leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                onClick = { open = false; onSelect() },
            )
            DropdownMenuItem(
                text = { Text(if (book) "Remove from library" else "Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        if (book) Icons.Default.PlaylistRemove else Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

/** Swipe either way to remove (with Undo); the ⋮ menu does the same for anyone who doesn't swipe. */
@Composable
private fun LibraryRow(
    session: ReadingSession,
    estimate: ResumeEstimate?,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    selecting: Boolean,
    selected: Boolean,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val read = if (estimate != null && estimate.totalWords > 0) 1f - estimate.wordsRemaining.toFloat() / estimate.totalWords else 0f
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        onDismiss = { onDelete() },
        gesturesEnabled = !selecting,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        Surface(
            shape = shape,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        ) {
            Row(modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, contentDescription = null) }
                    }
                } else {
                    KindTile(session.kind())
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (estimate == null) "" else if (read >= 0.995f) "Finished"
                        else "${formatDuration(estimate.remainingMillis / 1000)} left · ${(read * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SegmentedProgress(read, Modifier.fillMaxWidth().padding(top = 8.dp), height = 4.dp)
                }
                if (!selecting) RowMenu(session, onDelete = onDelete, onSelect = onLongPress) else Spacer(Modifier.width(12.dp))
            }
        }
    }
}

/** Floats at the bottom while selecting: close, how many, select all/none, and Remove. */
@Composable
private fun SelectionBar(count: Int, allSelected: Boolean, onClose: () -> Unit, onToggleAll: () -> Unit, onRemove: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ExpressiveIconButton(Icons.Default.Close, "Stop selecting", onClose)
            androidx.compose.material3.TextButton(onClick = onToggleAll) {
                Icon(if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (allSelected) "Select none" else "Select all")
            }
            Button(
                onClick = onRemove,
                enabled = count > 0,
                shape = CircleShape,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (count > 0) "Remove $count" else "Remove")
            }
        }
    }
}

@Composable
private fun EmptyLibrary(onPaste: () -> Unit, onOpenFile: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(Corners.xxl),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(112.dp).rotate(8f),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.AutoStories, contentDescription = null, modifier = Modifier.size(56.dp).rotate(-8f))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Nothing to read yet", style = MaterialTheme.typography.titleLarge)
        Text(
            "Share an article from your browser, select text anywhere and choose “RSVP Reader”, or use the + button.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(modifier = Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilledTonalButton(onClick = onPaste) { Text("Paste text") }
            androidx.compose.material3.OutlinedButton(onClick = onOpenFile) { Text("Open a file") }
        }
    }
}

/** A bottom sheet with one field, for a link or pasted text; it starts with whatever is on the clipboard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputSheet(link: Boolean, onDismiss: () -> Unit, onRead: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf(clipboard.getText()?.text.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = Corners.xl, topEnd = Corners.xl),
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding()) {
            Text(if (link) "Read a link" else "Paste text", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (link) "A web article: RSVP Reader pulls out the text." else "Anything you want to read fast.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            TextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(if (link) "https://…" else "Paste or type text…") },
                singleLine = link,
                minLines = if (link) 1 else 5,
                maxLines = if (link) 1 else 10,
                shape = RoundedCornerShape(Corners.lg),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { if (text.isNotBlank()) onRead(text) }, enabled = text.isNotBlank(), shape = CircleShape) {
                    Icon(Icons.Default.AutoStories, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Read")
                }
            }
        }
    }
}
