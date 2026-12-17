---
tags: [ai-project, newt-android, design]
---

# Newt Calendar: design

_Status: approved by Jerry 2026-12-17. Brainstormed with Jerry from his phone. Once the repo exists, this moves to `docs/superpowers/specs/2026-12-17-newt-calendar-design.md` there._

## Intent

Jerry has low vision. In Etar (his calendar on GrapheneOS today) he has to zoom in to read the month view: 6 weeks × 7 days packed onto one screen, with event names in tiny text inside the cells. Turning up the system font size doesn't fix it because the cells don't grow. Etar's repeat picker also can't make the repeats he needs, like "5th Wednesday of the month". It only offers "4th" or "last". Every calendar app he has tried is limited the same way.

Newt Calendar is a new app in the Newt suite. It is built for reading at magnification and has a repeat editor that can express anything the iCalendar standard can.

**What he opens the month view for**, in his words: to check whether he's free on a day before scheduling something, and to find when his next appointment or event is. He finds a grid easier to understand than a list, so the app opens on the month grid. Other views stay; he sometimes wants to scroll.

## Goals (v1)

1. **Month view, design "B" with event dots**: mockups are in `~/Pictures/newt-calendar/` (`month-mockups.html` option B, and `cal-dots.html`).
   - A **Next Up** card at the top: the next event's time and title, how long until it starts ("Today, in 2 h"), and the one after it.
   - A grid of 6 rows × 7 columns with large, bold day numbers (about 21sp). Today has an outline. The selected day is filled in (inverted).
   - **One solid dot per event**, colored by its calendar, with no number inside. Up to 4 dots, laid out 2×2. With 5 or more events, show 4 dots and a "+". A typical day has 1–2 events and 3 is rare.
   - Tapping a day lists its events under the grid in large text: 24h time, title, and a tag showing the calendar's color and name. An empty day says **"✓ Free all day"**.
   - Swiping or the ‹ › buttons change the month.
