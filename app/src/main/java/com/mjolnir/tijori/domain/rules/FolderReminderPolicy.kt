package com.mjolnir.tijori.domain.rules

import java.time.LocalDate

/** Monthly "add a document" reminder of a folder. */
object FolderReminderPolicy {

    /** Months since year 0, so consecutive months differ by one (also across years). */
    fun monthIndex(date: LocalDate): Int = date.year * 12 + date.monthValue - 1

    /** The configured day clamped to the month's length (day 31 in a 30-day month means the 30th). */
    fun effectiveDay(reminderDay: Int, date: LocalDate): Int = reminderDay.coerceIn(1, date.lengthOfMonth())

    /** True once [today] has reached the reminder day and this month has not been reminded yet. */
    fun isDue(today: LocalDate, reminderDay: Int, lastReminderMonth: Int?): Boolean =
        lastReminderMonth != monthIndex(today) && today.dayOfMonth >= effectiveDay(reminderDay, today)

    /**
     * Month mark to store when a reminder is set or changed: if the day has already passed this month, this
     * month counts as done so the first reminder comes next month instead of immediately.
     */
    fun markOnSave(today: LocalDate, reminderDay: Int?): Int? =
        if (reminderDay != null && today.dayOfMonth >= effectiveDay(reminderDay, today)) monthIndex(today) else null
}
