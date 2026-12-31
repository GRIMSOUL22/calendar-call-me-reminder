package com.calendarcallmereminder.app.call

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.calendarcallmereminder.app.MainActivity
import com.calendarcallmereminder.app.data.db.CallMeDatabase
import com.calendarcallmereminder.app.data.db.CalendarItemEntity
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.db.ScheduledAlarmKeyEntity
import com.calendarcallmereminder.app.data.model.CalendarItemType
import com.calendarcallmereminder.app.data.model.ReminderStatus
import com.calendarcallmereminder.app.domain.CollegeNotificationCalculator
import java.time.LocalDate

object CallScheduler {

    private const val TEST_ALARM_REQUEST_CODE = 2001
    private const val REMINDER_REQUEST_CODE_BASE = 20_000

    fun reminderRequestCode(reminderId: Long): Int {
        return REMINDER_REQUEST_CODE_BASE + (reminderId.toInt() and 0x0FFF_FFFF) % 70_000
    }

    fun scheduleTestCallInOneMinute(context: Context): Long {
        val triggerAtMs = System.currentTimeMillis() + CallConstants.TEST_CALL_DELAY_MS
        val alarmIntent = Intent(context, CallAlarmReceiver::class.java).apply {
            action = CallConstants.ACTION_TEST_CALL_ALARM
            putExtra(CallConstants.EXTRA_REMINDER_ID, CallConstants.TEST_REMINDER_ID)
            putExtra(CallConstants.EXTRA_TITLE, "Test Reminder Call")
            putExtra(CallConstants.EXTRA_NOTE, "Step 1 call screen verification")
            putExtra(CallConstants.EXTRA_CALL_STYLE, true)
            putExtra(CallConstants.EXTRA_TRIGGER_TIME_MS, triggerAtMs)
        }
        val operation = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST_CODE,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarm(context, triggerAtMs, operation, useAlarmClock = true)
        saveNextTestCallTime(context, triggerAtMs)
        return triggerAtMs
    }

    fun scheduleReminderAlarm(context: Context, reminder: ReminderEntity) {
        if (reminder.status != ReminderStatus.ACTIVE.name) {
            cancelReminderAlarm(context, reminder.id)
            return
        }
        val triggerAtMs = reminder.nextRetryAtMillis ?: reminder.scheduledAtMillis
        if (triggerAtMs <= System.currentTimeMillis() - 10_000L) {
            return
        }

        val alarmIntent = Intent(context, CallAlarmReceiver::class.java).apply {
            action = CallConstants.ACTION_REMINDER_ALARM
            putExtra(CallConstants.EXTRA_REMINDER_ID, reminder.id)
            putExtra(CallConstants.EXTRA_TITLE, reminder.title)
            putExtra(CallConstants.EXTRA_NOTE, reminder.note)
            putExtra(CallConstants.EXTRA_CALL_STYLE, reminder.callStyle)
            putExtra(CallConstants.EXTRA_TRIGGER_TIME_MS, triggerAtMs)
        }
        val operation = PendingIntent.getBroadcast(
            context,
            reminderRequestCode(reminder.id),
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Call-style reminders always use setAlarmClock (highest reliability on OPPO ColorOS).
        scheduleExactAlarm(context, triggerAtMs, operation, useAlarmClock = reminder.callStyle)
    }

    fun cancelReminderAlarm(context: Context, reminderId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, CallAlarmReceiver::class.java).apply {
            action = CallConstants.ACTION_REMINDER_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reminderRequestCode(reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    suspend fun rescheduleCollegeNotificationsForItem(
        context: Context,
        db: CallMeDatabase,
        item: CalendarItemEntity
    ) {
        cancelCollegeNotificationsForItem(context, db, item.id)
        if (!item.notificationsEnabled) return

        val startDate = runCatching { LocalDate.parse(item.startDateIso) }.getOrNull() ?: return
        val endDate = runCatching { LocalDate.parse(item.endDateIso) }.getOrNull() ?: startDate
        val type = CalendarItemType.fromName(item.itemType)
        val planned = CollegeNotificationCalculator.computeNotifications(
            startDate = startDate,
            endDate = endDate,
            itemType = type,
            nowMillis = System.currentTimeMillis()
        )

        if (planned.isEmpty()) return

        val keysToStore = mutableListOf<ScheduledAlarmKeyEntity>()
        for (entry in planned) {
            val requestCode = CollegeNotificationCalculator.buildRequestCode(item.id, entry.date, entry.hour)
            val intent = Intent(context, CollegeNotificationReceiver::class.java).apply {
                action = CallConstants.ACTION_COLLEGE_ALARM
                putExtra(CallConstants.EXTRA_CALENDAR_ITEM_ID, item.id)
                putExtra(CallConstants.EXTRA_TITLE, item.title)
                putExtra(CallConstants.EXTRA_NOTE, item.note)
                putExtra(CallConstants.EXTRA_COLLEGE_LABEL, entry.label)
                putExtra(CallConstants.EXTRA_CALL_STYLE, item.callStyle)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleExactAlarm(context, entry.triggerAtMillis, pi, useAlarmClock = item.callStyle)
            keysToStore.add(
                ScheduledAlarmKeyEntity(
                    requestCode = requestCode,
                    calendarItemId = item.id,
                    triggerAtMillis = entry.triggerAtMillis
                )
            )
        }

        db.scheduledAlarmKeyDao().insertAll(keysToStore)
    }

    suspend fun cancelCollegeNotificationsForItem(
        context: Context,
        db: CallMeDatabase,
        itemId: Long
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val existingKeys = db.scheduledAlarmKeyDao().getForItem(itemId)
        for (key in existingKeys) {
            val intent = Intent(context, CollegeNotificationReceiver::class.java).apply {
                action = CallConstants.ACTION_COLLEGE_ALARM
            }
            val pi = PendingIntent.getBroadcast(
                context,
                key.requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        db.scheduledAlarmKeyDao().deleteForItem(itemId)
    }

    suspend fun cancelAllCollegeNotifications(context: Context, db: CallMeDatabase) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val allKeys = db.scheduledAlarmKeyDao().getAllSync()
        for (key in allKeys) {
            val intent = Intent(context, CollegeNotificationReceiver::class.java).apply {
                action = CallConstants.ACTION_COLLEGE_ALARM
            }
            val pi = PendingIntent.getBroadcast(
                context,
                key.requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        db.scheduledAlarmKeyDao().deleteAll()
    }

    private fun scheduleExactAlarm(
        context: Context,
        triggerAtMs: Long,
        operation: PendingIntent,
        useAlarmClock: Boolean
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            try {
                if (useAlarmClock) {
                    val showIntent = PendingIntent.getActivity(
                        context,
                        TEST_ALARM_REQUEST_CODE + 1,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(triggerAtMs, showIntent),
                        operation
                    )
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        operation
                    )
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
        }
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
