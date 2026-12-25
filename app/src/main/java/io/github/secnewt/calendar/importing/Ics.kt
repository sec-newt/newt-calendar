package io.github.secnewt.calendar.importing

import java.time.DateTimeException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Most events one file may add at once, so a huge file can't flood a calendar. */
const val MAX_IMPORT_EVENTS = 200

private const val MAX_TEXT = 10_000
private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
private val DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
private val ICS_DURATION = Regex("""([+-])?P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?""")

/**
 * Reads the events in an iCalendar (.ics) file, the kind websites hand out for "Add to
 * calendar". Times come out in [zone]. Kept: title, place, notes, start and end, all day,
 * the repeat rule and reminders. Skipped: cancelled events and one-date changes to a series
 * (RECURRENCE-ID), which would show up as a second copy of that date.
 */
fun parseIcs(text: String, zone: ZoneId): IcsImport {
    val lines = text.replace("\r\n", "\n").replace('\r', '\n').replace(Regex("\n[ \t]"), "").split('\n')
    if (lines.none { it.trim().equals("BEGIN:VCALENDAR", ignoreCase = true) }) {
        return IcsImport(emptyList(), "That isn't a calendar file.")
    }
    val events = mutableListOf<IncomingEvent>()
    var skipped = 0
    var unreadable = 0 // no start, or a date or length that can't be read
    var event: MutableMap<String, Prop>? = null
    var alarm: MutableMap<String, Prop>? = null
    val alarms = mutableListOf<Map<String, Prop>>()
    var depth = 0 // components nested inside the VEVENT that aren't alarms

    for (raw in lines) {
        if (raw.isBlank()) continue
        val prop = parseLine(raw) ?: continue
        val value = prop.value.trim()
        when {
            prop.name == "BEGIN" && value.equals("VEVENT", true) && event == null -> {
                event = mutableMapOf()
                alarms.clear()
                depth = 0
            }
            event == null -> Unit
            prop.name == "BEGIN" && value.equals("VALARM", true) && alarm == null && depth == 0 -> alarm = mutableMapOf()
            prop.name == "END" && value.equals("VALARM", true) && alarm != null -> {
                alarms += alarm
                alarm = null
            }
            prop.name == "BEGIN" -> depth++
            prop.name == "END" && value.equals("VEVENT", true) && depth == 0 && alarm == null -> {
                if (isCancelledOrChange(event)) {
                    skipped++
                } else {
                    // A date or length too big for the calendar drops that event, not the whole file.
                    val e = try {
                        toEvent(event, alarms, zone)
                    } catch (_: ArithmeticException) {
                        null
                    } catch (_: DateTimeException) {
                        null
                    }
                    if (e != null) events += e else unreadable++
                }
                event = null
            }
            prop.name == "END" -> if (depth > 0) depth--
            depth > 0 -> Unit
            alarm != null -> alarm.putIfAbsent(prop.name, prop)
            else -> event.putIfAbsent(prop.name, prop)
        }
    }
    val leftOut = when (unreadable) {
        0 -> null
        1 -> "1 event in this file couldn't be read and was left out."
        else -> "$unreadable events in this file couldn't be read and were left out."
    }
    return when {
        events.isEmpty() && unreadable > 0 -> IcsImport(emptyList(), "The events in this file couldn't be read.")
        events.isEmpty() && skipped > 0 -> IcsImport(emptyList(), "This file only has cancelled or changed dates, nothing new to add.")
        events.isEmpty() -> IcsImport(emptyList(), "There are no events in this file.")
        events.size > MAX_IMPORT_EVENTS -> IcsImport(
            events.take(MAX_IMPORT_EVENTS),
            listOfNotNull("This file has ${events.size} events. Only the first $MAX_IMPORT_EVENTS can be added at once.", leftOut).joinToString(" "),
        )
        else -> IcsImport(events, leftOut)
    }
}

private class Prop(val name: String, val params: Map<String, String>, val value: String)

/** `NAME;PARAM=a;PARAM2="b:c":value` → its parts. A colon inside quotes isn't the split. */
private fun parseLine(line: String): Prop? {
    var quoted = false
    var colon = -1
    for (i in line.indices) {
        when (line[i]) {
            '"' -> quoted = !quoted
            ':' -> if (!quoted) {
                colon = i
                break
            }
        }
    }
    if (colon <= 0) return null
    val head = line.substring(0, colon)
    val parts = mutableListOf<String>()
    val sb = StringBuilder()
    quoted = false
    for (c in head) {
        when {
            c == '"' -> quoted = !quoted
            c == ';' && !quoted -> {
                parts += sb.toString()
                sb.clear()
            }
            else -> sb.append(c)
        }
    }
    parts += sb.toString()
    val params = parts.drop(1).mapNotNull { p ->
        val eq = p.indexOf('=')
        if (eq <= 0) null else p.substring(0, eq).uppercase() to p.substring(eq + 1)
    }.toMap()
    return Prop(parts[0].trim().uppercase(), params, line.substring(colon + 1))
}

private fun isCancelledOrChange(p: Map<String, Prop>): Boolean =
    p["STATUS"]?.value?.trim().equals("CANCELLED", true) || p.containsKey("RECURRENCE-ID")

