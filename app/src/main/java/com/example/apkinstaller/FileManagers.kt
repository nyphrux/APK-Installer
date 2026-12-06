package com.example.apkinstaller

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap

const val APK_MIME_TYPE = "application/vnd.android.package-archive"

// Some file managers report APKs as generic binary files.
private val APK_MIME_TYPES = arrayOf(APK_MIME_TYPE, "application/octet-stream")

/** An installed app that can pick a file for this one. */
data class FileManagerApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Bitmap?,
)

object FileManagers {

    /** Android's built-in document picker. */
    fun systemPickerIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, APK_MIME_TYPES)

    private fun getContentIntent(): Intent = Intent(Intent.ACTION_GET_CONTENT).setType(APK_MIME_TYPE)

    /** The intent that opens the file manager the user chose in settings. */
    fun pickerIntent(choice: FileManagerChoice, chooserTitle: CharSequence): Intent = when (choice) {
        FileManagerChoice.SystemPicker -> systemPickerIntent()
        FileManagerChoice.AskEveryTime -> Intent.createChooser(
            getContentIntent().addCategory(Intent.CATEGORY_OPENABLE),
            chooserTitle,
        )
        is FileManagerChoice.App -> getContentIntent().setClassName(choice.packageName, choice.activityName)
    }

    /**
     * Third-party apps that can pick an APK. The system picker is left out, because it has its own
     * option, and so is this app.
     */
    fun installed(context: Context): List<FileManagerApp> {
        val pm = context.packageManager
        val systemPickers = pm.queryActivities(systemPickerIntent()).mapTo(HashSet()) { it.activityInfo.packageName }
        return pm.queryActivities(getContentIntent())
            .asSequence()
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName && it.packageName !in systemPickers }
            .distinctBy { it.packageName to it.name }
            .map { info ->
                FileManagerApp(
                    packageName = info.packageName,
                    activityName = info.name,
                    label = info.loadLabel(pm).toString(),
                    icon = runCatching { info.loadIcon(pm).toBitmap(ICON_SIZE_PX, ICON_SIZE_PX) }.getOrNull(),
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private fun PackageManager.queryActivities(intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }

    private const val ICON_SIZE_PX = 96
}
