package io.github.farprince.rsvpreader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.components.ChapterDrawer
import io.github.farprince.rsvpreader.ui.screens.DocumentView
import io.github.farprince.rsvpreader.ui.screens.LibraryScreen
import io.github.farprince.rsvpreader.ui.screens.ReaderScreen
import io.github.farprince.rsvpreader.ui.screens.SettingsScreen
import io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion
import io.github.farprince.rsvpreader.ui.theme.RsvpReaderTheme

private const val ROUTE_LIBRARY = "library"
private const val ROUTE_READER = "reader"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_DOCUMENT = "document"
private const val ROUTE_CHAPTERS = "chapters"

class MainActivity : ComponentActivity() {

    private var viewModel: MainViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            viewModel = vm
            val settings by vm.settings.collectAsState()
            val navController = rememberNavController()

            LaunchedEffect(Unit) {
                handleIncomingIntent(intent, vm)
            }
            LaunchedEffect(vm) {
                vm.navigateToReader.collect {
                    // A fresh share/open should land on a single Reader entry, not
                    // stack one per invocation on top of the Library.
                    navController.navigate(ROUTE_READER) {
                        popUpTo(ROUTE_LIBRARY)
                        launchSingleTop = true
                    }
                }
            }

            RsvpReaderTheme(appTheme = settings.theme, accentArgb = settings.accentArgb) {
                // Plain crossfade for forward navigation, not the default slide -- a sliding
                // transition leaves a gap at the leading/trailing edge for a frame that isn't
                // covered by either screen, exposing the raw (light) window background
                // underneath and reading as a flash of white, especially on a dark theme.
                //
                // Going back (popEnter/popExitTransition) instead scales the departing screen
                // down while it fades, revealing the destination beneath it -- the Material 3
                // predictive-back shape. NavHost drives this transition off the live swipe
                // progress during an edge-back gesture (not just after the tap/release), so a
                // partial swipe already previews the destination before it's committed; a
                // tap on a back button or the nav icon plays the same transition to completion
                // outright. Both directions use ExpressiveMotion's spring constants (mirrored
                // from material3's own internal Expressive motion tokens) rather than a linear
                // tween, so the reveal settles instead of stopping abruptly.
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_LIBRARY,
                    enterTransition = { fadeIn(animationSpec = tween(180)) },
                    exitTransition = { fadeOut(animationSpec = tween(180)) },
                    popEnterTransition = { fadeIn(animationSpec = ExpressiveMotion.defaultEffectsSpec()) },
                    popExitTransition = {
                        fadeOut(animationSpec = ExpressiveMotion.defaultEffectsSpec()) +
                            scaleOut(
                                targetScale = 0.85f,
                                animationSpec = ExpressiveMotion.defaultSpatialSpec(),
                            )
                    },
                ) {
                    composable(ROUTE_LIBRARY) {
                        LibraryScreen(
                            viewModel = vm,
                            onOpenReader = {
                                navController.navigate(ROUTE_READER) {
                                    popUpTo(ROUTE_LIBRARY)
                                    launchSingleTop = true
                                }
                            },
                            onOpenSettings = {
                                navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(ROUTE_READER) {
                        ReaderScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenSettings = {
                                navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                            },
                            onOpenDocumentView = {
                                navController.navigate(ROUTE_DOCUMENT) { launchSingleTop = true }
                            },
                            onOpenChapters = {
                                navController.navigate(ROUTE_CHAPTERS) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }
                    composable(ROUTE_DOCUMENT) {
                        DocumentView(
                            viewModel = vm,
                            onOpenReader = { navController.popBackStack() },
                            onOpenChapters = {
                                navController.navigate(ROUTE_CHAPTERS) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(ROUTE_CHAPTERS) {
                        val ui by vm.uiState.collectAsState()
                        ChapterDrawer(
                            chapters = ui.chapters,
                            currentChapterIndex = ui.currentChapterIndex,
                            totalWords = ui.totalWords,
                            onBack = { navController.popBackStack() },
                            onSelectChapter = { index ->
                                vm.seekToChapter(index)
                                // Jump straight to the reader, past Document view if that's how we got here.
                                navController.navigate(ROUTE_READER) {
                                    popUpTo(ROUTE_LIBRARY)
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel?.let { handleIncomingIntent(intent, it) }
    }

    private fun handleIncomingIntent(intent: Intent?, vm: MainViewModel) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                when {
                    !text.isNullOrBlank() -> vm.ingestSharedText(text)
                    stream != null -> vm.ingestUri(stream)
                }
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                if (!text.isNullOrBlank()) vm.ingestSharedText(text)
            }
            Intent.ACTION_VIEW -> {
                intent.data?.let { vm.ingestUri(it) }
            }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Holds `FLAG_KEEP_SCREEN_ON` on the hosting window while [enabled] is true and
 * clears it otherwise (and on leaving composition). The Android analog of the
 * KDE app's `ScreenInhibitor` — call it from the reader with `enabled =
 * ui.isPlaying` so the screen only stays awake during active playback.
 */
@Composable
fun KeepScreenOn(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(enabled) {
        val window = context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
