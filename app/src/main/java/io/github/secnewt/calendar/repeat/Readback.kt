package io.github.secnewt.calendar.repeat

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId

// Written out here rather than taken from the locale, so the words never change under the user.
private val SHORT_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val SUNDAY_FIRST = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }

private fun DayOfWeek.word() = name.lowercase().replaceFirstChar { it.uppercase() }
private fun Month.word() = name.lowercase().replaceFirstChar { it.uppercase() }

/** "1st", "2nd", "3rd", "11th", "22nd" ... */
internal fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) {
        "th"
    } else {
        when (n % 10) {
            1 -> "st";
            2 -> "nd";
            3 -> "rd";
            else -> "th"
        }
    }
    return "$n$suffix"
}

private fun position(n: Int) = if (n == -1) "Last" else ordinal(n)

/** "a and b", "a, b and c". */
private fun List<String>.joinedWithAnd(): String = when (size) {
    0 -> ""
    1 -> single()
    else -> dropLast(1).joinToString(", ") + " and " + last()
}

private fun every(n: Int, unit: String) = if (n == 1) "every $unit" else "every $n ${unit}s"

/** "2nd and 4th Tuesday", or "2nd Tuesday and Last Thursday" when the days differ. */
private fun positions(list: List<NthWeekday>): String =
    if (list.map { it.day }.distinct().size == 1) {
        list.map { position(it.ordinal) }.joinedWithAnd() + " " + list.first().day.word()
    } else {
        list.map { "${position(it.ordinal)} ${it.day.word()}" }.joinedWithAnd()
    }

/** "d MMM", the date format used everywhere in readbacks. */
internal fun shortDate(date: LocalDate, withYear: Boolean = false): String =
    "${date.dayOfMonth} ${SHORT_MONTHS[date.monthValue - 1]}" + if (withYear) " ${date.year}" else ""

/** The rule as one plain sentence: "5th Wednesday of every month, until 31 Dec 2027". */
fun RepeatRule.describe(): String {
    val body = when (freq) {
        Freq.DAILY -> every(interval, "day").replaceFirstChar { it.uppercase() }
        Freq.WEEKLY -> {
            val head = every(interval, "week").replaceFirstChar { it.uppercase() }
            if (weekdays.isEmpty()) head else "$head on " + SUNDAY_FIRST.filter { it in weekdays }.map { it.word() }.joinedWithAnd()
        }
        Freq.MONTHLY -> when {
            nthWeekdays.isNotEmpty() -> "${positions(nthWeekdays)} of ${every(interval, "month")}"
            monthDay != null -> "On the ${ordinal(monthDay)} of ${every(interval, "month")}"
            else -> every(interval, "month").replaceFirstChar { it.uppercase() }
        }
        Freq.YEARLY -> {
            val tail = every(interval, "year")
            when {
                nthWeekdays.isNotEmpty() && month != null -> "${positions(nthWeekdays)} of ${month.word()}, $tail"
                monthDay != null && month != null -> "On $monthDay ${month.word()}, $tail"
                else -> tail.replaceFirstChar { it.uppercase() }
            }
        }
    }
    val endClause = when (end) {
        End.Never -> ""
        is End.Until -> ", until " + shortDate(end.date, withYear = true)
        is End.Count -> if (end.times == 1) ", once" else ", ${end.times} times"
    }
    return body + endClause
}

/**
 * The sentence plus the next 5 dates from [today]: "5th Wednesday of every month: 30 Dec,
 * 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec". A year is shown only on a date whose year is later
 * than the date before it (or than today, for the first one).
 */
fun readback(rule: RepeatRule, start: LocalDateTime, zone: ZoneId, today: LocalDate): String {
    val dates = rule.occurrences(start, zone, today, 5).map { it.toLocalDate() }
    if (dates.isEmpty()) return "${rule.describe()}: no more dates"
    return "${rule.describe()}: " + datesWithYears(dates, today)
}

/** Joins dates with the year shown only when it changes. Used for Custom rules too. */
fun datesWithYears(dates: List<LocalDate>, today: LocalDate): String {
    var previousYear = today.year
    return dates.joinToString(", ") { date ->
        val showYear = date.year > previousYear
        previousYear = date.year
        shortDate(date, showYear)
    }
}
