package com.example.apkinstaller.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.ApkDetails
import com.example.apkinstaller.Busy
import com.example.apkinstaller.R
import com.example.apkinstaller.UiMessage
import com.example.apkinstaller.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallerScreen(
    state: UiState,
    onChooseApk: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(title = { Text(stringResource(R.string.app_name)) }, scrollBehavior = scrollBehavior)
        },
        bottomBar = { BottomActions(state, onChooseApk, onInstall, onCancel) },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.canInstallPackages) PermissionCard(onOpenSettings)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.apk != null || state.message != null -> Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        state.message?.let { MessageCard(it) }
                        state.apk?.let { DetailsCard(it) }
                    }
                    state.busy == Busy.Reading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> EmptyState(Modifier.align(Alignment.Center))
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_apk),
            contentDescription = stringResource(R.string.apk_icon_description),
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.empty_state),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PermissionCard(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.permission_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.permission_button))
            }
        }
    }
}

@Composable
private fun MessageCard(message: UiMessage) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (message.isError) colors.errorContainer else colors.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(if (message.isError) R.drawable.ic_error else R.drawable.ic_check_circle),
                contentDescription = stringResource(
                    if (message.isError) R.string.error_icon_description else R.string.success_icon_description
                ),
            )
            Text(
                text = if (message.arg != null) stringResource(message.text, message.arg) else stringResource(message.text),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun DetailsCard(apk: ApkDetails) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_apk),
                    contentDescription = stringResource(R.string.apk_icon_description),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(apk.label, style = MaterialTheme.typography.titleLarge)
            }
            HorizontalDivider()
            DetailRow(R.string.label_file_name, apk.fileName)
            DetailRow(R.string.label_size, Formatter.formatShortFileSize(context, apk.sizeBytes))
            DetailRow(R.string.label_package, apk.packageName)
            DetailRow(R.string.label_version_name, apk.versionName ?: stringResource(R.string.not_set))
            DetailRow(R.string.label_version_code, apk.versionCode.toString())
        }
    }
}

@Composable
private fun DetailRow(label: Int, value: String) {
    Column {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun BottomActions(state: UiState, onChooseApk: () -> Unit, onInstall: () -> Unit, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.busy == Busy.Installing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.installing), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.cancel))
            }
        } else if (state.apk == null) {
            Button(onClick = onChooseApk, enabled = state.busy == null, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.choose_apk))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(onClick = onChooseApk, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.choose_another))
                }
                Button(onClick = onInstall, enabled = state.canInstallPackages, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.install))
                }
            }
        }
    }
}
