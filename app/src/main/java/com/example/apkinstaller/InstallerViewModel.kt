package com.example.apkinstaller

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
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

enum class QueueStatus { Reading, Ready, Installing, AwaitingConfirmation, Installed, Failed, Cancelled, Duplicate }

/** One APK in a multi-file install. [apk] is null until the file is read, or if it couldn't be. */
data class QueueItem(
    val id: Long,
    val uri: Uri,
    val apk: ApkDetails? = null,
    val status: QueueStatus = QueueStatus.Reading,
    /** Copy progress while installing, from 0 to 1. */
    val progress: Float? = null,
    val error: UiMessage? = null,
) {
    val canRemove: Boolean get() = status != QueueStatus.Installing && status != QueueStatus.AwaitingConfirmation
    val canRetry: Boolean get() = apk != null && (status == QueueStatus.Failed || status == QueueStatus.Cancelled)
}

/** Position in a running "Install all": [current] of [total], counting from 1. */
data class QueueRun(val current: Int, val total: Int)

data class UiState(
    val canInstallPackages: Boolean = true,
    val apk: ApkDetails? = null,
    val phase: Phase = Phase.Idle,
    val message: UiMessage? = null,
    /** Files chosen together. When this isn't empty the main screen shows the queue instead of one APK. */
    val queue: List<QueueItem> = emptyList(),
    val queueRun: QueueRun? = null,
) {
    val readyCount: Int get() = queue.count { it.status == QueueStatus.Ready }
}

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
    private var queueJob: Job? = null
    private var currentQueueInstall: Job? = null
    private var nextQueueId = 0L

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

    /**
     * Opens files chosen together. One file opens on its own; more start a queue. While a queue is
     * on screen, new files are added to it.
     */
    fun open(uris: List<Uri>) {
        val distinct = uris.distinct()
        when {
            distinct.isEmpty() -> Unit
            _uiState.value.queue.isNotEmpty() -> addToQueue(distinct)
            distinct.size == 1 -> select(distinct.single())
            else -> {
                job?.cancel()
                _uiState.value.apk?.let(installer::discard)
                _uiState.update { it.copy(apk = null, phase = Phase.Idle, message = null) }
                addToQueue(distinct)
            }
        }
    }

    fun select(uri: Uri) {
        job?.cancel()
        clearQueue()
        _uiState.value.apk?.let(installer::discard)
        _uiState.update { it.copy(apk = null, phase = Phase.Reading(null), message = null) }
        job = viewModelScope.launch {
            val details = try {
                installer.readDetails(uri) { progress ->
                    _uiState.update { if (it.phase is Phase.Reading) it.copy(phase = Phase.Reading(progress)) else it }
                }
            } catch (e: UnsupportedBundleException) {
                return@launch finish(UiMessage(R.string.error_unsupported_bundle, isError = true))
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
                installer.install(apk, settings.value.installer.skipUpdatePrompt) { step ->
                    _uiState.update { if (it.phase is Phase.Installing) it.copy(phase = Phase.Installing(step)) else it }
                }
            } catch (e: IOException) {
                return@launch failed(UiMessage(R.string.error_unreadable, isError = true))
            } catch (e: SecurityException) {
                InstallResult.Failure(e.message)
            }
            // Try again copies the file back from its source if it was deleted.
            if (settings.value.installer.deleteCacheAfterInstall) installer.discard(apk)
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
                is InstallResult.Failure -> failed(result.failureMessage())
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

    fun launchIntent(packageName: String): Intent? = installer.launchIntent(packageName)

    /** Android's uninstall screen for [packageName]. */
    fun uninstallIntent(packageName: String): Intent = Intent(Intent.ACTION_DELETE, "package:$packageName".toUri())

    /** Re-reads which apps are installed, for when the user comes back from uninstalling or Android settings. */
    fun refreshInstalled() {
        viewModelScope.launch {
            val state = _uiState.value
            val packages = (listOfNotNull(state.apk) + state.queue.mapNotNull { it.apk }).map { it.packageName }.toSet()
            if (packages.isEmpty()) return@launch
            val installed = withContext(Dispatchers.IO) { packages.associateWith { installer.installedVersion(it) } }
            _uiState.update { current ->
                current.copy(
                    apk = current.apk?.let { apk -> apk.copy(installed = installed[apk.packageName]) },
                    queue = current.queue.map { item ->
                        val apk = item.apk ?: return@map item
                        item.copy(apk = apk.copy(installed = installed[apk.packageName]))
                    },
                )
            }
        }
    }

    // Queue

    private fun addToQueue(uris: List<Uri>) {
        val known = _uiState.value.queue.mapTo(HashSet()) { it.uri }
        val added = uris.filter { it !in known }.map { QueueItem(id = nextQueueId++, uri = it) }
        if (added.isEmpty()) return
        _uiState.update { it.copy(queue = it.queue + added, message = null) }
        viewModelScope.launch {
            // One file at a time, so large files don't all copy at once.
            for (item in added) {
                var error = UiMessage(R.string.error_invalid_apk, isError = true)
                val details = try {
                    installer.readDetails(item.uri) {}
                } catch (e: UnsupportedBundleException) {
                    error = UiMessage(R.string.error_unsupported_bundle, isError = true)
                    null
                } catch (e: IOException) {
                    error = UiMessage(R.string.error_unreadable, isError = true)
                    null
                } catch (e: SecurityException) {
                    error = UiMessage(R.string.error_unreadable, isError = true)
                    null
                }
                val stillQueued = _uiState.value.queue.any { it.id == item.id }
                if (!stillQueued) {
                    details?.let(installer::discard)
                    continue
                }
                updateItem(item.id) {
                    when {
                        details == null -> it.copy(status = QueueStatus.Failed, error = error)
                        isDuplicate(details.packageName, item.id) -> it.copy(apk = details, status = QueueStatus.Duplicate)
                        else -> it.copy(apk = details, status = QueueStatus.Ready)
                    }
                }
            }
        }
    }

    /** True if an earlier item in the queue has the same package. */
    private fun isDuplicate(packageName: String, id: Long): Boolean =
        _uiState.value.queue.any { it.id < id && it.apk?.packageName == packageName && it.status != QueueStatus.Duplicate }

    fun removeFromQueue(id: Long) {
        val item = _uiState.value.queue.firstOrNull { it.id == id } ?: return
        if (!item.canRemove) return
        item.apk?.let(installer::discard)
        _uiState.update { state -> state.copy(queue = state.queue.filterNot { it.id == id }) }
        // Removing the first copy of a package lets a later duplicate take its place.
        item.apk?.packageName?.let { pkg ->
            val next = _uiState.value.queue.firstOrNull { it.apk?.packageName == pkg && it.status == QueueStatus.Duplicate }
            if (next != null && !isDuplicate(pkg, next.id)) updateItem(next.id) { it.copy(status = QueueStatus.Ready) }
        }
        if (_uiState.value.queue.isEmpty()) clearQueue()
    }

    fun retry(id: Long) {
        updateItem(id) { if (it.canRetry) it.copy(status = QueueStatus.Ready, error = null, progress = null) else it }
    }

    fun clearQueue() {
        queueJob?.cancel()
        _uiState.value.queue.forEach { item -> item.apk?.let(installer::discard) }
        _uiState.update { it.copy(queue = emptyList(), queueRun = null) }
    }

    /** Installs every ready item one at a time, because each may need its own confirmation. */
    fun installAll() {
        if (queueJob?.isActive == true) return
        val total = _uiState.value.readyCount
        if (total == 0) return
        queueJob = viewModelScope.launch {
            var done = 0
            try {
                while (true) {
                    val item = _uiState.value.queue.firstOrNull { it.status == QueueStatus.Ready } ?: break
                    val apk = item.apk ?: break
                    done++
                    _uiState.update { it.copy(queueRun = QueueRun(done.coerceAtMost(total), maxOf(total, done))) }
                    updateItem(item.id) { it.copy(status = QueueStatus.Installing, progress = 0f) }
                    val install = async { installQueued(item.id, apk) }
                    currentQueueInstall = install
                    val result = try {
                        install.await()
                    } catch (e: CancellationException) {
                        // Skipped by the user: carry on unless the whole queue was stopped.
                        ensureActive()
                        InstallResult.Cancelled
                    }
                    if (settings.value.installer.deleteCacheAfterInstall) installer.discard(apk)
                    updateItem(item.id) {
                        when (result) {
                            InstallResult.Success -> it.copy(
                                status = QueueStatus.Installed,
                                apk = apk.copy(installed = installer.installedVersion(apk.packageName)),
                            )
                            InstallResult.Cancelled -> it.copy(status = QueueStatus.Cancelled)
                            is InstallResult.Failure -> it.copy(status = QueueStatus.Failed, error = result.failureMessage())
                        }.copy(progress = null)
                    }
                }
            } finally {
                currentQueueInstall = null
                _uiState.update { state ->
                    state.copy(
                        queueRun = null,
                        queue = state.queue.map {
                            if (it.status == QueueStatus.Installing || it.status == QueueStatus.AwaitingConfirmation) {
                                it.copy(status = QueueStatus.Cancelled, progress = null)
                            } else {
                                it
                            }
                        },
                    )
                }
            }
        }
    }

    private suspend fun installQueued(id: Long, apk: ApkDetails): InstallResult = try {
        installer.install(apk, settings.value.installer.skipUpdatePrompt) { step ->
            updateItem(id) {
                when (step) {
                    is InstallStep.Preparing -> it.copy(status = QueueStatus.Installing, progress = step.progress)
                    InstallStep.AwaitingConfirmation -> it.copy(status = QueueStatus.AwaitingConfirmation, progress = null)
                    InstallStep.Installing -> it.copy(status = QueueStatus.Installing, progress = null)
                }
            }
        }
    } catch (e: IOException) {
        InstallResult.Failure(null)
    } catch (e: SecurityException) {
        InstallResult.Failure(e.message)
    }

    /** Gives up on the current item, for a confirmation closed without a result, and moves on. */
    fun skipCurrent() {
        currentQueueInstall?.cancel()
    }

    fun stopQueue() {
        queueJob?.cancel()
    }

    private fun updateItem(id: Long, transform: (QueueItem) -> QueueItem) {
        _uiState.update { state -> state.copy(queue = state.queue.map { if (it.id == id) transform(it) else it }) }
    }

    override fun onCleared() {
        _uiState.value.apk?.let(installer::discard)
        _uiState.value.queue.forEach { item -> item.apk?.let(installer::discard) }
    }

    private fun failed(message: UiMessage) {
        _uiState.update { it.copy(phase = Phase.Finished(success = false, message = message)) }
    }

    private fun finish(message: UiMessage) {
        _uiState.update { it.copy(phase = Phase.Idle, message = message) }
    }
}

private fun InstallResult.Failure.failureMessage(): UiMessage =
    message?.let { UiMessage(R.string.install_failed, it, isError = true) }
        ?: UiMessage(R.string.install_failed_unknown, isError = true)
