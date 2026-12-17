# Newt Calendar

A private Android app, part of the Newt family (built from
[newt-android-template](https://github.com/sec-newt/newt-android-template)).
It follows the [house style](NEWT_STYLE.md).

> **A personal project, in early development.**

## Install

Releases are built and signed by GitHub Actions. Install and update with
Obtainium from this repository's Releases page.

## Before you start

Newt Calendar has **no internet access**. It reads and writes the calendars
already on your phone. To see a calendar from a server (CalDAV, Nextcloud,
Radicale and others), install a sync app such as **DAVx⁵** and add your
account there first. Changes you make here go back to the server the next
time the sync app runs.

On first open, the app asks for two things:

- **Calendar access**, to show and save your events.
- **Notifications**, to show your reminders.

### Turn off Etar's notifications, or every reminder comes twice

If Etar (or another calendar app) is also installed, open it and turn its
notifications off in its settings. Android sends each
reminder to every calendar app, so with both on, each one shows up twice.

## The views

The three buttons at the top switch between them.

- **Month**: opens on today. The **Next up** card at the top shows your next
  event and the one after it. Below that is the month grid, with a colored
  dot under each day that has events. Tap a day to list its events under the
  grid. Swipe the grid, or tap **‹ Nov** / **Jan ›**, to change months.
  **Settings** is at the bottom.
- **Agenda**: everything coming up, one day at a time, starting today. Tap
  **Show more** at the bottom for the next two months.
- **Day**: one day's events. **‹** and **›** step a day, **Today** jumps back.

Tap any event to see all of it: when, which calendar, where, how it repeats,
reminders and notes. Tap **Edit** to change it. Calendars that can't be
changed from the phone (contact birthdays, subscribed feeds) have no Edit
button.

Every time is 24-hour (`19:00`). Weeks start on Sunday.

## Adding and changing events

Tap **Add event** under a day. Fill in the title, pick a calendar, and set
the start and end. Changing the start moves the end with it, so the event
keeps its length. **Save** is at the top.

When you change or delete one date of a repeating event, the app asks how
far the change goes:

- **Only this one**: just that date.
- **This and following**: that date and every one after it. The earlier
  dates stay as they were.
- **All**: the whole series.

To drop a single date (a holiday, say), open that date and tap
**Skip … only**.

## Repeating events

Pick **Daily**, **Weekly**, **Monthly** or **Yearly**, then set how often
with **−** and **+**. Under the choices, a sentence reads the rule back to
you, with the next five dates, so you can check it before saving.

**Example: the 5th Wednesday of every month.** Pick **Monthly**, then
**On the…**, then **5th** and **Wed**. The readback says:

> 5th Wednesday of every month: 30 Dec, 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec

Months without a 5th Wednesday are skipped, and the note under the choices
says so. Pick **Last** instead of **5th** to get one every month.

**Until** sets when it stops: never, on a date, or after a number of times.

A rule made in another app that the builder can't show is kept exactly as it
is. The event says "Custom rule made in another app"; tap **Replace this
rule** only if you want to make a new one.

## Colors

Each calendar keeps its own color, and every event names its calendar, so
color is never the only clue.

In **Settings**:

- **Match the theme** (the default) swaps each calendar's color for the
  nearest one in the theme you're using, Black ICE or Tokyo Night.
- **Original colors** uses the colors from the calendar itself.
- Under each calendar, tap a color to pick it yourself. The last circle is
  the calendar's original color. **Reset** goes back to automatic.

Picks are kept on this phone only. They never change the calendar on the
server, so someone else sharing the calendar keeps their own colors.

## Opening from Newt Home

Tapping an event or the date on Newt Home opens it here. No setup is needed.
