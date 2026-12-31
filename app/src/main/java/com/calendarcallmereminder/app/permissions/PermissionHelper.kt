package com.calendarcallmereminder.app.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.calendarcallmereminder.app.call.CallConstants
import com.calendarcallmereminder.app.call.ForegroundDetector
import com.calendarcallmereminder.app.call.NotificationHelper

data class PermissionStatus(
    val notificationsAllowed: Boolean,
    val exactAlarmAllowed: Boolean,
    val fullScreenAlertAllowed: Boolean,
    val overlayAllowed: Boolean,
    val usageAccessAllowed: Boolean,
    val batteryUnrestricted: Boolean,
    val microphoneAllowed: Boolean,
    val installUnknownAppsAllowed: Boolean
)

object PermissionHelper {

    fun checkAll(context: Context): PermissionStatus {
        NotificationHelper.ensureCallChannel(context)

        val notificationsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val exactAlarmAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val fullScreenAlertAllowed = if (Build.VERSION.SDK_INT >= 34) {
            notificationManager.canUseFullScreenIntent()
        } else {
            val channel = notificationManager.getNotificationChannel(CallConstants.CALL_CHANNEL_ID)
            notificationsAllowed && (channel?.importance ?: 0) >= NotificationManager.IMPORTANCE_HIGH
        }

        val overlayAllowed = Settings.canDrawOverlays(context)
        val usageAccessAllowed = ForegroundDetector.hasUsageStatsPermission(context)

        val powerManager = context.getSystemService(PowerManager::class.java)
        val batteryUnrestricted = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        val microphoneAllowed = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val installUnknownAppsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

        return PermissionStatus(
            notificationsAllowed = notificationsAllowed,
            exactAlarmAllowed = exactAlarmAllowed,
            fullScreenAlertAllowed = fullScreenAlertAllowed,
            overlayAllowed = overlayAllowed,
            usageAccessAllowed = usageAccessAllowed,
            batteryUnrestricted = batteryUnrestricted,
            microphoneAllowed = microphoneAllowed,
            installUnknownAppsAllowed = installUnknownAppsAllowed
        )
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        startSafely(context, intent)
    }

    fun openCallChannelSettings(context: Context) {
        NotificationHelper.ensureCallChannel(context)
        if (Build.VERSION.SDK_INT >= 34) {
            val fullScreenIntent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            if (tryStart(context, fullScreenIntent)) return
        }
        val channelIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, CallConstants.CALL_CHANNEL_ID)
        }
        startSafely(context, channelIntent)
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            startSafely(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        startSafely(context, intent)
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        startSafely(context, intent)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        if (tryStart(context, requestIntent)) return

        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        startSafely(context, listIntent)
    }

    fun openOppoAutoStartSettings(context: Context) {
        val candidates = listOf(
            ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity"
            ),
            ComponentName(
                "com.oplus.safecenter",
                "com.oplus.safecenter.permission.startup.StartupAppListActivity"
            ),
            ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.startupapp.StartupAppListActivity"
            ),
            ComponentName(
                "com.oppo.safe",
                "com.oppo.safe.permission.startup.StartupAppListActivity"
            ),
            ComponentName(
                "com.coloros.oppoguardelf",
                "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity"
            )
        )

        for (component in candidates) {
            val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStart(context, intent)) return
        }

        openAppDetails(context)
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            startSafely(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openAppDetails(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        tryStart(context, intent)
    }

    private fun startSafely(context: Context, intent: Intent) {
        if (!tryStart(context, intent)) {
            openAppDetails(context)
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
