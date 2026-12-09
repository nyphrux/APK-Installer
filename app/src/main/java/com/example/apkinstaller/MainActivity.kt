package com.example.apkinstaller

import android.app.Activity
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
import androidx.compose.runtime.DisposableEffect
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
import com.example.apkinstaller.ui.theme.isDark

class MainActivity : ComponentActivity() {

    private val viewModel: InstallerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) viewModel.open(intent.apkUris())

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val appearance = settings.appearance
            LaunchedEffect(appearance.themeMode) { applyNightMode(appearance.themeMode) }
            val dark = appearance.isDark()
            // Status and navigation bar icons follow the app's theme, not only the system's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }

            ApkInstallerTheme(appearance) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val fileManagers by viewModel.fileManagers.collectAsStateWithLifecycle()
                val allApps by viewModel.allApps.collectAsStateWithLifecycle()
                var showSettings by rememberSaveable { mutableStateOf(false) }

                val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    if (result.resultCode == Activity.RESULT_OK) viewModel.open(result.data?.pickedUris().orEmpty())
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
                            canInstallPackages = state.canInstallPackages,
                            onOpenInstallSettings = { openInstallSettings() },
                            onBack = { showSettings = false },
                            onUpdate = viewModel::updateSettings,
                        )
                    } else {
                        InstallerScreen(
                            state = state,
                            cardSettings = settings.infoCard,
                            confirmBeforeInstall = settings.installer.confirmBeforeInstall,
                            onChooseApk = { openFileManager(settings.fileManager) },
                            onInstall = viewModel::install,
                            onInstallAll = viewModel::installAll,
                            onRemoveFromQueue = viewModel::removeFromQueue,
                            onRetry = viewModel::retry,
                            onSkipCurrent = viewModel::skipCurrent,
                            onStopQueue = viewModel::stopQueue,
                            onClearQueue = viewModel::clearQueue,
                            onOpenPackage = { pkg -> viewModel.launchIntent(pkg)?.let { runCatching { startActivity(it) } } },
                            onUninstall = { pkg -> runCatching { startActivity(viewModel.uninstallIntent(pkg)) } },
                            onCancel = viewModel::cancelInstall,
                            onDismissResult = viewModel::dismissResult,
                            onOpenApp = {
                                viewModel.launchIntentForInstalledApp()?.let { launch ->
                                    runCatching { startActivity(launch) }
                                }
                            },
                            onOpenSettings = { showSettings = true },
                            onOpenInstallSettings = { openInstallSettings() },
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
        viewModel.open(intent.apkUris())
    }

    private fun openInstallSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri()))
        }
    }

    /**
     * On Android 12+, also tells the system which theme the app uses, so the splash screen and
     * window background match it at the next launch instead of flashing the system theme.
     * The activity handles uiMode changes itself, so this doesn't recreate it.
     */
    private fun applyNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
        val night = when (mode) {
            ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
        }
        uiModeManager.setApplicationNightMode(night)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshInstallPermission()
        viewModel.refreshInstalled()
    }
}

// Defaults that enableEdgeToEdge() uses for 3-button navigation.
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

private fun Intent.apkUris(): List<Uri> = when (action) {
    Intent.ACTION_VIEW -> listOfNotNull(data)
    Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
    Intent.ACTION_SEND_MULTIPLE ->
        IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
    else -> emptyList()
}

/** Files returned by a picker: several in clipData, or one in data. */
private fun Intent.pickedUris(): List<Uri> {
    val clip = clipData ?: return listOfNotNull(data)
    return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
}
