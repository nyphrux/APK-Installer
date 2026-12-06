package com.example.apkinstaller

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apkinstaller.ui.InstallerScreen
import com.example.apkinstaller.ui.theme.ApkInstallerTheme

// Some file managers report APKs as generic binary files.
private val APK_MIME_TYPES = arrayOf("application/vnd.android.package-archive", "application/octet-stream")

class MainActivity : ComponentActivity() {

    private val viewModel: InstallerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) intent.apkUri()?.let(viewModel::select)

        setContent {
            ApkInstallerTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    uri?.let(viewModel::select)
                }
                InstallerScreen(
                    state = state,
                    onChooseApk = { picker.launch(APK_MIME_TYPES) },
                    onInstall = viewModel::install,
                    onCancel = viewModel::cancelInstall,
                    onOpenSettings = {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())
                        )
                    },
                )
            }
        }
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
