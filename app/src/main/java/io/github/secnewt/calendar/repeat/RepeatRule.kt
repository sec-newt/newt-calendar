package io.github.secnewt.calendar.repeat

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY }

/** A position in the month: [ordinal] is 1..5, or -1 for "last". */
data class NthWeekday(val ordinal: Int, val day: DayOfWeek)

sealed interface End {
    data object Never : End
    /** The last date an occurrence may fall on (inclusive), in the event's own time zone. */
    data class Until(val date: LocalDate) : End
    data class Count(val times: Int) : End
}

/**
 * The repeats the builder can make. Anything else (BYSETPOS, "every Monday of the month",
 * several month days, ...) stays a [ParsedRule.Custom] and is saved back untouched.
 */
data class RepeatRule(
    val freq: Freq,
    val interval: Int = 1,
    val weekdays: Set<DayOfWeek> = emptySet(),      // WEEKLY; empty means the start's weekday
    val monthDay: Int? = null,                       // MONTHLY/YEARLY by date
    val nthWeekdays: List<NthWeekday> = emptyList(), // MONTHLY/YEARLY by position
    val month: Month? = null,                        // YEARLY
    val end: End = End.Never,
)

sealed interface ParsedRule {
    data class Known(val rule: RepeatRule) : ParsedRule
    data class Custom(val raw: String) : ParsedRule
}

private val DAY_CODES = mapOf(
    "SU" to DayOfWeek.SUNDAY, "MO" to DayOfWeek.MONDAY, "TU" to DayOfWeek.TUESDAY,
    "WE" to DayOfWeek.WEDNESDAY, "TH" to DayOfWeek.THURSDAY, "FR" to DayOfWeek.FRIDAY,
    "SA" to DayOfWeek.SATURDAY,
)
private val CODE_OF = DAY_CODES.entries.associate { (code, day) -> day to code }

/** Sunday first, the way the app shows weeks. */
private val SUNDAY_FIRST = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }

private val KNOWN_KEYS = setOf("FREQ", "INTERVAL", "BYDAY", "BYMONTHDAY", "BYMONTH", "UNTIL", "COUNT", "WKST")
private val UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
private val DATE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd")
private val BYDAY_ITEM = Regex("""^([+-]?\d{1,2})?(SU|MO|TU|WE|TH|FR|SA)$""")

/**
 * Reads an RFC 5545 RRULE. [zone] is the event's time zone: a UNTIL in UTC is turned
 * into the local date it falls on there. Every shape the model can't hold comes back as
 * [ParsedRule.Custom] with the exact original text.
 */
fun parseRrule(raw: String, zone: ZoneId = ZoneOffset.UTC): ParsedRule =
    parseKnown(raw.trim(), zone)?.let { ParsedRule.Known(it) } ?: ParsedRule.Custom(raw)

private fun parseKnown(raw: String, zone: ZoneId): RepeatRule? {
    val parts = raw.removePrefix("RRULE:").split(';').filter { it.isNotEmpty() }
    val map = mutableMapOf<String, String>()
    for (part in parts) {
        val (key, value) = part.split('=', limit = 2).takeIf { it.size == 2 } ?: return null
        val k = key.uppercase()
        if (k !in KNOWN_KEYS || k in map) return null
        map[k] = value.uppercase()
    }
    val freq = map["FREQ"]?.let { f -> Freq.entries.firstOrNull { it.name == f } } ?: return null
    val interval = map["INTERVAL"]?.let { it.toIntOrNull()?.takeIf { n -> n >= 1 } ?: return null } ?: 1
    if ("UNTIL" in map && "COUNT" in map) return null
    val end = when {
        "UNTIL" in map -> End.Until(parseUntil(map.getValue("UNTIL"), zone) ?: return null)
        "COUNT" in map -> End.Count(map.getValue("COUNT").toIntOrNull()?.takeIf { it >= 1 } ?: return null)
        else -> End.Never
    }
    val month = map["BYMONTH"]?.let { m -> m.toIntOrNull()?.takeIf { it in 1..12 }?.let(Month::of) ?: return null }
    val monthDay = map["BYMONTHDAY"]?.let { d -> d.toIntOrNull()?.takeIf { it in 1..31 } ?: return null }

    var plainDays = emptySet<DayOfWeek>()
    var nth = emptyList<NthWeekday>()
    map["BYDAY"]?.let { byDay ->
        val items = byDay.split(',').map { BYDAY_ITEM.matchEntire(it) ?: return null }
        val ordinals = items.map { it.groupValues[1] }
        when {
            ordinals.all { it.isEmpty() } ->
                plainDays = items.map { DAY_CODES.getValue(it.groupValues[2]) }.toSet()
            ordinals.none { it.isEmpty() } -> nth = items.map {
                val n = it.groupValues[1].toInt()
                if (n !in 1..5 && n != -1) return null
                NthWeekday(n, DAY_CODES.getValue(it.groupValues[2]))
            }
            else -> return null
        }
    }

    // Which shapes each frequency may hold.
    when (freq) {
        Freq.DAILY -> if (map.keys.any { it.startsWith("BY") }) return null
        Freq.WEEKLY -> {
            if (nth.isNotEmpty() || month != null || monthDay != null) return null
            // WKST only matters for "every N weeks" on more than one day; drop it otherwise.
            val wkst = map["WKST"]
            if (wkst != null && wkst != "MO" && interval > 1 && plainDays.size > 1) return null
        }
        Freq.MONTHLY -> if (plainDays.isNotEmpty() || month != null || (monthDay != null && nth.isNotEmpty())) return null
        Freq.YEARLY -> {
            if (plainDays.isNotEmpty() || (monthDay != null && nth.isNotEmpty())) return null
            if ((monthDay != null || nth.isNotEmpty()) && month == null) return null
            if (month != null && monthDay == null && nth.isEmpty()) return null
        }
    }
    return RepeatRule(freq, interval, plainDays, monthDay, nth, month, end)
}

