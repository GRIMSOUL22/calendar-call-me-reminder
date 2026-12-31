package com.calendarcallmereminder.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed class UpdateLaunchResult {
    data object LaunchedInstaller : UpdateLaunchResult()
    data object NeedsInstallPermission : UpdateLaunchResult()
    data class Error(val message: String) : UpdateLaunchResult()
}

object ApkUpdater {

    suspend fun launchUpdateFromUri(context: Context, apkUri: Uri): UpdateLaunchResult = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                return@withContext UpdateLaunchResult.NeedsInstallPermission
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "update.apk")

            val input = context.contentResolver.openInputStream(apkUri)
                ?: return@withContext UpdateLaunchResult.Error("Could not open the selected APK file.")

            input.use { inStream ->
                apkFile.outputStream().use { outStream ->
                    inStream.copyTo(outStream)
                }
            }

            if (!apkFile.exists() || apkFile.length() == 0L) {
                return@withContext UpdateLaunchResult.Error("Selected file is empty.")
            }

            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }

            if (archiveInfo == null) {
                return@withContext UpdateLaunchResult.Error("This file is not a valid Android APK.")
            }

            if (archiveInfo.packageName != context.packageName) {
                return@withContext UpdateLaunchResult.Error(
                    "Wrong APK (${archiveInfo.packageName}). Please choose Calendar Call Me Reminder APK."
                )
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            withContext(Dispatchers.Main) {
                context.startActivity(installIntent)
            }

            UpdateLaunchResult.LaunchedInstaller
        } catch (e: Exception) {
            UpdateLaunchResult.Error(e.message ?: "Failed to open installer.")
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }
}
