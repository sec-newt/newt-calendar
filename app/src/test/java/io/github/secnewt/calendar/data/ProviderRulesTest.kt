package io.github.secnewt.calendar.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ProviderRulesTest {
    private val chicago = ZoneId.of("America/Chicago")

    @Test fun readsAndroidAndStandardDurations() {
        assertEquals(3_600_000L, ProviderRules.durationMillis("P3600S"))
        assertEquals(86_400_000L, ProviderRules.durationMillis("P1D"))
        assertEquals(5_400_000L, ProviderRules.durationMillis("PT1H30M"))
        assertEquals(7 * 86_400_000L, ProviderRules.durationMillis("P1W"))
        assertNull(ProviderRules.durationMillis("P"))
        assertNull(ProviderRules.durationMillis("soon"))
        assertNull(ProviderRules.durationMillis(null))
    }

    @Test fun writesDurations() {
        assertEquals("P5400S", ProviderRules.durationFor(5_400_000L, allDay = false))
        assertEquals("P2D", ProviderRules.durationFor(2 * 86_400_000L, allDay = true))
        assertEquals("P1D", ProviderRules.durationFor(0, allDay = true))
    }

    @Test fun endBeforeStopsJustBeforeTheOccurrence() {
        // 19:00 Chicago on 2027-01-13 is 01:00 UTC on the 14th.
        val begin = LocalDateTime.parse("2027-01-13T19:00").atZone(chicago).toInstant().toEpochMilli()
        assertEquals(
            "FREQ=WEEKLY;BYDAY=WE;UNTIL=20270114T005959Z",
            ProviderRules.endBefore("FREQ=WEEKLY;BYDAY=WE", begin, allDay = false),
        )
    }

    @Test fun endBeforeReplacesCountAndOldUntilButKeepsCustomParts() {
        val begin = LocalDateTime.parse("2027-01-13T19:00").atZone(chicago).toInstant().toEpochMilli()
        assertEquals(
            "FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=-1;UNTIL=20270114T005959Z",
            ProviderRules.endBefore("FREQ=MONTHLY;BYDAY=MO,TU;COUNT=12;BYSETPOS=-1", begin, allDay = false),
        )
        assertEquals(
            "FREQ=DAILY;UNTIL=20270114T005959Z",
            ProviderRules.endBefore("FREQ=DAILY;UNTIL=20271231T235959Z", begin, allDay = false),
        )
    }

    @Test fun allDayGetsADateOnlyUntil() {
        val begin = LocalDate.parse("2027-01-13").atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals("FREQ=WEEKLY;UNTIL=20270112", ProviderRules.endBefore("FREQ=WEEKLY", begin, allDay = true))
    }
}
