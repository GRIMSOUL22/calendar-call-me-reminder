package com.calendarcallmereminder.app.call

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.calendarcallmereminder.app.MainActivity

object CallScheduler {

    private const val TEST_ALARM_REQUEST_CODE = 2001

    fun scheduleTestCallInOneMinute(context: Context): Long {
        val triggerAtMs = System.currentTimeMillis() + CallConstants.TEST_CALL_DELAY_MS
        val alarmManager = context.getSystemService(AlarmManager::class.java)

        val alarmIntent = Intent(context, CallAlarmReceiver::class.java).apply {
            action = CallConstants.ACTION_TEST_CALL_ALARM
            putExtra(CallConstants.EXTRA_TITLE, "Test Reminder Call")
            putExtra(CallConstants.EXTRA_TRIGGER_TIME_MS, triggerAtMs)
        }
        val operation = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST_CODE,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            TEST_ALARM_REQUEST_CODE + 1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            try {
                // setAlarmClock is the highest-priority exact alarm API and reliably wakes OPPO ColorOS
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMs, showIntent),
                    operation
                )
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
        }

        saveNextTestCallTime(context, triggerAtMs)
        return triggerAtMs
    }

    fun getScheduledTestCallTime(context: Context): Long {
        val prefs = context.getSharedPreferences(CallConstants.PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getLong(CallConstants.KEY_NEXT_TEST_CALL_MS, 0L)
        return if (saved > System.currentTimeMillis()) saved else 0L
    }

    fun clearScheduledTestCallTime(context: Context) {
        saveNextTestCallTime(context, 0L)
    }

    private fun saveNextTestCallTime(context: Context, timeMs: Long) {
        context.getSharedPreferences(CallConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(CallConstants.KEY_NEXT_TEST_CALL_MS, timeMs)
            .apply()
    }

    fun saveLastCallResult(context: Context, result: String) {
        context.getSharedPreferences(CallConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(CallConstants.KEY_LAST_CALL_RESULT, result)
            .apply()
    }

    fun getLastCallResult(context: Context): String? {
        return context.getSharedPreferences(CallConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(CallConstants.KEY_LAST_CALL_RESULT, null)
    }
}
