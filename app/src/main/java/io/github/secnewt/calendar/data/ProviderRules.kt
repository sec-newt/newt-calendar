package io.github.secnewt.calendar.data

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The provider's rules for event rows, kept free of Android so JUnit can test them.
 */
internal object ProviderRules {
    private val DURATION = Regex("""^[+-]?P(?:(\d+)W)?(?:(\d+)D)?(?:T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""")
    private val UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val DATE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)

    /**
     * Reads an RFC 5545 DURATION the way Android writes it ("P3600S", "P1D") or the standard
     * way ("PT1H30M"). Returns millis, or null if it can't be read.
     */
    fun durationMillis(raw: String?): Long? {
        val m = raw?.trim()?.uppercase()?.let { DURATION.matchEntire(it) } ?: return null
        if (m.groupValues.drop(1).all { it.isEmpty() }) return null
        val (w, d, h, min, s) = m.destructured
        fun n(x: String) = x.toLongOrNull() ?: 0L
        return Duration.ofDays(n(w) * 7 + n(d)).plusHours(n(h)).plusMinutes(n(min)).plusSeconds(n(s)).toMillis()
    }

    /** A repeating event's DURATION: whole days for all-day events ("P2D"), else seconds ("P3600S"). */
    fun durationFor(lengthMillis: Long, allDay: Boolean): String =
        if (allDay) {
            "P${(lengthMillis / Duration.ofDays(1).toMillis()).coerceAtLeast(1)}D"
        } else {
            "P${(lengthMillis / 1000).coerceAtLeast(0)}S"
        }

    /**
     * Ends [raw] just before the occurrence at [occurrenceBegin], for "this and following".
     * Only UNTIL and COUNT change; every other part keeps its exact text, so a custom rule
     * from another app survives. All-day rules get a date-only UNTIL (the day before), as
     * RFC 5545 requires when the start is a date.
     */
    fun endBefore(raw: String, occurrenceBegin: Long, allDay: Boolean): String {
        val until = if (allDay) {
            DATE_STAMP.format(Instant.ofEpochMilli(occurrenceBegin).minus(Duration.ofDays(1)))
        } else {
            UTC_STAMP.format(Instant.ofEpochMilli(occurrenceBegin - 1000))
        }
        val kept = raw.split(';').filter { part ->
            val key = part.substringBefore('=').uppercase()
            part.isNotEmpty() && key != "UNTIL" && key != "COUNT"
        }
        return (kept + "UNTIL=$until").joinToString(";")
    }
}
