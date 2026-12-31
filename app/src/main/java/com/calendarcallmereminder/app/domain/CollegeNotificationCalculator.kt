package com.calendarcallmereminder.app.domain

import com.calendarcallmereminder.app.data.model.CalendarItemType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class PlannedNotification(
    val date: LocalDate,
    val hour: Int,
    val minute: Int,
    val triggerAtMillis: Long,
    val label: String
)

/**
 * Blueprint Section 7:
 * - Events: previous day at 5:00 PM and same day at 7:00 AM.
 * - Holidays: every day at 5:00 PM, starting 2 days before the holiday through the last holiday.
 * - Example: Pongal 14-16 Jan -> notify 12, 13, 14, 15, 16 Jan at 5:00 PM.
 * - Ordinary Sundays: no notification.
 * - Times that are already past are skipped.
 */
object CollegeNotificationCalculator {

    const val EVENING_HOUR = 17
    const val MORNING_HOUR = 7

    fun computeNotifications(
        startDate: LocalDate,
        endDate: LocalDate,
        itemType: CalendarItemType,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<PlannedNotification> {
        val safeEnd = if (endDate.isBefore(startDate)) startDate else endDate
        val raw = mutableListOf<PlannedNotification>()

        when (itemType) {
            CalendarItemType.EVENT -> {
                // Previous day at 5:00 PM
                addIfAllowed(
                    raw,
                    date = startDate.minusDays(1),
                    hour = EVENING_HOUR,
                    minute = 0,
                    label = "Tomorrow",
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
                // Same day at 7:00 AM
                addIfAllowed(
                    raw,
                    date = startDate,
                    hour = MORNING_HOUR,
                    minute = 0,
                    label = "Today",
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }

            CalendarItemType.HOLIDAY -> {
                var day = startDate.minusDays(2)
                while (!day.isAfter(safeEnd)) {
                    val label = when {
                        day.isBefore(startDate) -> {
                            val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(day, startDate)
                            if (daysLeft == 1L) "Tomorrow is a holiday" else "Holiday in $daysLeft days"
                        }
                        day == startDate -> "Holiday starts today"
                        else -> "Holiday today"
                    }
                    addIfAllowed(
                        raw,
                        date = day,
                        hour = EVENING_HOUR,
                        minute = 0,
                        label = label,
                        nowMillis = nowMillis,
                        zoneId = zoneId
                    )
                    day = day.plusDays(1)
                }
            }
        }

        return raw
            .distinctBy { Triple(it.date, it.hour, it.minute) }
            .sortedBy { it.triggerAtMillis }
    }

    private fun addIfAllowed(
        out: MutableList<PlannedNotification>,
        date: LocalDate,
        hour: Int,
        minute: Int,
        label: String,
        nowMillis: Long,
        zoneId: ZoneId
    ) {
        if (date.dayOfWeek == DayOfWeek.SUNDAY) return
        val triggerAtMillis = LocalDateTime.of(date, LocalTime.of(hour, minute, 0, 0))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (triggerAtMillis <= nowMillis) return
        out.add(
            PlannedNotification(
                date = date,
                hour = hour,
                minute = minute,
                triggerAtMillis = triggerAtMillis,
                label = label
            )
        )
    }

    /**
     * Generates a stable positive Int requestCode for AlarmManager per (calendarItemId, date, hour).
     */
    fun buildRequestCode(calendarItemId: Long, date: LocalDate, hour: Int): Int {
        val raw = (calendarItemId * 1_000_000L) + (date.toEpochDay() * 31L) + hour
        // Keep in a high range separate from reminder/call request codes (which use < 10_000 or reminderId offset)
        val hashed = (raw.hashCode() and 0x3FFFFFFF)
        return if (hashed < 100_000) hashed + 100_000 else hashed
    }
}