2. **Agenda**: a scrolling list of upcoming events.
3. **Day list**: one day's events as a list.
4. **Event editor**: create and edit events, including the calendar, the reminders and the repeat.
5. **Repeat builder** (the second core feature). It is not a preset list. It builds the rule:
   - *Every* [N] [days / weeks / months / years]
   - *On*:
     - for weekly repeats, which weekdays;
     - for monthly repeats, a day number, or "the [1st / 2nd / 3rd / 4th / 5th / last] [weekday]". More than one can be picked, so "2nd and 4th Tuesday" works.
   - *Until*: never, a date, or after N times.
   - A **plain-English readback plus the next 5 dates**, in large text, shown live while editing ("5th Wednesday of every month: 30 Dec, 31 Mar, …"). This is how he checks the rule before saving.
   - **Skip one date, or move one date**, without changing the rest of the series.
   - Required cases: `FREQ=MONTHLY;BYDAY=5WE` (5th Wednesday, the one he needs now; it simply skips months that don't have one) and `FREQ=WEEKLY;INTERVAL=5;BYDAY=WE` (every 5 weeks).
   - The app saves standard RRULEs, so the events look right in Etar, khal and Radicale.
6. **Reminders and notifications**: Jerry considers these standard.
7. **Hand-offs from newt-home**: newt-home already reads `CalendarContract.Instances` and opens events in whatever calendar app is installed (`ACTION_VIEW` on an event URI with the begin/end/all-day extras, and `content://com.android.calendar/time/<ms>` for "today"). Newt Calendar handles both, so newt-home opens straight into it with no changes to newt-home.
8. **Calendar colors** (Jerry, 2026-12-17). A "Calendar colors" setting with two modes:
   - **Theme-matched** (default): each calendar's own color from the provider (`CALENDAR_COLOR`, synced from Radicale) is mapped to the nearest color in the active theme's palette, Black ICE or Tokyo Night. If two calendars collide, the second takes the next-nearest unused palette color.
   - **Original**: the provider colors as they are. Contrast guards: a dot gets an outline ring when it's too close to the background, and tag text is black or white, whichever reaches 7:1.
   - **Per-calendar override** on top of either mode: pick any color, kept until reset.
   - All of it is stored per device in the app and never written to the provider, so one person can use Original on their phone while another uses Black ICE, from the same calendars.

## Later (v2)

- Week and Day **time-slot grids**. These are the biggest pieces and are deliberately second, so Etar can be dropped sooner. v1's Day view is a list.

## Non-goals

- **No sync code of its own.** The app reads and writes Android's calendar database (`CalendarContract`). An existing sync app moves data to a self-hosted CalDAV server (Radicale). (Assumed to be DAVx⁵; still to confirm on the phone.)
- No Google Calendar, ever.
- No changes to newt-home.

## Anti-goals: failure even if it works

- Text that needs zooming to read. That is the whole reason this app exists.
- A repeat rule that saves something other than what the readback said.
- Reminders that fire twice. While Etar is still installed, its notifications have to be off: the app tells Jerry so, and so does the README.
- Rules that only Newt Calendar understands. Everything has to stay standard iCalendar so Etar, khal and Radicale still work.

## Constraints (Newt house rules, from the template's CLAUDE.md and NEWT_STYLE.md)

- Built from `newt-android-template` with `newt-android-lib` (`newt-ui`, `newt-test`). Kotlin, Jetpack Compose, Material 3.
- **No INTERNET permission.** Every permission goes in `config/allowed-permissions.txt` with a plain-sentence reason. The likely ones are READ_CALENDAR, WRITE_CALENDAR and POST_NOTIFICATIONS, plus whatever the reminder path needs.
- 7:1 contrast. No text under 16sp. Buttons at least 56dp. Rows at least 48dp. Words next to icons. Must work at 200% text size and with TalkBack. Animations stop when Android's animations are off.
- Color is never the only signal. The day list always names the calendar. Dots are counted by position, not by color.
- Black ICE and Tokyo Night themes, with Tokyo Night as the default, as in the other Newt apps.
- 24-hour clocks everywhere. Time zone America/Chicago comes from the system.
- README.md is the user's manual.
- The repo is public, so no real names or events go in tests or screenshots. Use made-up events.

## Approaches considered

1. **New Newt app on the template.** ⭐ Picked by Jerry, 2026-12-17. It follows the Newt rules from the start and matches the other six apps. The cost is that the views, editor and reminders get built from scratch.
2. **Fork Etar.** Views and reminders would work on day one, but it's a large, older Java/View codebase. Every Newt rule would mean fighting it, and Jerry would own all of it.
3. **Direct CalDAV to Radicale.** Rejected: much more work, and newt-home couldn't see the events.

## Decided by Jerry

- Month view B with dots, and a grid by default.
- The repeat builder must handle both "5th weekday of the month" and "every N weeks".
- Reminders and notifications are included in v1.
- Approach 1.
- **200% text size**: the grid's day numbers stop growing at a cap so the 7-column grid always fits. Everything else (Next Up, day list, editor, dots stay legible) scales fully. Explicit exception to the 200% rule, Jerry's call 2026-12-17.

## Claude's calls (Jerry can veto)

- One dot per event, no numbers. Jerry said either "dots with numbers" or "dots only" was fine. Dots only avoids text under 16sp.
- Weeks start on Sunday.
- The order of the repeat editor's fields, and the readback showing the next 5 dates.
- Example theme-matched result (if Radicale's colors don't map well, these are the intended look): church purple, medical red, movies amber, household green, birthdays magenta, personal cyan, to-do-go-to yellow. Pink is left out because it's too close to magenta on a small dot.
- **Editing a repeating event** asks: *only this one / this and following / all*, the standard three. "This and following" ends the old series (UNTIL) and starts a new one.
- **Repeat rules the builder can't show** (made in Etar, khal or Radicale, e.g. BYSETPOS): kept byte-for-byte untouched. The editor shows them as "Custom rule made in another app" with the next 5 dates, and changes them only if Jerry replaces the rule on purpose.
- **Builder scope**: daily, weekly (weekdays), monthly (day number, or Nth/last weekday, more than one allowed), yearly (a date, or "4th Thursday of November"). Not the whole RFC 5545 standard; anything else falls under the "Custom rule" case above.
- **Tapping an event opens a read-only details screen** with an Edit button. newt-home's hand-off lands there too, so nothing gets edited by accident.
- **Next Up skips all-day events.** Birthdays and other all-day events still show in the grid and the day list.
- v1 build order: Month, Agenda, Day list, editor with repeats, reminders. Week and Day time grids come in v2.

## Left to the builder

- How reminders are delivered. Android's calendar provider schedules the alarm and broadcasts `CalendarContract.ACTION_EVENT_REMINDER`, and the calendar app posts the notification. That is how Etar does it. Confirm on GrapheneOS that this works without exact-alarm permission.
- How "skip/move one date" is stored: EXDATE versus an exception event via `Events.CONTENT_EXCEPTION_URI`. Whichever Radicale, DAVx⁵ and Etar round-trip cleanly.
- The RRULE parsing and expansion library, if any. Querying `Instances` covers display. The readback's next-dates preview needs to expand a rule before it is saved.
- The app's ID and repo name (`newt-calendar`, `io.github.secnewt.calendar` would follow the pattern).
