package com.calendarcallmereminder.app.domain

import com.calendarcallmereminder.app.data.model.RepeatType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object RepeatCalculator {

    const val MASK_MON = 1 shl 0 // 1
    const val MASK_TUE = 1 shl 1 // 2
    const val MASK_WED = 1 shl 2 // 4
    const val MASK_THU = 1 shl 3 // 8
    const val MASK_FRI = 1 shl 4 // 16
    const val MASK_SAT = 1 shl 5 // 32
    const val MASK_SUN = 1 shl 6 // 64

    val ORDERED_DAYS: List<Pair<DayOfWeek, String>> = listOf(
        DayOfWeek.MONDAY to "Mon",
        DayOfWeek.TUESDAY to "Tue",
        DayOfWeek.WEDNESDAY to "Wed",
        DayOfWeek.THURSDAY to "Thu",
        DayOfWeek.FRIDAY to "Fri",
        DayOfWeek.SATURDAY to "Sat",
        DayOfWeek.SUNDAY to "Sun"
    )

    fun dayBit(day: DayOfWeek): Int = when (day) {
        DayOfWeek.MONDAY -> MASK_MON
        DayOfWeek.TUESDAY -> MASK_TUE
        DayOfWeek.WEDNESDAY -> MASK_WED
        DayOfWeek.THURSDAY -> MASK_THU
        DayOfWeek.FRIDAY -> MASK_FRI
        DayOfWeek.SATURDAY -> MASK_SAT
        DayOfWeek.SUNDAY -> MASK_SUN
    }

    fun isDaySelected(mask: Int, day: DayOfWeek): Boolean = (mask and dayBit(day)) != 0

    fun toggleDay(mask: Int, day: DayOfWeek): Int = mask xor dayBit(day)

    fun isInPast(candidateMillis: Long, nowMillis: Long): Boolean = candidateMillis <= nowMillis

    fun toEpochMillis(
        date: LocalDate,
        hour: Int,
        minute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return LocalDateTime.of(date, LocalTime.of(hour, minute, 0, 0))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    /**
     * Computes the next future occurrence strictly after [afterMillis] using the wall-clock [hour]:[minute].
     * Returns null for [RepeatType.ONCE] or for [RepeatType.CUSTOM_DAYS] with an empty day mask.
     */
    fun computeNextOccurrence(
        afterMillis: Long,
        hour: Int,
        minute: Int,
        repeatType: RepeatType,
        repeatDaysMask: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val anchorDate = Instant.ofEpochMilli(afterMillis).atZone(zoneId).toLocalDate()
        val time = LocalTime.of(hour, minute, 0, 0)

        return when (repeatType) {
            RepeatType.ONCE -> null

            RepeatType.DAILY -> {
                val todayCandidate = LocalDateTime.of(anchorDate, time).atZone(zoneId).toInstant().toEpochMilli()
                if (todayCandidate > afterMillis) {
                    todayCandidate
                } else {
                    LocalDateTime.of(anchorDate.plusDays(1), time).atZone(zoneId).toInstant().toEpochMilli()
                }
            }

            RepeatType.WEEKLY -> {
                if (repeatDaysMask != 0) {
                    findNextMaskedOccurrence(afterMillis, anchorDate, time, repeatDaysMask, zoneId)
                } else {
                    var candidateDate = anchorDate.plusDays(7)
                    var candidateMillis = LocalDateTime.of(candidateDate, time).atZone(zoneId).toInstant().toEpochMilli()
                    while (candidateMillis <= afterMillis) {
                        candidateDate = candidateDate.plusDays(7)
                        candidateMillis = LocalDateTime.of(candidateDate, time).atZone(zoneId).toInstant().toEpochMilli()
                    }
                    candidateMillis
                }
            }

            RepeatType.CUSTOM_DAYS -> {
                if (repeatDaysMask == 0) return null
                findNextMaskedOccurrence(afterMillis, anchorDate, time, repeatDaysMask, zoneId)
            }
        }
    }

    private fun findNextMaskedOccurrence(
        afterMillis: Long,
        anchorDate: LocalDate,
        time: LocalTime,
        mask: Int,
        zoneId: ZoneId
    ): Long? {
        for (offset in 0L..7L) {
            val candidateDate = anchorDate.plusDays(offset)
            if (isDaySelected(mask, candidateDate.dayOfWeek)) {
                val millis = LocalDateTime.of(candidateDate, time).atZone(zoneId).toInstant().toEpochMilli()
                if (millis > afterMillis) {
                    return millis
                }
            }
        }
        return null
    }

    /**
     * When saving a new/edited reminder on a chosen date, ensure the first scheduled time is valid.
     * For CUSTOM_DAYS, if the chosen date isn't one of the selected weekdays, advance to the next selected day.
     */
    fun computeInitialScheduledMillis(
        selectedDate: LocalDate,
        hour: Int,
        minute: Int,
        repeatType: RepeatType,
        repeatDaysMask: Int,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val baseMillis = toEpochMillis(selectedDate, hour, minute, zoneId)
        if (repeatType == RepeatType.CUSTOM_DAYS && repeatDaysMask != 0 && !isDaySelected(repeatDaysMask, selectedDate.dayOfWeek)) {
            val referenceMillis = maxOf(baseMillis - 1L, nowMillis)
            return findNextMaskedOccurrence(referenceMillis, selectedDate, LocalTime.of(hour, minute), repeatDaysMask, zoneId)
        }
        return baseMillis
    }

    fun formatRepeatSummary(repeatType: RepeatType, repeatDaysMask: Int): String {
        return when (repeatType) {
            RepeatType.ONCE -> "Once"
            RepeatType.DAILY -> "Daily"
            RepeatType.WEEKLY -> "Weekly"
            RepeatType.CUSTOM_DAYS -> {
                val labels = ORDERED_DAYS
                    .filter { isDaySelected(repeatDaysMask, it.first) }
                    .map { it.second }
                if (labels.isEmpty()) "Custom days" else labels.joinToString(", ")
            }
        }
    }
}
