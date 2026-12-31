package com.calendarcallmereminder.app.domain

import com.calendarcallmereminder.app.data.model.RepeatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class RepeatCalculatorTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun onceReturnsNullForNextOccurrence() {
        val now = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 10), 9, 0, zone)
        assertNull(RepeatCalculator.computeNextOccurrence(now, 9, 0, RepeatType.ONCE, 0, zone))
    }

    @Test
    fun dailySchedulesNextDayWhenCurrentTimeReached() {
        val anchor = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 10), 9, 0, zone)
        val next = RepeatCalculator.computeNextOccurrence(anchor, 9, 0, RepeatType.DAILY, 0, zone)
        assertNotNull(next)
        val nextDate = Instant.ofEpochMilli(next!!).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2027, 1, 11), nextDate)
        assertEquals(9, Instant.ofEpochMilli(next).atZone(zone).hour)
        assertEquals(0, Instant.ofEpochMilli(next).atZone(zone).minute)
    }

    @Test
    fun weeklySchedulesSevenDaysLater() {
        val anchor = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 11), 14, 30, zone) // Monday
        val next = RepeatCalculator.computeNextOccurrence(anchor, 14, 30, RepeatType.WEEKLY, 0, zone)
        assertNotNull(next)
        val nextDate = Instant.ofEpochMilli(next!!).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2027, 1, 18), nextDate)
    }

    @Test
    fun customDaysWrapsAcrossWeekProperly() {
        // 2027-01-13 is Wednesday. Selected: Mon, Fri. Next after Wed 10:00 -> Fri 2027-01-15.
        val anchorWed = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 13), 10, 0, zone)
        val mask = RepeatCalculator.MASK_MON or RepeatCalculator.MASK_FRI
        val nextFri = RepeatCalculator.computeNextOccurrence(anchorWed, 10, 0, RepeatType.CUSTOM_DAYS, mask, zone)
        assertEquals(LocalDate.of(2027, 1, 15), Instant.ofEpochMilli(nextFri!!).atZone(zone).toLocalDate())

        // After Friday 10:00 -> Monday 2027-01-18
        val nextMon = RepeatCalculator.computeNextOccurrence(nextFri, 10, 0, RepeatType.CUSTOM_DAYS, mask, zone)
        assertEquals(LocalDate.of(2027, 1, 18), Instant.ofEpochMilli(nextMon!!).atZone(zone).toLocalDate())
    }

    @Test
    fun customDaysWithEmptyMaskReturnsNull() {
        val anchor = RepeatCalculator.toEpochMillis(LocalDate.of(2027, 1, 13), 10, 0, zone)
        assertNull(RepeatCalculator.computeNextOccurrence(anchor, 10, 0, RepeatType.CUSTOM_DAYS, 0, zone))
    }

    @Test
    fun pastTimeDetectionWorks() {
        val now = 1_000_000L
        assertTrue(RepeatCalculator.isInPast(999_999L, now))
        assertTrue(RepeatCalculator.isInPast(1_000_000L, now))
        assertFalse(RepeatCalculator.isInPast(1_000_001L, now))
    }

    @Test
    fun formatRepeatSummaryShowsCustomDayNames() {
        val mask = RepeatCalculator.MASK_MON or RepeatCalculator.MASK_WED or RepeatCalculator.MASK_FRI
        assertEquals("Mon, Wed, Fri", RepeatCalculator.formatRepeatSummary(RepeatType.CUSTOM_DAYS, mask))
    }
}
