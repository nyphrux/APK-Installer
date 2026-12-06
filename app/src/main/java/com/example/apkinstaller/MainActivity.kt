package com.example.apkinstaller

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apkinstaller.ui.ChooseFileManagerDialog
import com.example.apkinstaller.ui.InstallerScreen
import com.example.apkinstaller.ui.SettingsScreen
import com.example.apkinstaller.ui.theme.ApkInstallerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: InstallerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) intent.apkUri()?.let(viewModel::select)

        setContent {
            ApkInstallerTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val fileManagers by viewModel.fileManagers.collectAsStateWithLifecycle()
                val allApps by viewModel.allApps.collectAsStateWithLifecycle()
                var showSettings by rememberSaveable { mutableStateOf(false) }

                val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let(viewModel::select)
                }
                var askForFileManager by rememberSaveable { mutableStateOf(false) }

                fun openSystemPicker() {
                    try {
                        picker.launch(FileManagers.systemPickerIntent())
                    } catch (e: ActivityNotFoundException) {
                        viewModel.showMessage(UiMessage(R.string.error_no_file_manager, isError = true))
                    }
                }

                fun openFileManager(choice: FileManagerChoice) {
                    when (choice) {
                        FileManagerChoice.SystemPicker -> openSystemPicker()
                        FileManagerChoice.AskEveryTime -> {
                            viewModel.loadFileManagers()
                            askForFileManager = true
                        }
                        is FileManagerChoice.App -> try {
                            if (choice.browse) {
                                // The app comes back through the "Open with" intent filters.
                                startActivity(FileManagers.browseIntent(choice))
                                Toast.makeText(this, getString(R.string.browse_hint, choice.label), Toast.LENGTH_LONG).show()
                            } else {
                                picker.launch(FileManagers.pickIntent(choice))
                            }
                        } catch (e: ActivityNotFoundException) {
                            // The chosen app was uninstalled or can't be started.
                            openSystemPicker()
                        } catch (e: SecurityException) {
                            openSystemPicker()
                        }
                    }
                }

                if (askForFileManager) {
                    ChooseFileManagerDialog(
                        apps = fileManagers,
                        onSystemPicker = {
                            askForFileManager = false
                            openSystemPicker()
                        },
                        onPick = { app ->
                            askForFileManager = false
                            openFileManager(app.choice)
                        },
                        onDismiss = { askForFileManager = false },
                    )
                }

                BackHandler(enabled = showSettings) { showSettings = false }
                LaunchedEffect(showSettings) {
                    if (showSettings) viewModel.loadFileManagers()
                }

                AnimatedContent(
                    targetState = showSettings,
                    transitionSpec = {
                        // Settings slides in over the main screen, which shrinks back slightly behind it.
                        val slide = spring<IntOffset>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)
                        if (targetState) {
                            (slideInHorizontally(slide) { width -> width / 3 } + fadeIn(tween(250)))
                                .togetherWith(scaleOut(tween(300), targetScale = 0.94f) + fadeOut(tween(250)))
                        } else {
                            (scaleIn(tween(300), initialScale = 0.94f) + fadeIn(tween(250)))
                                .togetherWith(slideOutHorizontally(slide) { width -> width / 3 } + fadeOut(tween(200)))
                        }
                    },
                    label = "screen",
                ) { settingsVisible ->
                    if (settingsVisible) {
                        SettingsScreen(
                            settings = settings,
                            fileManagers = fileManagers,
                            allApps = allApps,
                            onLoadAllApps = viewModel::loadAllApps,
                            onBack = { showSettings = false },
                            onUpdate = viewModel::updateSettings,
                        )
                    } else {
                        InstallerScreen(
                            state = state,
                            cardSettings = settings.infoCard,
                            onChooseApk = { openFileManager(settings.fileManager) },
                            onInstall = viewModel::install,
                            onCancel = viewModel::cancelInstall,
                            onDismissResult = viewModel::dismissResult,
                            onOpenApp = {
                                viewModel.launchIntentForInstalledApp()?.let { launch ->
                                    runCatching { startActivity(launch) }
                                }
                            },
                            onOpenSettings = { showSettings = true },
                            onOpenInstallSettings = {
                                startActivity(
                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    // The activity is single-task, so an APK opened from a file manager arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.apkUri()?.let(viewModel::select)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshInstallPermission()
    }
}

private fun Intent.apkUri(): Uri? = when (action) {
    Intent.ACTION_VIEW -> data
    Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
    else -> null
}
