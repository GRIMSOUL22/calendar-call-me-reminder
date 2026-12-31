package com.calendarcallmereminder.app.call

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process

enum class PhoneScreenState {
    LOCKED_OR_OFF,
    HOME_SCREEN,
    OUR_APP,
    OTHER_APP
}

object ForegroundDetector {

    fun detect(context: Context): PhoneScreenState {
        val powerManager = context.getSystemService(PowerManager::class.java)
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)

        if (!powerManager.isInteractive || keyguardManager.isKeyguardLocked) {
            return PhoneScreenState.LOCKED_OR_OFF
        }

        if (!hasUsageStatsPermission(context)) {
            // Without usage access we cannot tell home screen from another app;
            // default safely to popup notification instead of hijacking another app.
            return PhoneScreenState.OTHER_APP
        }

        val foregroundPkg = findForegroundPackage(context) ?: return PhoneScreenState.OTHER_APP

        if (foregroundPkg == context.packageName) {
            return PhoneScreenState.OUR_APP
        }

        val launcherPackages = getLauncherPackages(context)
        return if (foregroundPkg in launcherPackages) {
            PhoneScreenState.HOME_SCREEN
        } else {
            PhoneScreenState.OTHER_APP
        }
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun getLauncherPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = pm.queryIntentActivities(homeIntent, 0)
        val packages = resolved.mapNotNull { it.activityInfo?.packageName }.toMutableSet()

        // Also include the currently selected default home launcher
        pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
            ?.let { packages.add(it) }

        return packages
    }

    private fun findForegroundPackage(context: Context): String? {
        val usageStatsManager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val endTime = System.currentTimeMillis()
        // Look back up to 10 minutes first to catch idle home screen sessions
        val startTime = endTime - 10 * 60 * 1000L

        val events = usageStatsManager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()
        var lastPkg: String? = null
        var lastTimestamp = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResume = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                @Suppress("DEPRECATION")
                (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
            if (isResume && event.timeStamp >= lastTimestamp && !event.packageName.isNullOrBlank()) {
                val pkg = event.packageName
                // Ignore transient system UI overlays so they don't hide the active launcher/app
                if (pkg != "com.android.systemui" && pkg != "android") {
                    lastTimestamp = event.timeStamp
                    lastPkg = pkg
                }
            }
        }

        if (lastPkg != null) return lastPkg

        // Fallback if no event fired in the last 10 minutes (e.g., sitting on home screen)
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            endTime - 60 * 60 * 1000L,
            endTime
        )
        return stats
            ?.filter { it.packageName != "com.android.systemui" && it.packageName != "android" }
            ?.maxByOrNull { it.lastTimeUsed }
            ?.packageName
    }
}
