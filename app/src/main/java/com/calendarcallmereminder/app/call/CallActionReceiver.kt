package com.calendarcallmereminder.app.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == CallConstants.ACTION_DECLINE_CALL || action == CallConstants.ACTION_ATTEND_CALL) {
            val serviceIntent = Intent(context, IncomingCallService::class.java).apply {
                this.action = action
            }
            context.startService(serviceIntent)
        }
    }
}
