package com.calendarcallmereminder.app.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.calendarcallmereminder.app.data.ReminderEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootAndUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val supported = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        if (!supported) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationHelper.ensureAllChannels(context.applicationContext)
                ReminderEngine.syncAndRescheduleAll(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
