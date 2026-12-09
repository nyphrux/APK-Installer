package com.example.apkinstaller

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which app opens when the user taps "Choose APK". */
sealed interface FileManagerChoice {
    /** Android's built-in document picker (the Files app). */
    data object SystemPicker : FileManagerChoice

    /** Show Android's app chooser with every file manager that can pick a file. */
    data object AskEveryTime : FileManagerChoice

    /**
     * A specific installed app. With [browse], the app is opened and the user opens an APK from it;
     * otherwise it's asked to pick a file and return it. [label] is kept to show in settings.
     */
    data class App(
        val packageName: String,
        val activityName: String,
        val browse: Boolean = false,
        val label: String = "",
    ) : FileManagerChoice {
        fun isSameApp(other: FileManagerChoice): Boolean =
            other is App && other.packageName == packageName && other.activityName == activityName
    }
}

enum class CardLayout { Detailed, Compact }

/** What the app info card shows about the selected APK. */
data class InfoCardSettings(
    val layout: CardLayout = CardLayout.Detailed,
    val showIcon: Boolean = true,
    val showInstallStatus: Boolean = true,
    val showFileName: Boolean = true,
    val showSize: Boolean = true,
    val showPackageName: Boolean = true,
    val showVersion: Boolean = true,
    val showSdk: Boolean = true,
    val showPermissions: Boolean = false,
)

enum class ThemeMode { System, Light, Dark }

/** Accent colors for when dynamic color is off. [hue] is in degrees. */
enum class AccentColor(val hue: Float) { Green(140f), Blue(215f), Purple(270f), Orange(28f), Pink(330f), Teal(180f) }

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val accent: AccentColor = AccentColor.Green,
    val pureBlack: Boolean = false,
)

data class InstallerSettings(
    val confirmBeforeInstall: Boolean = false,
    val deleteCacheAfterInstall: Boolean = true,
    /** Android 12+: update apps this installer installed without the system prompt. */
    val skipUpdatePrompt: Boolean = false,
)

