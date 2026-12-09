package com.example.apkinstaller

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.resume

data class InstalledVersion(val versionName: String?, val versionCode: Long)

data class ApkDetails(
    val uri: Uri,
    /** A private copy of the APK, so installing doesn't read the source again. */
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
    val label: String,
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val icon: Bitmap?,
    val minSdk: Int?,
    val targetSdk: Int?,
    val permissions: List<String>,
    /** The version already on the device, or null if the app isn't installed. */
    val installed: InstalledVersion?,
)

enum class InstallStatus { New, Update, Reinstall, Downgrade }

val ApkDetails.installStatus: InstallStatus
    get() = when {
        installed == null -> InstallStatus.New
        versionCode > installed.versionCode -> InstallStatus.Update
        versionCode == installed.versionCode -> InstallStatus.Reinstall
        else -> InstallStatus.Downgrade
    }

/** Where an install is. */
sealed interface InstallStep {
    /**
     * Copying the APK into the install session, then waiting for Android to check it.
     * [progress] runs from 0 to 1.
     */
    data class Preparing(val progress: Float) : InstallStep

    /** Android is showing its confirmation screen. */
    data object AwaitingConfirmation : InstallStep

    /** Android is installing the app. */
    data object Installing : InstallStep
}

sealed interface InstallResult {
    data object Success : InstallResult
    data object Cancelled : InstallResult
    data class Failure(val message: String?) : InstallResult
}

class ApkInstaller(private val context: Context) {

    private val packageManager = context.packageManager
    private val packageInstaller = packageManager.packageInstaller
    private val cacheDir = File(context.cacheDir, "selected")

    fun canRequestInstalls(): Boolean = packageManager.canRequestPackageInstalls()

