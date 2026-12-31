package com.calendarcallmereminder.app.call

object CallConstants {
    // Kept identical to Step 1 so OPPO CPH2251 channel settings stay intact across update
    const val CALL_CHANNEL_ID = "incoming_call_alerts_v1"
    const val CALL_NOTIFICATION_ID = 1001

    // Separate channel for non-call-style calendar & college notifications
    const val CALENDAR_CHANNEL_ID = "calendar_reminders_v1"
    const val RETRY_INFO_CHANNEL_ID = "retry_status_v1"

    const val ACTION_TEST_CALL_ALARM = "com.calendarcallmereminder.app.ACTION_TEST_CALL_ALARM"
    const val ACTION_REMINDER_ALARM = "com.calendarcallmereminder.app.ACTION_REMINDER_ALARM"
    const val ACTION_COLLEGE_ALARM = "com.calendarcallmereminder.app.ACTION_COLLEGE_ALARM"

    const val ACTION_START_CALL = "com.calendarcallmereminder.app.ACTION_START_CALL"
    const val ACTION_ATTEND_CALL = "com.calendarcallmereminder.app.ACTION_ATTEND_CALL"
    const val ACTION_DECLINE_CALL = "com.calendarcallmereminder.app.ACTION_DECLINE_CALL"
    const val ACTION_TIMEOUT_CALL = "com.calendarcallmereminder.app.ACTION_TIMEOUT_CALL"
    const val ACTION_SNOOZE_CALL = "com.calendarcallmereminder.app.ACTION_SNOOZE_CALL"

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_NOTE = "extra_note"
    const val EXTRA_CALL_STYLE = "extra_call_style"
    const val EXTRA_OPENED_FROM_ATTEND = "extra_opened_from_attend"
    const val EXTRA_TRIGGER_TIME_MS = "extra_trigger_time_ms"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_CALENDAR_ITEM_ID = "extra_calendar_item_id"
    const val EXTRA_COLLEGE_LABEL = "extra_college_label"

    const val TEST_REMINDER_ID = -1L
    const val TEST_CALL_DELAY_MS = 60_000L
    const val CALL_RING_TIMEOUT_MS = 60_000L

    const val PREFS_NAME = "calendar_call_me_prefs"
    const val KEY_NEXT_TEST_CALL_MS = "next_test_call_ms"
    const val KEY_LAST_CALL_RESULT = "last_call_result"
}
