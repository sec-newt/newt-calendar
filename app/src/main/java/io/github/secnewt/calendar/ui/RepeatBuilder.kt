package io.github.secnewt.calendar.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.editor.SUNDAY_FIRST
import io.github.secnewt.calendar.editor.byDay
import io.github.secnewt.calendar.editor.byPosition
import io.github.secnewt.calendar.editor.defaultRule
import io.github.secnewt.calendar.editor.positions
import io.github.secnewt.calendar.repeat.End
import io.github.secnewt.calendar.repeat.Freq
import io.github.secnewt.calendar.repeat.ParsedRule
import io.github.secnewt.calendar.repeat.RepeatRule
import io.github.secnewt.calendar.repeat.datesWithYears
import io.github.secnewt.calendar.repeat.ordinal
import io.github.secnewt.calendar.repeat.readback
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.NewtChoice
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId

private enum class Repeats(val label: String, val freq: Freq?) {
    NONE("Doesn't repeat", null),
    DAILY("Daily", Freq.DAILY),
    WEEKLY("Weekly", Freq.WEEKLY),
    MONTHLY("Monthly", Freq.MONTHLY),
    YEARLY("Yearly", Freq.YEARLY),
}

private enum class EndKind(val label: String) { NEVER("Never"), DATE("On a date"), COUNT("After N times") }
private enum class MonthMode(val label: String) { DAY("On day …"), POSITION("On the…") }

private fun unitWord(freq: Freq) = when (freq) {
    Freq.DAILY -> "day";
    Freq.WEEKLY -> "week";
    Freq.MONTHLY -> "month";
    Freq.YEARLY -> "year"
}

