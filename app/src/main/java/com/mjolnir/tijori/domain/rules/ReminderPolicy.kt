package com.mjolnir.tijori.domain.rules

object ReminderPolicy {
    val thresholds: List<Int> = listOf(30, 7, 0)

    /**
     * Returns the threshold to notify for, or null. The candidate is the smallest threshold
     * `t` with `daysLeft <= t`; it fires only if no reminder was sent yet or it is smaller
     * than [last].
     */
    fun nextThreshold(daysLeft: Long, last: Int?): Int? {
        val candidate = thresholds.filter { daysLeft <= it }.minOrNull() ?: return null
        return candidate.takeIf { last == null || it < last }
    }
}
