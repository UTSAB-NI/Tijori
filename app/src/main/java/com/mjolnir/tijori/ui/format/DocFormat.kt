package com.mjolnir.tijori.ui.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val KB = 1024L
private const val MB = KB * 1024L

fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String = when {
    bytes < 0 -> "unknown size"
    bytes < KB -> "$bytes B"
    bytes < MB -> "${bytes / KB} KB"
    else -> String.format(locale, "%.1f MB", bytes / MB.toDouble())
}

/** Date only, e.g. `Jan 2, 2026`. */
fun formatDate(
    instant: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    .withLocale(locale)
    .withZone(zone)
    .format(instant)

/** Date and time. */
fun formatDateTime(
    instant: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
    .withLocale(locale)
    .withZone(zone)
    .format(instant)