/**
 * Builds a repeat in the order Every [N] [unit] → On … → Until …, with the plain-English
 * readback and next 5 dates updating live underneath. [value] null means it doesn't repeat.
 * A [ParsedRule.Custom] (made in another app) is left as it is until "Replace this rule";
 * [customDates] are its next dates from the calendar database.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatBuilder(
    value: ParsedRule?,
    start: LocalDateTime,
    onChange: (ParsedRule?) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
    customDates: List<LocalDate> = emptyList(),
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FieldLabel("Repeat")
        if (value is ParsedRule.Custom) {
            ReadbackCard(
                "Custom rule made in another app" +
                    if (customDates.isEmpty()) "" else ": " + datesWithYears(customDates, today),
            )
            Text(
                "Saving keeps this rule exactly as it is, unless you replace it.",
                style = MaterialTheme.typography.titleMedium,
            )
            NewtButton("Replace this rule", { onChange(ParsedRule.Known(defaultRule(Freq.WEEKLY, start.toLocalDate()))) }, Modifier.fillMaxWidth())
            return@Column
        }
        val rule = (value as? ParsedRule.Known)?.rule
        val set = { r: RepeatRule -> onChange(ParsedRule.Known(r)) }

        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (r in Repeats.entries) {
                ChoiceChip(r.label, rule?.freq == r.freq, single = true, onClick = {
                    when (val f = r.freq) {
                        null -> onChange(null)
                        rule?.freq -> Unit
                        else -> set(defaultRule(f, start.toLocalDate(), rule?.interval ?: 1).copy(end = rule?.end ?: End.Never))
                    }
                })
            }
        }
        if (rule == null) return@Column

        // Every [N] [unit]
        val unit = unitWord(rule.freq)
        Stepper(
            text = if (rule.interval == 1) "Every $unit" else "Every ${rule.interval} ${unit}s",
            value = rule.interval,
            range = 1..99,
            onChange = { set(rule.copy(interval = it)) },
            what = "${unit}s between",
        )

        // On …
        when (rule.freq) {
            Freq.DAILY -> Unit
            Freq.WEEKLY -> {
                FieldLabel("On")
                WeekdayChips(rule.weekdays.ifEmpty { setOf(start.dayOfWeek) }) { set(rule.copy(weekdays = it)) }
            }
            Freq.MONTHLY, Freq.YEARLY -> {
                if (rule.freq == Freq.YEARLY) {
                    FieldLabel("In")
                    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (m in Month.entries) {
                            val d = LocalDate.of(2000, m, 1)
                            ChoiceChip(Words.shortMonth(d), (rule.month ?: start.month) == m, { set(rule.copy(month = m)) }, spoken = Words.month(d), single = true)
                        }
                    }
                }
                MonthDayOrPosition(rule, start.toLocalDate(), set)
            }
        }

        // Until …
        FieldLabel("Until")
        val endKind = when (rule.end) {
            End.Never -> EndKind.NEVER;
            is End.Until -> EndKind.DATE;
            is End.Count -> EndKind.COUNT
        }
        NewtChoice(EndKind.entries, endKind, { it.label }, { k ->
            set(
                rule.copy(
                    end = when (k) {
                        EndKind.NEVER -> End.Never
                        EndKind.DATE -> End.Until(start.toLocalDate().plusMonths(6))
                        EndKind.COUNT -> End.Count(10)
                    },
                ),
            )
        })
        when (val end = rule.end) {
            is End.Until -> DateButton(end.date, "Last date", { set(rule.copy(end = End.Until(it))) }, Modifier.fillMaxWidth())
            is End.Count -> Stepper(
                text = if (end.times == 1) "Once" else "${end.times} times",
                value = end.times,
                range = 1..999,
                onChange = { set(rule.copy(end = End.Count(it))) },
                what = "times",
            )
            End.Never -> Unit
        }

        ReadbackCard(readback(rule, start, zone, today))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdayChips(chosen: Set<java.time.DayOfWeek>, onChange: (Set<java.time.DayOfWeek>) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (d in SUNDAY_FIRST) {
            val on = d in chosen
            ChoiceChip(Words.shortDay(d), on, {
                val next = if (on) chosen - d else chosen + d
                if (next.isNotEmpty()) onChange(next) // a weekly repeat needs at least one day
            }, spoken = Words.day(d))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthDayOrPosition(rule: RepeatRule, startDate: LocalDate, set: (RepeatRule) -> Unit) {
    val mode = if (rule.nthWeekdays.isNotEmpty()) MonthMode.POSITION else MonthMode.DAY
    NewtChoice(MonthMode.entries, mode, { it.label }, { m ->
        if (m != mode) set(if (m == MonthMode.POSITION) byPosition(rule, startDate) else byDay(rule, startDate))
    })
    if (mode == MonthMode.DAY) {
        val day = rule.monthDay ?: startDate.dayOfMonth
        Stepper(
            text = "On the ${ordinal(day)}",
            value = day,
            range = 1..31,
            onChange = { set(rule.copy(monthDay = it)) },
            what = "day of the month",
        )
        if (day > 28) {
            Text("Months without a ${ordinal(day)} are skipped.", style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    val ordinals = rule.nthWeekdays.map { it.ordinal }.toSet()
    val days = rule.nthWeekdays.map { it.day }.toSet()
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in listOf(1, 2, 3, 4, 5, -1)) {
            val on = n in ordinals
            val word = if (n == -1) "Last" else ordinal(n)
            ChoiceChip(word, on, {
                val next = if (on) ordinals - n else ordinals + n
                if (next.isNotEmpty()) set(rule.copy(nthWeekdays = positions(next, days)))
            })
        }
    }
    WeekdayChips(days) { set(rule.copy(nthWeekdays = positions(ordinals, it))) }
    if (5 in ordinals) {
        Text("Months without a 5th one are skipped.", style = MaterialTheme.typography.titleMedium)
    }
}

/** The rule in words with its next dates, in large text; read out again whenever it changes. */
@Composable
private fun ReadbackCard(text: String) {
    Text(
        keepDatesWhole(text),
        Modifier
            .fillMaxWidth()
            .testTag("readback")
            .border(2.5.dp, MaterialTheme.colorScheme.tertiary, RoundedCornerShape(12.dp))
            .padding(14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
}

/** No-break spaces inside the dates after the colon, so "29 Sep" never splits across lines. */
internal fun keepDatesWhole(text: String): String {
    val i = text.lastIndexOf(": ")
    if (i < 0) return text
    val dates = text.substring(i + 2).replace(' ', '\u00A0').replace(",\u00A0", ", ")
    return text.substring(0, i + 2) + dates
}
