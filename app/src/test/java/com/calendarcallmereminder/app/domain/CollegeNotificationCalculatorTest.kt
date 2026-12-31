package com.calendarcallmereminder.app.domain

import com.calendarcallmereminder.app.data.model.CalendarItemType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CollegeNotificationCalculatorTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun pongalHolidayExampleMatchesBlueprintSection7() {
        // Blueprint example: Pongal 14-16 Jan 2027 -> notify 12, 13, 14, 15, 16 Jan at 5 PM
        val now = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 1), 0, 0, zone)
        val result = CollegeNotificationCalculator.computeNotifications(
            startDate = LocalDate.of(2027, 1, 14),
            endDate = LocalDate.of(2027, 1, 16),
            itemType = CalendarItemType.HOLIDAY,
            nowMillis = now,
            zoneId = zone
        )

        assertEquals(
            listOf(
                LocalDate.of(2027, 1, 12),
                LocalDate.of(2027, 1, 13),
                LocalDate.of(2027, 1, 14),
                LocalDate.of(2027, 1, 15),
                LocalDate.of(2027, 1, 16)
            ),
            result.map { it.date }
        )
        assertEquals(listOf(17, 17, 17, 17, 17), result.map { it.hour })
    }

    @Test
    fun eventNotifiesPreviousDay5PmAndSameDay7Am() {
        // 2027-01-07 is Thursday; previous day 2027-01-06 is Wednesday
        val now = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 1), 0, 0, zone)
        val result = CollegeNotificationCalculator.computeNotifications(
            startDate = LocalDate.of(2027, 1, 7),
            endDate = LocalDate.of(2027, 1, 7),
            itemType = CalendarItemType.EVENT,
            nowMillis = now,
            zoneId = zone
        )

        assertEquals(2, result.size)
        assertEquals(LocalDate.of(2027, 1, 6), result[0].date)
        assertEquals(17, result[0].hour)
        assertEquals(LocalDate.of(2027, 1, 7), result[1].date)
        assertEquals(7, result[1].hour)
    }

    @Test
    fun skipsSundayNotifications() {
        // 2027-01-03 is Sunday. Holiday 2027-01-01..2027-01-03 starts 2 days before (Dec 30, Dec 31, Jan 1, Jan 2, Jan 3)
        // Sunday Jan 3 MUST be excluded.
        val now = RepeatCalculator.toEpochMillis(LocalDate.of(2026, 12, 29), 0, 0, zone)
        val result = CollegeNotificationCalculator.computeNotifications(
            startDate = LocalDate.of(2027, 1, 1),
            endDate = LocalDate.of(2027, 1, 3),
            itemType = CalendarItemType.HOLIDAY,
            nowMillis = now,
            zoneId = zone
        )

        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 30),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 2)
            ),
            result.map { it.date }
        )
    }

    @Test
    fun skipsPastNotificationTimes() {
        // At 14 Jan 2027 18:00, Pongal notifications on 12, 13, 14 Jan are past and must be skipped
        val now = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 14), 18, 0, zone)
        val result = CollegeNotificationCalculator.computeNotifications(
            startDate = LocalDate.of(2027, 1, 14),
            endDate = LocalDate.of(2027, 1, 16),
            itemType = CalendarItemType.HOLIDAY,
            nowMillis = now,
            zoneId = zone
        )

        assertEquals(
            listOf(
                LocalDate.of(2027, 1, 15),
                LocalDate.of(2027, 1, 16)
            ),
            result.map { it.date }
        )
    }
}
