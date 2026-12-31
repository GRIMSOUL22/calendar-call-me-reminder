package com.calendarcallmereminder.app.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat

class CallAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CallConstants.ACTION_TEST_CALL_ALARM) return

        val powerManager = context.getSystemService(PowerManager::class.java)
        val handoffWakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "CalendarCallMeReminder:AlarmHandoff"
        ).apply {
            setReferenceCounted(false)
            acquire(10_000L)
        }

        CallScheduler.clearScheduledTestCallTime(context)

        val title = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "Test Reminder Call"
        val serviceIntent = Intent(context, IncomingCallService::class.java).apply {
            action = CallConstants.ACTION_START_CALL
            putExtra(CallConstants.EXTRA_TITLE, title)
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            if (handoffWakeLock.isHeld) {
                handoffWakeLock.release()
            }
        }
    }
}