private fun toEvent(p: Map<String, Prop>, alarms: List<Map<String, Prop>>, zone: ZoneId): IncomingEvent? {
    val dtStart = p["DTSTART"] ?: return null
    val start = parseTime(dtStart, zone) ?: return null
    val allDay = start.second
    val begin = start.first
    val end = p["DTEND"]?.let { parseTime(it, zone)?.first }
        // A DURATION that is there but can't be read drops the event rather than guessing its length.
        ?: p["DURATION"]?.let { d -> begin.plus(icsDuration(d.value) ?: return null) }
        // RFC 5545 says such an event ends when it starts; that can't be saved here, so a day or an hour.
        ?: if (allDay) begin.plusDays(1) else begin.plusHours(1)
    val fixedEnd = when {
        allDay -> end.toLocalDate().atStartOfDay().takeIf { it.isAfter(begin) } ?: begin.plusDays(1)
        end.isAfter(begin) -> end
        else -> begin.plusHours(1)
    }
    val reminders = alarms.mapNotNull { a ->
        val trigger = a["TRIGGER"] ?: return@mapNotNull null
        if (trigger.params["VALUE"].equals("DATE-TIME", true)) return@mapNotNull null
        if (trigger.params["RELATED"].equals("END", true)) return@mapNotNull null
        val d = icsDuration(trigger.value) ?: return@mapNotNull null
        (-d.toMinutes()).takeIf { it in 0..40_320 }?.toInt() // up to four weeks before
    }.distinct().sorted()
    return IncomingEvent(
        title = text(p["SUMMARY"]),
        location = text(p["LOCATION"]),
        notes = text(p["DESCRIPTION"]),
        start = begin,
        end = fixedEnd,
        allDay = allDay,
        rrule = p["RRULE"]?.value?.trim()?.removePrefix("RRULE:")?.takeIf { it.isNotEmpty() },
        // None in the file, or none this app can use (a fixed clock time, after the end): the usual one.
        reminders = reminders.ifEmpty { null },
        timeZone = sourceZone(dtStart)
            ?.takeIf { p.containsKey("RRULE") && !allDay && it.normalized() != zone.normalized() }?.id,
    )
}

/** DTSTART/DTEND → local time in [zone], and whether it is a whole day. */
private fun parseTime(p: Prop, zone: ZoneId): Pair<LocalDateTime, Boolean>? {
    val v = p.value.trim()
    return try {
        if (p.params["VALUE"].equals("DATE", true) || (v.length == 8 && v.all(Char::isDigit))) {
            LocalDate.parse(v.take(8), DATE).atStartOfDay() to true
        } else if (v.endsWith("Z", true)) {
            LocalDateTime.parse(v.dropLast(1), DATE_TIME).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime() to false
        } else {
            val local = LocalDateTime.parse(v, DATE_TIME)
            val from = p.params["TZID"]?.let(::zoneOf) ?: zone
            local.atZone(from).withZoneSameInstant(zone).toLocalDateTime() to false
        }
    } catch (_: DateTimeParseException) {
        null
    }
}

/** The zone DTSTART was written in: its TZID, UTC for a time ending in Z, or null (floating, unknown). */
private fun sourceZone(p: Prop): ZoneId? = when {
    p.value.trim().endsWith("Z", true) -> ZoneId.of("UTC") // "UTC", not "Z": the id Android's calendar knows
    else -> p.params["TZID"]?.let(::zoneOf)
}

/** A TZID's zone, or null for one Java doesn't know (Windows names); the phone's zone is used then. */
private fun zoneOf(tzid: String): ZoneId? = try {
    ZoneId.of(tzid.trim().trim('"').removePrefix("/"))
} catch (_: DateTimeException) {
    null
}

/** `-PT15M`, `P1D`, `P1W`… as a Duration; null if it doesn't read. */
internal fun icsDuration(raw: String): Duration? {
    val m = ICS_DURATION.matchEntire(raw.trim().uppercase()) ?: return null
    val (sign, w, d, h, min, s) = m.destructured
    if (listOf(w, d, h, min, s).all { it.isEmpty() }) return null
    // Digits too long for a Long make toLong throw NumberFormatException; too big a total, ArithmeticException.
    fun n(x: String) = if (x.isEmpty()) 0L else x.toLong()
    return try {
        val total = Duration.ofDays(Math.addExact(Math.multiplyExact(n(w), 7L), n(d)))
            .plusHours(n(h)).plusMinutes(n(min)).plusSeconds(n(s))
        if (sign == "-") total.negated() else total
    } catch (_: ArithmeticException) {
        null
    } catch (_: NumberFormatException) {
        null
    }
}

/** An escaped TEXT value (`\n`, `\,`, `\;`, `\\`) as plain text. */
private fun text(p: Prop?): String {
    val v = p?.value ?: return ""
    val sb = StringBuilder()
    var i = 0
    while (i < v.length) {
        val c = v[i]
        if (c == '\\' && i + 1 < v.length) {
            when (val next = v[i + 1]) {
                'n', 'N' -> sb.append('\n')
                else -> sb.append(next)
            }
            i += 2
        } else {
            sb.append(c)
            i++
        }
    }
    return sb.toString().trim().take(MAX_TEXT)
}
