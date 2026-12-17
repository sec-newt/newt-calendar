# Newt Calendar v1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Newt app that opens on a readable month grid, with a Next Up card and event dots, an Agenda, a Day list, event details, an editor with a full repeat builder, reminders, theme-matched calendar colors, and newt-home's hand-offs.

**Architecture:** A new repo is made from `newt-android-template`. All data goes through Android's calendar provider (`CalendarContract`), behind a `CalendarStore` interface. UI tests use a fake store. The repeat rules, readback, grid building and color matching are pure Kotlin, so JUnit tests cover them. An existing sync app (DAVx⁵) moves data to and from Radicale; the app has no network code.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, `newt-ui` + `newt-test` 2.0.1 (newt-android-lib), Robolectric + Roborazzi (`newtScreenshot()`), `java.time`.

**Spec:** `docs/superpowers/specs/2026-12-17-newt-calendar-design.md` (copied in Task 0 from the vault's `AI/newt-calendar-design.md`)

## Global Constraints

- No INTERNET permission. Every permission goes in `config/allowed-permissions.txt` with a plain-sentence comment, or `scripts/check-permissions.sh` fails the build.
- 7:1 contrast for every text color. No text under 16sp. Buttons at least 56dp. Rows at least 48dp. Words next to icons. TalkBack must work, and no two things on a screen may read out the same.
- 200% text: every screen works. **The one exception** is the month grid's day numbers: they are about 21sp and capped, so the grid never grows past 7 columns of a phone screen.
- Color is never the only signal. The day list and details always name the calendar.
- 24-hour times everywhere (`HH:mm`). Weeks start on Sunday. The time zone is the system's.
- RRULEs are standard RFC 5545 strings. A rule the builder can't represent is preserved byte for byte unless the user replaces it.
- Theme: wrap in `NewtTheme { NewtLookTheme(rememberFamilyLook()) { … } }` like the other apps. Scaffold `containerColor = newtContainerColor()`.
- Package `io.github.secnewt.calendar`. App name "Newt Calendar". Public repo `sec-newt/newt-calendar`.
- The repo is public. Tests and screenshots use made-up events only (Church, Dentist, Bible study, Oil change, …), never real names.
- Checks before every commit: `./gradlew recordRoborazziDebug lintDebug assembleDebug && scripts/check-permissions.sh app/build/outputs/apk/debug/app-debug.apk`. Paste the output.

## Review Focus

1. **All-day events stored at UTC midnight**: in Central time, an all-day event must land on its own date, not the day before. Test it in Task 4 (`allDayEventStaysOnItsDate`), using newt-home's UTC-date rule.
2. **Months with no 5th Wednesday**: the readback's next 5 dates skip them and cross year boundaries correctly. Test it in Task 1 (`fifthWednesdaySkipsShortMonths`).
3. **Daylight-saving change**: a weekly 19:00 event stays at 19:00 across 2027-03-14 and 2027-11-07. Test it in Task 1 (`weeklyKeepsWallClockAcrossDst`).
4. **Events spanning several days, or ending exactly at midnight**: a 3-day event shows a dot on each of its days. An event ending at 00:00 does not show on the next day. Test it in Task 4 (`multiDayEventDotsEachDay`, `midnightEndNotNextDay`).
5. **Read-only calendars** (contact birthdays, subscribed feeds) and the **no-permission / no-calendars** states: Edit is hidden and an empty state is shown, with no crash. Test it in Task 6 (`readOnlyCalendarHasNoEdit`) and Task 5 (`noPermissionShowsAsk`).

---

### Task 0: Make the repo and app shell (Jerry approves the public repo first)

**Files:**
- Create: the repo `sec-newt/newt-calendar` from the template
- Create: `docs/superpowers/specs/2026-12-17-newt-calendar-design.md`, `docs/superpowers/plans/2026-12-17-newt-calendar.md` (copies from the vault)
- Modify: `app/src/main/res/drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` (calendar badge)

- [ ] **Step 1:** Ask Jerry to confirm creating the public repo. Then run `gh repo create sec-newt/newt-calendar --template sec-newt/newt-android-template --public --clone` in `~/Git`.
- [ ] **Step 2:** Run `scripts/new-app.sh "Newt Calendar" calendar`. Expected: the source moves to `io/github/secnewt/calendar`, and the script deletes itself.
- [ ] **Step 3:** Copy the spec and plan into `docs/superpowers/`. Make the launcher badge a calendar glyph.
- [ ] **Step 4:** Run the Global Constraints checks. Expected: BUILD SUCCESSFUL, permissions OK.
- [ ] **Step 5:** Commit `chore: start Newt Calendar from the template` and push. Hand Jerry the command `gh-harden.sh sec-newt/newt-calendar`; it asks for the signing key, so he runs it himself.

### Task 1: Repeat rules (model, parse, write, expand)

**Files:**
- Create: `app/src/main/java/io/github/secnewt/calendar/repeat/RepeatRule.kt`
- Test: `app/src/test/java/io/github/secnewt/calendar/repeat/RepeatRuleTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY }
  /** ordinal 1..5, or -1 for "last" */
  data class NthWeekday(val ordinal: Int, val day: DayOfWeek)
  sealed interface End { data object Never : End; data class Until(val date: LocalDate) : End; data class Count(val times: Int) : End }
  data class RepeatRule(
      val freq: Freq, val interval: Int = 1,
      val weekdays: Set<DayOfWeek> = emptySet(),      // WEEKLY
      val monthDay: Int? = null,                       // MONTHLY/YEARLY by date
      val nthWeekdays: List<NthWeekday> = emptyList(), // MONTHLY/YEARLY by position
      val month: Month? = null,                        // YEARLY
      val end: End = End.Never,
  )
  sealed interface ParsedRule { data class Known(val rule: RepeatRule) : ParsedRule; data class Custom(val raw: String) : ParsedRule }
  fun parseRrule(raw: String): ParsedRule
  fun RepeatRule.toRrule(): String
  fun RepeatRule.occurrences(start: LocalDateTime, zone: ZoneId, from: LocalDate, count: Int): List<LocalDateTime>
  ```

- [ ] **Step 1: Write failing tests**
  ```kotlin
  @Test fun fifthWednesdayRoundTrips() {
      val r = RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(5, WEDNESDAY)))
      assertEquals("FREQ=MONTHLY;BYDAY=5WE", r.toRrule())
      assertEquals(ParsedRule.Known(r), parseRrule("FREQ=MONTHLY;BYDAY=5WE"))
  }
  @Test fun everyFiveWeeksRoundTrips() = assertEquals("FREQ=WEEKLY;INTERVAL=5;BYDAY=WE",
      RepeatRule(Freq.WEEKLY, 5, setOf(WEDNESDAY)).toRrule())
  @Test fun secondAndFourthTuesday() = assertEquals("FREQ=MONTHLY;BYDAY=2TU,4TU", …)
  @Test fun thanksgivingYearly() = assertEquals("FREQ=YEARLY;BYMONTH=11;BYDAY=4TH", …)
  @Test fun lastFriday() = assertEquals("FREQ=MONTHLY;BYDAY=-1FR", …)
  @Test fun unsupportedIsKeptRaw() = assertEquals(ParsedRule.Custom("FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=-1"),
      parseRrule("FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=-1"))
  @Test fun untilAndCount() { /* UNTIL=20271231T235959Z ↔ End.Until(2027-12-31); COUNT=10 ↔ End.Count(10) */ }
  @Test fun fifthWednesdaySkipsShortMonths() = assertEquals(
      listOf("2026-12-30","2027-03-31","2027-06-30","2027-09-29","2027-12-29"),
      fifthWed.occurrences(LocalDateTime.parse("2026-12-30T18:30"), CHICAGO, LocalDate.parse("2026-12-17"), 5).map { it.toLocalDate().toString() })
  @Test fun weeklyKeepsWallClockAcrossDst() { /* WEEKLY WE 19:00 from 2027-03-10: every result has hour 19 */ }
  @Test fun countEndStopsExpansion() { /* COUNT=3 → only 3 results even when asking for 5 */ }
  ```
  Verify the 5th-Wednesday dates against a real calendar before trusting them.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests '*RepeatRuleTest'`. Expected: FAIL (unresolved references).
- [ ] **Step 3:** Implement it in `RepeatRule.kt`. Parse with a key=value split. Any key outside `FREQ, INTERVAL, BYDAY, BYMONTHDAY, BYMONTH, UNTIL, COUNT, WKST` becomes `Custom`, and so does a BYDAY shape the model can't hold. `toRrule` writes the keys in the order FREQ, INTERVAL (only if >1), BYMONTH, BYDAY, BYMONTHDAY, UNTIL/COUNT. Expansion walks period by period (week/month/year) from `start`, generating candidates in local wall-clock time.
- [ ] **Step 4:** Run the tests again. Expected: PASS.
- [ ] **Step 5:** Commit `feat: repeat rules (parse, write, expand)`.

### Task 2: Readback sentence

**Files:**
- Create: `app/src/main/java/io/github/secnewt/calendar/repeat/Readback.kt`
- Test: `app/src/test/java/io/github/secnewt/calendar/repeat/ReadbackTest.kt`

**Interfaces:**
- Consumes: `RepeatRule`, `occurrences()` (Task 1)
- Produces: `fun RepeatRule.describe(): String`, `fun readback(rule: RepeatRule, start: LocalDateTime, zone: ZoneId, today: LocalDate): String`

- [ ] **Step 1: Write failing tests** with these exact strings:
  - `"5th Wednesday of every month"`
  - `"Every 5 weeks on Wednesday"`
  - `"2nd and 4th Tuesday of every month"`
  - `"Last Friday of every month"`
  - `"4th Thursday of November, every year"`
  - `"Every day"`, `"Every 2 days"`
  - `"Every week on Sunday and Wednesday"`
  - `"On the 15th of every month"`
  - end clauses: `", until 31 Dec 2027"`, `", 10 times"`
  - The full readback: `"5th Wednesday of every month: 30 Dec, 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec"` (today 2026-12-17). A year is added only to the first date that falls in a later year than the date before it (or than today, for the first date).
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement it. Ordinals are 1st/2nd/3rd/4th/5th/Last. Date format is `d MMM`, plus ` yyyy` on a year change as above.
- [ ] **Step 4:** Run it. Expected: PASS.
- [ ] **Step 5:** Commit `feat: plain-English repeat readback`.

### Task 3: Calendar colors (theme matching, contrast, overrides)

**Files:**
- Create: `app/src/main/java/io/github/secnewt/calendar/colors/CalendarColors.kt`, `colors/ColorPrefs.kt`
- Test: `app/src/test/java/io/github/secnewt/calendar/colors/CalendarColorsTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  enum class ColorMode { THEME_MATCHED, ORIGINAL }
  object Palettes { val blackIce: List<Int>; val tokyoNight: List<Int>; val tokyoNightDay: List<Int> }
  fun themeMatch(originals: Map<Long, Int>, palette: List<Int>): Map<Long, Int>   // calendarId → ARGB
  fun resolveColors(originals: Map<Long, Int>, mode: ColorMode, palette: List<Int>, overrides: Map<Long, Int>): Map<Long, Int>
  fun textOn(background: Int): Int         // black or white, whichever has the higher contrast
  fun needsRing(dot: Int, background: Int): Boolean  // contrast < 3:1
  class ColorPrefs(context: Context) { var mode: ColorMode; fun overrides(): Map<Long, Int>; fun setOverride(id: Long, argb: Int?) }
  ```
  Palette values:
  - Black ICE (from the design-pass table, no pink): `#00F0FF, #39FF5A, #A855FF, #FF2BD6, #FFB340, #FF8494, #F5E900`.
  - Tokyo Night: `#85ABF8, #BB9AF7, #7DCFFF, #9ECE6A, #FF7A93, #E0AF68, #FF9E64`.
  - Tokyo Night Day: the matching accents from `NewtDay` in newt-ui.

  Which palette applies: Black ICE when `terminalLook()`; Tokyo Night when clean and dark; Tokyo Night Day when light.

- [ ] **Step 1: Write failing tests:**
  - `reddishMapsToRed`: `0xFFD50000` → `#FF8494`.
  - `blueMapsToCyan`: `0xFF1E88E5` → `#00F0FF`.
  - `collisionTakesNextNearest`: two red calendars → the second gets the nearest *unused* color, ordered by calendar id so the result is stable.
  - `originalModeKeepsColors`.
  - `overrideWinsInBothModes`.
  - `textOnIsSevenToOne`: for every palette color, `contrast(textOn(c), c) >= 7.0`.
  - `darkNavyNeedsRing`: `0xFF0A1020` on `0xFF05070C` → true.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement it. Nearest means the smallest hue distance on the color wheel; ties are broken by saturation distance. Greys (saturation < 0.15) map to the palette's cyan or blue. `ColorPrefs` uses SharedPreferences, storing `mode` and `override.<calendarId>`.
- [ ] **Step 4:** Run it. Expected: PASS.
- [ ] **Step 5:** Commit `feat: theme-matched calendar colors with overrides`.

### Task 4: Calendar store (provider access) and the month model

**Files:**
- Create: `app/src/main/java/io/github/secnewt/calendar/data/CalendarStore.kt` (the interface and its data types), `data/ProviderCalendarStore.kt`, `data/FakeCalendarStore.kt` (in `src/test`), `month/MonthModel.kt`
- Test: `app/src/test/java/io/github/secnewt/calendar/month/MonthModelTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class CalendarInfo(val id: Long, val name: String, val color: Int, val writable: Boolean, val visible: Boolean)
  data class Occurrence(val eventId: Long, val calendarId: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String, val rrule: String?)
  data class EventDraft(val id: Long?, val calendarId: Long, val title: String, val location: String, val notes: String,
                        val start: LocalDateTime, val end: LocalDateTime, val allDay: Boolean, val rrule: String?, val reminderMinutes: List<Int>)
  enum class SeriesScope { ONLY_THIS, THIS_AND_FOLLOWING, ALL }
  interface CalendarStore {
      fun calendars(): List<CalendarInfo>
      fun occurrences(from: Long, to: Long): List<Occurrence>     // Instances, VISIBLE=1, sorted by begin
      fun event(id: Long): EventDraft?
      fun save(draft: EventDraft, scope: SeriesScope = SeriesScope.ALL, occurrenceBegin: Long? = null): Long
      fun skip(eventId: Long, occurrenceBegin: Long)
      fun delete(eventId: Long, scope: SeriesScope, occurrenceBegin: Long?)
      fun observe(onChange: () -> Unit): AutoCloseable
  }
  data class GridDay(val date: LocalDate, val inMonth: Boolean, val isToday: Boolean, val dots: List<Long> /* calendarIds, max 4 */, val more: Boolean)
  fun monthGrid(month: YearMonth, today: LocalDate, occ: List<Occurrence>, zone: ZoneId): List<GridDay>  // 42 days, Sunday first
  fun eventsOn(date: LocalDate, occ: List<Occurrence>, zone: ZoneId): List<Occurrence>    // all-day first, then by begin
  fun nextUp(now: Long, occ: List<Occurrence>): Pair<Occurrence, Occurrence?>?            // skips all-day and events already started
  ```
- [ ] **Step 1: Write failing tests:**
  - `december2026StartsOnTuesday`: `grid[0].date == 2026-11-29`, `grid[2].date == 2026-12-01`, `grid.size == 42`.
  - `todayMarked`.
  - `oneDotPerEvent`.
  - `fiveEventsShowFourDotsAndMore`.
  - `allDayEventStaysOnItsDate`: an all-day event at UTC midnight on 2026-12-25 lands on the 25th in Chicago.
  - `multiDayEventDotsEachDay`.
  - `midnightEndNotNextDay`.
  - `nextUpSkipsAllDayAndPast`.
  - `nextUpGivesTheOneAfter`.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement `MonthModel.kt`. Port the all-day UTC-date rule from newt-home's `CalendarRepository.today()`.
- [ ] **Step 4:** Implement `ProviderCalendarStore`:
  - **Reading** uses Instances, with `Instances.CALENDAR_COLOR` (the calendar's original color, not `DISPLAY_COLOR`).
  - **Skip**: insert into `Events.CONTENT_EXCEPTION_URI/<id>` with `ORIGINAL_INSTANCE_TIME` and `STATUS=STATUS_CANCELED`.
  - **ONLY_THIS edit**: an exception insert holding the new fields.
  - **THIS_AND_FOLLOWING**: set UNTIL on the original rule to the day before this occurrence (in UTC, as `yyyyMMdd'T'HHmmss'Z'`), then insert a new event with the rest of the series.
  - **ALL**: update the event row.
  - **Reminders**: delete and re-insert rows in `Reminders` with `METHOD_ALERT`.
  - **Repeating events** use `DURATION` (`P<n>S`, or `P1D` for all-day) and no `DTEND`, as the provider requires.

  The provider can't run in Robolectric, so verify this by hand on the phone in Task 8.
- [ ] **Step 5:** Run the tests. Expected: PASS. Commit `feat: calendar store and month model`.

### Task 5: Month screen (Next Up, grid, day list) and app frame

**Files:**
- Create: `ui/MonthScreen.kt`, `ui/AppFrame.kt` (the top bar with Month / Agenda / Day, each a word plus an icon), `ui/PermissionScreen.kt`
- Modify: `MainActivity.kt`, `AndroidManifest.xml`, `config/allowed-permissions.txt` (READ_CALENDAR: "Shows your events."; WRITE_CALENDAR: "Saves events you add or change.")
- Test: `app/src/test/java/io/github/secnewt/calendar/ui/MonthScreenTest.kt`

**Interfaces:**
- Consumes: `CalendarStore`, `monthGrid`, `eventsOn`, `nextUp` (Task 4); `resolveColors`, `textOn`, `needsRing` (Task 3)
- Produces:
  - `@Composable fun MonthScreen(store: CalendarStore, colors: Map<Long, Int>, today: LocalDate, now: Long, onOpenEvent: (Occurrence) -> Unit, onNewEvent: (LocalDate) -> Unit)`
  - `enum class Tab { MONTH, AGENDA, DAY }`
  - `@Composable fun AppFrame(tab: Tab, onTab: (Tab) -> Unit, content: @Composable () -> Unit)`

- [ ] **Step 1: Write failing tests** with `FakeCalendarStore`, seeded with the made-up December 2026 events from the mockups (`~/Pictures/newt-calendar/cal-dots.html`):
  - Screenshots `month-dark`, `month-light`, `month-200pct` (`fontScale = 2f`).
  - `nextUpShowsTimeAndCountdown`: the text "15:00 · Oil change" and "Today, in 2 h" are shown.
  - `freeDaySaysFree`: select the 19th → "✓ Free all day".
  - `dayCellReadsOutCount`: content description "Friday 18 December, 4 events".
  - `dayNumbersCappedAt200pct`: the day-number text size is ≤ 21sp × 1.3 at fontScale 2. Use the semantics or a test tag, plus a check that the grid has no horizontal scroll.
  - `dayListNamesCalendar`: "Medical" is shown next to "Dentist".
  - `noPermissionShowsAsk`: with no permission → "Allow calendar access" button.
  - `noCalendarsShowsHelp`: "No calendars yet. Add one in DAVx⁵ …".
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement it, following the design's month-view numbers:
  - Cells at least 50dp tall. The day number is 21sp bold, kept from growing with `fontSize = (21 / fontScale.coerceAtLeast(1f)).coerceAtLeast(21 / 1.3f).sp` or an equivalent.
  - Dots are 12dp in a 2×2 layout. If there are more than 4 events, add a "+".
  - Today has an outline. The selected day is inverted.
  - Swiping and the ‹ › buttons change the month.
  - The store's `observe` triggers a reload.
- [ ] **Step 4:** Run it. Expected: PASS. Review the screenshots in `app/build/outputs/roborazzi`.
- [ ] **Step 5:** Run all the Global Constraints checks. Commit `feat: month view with Next Up and day list`.

### Task 6: Agenda, Day list, event details, newt-home hand-offs

**Files:**
- Create: `ui/AgendaScreen.kt`, `ui/DayScreen.kt`, `ui/EventDetailsScreen.kt`, `nav/IntentRouter.kt`
- Modify: `AndroidManifest.xml` (intent filters for `ACTION_VIEW` on `content://com.android.calendar/events/*` and `content://com.android.calendar/time/*`), `MainActivity.kt`
- Test: `ui/AgendaScreenTest.kt`, `ui/EventDetailsScreenTest.kt`, `nav/IntentRouterTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  sealed interface Destination { data class Month(val date: LocalDate) : Destination; data class Event(val id: Long, val begin: Long?) : Destination }
  fun route(intent: Intent?, zone: ZoneId): Destination   // anything unknown → Month(today)
  ```
  The screens take `store`, `colors`, and `onOpenEvent` / `onEdit` callbacks, in the same style as `MonthScreen`.

- [ ] **Step 1: Write failing tests:**
  - `eventUriRoutesToEvent` (with the `EXTRA_EVENT_BEGIN_TIME` value carried through).
  - `timeUriRoutesToMonthAtThatDate`.
  - `garbageRoutesToToday`.
  - `agendaGroupsByDay`: date headings like "Fri 18 Dec".
  - `detailsShowsRepeatReadback`: "5th Wednesday of every month".
  - `detailsShowsCustomRule`: "Custom rule made in another app".
  - `readOnlyCalendarHasNoEdit`.
  - Screenshots in dark, light and 200% for agenda and details.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement it. Details shows the title, time range, calendar tag, location, notes, repeat readback and reminders, with a 56dp Edit button only when `writable`. Back from details returns to where you came from.
- [ ] **Step 4:** Run it. Expected: PASS. Run the checks.
- [ ] **Step 5:** Commit `feat: agenda, day list, event details, hand-offs`.

### Task 7: Editor with the repeat builder

**Files:**
- Create: `ui/EditorScreen.kt`, `ui/RepeatBuilder.kt`, `ui/SeriesScopeDialog.kt`
- Test: `ui/RepeatBuilderTest.kt`, `ui/EditorScreenTest.kt`

**Interfaces:**
- Consumes: `RepeatRule`, `parseRrule`, `toRrule`, `readback` (Tasks 1–2); `CalendarStore.save/skip/delete`, `SeriesScope` (Task 4)
- Produces:
  - `@Composable fun RepeatBuilder(value: ParsedRule?, start: LocalDateTime, onChange: (ParsedRule?) -> Unit)`. `null` means it doesn't repeat.
  - `@Composable fun EditorScreen(store: CalendarStore, eventId: Long?, occurrenceBegin: Long?, initialDate: LocalDate?, onDone: () -> Unit)`

- [ ] **Step 1: Write failing tests:**
  - `buildFifthWednesday`: tap Monthly → "On the…" → 5th → Wednesday. `onChange` receives the `Known` rule with RRULE `FREQ=MONTHLY;BYDAY=5WE`, and the readback text appears with the 5 dates.
  - `buildEveryFiveWeeks`: Weekly, interval 5, Wednesday → `FREQ=WEEKLY;INTERVAL=5;BYDAY=WE`.
  - `pickTwoPositions`: 2nd and 4th Tuesday.
  - `customRuleUntouchedOnSave`: editing only the title of an event with `BYSETPOS` saves the raw string unchanged.
  - `replaceCustomRule`: "Replace this rule" switches to the builder.
  - `editingSeriesAsksScope`: the dialog shows "Only this one", "This and following", "All".
  - `skipOneDate`: calls `store.skip`.
  - `newEventDefaultsToTappedDay`.
  - `readOnlyCalendarsNotOffered`.
  - Screenshots of the builder in dark, light and 200%.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement it:
  - **Field order:** Every [N] [unit] → On … → Until (never / date / after N times) → readback card.
  - **Readback card:** large text. It updates live. For a Custom rule it shows the next 5 dates from `store.occurrences`.
  - **Pickers:** 24h time pickers; the calendar picker shows color dots plus names; the reminder list.
  - **Weekday chips:** each chip is at least 48dp and shows a full weekday name for TalkBack.
- [ ] **Step 4:** Run it. Expected: PASS. Run the checks.
- [ ] **Step 5:** Commit `feat: event editor and repeat builder`.

### Task 8: Reminders, settings, README, and the on-phone check

**Files:**
- Create: `reminders/ReminderReceiver.kt`, `ui/SettingsScreen.kt`
- Modify:
  - `AndroidManifest.xml`: a receiver for `android.intent.action.EVENT_REMINDER` with data scheme `content`, host `com.android.calendar`; and POST_NOTIFICATIONS.
  - `config/allowed-permissions.txt`: POST_NOTIFICATIONS, "Shows your event reminders."
  - `README.md`
- Test: `reminders/ReminderReceiverTest.kt`, `ui/SettingsScreenTest.kt`

**Interfaces:**
- Consumes: `ColorPrefs`, `ColorMode`, `Palettes` (Task 3); `CalendarStore.calendars` (Task 4)
- Produces: `fun reminderText(title: String, begin: Long, location: String, now: Long, zone: ZoneId): Pair<String, String>`, which gives the notification title and body (`"Dentist"`, `"09:15 · in 15 min · Main St clinic"`).

- [ ] **Step 1: Write failing tests:**
  - `reminderTextUses24h`.
  - `reminderTextAllDay`: "All day today".
  - `settingsSwitchesColorMode`.
  - `overridePersists`.
  - `resetOverride`.
  - Settings screenshots in dark, light and 200%.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement it:
  - **Receiver:** queries `CalendarAlerts` for `STATE_SCHEDULED` alerts whose `ALARM_TIME` ≤ now, posts one notification per alert, and marks each one `STATE_FIRED`. Tapping a notification opens event details.
  - **Channel:** "Event reminders", high importance.
  - **Settings:** color mode (Theme-matched / Original), a per-calendar color picker using palette swatches plus the original color, and reset.
  - **README:** written as the user's manual, in plain words:
    - the views;
    - the repeat builder, with the 5th Wednesday example;
    - colors;
    - **"Turn off Etar's notifications, or every reminder comes twice"**;
    - that DAVx⁵ (or another sync app) is needed.
- [ ] **Step 4:** Run it. Expected: PASS. Run the checks.
- [ ] **Step 5: On-phone check** (Jerry installs the debug APK from CI). The checklist:
  - The month view reads without zoom.
  - A 5th-Wednesday event created in Newt Calendar shows up in Etar and in `khal list` on the dev box after a DAVx⁵ sync.
  - Skip one date: it is gone in Etar too.
  - "This and following" splits the series cleanly.
  - A reminder fires once (with Etar's notifications off).
  - Tapping an event in newt-home opens details.
  - Original vs Theme-matched colors both look right.

  If GrapheneOS doesn't deliver `EVENT_REMINDER` without an exact-alarm permission, stop and bring it back as a design question.
- [ ] **Step 6:** Commit `feat: reminders, color settings, user manual`. Open the PR. Update the vault's `AI/newt-android.md` status log.
