package com.calendarcallmereminder.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["status", "scheduledAtMillis"]),
        Index(value = ["linkedCalendarItemId"])
    ]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val sourceType: String = "HOME",
    val scheduledAtMillis: Long,
    val timeHour: Int,
    val timeMinute: Int,
    val repeatType: String = "ONCE",
    val repeatDaysMask: Int = 0,
    val callStyle: Boolean = true,
    val retryCount: Int = 0,
    val nextRetryAtMillis: Long? = null,
    val status: String = "ACTIVE",
    val linkedCalendarItemId: Long? = null,
    val calendarDateIso: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "calendar_items",
    indices = [
        Index(value = ["startDateIso"]),
        Index(value = ["seedKey"], unique = true)
    ]
)
data class CalendarItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val startDateIso: String,
    val endDateIso: String,
    val itemType: String = "EVENT",
    val callStyle: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val seedKey: String? = null,
    val isUserEdited: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Tracks every preloaded seed key that has ever been inserted.
 * Even if the user edits or deletes a college date, its key stays here
 * so future app updates NEVER re-create it.
 */
@Entity(tableName = "seed_registry")
data class SeedRegistryEntity(
    @PrimaryKey
    val seedKey: String,
    val appliedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "missed_reminders",
    indices = [
        Index(value = ["missedAtMillis"])
    ]
)
data class MissedReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val reminderId: Long? = null,
    val title: String,
    val note: String = "",
    val originalScheduledAtMillis: Long,
    val missedAtMillis: Long,
    val reason: String,
    val callStyle: Boolean = true
)

/**
 * Keeps exact request codes of scheduled college notification alarms
 * so editing or deleting a calendar item cleanly cancels all of its alarms.
 */
@Entity(
    tableName = "scheduled_alarm_keys",
    indices = [
        Index(value = ["calendarItemId"])
    ]
)
data class ScheduledAlarmKeyEntity(
    @PrimaryKey
    val requestCode: Int,
    val calendarItemId: Long,
    val triggerAtMillis: Long
)
