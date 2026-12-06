package com.example.apkinstaller.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.ApkDetails
import com.example.apkinstaller.AppSettings
import com.example.apkinstaller.CardLayout
import com.example.apkinstaller.FileManagerApp
import com.example.apkinstaller.FileManagerChoice
import com.example.apkinstaller.InfoCardSettings
import com.example.apkinstaller.InstalledVersion
import com.example.apkinstaller.R
import android.net.Uri
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    fileManagers: List<FileManagerApp>?,
    allApps: List<FileManagerApp>?,
    onLoadAllApps: () -> Unit,
    onBack: () -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val card = settings.infoCard
    fun updateCard(transform: (InfoCardSettings) -> InfoCardSettings) =
        onUpdate { it.copy(infoCard = transform(it.infoCard)) }

    val selected = settings.fileManager
    // An app chosen with "Other app" that isn't in the detected list still gets its own row.
    val customChoice = (selected as? FileManagerChoice.App)
        ?.takeIf { choice -> fileManagers != null && fileManagers.none { choice.isSameApp(it.choice) } }
    var showAllApps by rememberSaveable { mutableStateOf(false) }
    if (showAllApps) {
        LaunchedEffect(Unit) { onLoadAllApps() }
        AllAppsDialog(
            apps = allApps,
            onPick = { app ->
                onUpdate { it.copy(fileManager = app.choice) }
                showAllApps = false
            },
            onDismiss = { showAllApps = false },
        )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
            item { SectionHeader(R.string.settings_file_manager) }
            item {
                Text(
                    text = stringResource(R.string.settings_file_manager_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                )
            }
            item {
                Column(Modifier.selectableGroup()) {
                    RadioRow(
                        title = stringResource(R.string.file_manager_system),
                        subtitle = stringResource(R.string.file_manager_system_summary),
                        selected = selected == FileManagerChoice.SystemPicker,
                        onSelect = { onUpdate { it.copy(fileManager = FileManagerChoice.SystemPicker) } },
                    )
                    RadioRow(
                        title = stringResource(R.string.file_manager_ask),
                        subtitle = stringResource(R.string.file_manager_ask_summary),
                        selected = selected == FileManagerChoice.AskEveryTime,
                        onSelect = { onUpdate { it.copy(fileManager = FileManagerChoice.AskEveryTime) } },
                    )
                }
            }
            item {
                AnimatedContent(
                    targetState = fileManagers,
                    transitionSpec = { fadeIn().togetherWith(fadeOut()) },
                    contentKey = { it == null },
                    label = "fileManagers",
                ) { apps ->
                    when {
                        apps == null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(32.dp))
                        }
                        apps.isEmpty() && customChoice == null -> Text(
                            text = stringResource(R.string.file_manager_none_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                        else -> Column(Modifier.selectableGroup()) {
                            apps.forEach { app ->
                                RadioRow(
                                    title = app.label,
                                    subtitle = browseHint(app),
                                    selected = app.choice.isSameApp(selected),
                                    onSelect = { onUpdate { it.copy(fileManager = app.choice) } },
                                    leading = { FileManagerIcon(app.icon) },
                                )
                            }
                        }
                    }
                }
            }
            if (customChoice != null) {
                item {
                    RadioRow(
                        title = customChoice.label.ifEmpty { customChoice.packageName },
                        subtitle = stringResource(R.string.file_manager_browse_summary),
                        selected = true,
                        onSelect = {},
                        leading = { FileManagerIcon(rememberAppIcon(customChoice.packageName)) },
                    )
                }
            }
            item {
                SettingRow(
                    title = stringResource(R.string.file_manager_other),
                    subtitle = stringResource(R.string.file_manager_other_summary),
                    leading = { FileManagerIcon(null) },
                    trailing = {},
                    modifier = Modifier.clickable(role = Role.Button) { showAllApps = true },
                )
            }

            item { SectionHeader(R.string.settings_info_card) }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = stringResource(R.string.preview),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppInfoCard(apk = rememberSampleApk(), settings = card)
                    LayoutPicker(card.layout) { layout -> updateCard { it.copy(layout = layout) } }
                }
            }
            items(cardToggles, key = { it.title }) { toggle ->
                SwitchRow(
                    title = stringResource(toggle.title),
                    subtitle = toggle.subtitle?.let { stringResource(it) },
                    checked = toggle.get(card),
                    onCheckedChange = { checked -> updateCard { toggle.set(it, checked) } },
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private class CardToggle(
    @StringRes val title: Int,
    @StringRes val subtitle: Int?,
    val get: (InfoCardSettings) -> Boolean,
    val set: (InfoCardSettings, Boolean) -> InfoCardSettings,
)

private val cardToggles = listOf(
    CardToggle(R.string.card_show_icon, null, { it.showIcon }, { s, v -> s.copy(showIcon = v) }),
    CardToggle(R.string.card_show_status, R.string.card_show_status_summary, { it.showInstallStatus }, { s, v -> s.copy(showInstallStatus = v) }),
    CardToggle(R.string.label_file_name, null, { it.showFileName }, { s, v -> s.copy(showFileName = v) }),
    CardToggle(R.string.label_size, null, { it.showSize }, { s, v -> s.copy(showSize = v) }),
    CardToggle(R.string.label_package, null, { it.showPackageName }, { s, v -> s.copy(showPackageName = v) }),
    CardToggle(R.string.card_show_version, null, { it.showVersion }, { s, v -> s.copy(showVersion = v) }),
    CardToggle(R.string.label_sdk, R.string.card_show_sdk_summary, { it.showSdk }, { s, v -> s.copy(showSdk = v) }),
    CardToggle(R.string.card_show_permissions, null, { it.showPermissions }, { s, v -> s.copy(showPermissions = v) }),
)

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun RadioRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onSelect: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        leading = leading,
        trailing = { RadioButton(selected = selected, onClick = null) },
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        trailing = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String?,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun rememberAppIcon(packageName: String): Bitmap? {
    val context = LocalContext.current
    return remember(packageName) {
        runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96) }.getOrNull()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayoutPicker(layout: CardLayout, onSelect: (CardLayout) -> Unit) {
    val options = CardLayout.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = layout == option,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) {
                Text(
                    stringResource(
                        when (option) {
                            CardLayout.Detailed -> R.string.layout_detailed
                            CardLayout.Compact -> R.string.layout_compact
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun rememberSampleApk(): ApkDetails {
    val label = stringResource(R.string.sample_app_name)
    return remember(label) {
        ApkDetails(
            uri = Uri.EMPTY,
            file = File(""),
            fileName = "example-app-2.1.0.apk",
            sizeBytes = 18_400_000,
            label = label,
            packageName = "com.example.app",
            versionName = "2.1.0",
            versionCode = 210,
            icon = null,
            minSdk = 26,
            targetSdk = 36,
            permissions = listOf(
                "android.permission.INTERNET",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.CAMERA",
            ),
            installed = InstalledVersion("2.0.4", 204),
        )
    }
}
