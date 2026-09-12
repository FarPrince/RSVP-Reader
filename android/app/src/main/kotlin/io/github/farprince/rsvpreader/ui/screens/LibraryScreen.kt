package io.github.farprince.rsvpreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import io.github.farprince.rsvpreader.engine.ReadingSession
import io.github.farprince.rsvpreader.engine.RsvpSettings
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenReader: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val sessions by viewModel.library.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val ui by viewModel.uiState.collectAsState()
    val clipboard = LocalClipboardManager.current
    var showPasteDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Surfaces a failed share/URL ingest (e.g. a share-from-Chrome that couldn't be
    // fetched) -- nothing navigates away from the Library in that case, so this is
    // the only place the user would ever see it.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(ui.loadError) {
        val message = ui.loadError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearLoadError()
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.ingestUri(uri)
            onOpenReader()
        }
    }
    val openFileMimeTypes = remember {
        arrayOf(
            "application/epub+zip",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/*",
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("RSVP Reader") },
                actions = {
                    IconButton(onClick = { openFileLauncher.launch(openFileMimeTypes) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.InsertDriveFile,
                            contentDescription = "Open a file",
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showPasteDialog = true }) {
                Icon(Icons.Default.ContentPaste, contentDescription = "Paste or type text")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (sessions.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
            ) {
                Text(
                    "Share an article into RSVP Reader from your browser, select text " +
                        "anywhere and choose “RSVP Reader”, open an EPUB or Word file with " +
                        "the file button above, or tap the paste button below.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sessions, key = { it.id }) { session ->
                    LibraryRow(
                        session = session,
                        settings = settings,
                        modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.defaultSpatialSpec()),
                        onClick = {
                            viewModel.openSession(session)
                            onOpenReader()
                        },
                        onDelete = {
                            viewModel.deleteSession(session)
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "Removed “${session.title}”",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short,
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    viewModel.restoreSession(session)
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (showPasteDialog) {
        var text by remember { mutableStateOf(clipboard.getText()?.text.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Read text") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 10,
                    placeholder = { Text("Paste a link or some text…") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPasteDialog = false
                    if (text.isNotBlank()) {
                        viewModel.ingestSharedText(text)
                        onOpenReader()
                    }
                }) { Text("Start reading") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Swipe either direction to delete (backed by [onDelete]'s own optimistic-delete + Undo
 * snackbar); the trailing trash button does the same thing outright, for anyone who
 * wouldn't otherwise discover the gesture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryRow(
    session: ReadingSession,
    settings: RsvpSettings,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        onDismiss = { onDelete() },
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                },
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.title, style = MaterialTheme.typography.titleMedium)
                    Text(progressLabel(session, settings), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                }
            }
        }
    }
}

/**
 * "h:mm:ss (P%)" -- time left to finish the book at the current WPM, and the
 * percentage of it still unread. Words already read is approximated as
 * `lastChunkIndex * chunkSize` (chunks are ~chunkSize words each, bar a
 * shorter remainder at paragraph ends) rather than re-tokenizing the whole
 * document just to render a library row.
 */
private fun progressLabel(session: ReadingSession, settings: RsvpSettings): String {
    val wordsRead = (session.lastChunkIndex * settings.chunkSize).coerceIn(0, session.wordCount)
    val wordsRemaining = session.wordCount - wordsRead
    val percentLeft = if (session.wordCount > 0) (100 * wordsRemaining / session.wordCount) else 0
    val totalSeconds = if (settings.wordsPerMinute > 0) (wordsRemaining * 60.0 / settings.wordsPerMinute).roundToInt() else 0
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return "%d:%02d:%02d (%d%%)".format(hours, minutes, seconds, percentLeft)
}
