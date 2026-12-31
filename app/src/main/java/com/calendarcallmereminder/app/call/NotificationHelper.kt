package com.calendarcallmereminder.app.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import com.calendarcallmereminder.app.R

object NotificationHelper {

    fun ensureCallChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CallConstants.CALL_CHANNEL_ID) != null) return

        val silentUri = Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.call_popup_silent}"
        )
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CallConstants.CALL_CHANNEL_ID,
            context.getString(R.string.call_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.call_channel_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600)
            enableLights(true)
            setShowBadge(true)
            setBypassDnd(true)
            // Short silent resource ensures heads-up banner triggers on ColorOS/Android 13
            // while IncomingCallService plays and stops the real looping ringtone cleanly.
            setSound(silentUri, audioAttributes)
        }

        manager.createNotificationChannel(channel)
    }
}
