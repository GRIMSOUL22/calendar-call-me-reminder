package com.calendarcallmereminder.app.domain

sealed class RetryDecision {
    data class ScheduleRetry(
        val nextRetryCount: Int,
        val retryAtMillis: Long
    ) : RetryDecision()

    data object MarkMissed : RetryDecision()
}

/**
 * Blueprint Section 4:
 * - Call rings for 1 minute.
 * - On decline or no answer, retry after 5 minutes.
 * - Maximum 3 retries (4 calls total: initial + 3 retries), then mark Missed.
 * - If phone was switched off when reminder time passed, show as Missed.
 */
object RetryPolicy {
    const val CALL_RING_DURATION_MS = 60_000L
    const val RETRY_DELAY_MS = 5 * 60_000L
    const val MAX_RETRIES = 3
    const val PHONE_OFF_GRACE_MS = 60_000L

    fun evaluateUnanswered(currentRetryCount: Int, nowMillis: Long): RetryDecision {
        return if (currentRetryCount < MAX_RETRIES) {
            RetryDecision.ScheduleRetry(
                nextRetryCount = currentRetryCount + 1,
                retryAtMillis = nowMillis + RETRY_DELAY_MS
            )
        } else {
            RetryDecision.MarkMissed
        }
    }

    fun isMissedWhilePhoneOff(dueAtMillis: Long, nowMillis: Long): Boolean {
        return dueAtMillis < (nowMillis - PHONE_OFF_GRACE_MS)
    }

    fun computeSnoozeTime(minutes: Int, nowMillis: Long): Long {
        val validMinutes = when (minutes) {
            5, 10, 15 -> minutes
            else -> 5
        }
        return nowMillis + validMinutes * 60_000L
    }
}
