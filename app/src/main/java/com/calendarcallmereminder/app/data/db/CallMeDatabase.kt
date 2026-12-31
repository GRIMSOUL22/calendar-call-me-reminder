package com.calendarcallmereminder.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ReminderEntity::class,
        CalendarItemEntity::class,
        SeedRegistryEntity::class,
        MissedReminderEntity::class,
        ScheduledAlarmKeyEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class CallMeDatabase : RoomDatabase() {

    abstract fun reminderDao(): ReminderDao
    abstract fun calendarItemDao(): CalendarItemDao
    abstract fun seedRegistryDao(): SeedRegistryDao
    abstract fun missedReminderDao(): MissedReminderDao
    abstract fun scheduledAlarmKeyDao(): ScheduledAlarmKeyDao

    companion object {
        private const val DB_NAME = "calendar_call_me_reminder.db"

        @Volatile
        private var INSTANCE: CallMeDatabase? = null

        /**
         * All future schema changes MUST add explicit Migration objects here
         * (never use fallbackToDestructiveMigration) so user data always survives updates.
         */
        fun getInstance(context: Context): CallMeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CallMeDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
