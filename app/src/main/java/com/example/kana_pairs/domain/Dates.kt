package com.example.kana_pairs.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Anki-style day handling: the "day" rolls over at 4 AM local time, so a
 * late-night session at 1 AM still counts towards the previous day.
 */
const val DAY_CUTOVER_HOURS = 4L
const val MINUTE_MS = 60L * 1000
const val HOUR_MS = 60L * MINUTE_MS
const val DAY_MS = 24L * HOUR_MS

fun dayIndexOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(epochMs).atZone(zone)
        .minusHours(DAY_CUTOVER_HOURS)
        .toLocalDate()
        .toEpochDay()

/** Epoch millis of the moment day [dayIndex] begins (4 AM local). */
fun dayStartMillis(dayIndex: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    LocalDate.ofEpochDay(dayIndex).atStartOfDay(zone)
        .plusHours(DAY_CUTOVER_HOURS)
        .toInstant()
        .toEpochMilli()

/** "Jun 12" style label for a day index. */
fun dayLabel(dayIndex: Long): String =
    LocalDate.ofEpochDay(dayIndex).format(DateTimeFormatter.ofPattern("MMM d"))

/** Short month name of the day index, e.g. "Jun". */
fun monthLabel(dayIndex: Long): String =
    LocalDate.ofEpochDay(dayIndex).format(DateTimeFormatter.ofPattern("MMM"))

/** Anki-style compact duration for sub-day delays: "<1m", "10m", "2h". */
fun formatMillis(ms: Long): String = when {
    ms < MINUTE_MS -> "<1m"
    ms < 90 * MINUTE_MS -> "${(ms.toDouble() / MINUTE_MS).roundToLong()}m"
    else -> "${(ms.toDouble() / HOUR_MS).roundToLong()}h"
}

/** Anki-style compact duration for day-based intervals: "12d", "2.5mo", "1.2yr". */
fun formatDays(days: Double): String = when {
    days >= 365 -> "%.1fyr".format(days / 365.0)
    days >= 30 -> "%.1fmo".format(days / 30.0)
    else -> "${days.roundToInt()}d"
}

/** Relative time until [due], e.g. "now", "in 25m", "in 3h", "in 2d". */
fun relativeTime(now: Long, due: Long): String {
    val delta = due - now
    return when {
        delta <= 0 -> "now"
        delta < HOUR_MS -> "in ${(delta / MINUTE_MS).coerceAtLeast(1)}m"
        delta < DAY_MS -> "in ${delta / HOUR_MS}h"
        else -> "in ${delta / DAY_MS}d"
    }
}
