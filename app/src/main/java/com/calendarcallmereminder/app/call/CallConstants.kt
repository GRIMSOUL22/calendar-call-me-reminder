package com.calendarcallmereminder.app.call

object CallConstants {
    const val CALL_CHANNEL_ID = "incoming_call_alerts_v1"
    const val CALL_NOTIFICATION_ID = 1001

    const val ACTION_TEST_CALL_ALARM = "com.calendarcallmereminder.app.ACTION_TEST_CALL_ALARM"
    const val ACTION_START_CALL = "com.calendarcallmereminder.app.ACTION_START_CALL"
    const val ACTION_ATTEND_CALL = "com.calendarcallmereminder.app.ACTION_ATTEND_CALL"
    const val ACTION_DECLINE_CALL = "com.calendarcallmereminder.app.ACTION_DECLINE_CALL"
    const val ACTION_TIMEOUT_CALL = "com.calendarcallmereminder.app.ACTION_TIMEOUT_CALL"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_OPENED_FROM_ATTEND = "extra_opened_from_attend"
    const val EXTRA_TRIGGER_TIME_MS = "extra_trigger_time_ms"

    const val TEST_CALL_DELAY_MS = 60_000L
    const val CALL_RING_TIMEOUT_MS = 60_000L

    const val PREFS_NAME = "calendar_call_me_prefs"
    const val KEY_NEXT_TEST_CALL_MS = "next_test_call_ms"
    const val KEY_LAST_CALL_RESULT = "last_call_result"
}