data class AppSettings(
    val fileManager: FileManagerChoice = FileManagerChoice.SystemPicker,
    val infoCard: InfoCardSettings = InfoCardSettings(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val installer: InstallerSettings = InstallerSettings(),
)

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        save(updated)
        _settings.value = updated
    }

    private fun load(): AppSettings {
        val defaults = InfoCardSettings()
        val look = AppearanceSettings()
        val install = InstallerSettings()
        return AppSettings(
            fileManager = decodeFileManager(prefs.getString(KEY_FILE_MANAGER, null)),
            infoCard = InfoCardSettings(
                layout = CardLayout.entries.firstOrNull { it.name == prefs.getString(KEY_LAYOUT, null) }
                    ?: defaults.layout,
                showIcon = prefs.getBoolean(KEY_ICON, defaults.showIcon),
                showInstallStatus = prefs.getBoolean(KEY_STATUS, defaults.showInstallStatus),
                showFileName = prefs.getBoolean(KEY_FILE_NAME, defaults.showFileName),
                showSize = prefs.getBoolean(KEY_SIZE, defaults.showSize),
                showPackageName = prefs.getBoolean(KEY_PACKAGE, defaults.showPackageName),
                showVersion = prefs.getBoolean(KEY_VERSION, defaults.showVersion),
                showSdk = prefs.getBoolean(KEY_SDK, defaults.showSdk),
                showPermissions = prefs.getBoolean(KEY_PERMISSIONS, defaults.showPermissions),
            ),
            appearance = AppearanceSettings(
                themeMode = ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY_THEME_MODE, null) }
                    ?: look.themeMode,
                dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, look.dynamicColor),
                accent = AccentColor.entries.firstOrNull { it.name == prefs.getString(KEY_ACCENT, null) } ?: look.accent,
                pureBlack = prefs.getBoolean(KEY_PURE_BLACK, look.pureBlack),
            ),
            installer = InstallerSettings(
                confirmBeforeInstall = prefs.getBoolean(KEY_CONFIRM, install.confirmBeforeInstall),
                deleteCacheAfterInstall = prefs.getBoolean(KEY_DELETE_CACHE, install.deleteCacheAfterInstall),
                skipUpdatePrompt = prefs.getBoolean(KEY_SKIP_PROMPT, install.skipUpdatePrompt),
            ),
        )
    }

    private fun save(settings: AppSettings) {
        val card = settings.infoCard
        prefs.edit {
            putString(KEY_FILE_MANAGER, encodeFileManager(settings.fileManager))
            putString(KEY_FILE_MANAGER_LABEL, (settings.fileManager as? FileManagerChoice.App)?.label)
            putString(KEY_LAYOUT, card.layout.name)
            putBoolean(KEY_ICON, card.showIcon)
            putBoolean(KEY_STATUS, card.showInstallStatus)
            putBoolean(KEY_FILE_NAME, card.showFileName)
            putBoolean(KEY_SIZE, card.showSize)
            putBoolean(KEY_PACKAGE, card.showPackageName)
            putBoolean(KEY_VERSION, card.showVersion)
            putBoolean(KEY_SDK, card.showSdk)
            putBoolean(KEY_PERMISSIONS, card.showPermissions)
            putString(KEY_THEME_MODE, settings.appearance.themeMode.name)
            putBoolean(KEY_DYNAMIC_COLOR, settings.appearance.dynamicColor)
            putString(KEY_ACCENT, settings.appearance.accent.name)
            putBoolean(KEY_PURE_BLACK, settings.appearance.pureBlack)
            putBoolean(KEY_CONFIRM, settings.installer.confirmBeforeInstall)
            putBoolean(KEY_DELETE_CACHE, settings.installer.deleteCacheAfterInstall)
            putBoolean(KEY_SKIP_PROMPT, settings.installer.skipUpdatePrompt)
        }
    }

    private fun encodeFileManager(choice: FileManagerChoice): String = when (choice) {
        FileManagerChoice.SystemPicker -> "system"
        FileManagerChoice.AskEveryTime -> "ask"
        is FileManagerChoice.App ->
            "${if (choice.browse) "browse" else "app"}:${choice.packageName}/${choice.activityName}"
    }

    private fun decodeFileManager(value: String?): FileManagerChoice = when {
        value == "ask" -> FileManagerChoice.AskEveryTime
        value != null && (value.startsWith("app:") || value.startsWith("browse:")) -> {
            val browse = value.startsWith("browse:")
            val parts = value.substringAfter(':').split('/', limit = 2)
            if (parts.size == 2) {
                FileManagerChoice.App(parts[0], parts[1], browse, prefs.getString(KEY_FILE_MANAGER_LABEL, null).orEmpty())
            } else {
                FileManagerChoice.SystemPicker
            }
        }
        else -> FileManagerChoice.SystemPicker
    }

    private companion object {
        const val KEY_FILE_MANAGER = "file_manager"
        const val KEY_FILE_MANAGER_LABEL = "file_manager_label"
        const val KEY_LAYOUT = "card_layout"
        const val KEY_ICON = "card_icon"
        const val KEY_STATUS = "card_install_status"
        const val KEY_FILE_NAME = "card_file_name"
        const val KEY_SIZE = "card_size"
        const val KEY_PACKAGE = "card_package"
        const val KEY_VERSION = "card_version"
        const val KEY_SDK = "card_sdk"
        const val KEY_PERMISSIONS = "card_permissions"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_ACCENT = "accent"
        const val KEY_PURE_BLACK = "pure_black"
        const val KEY_CONFIRM = "confirm_before_install"
        const val KEY_DELETE_CACHE = "delete_cache_after_install"
        const val KEY_SKIP_PROMPT = "skip_update_prompt"
    }
}
