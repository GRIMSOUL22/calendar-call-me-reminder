package com.calendarcallmereminder.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPolicyTest {

    @Test
    fun unansweredRetriesThreeTimesAtFiveMinuteIntervalsThenMisses() {
        val t0 = 1_000_000L

        val d1 = RetryPolicy.evaluateUnanswered(currentRetryCount = 0, nowMillis = t0)
        assertTrue(d1 is RetryDecision.ScheduleRetry)
        d1 as RetryDecision.ScheduleRetry
        assertEquals(1, d1.nextRetryCount)
        assertEquals(t0 + 5 * 60_000L, d1.retryAtMillis)

        val d2 = RetryPolicy.evaluateUnanswered(currentRetryCount = 1, nowMillis = t0)
        d2 as RetryDecision.ScheduleRetry
        assertEquals(2, d2.nextRetryCount)
        assertEquals(t0 + 5 * 60_000L, d2.retryAtMillis)

        val d3 = RetryPolicy.evaluateUnanswered(currentRetryCount = 2, nowMillis = t0)
        d3 as RetryDecision.ScheduleRetry
        assertEquals(3, d3.nextRetryCount)
        assertEquals(t0 + 5 * 60_000L, d3.retryAtMillis)

        // 4th total call unanswered (retryCount == 3) -> MarkMissed
        val d4 = RetryPolicy.evaluateUnanswered(currentRetryCount = 3, nowMillis = t0)
        assertEquals(RetryDecision.MarkMissed, d4)
    }

    @Test
    fun phoneOffMissedDetectionHonorsGracePeriod() {
        val now = 10_000_000L
        assertTrue(RetryPolicy.isMissedWhilePhoneOff(now - 61_000L, now))
        assertFalse(RetryPolicy.isMissedWhilePhoneOff(now - 30_000L, now))
        assertFalse(RetryPolicy.isMissedWhilePhoneOff(now + 60_000L, now))
    }

    @Test
    fun snoozeSupportsFiveTenFifteenMinutes() {
        val now = 5_000_000L
        assertEquals(now + 5 * 60_000L, RetryPolicy.computeSnoozeTime(5, now))
        assertEquals(now + 10 * 60_000L, RetryPolicy.computeSnoozeTime(10, now))
        assertEquals(now + 15 * 60_000L, RetryPolicy.computeSnoozeTime(15, now))
    }
}