private fun parseUntil(value: String, zone: ZoneId): LocalDate? = runCatching {
    when {
        value.length == 8 -> LocalDate.parse(value, DATE_STAMP)
        value.endsWith("Z") -> LocalDateTime.parse(value, UTC_STAMP).atOffset(ZoneOffset.UTC)
            .atZoneSameInstant(zone).toLocalDate()
        else -> LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")).toLocalDate()
    }
}.getOrNull()

/**
 * Writes the rule as an RRULE, keys in the order FREQ, INTERVAL, BYMONTH, BYDAY,
 * BYMONTHDAY, UNTIL/COUNT. UNTIL is the last second of that date in [zone], in UTC.
 */
fun RepeatRule.toRrule(zone: ZoneId = ZoneOffset.UTC): String = buildList {
    add("FREQ=${freq.name}")
    if (interval > 1) add("INTERVAL=$interval")
    month?.let { add("BYMONTH=${it.value}") }
    if (weekdays.isNotEmpty()) add("BYDAY=" + SUNDAY_FIRST.filter { it in weekdays }.joinToString(",") { CODE_OF.getValue(it) })
    if (nthWeekdays.isNotEmpty()) add("BYDAY=" + nthWeekdays.joinToString(",") { "${it.ordinal}${CODE_OF.getValue(it.day)}" })
    monthDay?.let { add("BYMONTHDAY=$it") }
    when (end) {
        is End.Until -> add("UNTIL=" + end.date.atTime(23, 59, 59).atZone(zone)
            .withZoneSameInstant(ZoneOffset.UTC).format(UTC_STAMP))
        is End.Count -> add("COUNT=${end.times}")
        End.Never -> Unit
    }
}.joinToString(";")

/**
 * The next [count] occurrences on or after [from], in local wall-clock time, so a weekly
 * 19:00 event stays at 19:00 across daylight-saving changes. COUNT is counted from [start].
 * [zone] is kept for callers that pass instants later; wall-clock expansion doesn't need it.
 */
@Suppress("UNUSED_PARAMETER")
fun RepeatRule.occurrences(start: LocalDateTime, zone: ZoneId, from: LocalDate, count: Int): List<LocalDateTime> {
    val out = mutableListOf<LocalDateTime>()
    if (count <= 0) return out
    var seen = 0
    val time: LocalTime = start.toLocalTime()
    // A rule that never matches (a 5th Wednesday every 12 months from a short month) must still stop.
    for (period in 0 until MAX_PERIODS) {
        // A huge INTERVAL from another app or a file runs past the last year Java knows: stop there.
        val dates = try {
            datesInPeriod(start.toLocalDate(), period.toLong())
        } catch (_: java.time.DateTimeException) {
            return out
        } catch (_: ArithmeticException) {
            return out
        }
        for (date in dates) {
            if (date < start.toLocalDate()) continue
            if (end is End.Until && date > end.date) return out
            seen++
            if (end is End.Count && seen > end.times) return out
            if (date >= from) {
                out += date.atTime(time)
                if (out.size == count) return out
            }
        }
    }
    return out
}

private const val MAX_PERIODS = 5000

private fun RepeatRule.datesInPeriod(startDate: LocalDate, period: Long): List<LocalDate> {
    val step = period * interval
    return when (freq) {
        Freq.DAILY -> listOf(startDate.plusDays(step))
        Freq.WEEKLY -> {
            // RFC 5545's default week starts on Monday; the provider expands it that way too.
            val monday = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(step)
            val days = weekdays.ifEmpty { setOf(startDate.dayOfWeek) }
            days.map { monday.plusDays(it.value - 1L) }.sorted()
        }
        Freq.MONTHLY -> inMonth(YearMonth.from(startDate).plusMonths(step), startDate)
        Freq.YEARLY -> inMonth(YearMonth.of(startDate.year + step.toInt(), month ?: startDate.month), startDate)
    }
}

private fun RepeatRule.inMonth(ym: YearMonth, startDate: LocalDate): List<LocalDate> = when {
    nthWeekdays.isNotEmpty() -> nthWeekdays.mapNotNull { nthDate(ym, it) }.distinct().sorted()
    else -> {
        val day = monthDay ?: startDate.dayOfMonth
        if (day <= ym.lengthOfMonth()) listOf(ym.atDay(day)) else emptyList()
    }
}

private fun nthDate(ym: YearMonth, nth: NthWeekday): LocalDate? =
    if (nth.ordinal == -1) {
        ym.atEndOfMonth().with(TemporalAdjusters.previousOrSame(nth.day))
    } else {
        ym.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(nth.ordinal, nth.day))
            .takeIf { YearMonth.from(it) == ym }
    }
