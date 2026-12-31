package com.calendarcallmereminder.app.call

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.calendarcallmereminder.app.MainActivity
import com.calendarcallmereminder.app.R

class CollegeNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CallConstants.ACTION_COLLEGE_ALARM) return

        val itemId = intent.getLongExtra(CallConstants.EXTRA_CALENDAR_ITEM_ID, 0L)
        val title = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "College Calendar"
        val note = intent.getStringExtra(CallConstants.EXTRA_NOTE) ?: ""
        val label = intent.getStringExtra(CallConstants.EXTRA_COLLEGE_LABEL) ?: "Upcoming date"
        val callStyle = intent.getBooleanExtra(CallConstants.EXTRA_CALL_STYLE, false)

        if (callStyle) {
            val serviceIntent = Intent(context, IncomingCallService::class.java).apply {
                action = CallConstants.ACTION_START_CALL
                putExtra(CallConstants.EXTRA_REMINDER_ID, CallConstants.TEST_REMINDER_ID)
                putExtra(CallConstants.EXTRA_TITLE, title)
                putExtra(CallConstants.EXTRA_NOTE, if (note.isNotBlank()) "$label. $note" else label)
            }
            runCatching { ContextCompat.startForegroundService(context, serviceIntent) }
            return
        }

        NotificationHelper.ensureCalendarChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            80_000 + (itemId.toInt() and 0x7FFF),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (note.isNotBlank()) "$label • $note" else label
        val notification = NotificationCompat.Builder(context, CallConstants.CALENDAR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setColor(0xFF1D4ED8.toInt())
            .build()

        val nm = context.getSystemService(NotificationManager::class.java)
        nm.notify(80_000 + (System.currentTimeMillis().toInt() and 0xFFFF), notification)
    }
}
