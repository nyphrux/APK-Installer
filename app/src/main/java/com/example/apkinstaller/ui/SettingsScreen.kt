package com.example.apkinstaller.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.apkinstaller.ApkDetails
import com.example.apkinstaller.AppSettings
import com.example.apkinstaller.BuildConfig
import com.example.apkinstaller.CardLayout
import com.example.apkinstaller.FileManagerApp
import com.example.apkinstaller.FileManagerChoice
import com.example.apkinstaller.InfoCardSettings
import com.example.apkinstaller.InstalledVersion
import com.example.apkinstaller.R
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
    val uriHandler = LocalUriHandler.current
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.ScreenPadding)
                .padding(top = 8.dp, bottom = Dimens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(Dimens.SectionGap + 8.dp),
        ) {
            SettingsGroup(
                title = stringResource(R.string.settings_info_card),
                icon = R.drawable.ic_apk,
                summary = stringResource(R.string.settings_info_card_summary),
                enterIndex = 0,
            ) {
                row { shape ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(groupRowColor())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.preview),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AppInfoCard(apk = rememberSampleApk(), settings = card, elevated = true)
                        LayoutPicker(card.layout) { layout -> updateCard { it.copy(layout = layout) } }
                    }
                }
                cardToggles.forEach { toggle ->
                    row { shape ->
                        SwitchRow(
                            shape = shape,
                            title = stringResource(toggle.title),
                            subtitle = toggle.subtitle?.let { stringResource(it) },
                            checked = toggle.get(card),
                            onCheckedChange = { checked -> updateCard { toggle.set(it, checked) } },
                        )
                    }
                }
            }

            SettingsGroup(
                title = stringResource(R.string.settings_file_manager),
                icon = R.drawable.ic_folder,
                summary = stringResource(R.string.settings_file_manager_summary),
                enterIndex = 4,
            ) {
                row { shape ->
                    RadioRow(
                        shape = shape,
                        title = stringResource(R.string.file_manager_system),
                        subtitle = stringResource(R.string.file_manager_system_summary),
                        selected = selected == FileManagerChoice.SystemPicker,
                        onSelect = { onUpdate { it.copy(fileManager = FileManagerChoice.SystemPicker) } },
                    )
                }
                row { shape ->
                    RadioRow(
                        shape = shape,
                        title = stringResource(R.string.file_manager_ask),
                        subtitle = stringResource(R.string.file_manager_ask_summary),
                        selected = selected == FileManagerChoice.AskEveryTime,
                        onSelect = { onUpdate { it.copy(fileManager = FileManagerChoice.AskEveryTime) } },
                    )
                }
                when {
                    fileManagers == null -> row { shape ->
                        SettingRow(
                            title = stringResource(R.string.file_manager_searching),
                            subtitle = null,
                            shape = shape,
                            leading = { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp) },
                        )
                    }
                    fileManagers.isEmpty() && customChoice == null -> row { shape ->
                        SettingRow(
                            title = stringResource(R.string.file_manager_none_found),
                            subtitle = null,
                            shape = shape,
                        )
                    }
                    else -> fileManagers.forEach { app ->
                        row { shape ->
                            RadioRow(
                                shape = shape,
                                title = app.label,
                                subtitle = browseHint(app),
                                selected = app.choice.isSameApp(selected),
                                onSelect = { onUpdate { it.copy(fileManager = app.choice) } },
                                leading = { FileManagerIcon(app.icon) },
                            )
                        }
                    }
                }
                if (customChoice != null) {
                    row { shape ->
                        RadioRow(
                            shape = shape,
                            title = customChoice.label.ifEmpty { customChoice.packageName },
                            subtitle = stringResource(R.string.file_manager_browse_summary),
                            selected = true,
                            onSelect = {},
                            leading = { FileManagerIcon(rememberAppIcon(customChoice.packageName)) },
                        )
                    }
                }
                row { shape ->
                    SettingRow(
                        title = stringResource(R.string.file_manager_other),
                        subtitle = stringResource(R.string.file_manager_other_summary),
                        shape = shape,
                        modifier = Modifier.clickable(role = Role.Button) { showAllApps = true },
                        trailing = {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }

            SettingsGroup(
                title = stringResource(R.string.settings_repository),
                icon = R.drawable.ic_code,
                summary = stringResource(R.string.settings_repository_summary),
                enterIndex = 8,
            ) {
                repositoryLinks.forEach { link ->
                    row { shape ->
                        SettingRow(
                            title = stringResource(link.title),
                            subtitle = stringResource(link.subtitle),
                            shape = shape,
                            modifier = Modifier.clickable(role = Role.Button) {
                                runCatching { uriHandler.openUri(REPOSITORY_URL + link.path) }
                            },
                            leading = {
                                Icon(
                                    painter = painterResource(link.icon),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailing = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_open_in_new),
                                    contentDescription = stringResource(R.string.opens_in_browser),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                        )
                    }
                }
            }

            SettingsGroup(
                title = stringResource(R.string.settings_about),
                icon = R.drawable.ic_info,
                enterIndex = 10,
            ) {
                row { shape ->
                    SettingRow(
                        title = stringResource(R.string.app_name),
                        subtitle = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                        shape = shape,
                    )
                }
            }
        }
    }
}

private const val REPOSITORY_URL = "https://github.com/nyphrux/APK-Installer"

private class RepositoryLink(
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    @DrawableRes val icon: Int,
    val path: String,
)

private val repositoryLinks = listOf(
    RepositoryLink(R.string.repository_source, R.string.repository_source_summary, R.drawable.ic_code, ""),
    RepositoryLink(R.string.repository_releases, R.string.repository_releases_summary, R.drawable.ic_apk, "/releases"),
    RepositoryLink(R.string.repository_issues, R.string.repository_issues_summary, R.drawable.ic_info, "/issues"),
)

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
private fun RadioRow(
    shape: Shape,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onSelect: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        shape = shape,
        highlighted = selected,
        leading = leading,
        trailing = { RadioButton(selected = selected, onClick = null) },
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    )
}

@Composable
private fun SwitchRow(shape: Shape, title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        shape = shape,
        trailing = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    )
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
