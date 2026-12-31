package com.calendarcallmereminder.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.calendarcallmereminder.app.call.CallScheduler
import com.calendarcallmereminder.app.data.ReminderEngine
import com.calendarcallmereminder.app.data.db.CallMeDatabase
import com.calendarcallmereminder.app.data.db.CalendarItemEntity
import com.calendarcallmereminder.app.data.db.MissedReminderEntity
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.db.SeedRegistryEntity
import com.calendarcallmereminder.app.data.settings.AppSettings
import com.calendarcallmereminder.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupSummary(
    val reminderCount: Int,
    val calendarItemCount: Int,
    val missedCount: Int
)

object BackupManager {

    private const val SCHEMA_VERSION = 1

    suspend fun exportToUri(context: Context, uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val db = CallMeDatabase.getInstance(context)
            val settings = SettingsRepository(context).getCurrent()

            val reminders = db.reminderDao().getAllSync()
            val calendarItems = db.calendarItemDao().getAllSync()
            val seedEntries = db.seedRegistryDao().getAllSync()
            val missed = db.missedReminderDao().getAllSync()

            val root = JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("appId", context.packageName)
                put("exportedAtMillis", System.currentTimeMillis())

                put("settings", JSONObject().apply {
                    put("ringtoneUri", settings.ringtoneUri ?: JSONObject.NULL)
                    put("ringtoneTitle", settings.ringtoneTitle)
                    put("vibrationEnabled", settings.vibrationEnabled)
                    put("voiceSpeed", settings.voiceSpeed.toDouble())
                    put("defaultSnoozeMinutes", settings.defaultSnoozeMinutes)
                })

                put("reminders", JSONArray().apply {
                    for (r in reminders) {
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("title", r.title)
                            put("note", r.note)
                            put("sourceType", r.sourceType)
                            put("scheduledAtMillis", r.scheduledAtMillis)
                            put("timeHour", r.timeHour)
                            put("timeMinute", r.timeMinute)
                            put("repeatType", r.repeatType)
                            put("repeatDaysMask", r.repeatDaysMask)
                            put("callStyle", r.callStyle)
                            put("retryCount", r.retryCount)
                            put("nextRetryAtMillis", r.nextRetryAtMillis ?: JSONObject.NULL)
                            put("status", r.status)
                            put("linkedCalendarItemId", r.linkedCalendarItemId ?: JSONObject.NULL)
                            put("calendarDateIso", r.calendarDateIso ?: JSONObject.NULL)
                            put("createdAtMillis", r.createdAtMillis)
                            put("updatedAtMillis", r.updatedAtMillis)
                        })
                    }
                })

                put("calendarItems", JSONArray().apply {
                    for (c in calendarItems) {
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("title", c.title)
                            put("note", c.note)
                            put("startDateIso", c.startDateIso)
                            put("endDateIso", c.endDateIso)
                            put("itemType", c.itemType)
                            put("callStyle", c.callStyle)
                            put("notificationsEnabled", c.notificationsEnabled)
                            put("seedKey", c.seedKey ?: JSONObject.NULL)
                            put("isUserEdited", c.isUserEdited)
                            put("createdAtMillis", c.createdAtMillis)
                            put("updatedAtMillis", c.updatedAtMillis)
                        })
                    }
                })

                put("seedRegistry", JSONArray().apply {
                    for (s in seedEntries) {
                        put(JSONObject().apply {
                            put("seedKey", s.seedKey)
                            put("appliedAtMillis", s.appliedAtMillis)
                        })
                    }
                })

                put("missedReminders", JSONArray().apply {
                    for (m in missed) {
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("reminderId", m.reminderId ?: JSONObject.NULL)
                            put("title", m.title)
                            put("note", m.note)
                            put("originalScheduledAtMillis", m.originalScheduledAtMillis)
                            put("missedAtMillis", m.missedAtMillis)
                            put("reason", m.reason)
                            put("callStyle", m.callStyle)
                        })
                    }
                })
            }

            val out = context.contentResolver.openOutputStream(uri)
                ?: error("Could not open selected backup file for writing")
            out.use { stream ->
                stream.write(root.toString(2).toByteArray(Charsets.UTF_8))
                stream.flush()
            }

            BackupSummary(
                reminderCount = reminders.size,
                calendarItemCount = calendarItems.size,
                missedCount = missed.size
            )
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Could not open selected backup file for reading")
            val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(text)

            val version = root.optInt("schemaVersion", -1)
            require(version == SCHEMA_VERSION) { "Unsupported backup file version ($version)." }

            val remindersArr = root.getJSONArray("reminders")
            val calendarArr = root.getJSONArray("calendarItems")
            val seedArr = root.optJSONArray("seedRegistry") ?: JSONArray()
            val missedArr = root.optJSONArray("missedReminders") ?: JSONArray()

            val parsedReminders = buildList {
                for (i in 0 until remindersArr.length()) {
                    val o = remindersArr.getJSONObject(i)
                    add(
                        ReminderEntity(
                            id = o.optLong("id", 0L),
                            title = o.getString("title"),
                            note = o.optString("note", ""),
                            sourceType = o.optString("sourceType", "HOME"),
                            scheduledAtMillis = o.getLong("scheduledAtMillis"),
                            timeHour = o.getInt("timeHour"),
                            timeMinute = o.getInt("timeMinute"),
                            repeatType = o.optString("repeatType", "ONCE"),
                            repeatDaysMask = o.optInt("repeatDaysMask", 0),
                            callStyle = o.optBoolean("callStyle", true),
                            retryCount = o.optInt("retryCount", 0),
                            nextRetryAtMillis = if (o.isNull("nextRetryAtMillis")) null else o.optLong("nextRetryAtMillis"),
                            status = o.optString("status", "ACTIVE"),
                            linkedCalendarItemId = if (o.isNull("linkedCalendarItemId")) null else o.optLong("linkedCalendarItemId"),
                            calendarDateIso = if (o.isNull("calendarDateIso")) null else o.optString("calendarDateIso"),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }

            val parsedCalendar = buildList {
                for (i in 0 until calendarArr.length()) {
                    val o = calendarArr.getJSONObject(i)
                    add(
                        CalendarItemEntity(
                            id = o.optLong("id", 0L),
                            title = o.getString("title"),
                            note = o.optString("note", ""),
                            startDateIso = o.getString("startDateIso"),
                            endDateIso = o.optString("endDateIso"),
                            itemType = o.optString("itemType", "EVENT"),
                            callStyle = o.optBoolean("callStyle", false),
                            notificationsEnabled = o.optBoolean("notificationsEnabled", true),
                            seedKey = if (o.isNull("seedKey")) null else o.optString("seedKey"),
                            isUserEdited = o.optBoolean("isUserEdited", false),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }

            val parsedSeeds = buildList {
                for (i in 0 until seedArr.length()) {
                    val o = seedArr.getJSONObject(i)
                    add(
                        SeedRegistryEntity(
                            seedKey = o.getString("seedKey"),
                            appliedAtMillis = o.optLong("appliedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }

            val parsedMissed = buildList {
                for (i in 0 until missedArr.length()) {
                    val o = missedArr.getJSONObject(i)
                    add(
                        MissedReminderEntity(
                            id = o.optLong("id", 0L),
                            reminderId = if (o.isNull("reminderId")) null else o.optLong("reminderId"),
                            title = o.getString("title"),
                            note = o.optString("note", ""),
                            originalScheduledAtMillis = o.getLong("originalScheduledAtMillis"),
                            missedAtMillis = o.getLong("missedAtMillis"),
                            reason = o.optString("reason", "NO_ANSWER"),
                            callStyle = o.optBoolean("callStyle", true)
                        )
                    )
                }
            }

            val db = CallMeDatabase.getInstance(context)

            // Cancel old alarms before replacing DB rows
            val oldReminders = db.reminderDao().getAllSync()
            for (r in oldReminders) {
                CallScheduler.cancelReminderAlarm(context, r.id)
            }
            CallScheduler.cancelAllCollegeNotifications(context, db)

            db.withTransaction {
                db.reminderDao().deleteAll()
                db.calendarItemDao().deleteAll()
                db.seedRegistryDao().deleteAll()
                db.missedReminderDao().deleteAll()

                if (parsedReminders.isNotEmpty()) db.reminderDao().insertAll(parsedReminders)
                if (parsedCalendar.isNotEmpty()) db.calendarItemDao().insertAll(parsedCalendar)
                if (parsedSeeds.isNotEmpty()) db.seedRegistryDao().insertAll(parsedSeeds)
                if (parsedMissed.isNotEmpty()) db.missedReminderDao().insertAll(parsedMissed)
            }

            root.optJSONObject("settings")?.let { s ->
                SettingsRepository(context).replaceAll(
                    AppSettings(
                        ringtoneUri = if (s.isNull("ringtoneUri")) null else s.optString("ringtoneUri"),
                        ringtoneTitle = s.optString("ringtoneTitle", "System default"),
                        vibrationEnabled = s.optBoolean("vibrationEnabled", true),
                        voiceSpeed = s.optDouble("voiceSpeed", 1.0).toFloat(),
                        defaultSnoozeMinutes = s.optInt("defaultSnoozeMinutes", 5)
                    )
                )
            }

            // Reschedule all future reminders and college notifications immediately
            ReminderEngine.syncAndRescheduleAll(context)

            BackupSummary(
                reminderCount = parsedReminders.size,
                calendarItemCount = parsedCalendar.size,
                missedCount = parsedMissed.size
            )
        }
    }
}
