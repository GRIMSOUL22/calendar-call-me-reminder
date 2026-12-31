package com.calendarcallmereminder.app.data.db

import androidx.room.withTransaction

/**
 * Source: docs/CallMe_Reminder_Blueprint.pdf Section 8
 * Sethu Institute of Technology, Academic Calendar 2026-27 (I and II semesters, from 1 Jan 2027).
 * September-December 2026 is excluded per the blueprint.
 */
object CollegeCalendarSeed {

    data class SeedEntry(
        val seedKey: String,
        val startDateIso: String,
        val endDateIso: String,
        val title: String,
        val itemType: String
    )

    val ENTRIES: List<SeedEntry> = listOf(
        SeedEntry("sit_2027_01_01", "2027-01-01", "2027-01-03", "New Year and end of winter vacation", "HOLIDAY"),
        SeedEntry("sit_2027_01_07", "2027-01-07", "2027-01-07", "End semester practical exam starts", "EVENT"),
        SeedEntry("sit_2027_01_13", "2027-01-13", "2027-01-13", "End semester practical exam ends", "EVENT"),
        SeedEntry("sit_2027_01_14", "2027-01-14", "2027-01-16", "Pongal holidays", "HOLIDAY"),
        SeedEntry("sit_2027_01_18", "2027-01-18", "2027-01-18", "End semester theory exam starts", "EVENT"),
        SeedEntry("sit_2027_01_22", "2027-01-22", "2027-01-22", "Thai Poosam", "HOLIDAY"),
        SeedEntry("sit_2027_01_26", "2027-01-26", "2027-01-26", "Republic Day", "HOLIDAY"),
        SeedEntry("sit_2027_01_28", "2027-01-28", "2027-01-28", "PAC meeting", "EVENT"),
        SeedEntry("sit_2027_02_01", "2027-02-01", "2027-02-01", "II semester classes begin", "EVENT"),
        SeedEntry("sit_2027_02_13", "2027-02-13", "2027-02-13", "Holiday (Saturday)", "HOLIDAY"),
        SeedEntry("sit_2027_02_15", "2027-02-15", "2027-02-17", "Class Committee Meeting 1", "EVENT"),
        SeedEntry("sit_2027_03_01", "2027-03-01", "2027-03-01", "Question bank submission to CoE office", "EVENT"),
        SeedEntry("sit_2027_03_09", "2027-03-09", "2027-03-11", "Holiday; 10 Mar Ramzan", "HOLIDAY"),
        SeedEntry("sit_2027_03_15", "2027-03-15", "2027-03-15", "Periodical Test I starts", "EVENT"),
        SeedEntry("sit_2027_03_20", "2027-03-20", "2027-03-20", "Periodical Test I ends", "EVENT"),
        SeedEntry("sit_2027_03_26", "2027-03-26", "2027-03-27", "Good Friday and holiday", "HOLIDAY"),
        SeedEntry("sit_2027_04_07", "2027-04-07", "2027-04-07", "Telugu New Year", "HOLIDAY"),
        SeedEntry("sit_2027_04_08", "2027-04-08", "2027-04-10", "Class Committee Meeting 2", "EVENT"),
        SeedEntry("sit_2027_04_14", "2027-04-14", "2027-04-14", "Ambedkar Birthday", "HOLIDAY"),
        SeedEntry("sit_2027_04_19", "2027-04-19", "2027-04-19", "Mahaveer Jayanthi", "HOLIDAY"),
        SeedEntry("sit_2027_05_01", "2027-05-01", "2027-05-01", "May Day", "HOLIDAY"),
        SeedEntry("sit_2027_05_03", "2027-05-03", "2027-05-03", "Periodical Test II starts", "EVENT"),
        SeedEntry("sit_2027_05_08", "2027-05-08", "2027-05-08", "Periodical Test II ends", "EVENT"),
        SeedEntry("sit_2027_05_11", "2027-05-11", "2027-05-11", "End semester practical exam starts", "EVENT"),
        SeedEntry("sit_2027_05_14", "2027-05-14", "2027-05-14", "End semester practical exam ends", "EVENT"),
        SeedEntry("sit_2027_05_15", "2027-05-15", "2027-05-15", "Holiday (Saturday)", "HOLIDAY"),
        SeedEntry("sit_2027_05_17", "2027-05-17", "2027-05-17", "Bakrid", "HOLIDAY"),
        SeedEntry("sit_2027_05_19", "2027-05-19", "2027-05-19", "End semester theory exam starts", "EVENT"),
        SeedEntry("sit_2027_06_01", "2027-06-01", "2027-06-01", "PCA meeting", "EVENT"),
        SeedEntry("sit_2027_06_07", "2027-06-07", "2027-06-07", "II year classes begin", "EVENT"),
        SeedEntry("sit_2027_06_11", "2027-06-11", "2027-06-11", "Holiday", "HOLIDAY"),
        SeedEntry("sit_2027_06_15", "2027-06-15", "2027-06-15", "Muharram", "HOLIDAY"),
        SeedEntry("sit_2027_06_18", "2027-06-18", "2027-06-18", "Holiday", "HOLIDAY"),
        SeedEntry("sit_2027_06_25", "2027-06-25", "2027-06-25", "Holiday", "HOLIDAY")
    )

    /**
     * Inserts only seed keys that have NEVER been recorded in seed_registry.
     * Deleting or editing a college date leaves its key in seed_registry so updates
     * never restore or overwrite the user's changes.
     */
    suspend fun ensureSeeded(database: CallMeDatabase): Int {
        var insertedCount = 0
        database.withTransaction {
            val existingKeys = database.seedRegistryDao().getAllKeysSync().toSet()
            val now = System.currentTimeMillis()
            for (entry in ENTRIES) {
                if (entry.seedKey !in existingKeys) {
                    database.calendarItemDao().insertIgnore(
                        CalendarItemEntity(
                            title = entry.title,
                            note = "Preloaded college calendar (2026-27)",
                            startDateIso = entry.startDateIso,
                            endDateIso = entry.endDateIso,
                            itemType = entry.itemType,
                            callStyle = false,
                            notificationsEnabled = true,
                            seedKey = entry.seedKey,
                            isUserEdited = false,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                    database.seedRegistryDao().insertIgnore(
                        SeedRegistryEntity(seedKey = entry.seedKey, appliedAtMillis = now)
                    )
                    insertedCount++
                }
            }
        }
        return insertedCount
    }
}
