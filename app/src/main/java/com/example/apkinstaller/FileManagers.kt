package com.example.apkinstaller

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap

const val APK_MIME_TYPE = "application/vnd.android.package-archive"

// Some file managers report APKs as generic binary files. Split APK bundles are zip files.
private val APK_MIME_TYPES = arrayOf(
    APK_MIME_TYPE,
    "application/octet-stream",
    "application/zip",
    "application/x-zip-compressed",
    "application/vnd.apkm",
    "application/xapk-package-archive",
)

/** An installed app that can be used to choose an APK. */
data class FileManagerApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Bitmap?,
    /** True if the app is opened to browse, rather than asked to pick a file and return it. */
    val browse: Boolean,
) {
    val choice: FileManagerChoice.App
        get() = FileManagerChoice.App(packageName, activityName, browse, label)
}

object FileManagers {

    /** Android's built-in document picker. */
    fun systemPickerIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, APK_MIME_TYPES)
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)

    /** Asks a file manager to pick APKs and return them. Apps that don't support picking several return one. */
    fun pickIntent(choice: FileManagerChoice.App): Intent = Intent(Intent.ACTION_GET_CONTENT)
        .setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, APK_MIME_TYPES)
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        .setClassName(choice.packageName, choice.activityName)

    /** Opens a file manager so the user can open an APK from it with this app. */
    fun browseIntent(choice: FileManagerChoice.App): Intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(choice.packageName, choice.activityName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * File managers on the device. Apps that can pick a file and return it come first; apps that
     * only browse folders are listed as browse apps. The system picker is left out, because it has
     * its own option, and so is this app.
     */
    fun installed(context: Context): List<FileManagerApp> {
        val pm = context.packageManager
        val excluded = pm.queryActivities(systemPickerIntent()).mapTo(HashSet()) { it.activityInfo.packageName }
        excluded += context.packageName

        val pickers = LinkedHashMap<String, ActivityInfo>()
        for (intent in pickQueries()) {
            for (info in pm.queryActivities(intent)) {
                val activity = info.activityInfo
                if (activity.packageName !in excluded) pickers.putIfAbsent(activity.packageName, activity)
            }
        }

        val browsers = LinkedHashMap<String, ActivityInfo>()
        for (intent in browseQueries()) {
            for (info in pm.queryActivities(intent)) {
                val pkg = info.activityInfo.packageName
                if (pkg in excluded || pkg in pickers || pkg in browsers) continue
                launcherActivity(pm, pkg)?.let { browsers[pkg] = it }
            }
        }

        val apps = pickers.values.map { it.toApp(pm, browse = false) } +
            browsers.values.map { it.toApp(pm, browse = true) }
        return apps.sortedBy { it.label.lowercase() }
    }

    /** Every app with a launcher icon, for file managers that announce nothing Android can find. */
    fun allApps(context: Context): List<FileManagerApp> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryActivities(launcher, defaultOnly = false)
            .asSequence()
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { it.toApp(pm, browse = true) }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /** False if the chosen app has been uninstalled. */
    fun isAvailable(context: Context, choice: FileManagerChoice.App): Boolean = try {
        context.packageManager.getApplicationInfoCompat(choice.packageName)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun pickQueries(): List<Intent> = buildList {
        for (type in listOf(APK_MIME_TYPE, "application/octet-stream")) {
            add(Intent(Intent.ACTION_GET_CONTENT).setType(type))
            add(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type))
            add(Intent(Intent.ACTION_PICK).setType(type))
        }
    }

    private fun browseQueries(): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_FILES))
        }
        for (type in listOf("resource/folder", "inode/directory", "vnd.android.document/directory", "x-directory/normal")) {
            add(Intent(Intent.ACTION_VIEW).setType(type))
        }
    }

    private fun launcherActivity(pm: PackageManager, packageName: String): ActivityInfo? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName)
        return pm.queryActivities(intent, defaultOnly = false).firstOrNull()?.activityInfo
    }

    private fun ActivityInfo.toApp(pm: PackageManager, browse: Boolean) = FileManagerApp(
        packageName = packageName,
        activityName = name,
        label = (if (browse) applicationInfo.loadLabel(pm) else loadLabel(pm)).toString(),
        icon = runCatching { loadIcon(pm).toBitmap(ICON_SIZE_PX, ICON_SIZE_PX) }.getOrNull(),
        browse = browse,
    )

    private fun PackageManager.queryActivities(intent: Intent, defaultOnly: Boolean = true): List<ResolveInfo> {
        val flags = if (defaultOnly) PackageManager.MATCH_DEFAULT_ONLY else 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            queryIntentActivities(intent, flags)
        }
    }

    private fun PackageManager.getApplicationInfoCompat(packageName: String) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            getApplicationInfo(packageName, 0)
        }

    private const val ICON_SIZE_PX = 96
}
