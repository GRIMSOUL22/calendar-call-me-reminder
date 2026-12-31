package com.calendarcallmereminder.app.call

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.calendarcallmereminder.app.MainActivity
import com.calendarcallmereminder.app.R
import com.calendarcallmereminder.app.data.ReminderEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != CallConstants.ACTION_TEST_CALL_ALARM && action != CallConstants.ACTION_REMINDER_ALARM) {
            return
        }

        val reminderId = intent.getLongExtra(
            CallConstants.EXTRA_REMINDER_ID,
            if (action == CallConstants.ACTION_TEST_CALL_ALARM) CallConstants.TEST_REMINDER_ID else 0L
        )
        val title = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "Reminder"
        val note = intent.getStringExtra(CallConstants.EXTRA_NOTE) ?: ""
        val callStyle = intent.getBooleanExtra(CallConstants.EXTRA_CALL_STYLE, true)

        if (action == CallConstants.ACTION_TEST_CALL_ALARM) {
            CallScheduler.clearScheduledTestCallTime(context)
        }

        if (!callStyle && action == CallConstants.ACTION_REMINDER_ALARM) {
            NotificationHelper.ensureCalendarChannel(context)
            showSoundNotification(context, reminderId, title, note)

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderEngine.handleNonCallReminderFired(context.applicationContext, reminderId)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        val powerManager = context.getSystemService(PowerManager::class.java)
        val handoffWakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "CalendarCallMeReminder:AlarmHandoff"
        ).apply {
            setReferenceCounted(false)
            acquire(10_000L)
        }

        val serviceIntent = Intent(context, IncomingCallService::class.java).apply {
            this.action = CallConstants.ACTION_START_CALL
            putExtra(CallConstants.EXTRA_REMINDER_ID, reminderId)
            putExtra(CallConstants.EXTRA_TITLE, title)
            putExtra(CallConstants.EXTRA_NOTE, note)
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            if (handoffWakeLock.isHeld) {
                handoffWakeLock.release()
            }
        }
    }

    private fun showSoundNotification(
        context: Context,
        reminderId: Long,
        title: String,
        note: String
    ) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            (reminderId.toInt() and 0x0FFF_FFFF) + 5000,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (note.isNotBlank()) note else "Calendar reminder"
        val notification = NotificationCompat.Builder(context, CallConstants.CALENDAR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setColor(0xFF1D4ED8.toInt())
            .build()

        val nm = context.getSystemService(NotificationManager::class.java)
        nm.notify(40_000 + (reminderId.toInt() and 0x7FFF), notification)
    }
}
