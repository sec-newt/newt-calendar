package io.github.secnewt.calendar.reminders

import io.github.secnewt.calendar.ui.Words
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * A reminder's title and body: ("Dentist", "09:15 · in 15 min · Main St clinic").
 * All-day events are stored at UTC midnight, so their date is read in UTC.
 */
fun reminderText(
    title: String,
    begin: Long,
    location: String,
    now: Long,
    zone: ZoneId,
    allDay: Boolean = false,
): Pair<String, String> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val starts = if (allDay) {
        "All day " + dayWord(Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate(), today)
    } else {
        val date = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
        val time = Words.time(begin, zone)
        val at = if (date == today) time else "${dayWord(date, today).replaceFirstChar { it.uppercase() }} $time"
        "$at · ${untilWords(begin - now)}"
    }
    val body = listOf(starts, location.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
    return title.ifBlank { "(No title)" } to body
}

private fun dayWord(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> Words.shortDate(date)
}

/** "in 15 min", "in 2 h", "in 1 h 30 min", "now", "started 5 min ago". */
internal fun untilWords(millis: Long): String {
    val minutes = Math.round(millis / 60_000.0)
    if (minutes == 0L) return "now"
    val m = kotlin.math.abs(minutes)
    val h = m / 60
    val words = when {
        h == 0L -> "${m % 60} min"
        m % 60 == 0L -> "$h h"
        else -> "$h h ${m % 60} min"
    }
    return if (minutes > 0) "in $words" else "started $words ago"
}
