package com.example.apkinstaller

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

enum class Busy { Reading, Installing }

data class UiMessage(@StringRes val text: Int, val arg: String? = null, val isError: Boolean = false)

data class UiState(
    val canInstallPackages: Boolean = true,
    val apk: ApkDetails? = null,
    val busy: Busy? = null,
    val message: UiMessage? = null,
)

class InstallerViewModel(application: Application) : AndroidViewModel(application) {

    private val installer = ApkInstaller(application)
    private val _uiState = MutableStateFlow(UiState(canInstallPackages = installer.canRequestInstalls()))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()
    private var job: Job? = null

    fun refreshInstallPermission() {
        _uiState.update { it.copy(canInstallPackages = installer.canRequestInstalls()) }
    }

    fun select(uri: Uri) {
        job?.cancel()
        _uiState.update { it.copy(apk = null, busy = Busy.Reading, message = null) }
        job = viewModelScope.launch {
            val details = try {
                installer.readDetails(uri)
            } catch (e: IOException) {
                return@launch finish(UiMessage(R.string.error_unreadable, isError = true))
            } catch (e: SecurityException) {
                return@launch finish(UiMessage(R.string.error_unreadable, isError = true))
            }
            if (details == null) {
                finish(UiMessage(R.string.error_invalid_apk, isError = true))
            } else {
                _uiState.update { it.copy(apk = details, busy = null) }
            }
        }
    }

    fun install() {
        val apk = _uiState.value.apk ?: return
        job?.cancel()
        _uiState.update { it.copy(busy = Busy.Installing, message = null) }
        job = viewModelScope.launch {
            val message = try {
                when (val result = installer.install(apk.uri)) {
                    InstallResult.Success -> UiMessage(R.string.install_success)
                    InstallResult.Cancelled -> UiMessage(R.string.install_cancelled)
                    is InstallResult.Failure -> result.message
                        ?.let { UiMessage(R.string.install_failed, it, isError = true) }
                        ?: UiMessage(R.string.install_failed_unknown, isError = true)
                }
            } catch (e: IOException) {
                UiMessage(R.string.error_unreadable, isError = true)
            } catch (e: SecurityException) {
                UiMessage(R.string.install_failed, e.message, isError = true)
            }
            finish(message)
        }
    }

    // Covers a confirmation dialog dismissed without the system reporting a result.
    fun cancelInstall() {
        job?.cancel()
        finish(UiMessage(R.string.install_cancelled))
    }

    private fun finish(message: UiMessage) {
        _uiState.update { it.copy(busy = null, message = message) }
    }
}
