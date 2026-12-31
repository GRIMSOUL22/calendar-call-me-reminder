package com.calendarcallmereminder.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {

    @Query("SELECT * FROM reminders ORDER BY COALESCE(nextRetryAtMillis, scheduledAtMillis) ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE status = 'ACTIVE' ORDER BY COALESCE(nextRetryAtMillis, scheduledAtMillis) ASC")
    fun observeActive(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE status = 'ACTIVE' ORDER BY COALESCE(nextRetryAtMillis, scheduledAtMillis) ASC")
    suspend fun getActiveSync(): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY id ASC")
    suspend fun getAllSync(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE calendarDateIso = :dateIso ORDER BY scheduledAtMillis ASC")
    fun observeByCalendarDate(dateIso: String): Flow<List<ReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reminders: List<ReminderEntity>)

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}

@Dao
interface CalendarItemDao {

    @Query("SELECT * FROM calendar_items ORDER BY startDateIso ASC, title ASC")
    fun observeAll(): Flow<List<CalendarItemEntity>>

    @Query("SELECT * FROM calendar_items ORDER BY startDateIso ASC, title ASC")
    suspend fun getAllSync(): List<CalendarItemEntity>

    @Query("SELECT * FROM calendar_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CalendarItemEntity?

    @Query("SELECT * FROM calendar_items WHERE startDateIso <= :dateIso AND endDateIso >= :dateIso ORDER BY itemType DESC, title ASC")
    fun observeForDate(dateIso: String): Flow<List<CalendarItemEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: CalendarItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(item: CalendarItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CalendarItemEntity>)

    @Update
    suspend fun update(item: CalendarItemEntity)

    @Query("DELETE FROM calendar_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM calendar_items")
    suspend fun deleteAll()
}

@Dao
interface SeedRegistryDao {

    @Query("SELECT seedKey FROM seed_registry")
    suspend fun getAllKeysSync(): List<String>

    @Query("SELECT * FROM seed_registry")
    suspend fun getAllSync(): List<SeedRegistryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entry: SeedRegistryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<SeedRegistryEntity>)

    @Query("DELETE FROM seed_registry")
    suspend fun deleteAll()
}

@Dao
interface MissedReminderDao {

    @Query("SELECT * FROM missed_reminders ORDER BY missedAtMillis DESC")
    fun observeAll(): Flow<List<MissedReminderEntity>>

    @Query("SELECT * FROM missed_reminders ORDER BY missedAtMillis DESC")
    suspend fun getAllSync(): List<MissedReminderEntity>

    @Query("SELECT COUNT(*) FROM missed_reminders")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM missed_reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MissedReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MissedReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MissedReminderEntity>)

    @Query("DELETE FROM missed_reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM missed_reminders")
    suspend fun deleteAll()
}

@Dao
interface ScheduledAlarmKeyDao {

    @Query("SELECT * FROM scheduled_alarm_keys WHERE calendarItemId = :itemId")
    suspend fun getForItem(itemId: Long): List<ScheduledAlarmKeyEntity>

    @Query("SELECT * FROM scheduled_alarm_keys")
    suspend fun getAllSync(): List<ScheduledAlarmKeyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(keys: List<ScheduledAlarmKeyEntity>)

    @Query("DELETE FROM scheduled_alarm_keys WHERE calendarItemId = :itemId")
    suspend fun deleteForItem(itemId: Long)

    @Query("DELETE FROM scheduled_alarm_keys")
    suspend fun deleteAll()
}
