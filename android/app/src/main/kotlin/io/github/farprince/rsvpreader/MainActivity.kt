package io.github.farprince.rsvpreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.farprince.rsvpreader.ui.MainViewModel
import io.github.farprince.rsvpreader.ui.screens.LibraryScreen
import io.github.farprince.rsvpreader.ui.screens.ReaderScreen
import io.github.farprince.rsvpreader.ui.screens.SettingsScreen
import io.github.farprince.rsvpreader.ui.theme.RsvpReaderTheme

private const val ROUTE_LIBRARY = "library"
private const val ROUTE_READER = "reader"
private const val ROUTE_SETTINGS = "settings"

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
                vm.navigateToReader.collect { navController.navigate(ROUTE_READER) }
            }

            RsvpReaderTheme(appTheme = settings.theme) {
                NavHost(navController = navController, startDestination = ROUTE_LIBRARY) {
                    composable(ROUTE_LIBRARY) {
                        LibraryScreen(
                            viewModel = vm,
                            onOpenReader = { navController.navigate(ROUTE_READER) },
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                        )
                    }
                    composable(ROUTE_READER) {
                        ReaderScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                        )
                    }
                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(viewModel = vm, onBack = { navController.popBackStack() })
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
