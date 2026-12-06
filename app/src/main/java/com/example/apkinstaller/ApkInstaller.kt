package com.example.apkinstaller

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import kotlin.coroutines.resume

data class ApkDetails(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val label: String,
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
)

sealed interface InstallResult {
    data object Success : InstallResult
    data object Cancelled : InstallResult
    data class Failure(val message: String?) : InstallResult
}

class ApkInstaller(private val context: Context) {

    private val packageManager = context.packageManager
    private val packageInstaller = packageManager.packageInstaller

    fun canRequestInstalls(): Boolean = packageManager.canRequestPackageInstalls()

    /** Returns null if the file is readable but not a valid APK. */
    suspend fun readDetails(uri: Uri): ApkDetails? = withContext(Dispatchers.IO) {
        val file = copyToCache(uri)
        try {
            val info = archiveInfo(file) ?: return@withContext null
            // Archive info has no install location, so point it at the file to resolve the label.
            val label = info.applicationInfo?.run {
                sourceDir = file.path
                publicSourceDir = file.path
                loadLabel(packageManager).toString()
            } ?: info.packageName
            ApkDetails(
                uri = uri,
                fileName = displayName(uri) ?: uri.lastPathSegment.orEmpty(),
                sizeBytes = file.length(),
                label = label,
                packageName = info.packageName,
                versionName = info.versionName,
                versionCode = PackageInfoCompat.getLongVersionCode(info),
            )
        } finally {
            file.delete()
        }
    }

    suspend fun install(uri: Uri): InstallResult {
        var sessionId: Int? = null
        try {
            sessionId = withContext(Dispatchers.IO) {
                val file = copyToCache(uri)
                try {
                    writeSession(file)
                } finally {
                    file.delete()
                }
            }
            return commitAndAwait(sessionId)
        } catch (e: CancellationException) {
            sessionId?.let { runCatching { packageInstaller.abandonSession(it) } }
            throw e
        }
    }

    private fun writeSession(file: File): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setSize(file.length()) }
        val sessionId = packageInstaller.createSession(params)
        try {
            packageInstaller.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("base.apk", 0, file.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
            }
        } catch (e: Exception) {
            packageInstaller.abandonSession(sessionId)
            throw e
        }
        return sessionId
    }

    private suspend fun commitAndAwait(sessionId: Int): InstallResult =
        suspendCancellableCoroutine { continuation ->
            val action = "${context.packageName}.INSTALL_RESULT.$sessionId"
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val result = when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            // The system holds the session until the user answers its dialog,
                            // then sends another broadcast with the final status.
                            val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                            if (confirm != null) {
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
                    runCatching { context.unregisterReceiver(this) }
                    if (continuation.isActive) continuation.resume(result)
                }
            }
            // The PendingIntent is sent with this app's identity, so a non-exported receiver still gets it.
            ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            continuation.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }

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
                runCatching { context.unregisterReceiver(receiver) }
                continuation.resume(InstallResult.Failure(e.message))
            }
        }

    private fun copyToCache(uri: Uri): File {
        val file = File.createTempFile("selected", ".apk", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
            input.use { source -> file.outputStream().use { source.copyTo(it) } }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return file
    }

    private fun archiveInfo(file: File): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(file.path, 0)
        }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
}
