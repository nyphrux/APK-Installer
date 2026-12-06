package com.example.apkinstaller

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class UiMessage(@StringRes val text: Int, val arg: String? = null, val isError: Boolean = false)

/** What the main screen is doing. */
sealed interface Phase {
    data object Idle : Phase

    /** Copying and reading the selected file. [progress] is null when the size is unknown. */
    data class Reading(val progress: Float?) : Phase

    data class Installing(val step: InstallStep) : Phase

    /** An install finished. [canOpen] is true when the installed app has a launcher screen. */
    data class Finished(val success: Boolean, val message: UiMessage, val canOpen: Boolean = false) : Phase
}

data class UiState(
    val canInstallPackages: Boolean = true,
    val apk: ApkDetails? = null,
    val phase: Phase = Phase.Idle,
    val message: UiMessage? = null,
)

class InstallerViewModel(application: Application) : AndroidViewModel(application) {

    private val installer = ApkInstaller(application)
    private val settingsRepository = SettingsRepository(application)
    private val _uiState = MutableStateFlow(UiState(canInstallPackages = installer.canRequestInstalls()))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()
    val settings: StateFlow<AppSettings> = settingsRepository.settings
    private val _fileManagers = MutableStateFlow<List<FileManagerApp>?>(null)
    /** Installed file managers, or null while they load. */
    val fileManagers: StateFlow<List<FileManagerApp>?> = _fileManagers.asStateFlow()
    private var job: Job? = null

    init {
        installer.clearCache()
    }

    fun refreshInstallPermission() {
        _uiState.update { it.copy(canInstallPackages = installer.canRequestInstalls()) }
    }

    private val _allApps = MutableStateFlow<List<FileManagerApp>?>(null)
    /** Every launchable app, for file managers that can't be found any other way; null while loading. */
    val allApps: StateFlow<List<FileManagerApp>?> = _allApps.asStateFlow()

    fun loadFileManagers() {
        viewModelScope.launch {
            val app: Application = getApplication()
            // Fall back to the system picker if the chosen app was uninstalled.
            val choice = settings.value.fileManager
            if (choice is FileManagerChoice.App && !withContext(Dispatchers.IO) { FileManagers.isAvailable(app, choice) }) {
                updateSettings { it.copy(fileManager = FileManagerChoice.SystemPicker) }
            }
            _fileManagers.value = withContext(Dispatchers.IO) { FileManagers.installed(app) }
        }
    }

    fun loadAllApps() {
        if (_allApps.value != null) return
        viewModelScope.launch {
            _allApps.value = withContext(Dispatchers.IO) { FileManagers.allApps(getApplication()) }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) = settingsRepository.update(transform)

    fun showMessage(message: UiMessage) {
        _uiState.update { it.copy(message = message) }
    }

    fun select(uri: Uri) {
        job?.cancel()
        _uiState.value.apk?.let(installer::discard)
        _uiState.update { it.copy(apk = null, phase = Phase.Reading(null), message = null) }
        job = viewModelScope.launch {
            val details = try {
                installer.readDetails(uri) { progress ->
                    _uiState.update { if (it.phase is Phase.Reading) it.copy(phase = Phase.Reading(progress)) else it }
                }
            } catch (e: IOException) {
                return@launch finish(UiMessage(R.string.error_unreadable, isError = true))
            } catch (e: SecurityException) {
                return@launch finish(UiMessage(R.string.error_unreadable, isError = true))
            }
            if (details == null) {
                finish(UiMessage(R.string.error_invalid_apk, isError = true))
            } else {
                _uiState.update { it.copy(apk = details, phase = Phase.Idle) }
            }
        }
    }

    fun install() {
        val apk = _uiState.value.apk ?: return
        job?.cancel()
        _uiState.update { it.copy(phase = Phase.Installing(InstallStep.Preparing(0f)), message = null) }
        job = viewModelScope.launch {
            val result = try {
                installer.install(apk) { step ->
                    _uiState.update { if (it.phase is Phase.Installing) it.copy(phase = Phase.Installing(step)) else it }
                }
            } catch (e: IOException) {
                return@launch failed(UiMessage(R.string.error_unreadable, isError = true))
            } catch (e: SecurityException) {
                InstallResult.Failure(e.message)
            }
            when (result) {
                InstallResult.Success -> _uiState.update {
                    it.copy(
                        apk = apk.copy(installed = installer.installedVersion(apk.packageName)),
                        phase = Phase.Finished(
                            success = true,
                            message = UiMessage(R.string.install_success),
                            canOpen = installer.launchIntent(apk.packageName) != null,
                        ),
                    )
                }
                InstallResult.Cancelled -> finish(UiMessage(R.string.install_cancelled))
                is InstallResult.Failure -> failed(
                    result.message?.let { UiMessage(R.string.install_failed, it, isError = true) }
                        ?: UiMessage(R.string.install_failed_unknown, isError = true)
                )
            }
        }
    }

    // Covers a confirmation dialog dismissed without the system reporting a result.
    fun cancelInstall() {
        job?.cancel()
        finish(UiMessage(R.string.install_cancelled))
    }

    /** Leaves the install result and goes back to the app's details. */
    fun dismissResult() {
        _uiState.update { it.copy(phase = Phase.Idle) }
    }

    fun launchIntentForInstalledApp(): Intent? =
        _uiState.value.apk?.let { installer.launchIntent(it.packageName) }

    override fun onCleared() {
        _uiState.value.apk?.let(installer::discard)
    }

    private fun failed(message: UiMessage) {
        _uiState.update { it.copy(phase = Phase.Finished(success = false, message = message)) }
    }

    private fun finish(message: UiMessage) {
        _uiState.update { it.copy(phase = Phase.Idle, message = message) }
    }
}