    /** Deletes copies left over from an earlier run. */
    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    /**
     * Copies the APK into the cache and reads its details. Returns null if the file is readable
     * but not a valid APK. [onProgress] gets a fraction from 0 to 1, or null if the size is unknown.
     */
    suspend fun readDetails(uri: Uri, onProgress: (Float?) -> Unit): ApkDetails? = withContext(Dispatchers.IO) {
        cacheDir.mkdirs()
        val file = File.createTempFile("selected", ".apk", cacheDir)
        try {
            copyToFile(uri, file, onProgress)
            val info = archiveInfo(file)
            val appInfo = info?.applicationInfo
            if (info == null) {
                file.delete()
                return@withContext null
            }
            // Archive info has no install location, so point it at the file to load its resources.
            appInfo?.sourceDir = file.path
            appInfo?.publicSourceDir = file.path
            ApkDetails(
                uri = uri,
                file = file,
                fileName = displayName(uri) ?: uri.lastPathSegment.orEmpty(),
                sizeBytes = file.length(),
                label = appInfo?.loadLabel(packageManager)?.toString() ?: info.packageName,
                packageName = info.packageName,
                versionName = info.versionName,
                versionCode = PackageInfoCompat.getLongVersionCode(info),
                icon = appInfo?.let { runCatching { it.loadIcon(packageManager).toBitmap(ICON_SIZE_PX, ICON_SIZE_PX) }.getOrNull() },
                minSdk = appInfo?.minSdkVersion,
                targetSdk = appInfo?.targetSdkVersion,
                permissions = info.requestedPermissions?.toList().orEmpty(),
                installed = installedVersion(info.packageName),
            )
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }

    fun discard(apk: ApkDetails) {
        apk.file.delete()
    }

    fun installedVersion(packageName: String): InstalledVersion? = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        InstalledVersion(info.versionName, PackageInfoCompat.getLongVersionCode(info))
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    fun launchIntent(packageName: String): Intent? = packageManager.getLaunchIntentForPackage(packageName)

    /**
     * Installs [apk]. With [skipUpdatePrompt] on Android 12+, Android may skip its confirmation for
     * an update to an app this installer installed; it still asks in every other case.
     */
    suspend fun install(apk: ApkDetails, skipUpdatePrompt: Boolean = false, onStep: (InstallStep) -> Unit): InstallResult {
        var sessionId: Int? = null
        try {
            onStep(InstallStep.Preparing(0f))
            sessionId = withContext(Dispatchers.IO) {
                // The system can clear the cache while the app is in the background.
                if (!apk.file.exists()) copyToFile(apk.uri, apk.file) {}
                writeSession(apk.file, skipUpdatePrompt) { onStep(InstallStep.Preparing(it)) }
            }
            return commitAndAwait(sessionId, onStep)
        } catch (e: CancellationException) {
            sessionId?.let { runCatching { packageInstaller.abandonSession(it) } }
            throw e
        }
    }

    private suspend fun writeSession(file: File, skipUpdatePrompt: Boolean, onProgress: (Float) -> Unit): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(file.length())
            if (skipUpdatePrompt && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = packageInstaller.createSession(params)
        try {
            packageInstaller.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("base.apk", 0, file.length()).use { output ->
                        copyWithProgress(input, output, file.length()) { fraction ->
                            session.setStagingProgress(fraction)
                            onProgress(fraction)
                        }
                        session.fsync(output)
                    }
                }
            }
        } catch (e: Throwable) {
            runCatching { packageInstaller.abandonSession(sessionId) }
            throw e
        }
        return sessionId
    }

    private suspend fun commitAndAwait(sessionId: Int, onStep: (InstallStep) -> Unit): InstallResult =
        suspendCancellableCoroutine { continuation ->
            val action = "${context.packageName}.INSTALL_RESULT.$sessionId"
            var awaitingConfirmation = false
            lateinit var cleanUp: () -> Unit

            // Tells the UI when Android starts installing after the user confirms.
            val sessionCallback = object : PackageInstaller.SessionCallback() {
                override fun onCreated(id: Int) = Unit
                override fun onBadgingChanged(id: Int) = Unit
                override fun onFinished(id: Int, success: Boolean) = Unit
                override fun onActiveChanged(id: Int, active: Boolean) {
                    if (active) onInstallerProgress(id)
                }
                override fun onProgressChanged(id: Int, progress: Float) = onInstallerProgress(id)

                private fun onInstallerProgress(id: Int) {
                    if (id == sessionId && awaitingConfirmation) {
                        awaitingConfirmation = false
                        onStep(InstallStep.Installing)
                    }
                }
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val result = when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            // The system holds the session until the user answers its dialog,
                            // then sends another broadcast with the final status.
                            val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                            if (confirm != null) {
                                awaitingConfirmation = true
                                onStep(InstallStep.AwaitingConfirmation)
                                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                return
                            }
                            InstallResult.Failure(null)
                        }
                        PackageInstaller.STATUS_SUCCESS -> InstallResult.Success
                        PackageInstaller.STATUS_FAILURE_ABORTED -> InstallResult.Cancelled
                        else -> InstallResult.Failure(
                            intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                        )
                    }
                    cleanUp()
                    if (continuation.isActive) continuation.resume(result)
                }
            }

            cleanUp = {
                runCatching { context.unregisterReceiver(receiver) }
                runCatching { packageInstaller.unregisterSessionCallback(sessionCallback) }
            }

            // The PendingIntent is sent with this app's identity, so a non-exported receiver still gets it.
            ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            packageInstaller.registerSessionCallback(sessionCallback, Handler(Looper.getMainLooper()))
            continuation.invokeOnCancellation { cleanUp() }

            // FLAG_MUTABLE lets the installer add the status extras. Android 14+ rejects mutable
            // PendingIntents with implicit intents, so the intent is scoped to this package.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pendingIntent = PendingIntent.getBroadcast(
                context, sessionId, Intent(action).setPackage(context.packageName), flags
            )
            try {
                packageInstaller.openSession(sessionId).use { it.commit(pendingIntent.intentSender) }
            } catch (e: Exception) {
                cleanUp()
                continuation.resume(InstallResult.Failure(e.message))
            }
        }

    private suspend fun copyToFile(uri: Uri, file: File, onProgress: (Float?) -> Unit) {
        val total = sizeOf(uri)
        onProgress(if (total != null) 0f else null)
        val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
        input.use { source ->
            file.outputStream().use { target ->
                copyWithProgress(source, target, total) { onProgress(it) }
            }
        }
    }

    /** Copies [input] to [output], reporting each whole percent when [total] is known. */
    private suspend fun copyWithProgress(input: InputStream, output: OutputStream, total: Long?, onProgress: (Float) -> Unit) {
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        var copied = 0L
        var lastPercent = -1
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            copied += read
            if (total != null && total > 0) {
                val percent = (copied * 100 / total).toInt().coerceAtMost(100)
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent / 100f)
                }
            }
        }
    }

    private fun archiveInfo(file: File): PackageInfo? {
        val flags = PackageManager.GET_PERMISSIONS
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(file.path, flags)
        }
    }

    private fun displayName(uri: Uri): String? = queryColumn(uri, OpenableColumns.DISPLAY_NAME) { getString(it) }

    private fun sizeOf(uri: Uri): Long? = queryColumn(uri, OpenableColumns.SIZE) { getLong(it) }?.takeIf { it > 0 }

    private fun <T> queryColumn(uri: Uri, column: String, read: android.database.Cursor.(Int) -> T): T? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(column)
                if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.read(index) else null
            }
        }.getOrNull()

    private companion object {
        const val ICON_SIZE_PX = 192
        const val COPY_BUFFER_SIZE = 64 * 1024
    }
}
