package com.mjolnir.tijori.ui.entries.shared

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Days from which an expiry counts as "Expiring soon" on Home. */
const val EXPIRY_SOON_DAYS = 30L

enum class ExpiryTone { None, Soon, Expired }

private fun daysLeft(today: LocalDate, expiry: LocalDate): Long = ChronoUnit.DAYS.between(today, expiry)

/** Human label for an expiry date relative to [today], or null when there is no expiry. */
fun expiryLabel(today: LocalDate, expiry: LocalDate?): String? {
    if (expiry == null) return null
    return when (val days = daysLeft(today, expiry)) {
        0L -> "Expires today"
        1L -> "Expires tomorrow"
        -1L -> "Expired yesterday"
        else -> if (days > 0) "Expires in $days days" else "Expired ${-days} days ago"
    }
}

/** [ExpiryTone.Soon] for 0..30 days left, [ExpiryTone.Expired] when past, otherwise [ExpiryTone.None]. */
fun expiryTone(today: LocalDate, expiry: LocalDate?): ExpiryTone {
    if (expiry == null) return ExpiryTone.None
    val days = daysLeft(today, expiry)
    return when {
        days < 0 -> ExpiryTone.Expired
        days <= EXPIRY_SOON_DAYS -> ExpiryTone.Soon
        else -> ExpiryTone.None
    }
}

/** True when [expiry] is already past or within [EXPIRY_SOON_DAYS] days (the "expiring soon" rule). */
fun isExpiringOrExpired(today: LocalDate, expiry: LocalDate?): Boolean = expiryTone(today, expiry) != ExpiryTone.None

/** True when [expiry] is already past. */
fun isExpired(today: LocalDate, expiry: LocalDate?): Boolean = expiryTone(today, expiry) == ExpiryTone.Expired

/** True when [expiry] is today or within [EXPIRY_SOON_DAYS] days ahead (not yet past). */
fun isExpiringSoon(today: LocalDate, expiry: LocalDate?): Boolean = expiryTone(today, expiry) == ExpiryTone.Soon
