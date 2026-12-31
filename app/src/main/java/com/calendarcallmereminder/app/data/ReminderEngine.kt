package com.calendarcallmereminder.app.data

import android.content.Context
import com.calendarcallmereminder.app.call.CallScheduler
import com.calendarcallmereminder.app.data.db.CallMeDatabase
import com.calendarcallmereminder.app.data.db.CalendarItemEntity
import com.calendarcallmereminder.app.data.db.CollegeCalendarSeed
import com.calendarcallmereminder.app.data.db.MissedReminderEntity
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.model.MissedReason
import com.calendarcallmereminder.app.data.model.ReminderStatus
import com.calendarcallmereminder.app.data.model.RepeatType
import com.calendarcallmereminder.app.domain.RepeatCalculator
import com.calendarcallmereminder.app.domain.RetryDecision
import com.calendarcallmereminder.app.domain.RetryPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinates Room persistence with AlarmManager scheduling for reminders,
 * retries, missed calls, snoozes, and college calendar notifications.
 */
object ReminderEngine {

    suspend fun saveReminder(context: Context, reminder: ReminderEntity): Long = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        val now = System.currentTimeMillis()
        val toSave = reminder.copy(
            retryCount = 0,
            nextRetryAtMillis = null,
            status = ReminderStatus.ACTIVE.name,
            updatedAtMillis = now,
            createdAtMillis = if (reminder.id == 0L) now else reminder.createdAtMillis
        )
        val id = if (toSave.id == 0L) {
            db.reminderDao().insert(toSave)
        } else {
            db.reminderDao().update(toSave)
            toSave.id
        }
        val saved = toSave.copy(id = id)
        CallScheduler.scheduleReminderAlarm(context, saved)
        id
    }

    suspend fun deleteReminder(context: Context, reminderId: Long) = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        CallScheduler.cancelReminderAlarm(context, reminderId)
        db.reminderDao().deleteById(reminderId)
    }

    suspend fun saveCalendarItem(context: Context, item: CalendarItemEntity): Long = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        val now = System.currentTimeMillis()
        val existing = if (item.id != 0L) db.calendarItemDao().getById(item.id) else null
        val toSave = item.copy(
            seedKey = existing?.seedKey ?: item.seedKey,
            isUserEdited = if (existing?.seedKey != null) true else item.isUserEdited,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now
        )
        val id = if (toSave.id == 0L) {
            db.calendarItemDao().insertReplace(toSave)
        } else {
            db.calendarItemDao().update(toSave)
            toSave.id
        }
        val saved = toSave.copy(id = id)
        CallScheduler.rescheduleCollegeNotificationsForItem(context, db, saved)
        id
    }

    suspend fun deleteCalendarItem(context: Context, itemId: Long) = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        CallScheduler.cancelCollegeNotificationsForItem(context, db, itemId)
        // Note: seed_registry entry is intentionally NEVER deleted so preloaded dates never reappear.
        db.calendarItemDao().deleteById(itemId)
    }

    suspend fun handleCallAttended(context: Context, reminderId: Long) = withContext(Dispatchers.IO) {
        if (reminderId <= 0L) return@withContext
        val db = CallMeDatabase.getInstance(context)
        val reminder = db.reminderDao().getById(reminderId) ?: return@withContext
        CallScheduler.cancelReminderAlarm(context, reminderId)

        advanceOrCompleteReminder(context, db, reminder, markMissed = false, reason = MissedReason.NO_ANSWER)
    }

    suspend fun handleSnooze(
        context: Context,
        reminderId: Long,
        minutes: Int,
        fallbackTitle: String,
        fallbackNote: String
    ): Long = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        val snoozeAt = RetryPolicy.computeSnoozeTime(minutes, System.currentTimeMillis())
        val existing = if (reminderId > 0L) db.reminderDao().getById(reminderId) else null

        val target = if (existing != null) {
            existing.copy(
                scheduledAtMillis = snoozeAt,
                retryCount = 0,
                nextRetryAtMillis = null,
                status = ReminderStatus.ACTIVE.name,
                updatedAtMillis = System.currentTimeMillis()
            )
        } else {
            val zdt = java.time.Instant.ofEpochMilli(snoozeAt).atZone(java.time.ZoneId.systemDefault())
            ReminderEntity(
                title = fallbackTitle.ifBlank { "Snoozed Reminder" },
                note = fallbackNote,
                sourceType = "HOME",
                scheduledAtMillis = snoozeAt,
                timeHour = zdt.hour,
                timeMinute = zdt.minute,
                repeatType = RepeatType.ONCE.name,
                callStyle = true,
                retryCount = 0,
                status = ReminderStatus.ACTIVE.name
            )
        }

        val id = if (target.id == 0L) {
            db.reminderDao().insert(target)
        } else {
            db.reminderDao().update(target)
            target.id
        }
        CallScheduler.scheduleReminderAlarm(context, target.copy(id = id))
        snoozeAt
    }

    /**
     * Applies blueprint retry rules on Decline or 1-minute no-answer timeout.
     * Returns a short status message for UI / quiet notification.
     */
    suspend fun handleUnansweredOrDeclined(
        context: Context,
        reminderId: Long,
        reason: MissedReason
    ): String = withContext(Dispatchers.IO) {
        if (reminderId <= 0L) return@withContext reason.label
        val db = CallMeDatabase.getInstance(context)
        val reminder = db.reminderDao().getById(reminderId) ?: return@withContext reason.label
        val now = System.currentTimeMillis()

        when (val decision = RetryPolicy.evaluateUnanswered(reminder.retryCount, now)) {
            is RetryDecision.ScheduleRetry -> {
                val updated = reminder.copy(
                    retryCount = decision.nextRetryCount,
                    nextRetryAtMillis = decision.retryAtMillis,
                    status = ReminderStatus.ACTIVE.name,
                    updatedAtMillis = now
                )
                db.reminderDao().update(updated)
                CallScheduler.scheduleReminderAlarm(context, updated)
                "Retry ${decision.nextRetryCount}/${RetryPolicy.MAX_RETRIES} scheduled in 5 minutes"
            }

            RetryDecision.MarkMissed -> {
                advanceOrCompleteReminder(context, db, reminder, markMissed = true, reason = reason)
                "Moved to Missed after ${RetryPolicy.MAX_RETRIES + 1} calls"
            }
        }
    }

    suspend fun handleNonCallReminderFired(context: Context, reminderId: Long) = withContext(Dispatchers.IO) {
        if (reminderId <= 0L) return@withContext
        val db = CallMeDatabase.getInstance(context)
        val reminder = db.reminderDao().getById(reminderId) ?: return@withContext
        advanceOrCompleteReminder(context, db, reminder, markMissed = false, reason = MissedReason.NO_ANSWER)
    }

    private suspend fun advanceOrCompleteReminder(
        context: Context,
        db: CallMeDatabase,
        reminder: ReminderEntity,
        markMissed: Boolean,
        reason: MissedReason
    ) {
        val now = System.currentTimeMillis()
        if (markMissed) {
            db.missedReminderDao().insert(
                MissedReminderEntity(
                    reminderId = reminder.id,
                    title = reminder.title,
                    note = reminder.note,
                    originalScheduledAtMillis = reminder.scheduledAtMillis,
                    missedAtMillis = now,
                    reason = reason.name,
                    callStyle = reminder.callStyle
                )
            )
        }

        val repeatType = RepeatType.fromName(reminder.repeatType)
        val nextAt = RepeatCalculator.computeNextOccurrence(
            afterMillis = maxOf(reminder.scheduledAtMillis, now),
            hour = reminder.timeHour,
            minute = reminder.timeMinute,
            repeatType = repeatType,
            repeatDaysMask = reminder.repeatDaysMask
        )

        if (nextAt != null) {
            val updated = reminder.copy(
                scheduledAtMillis = nextAt,
                retryCount = 0,
                nextRetryAtMillis = null,
                status = ReminderStatus.ACTIVE.name,
                updatedAtMillis = now
            )
            db.reminderDao().update(updated)
            CallScheduler.scheduleReminderAlarm(context, updated)
        } else {
            val newStatus = if (markMissed) ReminderStatus.MISSED else ReminderStatus.COMPLETED
            val updated = reminder.copy(
                retryCount = 0,
                nextRetryAtMillis = null,
                status = newStatus.name,
                updatedAtMillis = now
            )
            db.reminderDao().update(updated)
        }
    }

    suspend fun rescheduleMissed(
        context: Context,
        missedId: Long,
        newTriggerMillis: Long
    ) = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        val missed = db.missedReminderDao().getById(missedId) ?: return@withContext
        val zdt = java.time.Instant.ofEpochMilli(newTriggerMillis).atZone(java.time.ZoneId.systemDefault())
        val existingReminder = missed.reminderId?.let { db.reminderDao().getById(it) }

        val target = if (existingReminder != null) {
            existingReminder.copy(
                scheduledAtMillis = newTriggerMillis,
                timeHour = zdt.hour,
                timeMinute = zdt.minute,
                retryCount = 0,
                nextRetryAtMillis = null,
                status = ReminderStatus.ACTIVE.name,
                updatedAtMillis = System.currentTimeMillis()
            )
        } else {
            ReminderEntity(
                title = missed.title,
                note = missed.note,
                sourceType = "HOME",
                scheduledAtMillis = newTriggerMillis,
                timeHour = zdt.hour,
                timeMinute = zdt.minute,
                repeatType = RepeatType.ONCE.name,
                callStyle = missed.callStyle,
                status = ReminderStatus.ACTIVE.name
            )
        }

        val id = if (target.id == 0L) db.reminderDao().insert(target) else {
            db.reminderDao().update(target)
            target.id
        }
        CallScheduler.scheduleReminderAlarm(context, target.copy(id = id))
        db.missedReminderDao().deleteById(missedId)
    }

    suspend fun deleteMissed(context: Context, missedId: Long) = withContext(Dispatchers.IO) {
        CallMeDatabase.getInstance(context).missedReminderDao().deleteById(missedId)
    }

    /**
     * Runs on app startup, reboot, app update, or after restore:
     * 1. Seeds any brand-new college calendar entries (never recreating edited/deleted ones).
     * 2. Moves overdue active reminders (while phone was switched off) to Missed and advances recurring ones.
     * 3. Reschedules all future active reminder alarms and college calendar notifications.
     */
    suspend fun syncAndRescheduleAll(context: Context) = withContext(Dispatchers.IO) {
        val db = CallMeDatabase.getInstance(context)
        CollegeCalendarSeed.ensureSeeded(db)

        val now = System.currentTimeMillis()
        val activeReminders = db.reminderDao().getActiveSync()
        for (reminder in activeReminders) {
            val dueMillis = reminder.nextRetryAtMillis ?: reminder.scheduledAtMillis
            if (RetryPolicy.isMissedWhilePhoneOff(dueMillis, now)) {
                advanceOrCompleteReminder(
                    context = context,
                    db = db,
                    reminder = reminder,
                    markMissed = true,
                    reason = MissedReason.PHONE_OFF
                )
            } else {
                CallScheduler.scheduleReminderAlarm(context, reminder)
            }
        }

        CallScheduler.cancelAllCollegeNotifications(context, db)
        val calendarItems = db.calendarItemDao().getAllSync()
        for (item in calendarItems) {
            CallScheduler.rescheduleCollegeNotificationsForItem(context, db, item)
        }
    }
}
